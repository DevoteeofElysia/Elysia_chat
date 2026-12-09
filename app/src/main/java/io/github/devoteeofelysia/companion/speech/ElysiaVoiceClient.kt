package io.github.devoteeofelysia.companion.speech

import android.content.Context
import android.media.MediaPlayer
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * 爱莉音色（02A 多参考纯净融合）：按句预合成（边生成边合成），整条回复结束后把音频拼起来一次播完。
 * 播放开始前调用 onReady，界面这时才显示文字。
 */
class ElysiaVoiceClient(private val context: Context) {

    private sealed class Job {
        data class Begin(val session: Long) : Job()
        data class Segment(
            val session: Long,
            val text: String,
            val baseUrl: String,
            val refPath: String,
            val promptText: String,
            val auxRefPaths: List<String>,
        ) : Job()
        data class End(
            val session: Long,
            val onReady: () -> Unit,
            val onError: (Throwable) -> Unit,
        ) : Job()
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<Job>(Channel.UNLIMITED)
    private val buffers = mutableMapOf<Long, MutableList<ByteArray>>()

    @Volatile
    private var player: MediaPlayer? = null

    @Volatile
    private var generation = 0

    init {
        scope.launch {
            for (job in queue) {
                val gen = generation
                when (job) {
                    is Job.Begin -> buffers.remove(job.session)

                    is Job.Segment -> {
                        val bytes = runCatching {
                            synthesize(job.text, job.baseUrl, job.refPath, job.promptText, job.auxRefPaths)
                        }.getOrNull() ?: continue
                        if (gen != generation) continue
                        buffers.getOrPut(job.session) { mutableListOf() }.add(bytes)
                    }

                    is Job.End -> {
                        val chunks = buffers.remove(job.session).orEmpty()
                        if (chunks.isEmpty()) {
                            job.onError(IOException("没有可播放的音频"))
                            continue
                        }
                        val wav = if (chunks.size == 1) chunks.first() else concatWavs(chunks)
                        if (gen != generation) continue
                        runCatching { job.onReady() }
                        runCatching { playBlocking(wav) }
                    }
                }
            }
        }
    }

    fun beginSession(session: Long) {
        queue.trySend(Job.Begin(session))
    }

    fun addSegment(
        session: Long,
        text: String,
        baseUrl: String,
        refPath: String,
        promptText: String,
        auxRefPaths: List<String> = emptyList(),
    ) {
        val clean = text.cleanForSpeech()
        if (clean.isEmpty()) return
        queue.trySend(Job.Segment(session, clean, baseUrl, refPath, promptText, auxRefPaths))
    }

    fun endSession(session: Long, onReady: () -> Unit, onError: (Throwable) -> Unit) {
        queue.trySend(Job.End(session, onReady, onError))
    }

    /** 简单播一段（长按重读或试听用）。 */
    fun speak(
        text: String,
        baseUrl: String,
        refPath: String,
        promptText: String,
        auxRefPaths: List<String> = emptyList(),
        onStart: () -> Unit = {},
        onError: (Throwable) -> Unit,
    ) {
        val session = System.nanoTime()
        beginSession(session)
        addSegment(session, text, baseUrl, refPath, promptText, auxRefPaths)
        endSession(session, onStart, onError)
    }

    fun stop() {
        generation++
        while (true) {
            queue.tryReceive().getOrNull() ?: break
        }
        buffers.clear()
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
    }

