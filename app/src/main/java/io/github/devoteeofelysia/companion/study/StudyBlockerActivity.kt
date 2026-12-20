package io.github.devoteeofelysia.companion.study

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import io.github.devoteeofelysia.companion.data.settings.SettingsStore
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.MainActivity
import io.github.devoteeofelysia.companion.R
import io.github.devoteeofelysia.companion.ui.theme.ElysiaBackdrop
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGradientPillButton
import io.github.devoteeofelysia.companion.ui.theme.ElysiaTheme
import io.github.devoteeofelysia.companion.ui.theme.IrisPurple
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import io.github.devoteeofelysia.companion.ui.theme.PinkPrimary
import kotlinx.coroutines.delay

/**
 * 当用户在学习时段打开黑名单软件（或超时未离开）时，自动切回爱莉并弹出的全屏催学拦截页。
 * 支持「温柔反悔锁」：长按 5 秒才可紧急提前结束专注，防止手滑破功。
 */
class StudyBlockerActivity : ComponentActivity() {

    private var appNameState = mutableStateOf("分心应用")
    private var quoteState = mutableStateOf(StudyStore.URGE_QUOTES.first())
    private var isOverstayState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyIntent(intent)
        val app = application as CompanionApp
        val store = app.container.studyStore

        setContent {
            val themeMode by app.container.settings.themeMode
                .collectAsStateWithLifecycle(initialValue = SettingsStore.THEME_SYSTEM)
            val darkTheme = when (themeMode) {
                SettingsStore.THEME_LIGHT -> false
                SettingsStore.THEME_DARK -> true
                else -> isSystemInDarkTheme()
            }
            ElysiaTheme(darkTheme = darkTheme) {
                StudyBlockerScreen(
                    store = store,
                    blockedAppName = appNameState.value,
                    quote = quoteState.value,
                    isOverstay = isOverstayState.value,
                    onGoStudy = {
                        startActivity(
                            Intent(this, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                        )
                        finish()
                    },
                    onForceEndFocus = {
                        store.stopSession()
                        store.updateConfig { it.copy(scheduleEnabled = false) }
                        StudyMonitorService.syncRunning(this)
                        finish()
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyIntent(intent)
    }

    private fun applyIntent(intent: Intent?) {
        appNameState.value = intent?.getStringExtra(EXTRA_APP_NAME) ?: "分心应用"
        quoteState.value = intent?.getStringExtra(EXTRA_QUOTE) ?: StudyStore.URGE_QUOTES.first()
        isOverstayState.value = intent?.getBooleanExtra(EXTRA_OVERSTAY, false) ?: false
    }

    companion object {
        const val EXTRA_APP_NAME = "app_name"
        const val EXTRA_PKG = "pkg"
        const val EXTRA_QUOTE = "quote"
        const val EXTRA_OVERSTAY = "overstay"
    }
}

@Composable
private fun StudyBlockerScreen(
    store: StudyStore,
    blockedAppName: String,
    quote: String,
    isOverstay: Boolean,
    onGoStudy: () -> Unit,
    onForceEndFocus: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    val config by store.config.collectAsStateWithLifecycle()
    val state by store.state.collectAsStateWithLifecycle()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var holding by remember { mutableStateOf(false) }
    var holdProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    LaunchedEffect(holding) {
        if (!holding) {
            holdProgress = 0f
            return@LaunchedEffect
        }
        val totalMs = 5000L
        val step = 50L
        var elapsed = 0L
        while (holding && elapsed < totalMs) {
            delay(step)
            elapsed += step
            holdProgress = (elapsed.toFloat() / totalMs).coerceIn(0f, 1f)
        }
        if (holding && holdProgress >= 1f) {
            onForceEndFocus()
        }
    }

    val rem = state.remainingSeconds(nowMs)
    val badgeText = if (state.phase == StudyPhase.FOCUSING) {
        val reason = if (isOverstay) "停留超时" else "已拦截"
        "$reason：$blockedAppName · 剩余 %02d:%02d".format(rem / 60, rem % 60)
    } else {
        "定时自习监督中 · 已拦截：$blockedAppName"
    }

    ElysiaBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Transparent,
            ) {
                Box(
                    modifier = Modifier
                        .background(Brush.horizontalGradient(listOf(PinkPrimary, IrisPurple)))
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }

            Image(
                painter = painterResource(R.drawable.elysia_pet_swing),
                contentDescription = "爱莉希雅监督中",
                modifier = Modifier.height(250.dp),
                contentScale = ContentScale.Fit,
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                border = BorderStroke(1.5.dp, palette.cardBorder),
                shadowElevation = 6.dp,
            ) {
                Text(
                    text = "“$quote”",
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ElysiaGradientPillButton(
                    text = "乖乖回去学习 ♪",
                    onClick = onGoStudy,
                    horizontalPadding = 32.dp,
                    verticalPadding = 13.dp,
                )

                if (config.gentleLockEnabled) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        holding = true
                                        tryAwaitRelease()
                                        holding = false
                                    }
                                )
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, palette.cardBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = if (holding) "正在解除温柔锁…保持按住 5 秒" else "温柔反悔锁已开启 · 长按此处 5 秒可紧急提前结束",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (holdProgress > 0f) {
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { holdProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(99.dp)),
                                    color = PinkPrimary,
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .pointerInput(Unit) {
                                detectTapGestures(onTap = { onForceEndFocus() })
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    ) {
                        Text(
                            text = "提前结束本轮专注",
                            modifier = Modifier.padding(vertical = 10.dp),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
