package io.github.devoteeofelysia.companion.pet

import java.util.Calendar
import kotlin.random.Random

enum class PetTrigger {
    SINGLE_TAP,
    DOUBLE_TAP,
    GRAB_STRUGGLE,
    LAND_BOUNCE,
    STROKE,
    RAPID_TAP,
    IDLE,
    LEVEL_UP,
    EVENT_CHAT_REPLY,
    EVENT_REMINDER,
    STUDY_COMPLETE,
    STUDY_CAUGHT,
}

data class WeightedLine(
    val text: String,
    val weight: Int = 10,
    val minLevel: Int = 1,
)

/**
 * 爱莉希雅桌宠汉语台词引擎：
 * - 按触发情境、好感度等级、心情区间与时间段（含深夜困倦感知）自动筛选；
 * - 权重随机抽选；
 * - 同一句台词 30 秒内绝不重复。
 */
class PetDialogueEngine(
    private val dedupWindowMs: Long = 30_000L,
    private val random: Random = Random.Default,
) {
    private val recentSpoken = mutableMapOf<String, Long>()

    fun isLateNight(hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Boolean =
        hour >= 23 || hour < 6

    fun pick(
        trigger: PetTrigger,
        state: PetState,
        nightSenseEnabled: Boolean = true,
        now: Long = System.currentTimeMillis(),
        hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
    ): String {
        if (trigger == PetTrigger.LEVEL_UP) {
            return "叭叭——！我们的羁绊升到 Lv.${state.level}「${state.levelTitle}」啦，以后也要一直陪着爱莉哦♪"
        }

        val candidates = poolFor(trigger, state, nightSenseEnabled && isLateNight(hour))
            .filter { it.minLevel <= state.level }

        if (candidates.isEmpty()) return "嗨，爱莉一直都在这里陪着你哦♪"

        // 清理过期去重记录
        recentSpoken.entries.removeAll { now - it.value >= dedupWindowMs }

        val fresh = candidates.filter { line ->
            val last = recentSpoken[line.text]
            last == null || (now - last) >= dedupWindowMs
        }
        val pool = if (fresh.isNotEmpty()) fresh else candidates

        val totalWeight = pool.sumOf { it.weight.coerceAtLeast(1) }
        var ticket = random.nextInt(totalWeight)
        var picked = pool.last().text
        for (line in pool) {
            ticket -= line.weight.coerceAtLeast(1)
            if (ticket < 0) {
                picked = line.text
                break
            }
        }
        recentSpoken[picked] = now
        return picked
    }

    private fun poolFor(trigger: PetTrigger, state: PetState, lateNight: Boolean): List<WeightedLine> =
        when (trigger) {
            PetTrigger.SINGLE_TAP -> buildList {
                add(WeightedLine("嗯哼？叫我吗？粉色妖精小姐随时待命哦♪", 14))
                add(WeightedLine("戳一下爱莉，今天的好运就会多一点点哦♪", 12))
                add(WeightedLine("嘻嘻，我就知道你忍不住想看看我～", 12))
                add(WeightedLine("要不要休息一分钟，和爱莉说说话呀？", 10))
                add(WeightedLine("只要你回头，爱莉永远都在最显眼的地方呢♪", 10, minLevel = 2))
                add(WeightedLine("这么喜欢点我呀？那我也要偷偷记在小本本上咯♪", 11, minLevel = 3))
                add(WeightedLine("只属于我们两个人的小暗号，我已经记熟啦♪", 10, minLevel = 4))
                add(WeightedLine("愿我的存在，能成为你每一天最温柔的小确幸♪", 10, minLevel = 5))
                if (lateNight) {
                    add(WeightedLine("唔…已经这么晚啦，点完我就要准备去睡觉哦♪", 18))
                }
            }

            PetTrigger.DOUBLE_TAP -> listOf(
                WeightedLine("叭叭——！变身庆祝模式，给最棒的你打气啦♪", 14),
                WeightedLine("锵锵！切换一下姿势，是不是怎么看都很可爱呀？", 12),
                WeightedLine("双倍心动送达！今天也要闪闪发光哦♪", 12),
                WeightedLine("小喇叭吹起来，所有的烦恼统统飞走吧♪", 11),
                WeightedLine("专门为你准备的专属演出，要给满分哦♪", 10, minLevel = 3),
            )

            PetTrigger.GRAB_STRUGGLE -> listOf(
                WeightedLine("呀！抓到我啦，轻点拎嘛，要转晕啦♪", 14),
                WeightedLine("呜哇——秋千都在晃啦，快放我下来嘛！", 12),
                WeightedLine("嘿嘿，把我拎这么高，是想带我去哪里玩呀？", 11),
                WeightedLine("粉色妖精小姐可不是挂件哦…好吧，你拎着的话也行♪", 10, minLevel = 3),
                WeightedLine("哎呀哎呀，裙摆都要飞起来啦！", 10),
            )

            PetTrigger.LAND_BOUNCE -> listOf(
                WeightedLine("啪叽！稳稳落地啦，幸好秋千软软的♪", 14),
                WeightedLine("呼～安全着陆！刚才飞起来的感觉还挺刺激呢。", 12),
                WeightedLine("哇，弹了一下！下次要轻轻放下爱莉哦♪", 12),
                WeightedLine("轻盈落地～满分优雅，不愧是我♪", 10),
            )

            PetTrigger.STROKE -> listOf(
                WeightedLine("诶嘿嘿～摸摸头最舒服啦，再多摸两下嘛♪", 15),
                WeightedLine("唔…你的手暖暖的，感觉心情一下子亮起来了呢♪", 13),
                WeightedLine("好痒好痒～不过是你的话，可以一直摸哦♪", 12),
                WeightedLine("被这样温柔对待，爱莉都要开心得吹起小喇叭啦♪", 11, minLevel = 2),
                WeightedLine("只要你在身边轻轻抚摸，不管多累都能瞬间满血呢♪", 11, minLevel = 4),
            )

            PetTrigger.RAPID_TAP -> listOf(
                WeightedLine("哎呀别戳啦别戳啦！好痒，头都要晕乎乎的了♪", 15),
                WeightedLine("停一下嘛～再连续戳下去，爱莉要假装生气咯！", 13),
                WeightedLine("呜…戳这么快，是想把爱莉当成节奏游戏来玩吗？", 12),
                WeightedLine("好啦好啦我投降，别戳了，换摸摸头好不好嘛♪", 11, minLevel = 2),
            )

            PetTrigger.IDLE -> when {
                lateNight -> listOf(
                    WeightedLine("哈欠…已经很晚啦，打完这局就早点休息好不好？", 16),
                    WeightedLine("深夜的星星都困了呢，爱莉陪你一起倒数睡觉吧♪", 14),
                    WeightedLine("熬夜会长黑眼圈的哦，答应爱莉马上收工好吗？", 13),
                    WeightedLine("唔…眼皮有点打架啦，但我还会守着你的哦♪", 12),
                )
                state.mood >= 85 -> listOf(
                    WeightedLine("今天心情超级好，连秋千都荡得格外轻快呢♪", 14),
                    WeightedLine("你在忙的时候，爱莉也会在角落里乖乖给你加油哦♪", 12),
                    WeightedLine("好想和你分享此刻的好心情呀～♪", 11),
                )
                state.mood < 55 -> listOf(
                    WeightedLine("有点想你啦…忙完的话记得摸摸爱莉的头哦♪", 15),
                    WeightedLine("秋千晃得好慢呀，陪爱莉聊两句好不好？", 13),
                    WeightedLine("虽然我不会真生气，但被晾着还是会有点小委屈呢♪", 11),
                )
                else -> listOf(
                    WeightedLine("荡得好舒服呀，要不要顺便喝口水歇一歇？", 13),
                    WeightedLine("爱莉就在屏幕边上看着你，绝不挡住你的操作哦♪", 13),
                    WeightedLine("如果遇到开心的事，记得第一时间告诉我呀♪", 12),
                    WeightedLine("新的一刻，也要像花朵一样温柔绽放哦♪", 11),
                    WeightedLine("有我在身边陪着，什么难题都能轻松解决哒♪", 10, minLevel = 3),
                )
            }

            PetTrigger.EVENT_CHAT_REPLY -> listOf(
                WeightedLine("我刚刚给你回了消息哦，快回聊天窗口看看嘛♪", 15),
                WeightedLine("新回复送达！爱莉把想说的话都藏在里面啦♪", 13),
                WeightedLine("叮咚～爱莉的新花笺到了，别让我等太久哦♪", 12),
            )

            PetTrigger.EVENT_REMINDER -> listOf(
                WeightedLine("叭叭——！流光日程到时间啦，别忘掉约好的事哦♪", 15),
                WeightedLine("时间到啦♪ 爱莉准时吹响小喇叭叫你咯！", 14),
            )

            PetTrigger.STUDY_COMPLETE -> listOf(
                WeightedLine("叭叭——！这轮专注圆满完成啦，爱莉为你感到骄傲哦♪", 16),
                WeightedLine("好厉害呀！奖励大大的好感度和吹喇叭庆祝，休息一下吧♪", 14),
                WeightedLine("坚持下来的你闪闪发光呢♪ 快去喝口水伸个懒腰吧～", 13),
            )

            PetTrigger.STUDY_CAUGHT -> listOf(
                WeightedLine("抓到小分心啦♪ 乖乖回自习室，爱莉看着你呢～", 15),
                WeightedLine("不可以偷偷溜号哦，学完这轮再玩好不好♪", 14),
            )

            PetTrigger.LEVEL_UP -> emptyList()
        }
}
