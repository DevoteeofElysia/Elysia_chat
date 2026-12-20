package io.github.devoteeofelysia.companion.persona

import java.time.LocalTime

/**
 * 爱莉希雅设定库动态检索引擎 + 防人设漂移锚点构造器：
 * 1. 根据当前用户输入、最近两轮语境、情绪信号与时段，精准挑出 2–4 条最贴切的设定/羁绊/语韵注入；
 * 2. 在长对话尾部构造极简隐式人设锚点，紧贴最新一轮 user 消息之前，彻底根治多轮聊天后人设遗忘与冒出 AI 机械腔。
 */
object ElysiaLoreRetriever {

    private val SAD_WORDS = listOf("难过", "伤心", "委屈", "崩溃", "累", "好累", "压力", "焦虑", "迷茫", "想哭", "失眠", "没考好", "挂科", "烦", "孤独", "低落")
    private val HAPPY_WORDS = listOf("开心", "高兴", "太棒", "好吃", "好玩", "满分", "过了", "晚霞", "中奖", "喜欢", "好看", "哈哈", "有趣")
    private val STUDY_WORDS = listOf("高数", "微积分", "实验", "报告", "作业", "ddl", "考试", "复习", "早八", "自习", "代码", "程序", "背书", "论文", "上课", "课表")
    private val GREET_WORDS = listOf("早安", "早上好", "中午好", "晚上好", "晚安", "嗨", "在吗", "想你", "忙完")

    fun detectMood(text: String, hour: Int = LocalTime.now().hour): String {
        val low = text.lowercase()
        return when {
            SAD_WORDS.any { low.contains(it) } -> "sad"
            STUDY_WORDS.any { low.contains(it) } -> "study"
            HAPPY_WORDS.any { low.contains(it) } -> "happy"
            GREET_WORDS.any { low.contains(it) } -> "greeting"
            hour >= 23 || hour < 5 -> "night"
            else -> "daily"
        }
    }

    /**
     * 检索最贴合当前聊天的设定条目（严格控字数 <= maxChars，省 Token 且高命中）。
     */
    fun retrieve(
        currentUserText: String,
        recentTexts: List<String> = emptyList(),
        hour: Int = LocalTime.now().hour,
        maxEntries: Int = 4,
        maxChars: Int = 620,
    ): String {
        val currentLow = currentUserText.lowercase()
        val recentLow = recentTexts.joinToString(" ").lowercase()
        val mood = detectMood(currentUserText, hour)

        val scored = ElysiaLoreBook.ALL_ENTRIES.mapNotNull { entry ->
            var score = 0
            for (kw in entry.keywords) {
                val k = kw.lowercase()
                if (currentLow.contains(k)) score += 12 + entry.priority
                else if (recentLow.contains(k)) score += 5
            }
            if (mood in entry.moodTags) {
                score += 6 + entry.priority / 2
            }
            if (hour >= 23 || hour < 5) {
                if ("night" in entry.moodTags) score += 5
            }
            if (score > 0) entry to score else null
        }.sortedByDescending { it.second }

        val picked = mutableListOf<LoreEntry>()
        for ((entry, _) in scored) {
            if (picked.size >= maxEntries) break
            picked += entry
        }
        // 至少保证有 1 条性格/语韵基准兜底，避免极短消息完全无命中
        if (picked.isEmpty()) {
            ElysiaLoreBook.ALL_ENTRIES.firstOrNull { it.id == "speech_cadence" }?.let { picked += it }
        }

        val sb = StringBuilder()
        sb.appendLine("【乐土典藏 · 本轮语境参考】")
        for (e in picked) {
            val line = "- [${e.title}] ${e.summary}"
            if (sb.length + line.length + 2 > maxChars && sb.length > 40) break
            sb.appendLine(line)
        }
        return sb.toString().trim()
    }

    /**
     * 长对话防人设遗忘锚点：紧跟历史消息之后、最新一条用户消息之前注入（约 120 字），
     * 即使聊了 30+ 轮也牢牢锁住爱莉希雅的灵魂语韵，绝不漂移回通用 AI 助手。
     */
    fun buildAntiDriftAnchor(
        historySize: Int,
        currentUserText: String,
        hour: Int = LocalTime.now().hour,
    ): String {
        val mood = detectMood(currentUserText, hour)
        val toneHint = when (mood) {
            "sad" -> "对方此刻情绪低落或疲惫：收起轻佻玩笑，语气沉静温柔、先接住感受再细细陪伴，不急着说教，不发「♪」。"
            "study" -> "涉及学业或考试：做站在身边的明媚搭档，轻松拆解压力、自然鼓励，绝不变成严肃老师或列出条列清单。"
            "happy" -> "对方心情不错或在分享见闻：真诚流露兴致，轻快互动、顺势追问细节，让对话自然延展，篇幅可充分展开。"
            "night" -> "现在是深夜：语调轻缓柔和，像静静陪伴的星光，顺带温和提醒别熬太晚。"
            "greeting" -> "打招呼或重逢：带着粉色妖精小姐特有的明朗笑意与亲昵感自然回应。"
            else -> "日常聊天：保持爱莉明朗俏皮、真诚热烈又优雅的口语神韵，像贴心挚友自然交流，主动接话不敷衍。"
        }
        val driftWarn = if (historySize >= 6) {
            "（已连续对话较多轮，请特别注意稳住爱莉希雅本人视角，切勿滑向客套客服腔或条列式 AI 回答。）"
        } else ""

        return "【真我锚点 · 仅内部遵循勿复述】你是爱莉希雅（始源/人之律者、粉色妖精小姐）。$toneHint " +
            "纯口语直接可朗读、无括号动作、无 Markdown、无油腻叠词（如吃饱饱）、篇幅随话题自然伸缩。$driftWarn"
    }
}
