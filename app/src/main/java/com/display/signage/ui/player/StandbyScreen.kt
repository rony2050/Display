package com.display.signage.ui.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.display.signage.domain.StandbyMode
import com.display.signage.ui.theme.SignageColors
import com.display.signage.ui.util.QrCodeGenerator
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun StandbyScreen(
    mode: StandbyMode,
    serverUrl: String,
    rotationDegrees: Int,
    modifier: Modifier = Modifier
) {
    if (mode == StandbyMode.BLACK) {
        Box(modifier = modifier.fillMaxSize().background(SignageColors.CanvasBlack))
        return
    }

    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1_000L)
        }
    }

    val ptBr = remember { Locale("pt", "BR") }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", ptBr) }
    val secondsFormatter = remember { DateTimeFormatter.ofPattern(":ss", ptBr) }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", ptBr) }

    val qrBitmap = remember(serverUrl) {
        QrCodeGenerator.generate(serverUrl, 440)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SignageColors.SurfaceBase)
            .padding(horizontal = 48.dp, vertical = 27.dp)
    ) {
        val isLandscapeLayout = maxWidth >= maxHeight
        val formattedDate = now.format(dateFormatter).replaceFirstChar { it.uppercase() }

        if (isLandscapeLayout) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ClockAndStatusColumn(
                    timeText = now.format(timeFormatter),
                    secondsText = now.format(secondsFormatter),
                    dateText = formattedDate,
                    serverUrl = serverUrl,
                    rotationDegrees = rotationDegrees,
                    alignCenter = false,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(40.dp))
                QrAccessCard(qrBitmap = qrBitmap, serverUrl = serverUrl)
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                ClockAndStatusColumn(
                    timeText = now.format(timeFormatter),
                    secondsText = now.format(secondsFormatter),
                    dateText = formattedDate,
                    serverUrl = serverUrl,
                    rotationDegrees = rotationDegrees,
                    alignCenter = true
                )
                QrAccessCard(qrBitmap = qrBitmap, serverUrl = serverUrl)
            }
        }
    }
}

@Composable
private fun ClockAndStatusColumn(
    timeText: String,
    secondsText: String,
    dateText: String,
    serverUrl: String,
    rotationDegrees: Int,
    alignCenter: Boolean,
    modifier: Modifier = Modifier
) {
    val alignment = if (alignCenter) Alignment.CenterHorizontally else Alignment.Start
    Column(
        modifier = modifier,
        horizontalAlignment = alignment
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(SignageColors.SurfaceCard)
                .border(1.dp, SignageColors.BorderSubtle, RoundedCornerShape(999.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(SignageColors.StatusSuccess)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "DISPLAYTV ONLINE  •  ROTAÇÃO ${rotationDegrees}°",
                color = SignageColors.TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = timeText,
                color = SignageColors.TextPrimary,
                fontSize = 84.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-2).sp,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Text(
                text = secondsText,
                color = SignageColors.SignalAmber,
                fontSize = 36.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.padding(bottom = 12.dp, start = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = dateText,
            color = SignageColors.TextSecondary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
            textAlign = if (alignCenter) TextAlign.Center else TextAlign.Start
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Nenhuma playlist ativa para o horário atual.",
            color = SignageColors.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
            textAlign = if (alignCenter) TextAlign.Center else TextAlign.Start
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Acesse o painel web em $serverUrl para enviar imagens, vídeos e agendar campanhas.",
            color = SignageColors.TextMuted,
            fontSize = 16.sp,
            lineHeight = 23.sp,
            textAlign = if (alignCenter) TextAlign.Center else TextAlign.Start
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Controle remoto: pressione OK ou MENU para abrir o painel rápido.",
            color = SignageColors.LiveCyan,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            textAlign = if (alignCenter) TextAlign.Center else TextAlign.Start
        )
    }
}

@Composable
private fun QrAccessCard(
    qrBitmap: android.graphics.Bitmap?,
    serverUrl: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(SignageColors.SurfaceCard)
            .border(1.dp, SignageColors.BorderSubtle, RoundedCornerShape(20.dp))
            .padding(24.dp)
    ) {
        Text(
            text = "PAINEL DE CONTROLE WEB",
            color = SignageColors.SignalAmber,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp
        )
        Spacer(modifier = Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .size(210.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White)
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            if (qrBitmap != null) {
                Image(
                    bitmap = qrBitmap.asImageBitmap(),
                    contentDescription = "QR Code de acesso ao painel web $serverUrl",
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = serverUrl,
            color = SignageColors.LiveCyan,
            fontSize = 17.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Mesma rede Wi-Fi / Cabo",
            color = SignageColors.TextMuted,
            fontSize = 13.sp
        )
    }
}
