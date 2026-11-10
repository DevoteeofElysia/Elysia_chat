package io.github.devoteeofelysia.companion.speech

import android.content.Context
import android.media.MediaPlayer
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * 爱莉音色：把每句话发给本机/局域网上的 GPT-SoVITS 服务合成，拿到 wav 后播放。
 * 服务不可达时通过 onError 交给调用方回退到系统 TTS。
 */
class ElysiaVoiceClient(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    @Volatile
    private var player: MediaPlayer? = null

    @Volatile
    private var generation = 0

    fun speak(
        text: String,
        baseUrl: String,
        refPath: String,
        promptText: String,
        onError: (Throwable) -> Unit,
    ) {
        val gen = generation
        scope.launch {
            mutex.withLock {
                if (gen != generation) return@withLock
                val bytes = runCatching { synthesize(text, baseUrl, refPath, promptText) }
                    .getOrElse { error ->
                        onError(error)
                        return@withLock
                    }
                if (gen != generation) return@withLock
                runCatching { play(bytes) }
            }
        }
    }

    fun stop() {
        generation++
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
    }

    private suspend fun synthesize(
        text: String,
        baseUrl: String,
        refPath: String,
        promptText: String,
    ): ByteArray =
        withContext(Dispatchers.IO) {
            val payload = buildJsonObject {
                put("text", text)
                put("text_lang", "zh")
                put("ref_audio_path", refPath)
                put("prompt_text", promptText)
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
                .url("${baseUrl.trimEnd('/')}/tts")
                .post(body)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("语音服务返回 ${response.code}")
                response.body?.bytes() ?: throw IOException("语音服务没有返回音频")
            }
        }

    private fun play(bytes: ByteArray) {
        val file = File(context.cacheDir, "elysia_voice.wav")
        file.writeBytes(bytes)
        val mp = MediaPlayer()
        player = mp
        mp.setDataSource(file.absolutePath)
        mp.setOnCompletionListener {
            it.release()
            if (player === it) player = null
        }
        mp.setOnErrorListener { p, _, _ ->
            p.release()
            if (player === p) player = null
            true
        }
        mp.prepare()
        mp.start()
    }

    private companion object {
        val JSON = Json { encodeDefaults = true }
    }
}
