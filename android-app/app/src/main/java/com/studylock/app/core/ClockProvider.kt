package com.studylock.app.core

interface ClockProvider {
    fun elapsedRealtimeMs(): Long
    fun currentWallTimeMs(): Long
    fun bootCount(): Int
}
