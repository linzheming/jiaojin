package com.example.myapplication.alert

data class AlertModes(
    val sound: Boolean = true,
    val vibration: Boolean = true,
    val flash: Boolean = true,
    val screenFlash: Boolean = true,
) {
    val anyEnabled: Boolean get() = sound || vibration || flash || screenFlash
}
