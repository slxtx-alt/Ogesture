package com.ogesture

import com.ogesture.ui.overlay.turnFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmblemTurnTest {
    @Test fun longDragsSlowTheTurnButNeverStopIt() {
        val steps = (0..500 step 50).map { turnFor(it.toFloat()) }.zipWithNext { a, b -> b - a }
        assertTrue(steps.zipWithNext().all { (a, b) -> b < a })
        assertTrue(steps.all { it > 8f })
        assertEquals(-turnFor(80f), turnFor(-80f), 0f)
    }
}
