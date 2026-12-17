package io.github.devoteeofelysia.companion.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsStore(private val context: Context) {

    val model: Flow<String> = context.dataStore.data.map { it[KEY_MODEL] ?: DEFAULT_MODEL }
    val dailyBudgetCny: Flow<Double> = context.dataStore.data.map { it[KEY_BUDGET] ?: DEFAULT_BUDGET }
    val notificationsEnabled: Flow<Boolean> = context.dataStore.data.map { it[KEY_NOTIFY] ?: true }
    val dndStartHour: Flow<Int> = context.dataStore.data.map { it[KEY_DND_START] ?: DEFAULT_DND_START }
    val dndEndHour: Flow<Int> = context.dataStore.data.map { it[KEY_DND_END] ?: DEFAULT_DND_END }
    val onboardingDone: Flow<Boolean> = context.dataStore.data.map { it[KEY_ONBOARDING] ?: false }
    val pendingGreeting: Flow<String?> = context.dataStore.data.map { it[KEY_PENDING_GREETING] }
    val ttsEnabled: Flow<Boolean> = context.dataStore.data.map { it[KEY_TTS] ?: false }
    val voiceMode: Flow<String> = context.dataStore.data.map { it[KEY_VOICE_MODE] ?: VOICE_SYSTEM }
    val voiceUrl: Flow<String> = context.dataStore.data.map { it[KEY_VOICE_URL] ?: DEFAULT_VOICE_URL }

    // 若仍保存着旧版录屏 ref_seg.wav 默认值，自动平滑迁移到 02A 纯净多参考方案
    val voiceRef: Flow<String> = context.dataStore.data.map { prefs ->
        val saved = prefs[KEY_VOICE_REF]
        if (saved.isNullOrBlank() || saved == LEGACY_VOICE_REF) DEFAULT_VOICE_REF else saved
    }
    val voicePrompt: Flow<String> = context.dataStore.data.map { prefs ->
        val saved = prefs[KEY_VOICE_PROMPT]
        val savedRef = prefs[KEY_VOICE_REF]
        if (saved.isNullOrBlank() || (saved == LEGACY_VOICE_PROMPT && (savedRef.isNullOrBlank() || savedRef == LEGACY_VOICE_REF))) {
            DEFAULT_VOICE_PROMPT
        } else {
            saved
        }
    }
    val voiceAuxRefs: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_VOICE_AUX_REFS] ?: DEFAULT_VOICE_AUX_REFS
    }
    val activeSessionId: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_ACTIVE_SESSION_ID]?.takeIf { it.isNotBlank() } ?: DEFAULT_SESSION_ID
    }
    val minimaxBaseUrl: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_MINIMAX_URL]?.takeIf { it.isNotBlank() } ?: DEFAULT_MINIMAX_URL
    }
    val minimaxVoiceId: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_MINIMAX_VOICE_ID]?.takeIf { it.isNotBlank() } ?: DEFAULT_MINIMAX_VOICE_ID
    }
    val minimaxModel: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_MINIMAX_MODEL]?.takeIf { it.isNotBlank() } ?: DEFAULT_MINIMAX_MODEL
    }
    val themeMode: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_THEME_MODE]?.takeIf { it.isNotBlank() } ?: THEME_SYSTEM
    }

    suspend fun setModel(value: String) {
        context.dataStore.edit { it[KEY_MODEL] = value }
    }

    suspend fun setDailyBudget(value: Double) {
        context.dataStore.edit { it[KEY_BUDGET] = value }
    }

    suspend fun setNotificationsEnabled(value: Boolean) {
        context.dataStore.edit { it[KEY_NOTIFY] = value }
    }

    suspend fun setDnd(startHour: Int, endHour: Int) {
        context.dataStore.edit {
            it[KEY_DND_START] = startHour
            it[KEY_DND_END] = endHour
        }
    }

    suspend fun setOnboardingDone(value: Boolean) {
        context.dataStore.edit { it[KEY_ONBOARDING] = value }
    }

    suspend fun setPendingGreeting(text: String?) {
        context.dataStore.edit { prefs ->
            if (text.isNullOrBlank()) prefs.remove(KEY_PENDING_GREETING) else prefs[KEY_PENDING_GREETING] = text
        }
    }

    suspend fun setTtsEnabled(value: Boolean) {
        context.dataStore.edit { it[KEY_TTS] = value }
    }

    suspend fun setVoiceMode(value: String) {
        context.dataStore.edit { it[KEY_VOICE_MODE] = value }
    }

    suspend fun setVoiceUrl(value: String) {
        context.dataStore.edit { it[KEY_VOICE_URL] = value }
    }

    suspend fun setVoiceRef(value: String) {
        context.dataStore.edit { it[KEY_VOICE_REF] = value }
    }

    suspend fun setVoicePrompt(value: String) {
        context.dataStore.edit { it[KEY_VOICE_PROMPT] = value }
    }

    suspend fun setVoiceAuxRefs(value: String) {
        context.dataStore.edit { it[KEY_VOICE_AUX_REFS] = value }
    }

    suspend fun setActiveSessionId(sessionId: String) {
        context.dataStore.edit { it[KEY_ACTIVE_SESSION_ID] = sessionId }
    }

    suspend fun setMiniMaxBaseUrl(value: String) {
        context.dataStore.edit { it[KEY_MINIMAX_URL] = value.trim() }
    }

    suspend fun setMiniMaxVoiceId(value: String) {
        context.dataStore.edit { it[KEY_MINIMAX_VOICE_ID] = value.trim() }
    }

    suspend fun setMiniMaxModel(value: String) {
        context.dataStore.edit { it[KEY_MINIMAX_MODEL] = value.trim() }
    }

    suspend fun setThemeMode(value: String) {
        context.dataStore.edit { it[KEY_THEME_MODE] = value }
    }

    suspend fun resetVoiceDefaultsTo02A() {
        context.dataStore.edit {
            it[KEY_VOICE_REF] = DEFAULT_VOICE_REF
            it[KEY_VOICE_PROMPT] = DEFAULT_VOICE_PROMPT
            it[KEY_VOICE_AUX_REFS] = DEFAULT_VOICE_AUX_REFS
        }
    }

    suspend fun stickerCount(date: String): Int {
        val prefs = context.dataStore.data.first()
        return if (prefs[KEY_STICKER_DATE] == date) prefs[KEY_STICKER_COUNT] ?: 0 else 0
    }

    suspend fun addStickers(date: String, count: Int) {
        context.dataStore.edit { prefs ->
            val current = if (prefs[KEY_STICKER_DATE] == date) prefs[KEY_STICKER_COUNT] ?: 0 else 0
            prefs[KEY_STICKER_DATE] = date
            prefs[KEY_STICKER_COUNT] = current + count
        }
    }

    companion object {
        const val DEFAULT_MODEL = "deepseek-flash"
        const val DEFAULT_BUDGET = 3.0
        const val DAILY_STICKER_LIMIT = 5
        const val DEFAULT_DND_START = 23
        const val DEFAULT_DND_END = 6
        const val VOICE_SYSTEM = "system"
        const val VOICE_ELYSIA = "elysia"
        const val VOICE_MINIMAX = "minimax"
        const val DEFAULT_VOICE_URL = "http://127.0.0.1:9880"
        const val DEFAULT_MINIMAX_URL = "https://api.minimaxi.com/v1"
        const val DEFAULT_MINIMAX_VOICE_ID = "elysia_02a_voice"
        const val DEFAULT_MINIMAX_MODEL = "speech-02-turbo"
        const val MINIMAX_MODEL_HD = "speech-02-hd"
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"

        const val LEGACY_VOICE_REF = "E:\\GPT-SoVITS\\ref\\ref_seg.wav"
        const val LEGACY_VOICE_PROMPT = "暂且就叫她乐土答案室吧，是不是很简单易懂的名字？"

        const val DEFAULT_VOICE_REF = "E:\\GPT-SoVITS\\ref\\elysia_02a\\main_official_debreathed.wav"
        const val DEFAULT_VOICE_PROMPT = "我还有好多好多话想对你说，就这样一直继续下去，好吗？"
        const val DEFAULT_VOICE_AUX_REFS =
            "E:\\GPT-SoVITS\\ref\\elysia_02a\\aux_01_debreathed.wav|E:\\GPT-SoVITS\\ref\\elysia_02a\\aux_02_debreathed.wav"
        const val DEFAULT_SESSION_ID = "default"

        fun parseAuxRefs(raw: String): List<String> =
            raw.split('|', '\n')
                .map { it.trim() }
                .filter { it.isNotEmpty() }

        private val KEY_MODEL = stringPreferencesKey("model")
        private val KEY_BUDGET = doublePreferencesKey("daily_budget_cny")
        private val KEY_STICKER_DATE = stringPreferencesKey("sticker_date")
        private val KEY_STICKER_COUNT = intPreferencesKey("sticker_count")
        private val KEY_NOTIFY = booleanPreferencesKey("notifications_enabled")
        private val KEY_DND_START = intPreferencesKey("dnd_start_hour")
        private val KEY_DND_END = intPreferencesKey("dnd_end_hour")
        private val KEY_ONBOARDING = booleanPreferencesKey("onboarding_done")
        private val KEY_PENDING_GREETING = stringPreferencesKey("pending_greeting")
        private val KEY_TTS = booleanPreferencesKey("tts_enabled")
        private val KEY_VOICE_MODE = stringPreferencesKey("voice_mode")
        private val KEY_VOICE_URL = stringPreferencesKey("voice_url")
        private val KEY_VOICE_REF = stringPreferencesKey("voice_ref")
        private val KEY_VOICE_PROMPT = stringPreferencesKey("voice_prompt")
        private val KEY_VOICE_AUX_REFS = stringPreferencesKey("voice_aux_refs")
        private val KEY_ACTIVE_SESSION_ID = stringPreferencesKey("active_session_id")
        private val KEY_MINIMAX_URL = stringPreferencesKey("minimax_url")
        private val KEY_MINIMAX_VOICE_ID = stringPreferencesKey("minimax_voice_id")
        private val KEY_MINIMAX_MODEL = stringPreferencesKey("minimax_model")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
    }
}
