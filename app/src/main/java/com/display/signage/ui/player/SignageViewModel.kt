package com.display.signage.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.display.signage.data.repository.SignageRepository
import com.display.signage.domain.DisplaySettingsDto
import com.display.signage.domain.LoopMode
import com.display.signage.domain.MediaType
import com.display.signage.domain.PlaybackStatusSnapshot
import com.display.signage.domain.PlaylistDto
import com.display.signage.domain.PlaylistItemDto
import com.display.signage.domain.ScaleMode
import com.display.signage.domain.SchedulablePlaylist
import com.display.signage.domain.ScheduleResolver
import com.display.signage.server.NetworkUtils
import com.display.signage.server.PlaybackCommand
import com.display.signage.server.PlaybackCommandBus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDateTime

data class SignageUiState(
    val settings: DisplaySettingsDto = DisplaySettingsDto(),
    val activePlaylist: PlaylistDto? = null,
    val currentItem: PlaylistItemDto? = null,
    val currentMediaFile: File? = null,
    val currentIndex: Int = 0,
    val totalItems: Int = 0,
    val isPaused: Boolean = false,
    val isOverlayVisible: Boolean = false,
    val ipAddress: String = "127.0.0.1",
    val serverUrl: String = "http://127.0.0.1:8080",
    val playbackNonce: Long = 0L,
    val backExitHintVisible: Boolean = false
) {
    val activeScaleMode: ScaleMode
        get() = currentItem?.scaleModeOverride ?: settings.defaultScaleMode

    val isSingleVideoSeamlessLoop: Boolean
        get() = activePlaylist != null &&
            activePlaylist.loopMode != LoopMode.ONCE &&
            totalItems == 1 &&
            currentItem?.media?.mediaType == MediaType.VIDEO &&
            (currentItem.durationSec == null || currentItem.durationSec <= 0)
}

