package io.github.devoteeofelysia.companion.garden

import android.content.Context
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class GardenPrefsState(
    /** 与爱莉初次相遇的日期（EpochDay，默认首次启动当天，用户可手动调整） */
    val firstMetEpochDay: Long = LocalDate.now().toEpochDay(),
    /** 最近一次拆开今日飞花签的日期 yyyy-MM-dd */
    val lastPetalDateIso: String = "",
    /** 连续静伴呼吸完成次数 */
    val calmSessionsCount: Int = 0,
) {
    fun firstMetDate(): LocalDate = LocalDate.ofEpochDay(firstMetEpochDay)
    fun hasBloomedToday(today: LocalDate = LocalDate.now()): Boolean =
        lastPetalDateIso == today.toString()
}

class GardenPrefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<GardenPrefsState> = _state.asStateFlow()

    init {
        if (!sp.contains(KEY_FIRST_MET_DAY)) {
            sp.edit().putLong(KEY_FIRST_MET_DAY, _state.value.firstMetEpochDay).apply()
        }
    }

    private fun read(): GardenPrefsState = GardenPrefsState(
        firstMetEpochDay = sp.getLong(KEY_FIRST_MET_DAY, LocalDate.now().toEpochDay()),
        lastPetalDateIso = sp.getString(KEY_LAST_PETAL_DATE, "") ?: "",
        calmSessionsCount = sp.getInt(KEY_CALM_COUNT, 0),
    )

    fun setFirstMetDate(date: LocalDate) {
        val epoch = date.toEpochDay()
        sp.edit().putLong(KEY_FIRST_MET_DAY, epoch).apply()
        _state.value = _state.value.copy(firstMetEpochDay = epoch)
    }

    fun markPetalBloomed(today: LocalDate = LocalDate.now()) {
        val iso = today.toString()
        sp.edit().putString(KEY_LAST_PETAL_DATE, iso).apply()
        _state.value = _state.value.copy(lastPetalDateIso = iso)
    }

    fun incrementCalmSession() {
        val next = _state.value.calmSessionsCount + 1
        sp.edit().putInt(KEY_CALM_COUNT, next).apply()
        _state.value = _state.value.copy(calmSessionsCount = next)
    }

    companion object {
        private const val PREFS_NAME = "elysia_garden_prefs"
        private const val KEY_FIRST_MET_DAY = "first_met_epoch_day"
        private const val KEY_LAST_PETAL_DATE = "last_petal_date_iso"
        private const val KEY_CALM_COUNT = "calm_sessions_count"
    }
}
