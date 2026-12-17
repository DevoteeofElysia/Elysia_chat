package io.github.devoteeofelysia.companion.data.memory

import io.github.devoteeofelysia.companion.data.db.DdlDao
import io.github.devoteeofelysia.companion.data.db.FactDao
import io.github.devoteeofelysia.companion.data.db.SummaryDao
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 把记忆与近期未完成学业 DDL 拼成注入块。默认预算 1200 字符，超了优先砍情景记忆、再砍旧摘要。
 */
class MemoryInjector(
    private val factDao: FactDao,
    private val summaryDao: SummaryDao,
    private val ddlDao: DdlDao? = null,
) {
    private val dayFormat = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)

    suspend fun build(query: String, maxChars: Int = 1200): String {
        val now = System.currentTimeMillis()
        val upcomingDdls = runCatching {
            ddlDao?.upcoming(now + 7L * 86_400_000L, 6).orEmpty()
        }.getOrDefault(emptyList())
        val facts = factDao.active(now, 20)
        val recent = summaryDao.recent(3)
        val hitFacts = if (query.isNotBlank()) factDao.search(query, now, 5) else emptyList()
        val hitSummaries = if (query.isNotBlank()) summaryDao.search(query, 3) else emptyList()

        val injectedFactIds = facts.map { it.id }.toSet()
        val injectedSummaryIds = recent.map { it.id }.toSet()

        val extraFacts = hitFacts.filter { it.id !in injectedFactIds }
        val extraSummaries = hitSummaries.filter { it.id !in injectedSummaryIds }

        val sb = StringBuilder()
        if (upcomingDdls.isNotEmpty()) {
            sb.appendLine("【未来 7 天学业 DDL】")
            upcomingDdls.forEach { d ->
                val c = if (d.course.isNotBlank()) "[${d.course}] " else ""
                sb.appendLine("- $c${d.title}（截止 ${dayFormat.format(Date(d.dueAt))}）")
            }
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
