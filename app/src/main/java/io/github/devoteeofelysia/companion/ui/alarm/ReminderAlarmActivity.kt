package io.github.devoteeofelysia.companion.ui.alarm

import android.app.NotificationManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import io.github.devoteeofelysia.companion.notify.ReminderRinger
import io.github.devoteeofelysia.companion.ui.theme.ElysiaTheme

/**
 * 提醒到点的全屏页：锁屏也能弹出来，必须点「关闭」才停。
 */
class ReminderAlarmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
        val notificationId = intent.getIntExtra(EXTRA_ID, 0)

        setContent {
            ElysiaTheme {
                AlarmScreen(
                    eventTitle = title,
                    message = text,
                    onStop = { finishAlarm(notificationId) },
                )
            }
        }
    }

    private fun finishAlarm(notificationId: Int) {
        ReminderRinger.stop()
        if (notificationId != 0) {
            NotificationManagerCompat.from(this).cancel(notificationId)
        }
        getSystemService(NotificationManager::class.java)?.cancelAll()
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF2A1630), Color(0xFF4A2340), Color(0xFF2A1630))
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "提 醒",
                style = MaterialTheme.typography.labelLarge,
                color = Color(0xFFF2A7C3),
            )
            Spacer(Modifier.height(22.dp))
            Text(
                text = eventTitle,
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFFF7DDE7),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(52.dp))
            Button(
                onClick = onStop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFF2A7C3),
                    contentColor = Color(0xFF3A1224),
                ),
            ) {
                Text("关闭", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
