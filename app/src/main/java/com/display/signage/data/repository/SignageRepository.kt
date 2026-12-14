package com.display.signage.data.repository

import androidx.room.withTransaction
import com.display.signage.data.db.DisplaySettingsEntity
import com.display.signage.data.db.MediaAssetEntity
import com.display.signage.data.db.PlaylistEntity
import com.display.signage.data.db.PlaylistItemEntity
import com.display.signage.data.db.PlaylistItemWithMedia
import com.display.signage.data.db.PlaylistWithItems
import com.display.signage.data.db.SignageDatabase
import com.display.signage.data.storage.MediaStorageManager
import com.display.signage.domain.AddPlaylistItemRequest
import com.display.signage.domain.CreatePlaylistRequest
import com.display.signage.domain.DayOfWeekMask
import com.display.signage.domain.DisplaySettingsDto
import com.display.signage.domain.LoopMode
import com.display.signage.domain.MediaAssetDto
import com.display.signage.domain.MediaType
import com.display.signage.domain.PinHasher
import com.display.signage.domain.PinUpdateRequest
import com.display.signage.domain.PlaylistDto
import com.display.signage.domain.PlaylistItemDto
import com.display.signage.domain.RotationDegrees
import com.display.signage.domain.ScaleMode
import com.display.signage.domain.ScheduleResolver
import com.display.signage.domain.StandbyMode
import com.display.signage.domain.StorageInfoDto
import com.display.signage.domain.TransitionType
import com.display.signage.domain.UpdatePlaylistItemRequest
import com.display.signage.domain.UpdatePlaylistRequest
import com.display.signage.domain.UpdateSettingsRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.UUID

