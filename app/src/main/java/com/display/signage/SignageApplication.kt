package com.display.signage

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.display.signage.data.db.SignageDatabase
import com.display.signage.data.repository.SignageRepository
import com.display.signage.data.storage.MediaStorageManager
import com.display.signage.domain.SessionTokenStore
import com.display.signage.server.PlaybackCommandBus
import com.display.signage.server.ScreenCaptureManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SignageApplication : Application(), ImageLoaderFactory {

    lateinit var database: SignageDatabase
        private set
    lateinit var storageManager: MediaStorageManager
        private set
    lateinit var repository: SignageRepository
        private set
    lateinit var commandBus: PlaybackCommandBus
        private set
    lateinit var sessionTokenStore: SessionTokenStore
        private set
    lateinit var screenCaptureManager: ScreenCaptureManager
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        database = SignageDatabase.create(this)
        storageManager = MediaStorageManager(this)
        repository = SignageRepository(database, storageManager)
        commandBus = PlaybackCommandBus()
        sessionTokenStore = SessionTokenStore()
        screenCaptureManager = ScreenCaptureManager()

        appScope.launch {
            repository.ensureInitialized()
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_cache"))
                    .maxSizeBytes(64L * 1024L * 1024L)
                    .build()
            }
            .crossfade(false)
            .build()
    }
}
