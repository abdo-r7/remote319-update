package com.noor.launcher.core.data.controls

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The flashlight through Android's torch API, which needs no camera permission. Android tells the
 * torch's state only through a callback, so NOOR registers one the first time the flashlight is
 * shown or switched, and keeps it: it costs nothing until the torch changes, and lets the
 * flashlight gesture know at once whether to turn it on or off.
 */
@Singleton
class AndroidTorch @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : Torch {
    private val cameras: CameraManager? = context.getSystemService(CameraManager::class.java)

    /** The camera whose flash is the flashlight: the back one, else any with a flash. */
    private val cameraId: String? by lazy { findFlashCamera() }

    private val maxLevel: Int by lazy {
        val id = cameraId ?: return@lazy 1
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@lazy 1
        runCatching { cameras?.getCameraCharacteristics(id)?.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) }
            .getOrNull()?.coerceAtLeast(1) ?: 1
    }

    private val current = MutableStateFlow<TorchState?>(null)
    private val listening = AtomicBoolean(false)

    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId != this@AndroidTorch.cameraId) return
            current.value = TorchState(present = true, available = true, on = enabled, level = readLevel(cameraId), maxLevel = maxLevel)
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId != this@AndroidTorch.cameraId) return
            // Another app has the camera: the flashlight cannot be switched until it lets go.
            current.value = TorchState(present = true, available = false, maxLevel = maxLevel)
        }

        override fun onTorchStrengthLevelChanged(cameraId: String, newStrengthLevel: Int) {
            if (cameraId != this@AndroidTorch.cameraId) return
            current.value = (current.value ?: TorchState(present = true, available = true, maxLevel = maxLevel)).copy(level = newStrengthLevel)
        }
    }

    override val state: Flow<TorchState> = flow {
        if (cameraId == null || cameras == null) {
            emit(TorchState())
            return@flow
        }
        listen()
        // Until Android answers, the flashlight is there and off.
        emit(current.value ?: TorchState(present = true, available = true, maxLevel = maxLevel))
        current.filterNotNull().collect { emit(it) }
    }.distinctUntilChanged()

    override suspend fun toggle(): Boolean {
        if (cameraId == null) return false
        listen()
        val now = current.value ?: withTimeoutOrNull(FIRST_STATE_TIMEOUT_MS) { current.filterNotNull().first() }
        if (now != null && !now.available) return false
        return set(on = now?.on != true)
    }

    override fun set(on: Boolean): Boolean {
        val id = cameraId ?: return false
        val manager = cameras ?: return false
        listen()
        return try {
            manager.setTorchMode(id, on)
            current.value = (current.value ?: TorchState(present = true, available = true, maxLevel = maxLevel)).copy(available = true, on = on)
            true
        } catch (e: CameraAccessException) {
            false
        } catch (e: IllegalArgumentException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }

    override fun setLevel(level: Int): Boolean {
        val id = cameraId ?: return false
        val manager = cameras ?: return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || maxLevel <= 1) return set(true)
        val clamped = level.coerceIn(1, maxLevel)
        listen()
        return try {
            manager.turnOnTorchWithStrengthLevel(id, clamped)
            current.value = TorchState(present = true, available = true, on = true, level = clamped, maxLevel = maxLevel)
            true
        } catch (e: CameraAccessException) {
            false
        } catch (e: IllegalArgumentException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }

    private fun listen() {
        val manager = cameras ?: return
        if (listening.compareAndSet(false, true)) {
            runCatching { manager.registerTorchCallback(callback, Handler(Looper.getMainLooper())) }
                .onFailure { listening.set(false) }
        }
    }

    private fun readLevel(id: String): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || maxLevel <= 1) return 1
        return runCatching { cameras?.getTorchStrengthLevel(id) }.getOrNull()?.coerceIn(1, maxLevel) ?: 1
    }

    private fun findFlashCamera(): String? {
        val manager = cameras ?: return null
        val ids = runCatching { manager.cameraIdList.toList() }.getOrDefault(emptyList())
        val withFlash = ids.filter { id ->
            runCatching { manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) }.getOrNull() == true
        }
        return withFlash.firstOrNull { id ->
            runCatching { manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) }.getOrNull() ==
                CameraCharacteristics.LENS_FACING_BACK
        } ?: withFlash.firstOrNull()
    }

    private companion object {
        /** How long a first switch waits for Android to say whether the flashlight is on. */
        const val FIRST_STATE_TIMEOUT_MS = 400L
    }
}
