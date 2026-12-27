package com.pixel.player.utils

import android.app.Activity
import android.os.Build
import android.view.View

/**
 * Requests the highest refresh rate mode matching the display's active physical resolution and
 * enables Android 15+ high frame-rate touch boost & category voting so Xiaomi HyperOS and LTPO
 * Android 15/16 devices hold 120/144 Hz cleanly during scrolling, transitions, and slider drags.
 */
object HighRefreshRateHelper {
    fun apply(activity: Activity) {
        runCatching {
            val window = activity.window ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                window.frameRateBoostOnTouchEnabled = true
                window.decorView.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
            }
            val currentDisplay = activity.display ?: return
            val activeMode = currentDisplay.mode
            val bestMode = currentDisplay.supportedModes
                .filter {
                    it.physicalWidth == activeMode.physicalWidth &&
                        it.physicalHeight == activeMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
                ?: return

            // Always pin preferredDisplayModeId & preferredRefreshRate when a high-refresh mode
            // exists — even if launch touch-boost already has activeMode at 120/144 Hz — so OEM
            // ROMs do not throttle the window back to 60 Hz once the launch boost expires.
            if (bestMode.refreshRate > 60.5f) {
                val params = window.attributes
                var changed = false
                if (params.preferredDisplayModeId != bestMode.modeId) {
                    params.preferredDisplayModeId = bestMode.modeId
                    changed = true
                }
                if (params.preferredRefreshRate != bestMode.refreshRate) {
                    params.preferredRefreshRate = bestMode.refreshRate
                    changed = true
                }
                if (changed) {
                    window.attributes = params
                }
            }
        }
    }
}
