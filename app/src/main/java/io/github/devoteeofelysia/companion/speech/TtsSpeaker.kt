package io.github.devoteeofelysia.companion.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

/**
 * 系统 TTS 封装：离线、免费、不联网。
 * 有些机器（比如 vivo）装了 TTS 服务但没设默认引擎，这里在初始化失败时自动挑一个可用引擎重试。
 */
class TtsSpeaker(context: Context) {

    private val appContext = context.applicationContext
    private var ready = false
    private var failed = false
    private var triedFallback = false
    private var pending: String? = null
    private var engine: TextToSpeech? = null

    private val listener = TextToSpeech.OnInitListener { status ->
        if (status == TextToSpeech.SUCCESS) {
            ready = true
            failed = false
            runCatching {
                val result = engine?.setLanguage(Locale.SIMPLIFIED_CHINESE)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine?.setLanguage(Locale.CHINA)
                }
                engine?.language = Locale.SIMPLIFIED_CHINESE
                engine?.setSpeechRate(1.04f)
                engine?.setPitch(1.12f)
            }
            Log.d(TAG, "tts ready, engine=${engine?.defaultEngine}")
            pending?.let { text ->
                pending = null
                speak(text)
            }
        } else if (!triedFallback) {
            triedFallback = true
            val fallback = runCatching { engine?.engines?.firstOrNull()?.name }.getOrNull()
            Log.w(TAG, "tts init failed, fallback engine=$fallback")
            if (fallback != null) {
                createEngine(fallback)
            } else {
                failed = true
            }
        } else {
            failed = true
            Log.w(TAG, "tts init failed permanently")
        }
    }

    init {
        createEngine(null)
    }

    private fun createEngine(name: String?) {
        runCatching { engine?.shutdown() }
        engine = runCatching {
            if (name == null) {
                TextToSpeech(appContext, listener)
            } else {
                TextToSpeech(appContext, listener, name)
            }
        }.getOrNull()
        if (engine == null) failed = true
    }

    val available: Boolean get() = !failed

    fun speak(raw: String) = speakChunk(raw, flush = true)

    /** 流式朗读：按句追加到播放队列，flush=true 时清掉正在播的。 */
    fun speakChunk(raw: String, flush: Boolean = false) {
        val text = clean(raw)
        if (text.isEmpty() || text.none { it.isLetterOrDigit() }) return
        if (!ready) {
            pending = text
            Log.d(TAG, "queued until ready: ${text.take(20)}")
            return
        }
        Log.d(TAG, "speak: ${text.take(20)}")
        runCatching {
            if (flush) engine?.stop()
            val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine?.speak(text, mode, null, "elysia")
        }.onFailure { Log.w(TAG, "speak failed", it) }
    }

    fun stop() {
        pending = null
        runCatching { engine?.stop() }
    }

    private fun clean(raw: String): String = raw
        .replace(Regex("<sticker:\\w+>"), "")
        .replace("<msg>", "，")
        .replace("\n", "，")
        .replace(Regex("，{2,}"), "，")
        .trim('，', ' ', '　')

    private companion object {
        const val TAG = "ElysiaTts"
    }
}
