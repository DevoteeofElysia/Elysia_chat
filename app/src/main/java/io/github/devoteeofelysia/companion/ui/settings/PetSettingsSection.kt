package io.github.devoteeofelysia.companion.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.pet.ElysiaPetOverlayService
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGlassCard
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGradientPillButton
import io.github.devoteeofelysia.companion.ui.theme.ElysiaPillBadge
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import io.github.devoteeofelysia.companion.ui.theme.PinkPrimary
import kotlin.math.roundToInt

/**
 * 偏好设置中的「爱莉悬浮桌宠」完整配置区：
 * 总开关 + 悬浮窗权限授权 + 好感/心情展示 + 置顶/开机自启/穿屏/静音/游戏防遮挡 + 大小/透明度/速度 + 互动功能开关。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PetSettingsSection() {
    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val petStore = app.container.petStore
    val config by petStore.config.collectAsStateWithLifecycle()
    val petState by petStore.state.collectAsStateWithLifecycle()
    val palette = LocalElysiaPalette.current

    var hasOverlayPerm by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPerm = Settings.canDrawOverlays(context)
                if (hasOverlayPerm && petStore.config.value.enabled) {
                    ElysiaPetOverlayService.syncRunningState(context, true)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val openOverlayPerm: () -> Unit = {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure {
                Toast.makeText(context, "请到系统设置 → 应用权限中开启「显示在其他应用上层」", Toast.LENGTH_LONG).show()
            }
    }

    ElysiaGlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "爱莉悬浮桌宠 ♪",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "物理抛落回弹 · 全手势互动 · 自动避让游戏界面",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.subtitleColor,
                )
            }
            ElysiaPillBadge(
                text = if (config.enabled && hasOverlayPerm) "● 陪伴中" else "未开启",
                containerColor = if (config.enabled && hasOverlayPerm) palette.pillPinkBg else palette.pillPurpleBg,
                contentColor = if (config.enabled && hasOverlayPerm) palette.pillPinkFg else palette.pillPurpleFg,
            )
        }

        Spacer(Modifier.height(10.dp))

        // 总开关（关闭时自动折叠以下所有桌宠子项，保持设置页清爽）
        PetSwitchRow(
            title = "开启手机悬浮桌宠",
            subtitle = if (hasOverlayPerm) "悬浮窗权限已就绪，长按爱莉可唤出快捷面板" else "需先授予「显示在其他应用上层」权限",
            checked = config.enabled,
            onCheckedChange = { enable ->
                if (enable && !Settings.canDrawOverlays(context)) {
                    petStore.updateConfig { it.copy(enabled = true) }
                    openOverlayPerm()
                } else {
                    petStore.updateConfig { it.copy(enabled = enable) }
                    ElysiaPetOverlayService.syncRunningState(context, enable)
                }
            },
        )

        AnimatedVisibility(visible = config.enabled) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(10.dp))

                // 好感度 & 心情值状态栏
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, palette.cardBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .background(Brush.linearGradient(listOf(palette.pillPinkBg, palette.pillPurpleBg)))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "♥ 羁绊 Lv.${petState.level} · ${petState.levelTitle}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val progressText = if (petState.level < 5) {
                                "好感度 ${petState.affection} / ${petState.nextLevelThreshold}"
                            } else {
                                "好感度 ${petState.affection} · 已满级♪"
                            }
                            Text(
                                text = progressText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "心情 ${petState.mood}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.pillPinkFg,
                            )
                            Text(
                                text = petState.moodLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (!hasOverlayPerm) {
                    Spacer(Modifier.height(8.dp))
                    ElysiaGradientPillButton(
                        text = "前往授予悬浮窗权限",
                        onClick = openOverlayPerm,
                        horizontalPadding = 16.dp,
                        verticalPadding = 8.dp,
                    )
                }

        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = palette.topBarBorder)
        Spacer(Modifier.height(6.dp))

        PetSwitchRow(
            title = "置顶显示（游戏 / 视频上层）",
            subtitle = "让爱莉悬浮在桌面与其他应用之上",
            checked = config.alwaysOnTop,
            onCheckedChange = { v -> petStore.updateConfig { it.copy(alwaysOnTop = v) } },
        )
        PetSwitchRow(
            title = "开机自动唤醒桌宠",
            subtitle = "手机重启完成后自动恢复爱莉桌宠",
            checked = config.bootAutoStart,
            onCheckedChange = { v -> petStore.updateConfig { it.copy(bootAutoStart = v) } },
        )
        PetSwitchRow(
            title = "允许贴边穿屏（半身藏边）",
            subtitle = "拖到屏幕边缘可半身藏边休息，轻点即唤醒",
            checked = config.allowOffscreenEdge,
            onCheckedChange = { v -> petStore.updateConfig { it.copy(allowOffscreenEdge = v) } },
        )
        PetSwitchRow(
            title = "游戏防遮挡避让",
            subtitle = "气泡不抢焦点、横屏自动收窄并减少打扰",
            checked = config.gameSafeMode,
            onCheckedChange = { v -> petStore.updateConfig { it.copy(gameSafeMode = v) } },
        )
        PetSwitchRow(
            title = "静音模式（仅气泡文字）",
            subtitle = "静默陪伴，不播放额外互动提示音",
            checked = config.muted,
            onCheckedChange = { v -> petStore.updateConfig { it.copy(muted = v) } },
        )

        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = palette.topBarBorder)
        Spacer(Modifier.height(8.dp))

        PetSliderRow(
            label = "桌宠大小",
            valueText = "${(config.scale * 100).roundToInt()}%",
            value = config.scale,
            range = 0.65f..1.45f,
            onValueChange = { v -> petStore.updateConfig { it.copy(scale = v) } },
        )
        PetSliderRow(
            label = "透明度",
            valueText = "${(config.alpha * 100).roundToInt()}%",
            value = config.alpha,
            range = 0.35f..1.0f,
            onValueChange = { v -> petStore.updateConfig { it.copy(alpha = v) } },
        )
        PetSliderRow(
            label = "物理 / 动作速度",
            valueText = String.format("%.1fx", config.speed),
            value = config.speed,
            range = 0.5f..1.8f,
            onValueChange = { v -> petStore.updateConfig { it.copy(speed = v) } },
        )

        Spacer(Modifier.height(8.dp))
        Text(
            text = "互动与联动功能选择",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PetFeatureChip("物理抛落回弹", config.physicsEnabled) {
                petStore.updateConfig { it.copy(physicsEnabled = !it.physicsEnabled) }
            }
            PetFeatureChip("快速划过抚摸", config.strokeEnabled) {
                petStore.updateConfig { it.copy(strokeEnabled = !it.strokeEnabled) }
            }
            PetFeatureChip("连续点击反应", config.multiTapEnabled) {
                petStore.updateConfig { it.copy(multiTapEnabled = !it.multiTapEnabled) }
            }
            PetFeatureChip("深夜时间感知", config.nightSenseEnabled) {
                petStore.updateConfig { it.copy(nightSenseEnabled = !it.nightSenseEnabled) }
            }
            PetFeatureChip("聊天 / 提醒联动", config.appEventLinkEnabled) {
                petStore.updateConfig { it.copy(appEventLinkEnabled = !it.appEventLinkEnabled) }
            }
        }
            }
        }
    }
}

@Composable
private fun PetSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PetSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    val palette = LocalElysiaPalette.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = palette.pillPinkFg,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = PinkPrimary,
                activeTrackColor = PinkPrimary,
            ),
        )
    }
}

@Composable
private fun PetFeatureChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (selected) palette.pillPinkBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, if (selected) PinkPrimary.copy(alpha = 0.5f) else palette.cardBorder),
    ) {
        Text(
            text = if (selected) "✓ $label" else label,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) palette.pillPinkFg else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
