package com.studylock.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.studylock.app.data.StudyLockLocator

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val snapshot = StudyLockLocator.engine(context).getSnapshot()
        if (snapshot.isLocked) {
            StudyLockForegroundService.start(context)
        }
    }
}
