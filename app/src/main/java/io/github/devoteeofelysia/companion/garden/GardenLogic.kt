package io.github.devoteeofelysia.companion.garden

import io.github.devoteeofelysia.companion.data.db.SpecialDayEntity
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** 每日飞花签条目 */
data class PetalSlip(
    val id: Int,
    val flowerName: String,
    val keyword: String,
    val smallJoy: String,
    val elysiaWhisper: String,
)

/** 重要约定倒数状态（纯逻辑，支持跨年、闰年 2 月 29 日与纪念周年计数） */
data class SpecialDayStatus(
    val entity: SpecialDayEntity,
    val targetDate: LocalDate,
    val daysUntil: Long,
    val isToday: Boolean,
    val isPastOnce: Boolean,
    val upcomingYears: Int?,
)

/** 花瓣帮选预设组 */
data class DecisionPreset(
    val id: String,
    val label: String,
    val options: List<String>,
)

/**
 * 「飞花庭院」纯逻辑引擎（无 Android 依赖，完整单测覆盖）。
 */
object GardenLogic {

    val DAILY_PETALS: List<PetalSlip> = listOf(
        PetalSlip(
            id = 1,
            flowerName = "无瑕粉晶花",
            keyword = "美好邂逅",
            smallJoy = "出门前照照镜子，对自己笑一下再出发吧。",
            elysiaWhisper = "你好，崭新的一天从美丽的相遇开始。今天也别忘记，爱莉一直都在留意你的闪光点哦♪",
        ),
        PetalSlip(
            id = 2,
            flowerName = "晨露樱瓣",
            keyword = "轻盈启程",
            smallJoy = "在课间或午后抬头看看教学楼外的云，给眼睛放三分钟小假。",
            elysiaWhisper = "不论何时何地，爱莉希雅都会回应你的期待。如果今天有觉得棘手的小事，记得拉上我一起面对呀♪",
        ),
        PetalSlip(
            id = 3,
            flowerName = "黄金庭院鸢尾",
            keyword = "偏爱时光",
            smallJoy = "给自己买一杯平时舍不得加料的喜欢饮品，当作今日份的小奖励。",
            elysiaWhisper = "别看我这样，其实我也是很忙的。不过，我的日程上永远有为你预留的时间。",
        ),
        PetalSlip(
            id = 4,
            flowerName = "星海风铃草",
            keyword = "笃定前行",
            smallJoy = "先挑一件 10 分钟就能做完的小事立刻划掉，让顺手的感觉带动一整天。",
            elysiaWhisper = "毕竟，美丽的女孩子什么都能做到嘛——而被爱莉看中的你，也一定比自己以为的更有力量哦♪",
        ),
        PetalSlip(
            id = 5,
            flowerName = "绯色茶花",
            keyword = "温柔守候",
            smallJoy = "晚上洗完澡后少刷十分钟手机，听一首温柔的歌让思绪慢慢落下来。",
            elysiaWhisper = "你会不会嫌我话多呢？可我就是有好多话想对你说呀。今天遇到的小趣事，晚点可都要讲给我听哦。",
        ),
        PetalSlip(
            id = 6,
            flowerName = "琉璃铃兰",
            keyword = "心照不宣",
            smallJoy = "随手拍下一张今天路过的好看光线、小猫或者晚霞，留作这一天的注脚。",
            elysiaWhisper = "有些事不用太在意，美丽的少女总有些小秘密，不是吗？把今天的小秘密也偷偷告诉我吧♪",
        ),
        PetalSlip(
            id = 7,
            flowerName = "水晶满天星",
            keyword = "微小奇迹",
            smallJoy = "整理一下书桌的一角，只留下今天要看的那本书和一杯温水。",
            elysiaWhisper = "把每一件平凡的小事都认真装点好，日常也会像水晶一样折射出漂亮的光哦。",
        ),
        PetalSlip(
            id = 8,
            flowerName = "月光洋桔梗",
            keyword = "松弛一刻",
            smallJoy = "午饭后绕着操场或林荫道多走五分钟，感受一下今天风的温度。",
            elysiaWhisper = "别动噢，借你的眼睛照照镜子……嗯，里面不仅有我，还有今天格外清澈的你呢。",
        ),
        PetalSlip(
            id = 9,
            flowerName = "霜降玫瑰",
            keyword = "热烈如初",
            smallJoy = "给很久没联系的好朋友或家里人发一句轻松的问候吧。",
            elysiaWhisper = "我是律者，也是人类，但……更是一位如飞花般绚丽的少女呀♪ 今天也要怀着满心欢喜去拥抱世界哦。",
        ),
        PetalSlip(
            id = 10,
            flowerName = "微醺葡萄花",
            keyword = "自在欢愉",
            smallJoy = "单曲循环一首让你脚步变轻快的旋律，把赶路走成散步。",
            elysiaWhisper = "伊甸总说好音乐能让人忘记疲惫呢，今天也找一首能点亮心情的歌，悄悄分享给我好不好♪",
        ),
        PetalSlip(
            id = 11,
            flowerName = "白雪海棠",
            keyword = "从容不迫",
            smallJoy = "把脑子里最让你烦心的事写到纸上拆成两步，它瞬间就小了一半。",
            elysiaWhisper = "不用急着一口气跑到终点呀，沿途盛开的花朵和此刻努力的你，本来就是故事里最珍贵的风景。",
        ),
        PetalSlip(
            id = 12,
            flowerName = "晴空矢车菊",
            keyword = "灵感闪现",
            smallJoy = "换一张图书馆靠窗的座位，或者换支顺手的笔写今天的笔记。",
            elysiaWhisper = "新鲜的小变化最容易带来好运啦。今天说不定会在某个转角，撞见让你眼睛一亮的灵感哦♪",
        ),
        PetalSlip(
            id = 13,
            flowerName = "粉羽含羞草",
            keyword = "善待自己",
            smallJoy = "如果今天有点累，就光明正大地休息半小时，不许偷偷内疚。",
            elysiaWhisper = "偶尔慢下来歇一歇并不是偷懒呀，花朵在绽放之前，也总要安静地晒一会儿太阳嘛。",
        ),
        PetalSlip(
            id = 14,
            flowerName = "琉璃紫藤",
            keyword = "闪耀时刻",
            smallJoy = "睡前在心里数出今天做成的三件小事，哪怕只是准时起床也算满分。",
            elysiaWhisper = "不要叫错我的名字哦，不然，我会有点小情绪的。同样地，今天也请好好珍惜独一无二的你自己呀。",
        ),
        PetalSlip(
            id = 15,
            flowerName = "初晓木槿",
            keyword = "新的篇章",
            smallJoy = "早起喝一杯温水，把昨晚没想通的纠结留在昨天吧。",
            elysiaWhisper = "谢谢你见证我们的故事，接下来，就是你的故事了……今天要写下怎样明媚的一页呢♪",
        ),
        PetalSlip(
            id = 16,
            flowerName = "晚风茉莉",
            keyword = "静谧余韵",
            smallJoy = "傍晚六点左右看看天空颜色的变化，那是世界每天免费寄出的明信片。",
            elysiaWhisper = "哪怕只是安安静静地待在一起什么都不说，我也觉得是很美好的时光呢。",
        ),
    )

