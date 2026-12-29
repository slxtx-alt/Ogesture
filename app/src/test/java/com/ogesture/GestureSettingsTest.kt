package com.ogesture

import com.ogesture.data.GestureAction
import com.ogesture.data.GestureSettings
import com.ogesture.data.IndicatorMode
import com.ogesture.data.ZoneId
import com.ogesture.data.gestureZones
import com.ogesture.ui.Gesture
import com.ogesture.ui.reset
import org.junit.Assert.assertEquals
import org.junit.Test

class GestureSettingsTest {
    @Test fun defaultsAreInRange() = assertEquals(GestureSettings(), GestureSettings().clamped())

    @Test fun outOfRangeValuesAreClamped() {
        val s = GestureSettings(homeSwipeDp = -5, bottomHeightDp = 9999, vibrationPercent = 500).clamped()
        assertEquals(GestureSettings.HOME_SWIPE_DP.first, s.homeSwipeDp)
        assertEquals(GestureSettings.ZONE_DEPTH_DP.last, s.bottomHeightDp)
        assertEquals(100, s.vibrationPercent)
    }

    @Test fun unknownIndicatorModeFallsBackToNormal() {
        assertEquals(IndicatorMode.EVIL, IndicatorMode.fromName("EVIL"))
        assertEquals(IndicatorMode.NORMAL, IndicatorMode.fromName("gone"))
        assertEquals(IndicatorMode.NORMAL, IndicatorMode.fromName(null))
    }

    @Test fun anEdgeWithoutGesturesHasNoZone() {
        val all = GestureSettings()
        assertEquals(listOf(ZoneId.BOTTOM), gestureZones(all.copy(back = false)).map { it.id })
        val sidesOnly = all.copy(home = false, recents = false, switchApps = false)
        assertEquals(listOf(ZoneId.LEFT_EDGE, ZoneId.RIGHT_EDGE), gestureZones(sidesOnly).map { it.id })
        assertEquals(emptyList<ZoneId>(), gestureZones(sidesOnly.copy(back = false)).map { it.id })
    }

    @Test fun homeAndRecentsSwitchOffSeparately() {
        val noHome = gestureZones(GestureSettings(home = false)).first()
        assertEquals(null, noHome.action)
        assertEquals(GestureAction.RECENTS, noHome.longAction)
        val noRecents = gestureZones(GestureSettings(recents = false)).first()
        assertEquals(GestureAction.HOME, noRecents.action)
        assertEquals(null, noRecents.longAction)
    }

    @Test fun resettingOnePartLeavesTheRest() {
        val changed = GestureSettings(
            recents = false, homeSwipeDp = 40, holdMs = 400, bottomHeightDp = 30, backSwipeDp = 50,
            switchSwipeDp = 90, skipClosedApps = false, sideSizes = GestureSettings().sideSizes + (IndicatorMode.EVIL to 150), indicatorMode = IndicatorMode.EVIL,
        )
        assertEquals(changed.copy(holdMs = GestureSettings().holdMs), Gesture.RECENTS.reset(changed))
        assertEquals(changed.copy(bottomHeightDp = GestureSettings().bottomHeightDp), changed.withDefaultBottomEdge())
        val all = Gesture.entries.fold(changed) { s, gesture -> gesture.reset(s) }
        assertEquals(GestureSettings(recents = false), all.withDefaultBottomEdge().withDefaultLook())
    }

    @Test fun zonesUseTheChosenSizes() {
        val zones = gestureZones(GestureSettings(bottomHeightDp = 30, sideLengthPercent = 50))
        assertEquals(30, zones.first { it.id == ZoneId.BOTTOM }.thicknessDp)
        assertEquals(50, zones.first { it.id == ZoneId.LEFT_EDGE }.lengthPercent)
        assertEquals(50, zones.first { it.id == ZoneId.RIGHT_EDGE }.lengthPercent)
    }
}