class SignageRepository(
    private val database: SignageDatabase,
    private val storageManager: MediaStorageManager
) {
    private val mediaDao = database.mediaDao()
    private val playlistDao = database.playlistDao()
    private val settingsDao = database.settingsDao()

    suspend fun ensureInitialized() = withContext(Dispatchers.IO) {
        settingsDao.insertIfAbsent(
            DisplaySettingsEntity(
                id = DisplaySettingsEntity.SINGLETON_ID,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    fun observeSettings(): Flow<DisplaySettingsDto> =
        settingsDao.observeSettings().map { (it ?: DisplaySettingsEntity()).toDto() }

    fun observeMedia(): Flow<List<MediaAssetDto>> =
        mediaDao.observeAll().map { list -> list.map { it.toDto() } }

    fun observePlaylists(): Flow<List<PlaylistDto>> =
        playlistDao.observeAllWithItems().map { list -> list.map { it.toDto() } }

    suspend fun getSettingsEntity(): DisplaySettingsEntity = withContext(Dispatchers.IO) {
        ensureInitialized()
        settingsDao.getSettings() ?: DisplaySettingsEntity()
    }

    suspend fun getSettings(): DisplaySettingsDto = getSettingsEntity().toDto()

    suspend fun getAllMedia(): List<MediaAssetDto> = withContext(Dispatchers.IO) {
        mediaDao.getAll().map { it.toDto() }
    }

    suspend fun getMediaFileById(mediaId: String): Pair<MediaAssetEntity, File>? = withContext(Dispatchers.IO) {
        val entity = mediaDao.getById(mediaId) ?: return@withContext null
        val file = storageManager.resolveMediaFile(entity.fileName) ?: return@withContext null
        entity to file
    }

    fun resolveMediaFile(fileName: String): File? = storageManager.resolveMediaFile(fileName)

    suspend fun uploadMedia(
        originalName: String?,
        mimeType: String?,
        inputStream: InputStream
    ): MediaAssetDto = withContext(Dispatchers.IO) {
        val stored = storageManager.saveUploadedStream(originalName, mimeType, inputStream)
        val entity = MediaAssetEntity(
            id = stored.id,
            originalName = stored.originalName,
            fileName = stored.fileName,
            mimeType = stored.mimeType,
            mediaType = stored.mediaType.name,
            sizeBytes = stored.sizeBytes,
            width = stored.width,
            height = stored.height,
            durationMs = stored.durationMs,
            createdAt = System.currentTimeMillis()
        )
        mediaDao.insert(entity)
        entity.toDto()
    }

    suspend fun deleteMedia(mediaId: String): Boolean = withContext(Dispatchers.IO) {
        val entity = mediaDao.getById(mediaId) ?: return@withContext false
        val deleted = mediaDao.deleteById(mediaId) > 0
        if (deleted) {
            storageManager.deleteMediaFile(entity.fileName)
        }
        deleted
    }

    suspend fun getStorageInfo(): StorageInfoDto = withContext(Dispatchers.IO) {
        storageManager.getStorageInfo(mediaDao.count())
    }

    suspend fun getAllPlaylists(): List<PlaylistDto> = withContext(Dispatchers.IO) {
        playlistDao.getAllWithItems().map { it.toDto() }
    }

    suspend fun getPlaylistById(id: String): PlaylistDto? = withContext(Dispatchers.IO) {
        playlistDao.getWithItemsById(id)?.toDto()
    }

    suspend fun createPlaylist(request: CreatePlaylistRequest): PlaylistDto = withContext(Dispatchers.IO) {
        val trimmedName = request.name.trim()
        require(trimmedName.isNotEmpty()) { "O nome da playlist é obrigatório." }

        val startDate = ScheduleResolver.validateDateOrNull(request.startDate)
        val endDate = ScheduleResolver.validateDateOrNull(request.endDate)
        if (startDate != null && endDate != null && startDate > endDate) {
            throw IllegalArgumentException("A data final deve ser igual ou posterior à data inicial.")
        }
        val startTime = ScheduleResolver.validateTimeOrNull(request.startTime)
        val endTime = ScheduleResolver.validateTimeOrNull(request.endTime)

        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        val entity = PlaylistEntity(
            id = id,
            name = trimmedName.take(80),
            isEnabled = request.isEnabled,
            isDefaultFallback = request.isDefaultFallback,
            priority = request.priority.coerceIn(-100, 999),
            startDate = startDate,
            endDate = endDate,
            startTime = startTime,
            endTime = endTime,
            daysOfWeekMask = DayOfWeekMask.normalize(request.daysOfWeekMask),
            loopMode = request.loopMode.name,
            createdAt = now,
            updatedAt = now
        )

        database.withTransaction {
            if (entity.isDefaultFallback) {
                playlistDao.clearOtherFallbacks(entity.id)
            }
            playlistDao.insertPlaylist(entity)
        }

        playlistDao.getWithItemsById(id)!!.toDto()
    }

    suspend fun updatePlaylist(id: String, request: UpdatePlaylistRequest): PlaylistDto? = withContext(Dispatchers.IO) {
        val existing = playlistDao.getById(id) ?: return@withContext null

        val newName = request.name?.trim()?.take(80) ?: existing.name
        require(newName.isNotEmpty()) { "O nome da playlist é obrigatório." }

        val newStartDate = when {
            request.clearScheduleDates -> null
            request.startDate != null -> ScheduleResolver.validateDateOrNull(request.startDate)
            else -> existing.startDate
        }
        val newEndDate = when {
            request.clearScheduleDates -> null
            request.endDate != null -> ScheduleResolver.validateDateOrNull(request.endDate)
            else -> existing.endDate
        }
        if (newStartDate != null && newEndDate != null && newStartDate > newEndDate) {
            throw IllegalArgumentException("A data final deve ser igual ou posterior à data inicial.")
        }

        val newStartTime = when {
            request.clearScheduleTimes -> null
            request.startTime != null -> ScheduleResolver.validateTimeOrNull(request.startTime)
            else -> existing.startTime
        }
        val newEndTime = when {
            request.clearScheduleTimes -> null
            request.endTime != null -> ScheduleResolver.validateTimeOrNull(request.endTime)
            else -> existing.endTime
        }

        val updated = existing.copy(
            name = newName,
            isEnabled = request.isEnabled ?: existing.isEnabled,
            isDefaultFallback = request.isDefaultFallback ?: existing.isDefaultFallback,
            priority = (request.priority ?: existing.priority).coerceIn(-100, 999),
            startDate = newStartDate,
            endDate = newEndDate,
            startTime = newStartTime,
            endTime = newEndTime,
            daysOfWeekMask = request.daysOfWeekMask?.let { DayOfWeekMask.normalize(it) } ?: existing.daysOfWeekMask,
            loopMode = request.loopMode?.name ?: existing.loopMode,
            updatedAt = System.currentTimeMillis()
        )

        database.withTransaction {
            if (updated.isDefaultFallback) {
                playlistDao.clearOtherFallbacks(updated.id)
            }
            playlistDao.updatePlaylist(updated)
        }

        playlistDao.getWithItemsById(id)?.toDto()
    }

    suspend fun deletePlaylist(id: String): Boolean = withContext(Dispatchers.IO) {
        playlistDao.deletePlaylistById(id) > 0
    }

    suspend fun duplicatePlaylist(id: String): PlaylistDto? = withContext(Dispatchers.IO) {
        val original = playlistDao.getWithItemsById(id) ?: return@withContext null
        val now = System.currentTimeMillis()
        val newPlaylistId = UUID.randomUUID().toString()
        val copyEntity = original.playlist.copy(
            id = newPlaylistId,
            name = "${original.playlist.name} (Cópia)".take(80),
            isDefaultFallback = false,
            createdAt = now,
            updatedAt = now
        )
        val copiedItems = original.items
            .sortedBy { it.item.position }
            .mapIndexed { idx, entry ->
                entry.item.copy(
                    id = UUID.randomUUID().toString(),
                    playlistId = newPlaylistId,
                    position = idx
                )
            }

        database.withTransaction {
            playlistDao.insertPlaylist(copyEntity)
            if (copiedItems.isNotEmpty()) {
                playlistDao.insertItems(copiedItems)
            }
        }
        playlistDao.getWithItemsById(newPlaylistId)?.toDto()
    }

    suspend fun addItemToPlaylist(playlistId: String, request: AddPlaylistItemRequest): PlaylistDto? =
        withContext(Dispatchers.IO) {
            val playlist = playlistDao.getById(playlistId) ?: return@withContext null
            require(mediaDao.getById(request.mediaId) != null) { "Mídia não encontrada." }

            val durationSec = request.durationSec?.coerceIn(1, 3600)
            database.withTransaction {
                val nextPos = playlistDao.getMaxPosition(playlistId) + 1
                playlistDao.insertItem(
                    PlaylistItemEntity(
                        id = UUID.randomUUID().toString(),
                        playlistId = playlistId,
                        mediaId = request.mediaId,
                        position = nextPos,
                        durationSec = durationSec,
                        scaleModeOverride = request.scaleModeOverride?.name,
                        isEnabled = request.isEnabled
                    )
                )
                playlistDao.updatePlaylist(playlist.copy(updatedAt = System.currentTimeMillis()))
            }

            playlistDao.getWithItemsById(playlistId)?.toDto()
        }

    suspend fun updatePlaylistItem(itemId: String, request: UpdatePlaylistItemRequest): PlaylistDto? =
        withContext(Dispatchers.IO) {
            val existing = playlistDao.getItemById(itemId) ?: return@withContext null
            val playlist = playlistDao.getById(existing.playlistId) ?: return@withContext null

            val newDuration = when {
                request.clearDurationOverride -> null
                request.durationSec != null -> request.durationSec.coerceIn(1, 3600)
                else -> existing.durationSec
            }
            val newScale = when {
                request.clearScaleOverride -> null
                request.scaleModeOverride != null -> request.scaleModeOverride.name
                else -> existing.scaleModeOverride
            }

            database.withTransaction {
                playlistDao.updateItem(
                    existing.copy(
                        durationSec = newDuration,
                        scaleModeOverride = newScale,
                        isEnabled = request.isEnabled ?: existing.isEnabled
                    )
                )
                playlistDao.updatePlaylist(playlist.copy(updatedAt = System.currentTimeMillis()))
            }

            playlistDao.getWithItemsById(existing.playlistId)?.toDto()
        }

    suspend fun deletePlaylistItem(itemId: String): PlaylistDto? = withContext(Dispatchers.IO) {
        val existing = playlistDao.getItemById(itemId) ?: return@withContext null
        val playlist = playlistDao.getById(existing.playlistId) ?: return@withContext null

        database.withTransaction {
            playlistDao.deleteItemById(itemId)
            val remaining = playlistDao.getItemsByPlaylist(existing.playlistId)
                .mapIndexed { idx, item -> item.copy(position = idx) }
            if (remaining.isNotEmpty()) {
                playlistDao.updateItems(remaining)
            }
            playlistDao.updatePlaylist(playlist.copy(updatedAt = System.currentTimeMillis()))
        }

        playlistDao.getWithItemsById(existing.playlistId)?.toDto()
    }

    suspend fun reorderPlaylistItems(playlistId: String, orderedItemIds: List<String>): PlaylistDto? =
        withContext(Dispatchers.IO) {
            val playlist = playlistDao.getById(playlistId) ?: return@withContext null
            val existingItems = playlistDao.getItemsByPlaylist(playlistId)
            val byId = existingItems.associateBy { it.id }

            val reordered = mutableListOf<PlaylistItemEntity>()
            val seen = mutableSetOf<String>()
            orderedItemIds.forEach { id ->
                val item = byId[id]
                if (item != null && seen.add(id)) {
                    reordered += item.copy(position = reordered.size)
                }
            }
            existingItems.forEach { item ->
                if (seen.add(item.id)) {
                    reordered += item.copy(position = reordered.size)
                }
            }

            database.withTransaction {
                playlistDao.updateItems(reordered)
                playlistDao.updatePlaylist(playlist.copy(updatedAt = System.currentTimeMillis()))
            }

            playlistDao.getWithItemsById(playlistId)?.toDto()
        }

    suspend fun updateSettings(request: UpdateSettingsRequest): DisplaySettingsDto = withContext(Dispatchers.IO) {
        val current = getSettingsEntity()
        val updated = current.copy(
            rotationDegrees = request.rotationDegrees?.let { RotationDegrees.normalize(it) } ?: current.rotationDegrees,
            defaultScaleMode = request.defaultScaleMode?.name ?: current.defaultScaleMode,
            defaultImageDurationSec = (request.defaultImageDurationSec ?: current.defaultImageDurationSec).coerceIn(2, 3600),
            transitionType = request.transitionType?.name ?: current.transitionType,
            transitionDurationMs = (request.transitionDurationMs ?: current.transitionDurationMs).coerceIn(0, 2000),
            videoMuted = request.videoMuted ?: current.videoMuted,
            videoVolume = (request.videoVolume ?: current.videoVolume).coerceIn(0f, 1f),
            standbyMode = request.standbyMode?.name ?: current.standbyMode,
            serverPort = (request.serverPort ?: current.serverPort).coerceIn(1024, 65535),
            autoStartOnBoot = request.autoStartOnBoot ?: current.autoStartOnBoot,
            updatedAt = System.currentTimeMillis()
        )
        settingsDao.upsert(updated)
        updated.toDto()
    }

    suspend fun cycleRotation(): DisplaySettingsDto {
        val current = getSettingsEntity()
        return updateSettings(UpdateSettingsRequest(rotationDegrees = RotationDegrees.next(current.rotationDegrees)))
    }

    suspend fun cycleScaleMode(): DisplaySettingsDto {
        val current = getSettingsEntity()
        val nextScale = when (parseScaleMode(current.defaultScaleMode)) {
            ScaleMode.CONTAIN -> ScaleMode.COVER
            ScaleMode.COVER -> ScaleMode.STRETCH
            ScaleMode.STRETCH -> ScaleMode.CONTAIN
        }
        return updateSettings(UpdateSettingsRequest(defaultScaleMode = nextScale))
    }

    suspend fun updatePin(request: PinUpdateRequest): DisplaySettingsDto = withContext(Dispatchers.IO) {
        val current = getSettingsEntity()
        if (current.pinEnabled) {
            val providedCurrent = request.currentPin.orEmpty()
            require(PinHasher.verifyPin(providedCurrent, current.pinSalt, current.pinHash)) {
                "PIN atual incorreto."
            }
        }

        val updated = if (request.enabled) {
            val newPin = request.newPin?.trim().orEmpty()
            val hashed = if (newPin.isNotEmpty()) {
                PinHasher.hashPin(newPin)
            } else if (!current.pinHash.isNullOrBlank() && !current.pinSalt.isNullOrBlank()) {
                null
            } else {
                throw IllegalArgumentException("Informe um PIN numérico de 4 a 8 dígitos.")
            }
            current.copy(
                pinEnabled = true,
                pinSalt = hashed?.salt ?: current.pinSalt,
                pinHash = hashed?.hash ?: current.pinHash,
                updatedAt = System.currentTimeMillis()
            )
        } else {
            current.copy(
                pinEnabled = false,
                pinSalt = null,
                pinHash = null,
                updatedAt = System.currentTimeMillis()
            )
        }

        settingsDao.upsert(updated)
        updated.toDto()
    }

    suspend fun verifyPin(pin: String): Boolean = withContext(Dispatchers.IO) {
        val current = getSettingsEntity()
        if (!current.pinEnabled) return@withContext true
        PinHasher.verifyPin(pin, current.pinSalt, current.pinHash)
    }

    suspend fun isPinEnabled(): Boolean = getSettingsEntity().pinEnabled

    private fun MediaAssetEntity.toDto(): MediaAssetDto = MediaAssetDto(
        id = id,
        originalName = originalName,
        fileName = fileName,
        mimeType = mimeType,
        mediaType = runCatching { MediaType.valueOf(mediaType) }.getOrDefault(MediaType.IMAGE),
        sizeBytes = sizeBytes,
        width = width,
        height = height,
        durationMs = durationMs,
        createdAt = createdAt,
        url = "/api/media/$id/file"
    )

    private fun PlaylistItemWithMedia.toDto(): PlaylistItemDto = PlaylistItemDto(
        id = item.id,
        playlistId = item.playlistId,
        mediaId = item.mediaId,
        position = item.position,
        durationSec = item.durationSec,
        scaleModeOverride = item.scaleModeOverride?.let { parseScaleMode(it) },
        isEnabled = item.isEnabled,
        media = media.toDto()
    )

    private fun PlaylistWithItems.toDto(): PlaylistDto = PlaylistDto(
        id = playlist.id,
        name = playlist.name,
        isEnabled = playlist.isEnabled,
        isDefaultFallback = playlist.isDefaultFallback,
        priority = playlist.priority,
        startDate = playlist.startDate,
        endDate = playlist.endDate,
        startTime = playlist.startTime,
        endTime = playlist.endTime,
        daysOfWeekMask = playlist.daysOfWeekMask,
        loopMode = runCatching { LoopMode.valueOf(playlist.loopMode) }.getOrDefault(LoopMode.LOOP),
        createdAt = playlist.createdAt,
        updatedAt = playlist.updatedAt,
        items = items.sortedBy { it.item.position }.map { it.toDto() }
    )

    private fun DisplaySettingsEntity.toDto(): DisplaySettingsDto = DisplaySettingsDto(
        rotationDegrees = RotationDegrees.normalize(rotationDegrees),
        defaultScaleMode = parseScaleMode(defaultScaleMode),
        defaultImageDurationSec = defaultImageDurationSec,
        transitionType = runCatching { TransitionType.valueOf(transitionType) }.getOrDefault(TransitionType.FADE),
        transitionDurationMs = transitionDurationMs,
        videoMuted = videoMuted,
        videoVolume = videoVolume,
        standbyMode = runCatching { StandbyMode.valueOf(standbyMode) }.getOrDefault(StandbyMode.CLOCK_QR),
        serverPort = serverPort,
        pinEnabled = pinEnabled,
        autoStartOnBoot = autoStartOnBoot,
        updatedAt = updatedAt
    )

    private fun parseScaleMode(raw: String): ScaleMode =
        runCatching { ScaleMode.valueOf(raw) }.getOrDefault(ScaleMode.CONTAIN)
}
