package com.display.signage.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.display.signage.domain.DayOfWeekMask
import com.display.signage.domain.LoopMode
import com.display.signage.domain.ScaleMode
import com.display.signage.domain.StandbyMode
import com.display.signage.domain.TransitionType

@Entity(
    tableName = "media_assets",
    indices = [Index(value = ["file_name"], unique = true)]
)
data class MediaAssetEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "original_name")
    val originalName: String,
    @ColumnInfo(name = "file_name")
    val fileName: String,
    @ColumnInfo(name = "mime_type")
    val mimeType: String,
    @ColumnInfo(name = "media_type")
    val mediaType: String,
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long,
    @ColumnInfo(name = "width")
    val width: Int,
    @ColumnInfo(name = "height")
    val height: Int,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long,
    @ColumnInfo(name = "created_at")
    val createdAt: Long
)

@Entity(
    tableName = "playlists",
    indices = [Index(value = ["is_enabled"])]
)
data class PlaylistEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "is_enabled")
    val isEnabled: Boolean = true,
    @ColumnInfo(name = "is_default_fallback")
    val isDefaultFallback: Boolean = false,
    @ColumnInfo(name = "priority")
    val priority: Int = 0,
    @ColumnInfo(name = "start_date")
    val startDate: String? = null,
    @ColumnInfo(name = "end_date")
    val endDate: String? = null,
    @ColumnInfo(name = "start_time")
    val startTime: String? = null,
    @ColumnInfo(name = "end_time")
    val endTime: String? = null,
    @ColumnInfo(name = "days_of_week_mask")
    val daysOfWeekMask: Int = DayOfWeekMask.ALL,
    @ColumnInfo(name = "loop_mode")
    val loopMode: String = LoopMode.LOOP.name,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)

@Entity(
    tableName = "playlist_items",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlist_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = MediaAssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["media_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["playlist_id", "position"]),
        Index(value = ["media_id"])
    ]
)
data class PlaylistItemEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "playlist_id")
    val playlistId: String,
    @ColumnInfo(name = "media_id")
    val mediaId: String,
    @ColumnInfo(name = "position")
    val position: Int,
    @ColumnInfo(name = "duration_sec")
    val durationSec: Int? = null,
    @ColumnInfo(name = "scale_mode_override")
    val scaleModeOverride: String? = null,
    @ColumnInfo(name = "is_enabled")
    val isEnabled: Boolean = true
)

@Entity(tableName = "display_settings")
data class DisplaySettingsEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int = SINGLETON_ID,
    @ColumnInfo(name = "rotation_degrees")
    val rotationDegrees: Int = 0,
    @ColumnInfo(name = "default_scale_mode")
    val defaultScaleMode: String = ScaleMode.CONTAIN.name,
    @ColumnInfo(name = "default_image_duration_sec")
    val defaultImageDurationSec: Int = 10,
    @ColumnInfo(name = "transition_type")
    val transitionType: String = TransitionType.FADE.name,
    @ColumnInfo(name = "transition_duration_ms")
    val transitionDurationMs: Int = 500,
    @ColumnInfo(name = "video_muted")
    val videoMuted: Boolean = false,
    @ColumnInfo(name = "video_volume")
    val videoVolume: Float = 1.0f,
    @ColumnInfo(name = "standby_mode")
    val standbyMode: String = StandbyMode.CLOCK_QR.name,
    @ColumnInfo(name = "server_port")
    val serverPort: Int = 8080,
    @ColumnInfo(name = "pin_enabled")
    val pinEnabled: Boolean = false,
    @ColumnInfo(name = "pin_salt")
    val pinSalt: String? = null,
    @ColumnInfo(name = "pin_hash")
    val pinHash: String? = null,
    @ColumnInfo(name = "auto_start_on_boot")
    val autoStartOnBoot: Boolean = true,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = 0L
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}

data class PlaylistItemWithMedia(
    @Embedded val item: PlaylistItemEntity,
    @Relation(
        parentColumn = "media_id",
        entityColumn = "id"
    )
    val media: MediaAssetEntity
)

data class PlaylistWithItems(
    @Embedded val playlist: PlaylistEntity,
    @Relation(
        entity = PlaylistItemEntity::class,
        parentColumn = "id",
        entityColumn = "playlist_id"
    )
    val items: List<PlaylistItemWithMedia>
)
