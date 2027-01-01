package com.akshar.healthapp

import com.akshar.healthapp.data.StretchRoutines
import org.junit.Assert.assertTrue
import org.junit.Test

class StretchRoutinesTest {
    @Test fun tenMinuteRoutinesAreTenMinutes() {
        listOf(StretchRoutines.morning, StretchRoutines.fullBody, StretchRoutines.legsHips, StretchRoutines.upperBack).forEach {
            assertTrue("${it.name} is ${it.totalSec}s", it.totalSec in 590..615)
        }
        assertTrue(StretchRoutines.quick.totalSec in 290..310)
        StretchRoutines.all.forEach { r -> assertTrue(r.steps.all { it.seconds > 0 && it.cue.isNotBlank() }) }
    }
}
