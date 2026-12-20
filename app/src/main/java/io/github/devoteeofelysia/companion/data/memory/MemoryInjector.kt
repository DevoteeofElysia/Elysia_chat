package io.github.devoteeofelysia.companion.data.memory

import io.github.devoteeofelysia.companion.campus.LifeGuardPrefs
import io.github.devoteeofelysia.companion.data.db.DdlDao
import io.github.devoteeofelysia.companion.data.db.ElysiaLetterDao
import io.github.devoteeofelysia.companion.data.db.ExpenseDao
import io.github.devoteeofelysia.companion.data.db.FactDao
import io.github.devoteeofelysia.companion.data.db.SpecialDayDao
import io.github.devoteeofelysia.companion.data.db.SummaryDao
import io.github.devoteeofelysia.companion.garden.GardenLogic
import io.github.devoteeofelysia.companion.garden.GardenPrefs
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.YearMonth
import java.util.Date
import java.util.Locale

/**
 * 把记忆、重要约定纪念日、近期未完成流光日程与本月生活费余粮拼成静默背景参考。默认预算 1200 字符。
 */
class MemoryInjector(
    private val factDao: FactDao,
    private val summaryDao: SummaryDao,
    private val ddlDao: DdlDao? = null,
    private val expenseDao: ExpenseDao? = null,
    private val lifeGuardPrefs: LifeGuardPrefs? = null,
    private val specialDayDao: SpecialDayDao? = null,
    private val letterDao: ElysiaLetterDao? = null,
    private val gardenPrefs: GardenPrefs? = null,
) {
    private val dayFormat = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)

    suspend fun build(query: String, maxChars: Int = 1200): String {
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        val upcomingDdls = runCatching {
            ddlDao?.upcoming(now + 7L * 86_400_000L, 6).orEmpty()
        }.getOrDefault(emptyList())
        val monthSpent = runCatching {
            expenseDao?.monthTotal(YearMonth.now().toString()) ?: 0.0
        }.getOrDefault(0.0)
        val lifeCfg = lifeGuardPrefs?.config?.value
        val nearSpecialDays = runCatching {
            val all = specialDayDao?.listAll().orEmpty()
            GardenLogic.sortSpecialDays(all, today).filter { !it.isPastOnce && it.daysUntil <= 7L }.take(3)
        }.getOrDefault(emptyList())
        val unlockedLetters = runCatching {
            letterDao?.listUnlockedUnread(now).orEmpty().take(2)
        }.getOrDefault(emptyList())
        val metDays = gardenPrefs?.state?.value?.let { GardenLogic.daysSinceMet(it.firstMetDate(), today) }

        val facts = factDao.active(now, 20)
        val recent = summaryDao.recent(3)
        val hitFacts = if (query.isNotBlank()) factDao.search(query, now, 5) else emptyList()
        val hitSummaries = if (query.isNotBlank()) summaryDao.search(query, 3) else emptyList()

        val injectedFactIds = facts.map { it.id }.toSet()
        val injectedSummaryIds = recent.map { it.id }.toSet()

        val extraFacts = hitFacts.filter { it.id !in injectedFactIds }
        val extraSummaries = hitSummaries.filter { it.id !in injectedSummaryIds }

        val sb = StringBuilder()
        if (nearSpecialDays.isNotEmpty() || unlockedLetters.isNotEmpty() || (metDays != null && metDays in setOf(7L, 30L, 50L, 100L, 200L, 365L))) {
            sb.appendLine("【珍贵约定与庭院近况（自然记在心上，不要像系统播报）】")
            if (metDays != null && metDays in setOf(7L, 30L, 50L, 100L, 200L, 365L)) {
                sb.appendLine("- 今天是与你相遇的第 $metDays 天纪念日")
            }
            nearSpecialDays.forEach { st ->
                val whenStr = if (st.isToday) "就是今天！" else "还有 ${st.daysUntil} 天"
                sb.appendLine("- ${st.entity.title}（$whenStr）")
            }
            unlockedLetters.forEach { lt ->
                sb.appendLine("- 飞花信箱里有一封《${lt.title}》已经到约定解封日，等待对方去拆封")
            }
        }
        if (upcomingDdls.isNotEmpty()) {
            sb.appendLine("【未来 7 天流光日程】")
            upcomingDdls.forEach { d ->
                val c = if (d.course.isNotBlank()) "[${d.course}] " else ""
                sb.appendLine("- $c${d.title}（截止 ${dayFormat.format(Date(d.dueAt))}）")
            }
        }
        if (monthSpent > 0.0 && lifeCfg != null) {
            val daily = lifeCfg.remainingDailyAllowance(monthSpent)
            sb.appendLine(
                "【本月生活费概况】已花费 %.1f / %.0f 元，剩余日均可用 %.1f 元（如用户聊到花销或快超支时可温柔关心）。"
                    .format(monthSpent, lifeCfg.monthlyBudgetYuan, daily)
            )
        }
        if (facts.isNotEmpty()) {
            sb.appendLine("【长期事实】")
            facts.forEach { f ->
                sb.appendLine("- ${f.subject} ${f.predicate} ${f.objectText}（确认于 ${dayFormat.format(Date(f.lastConfirmedAt))}）")
            }
        }
        if (recent.isNotEmpty()) {
            sb.appendLine("【近期摘要】")
            recent.forEach { s ->
                sb.appendLine("- ${dayFormat.format(Date(s.windowStart))}：${s.summaryText}")
            }
        }
        if (extraFacts.isNotEmpty() || extraSummaries.isNotEmpty()) {
            sb.appendLine("【情景记忆】")
            extraSummaries.forEach { sb.appendLine("- ${dayFormat.format(Date(it.windowStart))}：${it.summaryText}") }
            extraFacts.forEach { sb.appendLine("- ${it.subject} ${it.predicate} ${it.objectText}") }
        }

        val text = sb.toString().trim()
        return if (text.length <= maxChars) text else text.take(maxChars) + "…"
    }
}
