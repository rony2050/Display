package com.display.signage

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.display.signage.server.PlaybackCommand
import com.display.signage.server.SignageServerService
import com.display.signage.ui.player.SignagePlayerScreen
import com.display.signage.ui.player.SignageViewModel
import com.display.signage.ui.theme.DisplayTvTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: SignageViewModel by viewModels {
        val app = application as SignageApplication
        SignageViewModel.Factory(app.repository, app.commandBus)
    }

    private var lastBackPressedMs: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        applyImmersiveFullscreen()
        SignageServerService.start(this)
        observeSystemCommands()

        setContent {
            DisplayTvTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                SignagePlayerScreen(
                    state = state,
                    onVideoEnded = viewModel::onVideoEnded,
                    onMediaError = viewModel::onMediaPlaybackError,
                    onToggleOverlay = viewModel::toggleOverlay,
                    onTogglePause = viewModel::togglePause,
                    onPrevious = viewModel::previousItem,
                    onNext = viewModel::nextItem,
                    onCycleRotation = viewModel::cycleRotation,
                    onCycleScaleMode = viewModel::cycleScaleMode,
                    onOpenAndroidSettings = ::openAndroidSettings,
                    onCloseOverlay = viewModel::hideOverlay
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        (application as SignageApplication).screenCaptureManager.attach(this)
        applyImmersiveFullscreen()
    }

    override fun onDestroy() {
        (application as SignageApplication).screenCaptureManager.detach(this)
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveFullscreen()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val isOverlayVisible = viewModel.uiState.value.isOverlayVisible
            when (event.keyCode) {
                KeyEvent.KEYCODE_MENU,
                KeyEvent.KEYCODE_INFO -> {
                    viewModel.toggleOverlay()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                KeyEvent.KEYCODE_SPACE -> {
                    viewModel.togglePause()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_NEXT -> {
                    viewModel.nextItem()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                    viewModel.previousItem()
                    return true
                }
                KeyEvent.KEYCODE_BACK -> {
                    if (isOverlayVisible) {
                        viewModel.hideOverlay()
                        return true
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastBackPressedMs < 2_000L) {
                        finish()
                    } else {
                        lastBackPressedMs = now
                        viewModel.showBackExitHint()
                    }
                    return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                    if (!isOverlayVisible) {
                        viewModel.showOverlay()
                        return true
                    }
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (!isOverlayVisible) {
                        viewModel.nextItem()
                        return true
                    }
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (!isOverlayVisible) {
                        viewModel.previousItem()
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun observeSystemCommands() {
        val app = application as SignageApplication
        lifecycleScope.launch {
            app.commandBus.commands.collect { command ->
                when (command) {
                    PlaybackCommand.OpenHomeSettings -> openHomeLauncherSettings()
                    PlaybackCommand.OpenOverlayPermission -> openOverlayPermissionSettings()
                    else -> Unit
                }
            }
        }
    }

    private fun openHomeLauncherSettings() {
        val opened = runCatching {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        }.isSuccess
        if (!opened) {
            runCatching {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }
    }

    private fun openOverlayPermissionSettings() {
        val opened = runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }.isSuccess
        if (!opened) {
            runCatching {
                val fallback = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")
                )
                startActivity(fallback)
            }
        }
    }

    private fun openAndroidSettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun applyImmersiveFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
}
