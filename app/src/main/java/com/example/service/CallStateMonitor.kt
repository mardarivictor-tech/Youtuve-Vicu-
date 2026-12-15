package com.example.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat

/**
 * Monitors incoming and outgoing cellular calls via [TelephonyCallback] (API 31+)
 * or [PhoneStateListener] (API 24-30) when READ_PHONE_STATE is granted.
 */
class CallStateMonitor(
    private val context: Context,
    private val onCallActive: () -> Unit,
    private val onCallIdle: () -> Unit,
) {
    private val telephonyManager: TelephonyManager? =
        context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

    private var isRegistered = false
    private var lastCallState: Int = TelephonyManager.CALL_STATE_IDLE

    private var modernCallback: TelephonyCallback? = null

    @Suppress("DEPRECATION")
    private var legacyListener: PhoneStateListener? = null

    fun hasPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun start() {
        if (isRegistered || telephonyManager == null || !hasPermission()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                registerModernCallback(telephonyManager)
            } else {
                registerLegacyListener(telephonyManager)
            }
            isRegistered = true
        } catch (_: SecurityException) {
            isRegistered = false
        }
    }

    fun stop() {
        if (!isRegistered || telephonyManager == null) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                modernCallback?.let { telephonyManager.unregisterTelephonyCallback(it) }
                modernCallback = null
            } else {
                @Suppress("DEPRECATION")
                legacyListener?.let { telephonyManager.listen(it, PhoneStateListener.LISTEN_NONE) }
                legacyListener = null
            }
        } catch (_: Exception) {
            // Ignore cleanup exceptions on older OEM builds
        } finally {
            isRegistered = false
            lastCallState = TelephonyManager.CALL_STATE_IDLE
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun registerModernCallback(manager: TelephonyManager) {
        val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
            override fun onCallStateChanged(state: Int) {
                handleCallState(state)
            }
        }
        modernCallback = callback
        manager.registerTelephonyCallback(context.mainExecutor, callback)
    }

    @Suppress("DEPRECATION")
    private fun registerLegacyListener(manager: TelephonyManager) {
        val listener = object : PhoneStateListener() {
            @Deprecated("Deprecated in Java")
            override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                handleCallState(state)
            }
        }
        legacyListener = listener
        manager.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
    }

    private fun handleCallState(state: Int) {
        if (state == lastCallState) return
        val previous = lastCallState
        lastCallState = state

        when (state) {
            TelephonyManager.CALL_STATE_RINGING,
            TelephonyManager.CALL_STATE_OFFHOOK -> {
                if (previous == TelephonyManager.CALL_STATE_IDLE) {
                    onCallActive()
                }
            }
            TelephonyManager.CALL_STATE_IDLE -> {
                if (previous != TelephonyManager.CALL_STATE_IDLE) {
                    onCallIdle()
                }
            }
        }
    }
}
