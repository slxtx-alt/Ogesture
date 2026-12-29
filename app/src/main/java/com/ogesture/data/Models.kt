package com.ogesture.data

enum class GestureAction { BACK, HOME, RECENTS }

enum class ZoneId { BOTTOM, LEFT_EDGE, RIGHT_EDGE }

enum class SwipeDirection { UP, RIGHT, LEFT }

data class ZoneConfig(
    val id: ZoneId,
    val action: GestureAction,
    val longAction: GestureAction?,
    val lengthPercent: Int,
    val thicknessDp: Int,
) {
    val swipeDirection: SwipeDirection get() = when (id) {
        ZoneId.BOTTOM -> SwipeDirection.UP
        ZoneId.LEFT_EDGE -> SwipeDirection.RIGHT
        ZoneId.RIGHT_EDGE -> SwipeDirection.LEFT
    }
}

/**
 * The gesture layout: swipe up from the bottom for Home (hold for Recents), swipe in from
 * either side edge for Back. Only the sizes are the user's to change.
 */
fun gestureZones(settings: GestureSettings) = listOf(
    ZoneConfig(
        ZoneId.BOTTOM, GestureAction.HOME, longAction = GestureAction.RECENTS,
        lengthPercent = settings.bottomWidthPercent, thicknessDp = settings.bottomHeightDp,
    ),
    ZoneConfig(
        ZoneId.LEFT_EDGE, GestureAction.BACK, longAction = null,
        lengthPercent = settings.sideLengthPercent, thicknessDp = settings.sideThicknessDp,
    ),
    ZoneConfig(
        ZoneId.RIGHT_EDGE, GestureAction.BACK, longAction = null,
        lengthPercent = settings.sideLengthPercent, thicknessDp = settings.sideThicknessDp,
    ),
)

/** The layout with default settings. */
val GESTURE_ZONES = gestureZones(GestureSettings())
