package com.yvora.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.ViewConfiguration
import androidx.annotation.RequiresApi

/**
 * One in-flight stroke; the latest target wins.
 *
 * CameraX invokes the gesture recognizer on its analysis executor, while Android delivers
 * gesture callbacks on the supplied Handler. Keep state guarded and dispatch every gesture
 * from the main looper so camera-frame updates cannot race callback state transitions.
 */
@RequiresApi(26)
internal class ContinuousDrag(private val service: AccessibilityService) {
    companion object {
        private const val TAG = "YvoraContinuousDrag"
        private const val TRACKING_TIMEOUT_MS = 650L
        private const val MOVE_SEGMENT_MS = 80L
        private const val FINAL_SEGMENT_MS = 40L
    }

    private val handler = Handler(Looper.getMainLooper())
    private val stateLock = Any()
    private var previous: GestureDescription.StrokeDescription? = null
    private var active = false
    private var inFlight = false
    private var ending = false
    private var cancelling = false
    private var x = 0f
    private var y = 0f
    private var targetX = 0f
    private var targetY = 0f
    private var lastUpdate = 0L
    private var moveAfter = 0L
    private var generation = 0L

    val busy: Boolean
        get() = synchronized(stateLock) { active }

    val ready: Boolean
        get() = synchronized(stateLock) { active && !ending && previous != null }

    /**
     * Reserves the drag immediately, then starts dispatch on the main thread.
     * This method may be called from CameraX's analysis executor.
     */
    fun start(px: Float, py: Float): Boolean {
        synchronized(stateLock) {
            if (active || !px.isFinite() || !py.isFinite()) return false
            active = true
            ending = false
            cancelling = false
            inFlight = false
            previous = null
            x = px
            y = py
            targetX = px
            targetY = py
            lastUpdate = SystemClock.uptimeMillis()
            moveAfter = lastUpdate + ViewConfiguration.getLongPressTimeout() + 80L
        }

        if (handler.post { pump() }) return true
        synchronized(stateLock) { clearLocked() }
        Log.w(TAG, "Could not schedule drag start on the main looper")
        return false
    }

    /** Updates are cheap and thread-safe; the next continuation consumes the latest target. */
    fun move(px: Float, py: Float) {
        if (!px.isFinite() || !py.isFinite()) return
        synchronized(stateLock) {
            if (!active || ending) return
            targetX = px
            targetY = py
            lastUpdate = SystemClock.uptimeMillis()
        }
    }

    fun finish(cancel: Boolean = false) {
        val shouldPump = synchronized(stateLock) {
            if (!active) return
            if (cancel) cancelling = true
            ending = true
            !inFlight
        }
        if (shouldPump && !handler.post { pump() }) {
            synchronized(stateLock) { clearLocked() }
            Log.w(TAG, "Could not schedule drag finish on the main looper")
        }
    }

    fun disconnected() {
        synchronized(stateLock) { clearLocked() }
    }

    /** Must only be invoked on the main looper. */
    private fun pump() {
        synchronized(stateLock) {
            if (!active || inFlight) return

            val now = SystemClock.uptimeMillis()
            if (!ending && now - lastUpdate > TRACKING_TIMEOUT_MS) {
                ending = true
                cancelling = true
                Log.w(TAG, "Drag cancelled because hand tracking timed out")
            }

            val nx = if (!cancelling && previous != null) targetX else x
            val ny = if (!cancelling && previous != null) targetY else y
            val final = ending
            val path = Path().apply {
                moveTo(x, y)
                if (nx != x || ny != y) lineTo(nx, ny)
            }
            val token = generation

            try {
                val stroke = previous?.continueStroke(
                    path,
                    0L,
                    if (final) FINAL_SEGMENT_MS else MOVE_SEGMENT_MS,
                    !final
                ) ?: GestureDescription.StrokeDescription(
                    path,
                    0L,
                    (moveAfter - now).coerceAtLeast(80L),
                    !final
                )

                inFlight = true
                val callback = object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        synchronized(stateLock) {
                            if (token != generation) return
                            inFlight = false
                            x = nx
                            y = ny
                            previous = stroke

                            if (final) {
                                clearLocked()
                            } else if (!handler.post { pump() }) {
                                Log.w(TAG, "Could not schedule next drag continuation")
                                clearLocked()
                            }
                        }
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        synchronized(stateLock) {
                            if (token != generation) return
                            Log.w(TAG, "Android cancelled the active drag stroke")
                            clearLocked()
                        }
                    }
                }

                if (!service.dispatchGesture(
                        GestureDescription.Builder().addStroke(stroke).build(),
                        callback,
                        handler
                    )
                ) {
                    Log.w(TAG, "Android rejected dispatchGesture for the drag stroke")
                    clearLocked()
                }
            } catch (error: RuntimeException) {
                Log.e(TAG, "Failed to dispatch drag stroke", error)
                clearLocked()
            }
        }
    }

    /** Caller must hold stateLock. */
    private fun clearLocked() {
        generation++
        active = false
        inFlight = false
        ending = false
        cancelling = false
        previous = null
        handler.removeCallbacksAndMessages(null)
    }
}
