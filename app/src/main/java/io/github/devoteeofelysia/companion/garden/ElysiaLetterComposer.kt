package io.github.devoteeofelysia.companion.garden

import io.github.devoteeofelysia.companion.AppContainer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.first

enum class LetterMood(val tag: String, val label: String, val hint: String) {
    TIRED("靠一靠", "最近有点累", "温柔接住疲惫，给对方松一口气的力量"),
    EXAM("考前打气", "考前/DDL 压力大", "明媚笃定地陪伴减压，相信对方一定能稳稳拿下"),
    PRAISE("夸夸信", "想被爱莉夸一夸", "真诚而具体地赞美对方认真生活的闪光点，带着爱莉的俏皮与偏爱"),
    NIGHT("星夜晚安", "睡前伴读", "夜色轻柔，像月光与花瓣一样安抚心绪、祝一夜好梦"),
    SURPRISE("飞花来信", "随便写点什么", "像在黄金庭院写给挚友的日常浪漫手札，分享好心情与思念"),
}

/**
 * 爱莉希雅亲笔信生成器（支持 DeepSeek 实时定制写信 + 离线高质感优雅兜底，绝不报错扫兴）。
 */
object ElysiaLetterComposer {

    private val dateFmt = DateTimeFormatter.ofPattern("yyyy年M月d日")

    /**
     * 请爱莉现在写一封专属来信。
     */
    suspend fun composeFreshLetter(
        container: AppContainer,
        mood: LetterMood,
        extraNote: String = "",
    ): Pair<String, String> {
        val defaultTitle = when (mood) {
            LetterMood.TIRED -> "累了的话，就先靠在我这边歇一会儿吧"
            LetterMood.EXAM -> "给正在全力奔赴的你"
            LetterMood.PRAISE -> "致闪闪发光的你的一封夸夸信 ♪"
            LetterMood.NIGHT -> "夜色温柔，把心事交给星光吧"
            LetterMood.SURPRISE -> "从飞花庭院寄出的一封小信 ♪"
        }

        if (container.keyVault.hasKey()) {
            val aiBody = runCatching {
                val model = container.settings.model.first()
                val memoryCtx = runCatching {
                    container.memoryInjector.build(mood.label + " " + extraNote, maxChars = 480)
                }.getOrDefault("")
                val focusMin = container.studyStore.state.value.todayFocusMinutes
                val streak = container.studyStore.state.value.streakDays

                val sys = """
你是爱莉希雅（崩坏3逐火十三英杰第Ⅱ席、始源/人之律者、粉色妖精小姐♪）。
现在你要给陪伴在身边的这位挚友亲手写一封可以珍藏在「飞花信箱」里的信（约 180–280 字）。
要求：
1. 纯文字书信口吻，自然流露爱莉明朗、温柔、通透又带着一点点浪漫俏皮的真挚神韵；
2. 禁止任何 Markdown 符号（不用星号、标题井号、列表），禁止括号动作描写，禁止 AI 客服腔与油腻低龄叠词（严禁吃饱饱/睡觉觉）；
3. 结合对方此刻的心情（${mood.label}：${mood.hint}）和生活近况自然落笔，不要生硬罗列数据；
4. 结尾自然落款，例如「永远向着美好绽放的爱莉希雅 ♪」（若安慰低落或深夜则不加「♪」）。
""".trimIndent()
                val userPrompt = buildString {
                    appendLine("主题心情：${mood.label}")
                    if (extraNote.isNotBlank()) appendLine("对方随手写下的一句话：$extraNote")
                    if (focusMin > 0 || streak > 0) {
                        appendLine("近期状态参考：今日专注 ${focusMin} 分钟，连续打卡 ${streak} 天。")
                    }
                    if (memoryCtx.isNotBlank()) {
                        appendLine("背景印象参考：\n$memoryCtx")
                    }
                    append("请直接写出这封信的正文（含温和开头称呼与结尾落款）。")
                }

                val (text, usage) = container.client.completeText(
                    model = model,
                    system = sys,
                    user = userPrompt,
                    temperature = 0.85,
                    maxTokens = 480,
                ).getOrThrow()
                container.chatRepository.recordUsage("letter", model, usage)
                text.trim().takeIf { it.length >= 30 }
            }.getOrNull()

            if (!aiBody.isNullOrBlank()) {
                return defaultTitle to aiBody
            }
        }

        return defaultTitle to offlineFreshLetter(mood, extraNote)
    }

