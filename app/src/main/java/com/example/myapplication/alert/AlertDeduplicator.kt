package com.example.myapplication.alert

class AlertDeduplicator(private val windowMs: Long) {
    private var lastSignature: String? = null
    private var lastAtMs: Long = 0L

    @Synchronized
    fun shouldTrigger(signature: String, nowMs: Long): Boolean {
        val elapsed = nowMs - lastAtMs
        if (signature == lastSignature && elapsed in 0 until windowMs) return false
        lastSignature = signature
        lastAtMs = nowMs
        return true
    }
}
