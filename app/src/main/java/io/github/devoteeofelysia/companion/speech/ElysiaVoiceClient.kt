package io.github.devoteeofelysia.companion.speech

import android.content.Context
import android.media.MediaPlayer
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
 * 爱莉音色（02A 多参考纯净融合）：
 * - 按安全短句预合成，整条回复结束后拼接句间呼吸静音一次播完；
 * - 统一使用 speed_factor = 1.0 原生无失真合成；
 * - 内置单任务互斥锁（正在合成/朗读期间忽略重复点击重读，防止多次排队连读）；
 * - 缓存最近 12 条消息的完整 WAV，重读同一句秒播且与文本严格一致。
 */
class ElysiaVoiceClient(private val context: Context) {

    private sealed class Job {
        data class Begin(val session: Long, val cacheKey: String? = null) : Job()
        data class Segment(
            val session: Long,
            val text: String,
            val pauseAfterMs: Int,
            val baseUrl: String,
            val refPath: String,
            val promptText: String,
            val auxRefPaths: List<String>,
        ) : Job()
        data class End(
            val session: Long,
            val cacheKey: String?,
            val onReady: () -> Unit,
            val onError: (Throwable) -> Unit,
        ) : Job()
        data class PlayCached(
            val wav: ByteArray,
            val onReady: () -> Unit,
            val onError: (Throwable) -> Unit,
        ) : Job()
    }

    private data class ChunkItem(val wav: ByteArray, val pauseAfterMs: Int)

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<Job>(Channel.UNLIMITED)
    private val buffers = mutableMapOf<Long, MutableList<ChunkItem>>()

