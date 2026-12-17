package io.github.devoteeofelysia.companion.campus

data class ParsedExpense(
    val amount: Double,
    val category: String,
    val note: String,
)

/**
 * 聊天式极简记账识别器：
 * 从用户自然对话中捕捉明确发生的消费（如“食堂吃麻辣香锅花了26块”“打车18.5元”），
 * 自动过滤问价/假设/预算讨论，避免误记。
 */
object ExpenseParser {

    private val IGNORE_PATTERNS = listOf(
        "多少钱", "要花多少", "大概要", "预计", "预算", "如果", "打算买", "想买", "要不要买", "值不值",
        "奖学金", "生活费发", "工资", "赚了", "收了", "退了", "退款",
    )

    private val SPEND_VERBS = listOf(
        "花了", "花掉", "花去", "消费", "付了", "付款", "买了", "充值", "充了", "吃了", "喝了", "打了", "打车",
        "点了个", "点了杯", "点了份", "外卖", "请客", "刷了", "扣了", "交了", "花了差不多", "一共", "共计",
    )

    private val AMOUNT_REGEX = Regex(
        "(?:花了|花掉|消费|付了|买了|充了|刷了|扣了|交了|一共|共计|¥|￥)?\\s*(\\d+(?:\\.\\d{1,2})?)\\s*(?:块钱|块|元|rmb|RMB|r|R)(?![a-zA-Z0-9])"
    )
    private val YUAN_PREFIX_REGEX = Regex("(?:¥|￥)\\s*(\\d+(?:\\.\\d{1,2})?)")

    fun parse(text: String): ParsedExpense? {
        val raw = text.trim()
        if (raw.length < 3 || raw.length > 160) return null
        if (raw.startsWith("【拍题识图")) return null
        if (raw.endsWith("?") || raw.endsWith("？")) return null
        if (IGNORE_PATTERNS.any { raw.contains(it) }) return null

        val hasSpendSignal = SPEND_VERBS.any { raw.contains(it) } ||
            raw.contains("¥") || raw.contains("￥") ||
            raw.contains("食堂") || raw.contains("奶茶") || raw.contains("咖啡") || raw.contains("打车")
        if (!hasSpendSignal) return null

        val match = AMOUNT_REGEX.find(raw) ?: YUAN_PREFIX_REGEX.find(raw) ?: return null
        val amount = match.groupValues[1].toDoubleOrNull() ?: return null
        if (amount <= 0.0 || amount > 50_000.0) return null

        val category = inferCategory(raw)
        val note = extractNote(raw, match.value, category)
        return ParsedExpense(amount = amount, category = category, note = note)
    }

    private fun inferCategory(s: String): String = when {
        listOf("奶茶", "咖啡", "瑞幸", "星巴克", "蜜雪", "霸王茶姬", "可乐", "水", "果汁", "饮品").any { s.contains(it) } -> "饮品"
        listOf("食堂", "饭", "面", "麻辣", "烧烤", "火锅", "外卖", "早餐", "午饭", "晚饭", "夜宵", "吃", "汉堡", "饺子", "水果", "零食").any { s.contains(it) } -> "餐饮"
        listOf("打车", "滴滴", "地铁", "公交", "高铁", "火车", "机票", "单车", "骑车", "车费", "路费").any { s.contains(it) } -> "出行"
        listOf("书", "打印", "复印", "教材", "文具", "笔", "本子", "报名费", "考试", "资料", "课").any { s.contains(it) } -> "学习"
        listOf("电影", "游戏", "充值", "皮肤", "门票", "KTV", "剧本杀", "音乐", "手办", "周边").any { s.contains(it) } -> "娱乐"
        listOf("洗发", "纸巾", "洗衣", "牙膏", "生活用品", "日用", "理发", "话费", "流量", "电费", "水费", "饭卡", "快递", "药").any { s.contains(it) } -> "日用"
        else -> "其他"
    }

    private fun extractNote(raw: String, matchedAmount: String, category: String): String {
        val cleaned = raw
            .replace(matchedAmount, "")
            .replace(Regex("^(今天|刚才|刚刚|刚|中午|晚上|早上|下午|顺手|我|在)+"), "")
            .replace(Regex("(花了|花掉|付了|一共|共计|差不多|左右)$"), "")
            .replace(Regex("[，。！？,.!\\s]+"), " ")
            .trim()
        return cleaned.take(18).ifBlank { "${category}消费" }
    }

    fun categoryIcon(category: String): String = when (category) {
        "餐饮" -> "🍜"
        "饮品" -> "🧋"
        "出行" -> "🚇"
        "学习" -> "📚"
        "娱乐" -> "🎮"
        "日用" -> "🧴"
        else -> "✿"
    }
}
