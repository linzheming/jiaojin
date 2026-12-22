package com.example.myapplication.alert

import kotlinx.coroutines.flow.MutableStateFlow

data class ActiveAlert(
    val sender: String,
    val body: String,
    val matchedKeywords: List<String>,
    val triggeredAt: Long,
)

object AlertStatus {
    val serviceRunning = MutableStateFlow(false)
    val activeAlert = MutableStateFlow<ActiveAlert?>(null)
}
