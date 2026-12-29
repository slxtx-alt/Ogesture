package com.ogesture.data

enum class GestureAction { BACK, HOME, RECENTS }

enum class ZoneId { BOTTOM, LEFT_EDGE, RIGHT_EDGE }

enum class SwipeDirection { UP, RIGHT, LEFT }

data class ZoneConfig(
    val id: ZoneId,
    /** Null if swiping without holding does nothing. */
    val action: GestureAction?,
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
 * either side edge for Back. An edge whose gestures are all switched off gets no zone, so
 * touches there go straight to the app.
 */
fun gestureZones(settings: GestureSettings): List<ZoneConfig> = buildList {
    if (settings.home || settings.recents || settings.switchApps) {
        add(
            ZoneConfig(
                ZoneId.BOTTOM,
                action = GestureAction.HOME.takeIf { settings.home },
                longAction = GestureAction.RECENTS.takeIf { settings.recents },
                lengthPercent = settings.bottomWidthPercent, thicknessDp = settings.bottomHeightDp,
            ),
        )
    }
    if (settings.back) {
        for (edge in listOf(ZoneId.LEFT_EDGE, ZoneId.RIGHT_EDGE)) {
            add(
                ZoneConfig(
                    edge, GestureAction.BACK, longAction = null,
                    lengthPercent = settings.sideLengthPercent, thicknessDp = settings.sideThicknessDp,
                ),
            )
        }
    }
}

/** The layout with default settings. */
val GESTURE_ZONES = gestureZones(GestureSettings())
