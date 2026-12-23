package com.example.myapplication.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.myapplication.alert.AlertModes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "sms_guard_settings")

data class GuardSettings(
    val guardEnabled: Boolean,
    val keywords: List<String>,
    val modes: AlertModes = AlertModes(),
    val onboardingCompleted: Boolean = false,
)

class SettingsStore(context: Context) {
    private val appContext: Context = context.applicationContext

    private val preferences: Flow<Preferences> = appContext.dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }

    val settings: Flow<GuardSettings> = preferences.map(::parseSettings)

    suspend fun snapshot(): GuardSettings = parseSettings(preferences.first())

    suspend fun addKeyword(raw: String) {
        val keyword = sanitize(raw)
        if (keyword.isEmpty()) return
        appContext.dataStore.edit { prefs ->
            val current = parseKeywords(prefs[KEYWORDS]).toMutableList()
            if (current.none { it.equals(keyword, ignoreCase = true) }) {
                current += keyword
                prefs[KEYWORDS] = current.joinToString(KEYWORD_SEPARATOR)
            }
        }
    }

    suspend fun removeKeyword(keyword: String) {
        appContext.dataStore.edit { prefs ->
            val remaining = parseKeywords(prefs[KEYWORDS]).filterNot { it == keyword }
            prefs[KEYWORDS] = remaining.joinToString(KEYWORD_SEPARATOR)
        }
    }

    suspend fun setGuardEnabled(enabled: Boolean) {
        appContext.dataStore.edit { prefs -> prefs[GUARD_ENABLED] = enabled }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        appContext.dataStore.edit { prefs -> prefs[ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        appContext.dataStore.edit { prefs -> prefs[SOUND_ENABLED] = enabled }
    }

    suspend fun setVibrationEnabled(enabled: Boolean) {
        appContext.dataStore.edit { prefs -> prefs[VIBRATION_ENABLED] = enabled }
    }

    suspend fun setFlashEnabled(enabled: Boolean) {
        appContext.dataStore.edit { prefs -> prefs[FLASH_ENABLED] = enabled }
    }

    suspend fun setScreenFlashEnabled(enabled: Boolean) {
        appContext.dataStore.edit { prefs -> prefs[SCREEN_FLASH_ENABLED] = enabled }
    }

    private fun parseSettings(prefs: Preferences): GuardSettings {
        val guardEnabled = prefs[GUARD_ENABLED] ?: false
        return GuardSettings(
            guardEnabled = guardEnabled,
            keywords = parseKeywords(prefs[KEYWORDS]),
            modes = AlertModes(
                sound = prefs[SOUND_ENABLED] ?: true,
                vibration = prefs[VIBRATION_ENABLED] ?: true,
                flash = prefs[FLASH_ENABLED] ?: true,
                screenFlash = prefs[SCREEN_FLASH_ENABLED] ?: true,
            ),
            onboardingCompleted = prefs[ONBOARDING_COMPLETED] ?: guardEnabled,
        )
    }

    private fun parseKeywords(raw: String?): List<String> {
        if (raw == null) return DEFAULT_KEYWORDS
        return raw.split(KEYWORD_SEPARATOR)
            .map(::sanitize)
            .filter(String::isNotEmpty)
            .distinctBy { it.lowercase() }
    }

    private fun sanitize(raw: String): String = raw.replace('\n', ' ').replace('\r', ' ').trim()

    companion object {
        val DEFAULT_KEYWORDS = listOf(
            "未按规定停放",
            "立即驶离",
            "违停",
            "挪车",
            "违法停车",
            "违反规定停放",
        )
        private const val KEYWORD_SEPARATOR = "\n"
        private val KEYWORDS = stringPreferencesKey("keywords")
        private val GUARD_ENABLED = booleanPreferencesKey("guard_enabled")
        private val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        private val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        private val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        private val FLASH_ENABLED = booleanPreferencesKey("flash_enabled")
        private val SCREEN_FLASH_ENABLED = booleanPreferencesKey("screen_flash_enabled")
    }
}