    private fun synthesize(
        text: String,
        baseUrl: String,
        refPath: String,
        promptText: String,
        auxRefPaths: List<String>,
    ): ByteArray {
        val payload = buildJsonObject {
            put("text", text)
            put("text_lang", "zh")
            put("ref_audio_path", refPath)
            if (auxRefPaths.isNotEmpty()) {
                put("aux_ref_audio_paths", JsonArray(auxRefPaths.map(::JsonPrimitive)))
            }
            put("prompt_text", promptText)
            put("prompt_lang", "zh")
            put("text_split_method", "cut0")
            put("batch_size", 1)
            put("media_type", "wav")
            put("speed_factor", 0.97)
            put("streaming_mode", false)
            put("top_k", 10)
            put("top_p", 0.85)
            put("temperature", 0.80)
            put("repetition_penalty", 1.35)
            put("seed", -1)
        }
        val body = JSON.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            payload,
        ).toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/tts")
            .post(body)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("语音服务返回 ${response.code}")
            return response.body?.bytes() ?: throw IOException("语音服务没有返回音频")
        }
    }

    private suspend fun playBlocking(bytes: ByteArray) {
        val file = File(context.cacheDir, "elysia_voice.wav")
        file.writeBytes(bytes)

        player?.let { old ->
            runCatching {
                old.stop()
                old.release()
            }
        }

        suspendCancellableCoroutine<Unit> { continuation ->
            val mp = MediaPlayer()
            player = mp
            try {
                mp.setDataSource(file.absolutePath)
                mp.setOnCompletionListener {
                    runCatching { it.release() }
                    if (player === it) player = null
                    if (continuation.isActive) continuation.resume(Unit)
                }
                mp.setOnErrorListener { p, _, _ ->
                    runCatching { p.release() }
                    if (player === p) player = null
                    if (continuation.isActive) continuation.resume(Unit)
                    true
                }
                mp.prepare()
                mp.start()
            } catch (t: Throwable) {
                runCatching { mp.release() }
                if (player === mp) player = null
                if (continuation.isActive) continuation.resume(Unit)
            }
            continuation.invokeOnCancellation {
                runCatching {
                    mp.stop()
                    mp.release()
                }
                if (player === mp) player = null
            }
        }
    }

    // ---- wav 拼接 ----

    private data class WavParts(val fmtChunk: ByteArray, val pcm: ByteArray)

    private fun concatWavs(wavs: List<ByteArray>): ByteArray {
        val parsed = wavs.mapNotNull { parseWav(it) }
        if (parsed.isEmpty()) return wavs.first()
        val fmt = parsed.first().fmtChunk
        val pcm = ByteArrayOutputStream()
        parsed.forEach { pcm.write(it.pcm) }
        val data = pcm.toByteArray()
        val out = ByteArrayOutputStream()
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        out.write(leInt(4 + fmt.size + 8 + data.size))
        out.write("WAVE".toByteArray(Charsets.US_ASCII))
        out.write(fmt)
        out.write("data".toByteArray(Charsets.US_ASCII))
        out.write(leInt(data.size))
        out.write(data)
        return out.toByteArray()
    }

    private fun parseWav(bytes: ByteArray): WavParts? {
        if (bytes.size < 44) return null
        var index = 12
        var fmt: ByteArray? = null
        while (index + 8 <= bytes.size) {
            val id = String(bytes, index, 4, Charsets.US_ASCII)
            val size = leIntValue(bytes, index + 4)
            if (size < 0 || index + 8 + size > bytes.size) return null
            if (id == "fmt ") {
                fmt = bytes.copyOfRange(index, index + 8 + size)
            } else if (id == "data") {
                val fmtChunk = fmt ?: return null
                return WavParts(fmtChunk, bytes.copyOfRange(index + 8, index + 8 + size))
            }
            index += 8 + size + (size and 1)
        }
        return null
    }

    private fun leInt(value: Int): ByteArray = byteArrayOf(
        (value and 0xff).toByte(),
        ((value shr 8) and 0xff).toByte(),
        ((value shr 16) and 0xff).toByte(),
        ((value shr 24) and 0xff).toByte(),
    )

    private fun leIntValue(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xff) or
            ((bytes[offset + 1].toInt() and 0xff) shl 8) or
            ((bytes[offset + 2].toInt() and 0xff) shl 16) or
            ((bytes[offset + 3].toInt() and 0xff) shl 24)

    private fun String.cleanForSpeech(): String = this
        .replace(Regex("<[^>]+>"), "")
        .replace(Regex("（[^）]{1,18}）"), "")
        .replace(Regex("\\([^)]{1,18}\\)"), "")
        .replace(Regex("[♪♫～~*]+"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

    private companion object {
        val JSON = Json { encodeDefaults = true }
    }
}
