package io.github.devoteeofelysia.companion.persona

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ElysiaLoreRetrieverTest {

    @Test
    fun loreBookCoversAllKeyCategoriesAndCoreFacts() {
        assertTrue(ElysiaLoreBook.ALL_ENTRIES.size >= 24)
        val joined = ElysiaLoreBook.ALL_ENTRIES.joinToString("\n") { it.title + it.summary }
        assertTrue(joined.contains("始源之律者"))
        assertTrue(joined.contains("人之律者"))
        assertTrue(joined.contains("凯文"))
        assertTrue(joined.contains("伊甸"))
        assertTrue(joined.contains("阿波尼亚"))
        assertTrue(joined.contains("千劫"))
        assertTrue(joined.contains("帕朵菲莉丝"))
        assertTrue(joined.contains("雷电芽衣"))
    }

    @Test
    fun retrievesSpecificFlameChaserOnMention() {
        val lore = ElysiaLoreRetriever.retrieve(
            currentUserText = "爱莉，你和伊甸平时在黄金庭院都做什么呀？",
            hour = 15,
        )
        assertTrue("Expected Eden lore to be retrieved", lore.contains("伊甸"))
        assertTrue("Expected compact char budget", lore.length <= 660)
    }

    @Test
    fun detectsMoodAndBuildsAntiDriftAnchorForLongChats() {
        assertEquals("sad", ElysiaLoreRetriever.detectMood("今天高数考砸了，好难过好累", 20))
        assertEquals("study", ElysiaLoreRetriever.detectMood("明天有个实验报告DDL要交", 14))
        assertEquals("night", ElysiaLoreRetriever.detectMood("还没睡呢", 1))

        val anchor = ElysiaLoreRetriever.buildAntiDriftAnchor(
            historySize = 14,
            currentUserText = "今天有点委屈和难过",
            hour = 22,
        )
        assertTrue(anchor.contains("爱莉希雅"))
        assertTrue(anchor.contains("情绪低落") || anchor.contains("温柔"))
        assertTrue(anchor.contains("已连续对话较多轮"))
    }
}
