package com.example.myapplication.alert

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.HandlerThread

class FlashPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val cameraManager = appContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager

    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var cameraId: String? = null
    private var blinking = false
    private var torchOn = false

    private val toggleRunnable = object : Runnable {
        override fun run() {
            if (!blinking) return
            val id = cameraId ?: return
            torchOn = !torchOn
            applyTorch(id, torchOn)
            handler?.postDelayed(this, BLINK_INTERVAL_MS)
        }
    }

    @Synchronized
    fun start() {
        if (blinking) return
        val id = resolveFlashCameraId() ?: return
        cameraId = id
        torchOn = false
        blinking = true
        val worker = HandlerThread("sms-alert-flash").also { it.start() }
        thread = worker
        handler = Handler(worker.looper).also { it.post(toggleRunnable) }
    }

    fun stop() {
        val worker: HandlerThread?
        val poster: Handler?
        val id: String?
        synchronized(this) {
            if (!blinking) return
            blinking = false
            worker = thread
            poster = handler
            id = cameraId
            thread = null
            handler = null
            cameraId = null
            torchOn = false
        }
        poster?.removeCallbacksAndMessages(null)
        if (poster != null && id != null) {
            // 关闭操作投递到同一闪烁线程，保证与正在进行的点亮操作按顺序执行。
            poster.post {
                applyTorch(id, false)
                worker?.quitSafely()
            }
        } else {
            worker?.quitSafely()
        }
    }

    private fun resolveFlashCameraId(): String? {
        val manager = cameraManager ?: return null
        if (!appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) return null
        return try {
            val withFlash = manager.cameraIdList.mapNotNull { id ->
                val characteristics = manager.getCameraCharacteristics(id)
                if (characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true) {
                    id to characteristics
                } else {
                    null
                }
            }
            val backCamera = withFlash.firstOrNull { (_, characteristics) ->
                characteristics.get(CameraCharacteristics.LENS_FACING) ==
                    CameraCharacteristics.LENS_FACING_BACK
            }
            (backCamera ?: withFlash.firstOrNull())?.first
        } catch (_: Exception) {
            null
        }
    }

    private fun applyTorch(id: String, enabled: Boolean) {
        val manager = cameraManager ?: return
        try {
            manager.setTorchMode(id, enabled)
        } catch (_: Exception) {
        }
    }

    private companion object {
        const val BLINK_INTERVAL_MS = 300L
    }
}