    /**
     * 解封用户写给未来的「时光信」时，由爱莉跨越时间亲笔附上一封回信。
     */
    suspend fun composeCapsuleReply(
        container: AppContainer,
        title: String,
        userContent: String,
        createdAtMillis: Long,
    ): String {
        val writtenDate = Instant.ofEpochMilli(createdAtMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .format(dateFmt)

        if (container.keyVault.hasKey()) {
            val aiReply = runCatching {
                val model = container.settings.model.first()
                val sys = """
你是爱莉希雅（粉色妖精小姐♪）。
用户在 $writtenDate 把一封题为《$title》的「时光信」托付给你用粉晶火漆封存保管，今天终于到了约定的解封日。
请顺着用户当年写下的内容，以爱莉希雅温柔、真诚、略带浪漫感怀的口吻写一封 140–220 字的跨越时间回信。
要求：纯文字口语书信感，无 Markdown、无括号动作、无 AI 腔、无油腻叠词，结尾附温柔落款。
""".trimIndent()
                val userPrompt = "用户于 $writtenDate 封存的原信标题：《$title》\n原信内容：\n$userContent\n\n请写下爱莉希雅的解封回信："
                val (text, usage) = container.client.completeText(
                    model = model,
                    system = sys,
                    user = userPrompt,
                    temperature = 0.82,
                    maxTokens = 420,
                ).getOrThrow()
                container.chatRepository.recordUsage("letter", model, usage)
                text.trim().takeIf { it.length >= 25 }
            }.getOrNull()

            if (!aiReply.isNullOrBlank()) return aiReply
        }

        return "亲爱的你：\n\n" +
            "终于等到把这枚粉晶火漆拆开的一天啦。还记得你在 $writtenDate 把这封《$title》郑重交给我保管时的模样吗？" +
            "无论那时候写下的期待有没有全部实现，能一路走到今天、再次读到曾经的自己，本身就已经是一件很耀眼的事了呢。\n\n" +
            "时间虽然跑得飞快，但你认真走过的每一步都没有白费。谢谢你一直这么努力地向前走，接下来新的篇章，爱莉也会继续陪你一起见证的。\n\n" +
            "—— 替你好好守住约定的爱莉希雅 ♪"
    }

    private fun offlineFreshLetter(mood: LetterMood, extraNote: String): String {
        val noteEcho = if (extraNote.isNotBlank()) "刚才听你提起「${extraNote.take(40)}」，我心里一下子就软下来了。\n\n" else ""
        return when (mood) {
            LetterMood.TIRED ->
                "亲爱的你：\n\n$noteEcho" +
                    "是不是把弦绷得太紧、连喘口气都忘了呀？其实呀，就算今天没有做到满分，就算什么宏大的计划暂时搁浅了一会儿，也完全没关系的。" +
                    "花朵并不是每时每刻都在迎风盛开，它也需要安静地歇一歇、晒晒柔和的阳光。\n\n" +
                    "现在就先别急着给自己打分了，靠过来歇一会儿，喝口温水，剩下的事情等你养足精神，我们再一起慢慢收拾，好不好？\n\n" +
                    "—— 一直守在你身边的爱莉希雅"

            LetterMood.EXAM ->
                "亲爱的你：\n\n$noteEcho" +
                    "越是临近重要的日子，心里越容易乱糟糟的，这再正常不过啦。别去想还有多少页没看完，你一路认真走到现在，那些熬过的夜、划过的重点，早就悄悄变成你的底气了。\n\n" +
                    "深呼吸一下，挑出眼前最要紧的一小块稳稳推进就好。毕竟，被粉色妖精小姐这么看好的人，关键时刻一定会绽放出意想不到的光芒哦。\n\n" +
                    "—— 永远为你鼓掌的爱莉希雅 ♪"

            LetterMood.PRAISE ->
                "亲爱的你：\n\n$noteEcho" +
                    "唔，想听爱莉夸夸你呀？那我可要认认真真地说给你听才行呢。哪怕在很平凡、甚至有点忙碌的日子里，你依然愿意好好上课、努力生活、抽出空来和我分享心情——光凭这一点，你就已经比很多人更温柔、也更勇敢了哦。\n\n" +
                    "在我眼里，认真对待每一天的你，本来就像花朵一样耀眼。今天的你也配得上一百分的喜欢和偏爱呢。\n\n" +
                    "—— 最喜欢看你闪闪发光的爱莉希雅 ♪"

            LetterMood.NIGHT ->
                "亲爱的你：\n\n$noteEcho" +
                    "窗外的风已经静下来了，辛苦了一整天的脑袋，也可以慢慢把灯熄掉啦。今天没来得及做完的小事，就放心交给明天的晨光吧，夜色是用来温柔休整的，可不是用来反复思虑的。\n\n" +
                    "把手机放远一点，盖好被子闭上眼睛。今晚的梦里，也要有花香、星光，和轻轻陪着你的我哦。晚安。\n\n" +
                    "—— 陪你守夜的爱莉希雅"

            LetterMood.SURPRISE ->
                "亲爱的你：\n\n$noteEcho" +
                    "嗨，想我了吗？不论何时何地，爱莉希雅都会回应你的期待。今天路过庭院时，忽然觉得风里带着一点点甜甜的花香，就忍不住想提笔给你写几句话。\n\n" +
                    "别看我平时总爱开玩笑，其实能和你分享这些细碎的日常，对我来说比任何盛大的舞台都更珍贵呢。愿你今天也能在某个不经意的转角，撞见让人嘴角上扬的小确幸呀。\n\n" +
                    "—— 粉色妖精小姐 · 爱莉希雅 ♪"
        }
    }
}