class SignageViewModel(
    private val repository: SignageRepository,
    private val commandBus: PlaybackCommandBus
) : ViewModel() {

    private val _uiState = MutableStateFlow(SignageUiState())
    val uiState: StateFlow<SignageUiState> = _uiState.asStateFlow()

    private val scheduleTick = MutableStateFlow(LocalDateTime.now())

    private var activeQueue: List<PlaylistItemDto> = emptyList()
    private var activePlaylistId: String? = null
    private var activeLoopMode: LoopMode = LoopMode.LOOP
    private var currentQueueIndex: Int = 0
    private var onceFinished: Boolean = false

    private var advanceTimerJob: Job? = null
    private var backHintJob: Job? = null

    init {
        refreshNetworkInfo(8080)
        startScheduleTicker()
        observeDataSources()
        observeRemoteCommands()
    }

    private fun startScheduleTicker() {
        viewModelScope.launch {
            while (isActive) {
                delay(10_000L)
                scheduleTick.value = LocalDateTime.now()
                refreshNetworkInfo(_uiState.value.settings.serverPort)
            }
        }
    }

    private fun observeDataSources() {
        viewModelScope.launch {
            combine(
                repository.observeSettings(),
                repository.observePlaylists(),
                scheduleTick
            ) { settings, playlists, now ->
                Triple(settings, playlists, now)
            }.collect { (settings, playlists, now) ->
                val ip = NetworkUtils.getLocalIpAddress()
                val url = NetworkUtils.buildServerUrl(ip, settings.serverPort)

                val playableById = playlists.associate { playlist ->
                    val validItems = playlist.items.filter { item ->
                        item.isEnabled && repository.resolveMediaFile(item.media.fileName) != null
                    }
                    playlist.id to validItems
                }

                val schedulables = playlists.map { p ->
                    SchedulablePlaylist(
                        id = p.id,
                        name = p.name,
                        isEnabled = p.isEnabled,
                        isDefaultFallback = p.isDefaultFallback,
                        priority = p.priority,
                        startDate = p.startDate,
                        endDate = p.endDate,
                        startTime = p.startTime,
                        endTime = p.endTime,
                        daysOfWeekMask = p.daysOfWeekMask,
                        loopMode = p.loopMode,
                        updatedAt = p.updatedAt,
                        hasPlayableItems = !playableById[p.id].isNullOrEmpty()
                    )
                }

                val resolved = ScheduleResolver.resolveActivePlaylist(schedulables, now)
                val activePlaylist = resolved?.let { r -> playlists.firstOrNull { it.id == r.id } }
                val validItems = activePlaylist?.let { playableById[it.id].orEmpty() }.orEmpty()

                applyResolvedPlaylist(settings, ip, url, activePlaylist, validItems)
            }
        }
    }

    private fun applyResolvedPlaylist(
        settings: DisplaySettingsDto,
        ip: String,
        url: String,
        playlist: PlaylistDto?,
        validItems: List<PlaylistItemDto>
    ) {
        if (playlist == null || validItems.isEmpty()) {
            advanceTimerJob?.cancel()
            activePlaylistId = null
            activeQueue = emptyList()
            currentQueueIndex = 0
            onceFinished = false
            _uiState.update { state ->
                state.copy(
                    settings = settings,
                    activePlaylist = null,
                    currentItem = null,
                    currentMediaFile = null,
                    currentIndex = 0,
                    totalItems = 0,
                    ipAddress = ip,
                    serverUrl = url
                )
            }
            publishLiveStatus()
            return
        }

        val playlistChanged = playlist.id != activePlaylistId
        val loopChanged = playlist.loopMode != activeLoopMode
        val previousItemId = activeQueue.getOrNull(currentQueueIndex)?.id

        if (playlistChanged || loopChanged) {
            activePlaylistId = playlist.id
            activeLoopMode = playlist.loopMode
            onceFinished = false
            activeQueue = buildQueue(validItems, playlist.loopMode, lastPlayedId = null)
            currentQueueIndex = 0
        } else {
            // Same playlist updated in DB: preserve currently playing item when still valid
            val updatedById = validItems.associateBy { it.id }
            val currentItemStillExists = previousItemId != null && previousItemId in updatedById
            activeQueue = if (playlist.loopMode == LoopMode.SHUFFLE && currentItemStillExists) {
                val kept = activeQueue.mapNotNull { updatedById[it.id] }
                val added = validItems.filter { item -> kept.none { it.id == item.id } }.shuffled()
                kept + added
            } else {
                validItems
            }
            currentQueueIndex = if (currentItemStillExists) {
                activeQueue.indexOfFirst { it.id == previousItemId }.coerceAtLeast(0)
            } else {
                0
            }
        }

        if (onceFinished) {
            _uiState.update { state ->
                state.copy(
                    settings = settings,
                    activePlaylist = playlist,
                    currentItem = null,
                    currentMediaFile = null,
                    currentIndex = 0,
                    totalItems = activeQueue.size,
                    ipAddress = ip,
                    serverUrl = url
                )
            }
            publishLiveStatus()
            return
        }

        val selectedItem = activeQueue.getOrNull(currentQueueIndex)
        val mediaFile = selectedItem?.let { repository.resolveMediaFile(it.media.fileName) }
        val prevStateItemId = _uiState.value.currentItem?.id
        val prevStateDuration = _uiState.value.settings.defaultImageDurationSec
        val itemChanged = selectedItem?.id != prevStateItemId ||
            selectedItem?.durationSec != _uiState.value.currentItem?.durationSec ||
            settings.defaultImageDurationSec != prevStateDuration

        _uiState.update { state ->
            state.copy(
                settings = settings,
                activePlaylist = playlist,
                currentItem = selectedItem,
                currentMediaFile = mediaFile,
                currentIndex = currentQueueIndex,
                totalItems = activeQueue.size,
                ipAddress = ip,
                serverUrl = url
            )
        }
        publishLiveStatus()

        if (itemChanged || playlistChanged) {
            scheduleAutoAdvanceIfNeeded()
        }
    }

    private fun buildQueue(
        items: List<PlaylistItemDto>,
        loopMode: LoopMode,
        lastPlayedId: String?
    ): List<PlaylistItemDto> {
        if (loopMode != LoopMode.SHUFFLE || items.size <= 1) return items
        val shuffled = items.shuffled().toMutableList()
        if (lastPlayedId != null && shuffled.first().id == lastPlayedId && shuffled.size > 1) {
            val swapIndex = 1
            val tmp = shuffled[0]
            shuffled[0] = shuffled[swapIndex]
            shuffled[swapIndex] = tmp
        }
        return shuffled
    }

    private fun scheduleAutoAdvanceIfNeeded() {
        advanceTimerJob?.cancel()
        val state = _uiState.value
        val item = state.currentItem ?: return
        if (state.isPaused) return

        val delaySeconds: Int? = when (item.media.mediaType) {
            MediaType.IMAGE -> (item.durationSec ?: state.settings.defaultImageDurationSec).coerceAtLeast(2)
            MediaType.VIDEO -> item.durationSec?.takeIf { it > 0 }
        }

        if (delaySeconds != null) {
            advanceTimerJob = viewModelScope.launch {
                delay(delaySeconds * 1000L)
                advanceNext(auto = true)
            }
        }
    }

    fun onVideoEnded() {
        val state = _uiState.value
        if (state.isPaused || state.isSingleVideoSeamlessLoop) return
        advanceNext(auto = true)
    }

    fun onMediaPlaybackError() {
        if (activeQueue.size <= 1) return
        advanceTimerJob?.cancel()
        advanceTimerJob = viewModelScope.launch {
            delay(1_500L)
            advanceNext(auto = true)
        }
    }

    fun nextItem() {
        onceFinished = false
        advanceNext(auto = false)
    }

    fun previousItem() {
        if (activeQueue.isEmpty()) return
        onceFinished = false
        currentQueueIndex = if (currentQueueIndex <= 0) activeQueue.lastIndex else currentQueueIndex - 1
        emitCurrentQueueItem()
    }

    private fun advanceNext(auto: Boolean) {
        if (activeQueue.isEmpty()) return

        val nextIndex = currentQueueIndex + 1
        if (nextIndex >= activeQueue.size) {
            if (auto && activeLoopMode == LoopMode.ONCE) {
                onceFinished = true
                advanceTimerJob?.cancel()
                _uiState.update { it.copy(currentItem = null, currentMediaFile = null) }
                publishLiveStatus()
                return
            }
            if (activeLoopMode == LoopMode.SHUFFLE && activeQueue.size > 1) {
                val lastId = activeQueue.getOrNull(currentQueueIndex)?.id
                activeQueue = buildQueue(activeQueue, LoopMode.SHUFFLE, lastId)
            }
            currentQueueIndex = 0
        } else {
            currentQueueIndex = nextIndex
        }
        emitCurrentQueueItem()
    }

    private fun emitCurrentQueueItem() {
        val item = activeQueue.getOrNull(currentQueueIndex)
        val file = item?.let { repository.resolveMediaFile(it.media.fileName) }
        _uiState.update { state ->
            state.copy(
                currentItem = item,
                currentMediaFile = file,
                currentIndex = currentQueueIndex,
                totalItems = activeQueue.size,
                playbackNonce = state.playbackNonce + 1L
            )
        }
        publishLiveStatus()
        scheduleAutoAdvanceIfNeeded()
    }

    fun togglePause() {
        val nowPaused = !_uiState.value.isPaused
        _uiState.update { it.copy(isPaused = nowPaused) }
        if (nowPaused) {
            advanceTimerJob?.cancel()
        } else {
            scheduleAutoAdvanceIfNeeded()
        }
        publishLiveStatus()
    }

    fun toggleOverlay() {
        val show = !_uiState.value.isOverlayVisible
        if (show) {
            refreshNetworkInfo(_uiState.value.settings.serverPort)
        }
        _uiState.update { it.copy(isOverlayVisible = show) }
        publishLiveStatus()
    }

    fun showOverlay() {
        refreshNetworkInfo(_uiState.value.settings.serverPort)
        _uiState.update { it.copy(isOverlayVisible = true) }
        publishLiveStatus()
    }

    fun hideOverlay() {
        _uiState.update { it.copy(isOverlayVisible = false) }
        publishLiveStatus()
    }

    fun cycleRotation() {
        viewModelScope.launch {
            repository.cycleRotation()
        }
    }

    fun cycleScaleMode() {
        viewModelScope.launch {
            repository.cycleScaleMode()
        }
    }

    fun showBackExitHint() {
        backHintJob?.cancel()
        _uiState.update { it.copy(backExitHintVisible = true) }
        backHintJob = viewModelScope.launch {
            delay(2_000L)
            _uiState.update { it.copy(backExitHintVisible = false) }
        }
    }

    private fun refreshNetworkInfo(port: Int) {
        val ip = NetworkUtils.getLocalIpAddress()
        _uiState.update {
            it.copy(
                ipAddress = ip,
                serverUrl = NetworkUtils.buildServerUrl(ip, port)
            )
        }
    }

    private fun observeRemoteCommands() {
        viewModelScope.launch {
            commandBus.commands.collect { command ->
                when (command) {
                    PlaybackCommand.Next -> nextItem()
                    PlaybackCommand.Previous -> previousItem()
                    PlaybackCommand.TogglePause -> togglePause()
                    PlaybackCommand.ToggleOverlay -> toggleOverlay()
                    PlaybackCommand.OpenHomeSettings,
                    PlaybackCommand.OpenOverlayPermission -> Unit
                    is PlaybackCommand.RestartServer -> refreshNetworkInfo(command.newPort)
                }
            }
        }
    }

    private fun publishLiveStatus() {
        val state = _uiState.value
        commandBus.updateStatus(
            PlaybackStatusSnapshot(
                isPlaying = state.currentItem != null && !state.isPaused,
                isPaused = state.isPaused,
                isOverlayVisible = state.isOverlayVisible,
                activePlaylistId = state.activePlaylist?.id,
                activePlaylistName = state.activePlaylist?.name,
                currentItemId = state.currentItem?.id,
                currentMediaName = state.currentItem?.media?.originalName,
                currentMediaType = state.currentItem?.media?.mediaType,
                currentItemIndex = state.currentIndex,
                totalItemsInPlaylist = state.totalItems
            )
        )
    }

    class Factory(
        private val repository: SignageRepository,
        private val commandBus: PlaybackCommandBus
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SignageViewModel(repository, commandBus) as T
        }
    }
}
