package com.display.signage.ui.player

import android.net.Uri
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.display.signage.R
import com.display.signage.domain.ScaleMode
import java.io.File

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerView(
    mediaFile: File,
    playbackKey: String,
    scaleMode: ScaleMode,
    isPaused: Boolean,
    muted: Boolean,
    volume: Float,
    seamlessLoop: Boolean,
    onEnded: () -> Unit,
    onError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val latestOnEnded by rememberUpdatedState(onEnded)
    val latestOnError by rememberUpdatedState(onError)

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build()
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    latestOnEnded()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                latestOnError()
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(mediaFile.absolutePath, playbackKey, seamlessLoop) {
        exoPlayer.repeatMode = if (seamlessLoop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        exoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(mediaFile)))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = !isPaused
    }

    LaunchedEffect(isPaused) {
        exoPlayer.playWhenReady = !isPaused
    }

    LaunchedEffect(muted, volume) {
        exoPlayer.volume = if (muted) 0f else volume.coerceIn(0f, 1f)
    }

    val resizeMode = when (scaleMode) {
        ScaleMode.CONTAIN -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        ScaleMode.COVER -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        ScaleMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    }

    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { ctx ->
            val inflated = LayoutInflater.from(ctx)
                .inflate(R.layout.view_texture_player, null, false) as PlayerView
            inflated.player = exoPlayer
            inflated.resizeMode = resizeMode
            inflated
        },
        update = { playerView ->
            if (playerView.player !== exoPlayer) {
                playerView.player = exoPlayer
            }
            if (playerView.resizeMode != resizeMode) {
                playerView.resizeMode = resizeMode
            }
        }
    )
}
