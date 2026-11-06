package io.github.devoteeofelysia.companion.notify

import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 提醒到点时的响铃，走闹钟音频通道，最多响 20 秒。 */
object ReminderRinger {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var ringtone: Ringtone? = null
    private var stopJob: Job? = null

    fun ring(context: Context, seconds: Long = 60) {
        stop()
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return
        val sound = RingtoneManager.getRingtone(context.applicationContext, uri) ?: return
        sound.audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        sound.play()
        ringtone = sound
        stopJob = scope.launch {
            delay(seconds * 1000)
            stop()
        }
    }

    fun stop() {
        stopJob?.cancel()
        stopJob = null
        runCatching { ringtone?.stop() }
        ringtone = null
    }
}
