package io.github.devoteeofelysia.companion.pet

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PetDialogueEngineTest {

    @Test
    fun dedupPreventsSameLineWithin30Seconds() {
        val engine = PetDialogueEngine(dedupWindowMs = 30_000L, random = Random(42))
        val state = PetState(affection = 200, mood = 80)
        val seen = mutableSetOf<String>()
        var t = 1_000_000L
        repeat(4) {
            val line = engine.pick(PetTrigger.LAND_BOUNCE, state, nightSenseEnabled = false, now = t, hour = 14)
            assertTrue("Duplicate line within 30s: $line", seen.add(line))
            t += 5_000L
        }
    }

    @Test
    fun levelUpLineContainsLevelAndTitle() {
        val engine = PetDialogueEngine()
        val state = PetState(affection = 360, mood = 90)
        assertEquals(4, state.level)
        val line = engine.pick(PetTrigger.LEVEL_UP, state)
        assertTrue(line.contains("Lv.4"))
        assertTrue(line.contains("粉色约定"))
    }
}
