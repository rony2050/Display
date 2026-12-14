package com.display.signage.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.display.signage.domain.MediaType
import com.display.signage.domain.RotationDegrees
import com.display.signage.domain.ScaleMode
import com.display.signage.domain.TransitionType
import com.display.signage.ui.theme.SignageColors
import java.io.File

private data class RenderSlot(
    val itemId: String,
    val mediaFile: File,
    val mediaType: MediaType,
    val scaleMode: ScaleMode,
    val nonce: Long
)

@Composable
fun SignagePlayerScreen(
    state: SignageUiState,
    onVideoEnded: () -> Unit,
    onMediaError: () -> Unit,
    onToggleOverlay: () -> Unit,
    onTogglePause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCycleRotation: () -> Unit,
    onCycleScaleMode: () -> Unit,
    onOpenAndroidSettings: () -> Unit,
    onCloseOverlay: () -> Unit
) {
    RotatedViewport(rotationDegrees = state.settings.rotationDegrees) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SignageColors.CanvasBlack)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = !state.isOverlayVisible,
                    onClick = onToggleOverlay
                )
        ) {
            val activeSlot = if (state.currentItem != null && state.currentMediaFile != null) {
                RenderSlot(
                    itemId = state.currentItem.id,
                    mediaFile = state.currentMediaFile,
                    mediaType = state.currentItem.media.mediaType,
                    scaleMode = state.activeScaleMode,
                    nonce = state.playbackNonce
                )
            } else {
                null
            }

            if (activeSlot == null) {
                StandbyScreen(
                    mode = state.settings.standbyMode,
                    serverUrl = state.serverUrl,
                    rotationDegrees = state.settings.rotationDegrees
                )
            } else {
                val transitionMs = state.settings.transitionDurationMs.coerceIn(0, 2000)
                AnimatedContent(
                    targetState = activeSlot,
                    transitionSpec = {
                        if (state.settings.transitionType == TransitionType.FADE && transitionMs > 0) {
                            fadeIn(animationSpec = tween(transitionMs)) togetherWith
                                fadeOut(animationSpec = tween(transitionMs))
                        } else {
                            EnterTransition.None togetherWith ExitTransition.None
                        }
                    },
                    contentKey = { "${it.itemId}_${it.nonce}" },
                    label = "SignageMediaTransition"
                ) { slot ->
                    when (slot.mediaType) {
                        MediaType.IMAGE -> ImageSlideView(
                            mediaFile = slot.mediaFile,
                            scaleMode = slot.scaleMode,
                            onError = onMediaError
                        )
                        MediaType.VIDEO -> VideoPlayerView(
                            mediaFile = slot.mediaFile,
                            playbackKey = "${slot.itemId}_${slot.nonce}",
                            scaleMode = slot.scaleMode,
                            isPaused = state.isPaused,
                            muted = state.settings.videoMuted,
                            volume = state.settings.videoVolume,
                            seamlessLoop = state.isSingleVideoSeamlessLoop,
                            onEnded = onVideoEnded,
                            onError = onMediaError
                        )
                    }
                }
            }

            if (state.isOverlayVisible) {
                TvControlOverlay(
                    state = state,
                    onTogglePause = onTogglePause,
                    onPrevious = onPrevious,
                    onNext = onNext,
                    onCycleRotation = onCycleRotation,
                    onCycleScaleMode = onCycleScaleMode,
                    onOpenAndroidSettings = onOpenAndroidSettings,
                    onClose = onCloseOverlay
                )
            }

            if (state.backExitHintVisible) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 36.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(SignageColors.SurfaceCard)
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "Pressione Voltar novamente para sair do DisplayTV",
                        color = SignageColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun ImageSlideView(
    mediaFile: File,
    scaleMode: ScaleMode,
    onError: () -> Unit
) {
    val context = LocalContext.current
    val contentScale = when (scaleMode) {
        ScaleMode.CONTAIN -> ContentScale.Fit
        ScaleMode.COVER -> ContentScale.Crop
        ScaleMode.STRETCH -> ContentScale.FillBounds
    }

    val request = remember(mediaFile.absolutePath, mediaFile.lastModified()) {
        ImageRequest.Builder(context)
            .data(mediaFile)
            .allowHardware(true)
            .build()
    }

    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = contentScale,
        onError = { onError() },
        modifier = Modifier
            .fillMaxSize()
            .background(SignageColors.CanvasBlack)
    )
}

@Composable
fun RotatedViewport(
    rotationDegrees: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val normalized = RotationDegrees.normalize(rotationDegrees)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SignageColors.CanvasBlack),
        contentAlignment = Alignment.Center
    ) {
        val isQuarterTurn = normalized == 90 || normalized == 270
        val innerModifier = if (isQuarterTurn) {
            Modifier
                .requiredSize(width = maxHeight, height = maxWidth)
                .graphicsLayer { rotationZ = normalized.toFloat() }
        } else {
            Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = normalized.toFloat() }
        }

        Box(modifier = innerModifier) {
            content()
        }
    }
}
