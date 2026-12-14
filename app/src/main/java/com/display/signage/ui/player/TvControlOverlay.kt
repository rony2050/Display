package com.display.signage.ui.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.display.signage.domain.ScaleMode
import com.display.signage.ui.theme.SignageColors
import com.display.signage.ui.util.QrCodeGenerator

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvControlOverlay(
    state: SignageUiState,
    onTogglePause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCycleRotation: () -> Unit,
    onCycleScaleMode: () -> Unit,
    onOpenAndroidSettings: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val initialFocus = remember { FocusRequester() }
    val qrBitmap = remember(state.serverUrl) { QrCodeGenerator.generate(state.serverUrl, 360) }

    LaunchedEffect(Unit) {
        runCatching { initialFocus.requestFocus() }
    }

    val scaleLabel = when (state.settings.defaultScaleMode) {
        ScaleMode.CONTAIN -> "Ajustar"
        ScaleMode.COVER -> "Preencher"
        ScaleMode.STRETCH -> "Esticar"
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SignageColors.OverlayScrim)
            .padding(horizontal = 48.dp, vertical = 27.dp),
        contentAlignment = Alignment.Center
    ) {
        val compactVertical = maxWidth < 680.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(SignageColors.SurfaceElevated)
                .border(1.dp, SignageColors.BorderSubtle, RoundedCornerShape(20.dp))
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            if (compactVertical) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OverlayHeaderInfo(state = state)
                    OverlayQrBlock(qrBitmap = qrBitmap, serverUrl = state.serverUrl)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OverlayHeaderInfo(state = state, modifier = Modifier.weight(1f))
                    Spacer(modifier = Modifier.width(24.dp))
                    OverlayQrBlock(qrBitmap = qrBitmap, serverUrl = state.serverUrl)
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                TvActionButton(
                    label = if (state.isPaused) "Retomar" else "Pausar",
                    icon = if (state.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                    onClick = onTogglePause,
                    isPrimary = true,
                    modifier = Modifier.focusRequester(initialFocus)
                )
                TvActionButton(
                    label = "Anterior",
                    icon = Icons.Default.SkipPrevious,
                    onClick = onPrevious
                )
                TvActionButton(
                    label = "Próxima",
                    icon = Icons.Default.SkipNext,
                    onClick = onNext
                )
                TvActionButton(
                    label = "Rotação ${state.settings.rotationDegrees}°",
                    icon = Icons.Default.ScreenRotation,
                    onClick = onCycleRotation
                )
                TvActionButton(
                    label = "Escala: $scaleLabel",
                    icon = Icons.Default.AspectRatio,
                    onClick = onCycleScaleMode
                )
                TvActionButton(
                    label = "Config. TV",
                    icon = Icons.Default.Settings,
                    onClick = onOpenAndroidSettings
                )
                TvActionButton(
                    label = "Fechar",
                    icon = Icons.Default.Close,
                    onClick = onClose
                )
            }
        }
    }
}

@Composable
private fun OverlayHeaderInfo(
    state: SignageUiState,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "DISPLAYTV  •  CONTROLE RÁPIDO",
            color = SignageColors.SignalAmber,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp
        )
        Text(
            text = state.activePlaylist?.name ?: "Em espera (Standby)",
            color = SignageColors.TextPrimary,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )
        val itemSummary = if (state.currentItem != null) {
            "Mídia ${state.currentIndex + 1}/${state.totalItems}: ${state.currentItem.media.originalName}"
        } else {
            "Nenhuma mídia em exibição no momento"
        }
        Text(
            text = itemSummary,
            color = SignageColors.TextSecondary,
            fontSize = 16.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Painel Web: ${state.serverUrl}",
            color = SignageColors.LiveCyan,
            fontSize = 18.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold
        )
        val pinLabel = if (state.settings.pinEnabled) "PIN ativo" else "Acesso livre na rede local"
        Text(
            text = "Segurança: $pinLabel  •  Botão Voltar fecha este menu",
            color = SignageColors.TextMuted,
            fontSize = 14.sp
        )
    }
}

@Composable
private fun OverlayQrBlock(
    qrBitmap: android.graphics.Bitmap?,
    serverUrl: String
) {
    Box(
        modifier = Modifier
            .size(144.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White)
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        if (qrBitmap != null) {
            Image(
                bitmap = qrBitmap.asImageBitmap(),
                contentDescription = "QR Code para $serverUrl",
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun TvActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val bgColor = when {
        isFocused -> SignageColors.SignalAmber
        isPrimary -> SignageColors.SurfaceInteractive
        else -> SignageColors.SurfaceCard
    }
    val contentColor = if (isFocused) SignageColors.OnPrimary else SignageColors.TextPrimary
    val borderColor = if (isFocused) Color.White else SignageColors.BorderSubtle
    val borderWidth = if (isFocused) 3.dp else 1.dp

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .scale(if (isFocused) 1.04f else 1.0f)
            .height(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(borderWidth, borderColor, RoundedCornerShape(12.dp))
            .focusable(interactionSource = interactionSource)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .semantics {
                contentDescription = label
                role = Role.Button
            }
            .padding(horizontal = 20.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            color = contentColor,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
