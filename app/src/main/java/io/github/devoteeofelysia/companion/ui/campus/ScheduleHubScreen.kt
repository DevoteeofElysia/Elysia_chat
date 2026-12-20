package io.github.devoteeofelysia.companion.ui.campus

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.devoteeofelysia.companion.ui.theme.IrisPurple
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import io.github.devoteeofelysia.companion.ui.theme.PinkPrimary

/**
 * 合并后的统一「流光日程」枢纽页（v1.9.0）：
 * 在同一栏目内无缝切换两个细分选项——「截止日程」（DDL 倒计时与系统日历双向协同）与「时光课表」（7×10 水晶矩阵与作息表）。
 */
@Composable
fun ScheduleHubScreen(
    initialTab: Int = 0,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 1)) }

    val segmentBar: @Composable () -> Unit = {
        ScheduleSegmentSwitcher(
            selectedTab = selectedTab,
            onSelect = { selectedTab = it },
        )
    }

    Crossfade(
        targetState = selectedTab,
        animationSpec = tween(durationMillis = 220),
        modifier = Modifier.fillMaxSize(),
        label = "schedule_hub_tab",
    ) { tab ->
        if (tab == 0) {
            DdlScreen(
                onBack = onBack,
                embedded = true,
                subTabBar = segmentBar,
            )
        } else {
            TimetableScreen(
                onBack = onBack,
                embedded = true,
                subTabBar = segmentBar,
            )
        }
    }
}

@Composable
private fun ScheduleSegmentSwitcher(
    selectedTab: Int,
    onSelect: (Int) -> Unit,
) {
    val palette = LocalElysiaPalette.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        shape = RoundedCornerShape(18.dp),
        color = palette.capsuleBg,
        border = BorderStroke(1.dp, palette.capsuleBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            ScheduleTabPill(
                label = "✦ 截止日程",
                selected = selectedTab == 0,
                onClick = { onSelect(0) },
                modifier = Modifier.weight(1f),
            )
            ScheduleTabPill(
                label = "✦ 时光课表",
                selected = selectedTab == 1,
                onClick = { onSelect(1) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ScheduleTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgMod = if (selected) {
        Modifier.background(
            Brush.horizontalGradient(listOf(PinkPrimary, IrisPurple)),
            RoundedCornerShape(15.dp),
        )
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(15.dp))
            .then(bgMod)
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
