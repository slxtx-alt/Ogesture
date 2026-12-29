package com.ogesture.ui.overlay

import android.graphics.Color

/** How the gesture indicators look, as chosen on the Customize screen. */
data class IndicatorStyle(
    val scale: Float = 1f,
    val opacity: Float = 1f,
    val color: Int = 0xFF202124.toInt(),
    val speed: Float = 1f,
) {
    /** Black or white, whichever reads on top of [color]. */
    val contrastColor: Int
        get() = if (Color.luminance(color) > 0.4f) Color.BLACK else Color.WHITE

    fun duration(baseMs: Long): Long = (baseMs / speed).toLong()
}
