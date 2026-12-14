package com.display.signage.server

import com.display.signage.domain.PlaybackStatusSnapshot
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface PlaybackCommand {
    data object Next : PlaybackCommand
    data object Previous : PlaybackCommand
    data object TogglePause : PlaybackCommand
    data object ToggleOverlay : PlaybackCommand
    data object OpenHomeSettings : PlaybackCommand
    data object OpenOverlayPermission : PlaybackCommand
    data class RestartServer(val newPort: Int) : PlaybackCommand
}

class PlaybackCommandBus {
    private val _commands = MutableSharedFlow<PlaybackCommand>(extraBufferCapacity = 16)
    val commands: SharedFlow<PlaybackCommand> = _commands.asSharedFlow()

    private val _status = MutableStateFlow(PlaybackStatusSnapshot())
    val status: StateFlow<PlaybackStatusSnapshot> = _status.asStateFlow()

    fun send(command: PlaybackCommand) {
        _commands.tryEmit(command)
    }

    fun updateStatus(snapshot: PlaybackStatusSnapshot) {
        _status.value = snapshot
    }
}
