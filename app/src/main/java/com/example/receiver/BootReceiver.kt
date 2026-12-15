package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.SettingsRepository
import com.example.service.MediaControlService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Automatically starts [MediaControlService] after device reboot when Autostart is enabled.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != "android.intent.action.QUICKBOOT_POWERON"
        ) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = SettingsRepository(context.applicationContext)
                val settings = repo.getCurrentSettings()
                if (settings.autoStartOnBoot) {
                    MediaControlService.startService(context.applicationContext)
                }
            } catch (e: Exception) {
                // On Android 14+ some OEMs restrict mediaPlayback FGS start directly on boot.
                Log.w(TAG, "Unable to auto-start foreground service on boot: ${e.message}")
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "BootReceiver"
    }
}
