package com.display.signage.domain

import kotlinx.serialization.Serializable
import java.time.DayOfWeek

@Serializable
enum class MediaType {
    IMAGE,
    VIDEO
}

@Serializable
enum class ScaleMode {
    CONTAIN,
    COVER,
    STRETCH
}

@Serializable
enum class LoopMode {
    LOOP,
    SHUFFLE,
    ONCE
}

@Serializable
enum class TransitionType {
    FADE,
    NONE
}

@Serializable
enum class StandbyMode {
    CLOCK_QR,
    BLACK
}

object DayOfWeekMask {
    const val SUNDAY = 1 shl 0     // 1
    const val MONDAY = 1 shl 1     // 2
    const val TUESDAY = 1 shl 2    // 4
    const val WEDNESDAY = 1 shl 3  // 8
    const val THURSDAY = 1 shl 4   // 16
    const val FRIDAY = 1 shl 5     // 32
    const val SATURDAY = 1 shl 6   // 64
    const val ALL = 127

    fun bitFor(day: DayOfWeek): Int = when (day) {
        DayOfWeek.SUNDAY -> SUNDAY
        DayOfWeek.MONDAY -> MONDAY
        DayOfWeek.TUESDAY -> TUESDAY
        DayOfWeek.WEDNESDAY -> WEDNESDAY
        DayOfWeek.THURSDAY -> THURSDAY
        DayOfWeek.FRIDAY -> FRIDAY
        DayOfWeek.SATURDAY -> SATURDAY
    }

    fun matches(mask: Int, day: DayOfWeek): Boolean = (mask and bitFor(day)) != 0

    fun normalize(mask: Int): Int = mask and ALL
}

object RotationDegrees {
    val VALID = setOf(0, 90, 180, 270)

    fun normalize(degrees: Int): Int {
        val mod = ((degrees % 360) + 360) % 360
        return if (mod in VALID) mod else 0
    }

    fun next(degrees: Int): Int = when (normalize(degrees)) {
        0 -> 90
        90 -> 180
        180 -> 270
        else -> 0
    }
}

@Serializable
data class MediaAssetDto(
    val id: String,
    val originalName: String,
    val fileName: String,
    val mimeType: String,
    val mediaType: MediaType,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val createdAt: Long,
    val url: String
)

@Serializable
data class PlaylistItemDto(
    val id: String,
    val playlistId: String,
    val mediaId: String,
    val position: Int,
    val durationSec: Int? = null,
    val scaleModeOverride: ScaleMode? = null,
    val isEnabled: Boolean = true,
    val media: MediaAssetDto
)

@Serializable
data class PlaylistDto(
    val id: String,
    val name: String,
    val isEnabled: Boolean,
    val isDefaultFallback: Boolean,
    val priority: Int,
    val startDate: String? = null,
    val endDate: String? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val daysOfWeekMask: Int = DayOfWeekMask.ALL,
    val loopMode: LoopMode = LoopMode.LOOP,
    val createdAt: Long,
    val updatedAt: Long,
    val items: List<PlaylistItemDto> = emptyList()
)

@Serializable
data class CreatePlaylistRequest(
    val name: String,
    val isEnabled: Boolean = true,
    val isDefaultFallback: Boolean = false,
    val priority: Int = 0,
    val startDate: String? = null,
    val endDate: String? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val daysOfWeekMask: Int = DayOfWeekMask.ALL,
    val loopMode: LoopMode = LoopMode.LOOP
)

@Serializable
data class UpdatePlaylistRequest(
    val name: String? = null,
    val isEnabled: Boolean? = null,
    val isDefaultFallback: Boolean? = null,
    val priority: Int? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val clearScheduleDates: Boolean = false,
    val clearScheduleTimes: Boolean = false,
    val daysOfWeekMask: Int? = null,
    val loopMode: LoopMode? = null
)

@Serializable
data class AddPlaylistItemRequest(
    val mediaId: String,
    val durationSec: Int? = null,
    val scaleModeOverride: ScaleMode? = null,
    val isEnabled: Boolean = true
)

@Serializable
data class UpdatePlaylistItemRequest(
    val durationSec: Int? = null,
    val clearDurationOverride: Boolean = false,
    val scaleModeOverride: ScaleMode? = null,
    val clearScaleOverride: Boolean = false,
    val isEnabled: Boolean? = null
)

@Serializable
data class ReorderItemsRequest(
    val itemIds: List<String>
)

@Serializable
data class DisplaySettingsDto(
    val rotationDegrees: Int = 0,
    val defaultScaleMode: ScaleMode = ScaleMode.CONTAIN,
    val defaultImageDurationSec: Int = 10,
    val transitionType: TransitionType = TransitionType.FADE,
    val transitionDurationMs: Int = 500,
    val videoMuted: Boolean = false,
    val videoVolume: Float = 1.0f,
    val standbyMode: StandbyMode = StandbyMode.CLOCK_QR,
    val serverPort: Int = 8080,
    val pinEnabled: Boolean = false,
    val autoStartOnBoot: Boolean = true,
    val updatedAt: Long = 0L
)

@Serializable
data class UpdateSettingsRequest(
    val rotationDegrees: Int? = null,
    val defaultScaleMode: ScaleMode? = null,
    val defaultImageDurationSec: Int? = null,
    val transitionType: TransitionType? = null,
    val transitionDurationMs: Int? = null,
    val videoMuted: Boolean? = null,
    val videoVolume: Float? = null,
    val standbyMode: StandbyMode? = null,
    val serverPort: Int? = null,
    val autoStartOnBoot: Boolean? = null
)

@Serializable
data class PinUpdateRequest(
    val enabled: Boolean,
    val currentPin: String? = null,
    val newPin: String? = null
)

@Serializable
data class LoginRequest(
    val pin: String
)

@Serializable
data class AuthStatusResponse(
    val pinEnabled: Boolean,
    val authenticated: Boolean
)

@Serializable
data class LoginResponse(
    val token: String
)

@Serializable
data class StorageInfoDto(
    val mediaUsedBytes: Long,
    val freeBytes: Long,
    val totalBytes: Long,
    val mediaCount: Int
)

@Serializable
data class PlaybackStatusSnapshot(
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
    val isOverlayVisible: Boolean = false,
    val activePlaylistId: String? = null,
    val activePlaylistName: String? = null,
    val currentItemId: String? = null,
    val currentMediaName: String? = null,
    val currentMediaType: MediaType? = null,
    val currentItemIndex: Int = 0,
    val totalItemsInPlaylist: Int = 0
)

@Serializable
data class BootAutostartStatusDto(
    val isDefaultLauncher: Boolean = false,
    val canDrawOverlays: Boolean = false
)

@Serializable
data class LiveStatusResponse(
    val serverUrl: String,
    val ipAddress: String,
    val port: Int,
    val serverTimeIso: String,
    val storage: StorageInfoDto,
    val settings: DisplaySettingsDto,
    val playback: PlaybackStatusSnapshot,
    val autostartStatus: BootAutostartStatusDto = BootAutostartStatusDto()
)

@Serializable
data class ApiErrorResponse(
    val error: String,
    val message: String
)

@Serializable
data class ActionOkResponse(
    val ok: Boolean = true,
    val message: String = "OK"
)

@Serializable
data class PinUpdateResponse(
    val settings: DisplaySettingsDto,
    val token: String? = null
)

@Serializable
data class UploadResultDto(
    val uploaded: List<MediaAssetDto>,
    val errors: List<String> = emptyList()
)
