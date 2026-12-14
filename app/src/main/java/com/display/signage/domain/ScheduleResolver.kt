package com.display.signage.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeParseException

data class SchedulablePlaylist(
    val id: String,
    val name: String,
    val isEnabled: Boolean,
    val isDefaultFallback: Boolean,
    val priority: Int,
    val startDate: String?,
    val endDate: String?,
    val startTime: String?,
    val endTime: String?,
    val daysOfWeekMask: Int,
    val loopMode: LoopMode,
    val updatedAt: Long,
    val hasPlayableItems: Boolean
)

object ScheduleResolver {

    private val priorityComparator = compareByDescending<SchedulablePlaylist> { it.priority }
        .thenByDescending { it.updatedAt }
        .thenBy { it.id }

    fun resolveActivePlaylist(
        playlists: List<SchedulablePlaylist>,
        now: LocalDateTime
    ): SchedulablePlaylist? {
        val eligible = playlists.filter { it.isEnabled && it.hasPlayableItems }
        if (eligible.isEmpty()) return null

        val scheduledMatch = eligible
            .filter { !it.isDefaultFallback && isActiveAt(it, now) }
            .sortedWith(priorityComparator)
            .firstOrNull()

        if (scheduledMatch != null) return scheduledMatch

        return eligible
            .filter { it.isDefaultFallback }
            .sortedWith(priorityComparator)
            .firstOrNull()
    }

    fun isActiveAt(playlist: SchedulablePlaylist, now: LocalDateTime): Boolean {
        if (!playlist.isEnabled || !playlist.hasPlayableItems) return false

        val startDate = parseDate(playlist.startDate)
        val endDate = parseDate(playlist.endDate)
        val startTime = parseTime(playlist.startTime)
        val endTime = parseTime(playlist.endTime)

        val today = now.toLocalDate()
        val currentTime = now.toLocalTime()

        val isOvernightWindow = startTime != null && endTime != null && startTime.isAfter(endTime)

        return if (isOvernightWindow) {
            val overnightStart = startTime!!
            val overnightEnd = endTime!!
            when {
                !currentTime.isBefore(overnightStart) -> {
                    matchesDateAndWeekday(today, startDate, endDate, playlist.daysOfWeekMask)
                }
                !currentTime.isAfter(overnightEnd) -> {
                    val yesterday = today.minusDays(1)
                    matchesDateAndWeekday(yesterday, startDate, endDate, playlist.daysOfWeekMask)
                }
                else -> false
            }
        } else {
            if (!matchesDateAndWeekday(today, startDate, endDate, playlist.daysOfWeekMask)) {
                return false
            }
            if (startTime != null && currentTime.isBefore(startTime)) return false
            if (endTime != null && currentTime.isAfter(endTime)) return false
            true
        }
    }

    private fun matchesDateAndWeekday(
        date: LocalDate,
        startDate: LocalDate?,
        endDate: LocalDate?,
        daysOfWeekMask: Int
    ): Boolean {
        if (!DayOfWeekMask.matches(daysOfWeekMask, date.dayOfWeek)) return false
        if (startDate != null && date.isBefore(startDate)) return false
        if (endDate != null && date.isAfter(endDate)) return false
        return true
    }

    fun parseDate(raw: String?): LocalDate? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        return try {
            LocalDate.parse(cleaned)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    fun parseTime(raw: String?): LocalTime? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        return try {
            LocalTime.parse(cleaned)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    fun validateDateOrNull(raw: String?): String? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        LocalDate.parse(cleaned) // throws DateTimeParseException if invalid
        return cleaned
    }

    fun validateTimeOrNull(raw: String?): String? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        val parsed = LocalTime.parse(cleaned)
        return String.format("%02d:%02d", parsed.hour, parsed.minute)
    }
}