    // 最近 12 条完整语音的轻量 LRU 缓存（按完整文本 + 语音配置区分）
    private val wavCache = object : LinkedHashMap<String, ByteArray>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?): Boolean {
            return size > 12
        }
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
            for (job in queue) {
                val gen = generation
                when (job) {
                    is Job.Begin -> {
                        buffers.remove(job.session)
                        setBusy(true)
                    }

                    is Job.Segment -> {
                        val bytes = runCatching {
                            synthesize(job.text, job.baseUrl, job.refPath, job.promptText, job.auxRefPaths)
                        }.getOrNull() ?: continue
                        if (gen != generation) continue
                        buffers.getOrPut(job.session) { mutableListOf() }
                            .add(ChunkItem(bytes, job.pauseAfterMs))
                    }

                    is Job.End -> {
                        try {
                            val chunks = buffers.remove(job.session).orEmpty()
                            if (chunks.isEmpty()) {
                                job.onError(IOException("没有可播放的音频"))
                                continue
                            }
                            val wav = if (chunks.size == 1) chunks.first().wav else concatWavs(chunks)
                            if (gen != generation) continue
                            if (!job.cacheKey.isNullOrBlank()) {
                                synchronized(wavCache) { wavCache[job.cacheKey] = wav }
                            }
                            runCatching { job.onReady() }
                            runCatching { playBlocking(wav) }
                        } finally {
                            if (gen == generation) setBusy(false)
                        }
                    }

                    is Job.PlayCached -> {
                        try {
                            if (gen != generation) continue
                            runCatching { job.onReady() }
                            runCatching { playBlocking(job.wav) }
                        } catch (t: Throwable) {
                            runCatching { job.onError(t) }
                        } finally {
                            if (gen == generation) setBusy(false)
                        }
                    }
                }
            }
        }
    }

    fun beginSession(session: Long) {
        setBusy(true)
        queue.trySend(Job.Begin(session))
    }

    fun addSegment(
        session: Long,
        text: String,
        baseUrl: String,
        refPath: String,
        promptText: String,
        auxRefPaths: List<String> = emptyList(),
        pauseAfterMs: Int = 220,
    ) {
        val clean = cleanForSpeech(text)
        if (clean.isEmpty()) return
        queue.trySend(Job.Segment(session, clean, pauseAfterMs, baseUrl, refPath, promptText, auxRefPaths))
    }

    fun endSession(
        session: Long,
        onReady: () -> Unit,
        onError: (Throwable) -> Unit,
        fullTextForCache: String? = null,
        baseUrl: String = "",
        refPath: String = "",
        promptText: String = "",
        auxRefPaths: List<String> = emptyList(),
    ) {
        val key = fullTextForCache?.takeIf { it.isNotBlank() }?.let {
            buildCacheKey(it, baseUrl, refPath, promptText, auxRefPaths)
        }
        queue.trySend(Job.End(session, key, onReady, onError))
    }

    /**
     * 长按重读或设置试听：
     * 若当前正在合成或播放中，直接返回 false 忽略本次点击（防连点排队连读）；
     * 若命中最近语音缓存，则直接秒播；否则按智能短句分块合成并缓存。
     */
    fun speak(
        text: String,
        baseUrl: String,
        refPath: String,
        promptText: String,
        auxRefPaths: List<String> = emptyList(),
        onStart: () -> Unit = {},
        onError: (Throwable) -> Unit,
    ): Boolean {
        if (!busyFlag.compareAndSet(false, true)) {
            return false
        }
        _isBusy.value = true

        val key = buildCacheKey(text, baseUrl, refPath, promptText, auxRefPaths)
        val cached = synchronized(wavCache) { wavCache[key] }
        if (cached != null) {
            queue.trySend(Job.PlayCached(cached, onStart, onError))
            return true
        }

        val chunks = splitForSpeechSmart(text)
        if (chunks.isEmpty()) {
            setBusy(false)
            return false
        }

        val session = System.nanoTime()
        queue.trySend(Job.Begin(session, key))
        chunks.forEach { (chunkText, pauseMs) ->
            queue.trySend(
                Job.Segment(session, chunkText, pauseMs, baseUrl, refPath, promptText, auxRefPaths)
            )
        }
        queue.trySend(Job.End(session, key, onStart, onError))
        return true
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
        setBusy(false)
    }

    private fun buildCacheKey(
        text: String,
        baseUrl: String,
        refPath: String,
        promptText: String,
        auxRefPaths: List<String>,
    ): String = listOf(
        cleanForSpeech(text),
        baseUrl.trimEnd('/'),
        refPath,
        promptText,
        auxRefPaths.joinToString("|"),
    ).joinToString("::")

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
            put("speed_factor", 1.0)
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

    // ---- wav 拼接（支持段间插入自然呼吸静音） ----

    private data class WavParts(val fmtChunk: ByteArray, val byteRate: Int, val pcm: ByteArray)

    private fun concatWavs(items: List<ChunkItem>): ByteArray {
        val parsed = items.mapNotNull { item ->
            parseWav(item.wav)?.let { it to item.pauseAfterMs }
        }
        if (parsed.isEmpty()) return items.first().wav
        val fmt = parsed.first().first.fmtChunk
        val byteRate = parsed.first().first.byteRate.coerceAtLeast(32000)
        val pcm = ByteArrayOutputStream()
        parsed.forEachIndexed { idx, (part, pauseMs) ->
            pcm.write(part.pcm)
            if (idx < parsed.lastIndex && pauseMs > 0) {
                val silenceBytes = ((byteRate.toLong() * pauseMs) / 1000L).toInt().let { it - (it and 1) }
                if (silenceBytes > 0) pcm.write(ByteArray(silenceBytes))
            }
        }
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
        var byteRate = 64000
        while (index + 8 <= bytes.size) {
            val id = String(bytes, index, 4, Charsets.US_ASCII)
            val size = leIntValue(bytes, index + 4)
            if (size < 0 || index + 8 + size > bytes.size) return null
            if (id == "fmt ") {
                fmt = bytes.copyOfRange(index, index + 8 + size)
                if (size >= 12) {
                    byteRate = leIntValue(bytes, index + 16)
                }
            } else if (id == "data") {
                val fmtChunk = fmt ?: return null
                return WavParts(fmtChunk, byteRate, bytes.copyOfRange(index + 8, index + 8 + size))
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

    companion object {
        private val JSON = Json { encodeDefaults = true }
        private val CONTENT_CHAR_REGEX = Regex("[\\u4e00-\\u9fffA-Za-z0-9]")

        fun cleanForSpeech(raw: String): String = raw
            .replace(Regex("<[^>]+>"), "")
            .replace(Regex("（[^）]{1,18}）"), "")
            .replace(Regex("\\([^)]{1,18}\\)"), "")
            .replace(Regex("[♪♫～~*]+"), "")
            .replace(Regex("…+|\\.{3,}"), "…")
            .replace(Regex("——+"), "，")
            .replace(Regex("[\\t ]+"), " ")
            .trim()

        /**
         * 通用防漏句 + 引号原子保护智能分句器（与实测通过的桌面 v3 分块策略完全一致）：
         * 1) 引号内引语绝不割裂；
         * 2) 单句超过 26 字才按次级停顿拆分，且不切出 <3 个有效字的碎片；
         * 3) 含引号的块适度放宽到 34 字以保持完整语境。
         * 返回 List<Pair<分段文本, 段后停顿毫秒>>。
         */
        fun splitForSpeechSmart(raw: String, maxLen: Int = 26): List<Pair<String, Int>> {
            val clean = cleanForSpeech(raw)
            if (clean.isEmpty()) return emptyList()

            val sentences = mutableListOf<String>()
            val buf = StringBuilder()
            var inQuote = false
            for (ch in clean) {
                if (ch == '\n' && buf.isEmpty()) continue
                if (ch == '“' || ch == '「') inQuote = true
                else if (ch == '”' || ch == '」') inQuote = false
                buf.append(ch)
                if (!inQuote && ch in "。！？!?\n") {
                    val s = buf.toString().trim()
                    if (s.isNotEmpty()) sentences.add(s)
                    buf.clear()
                }
            }
            if (buf.isNotEmpty()) {
                val s = buf.toString().trim()
                if (s.isNotEmpty()) sentences.add(s)
            }

            val chunks = mutableListOf<Pair<String, Int>>()
            for (sent in sentences) {
                if (!CONTENT_CHAR_REGEX.containsMatchIn(sent)) continue
                if (sent.length <= maxLen) {
                    chunks.add(sent to 280)
                    continue
                }

                val subParts = mutableListOf<String>()
                val subBuf = StringBuilder()
                var inQ = false
                for (ch in sent) {
                    if (ch == '“' || ch == '「') inQ = true
                    else if (ch == '”' || ch == '」') inQ = false
                    subBuf.append(ch)
                    if (!inQ && ch in "；;，,、") {
                        val part = subBuf.toString().trim()
                        if (CONTENT_CHAR_REGEX.findAll(part).count() >= 3) {
                            subParts.add(part)
                            subBuf.clear()
                        }
                    }
                }
                if (subBuf.isNotEmpty()) {
                    val part = subBuf.toString().trim()
                    if (CONTENT_CHAR_REGEX.containsMatchIn(part)) {
                        if (subParts.isEmpty() || CONTENT_CHAR_REGEX.findAll(part).count() >= 3) {
                            subParts.add(part)
                        } else {
                            subParts[subParts.lastIndex] = subParts.last() + part
                        }
                    }
                }

                var cur = ""
                for (p in subParts) {
                    val limit = if ('“' in cur || '“' in p || '「' in cur || '「' in p) 34 else maxLen
                    if (cur.isEmpty()) {
                        cur = p
                    } else if (cur.length + p.length <= limit) {
                        cur += p
                    } else {
                        chunks.add(cur to 140)
                        cur = p
                    }
                }
                if (cur.isNotEmpty()) {
                    chunks.add(cur to 280)
                }
            }
            return chunks
        }
    }
}
