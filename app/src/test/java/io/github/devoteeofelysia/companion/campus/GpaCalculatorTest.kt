package io.github.devoteeofelysia.companion.campus

import io.github.devoteeofelysia.companion.data.db.CourseGradeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GpaCalculatorTest {

    @Test
    fun standard40AndWeightedAverageAreAccurate() {
        val grades = listOf(
            CourseGradeEntity(name = "高等数学", credits = 4.0, score = 92.0), // 4.0
            CourseGradeEntity(name = "大学物理", credits = 2.0, score = 86.0), // 3.7
            CourseGradeEntity(name = "数据结构", credits = 4.0, score = 80.0), // 3.0
        )
        val summary = GpaCalculator.summarize(grades, GpaScale.STANDARD_40)
        assertEquals(10.0, summary.totalCredits, 1e-6)
        assertEquals(3.54, summary.gpa, 1e-4)
        assertEquals(86.0, summary.weightedAvg, 1e-4)
        assertEquals(0, summary.failedCount)
    }

    @Test
    fun pkuAndLinear50ScalesHandlePassAndFail() {
        assertEquals(0.0, GpaCalculator.scoreToPoint(59.0, GpaScale.STANDARD_40), 1e-6)
        assertEquals(0.0, GpaCalculator.scoreToPoint(59.0, GpaScale.PKU_40), 1e-6)
        assertEquals(0.0, GpaCalculator.scoreToPoint(59.0, GpaScale.LINEAR_50), 1e-6)

        assertEquals(4.0, GpaCalculator.scoreToPoint(100.0, GpaScale.PKU_40), 1e-6)
        assertEquals(4.0, GpaCalculator.scoreToPoint(90.0, GpaScale.LINEAR_50), 1e-6)
        assertEquals(5.0, GpaCalculator.scoreToPoint(100.0, GpaScale.LINEAR_50), 1e-6)
    }

    @Test
    fun targetGpaSolverDetectsReachableAndUnreachable() {
        // 已有 10 学分 3.5，剩 10 学分冲 3.7 -> 剩 10 学分需 3.9
        val reachable = GpaCalculator.solveTargetGpa(
            currentCredits = 10.0,
            currentGpa = 3.5,
            remainingCredits = 10.0,
            targetGpa = 3.7,
            scale = GpaScale.STANDARD_40,
        )
        assertTrue(reachable is TargetGpaAdvice.Reachable)
        assertEquals(3.9, (reachable as TargetGpaAdvice.Reachable).requiredGpa, 1e-4)

        // 已有 20 学分 3.0，剩 5 学分想冲 3.9 -> 满绩最高也只能到 (60+20)/25 = 3.2
        val unreachable = GpaCalculator.solveTargetGpa(
            currentCredits = 20.0,
            currentGpa = 3.0,
            remainingCredits = 5.0,
            targetGpa = 3.9,
            scale = GpaScale.STANDARD_40,
        )
        assertTrue(unreachable is TargetGpaAdvice.Unreachable)
        assertEquals(3.2, (unreachable as TargetGpaAdvice.Unreachable).maxPossibleGpa, 1e-4)
    }
}
