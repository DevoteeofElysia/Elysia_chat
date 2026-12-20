package io.github.devoteeofelysia.companion.ui.drawer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.devoteeofelysia.companion.BuildConfig
import io.github.devoteeofelysia.companion.ui.theme.ElysiaAvatar
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIcons
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette

object Screens {
    const val CHAT = "chat"
    const val MEMORY = "memory"
    const val DIARY = "diary"
    const val DDL = "ddl"
    const val TIMETABLE = "timetable"
    const val FLASHCARD = "flashcard"
    const val EXPENSE = "expense"
    const val GPA_REPORT = "gpa_report"
    const val LORE_BOOK = "lore_book"
    const val STUDY = "study"
    const val REMINDER = "reminder"
    const val COST = "cost"
    const val API_KEY = "api"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
}

@Composable
fun AppDrawerContent(
    current: String,
    onSelect: (String) -> Unit,
) {
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val palette = LocalElysiaPalette.current

    // 严守红线：抽屉宽度保持 62%
    ModalDrawerSheet(
        modifier = Modifier.width(screenWidth * 0.62f),
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        drawerShape = RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            // 顶部爱莉水晶名片卡
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, palette.cardBorder),
            ) {
                Row(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    palette.pillPinkBg,
                                    palette.pillPurpleBg,
                                )
                            )
                        )
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ElysiaAvatar(size = 44.dp, ringWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Eternal",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "爱莉希雅 · 永恒陪伴",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.subtitleColor,
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DrawerEntry("聊天", current == Screens.CHAT, { onSelect(Screens.CHAT) }) { tint ->
                    ElysiaIcons.Chat(tint)
                }
                DrawerEntry(
                    "记忆花笺",
                    current == Screens.MEMORY || current == Screens.DIARY,
                    { onSelect(Screens.MEMORY) },
                ) { tint ->
                    ElysiaIcons.Diary(tint)
                }
                DrawerEntry("乐土自习室", current == Screens.STUDY, { onSelect(Screens.STUDY) }) { tint ->
                    ElysiaIcons.Crystal(tint)
                }
                DrawerEntry("流光日程", current == Screens.DDL, { onSelect(Screens.DDL) }) { tint ->
                    ElysiaIcons.Bell(tint)
                }
                DrawerEntry("时光课表", current == Screens.TIMETABLE, { onSelect(Screens.TIMETABLE) }) { tint ->
                    ElysiaIcons.Diary(tint)
                }
                DrawerEntry("爱莉抽背", current == Screens.FLASHCARD, { onSelect(Screens.FLASHCARD) }) { tint ->
                    ElysiaIcons.Crystal(tint)
                }
                DrawerEntry("流光账本", current == Screens.EXPENSE, { onSelect(Screens.EXPENSE) }) { tint ->
                    ElysiaIcons.Coin(tint)
                }
                DrawerEntry("学业成长", current == Screens.GPA_REPORT, { onSelect(Screens.GPA_REPORT) }) { tint ->
                    ElysiaIcons.Sparkle(tint)
                }
                DrawerEntry("乐土典藏", current == Screens.LORE_BOOK, { onSelect(Screens.LORE_BOOK) }) { tint ->
                    ElysiaIcons.Crystal(tint)
                }
                DrawerEntry("灵感开销", current == Screens.COST, { onSelect(Screens.COST) }) { tint ->
                    ElysiaIcons.Coin(tint)
                }
                DrawerEntry("API 密钥", current == Screens.API_KEY, { onSelect(Screens.API_KEY) }) { tint ->
                    ElysiaIcons.Key(tint)
                }
                DrawerEntry("偏好设置", current == Screens.SETTINGS, { onSelect(Screens.SETTINGS) }) { tint ->
                    ElysiaIcons.Settings(tint)
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 8.dp),
                color = palette.topBarBorder,
            )
            Spacer(Modifier.height(8.dp))

            DrawerEntry("关于", current == Screens.ABOUT, { onSelect(Screens.ABOUT) }) { tint ->
                ElysiaIcons.Info(tint)
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = "v${BuildConfig.VERSION_NAME} · MIT · 同人自用",
                modifier = Modifier.padding(horizontal = 14.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

@Composable
private fun DrawerEntry(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    val palette = LocalElysiaPalette.current
    val fg = if (selected) palette.pillPinkFg else MaterialTheme.colorScheme.onSurfaceVariant
    val bgBrush = if (selected) {
        Brush.linearGradient(listOf(palette.pillPinkBg, palette.pillPurpleBg))
    } else {
        Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
    }
    val borderColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.32f) else Color.Transparent

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .background(bgBrush)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon(fg)
            Spacer(Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = fg,
            )
        }
    }
}