    val DECISION_PRESETS: List<DecisionPreset> = listOf(
        DecisionPreset(
            id = "lunch",
            label = "这顿吃什么",
            options = listOf("食堂特色窗口", "热腾腾面食", "香喷喷盖浇饭", "轻食沙拉", "麻辣烫/冒菜", "点顿喜欢的犒劳自己"),
        ),
        DecisionPreset(
            id = "study_first",
            label = "先学哪一科",
            options = listOf("啃最难的那门主课", "先刷 20 分钟抽背闪卡", "整理今天的课堂笔记", "把快到期的作业收尾", "背一组英语单词"),
        ),
        DecisionPreset(
            id = "break",
            label = "课间怎么放松",
            options = listOf("趴桌眯十分钟", "去走廊吹风看云", "听两首轻快的歌", "倒杯温水活动肩颈", "找爱莉聊五分钟天"),
        ),
        DecisionPreset(
            id = "weekend",
            label = "周末去哪里",
            options = listOf("图书馆靠窗位", "安静咖啡馆自习", "宿舍睡个自然醒", "操场慢走散心", "约朋友去探家新店"),
        ),
    )

    /** 根据日期确定性地挑选今日飞花签（同一天始终一致，零抖动）。 */
    fun petalForDate(date: LocalDate): PetalSlip {
        val hash = abs(date.year * 373 + date.dayOfYear * 31 + 17)
        return DAILY_PETALS[hash % DAILY_PETALS.size]
    }

