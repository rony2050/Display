package com.display.signage

import com.display.signage.domain.DayOfWeekMask
import com.display.signage.domain.RotationDegrees
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

class ModelsTest {

    @Test
    fun rotationNormalizationAndCycleWork() {
        assertEquals(0, RotationDegrees.normalize(0))
        assertEquals(90, RotationDegrees.normalize(90))
        assertEquals(270, RotationDegrees.normalize(-90))
        assertEquals(0, RotationDegrees.normalize(45))

        assertEquals(90, RotationDegrees.next(0))
        assertEquals(180, RotationDegrees.next(90))
        assertEquals(270, RotationDegrees.next(180))
        assertEquals(0, RotationDegrees.next(270))
    }

    @Test
    fun weekdayMaskMatchesAllDays() {
        val weekdays = DayOfWeekMask.MONDAY or DayOfWeekMask.TUESDAY or
            DayOfWeekMask.WEDNESDAY or DayOfWeekMask.THURSDAY or DayOfWeekMask.FRIDAY
        assertTrue(DayOfWeekMask.matches(weekdays, DayOfWeek.WEDNESDAY))
        assertFalse(DayOfWeekMask.matches(weekdays, DayOfWeek.SUNDAY))
        assertFalse(DayOfWeekMask.matches(weekdays, DayOfWeek.SATURDAY))
        assertEquals(DayOfWeekMask.ALL, DayOfWeekMask.normalize(0xFFFF))
    }
}
