package io.github.devoteeofelysia.companion.campus

import io.github.devoteeofelysia.companion.data.db.CourseGradeEntity
import kotlin.math.pow

enum class GpaScale(val label: String, val maxGpa: Double, val desc: String) {
    STANDARD_40("标准 4.0", 4.0, "国内高校通用分段 4.0 制"),
    PKU_40("连续 4.0", 4.0, "4 - 3×(100-分)²/1600 连续公式"),
    LINEAR_50("5.0 绩点", 5.0, "线性 (分数-50)/10 制"),
}

data class GpaSummary(
    val gpa: Double,
    val weightedAvg: Double,
    val totalCredits: Double,
    val courseCount: Int,
    val failedCount: Int,
    val scale: GpaScale,
)

sealed interface TargetGpaAdvice {
    data class AlreadyAchieved(val currentGpa: Double) : TargetGpaAdvice
    data class Reachable(val requiredGpa: Double, val approxScoreHint: String) : TargetGpaAdvice
    data class Unreachable(val maxPossibleGpa: Double) : TargetGpaAdvice
}

/**
 * 大学生学分绩点与目标分数推演计算引擎（纯函数，无 Android 依赖）。
 */
object GpaCalculator {

    fun scoreToPoint(score: Double, scale: GpaScale): Double {
        val s = score.coerceIn(0.0, 100.0)
        if (s < 60.0) return 0.0
        return when (scale) {
            GpaScale.STANDARD_40 -> when {
                s >= 90.0 -> 4.0
                s >= 85.0 -> 3.7
                s >= 82.0 -> 3.3
                s >= 78.0 -> 3.0
                s >= 75.0 -> 2.7
                s >= 72.0 -> 2.3
                s >= 68.0 -> 2.0
                s >= 64.0 -> 1.5
                else -> 1.0
            }
            GpaScale.PKU_40 -> {
                val delta = 100.0 - s
                (4.0 - 3.0 * delta.pow(2) / 1600.0).coerceIn(1.0, 4.0)
            }
            GpaScale.LINEAR_50 -> {
                ((s - 50.0) / 10.0).coerceIn(1.0, 5.0)
            }
        }
    }

    fun letterGrade(score: Double): String = when {
        score >= 95.0 -> "A+"
        score >= 90.0 -> "A"
        score >= 85.0 -> "A-"
        score >= 82.0 -> "B+"
        score >= 78.0 -> "B"
        score >= 75.0 -> "B-"
        score >= 72.0 -> "C+"
        score >= 68.0 -> "C"
        score >= 60.0 -> "D"
        else -> "F"
    }

    fun summarize(grades: List<CourseGradeEntity>, scale: GpaScale): GpaSummary {
        val valid = grades.filter { it.credits > 0.0 }
        if (valid.isEmpty()) {
            return GpaSummary(0.0, 0.0, 0.0, 0, 0, scale)
        }
        val totalCredits = valid.sumOf { it.credits }
        val weightedPoint = valid.sumOf { scoreToPoint(it.score, scale) * it.credits }
        val weightedScore = valid.sumOf { it.score.coerceIn(0.0, 100.0) * it.credits }
        val failed = valid.count { it.score < 60.0 }
        return GpaSummary(
            gpa = weightedPoint / totalCredits,
            weightedAvg = weightedScore / totalCredits,
            totalCredits = totalCredits,
            courseCount = valid.size,
            failedCount = failed,
            scale = scale,
        )
    }

    /**
     * 目标绩点反推：已有 currentCredits 学分（当前均绩 currentGpa），
     * 剩余 remainingCredits 学分想把总绩点拉到 targetGpa，剩余学分需达到多少均绩？
     */
    fun solveTargetGpa(
        currentCredits: Double,
        currentGpa: Double,
        remainingCredits: Double,
        targetGpa: Double,
        scale: GpaScale,
    ): TargetGpaAdvice {
        val rem = remainingCredits.coerceAtLeast(0.5)
        val curC = currentCredits.coerceAtLeast(0.0)
        val tgt = targetGpa.coerceIn(0.0, scale.maxGpa)
        val neededTotalPoints = tgt * (curC + rem)
        val currentPoints = currentGpa * curC
        val requiredGpa = (neededTotalPoints - currentPoints) / rem

        if (requiredGpa <= 0.0) {
            return TargetGpaAdvice.AlreadyAchieved(currentGpa)
        }
        if (requiredGpa > scale.maxGpa + 1e-6) {
            val maxPossible = (currentPoints + scale.maxGpa * rem) / (curC + rem)
            return TargetGpaAdvice.Unreachable(maxPossible)
        }
        val clamped = requiredGpa.coerceIn(0.0, scale.maxGpa)
        val approxScore = approximateScoreForPoint(clamped, scale)
        return TargetGpaAdvice.Reachable(
            requiredGpa = clamped,
            approxScoreHint = approxScore,
        )
    }

    private fun approximateScoreForPoint(point: Double, scale: GpaScale): String = when (scale) {
        GpaScale.STANDARD_40 -> when {
            point >= 3.95 -> "约 90 分以上"
            point >= 3.65 -> "约 85–89 分"
            point >= 3.25 -> "约 82–84 分"
            point >= 2.95 -> "约 78–81 分"
            point >= 2.65 -> "约 75–77 分"
            point >= 2.25 -> "约 72–74 分"
            point >= 1.95 -> "约 68–71 分"
            point >= 1.45 -> "约 64–67 分"
            else -> "60 分及格线以上"
        }
        GpaScale.PKU_40 -> {
            if (point >= 3.99) "约 98–100 分"
            else {
                val score = (100.0 - kotlin.math.sqrt(((4.0 - point).coerceAtLeast(0.0)) * 1600.0 / 3.0))
                    .coerceIn(60.0, 100.0)
                "约 %.0f 分左右".format(score)
            }
        }
        GpaScale.LINEAR_50 -> {
            val score = (point * 10.0 + 50.0).coerceIn(60.0, 100.0)
            "约 %.0f 分左右".format(score)
        }
    }
}
