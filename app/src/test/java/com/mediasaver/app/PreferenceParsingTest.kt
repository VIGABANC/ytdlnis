package com.mediasaver.app

import com.mediasaver.app.util.PreferenceParsing
import org.junit.Assert.assertEquals
import org.junit.Test

class PreferenceParsingTest {
    @Test fun delayRangesRejectMalformedAndNonFiniteValues() {
        listOf(null, "", "1", "1-NaN", "3-1", "-1-2", "1-Infinity").forEach {
            assertEquals(0f to 0f, PreferenceParsing.delayRange(it))
        }
        assertEquals(0.5f to 2f, PreferenceParsing.delayRange("0.5-2"))
    }

    @Test fun clockTimeValidatesBothParts() {
        listOf(null, "", "5", "24:00", "12:60", "a:2", "1:2:3").forEach {
            assertEquals(5 to 0, PreferenceParsing.clockTime(it, 5 to 0))
        }
        assertEquals(23 to 59, PreferenceParsing.clockTime("23:59", 0 to 0))
    }

    @Test fun overnightScheduleIncludesBothSidesOfMidnight() {
        assertEquals(true, PreferenceParsing.isWithinSchedule(23 to 30, 22 to 0, 5 to 0))
        assertEquals(true, PreferenceParsing.isWithinSchedule(2 to 0, 22 to 0, 5 to 0))
        assertEquals(false, PreferenceParsing.isWithinSchedule(12 to 0, 22 to 0, 5 to 0))
        assertEquals(true, PreferenceParsing.isWithinSchedule(12 to 0, 9 to 0, 17 to 0))
    }
}
