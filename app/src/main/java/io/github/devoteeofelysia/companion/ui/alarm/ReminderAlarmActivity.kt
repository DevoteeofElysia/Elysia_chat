package io.github.devoteeofelysia.companion.ui.alarm

import android.app.NotificationManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import io.github.devoteeofelysia.companion.notify.ReminderRinger
import io.github.devoteeofelysia.companion.ui.theme.ElysiaAvatar
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIcons
import io.github.devoteeofelysia.companion.ui.theme.ElysiaTheme
import io.github.devoteeofelysia.companion.ui.theme.PinkSoft
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * 提醒到点的全屏页：锁屏也能弹出来，点按钮或向下滑动即可关闭。
 */
class ReminderAlarmActivity : ComponentActivity() {

    private val titleState = androidx.compose.runtime.mutableStateOf("")
    private val textState = androidx.compose.runtime.mutableStateOf("")
    private var currentNotificationId: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        applyIntent(intent)

        setContent {
            ElysiaTheme(darkTheme = true) {
                AlarmScreen(
                    eventTitle = titleState.value,
                    message = textState.value,
                    onStop = { finishAlarm(currentNotificationId) },
                )
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyIntent(intent)
    }

    private fun applyIntent(intent: android.content.Intent) {
        titleState.value = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        textState.value = intent.getStringExtra(EXTRA_TEXT).orEmpty()
        currentNotificationId = intent.getIntExtra(EXTRA_ID, 0)
    }

    private fun finishAlarm(notificationId: Int) {
        ReminderRinger.stop()
        if (notificationId != 0) {
            NotificationManagerCompat.from(this).cancel(notificationId)
        }
        finish()
    }

    companion object {
        const val EXTRA_TITLE = "alarm_title"
        const val EXTRA_TEXT = "alarm_text"
        const val EXTRA_ID = "alarm_id"
    }
}

@Composable
private fun AlarmScreen(eventTitle: String, message: String, onStop: () -> Unit) {
    var dragAmount by remember { mutableFloatStateOf(0f) }
    val nowTime = remember { LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF141022), Color(0xFF281838), Color(0xFF19152B))
                )
            )
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, amount -> dragAmount += amount },
                    onDragEnd = {
                        if (dragAmount > 120f) onStop()
                        dragAmount = 0f
                    },
                    onDragCancel = { dragAmount = 0f },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        // 中心星海粉紫晕染
        Box(
            modifier = Modifier
                .size(300.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            Color(0x40F2A7C3),
                            Color(0x1FA27EE8),
                            Color.Transparent,
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = PinkSoft.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, PinkSoft.copy(alpha = 0.38f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ElysiaIcons.Sparkle(tint = Color(0xFFF7C3D8), modifier = Modifier.size(13.dp))
                    Text(
                        text = "流 光 提 醒",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFF7C3D8),
                    )
                    ElysiaIcons.Sparkle(tint = Color(0xFFF7C3D8), modifier = Modifier.size(13.dp))
                }
            }

            Spacer(Modifier.height(26.dp))

            Box(
                modifier = Modifier.size(132.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = PinkSoft.copy(alpha = 0.35f),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                    drawCircle(
                        color = Color(0x73AAD4F8),
                        radius = size.minDimension * 0.42f,
                        style = Stroke(
                            width = 1.3.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                        ),
                    )
                }
                ElysiaAvatar(size = 96.dp, ringWidth = 2.5.dp)
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = nowTime,
                fontSize = 42.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFFFF5FA),
                letterSpacing = 1.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = eventTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFFFD8EA),
                textAlign = TextAlign.Center,
            )

            if (message.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xD12C1F40),
                    border = BorderStroke(1.dp, PinkSoft.copy(alpha = 0.28f)),
                ) {
                    Text(
                        text = message,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFF3DCE9),
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(Modifier.height(38.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(27.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFFF299C0), Color(0xFFC58AE8))))
                    .clickable(onClick = onStop),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "收到了，这就去♪",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF2B1126),
                )
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "也可向下滑动关闭 · 响铃约 30 秒后自动停止",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFB899C2),
                textAlign = TextAlign.Center,
            )
        }
    }
}
