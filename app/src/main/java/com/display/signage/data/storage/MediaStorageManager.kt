package com.display.signage.data.storage

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.StatFs
import com.display.signage.domain.MediaType
import com.display.signage.domain.StorageInfoDto
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.UUID

data class StoredMediaFile(
    val id: String,
    val originalName: String,
    val fileName: String,
    val mimeType: String,
    val mediaType: MediaType,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long
)

class MediaStorageManager(context: Context) {

    private val mediaDir: File = File(context.filesDir, "media").apply { mkdirs() }

    companion object {
        private const val MIN_FREE_DISK_RESERVE_BYTES = 50L * 1024L * 1024L // 50 MB safety reserve
        private const val MAX_FILE_SIZE_BYTES = 2L * 1024L * 1024L * 1024L // 2 GB max per file
        private const val IO_BUFFER_SIZE = 64 * 1024

        private val IMAGE_EXTENSIONS = mapOf(
            "jpg" to "image/jpeg",
            "jpeg" to "image/jpeg",
            "png" to "image/png",
            "webp" to "image/webp",
            "gif" to "image/gif",
            "bmp" to "image/bmp"
        )

        private val VIDEO_EXTENSIONS = mapOf(
            "mp4" to "video/mp4",
            "m4v" to "video/mp4",
            "webm" to "video/webm",
            "mkv" to "video/x-matroska",
            "mov" to "video/quicktime",
            "3gp" to "video/3gpp"
        )
    }

    fun saveUploadedStream(
        rawOriginalName: String?,
        rawMimeType: String?,
        inputStream: InputStream
    ): StoredMediaFile {
        mediaDir.mkdirs()

        val cleanName = sanitizeDisplayName(rawOriginalName)
        val ext = extractExtension(cleanName, rawMimeType)
        val resolved = resolveTypeAndMime(ext, rawMimeType)
            ?: throw IllegalArgumentException(
                "Formato não suportado ($ext). Use JPG, PNG, WebP, GIF, MP4, WebM ou MKV."
            )

        val (mediaType, mimeType) = resolved
        val id = UUID.randomUUID().toString()
        val finalFileName = "$id.$ext"
        val tempFile = File(mediaDir, "$id.tmp")
        val targetFile = File(mediaDir, finalFileName)

        val maxAllowed = (getAvailableDiskBytes() - MIN_FREE_DISK_RESERVE_BYTES)
            .coerceAtLeast(0L)
            .coerceAtMost(MAX_FILE_SIZE_BYTES)
        if (maxAllowed <= 0L) {
            throw IllegalStateException("Espaço livre insuficiente na Android TV.")
        }

        var totalBytes = 0L
        try {
            FileOutputStream(tempFile).use { output ->
                val buffer = ByteArray(IO_BUFFER_SIZE)
                while (true) {
                    val read = inputStream.read(buffer)
                    if (read == -1) break
                    totalBytes += read
                    if (totalBytes > maxAllowed) {
                        throw IllegalStateException("Arquivo excede o limite de espaço disponível na TV.")
                    }
                    output.write(buffer, 0, read)
                }
                output.flush()
            }

            if (totalBytes == 0L) {
                throw IllegalArgumentException("Arquivo enviado está vazio.")
            }

            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
        } catch (ex: Exception) {
            tempFile.delete()
            targetFile.delete()
            throw ex
        }

        val metadata = probeMediaMetadata(targetFile, mediaType)

        return StoredMediaFile(
            id = id,
            originalName = cleanName,
            fileName = finalFileName,
            mimeType = mimeType,
            mediaType = mediaType,
            sizeBytes = totalBytes,
            width = metadata.width,
            height = metadata.height,
            durationMs = metadata.durationMs
        )
    }

    fun resolveMediaFile(fileName: String): File? {
        if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) {
            return null
        }
        val candidate = File(mediaDir, fileName)
        val canonicalBase = mediaDir.canonicalFile
        val canonicalCandidate = candidate.canonicalFile
        if (!canonicalCandidate.path.startsWith(canonicalBase.path + File.separator)) {
            return null
        }
        return canonicalCandidate.takeIf { it.exists() && it.isFile }
    }

    fun deleteMediaFile(fileName: String): Boolean {
        val file = resolveMediaFile(fileName) ?: return false
        return file.delete()
    }

    fun getStorageInfo(mediaCount: Int): StorageInfoDto {
        mediaDir.mkdirs()
        val usedByMedia = mediaDir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".tmp") }
            ?.sumOf { it.length() }
            ?: 0L

        val stat = StatFs(mediaDir.absolutePath)
        return StorageInfoDto(
            mediaUsedBytes = usedByMedia,
            freeBytes = stat.availableBytes,
            totalBytes = stat.totalBytes,
            mediaCount = mediaCount
        )
    }

    private fun getAvailableDiskBytes(): Long {
        mediaDir.mkdirs()
        return StatFs(mediaDir.absolutePath).availableBytes
    }

    private data class MediaProbe(val width: Int = 0, val height: Int = 0, val durationMs: Long = 0L)

    private fun probeMediaMetadata(file: File, mediaType: MediaType): MediaProbe {
        return when (mediaType) {
            MediaType.IMAGE -> {
                try {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                    MediaProbe(
                        width = opts.outWidth.coerceAtLeast(0),
                        height = opts.outHeight.coerceAtLeast(0),
                        durationMs = 0L
                    )
                } catch (_: Exception) {
                    MediaProbe()
                }
            }
            MediaType.VIDEO -> {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(file.absolutePath)
                    val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    MediaProbe(width = width, height = height, durationMs = duration)
                } catch (_: Exception) {
                    MediaProbe()
                } finally {
                    runCatching { retriever.release() }
                }
            }
        }
    }

    private fun sanitizeDisplayName(raw: String?): String {
        val base = raw
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.replace(Regex("[\\r\\n\\t\\u0000]"), "")
            ?.trim()
            .orEmpty()
        if (base.isEmpty()) return "media_${System.currentTimeMillis()}"
        return base.take(140)
    }

    private fun extractExtension(name: String, rawMime: String?): String {
        val fromName = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (fromName in IMAGE_EXTENSIONS || fromName in VIDEO_EXTENSIONS) {
            return fromName
        }
        val mime = rawMime?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return when (mime) {
            "image/jpeg", "image/jpg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/bmp" -> "bmp"
            "video/mp4" -> "mp4"
            "video/webm" -> "webm"
            "video/x-matroska" -> "mkv"
            "video/quicktime" -> "mov"
            "video/3gpp" -> "3gp"
            else -> fromName.ifBlank { "bin" }
        }
    }

    private fun resolveTypeAndMime(ext: String, rawMime: String?): Pair<MediaType, String>? {
        val normalizedExt = ext.lowercase(Locale.ROOT)
        IMAGE_EXTENSIONS[normalizedExt]?.let { return MediaType.IMAGE to it }
        VIDEO_EXTENSIONS[normalizedExt]?.let { return MediaType.VIDEO to it }
        val mime = rawMime?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return when {
            mime.startsWith("image/") -> MediaType.IMAGE to mime
            mime.startsWith("video/") -> MediaType.VIDEO to mime
            else -> null
        }
    }
}
