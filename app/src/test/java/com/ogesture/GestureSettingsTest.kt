package com.ogesture

import com.ogesture.data.GestureSettings
import com.ogesture.data.ZoneId
import com.ogesture.data.gestureZones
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

    @Test fun zonesUseTheChosenSizes() {
        val zones = gestureZones(GestureSettings(bottomHeightDp = 30, sideLengthPercent = 50))
        assertEquals(30, zones.first { it.id == ZoneId.BOTTOM }.thicknessDp)
        assertEquals(50, zones.first { it.id == ZoneId.LEFT_EDGE }.lengthPercent)
        assertEquals(50, zones.first { it.id == ZoneId.RIGHT_EDGE }.lengthPercent)
    }
}
