package com.display.signage

import com.display.signage.domain.DayOfWeekMask
import com.display.signage.domain.LoopMode
import com.display.signage.domain.SchedulablePlaylist
import com.display.signage.domain.ScheduleResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class ScheduleResolverTest {

    private fun playlist(
        id: String,
        priority: Int = 0,
        isEnabled: Boolean = true,
        isFallback: Boolean = false,
        startDate: String? = null,
        endDate: String? = null,
        startTime: String? = null,
        endTime: String? = null,
        daysMask: Int = DayOfWeekMask.ALL,
        hasItems: Boolean = true,
        updatedAt: Long = 1000L
    ) = SchedulablePlaylist(
        id = id,
        name = "Playlist $id",
        isEnabled = isEnabled,
        isDefaultFallback = isFallback,
        priority = priority,
        startDate = startDate,
        endDate = endDate,
        startTime = startTime,
        endTime = endTime,
        daysOfWeekMask = daysMask,
        loopMode = LoopMode.LOOP,
        updatedAt = updatedAt,
        hasPlayableItems = hasItems
    )

    @Test
    fun selectsHighestPriorityMatchingCampaign() {
        val base = playlist(id = "base", priority = 1)
        val lunch = playlist(
            id = "lunch",
            priority = 10,
            startTime = "11:00",
            endTime = "14:30",
            daysMask = DayOfWeekMask.MONDAY or DayOfWeekMask.FRIDAY
        )

        // Friday at 12:15 -> lunch wins
        val fridayNoon = LocalDateTime.of(2026, 11, 20, 12, 15)
        assertEquals("lunch", ScheduleResolver.resolveActivePlaylist(listOf(base, lunch), fridayNoon)?.id)

        // Saturday at 12:15 -> base wins (Saturday not in lunch mask)
        val saturdayNoon = LocalDateTime.of(2026, 11, 21, 12, 15)
        assertEquals("base", ScheduleResolver.resolveActivePlaylist(listOf(base, lunch), saturdayNoon)?.id)
    }

    @Test
    fun fallsBackToDefaultWhenNoScheduledCampaignMatches() {
        val morning = playlist(id = "morning", priority = 5, startTime = "07:00", endTime = "10:00")
        val fallback = playlist(id = "fallback", isFallback = true)

        val afternoon = LocalDateTime.of(2026, 11, 21, 15, 0)
        assertEquals("fallback", ScheduleResolver.resolveActivePlaylist(listOf(morning, fallback), afternoon)?.id)

        val morningTime = LocalDateTime.of(2026, 11, 21, 8, 30)
        assertEquals("morning", ScheduleResolver.resolveActivePlaylist(listOf(morning, fallback), morningTime)?.id)
    }

    @Test
    fun respectsDateRangeInclusively() {
        val promo = playlist(
            id = "black-friday",
            startDate = "2026-11-20",
            endDate = "2026-11-27"
        )

        assertNull(ScheduleResolver.resolveActivePlaylist(listOf(promo), LocalDateTime.of(2026, 11, 19, 23, 59)))
        assertEquals("black-friday", ScheduleResolver.resolveActivePlaylist(listOf(promo), LocalDateTime.of(2026, 11, 20, 0, 0))?.id)
        assertEquals("black-friday", ScheduleResolver.resolveActivePlaylist(listOf(promo), LocalDateTime.of(2026, 11, 27, 23, 59))?.id)
        assertNull(ScheduleResolver.resolveActivePlaylist(listOf(promo), LocalDateTime.of(2026, 11, 28, 0, 0)))
    }

    @Test
    fun supportsOvernightTimeWindowAcrossMidnightAndWeekdayBoundary() {
        // Active Friday 22:00 through Saturday 06:00
        val nightShift = playlist(
            id = "night",
            startDate = "2026-11-20",
            endDate = "2026-11-20",
            startTime = "22:00",
            endTime = "06:00",
            daysMask = DayOfWeekMask.FRIDAY
        )

        // Friday 21:59 -> not yet
        assertNull(ScheduleResolver.resolveActivePlaylist(listOf(nightShift), LocalDateTime.of(2026, 11, 20, 21, 59)))
        // Friday 22:30 -> active
        assertEquals("night", ScheduleResolver.resolveActivePlaylist(listOf(nightShift), LocalDateTime.of(2026, 11, 20, 22, 30))?.id)
        // Saturday 02:15 -> still active (started Friday)
        assertEquals("night", ScheduleResolver.resolveActivePlaylist(listOf(nightShift), LocalDateTime.of(2026, 11, 21, 2, 15))?.id)
        // Saturday 06:01 -> ended
        assertNull(ScheduleResolver.resolveActivePlaylist(listOf(nightShift), LocalDateTime.of(2026, 11, 21, 6, 1)))
    }

    @Test
    fun ignoresDisabledOrEmptyPlaylists() {
        val disabled = playlist(id = "disabled", priority = 100, isEnabled = false)
        val empty = playlist(id = "empty", priority = 50, hasItems = false)
        val valid = playlist(id = "valid", priority = 1)

        val now = LocalDateTime.of(2026, 11, 21, 10, 0)
        assertEquals("valid", ScheduleResolver.resolveActivePlaylist(listOf(disabled, empty, valid), now)?.id)
    }
}
