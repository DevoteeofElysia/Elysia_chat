package io.github.devoteeofelysia.companion.ui.memory

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.devoteeofelysia.companion.ui.diary.DiaryTabContent
import io.github.devoteeofelysia.companion.ui.theme.ElysiaBackdrop
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGradientPillButton
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIconChip
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIcons
import io.github.devoteeofelysia.companion.ui.theme.ElysiaTopBar
import io.github.devoteeofelysia.companion.ui.theme.IrisPurple
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import io.github.devoteeofelysia.companion.ui.theme.PinkPrimary

/**
 * 合并原「记忆晶簇」与「花笺日记」后的统一页面「记忆花笺」：
 * - 心事花笺：每日心情日记与手动记录；
 * - 长期印象：长期事实、窗口摘要与向量记忆管理。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryDiaryScreen(
    initialTab: Int = 0,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val palette = LocalElysiaPalette.current
    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab) }
    var creatingDiary by remember { mutableStateOf(false) }

    ElysiaBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                ElysiaTopBar(
                    title = "记忆花笺",
                    subtitle = if (selectedTab == 0) "每日 22:30 悄悄整理的心事" else "她悄悄记下的点滴与印象",
                    leading = {
                        ElysiaIconChip(onClick = onBack) { tint ->
                            ElysiaIcons.Back(tint)
                        }
                    },
                    trailing = {
                        if (selectedTab == 0) {
                            ElysiaGradientPillButton(
                                text = "写一篇",
                                onClick = { creatingDiary = true },
                                horizontalPadding = 12.dp,
                                verticalPadding = 6.dp,
                            )
                        }
                    },
                )
            },
        ) { inner ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = palette.capsuleBg,
                    border = BorderStroke(1.dp, palette.capsuleBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MemoryDiaryTabPill(
                            label = "心事花笺",
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            modifier = Modifier.weight(1f),
                        )
                        MemoryDiaryTabPill(
                            label = "长期印象",
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (selectedTab == 0) {
                    DiaryTabContent(
                        creating = creatingDiary,
                        onDismissCreate = { creatingDiary = false },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    MemoryTabContent(
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoryDiaryTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgModifier = if (selected) {
        Modifier.background(
            Brush.horizontalGradient(listOf(PinkPrimary, IrisPurple)),
            RoundedCornerShape(18.dp),
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .then(bgModifier)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
