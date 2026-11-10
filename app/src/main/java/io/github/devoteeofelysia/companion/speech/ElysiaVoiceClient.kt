package io.github.devoteeofelysia.companion.speech

import android.content.Context
import android.media.MediaPlayer
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * 爱莉音色：把每句话发给本机/局域网上的 GPT-SoVITS 服务合成，拿到 wav 后按顺序播放。
 * 服务不可达时通过 onError 交给调用方回退到系统 TTS。
 */
class ElysiaVoiceClient(private val context: Context) {

    private data class Job(
        val text: String,
        val baseUrl: String,
        val refPath: String,
        val promptText: String,
        val onStart: () -> Unit,
        val onError: (Throwable) -> Unit,
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<Job>(Channel.UNLIMITED)

    @Volatile
    private var player: MediaPlayer? = null

    @Volatile
    private var generation = 0

    init {
        scope.launch {
            for (job in queue) {
                val gen = generation
                val bytes = runCatching { synthesize(job) }
                    .getOrElse { error ->
                        job.onError(error)
                        continue
                    }
                if (gen != generation) continue
                runCatching {
                    job.onStart()
                    playBlocking(bytes)
                }
            }
        }
    }

    fun speak(
        text: String,
        baseUrl: String,
        refPath: String,
        promptText: String,
        onStart: () -> Unit = {},
        onError: (Throwable) -> Unit,
    ) {
        val clean = text.replace(Regex("<[^>]+>"), "")
            .replace(Regex("[♪♫～~]+"), "")
            .trim()
        if (clean.none { it.isLetterOrDigit() }) return
        queue.trySend(Job(clean, baseUrl, refPath, promptText, onStart, onError))
    }

    fun stop() {
        generation++
        while (true) {
            val item = queue.tryReceive().getOrNull() ?: break
            @Suppress("UNUSED_VARIABLE") val ignored = item
        }
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
    }

    private suspend fun synthesize(job: Job): ByteArray = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("text", job.text)
            put("text_lang", "zh")
            put("ref_audio_path", job.refPath)
            put("prompt_text", job.promptText)
            put("prompt_lang", "zh")
            put("text_split_method", "cut0")
            put("batch_size", 1)
            put("media_type", "wav")
            put("speed_factor", 1.0)
            put("streaming_mode", false)
            put("top_k", 15)
            put("top_p", 1)
            put("temperature", 0.9)
            put("seed", 42)
        }
        val body = JSON.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            payload,
        ).toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("${job.baseUrl.trimEnd('/')}/tts")
            .post(body)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("语音服务返回 ${response.code}")
            response.body?.bytes() ?: throw IOException("语音服务没有返回音频")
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

    private companion object {
        val JSON = Json { encodeDefaults = true }
    }
}
