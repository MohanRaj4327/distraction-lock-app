package com.studylock.app.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.studylock.app.core.ClockProvider

class SystemClockProvider(private val context: Context) : ClockProvider {
    override fun elapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()

    override fun currentWallTimeMs(): Long = System.currentTimeMillis()

    override fun bootCount(): Int {
        return try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        } catch (_: Exception) {
            0
        }
    }
}
