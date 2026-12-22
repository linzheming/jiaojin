package com.example.myapplication.alert

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings

class AlarmPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val audioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var focusRequest: AudioFocusRequest? = null
    private var previousAlarmVolume: Int? = null
    private var playing = false

    @Synchronized
    fun start(modes: AlertModes) {
        if (playing) return
        if (!modes.sound && !modes.vibration) return
        playing = true
        if (modes.sound) {
            boostAlarmVolume()
            requestAudioFocus()
            startSound()
        }
        if (modes.vibration) {
            startVibration()
        }
    }

    @Synchronized
    fun stop() {
        if (!playing) return
        playing = false
        releaseSound()
        stopVibration()
        abandonAudioFocus()
        restoreAlarmVolume()
    }

    private fun boostAlarmVolume() {
        try {
            val current = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            previousAlarmVolume = current
            if (max > 0 && current != max) {
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)
            }
        } catch (_: SecurityException) {
            previousAlarmVolume = null
        }
    }

    private fun restoreAlarmVolume() {
        val previous = previousAlarmVolume ?: return
        previousAlarmVolume = null
        if (previous == audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)) return
        try {
            val current = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            // 只有音量仍停留在提醒时拉到的最大值才恢复，避免覆盖用户期间的手动调整。
            if (current == max) {
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, previous, 0)
            }
        } catch (_: SecurityException) {
        }
    }

    private fun requestAudioFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(audioAttributes)
                    .setAcceptsDelayedFocusGain(false)
                    .setWillPauseWhenDucked(false)
                    .setOnAudioFocusChangeListener { }
                    .build()
                audioManager.requestAudioFocus(request)
                focusRequest = request
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(null, AudioManager.STREAM_ALARM, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            }
        } catch (_: SecurityException) {
        }
    }

    private fun abandonAudioFocus() {
        val request = focusRequest
        focusRequest = null
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (request != null) audioManager.abandonAudioFocusRequest(request)
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
        } catch (_: SecurityException) {
        }
    }

    private fun startVibration() {
        val target = resolveVibrator() ?: return
        vibrator = target
        val timings = longArrayOf(0, 800, 500)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                target.vibrate(VibrationEffect.createWaveform(timings, 0), audioAttributes)
            } else {
                @Suppress("DEPRECATION")
                target.vibrate(timings, 0)
            }
        } catch (_: Exception) {
            vibrator = null
        }
    }

    private fun resolveVibrator(): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Exception) {
        null
    }

    private fun stopVibration() {
        val current = vibrator
        vibrator = null
        try {
            current?.cancel()
        } catch (_: Exception) {
        }
    }

    private fun startSound() {
        for (uri in candidateUris()) {
            val player = MediaPlayer()
            try {
                player.setAudioAttributes(audioAttributes)
                player.setDataSource(appContext, uri)
                player.isLooping = true
                player.setWakeMode(appContext, PowerManager.PARTIAL_WAKE_LOCK)
                player.setOnErrorListener { failedPlayer, _, _ ->
                    if (mediaPlayer === failedPlayer) {
                        mediaPlayer = null
                    }
                    runCatching { failedPlayer.release() }
                    true
                }
                player.prepare()
                player.start()
                mediaPlayer = player
                return
            } catch (_: Exception) {
                runCatching { player.release() }
            }
        }
    }

    private fun candidateUris(): List<Uri> {
        val uris = mutableListOf<Uri>()
        fun add(uri: Uri?) {
            if (uri != null && uri !in uris) uris.add(uri)
        }
        try {
            add(RingtoneManager.getActualDefaultRingtoneUri(appContext, RingtoneManager.TYPE_ALARM))
        } catch (_: Exception) {
        }
        add(Settings.System.DEFAULT_ALARM_ALERT_URI)
        try {
            add(RingtoneManager.getActualDefaultRingtoneUri(appContext, RingtoneManager.TYPE_RINGTONE))
        } catch (_: Exception) {
        }
        add(Settings.System.DEFAULT_RINGTONE_URI)
        try {
            add(RingtoneManager.getActualDefaultRingtoneUri(appContext, RingtoneManager.TYPE_NOTIFICATION))
        } catch (_: Exception) {
        }
        add(Settings.System.DEFAULT_NOTIFICATION_URI)
        return uris
    }

    @Synchronized
    private fun releaseSound() {
        val player = mediaPlayer
        mediaPlayer = null
        if (player != null) {
            runCatching { player.stop() }
            runCatching { player.release() }
        }
    }
}
