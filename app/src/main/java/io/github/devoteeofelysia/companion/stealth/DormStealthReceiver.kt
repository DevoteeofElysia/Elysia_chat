package io.github.devoteeofelysia.companion.stealth

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class DormStealthReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == DormStealthManager.ACTION_TOGGLE_STEALTH) {
            DormStealthManager.toggleStealth(context)
        }
    }
}
