package com.ogesture.data

/** Everything the Customize screen can change. The defaults are the out-of-the-box feel. */
data class GestureSettings(
    // Home and Recents
    val homeSwipeDp: Int = 10,
    val holdMs: Int = 150,
    val holdMovementDp: Int = 24,
    val bottomHeightDp: Int = 12,
    val bottomWidthPercent: Int = 80,
    // Changing apps
    val switchApps: Boolean = true,
    val switchSwipeDp: Int = 48,
    // Back
    val backSwipeDp: Int = 24,
    val sideThicknessDp: Int = 16,
    val sideLengthPercent: Int = 80,
    // Look and feel
    val indicatorSizePercent: Int = 100,
    val indicatorOpacityPercent: Int = 90,
    val indicatorColor: Int = SYSTEM_COLOR,
    /** The last colour made in the picker, kept while a preset is in use. Null: none yet. */
    val customColor: Int? = null,
    val animationSpeedPercent: Int = 100,
    val vibrationPercent: Int = 50,
) {
    /** Forces every value into its slider's range, so a bad stored value can't break a zone. */
    fun clamped() = copy(
        homeSwipeDp = homeSwipeDp.coerceIn(HOME_SWIPE_DP),
        holdMs = holdMs.coerceIn(HOLD_MS),
        holdMovementDp = holdMovementDp.coerceIn(HOLD_MOVEMENT_DP),
        bottomHeightDp = bottomHeightDp.coerceIn(ZONE_DEPTH_DP),
        bottomWidthPercent = bottomWidthPercent.coerceIn(ZONE_LENGTH_PERCENT),
        switchSwipeDp = switchSwipeDp.coerceIn(SWITCH_SWIPE_DP),
        backSwipeDp = backSwipeDp.coerceIn(BACK_SWIPE_DP),
        sideThicknessDp = sideThicknessDp.coerceIn(ZONE_DEPTH_DP),
        sideLengthPercent = sideLengthPercent.coerceIn(ZONE_LENGTH_PERCENT),
        indicatorSizePercent = indicatorSizePercent.coerceIn(INDICATOR_SIZE_PERCENT),
        indicatorOpacityPercent = indicatorOpacityPercent.coerceIn(PERCENT),
        animationSpeedPercent = animationSpeedPercent.coerceIn(ANIMATION_SPEED_PERCENT),
        vibrationPercent = vibrationPercent.coerceIn(PERCENT),
    )

    companion object {
        /** Stands for the system's Material You accent. Never a real choice: it's transparent. */
        const val SYSTEM_COLOR = 0
        const val DARK_COLOR = 0xFF202124.toInt()

        val HOME_SWIPE_DP = 6..80
        val HOLD_MS = 50..600
        val HOLD_MOVEMENT_DP = 6..60
        val SWITCH_SWIPE_DP = 24..160
        val BACK_SWIPE_DP = 12..100
        val ZONE_DEPTH_DP = 8..40
        val ZONE_LENGTH_PERCENT = 30..100
        val INDICATOR_SIZE_PERCENT = 50..200
        val ANIMATION_SPEED_PERCENT = 50..200
        val PERCENT = 0..100
    }
}