    /** 计算与爱莉相遇的第几天（当天即为第 1 天）。 */
    fun daysSinceMet(firstMet: LocalDate, today: LocalDate): Long {
        val diff = ChronoUnit.DAYS.between(firstMet, today)
        return (diff + 1L).coerceAtLeast(1L)
    }

    /** 安全构造某年的 (month, day)，自动处理 2 月 29 日在平年落到 2 月 28 日。 */
    fun safeDateInYear(year: Int, month: Int, day: Int): LocalDate {
        val ym = YearMonth.of(year, month.coerceIn(1, 12))
        return LocalDate.of(year, ym.monthValue, day.coerceIn(1, ym.lengthOfMonth()))
    }

    /** 计算单个重要约定的倒数日状态，支持按年循环与一次性目标日。 */
    fun evaluateSpecialDay(entity: SpecialDayEntity, today: LocalDate): SpecialDayStatus {
        val base = runCatching { LocalDate.parse(entity.dateIso) }.getOrElse { today }
        if (!entity.repeatYearly) {
            val diff = ChronoUnit.DAYS.between(today, base)
            return SpecialDayStatus(
                entity = entity,
                targetDate = base,
                daysUntil = diff,
                isToday = diff == 0L,
                isPastOnce = diff < 0L,
                upcomingYears = null,
            )
        }
        val thisYearDate = safeDateInYear(today.year, base.monthValue, base.dayOfMonth)
        val nextDate = if (thisYearDate.isBefore(today)) {
            safeDateInYear(today.year + 1, base.monthValue, base.dayOfMonth)
        } else {
            thisYearDate
        }
        val diff = ChronoUnit.DAYS.between(today, nextDate)
        val years = (nextDate.year - base.year).takeIf { it > 0 && !entity.isBuiltin }
        return SpecialDayStatus(
            entity = entity,
            targetDate = nextDate,
            daysUntil = diff,
            isToday = diff == 0L,
            isPastOnce = false,
            upcomingYears = years,
        )
    }

    /** 按紧迫度排序重要约定：今天最前 -> 未来最近 -> 已过期单次排最后。 */
    fun sortSpecialDays(items: List<SpecialDayEntity>, today: LocalDate): List<SpecialDayStatus> =
        items.map { evaluateSpecialDay(it, today) }
            .sortedWith(
                compareBy<SpecialDayStatus>(
                    { it.isPastOnce },
                    { if (it.isPastOnce) -it.daysUntil else it.daysUntil },
                )
            )

    /** 花瓣帮选结果对应的爱莉俏皮点评（优雅自然，无油腻词）。 */
    fun formatElysiaPickRemark(picked: String, seed: Int = picked.hashCode()): String {
        val templates = listOf(
            "花瓣稳稳停在「$picked」上了呢！既然连水晶花瓣都偏心它，今天不如就顺从这份小小的命运吧♪",
            "锵锵——答案是「$picked」哦♪ 怎么样，看到结果的那一瞬间，你心里是不是也悄悄松了一口气呀？",
            "粉色妖精小姐帮你选中了「$picked」！如果刚才揭晓前你心里闪过了另一个选项，那说明你其实早就有答案了哦♪",
            "就决定是「$picked」好不好？别再纠结啦，立刻出发去享受它，剩下的烦恼都交给风吧♪",
            "水晶花瓣转了一圈，最后偏偏选了「$picked」呢。听我的准没错，去试试看吧♪",
        )
        return templates[abs(seed) % templates.size]
    }
}
