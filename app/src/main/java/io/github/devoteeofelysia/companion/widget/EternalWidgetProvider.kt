package io.github.devoteeofelysia.companion.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.MainActivity
import io.github.devoteeofelysia.companion.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Eternal 4×2 手机主屏水晶小组件：
 * 不用打开 App 即可一眼查看下一节课、最近流光日程、今日专注时长与爱莉今日一言。
 */
class EternalWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgets(context, appWidgetManager, appWidgetIds)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val DAILY_QUOTES = listOf(
            "清晨的风很轻柔呢，今天也要闪闪发光地度过哦♪",
            "午后的阳光正好呢，接下来的课程也一起加油吧♪",
            "认真对待每一件小事的人，本身就像花朵一样耀眼呀♪",
            "累了就抬头看看窗外的云，爱莉一直在这里陪着你呢♪",
            "把今天好好走完，明天的星光也会温柔地迎接你的♪",
            "每一次小小的坚持，都会在不知不觉间开出漂亮的花哦♪",
        )

        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, EternalWidgetProvider::class.java))
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.IO).launch {
                runCatching { updateWidgets(context, mgr, ids) }
            }
        }

        private suspend fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val app = context.applicationContext as? CompanionApp ?: return
            val today = LocalDate.now()
            val nowTime = LocalTime.now()
            val campusCfg = app.container.campusPrefs.config.value
            val weekNum = campusCfg.currentWeek(today)
            val isOdd = weekNum % 2 == 1
            val dowLabel = when (today.dayOfWeek) {
                DayOfWeek.MONDAY -> "周一"
                DayOfWeek.TUESDAY -> "周二"
                DayOfWeek.WEDNESDAY -> "周三"
                DayOfWeek.THURSDAY -> "周四"
                DayOfWeek.FRIDAY -> "周五"
                DayOfWeek.SATURDAY -> "周六"
                DayOfWeek.SUNDAY -> "周日"
            }

            val focusMin = app.container.studyStore.state.value.todayFocusMinutes
            val nowMin = nowTime.hour * 60 + nowTime.minute

            val nextCourse = runCatching {
                app.container.db.courseDao().listAll()
                    .filter { c ->
                        c.dayOfWeek == today.dayOfWeek.value &&
                            when (c.weekParity) {
                                1 -> isOdd
                                2 -> !isOdd
                                else -> true
                            }
                    }
                    .sortedBy { it.startHour * 60 + it.startMinute }
                    .firstOrNull { (it.endHour * 60 + it.endMinute) > nowMin }
            }.getOrNull()

            val nextDdl = runCatching {
                app.container.db.ddlDao().listPending().firstOrNull()
            }.getOrNull()

            val classTitle = if (nextCourse != null) {
                "下一节 · %02d:%02d %s".format(nextCourse.startHour, nextCourse.startMinute, nextCourse.name)
            } else {
                "今日课程已全部结束 ♪"
            }
            val classSub = if (nextCourse != null) {
                if (nextCourse.location.isNotBlank()) "@${nextCourse.location}" else "第 ${nextCourse.startPeriod}–${nextCourse.endPeriod} 节"
            } else {
                "打开时光课表查看整周"
            }

            val ddlTitle = if (nextDdl != null) "最近日程 · ${nextDdl.title}" else "流光日程全部清零 ♪"
            val ddlSub = if (nextDdl != null) {
                val remH = ((nextDdl.dueAt - System.currentTimeMillis()) / 3_600_000L)
                when {
                    remH <= 0L -> "已到期 · 抓紧收尾哦"
                    remH < 24L -> "仅剩 ${remH} 小时"
                    else -> "剩余 ${remH / 24} 天 ${remH % 24} 小时"
                }
            } else {
                "与手机日历保持同步"
            }

            val quoteIdx = (today.dayOfYear + nowTime.hour / 6) % DAILY_QUOTES.size
            val quote = DAILY_QUOTES[quoteIdx]

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                context,
                60_001,
                openIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

            appWidgetIds.forEach { widgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_eternal).apply {
                    setTextViewText(R.id.widget_header, "✿ Eternal · $dowLabel 第${weekNum}周")
                    setTextViewText(R.id.widget_focus, "今日专注 ${focusMin}m")
                    setTextViewText(R.id.widget_next_class_title, classTitle)
                    setTextViewText(R.id.widget_next_class_sub, classSub)
                    setTextViewText(R.id.widget_ddl_title, ddlTitle)
                    setTextViewText(R.id.widget_ddl_sub, ddlSub)
                    setTextViewText(R.id.widget_quote, quote)
                    setOnClickPendingIntent(R.id.widget_root, openPi)
                }
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
