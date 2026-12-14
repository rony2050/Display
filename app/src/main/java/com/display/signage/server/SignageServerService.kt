package com.display.signage.server

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.display.signage.MainActivity
import com.display.signage.R
import com.display.signage.SignageApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SignageServerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var webServer: EmbeddedWebServer? = null

    companion object {
        private const val TAG = "SignageServerService"
        private const val CHANNEL_ID = "displaytv_web_server"
        private const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, SignageServerService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForegroundSafe(port = 8080)

        val app = application as SignageApplication
        val server = EmbeddedWebServer(
            context = applicationContext,
            repository = app.repository,
            commandBus = app.commandBus,
            tokenStore = app.sessionTokenStore,
            screenCaptureManager = app.screenCaptureManager
        )
        webServer = server

        serviceScope.launch {
            val settings = app.repository.getSettings()
            startServerWithFallback(server, settings.serverPort)
        }

        serviceScope.launch {
            app.commandBus.commands.collect { command ->
                if (command is PlaybackCommand.RestartServer) {
                    delay(400)
                    startServerWithFallback(server, command.newPort)
                }
            }
        }
    }

    private fun startServerWithFallback(server: EmbeddedWebServer, preferredPort: Int) {
        try {
            server.start(preferredPort)
            updateNotification(preferredPort)
        } catch (ex: Exception) {
            Log.e(TAG, "Failed to bind port $preferredPort, retrying 8081", ex)
            val fallbackPort = if (preferredPort == 8080) 8081 else 8080
            runCatching {
                server.start(fallbackPort)
                updateNotification(fallbackPort)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        webServer?.stop()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundSafe(port: Int) {
        val notification = buildNotification(port)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(port: Int) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(port))
    }

    private fun buildNotification(port: Int): Notification {
        val ip = NetworkUtils.getLocalIpAddress()
        val url = NetworkUtils.buildServerUrl(ip, port)
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.server_notification_title))
            .setContentText("Painel web em $url")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.server_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.server_channel_desc)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }
}
