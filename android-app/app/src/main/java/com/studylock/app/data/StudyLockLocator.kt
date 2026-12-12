package com.studylock.app.data

import android.content.Context
import com.studylock.app.core.ForegroundBlockEvaluator
import com.studylock.app.core.StudyLockEngine

object StudyLockLocator {
    @Volatile
    private var engineInstance: StudyLockEngine? = null

    val evaluator: ForegroundBlockEvaluator = ForegroundBlockEvaluator()

    fun engine(context: Context): StudyLockEngine {
        return engineInstance ?: synchronized(this) {
            engineInstance ?: StudyLockEngine(
                storage = SharedPrefsLockStorage(context.applicationContext),
                clock = SystemClockProvider(context.applicationContext)
            ).also { engineInstance = it }
        }
    }
}
