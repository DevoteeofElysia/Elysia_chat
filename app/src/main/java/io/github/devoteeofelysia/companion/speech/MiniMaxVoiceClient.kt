package io.github.devoteeofelysia.companion.speech

import android.content.Context
import android.media.MediaPlayer
import io.github.devoteeofelysia.companion.R
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * MiniMax（海螺语音 T2A v2）云端极速客户端：
 * - 彻底脱离电脑，手机填 API Key + Voice ID 即可随时生成爱莉音色；
 * - 并发预合成 + 首句秒播：第一句约 0.5~1.2 秒返回后立刻开播，后续句子后台并发预热无缝衔接；
 * - 内置一键使用 02A 纯净参考音复刻爱莉音色（files/upload + voice_clone）；
 * - 带防连点互斥锁与最近 12 条消息 MP3 缓存（重读秒播且不重复计费）。
 */
class MiniMaxVoiceClient(
    private val context: Context,
    private val apiKeyProvider: () -> String?,
) {
    private sealed class PlayEvent {
        data class Begin(val session: Long, val onFirstReady: () -> Unit, val onError: (Throwable) -> Unit) : PlayEvent()
        data class Segment(val session: Long, val audioFuture: Deferred<Result<ByteArray>>) : PlayEvent()
        data class End(val session: Long, val cacheKey: String?) : PlayEvent()
        data class PlayCached(val clips: List<ByteArray>, val onFirstReady: () -> Unit, val onError: (Throwable) -> Unit) : PlayEvent()
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val playQueue = Channel<PlayEvent>(Channel.UNLIMITED)

    private val mp3Cache = object : LinkedHashMap<String, List<ByteArray>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<ByteArray>>?): Boolean = size > 12
    }

    private val busyFlag = AtomicBoolean(false)
    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    @Volatile
    private var player: MediaPlayer? = null

    @Volatile
    private var generation = 0

    private fun setBusy(value: Boolean) {
        busyFlag.set(value)
        _isBusy.value = value
    }

    init {
        scope.launch {
            var activeSession = -1L
            var firstReadyFired = false
            var onFirstReady: () -> Unit = {}
            var onError: (Throwable) -> Unit = {}
            var collected = mutableListOf<ByteArray>()
            var lastFailure: Throwable? = null

            for (ev in playQueue) {
                val gen = generation
                when (ev) {
                    is PlayEvent.Begin -> {
                        activeSession = ev.session
                        firstReadyFired = false
                        onFirstReady = ev.onFirstReady
                        onError = ev.onError
                        collected = mutableListOf()
                        lastFailure = null
                        setBusy(true)
                    }

                    is PlayEvent.Segment -> {
                        if (ev.session != activeSession || gen != generation) continue
                        val res = ev.audioFuture.await()
                        if (gen != generation || ev.session != activeSession) continue
                        res.fold(
                            onSuccess = { mp3 ->
                                collected.add(mp3)
                                if (!firstReadyFired) {
                                    firstReadyFired = true
                                    runCatching { onFirstReady() }
                                }
                                runCatching { playMp3Blocking(mp3) }
                            },
                            onFailure = { err ->
                                lastFailure = err
                            },
                        )
                    }

                    is PlayEvent.End -> {
                        if (ev.session != activeSession) continue
                        if (!firstReadyFired) {
                            runCatching { onError(lastFailure ?: IOException("MiniMax 语音合成未返回音频")) }
                        } else if (!ev.cacheKey.isNullOrBlank() && collected.isNotEmpty()) {
                            synchronized(mp3Cache) { mp3Cache[ev.cacheKey] = collected.toList() }
                        }
                        if (gen == generation) setBusy(false)
                    }

                    is PlayEvent.PlayCached -> {
                        try {
                            if (gen != generation) continue
                            runCatching { ev.onFirstReady() }
                            for (clip in ev.clips) {
                                if (gen != generation) break
                                runCatching { playMp3Blocking(clip) }
                            }
                        } catch (t: Throwable) {
                            runCatching { ev.onError(t) }
                        } finally {
                            if (gen == generation) setBusy(false)
                        }
                    }
                }
            }
        }
    }

    fun beginSession(session: Long, onFirstReady: () -> Unit, onError: (Throwable) -> Unit) {
        setBusy(true)
        playQueue.trySend(PlayEvent.Begin(session, onFirstReady, onError))
    }

    fun addSegment(
        session: Long,
        text: String,
        baseUrl: String,
        voiceId: String,
        model: String,
    ) {
        val clean = ElysiaVoiceClient.cleanForSpeech(text)
        if (clean.isEmpty()) return
        val key = apiKeyProvider()?.trim().orEmpty()
        val future = scope.async(Dispatchers.IO) {
            runCatching {
                if (key.isEmpty()) throw IOException("请先在「偏好设置」填写 MiniMax API Key")
                synthesizeMp3(clean, key, baseUrl, voiceId, model)
            }
        }
        playQueue.trySend(PlayEvent.Segment(session, future))
    }

    fun endSession(
        session: Long,
        fullTextForCache: String? = null,
        voiceId: String = "",
        model: String = "",
    ) {
        val key = fullTextForCache?.takeIf { it.isNotBlank() }?.let { buildCacheKey(it, voiceId, model) }
        playQueue.trySend(PlayEvent.End(session, key))
    }

    /** 长按重读或设置试听：带防连点互斥锁 + 缓存秒播 + 并发分句极速播报。 */
    fun speak(
        text: String,
        baseUrl: String,
        voiceId: String,
        model: String,
        onStart: () -> Unit = {},
        onError: (Throwable) -> Unit,
    ): Boolean {
        if (!busyFlag.compareAndSet(false, true)) return false
        _isBusy.value = true

        val cacheKey = buildCacheKey(text, voiceId, model)
        val cached = synchronized(mp3Cache) { mp3Cache[cacheKey] }
        if (cached != null) {
            playQueue.trySend(PlayEvent.PlayCached(cached, onStart, onError))
            return true
        }

        val chunks = ElysiaVoiceClient.splitForSpeechSmart(text, maxLen = 48)
        if (chunks.isEmpty()) {
            setBusy(false)
            return false
        }

        val session = System.nanoTime()
        playQueue.trySend(PlayEvent.Begin(session, onStart, onError))
        chunks.forEach { (chunkText, _) ->
            addSegment(session, chunkText, baseUrl, voiceId, model)
        }
        playQueue.trySend(PlayEvent.End(session, cacheKey))
        return true
    }

    fun stop() {
        generation++
        while (true) {
            playQueue.tryReceive().getOrNull() ?: break
        }
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
        setBusy(false)
    }

    /**
     * 一键复刻内置的 02A 纯净爱莉参考音到用户的 MiniMax 账号：
     * 1) POST /files/upload (purpose=voice_clone) 获取 file_id
     * 2) POST /voice_clone 绑定自定义 voice_id
     */
    suspend fun cloneElysiaVoice(
        baseUrl: String,
        voiceId: String,
        model: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = apiKeyProvider()?.trim().orEmpty()
            if (apiKey.isEmpty()) throw IOException("请先填写并保存 MiniMax API Key")
            val targetId = voiceId.trim()
            if (targetId.length < 8 || !targetId[0].isLetter()) {
                throw IOException("Voice ID 需至少 8 位且以英文字母开头（例如 elysia_02a_voice）")
            }

            val refBytes = context.resources.openRawResource(R.raw.elysia_ref_02a_clone).use { it.readBytes() }
            val cleanBase = baseUrl.trimEnd('/')

            // Step 1: 上传纯净 02A 参考音
            val uploadBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("purpose", "voice_clone")
                .addFormDataPart(
                    "file",
                    "elysia_02a_ref.mp3",
                    refBytes.toRequestBody("audio/mpeg".toMediaType()),
                )
                .build()
            val uploadReq = Request.Builder()
                .url("$cleanBase/files/upload")
                .header("Authorization", "Bearer $apiKey")
                .post(uploadBody)
                .build()
            val fileId = client.newCall(uploadReq).execute().use { resp ->
                val txt = resp.body.string()
                if (!resp.isSuccessful) throw IOException("上传参考音失败(${resp.code})：$txt")
                val json = JSON.parseToJsonElement(txt).jsonObject
                checkBaseResp(json, "上传参考音")
                json["file"]?.jsonObject?.get("file_id")?.jsonPrimitive?.longOrNull
                    ?: throw IOException("未返回 file_id：$txt")
            }

            // Step 2: 注册声音复刻
            val clonePayload = buildJsonObject {
                put("file_id", fileId)
                put("voice_id", targetId)
                put("text", "你好呀，我是爱莉希雅，以后不用连电脑也能随时陪你聊天啦♪")
                put("model", model)
            }
            val cloneReq = Request.Builder()
                .url("$cleanBase/voice_clone")
                .header("Authorization", "Bearer $apiKey")
                .post(
                    JSON.encodeToString(JsonObject.serializer(), clonePayload)
                        .toRequestBody("application/json; charset=utf-8".toMediaType())
                )
                .build()
            client.newCall(cloneReq).execute().use { resp ->
                val txt = resp.body.string()
                if (!resp.isSuccessful) throw IOException("声音复刻失败(${resp.code})：$txt")
                val json = JSON.parseToJsonElement(txt).jsonObject
                checkBaseResp(json, "声音复刻")
            }
            targetId
        }
    }

    private fun synthesizeMp3(
        text: String,
        apiKey: String,
        baseUrl: String,
        voiceId: String,
        model: String,
    ): ByteArray {
        val payload = buildJsonObject {
            put("model", model)
            put("text", text)
            put("stream", false)
            putJsonObject("voice_setting") {
                put("voice_id", voiceId.trim())
                put("speed", 1.0)
                put("vol", 1.0)
                put("pitch", 0)
            }
            putJsonObject("audio_setting") {
                put("sample_rate", 32000)
                put("bitrate", 128000)
                put("format", "mp3")
                put("channel", 1)
            }
        }
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/t2a_v2")
            .header("Authorization", "Bearer $apiKey")
            .post(
                JSON.encodeToString(JsonObject.serializer(), payload)
                    .toRequestBody("application/json; charset=utf-8".toMediaType())
            )
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body.string()
            if (!resp.isSuccessful) throw IOException("MiniMax 返回 ${resp.code}：$raw")
            val json = JSON.parseToJsonElement(raw).jsonObject
            checkBaseResp(json, "语音合成")
            val hex = json["data"]?.jsonObject?.get("audio")?.jsonPrimitive?.content
                ?: throw IOException("MiniMax 未返回音频数据")
            return hexToBytes(hex)
        }
    }

    private fun checkBaseResp(json: JsonObject, action: String) {
        val baseResp = json["base_resp"]?.jsonObject ?: return
        val code = baseResp["status_code"]?.jsonPrimitive?.intOrNull ?: 0
        if (code != 0) {
            val msg = baseResp["status_msg"]?.jsonPrimitive?.content ?: "错误码 $code"
            throw IOException("${action}失败($code)：$msg")
        }
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        val len = clean.length
        val out = ByteArray(len / 2)
        var i = 0
        while (i + 1 < len) {
            out[i / 2] = ((Character.digit(clean[i], 16) shl 4) + Character.digit(clean[i + 1], 16)).toByte()
            i += 2
        }
        return out
    }

    private suspend fun playMp3Blocking(bytes: ByteArray) {
        val file = File(context.cacheDir, "elysia_minimax_${System.nanoTime()}.mp3")
        file.writeBytes(bytes)
        player?.let { old ->
            runCatching {
                old.stop()
                old.release()
            }
        }
        try {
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
                } catch (_: Throwable) {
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
        } finally {
            runCatching { file.delete() }
        }
    }

    private fun buildCacheKey(text: String, voiceId: String, model: String): String =
        "${ElysiaVoiceClient.cleanForSpeech(text)}::${voiceId.trim()}::${model.trim()}"

    private companion object {
        val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}
