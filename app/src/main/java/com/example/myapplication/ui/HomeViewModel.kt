package com.example.myapplication.ui

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.alert.ActiveAlert
import com.example.myapplication.alert.AlertModes
import com.example.myapplication.alert.AlertStatus
import com.example.myapplication.data.SettingsStore
import com.example.myapplication.service.GuardService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PermissionState(
    val smsGranted: Boolean = false,
    val notificationsGranted: Boolean = false,
    val fullScreenIntentGranted: Boolean = true,
    val notificationListenerGranted: Boolean = false,
)

data class HomeUiState(
    val keywords: List<String> = emptyList(),
    val guardEnabled: Boolean = false,
    val alertModes: AlertModes = AlertModes(),
    val serviceRunning: Boolean = false,
    val activeAlert: ActiveAlert? = null,
    val smsPermissionGranted: Boolean = false,
    val notificationsGranted: Boolean = false,
    val fullScreenIntentGranted: Boolean = true,
    val notificationListenerGranted: Boolean = false,
    val loaded: Boolean = false,
    val onboardingCompleted: Boolean = false,
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsStore = SettingsStore(application)
    private val permissions = MutableStateFlow(readPermissions())

    val uiState: StateFlow<HomeUiState> = combine(
        settingsStore.settings,
        AlertStatus.serviceRunning,
        AlertStatus.activeAlert,
        permissions,
    ) { settings, serviceRunning, activeAlert, permissionState ->
        HomeUiState(
            keywords = settings.keywords,
            guardEnabled = settings.guardEnabled,
            alertModes = settings.modes,
            serviceRunning = serviceRunning,
            activeAlert = activeAlert,
            smsPermissionGranted = permissionState.smsGranted,
            notificationsGranted = permissionState.notificationsGranted,
            fullScreenIntentGranted = permissionState.fullScreenIntentGranted,
            notificationListenerGranted = permissionState.notificationListenerGranted,
            loaded = true,
            onboardingCompleted = settings.onboardingCompleted,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun refreshPermissions() {
        permissions.value = readPermissions()
    }

    fun addKeyword(raw: String) {
        viewModelScope.launch { settingsStore.addKeyword(raw) }
    }

    fun removeKeyword(keyword: String) {
        viewModelScope.launch { settingsStore.removeKeyword(keyword) }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setSoundEnabled(enabled) }
    }

    fun setVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setVibrationEnabled(enabled) }
    }

    fun setFlashEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setFlashEnabled(enabled) }
    }

    fun setScreenFlashEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setScreenFlashEnabled(enabled) }
    }

    fun enableGuard() {
        viewModelScope.launch {
            settingsStore.setGuardEnabled(true)
            GuardService.startGuard(getApplication())
        }
    }

    fun disableGuard() {
        viewModelScope.launch {
            settingsStore.setGuardEnabled(false)
            GuardService.stopGuard(getApplication())
        }
    }

    fun completeOnboarding(enableGuard: Boolean = true) {
        viewModelScope.launch {
            settingsStore.setOnboardingCompleted(true)
            if (enableGuard) {
                settingsStore.setGuardEnabled(true)
                GuardService.startGuard(getApplication())
            }
        }
    }

    fun restartOnboarding() {
        viewModelScope.launch {
            settingsStore.setOnboardingCompleted(false)
        }
    }

    fun recoverGuardIfNeeded() {
        if (!permissions.value.smsGranted) return
        val state = uiState.value
        if (state.loaded && state.guardEnabled && !state.serviceRunning && state.keywords.isNotEmpty()) {
            GuardService.startGuard(getApplication())
        }
    }

    fun stopAlert() {
        GuardService.stopAlert(getApplication())
    }

    fun testAlert() {
        GuardService.testAlert(getApplication())
    }

    private fun readPermissions(): PermissionState {
        val app = getApplication<Application>()
        val smsGranted =
            ContextCompat.checkSelfPermission(app, Manifest.permission.RECEIVE_SMS) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(app, Manifest.permission.READ_SMS) ==
                PackageManager.PERMISSION_GRANTED
        val notificationsGranted = NotificationManagerCompat.from(app).areNotificationsEnabled()
        val fullScreenIntentGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            app.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() == true
        } else {
            true
        }
        val notificationListenerGranted =
            NotificationManagerCompat.getEnabledListenerPackages(app).contains(app.packageName)
        return PermissionState(
            smsGranted = smsGranted,
            notificationsGranted = notificationsGranted,
            fullScreenIntentGranted = fullScreenIntentGranted,
            notificationListenerGranted = notificationListenerGranted,
        )
    }
}
