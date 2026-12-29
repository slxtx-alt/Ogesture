package com.ogesture.data

/** Everything about the gestures the user can change. The defaults are the out-of-the-box feel. */
data class GestureSettings(
    // Home
    val home: Boolean = true,
    val homeSwipeDp: Int = 10,
    // Recents
    val recents: Boolean = true,
    val holdMs: Int = 150,
    val holdMovementDp: Int = 24,
    // The bottom edge, shared by Home, Recents and changing apps
    val bottomHeightDp: Int = 12,
    val bottomWidthPercent: Int = 80,
    // Changing apps
    val switchApps: Boolean = true,
    val switchSwipeDp: Int = 48,
    /** Asks Shizuku which apps were closed, where it is allowed. */
    val skipClosedApps: Boolean = true,
    // Back
    val back: Boolean = true,
    val backSwipeDp: Int = 24,
    val sideThicknessDp: Int = 16,
    val sideLengthPercent: Int = 80,
    // Look and feel
    val indicatorMode: IndicatorMode = IndicatorMode.NORMAL,
    /** Sizes in percent of what each style shows at the bottom and at the sides. */
    val bottomSizes: Map<IndicatorMode, Int> = DEFAULT_SIZES,
    val sideSizes: Map<IndicatorMode, Int> = DEFAULT_SIZES,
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
        bottomSizes = bottomSizes.mapValues { it.value.coerceIn(INDICATOR_SIZE_PERCENT) },
        sideSizes = sideSizes.mapValues { it.value.coerceIn(INDICATOR_SIZE_PERCENT) },
        indicatorOpacityPercent = indicatorOpacityPercent.coerceIn(PERCENT),
        animationSpeedPercent = animationSpeedPercent.coerceIn(ANIMATION_SPEED_PERCENT),
        vibrationPercent = vibrationPercent.coerceIn(PERCENT),
    )

    /** The bottom edge's touch zone as it was out of the box, everything else as it is. */
    fun withDefaultBottomEdge(): GestureSettings {
        val d = GestureSettings()
        return copy(bottomHeightDp = d.bottomHeightDp, bottomWidthPercent = d.bottomWidthPercent)
    }

    /** The look and feel as it was out of the box, everything else as it is. */
    fun withDefaultLook(): GestureSettings {
        val d = GestureSettings()
        return copy(
            indicatorMode = d.indicatorMode,
            bottomSizes = d.bottomSizes,
            sideSizes = d.sideSizes,
            indicatorOpacityPercent = d.indicatorOpacityPercent,
            indicatorColor = d.indicatorColor,
            customColor = d.customColor,
            animationSpeedPercent = d.animationSpeedPercent,
            vibrationPercent = d.vibrationPercent,
        )
    }

    companion object {
        /** Stands for the system's Material You accent. Never a real choice: it's transparent. */
        const val SYSTEM_COLOR = 0
        const val DARK_COLOR = 0xFF202124.toInt()

        val HOME_SWIPE_DP = 6..80
        val HOLD_MS = 10..300
        val HOLD_MOVEMENT_DP = 6..60
        val SWITCH_SWIPE_DP = 24..160
        val BACK_SWIPE_DP = 12..100
        val ZONE_DEPTH_DP = 8..40
        val ZONE_LENGTH_PERCENT = 30..100
        val INDICATOR_SIZE_PERCENT = 50..200
        private val DEFAULT_SIZES = IndicatorMode.entries.associateWith { 100 }
        val ANIMATION_SPEED_PERCENT = 50..200
        val PERCENT = 0..100
    }
}
