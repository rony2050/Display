package com.display.signage.server

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import com.display.signage.data.repository.SignageRepository
import com.display.signage.domain.ActionOkResponse
import com.display.signage.domain.AddPlaylistItemRequest
import com.display.signage.domain.ApiErrorResponse
import com.display.signage.domain.AuthStatusResponse
import com.display.signage.domain.BootAutostartStatusDto
import com.display.signage.domain.CreatePlaylistRequest
import com.display.signage.domain.LiveStatusResponse
import com.display.signage.domain.LoginRequest
import com.display.signage.domain.LoginResponse
import com.display.signage.domain.MediaAssetDto
import com.display.signage.domain.PinUpdateRequest
import com.display.signage.domain.PinUpdateResponse
import com.display.signage.domain.ReorderItemsRequest
import com.display.signage.domain.SessionTokenStore
import com.display.signage.domain.UpdatePlaylistItemRequest
import com.display.signage.domain.UpdatePlaylistRequest
import com.display.signage.domain.UpdateSettingsRequest
import com.display.signage.domain.UploadResultDto
import io.ktor.http.CacheControl
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.http.content.streamProvider
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.cacheControl
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondFile
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

class EmbeddedWebServer(
    private val context: Context,
    private val repository: SignageRepository,
    private val commandBus: PlaybackCommandBus,
    private val tokenStore: SessionTokenStore,
    private val screenCaptureManager: ScreenCaptureManager
) {
    private var server: CIOApplicationEngine? = null
    @Volatile
    var currentPort: Int = 8080
        private set

    companion object {
        private const val TAG = "DisplayTVServer"
        private const val HEADER_AUTH_TOKEN = "X-Auth-Token"
    }

    @Synchronized
    fun start(port: Int) {
        stop()
        currentPort = port
        server = embeddedServer(CIO, port = port, host = "0.0.0.0") {
            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                        encodeDefaults = true
                        explicitNulls = false
                        isLenient = true
                    }
                )
            }

            install(CORS) {
                anyHost()
                allowMethod(HttpMethod.Get)
                allowMethod(HttpMethod.Post)
                allowMethod(HttpMethod.Put)
                allowMethod(HttpMethod.Delete)
                allowMethod(HttpMethod.Options)
                allowHeader(HttpHeaders.ContentType)
                allowHeader(HttpHeaders.Authorization)
                allowHeader(HEADER_AUTH_TOKEN)
            }

            install(StatusPages) {
                exception<IllegalArgumentException> { call, cause ->
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ApiErrorResponse("BAD_REQUEST", cause.message ?: "Dados inválidos.")
                    )
                }
                exception<java.time.format.DateTimeParseException> { call, _ ->
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ApiErrorResponse("INVALID_DATE_TIME", "Formato de data (AAAA-MM-DD) ou horário (HH:mm) inválido.")
                    )
                }
                exception<IllegalStateException> { call, cause ->
                    call.respond(
                        HttpStatusCode.Conflict,
                        ApiErrorResponse("STATE_ERROR", cause.message ?: "Operação não permitida no estado atual.")
                    )
                }
                exception<Throwable> { call, cause ->
                    Log.e(TAG, "Unhandled HTTP error", cause)
                    call.respond(
                        HttpStatusCode.InternalServerError,
                        ApiErrorResponse("INTERNAL_ERROR", "Erro interno ao processar requisição.")
                    )
                }
            }

            routing {
                // Static offline-first Web Admin SPA
                get("/") { respondAsset(call, "web/index.html", ContentType.Text.Html) }
                get("/index.html") { respondAsset(call, "web/index.html", ContentType.Text.Html) }
                get("/styles.css") { respondAsset(call, "web/styles.css", ContentType.Text.CSS) }
                get("/app.js") { respondAsset(call, "web/app.js", ContentType.Application.JavaScript) }
                get("/favicon.ico") { call.respond(HttpStatusCode.NoContent) }

                route("/api") {
                    // Auth endpoints (public)
                    get("/auth/status") {
                        val pinEnabled = repository.isPinEnabled()
                        val token = extractToken(call)
                        val authenticated = !pinEnabled || tokenStore.isValid(token)
                        call.respond(AuthStatusResponse(pinEnabled = pinEnabled, authenticated = authenticated))
                    }

                    post("/auth/login") {
                        val req = call.receive<LoginRequest>()
                        if (!repository.isPinEnabled()) {
                            call.respond(LoginResponse(token = tokenStore.issueToken()))
                            return@post
                        }
                        if (repository.verifyPin(req.pin.trim())) {
                            call.respond(LoginResponse(token = tokenStore.issueToken()))
                        } else {
                            call.respond(
                                HttpStatusCode.Unauthorized,
                                ApiErrorResponse("INVALID_PIN", "PIN incorreto.")
                            )
                        }
                    }

                    post("/auth/logout") {
                        tokenStore.revoke(extractToken(call))
                        call.respond(ActionOkResponse(message = "Sessão encerrada."))
                    }

                    // Live screen capture (JPEG)
                    get("/screenshot") {
                        if (!requireAuth(call)) return@get
                        val bytes = screenCaptureManager.captureJpeg()
                        if (bytes == null) {
                            call.respond(
                                HttpStatusCode.ServiceUnavailable,
                                ApiErrorResponse("SCREEN_UNAVAILABLE", "Tela do DisplayTV não está visível no momento.")
                            )
                            return@get
                        }
                        call.response.header(HttpHeaders.CacheControl, "no-store, no-cache, must-revalidate")
                        call.respondBytes(bytes = bytes, contentType = ContentType.Image.JPEG)
                    }

                    // Live status
                    get("/status") {
                        if (!requireAuth(call)) return@get
                        val settings = repository.getSettings()
                        val ip = NetworkUtils.getLocalIpAddress()
                        call.respond(
                            LiveStatusResponse(
                                serverUrl = NetworkUtils.buildServerUrl(ip, currentPort),
                                ipAddress = ip,
                                port = currentPort,
                                serverTimeIso = ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                                storage = repository.getStorageInfo(),
                                settings = settings,
                                playback = commandBus.status.value,
                                autostartStatus = readAutostartStatus()
                            )
                        )
                    }

                    // Media library
                    get("/media") {
                        if (!requireAuth(call)) return@get
                        call.respond(repository.getAllMedia())
                    }

                    post("/media/upload") {
                        if (!requireAuth(call)) return@post
                        val targetPlaylistId = call.request.queryParameters["playlistId"]?.takeIf { it.isNotBlank() }
                        val uploaded = mutableListOf<MediaAssetDto>()
                        val errors = mutableListOf<String>()

                        val multipart = call.receiveMultipart()
                        multipart.forEachPart { part ->
                            try {
                                if (part is PartData.FileItem) {
                                    val name = part.originalFileName ?: "arquivo"
                                    val contentType = part.contentType?.toString()
                                    try {
                                        val asset = withContext(Dispatchers.IO) {
                                            part.streamProvider().use { stream ->
                                                repository.uploadMedia(name, contentType, stream)
                                            }
                                        }
                                        uploaded += asset
                                        if (targetPlaylistId != null) {
                                            repository.addItemToPlaylist(
                                                targetPlaylistId,
                                                AddPlaylistItemRequest(mediaId = asset.id)
                                            )
                                        }
                                    } catch (ex: Exception) {
                                        errors += "$name: ${ex.message ?: "falha no envio"}"
                                    }
                                }
                            } finally {
                                part.dispose()
                            }
                        }

                        if (uploaded.isEmpty() && errors.isNotEmpty()) {
                            call.respond(
                                HttpStatusCode.BadRequest,
                                ApiErrorResponse("UPLOAD_FAILED", errors.joinToString("; "))
                            )
                            return@post
                        }
                        if (uploaded.isEmpty()) {
                            call.respond(
                                HttpStatusCode.BadRequest,
                                ApiErrorResponse("NO_FILES", "Nenhum arquivo encontrado na requisição.")
                            )
                            return@post
                        }

                        call.respond(HttpStatusCode.Created, UploadResultDto(uploaded = uploaded, errors = errors))
                    }

                    get("/media/{id}/file") {
                        if (!requireAuth(call)) return@get
                        val id = call.parameters["id"].orEmpty()
                        val resolved = repository.getMediaFileById(id)
                        if (resolved == null) {
                            call.respond(
                                HttpStatusCode.NotFound,
                                ApiErrorResponse("NOT_FOUND", "Arquivo de mídia não encontrado.")
                            )
                            return@get
                        }
                        val (entity, file) = resolved
                        call.response.header(HttpHeaders.ContentType, entity.mimeType)
                        call.response.header(HttpHeaders.CacheControl, "private, max-age=3600")
                        call.respondFile(file)
                    }

                    delete("/media/{id}") {
                        if (!requireAuth(call)) return@delete
                        val id = call.parameters["id"].orEmpty()
                        val removed = repository.deleteMedia(id)
                        if (!removed) {
                            call.respond(
                                HttpStatusCode.NotFound,
                                ApiErrorResponse("NOT_FOUND", "Mídia não encontrada.")
                            )
                            return@delete
                        }
                        call.respond(ActionOkResponse(message = "Mídia removida."))
                    }

                    // Playlists & schedules
                    get("/playlists") {
                        if (!requireAuth(call)) return@get
                        call.respond(repository.getAllPlaylists())
                    }

                    get("/playlists/{id}") {
                        if (!requireAuth(call)) return@get
                        val id = call.parameters["id"].orEmpty()
                        val playlist = repository.getPlaylistById(id)
                        if (playlist == null) {
                            call.respond(
                                HttpStatusCode.NotFound,
                                ApiErrorResponse("NOT_FOUND", "Playlist não encontrada.")
                            )
                            return@get
                        }
                        call.respond(playlist)
                    }

                    post("/playlists") {
                        if (!requireAuth(call)) return@post
                        val req = call.receive<CreatePlaylistRequest>()
                        val created = repository.createPlaylist(req)
                        call.respond(HttpStatusCode.Created, created)
                    }

                    put("/playlists/{id}") {
                        if (!requireAuth(call)) return@put
                        val id = call.parameters["id"].orEmpty()
                        val req = call.receive<UpdatePlaylistRequest>()
                        val updated = repository.updatePlaylist(id, req)
                        if (updated == null) {
                            call.respond(
                                HttpStatusCode.NotFound,
                                ApiErrorResponse("NOT_FOUND", "Playlist não encontrada.")
                            )
                            return@put
                        }
                        call.respond(updated)
                    }

                    delete("/playlists/{id}") {
                        if (!requireAuth(call)) return@delete
                        val id = call.parameters["id"].orEmpty()
                        if (!repository.deletePlaylist(id)) {
                            call.respond(
                                HttpStatusCode.NotFound,
                                ApiErrorResponse("NOT_FOUND", "Playlist não encontrada.")
                            )
                            return@delete
                        }
                        call.respond(ActionOkResponse(message = "Playlist excluída."))
                    }

                    post("/playlists/{id}/duplicate") {
                        if (!requireAuth(call)) return@post
                        val id = call.parameters["id"].orEmpty()
                        val duplicated = repository.duplicatePlaylist(id)
                        if (duplicated == null) {
                            call.respond(
                                HttpStatusCode.NotFound,
                                ApiErrorResponse("NOT_FOUND", "Playlist não encontrada.")
                            )
                            return@post
                        }
                        call.respond(HttpStatusCode.Created, duplicated)
                    }

                    post("/playlists/{id}/items") {
                        if (!requireAuth(call)) return@post
                        val playlistId = call.parameters["id"].orEmpty()
                        val req = call.receive<AddPlaylistItemRequest>()
                        val updated = repository.addItemToPlaylist(playlistId, req)
                        if (updated == null) {
                            call.respond(
                                HttpStatusCode.NotFound,
                                ApiErrorResponse("NOT_FOUND", "Playlist não encontrada.")
                            )
                            return@post
                        }
                        call.respond(HttpStatusCode.Created, updated)
                    }

                    put("/playlists/{id}/reorder") {
                        if (!requireAuth(call)) return@put
                        val playlistId = call.parameters["id"].orEmpty()
                        val req = call.receive<ReorderItemsRequest>()
                        val updated = repository.reorderPlaylistItems(playlistId, req.itemIds)
                        if (updated == null) {
                            call.respond(
                                HttpStatusCode.NotFound,
                                ApiErrorResponse("NOT_FOUND", "Playlist não encontrada.")
                            )
                            return@put
                        }
                        call.respond(updated)
                    }

                    put("/playlist-items/{itemId}") {
                        if (!requireAuth(call)) return@put
                        val itemId = call.parameters["itemId"].orEmpty()
                        val req = call.receive<UpdatePlaylistItemRequest>()
                        val updated = repository.updatePlaylistItem(itemId, req)
                        if (updated == null) {
                            call.respond(
                                HttpStatusCode.NotFound,
                                ApiErrorResponse("NOT_FOUND", "Item não encontrado.")
                            )
                            return@put
                        }
                        call.respond(updated)
                    }

                    delete("/playlist-items/{itemId}") {
                        if (!requireAuth(call)) return@delete
                        val itemId = call.parameters["itemId"].orEmpty()
                        val updated = repository.deletePlaylistItem(itemId)
                        if (updated == null) {
                            call.respond(
                                HttpStatusCode.NotFound,
                                ApiErrorResponse("NOT_FOUND", "Item não encontrado.")
                            )
                            return@delete
                        }
                        call.respond(updated)
                    }

                    // Display & system settings
                    get("/settings") {
                        if (!requireAuth(call)) return@get
                        call.respond(repository.getSettings())
                    }

                    put("/settings") {
                        if (!requireAuth(call)) return@put
                        val prevPort = currentPort
                        val req = call.receive<UpdateSettingsRequest>()
                        val updated = repository.updateSettings(req)
                        call.respond(updated)
                        if (updated.serverPort != prevPort) {
                            commandBus.send(PlaybackCommand.RestartServer(updated.serverPort))
                        }
                    }

                    put("/settings/pin") {
                        if (!requireAuth(call)) return@put
                        val req = call.receive<PinUpdateRequest>()
                        val updated = repository.updatePin(req)
                        tokenStore.revokeAll()
                        val freshToken = if (updated.pinEnabled) tokenStore.issueToken() else null
                        call.respond(PinUpdateResponse(settings = updated, token = freshToken))
                    }

                    // Live remote control actions
                    post("/control/{action}") {
                        if (!requireAuth(call)) return@post
                        when (call.parameters["action"]) {
                            "next" -> commandBus.send(PlaybackCommand.Next)
                            "previous" -> commandBus.send(PlaybackCommand.Previous)
                            "pause" -> commandBus.send(PlaybackCommand.TogglePause)
                            "overlay" -> commandBus.send(PlaybackCommand.ToggleOverlay)
                            "open-home-settings" -> commandBus.send(PlaybackCommand.OpenHomeSettings)
                            "open-overlay-permission" -> commandBus.send(PlaybackCommand.OpenOverlayPermission)
                            else -> {
                                call.respond(
                                    HttpStatusCode.BadRequest,
                                    ApiErrorResponse("UNKNOWN_ACTION", "Comando desconhecido.")
                                )
                                return@post
                            }
                        }
                        call.respond(ActionOkResponse(message = "Comando enviado à TV."))
                    }
                }
            }
        }.also { engine ->
            engine.start(wait = false)
            Log.i(TAG, "Embedded web server started on port $port")
        }
    }

    @Synchronized
    fun stop() {
        runCatching { server?.stop(gracePeriodMillis = 300, timeoutMillis = 1000) }
        server = null
    }

    private suspend fun requireAuth(call: ApplicationCall): Boolean {
        if (!repository.isPinEnabled()) return true
        val token = extractToken(call)
        if (tokenStore.isValid(token)) return true
        call.respond(
            HttpStatusCode.Unauthorized,
            ApiErrorResponse("UNAUTHORIZED", "Autenticação por PIN necessária.")
        )
        return false
    }

    private fun extractToken(call: ApplicationCall): String? {
        val headerToken = call.request.headers[HEADER_AUTH_TOKEN]
        if (!headerToken.isNullOrBlank()) return headerToken.trim()

        val authHeader = call.request.headers[HttpHeaders.Authorization]
        if (!authHeader.isNullOrBlank() && authHeader.startsWith("Bearer ", ignoreCase = true)) {
            return authHeader.substring(7).trim()
        }

        val queryToken = call.request.queryParameters["token"]
        if (!queryToken.isNullOrBlank()) return queryToken.trim()

        return null
    }

    private fun readAutostartStatus(): BootAutostartStatusDto {
        val canDrawOverlays = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
        val isDefaultLauncher = runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val resolved = context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            resolved?.activityInfo?.packageName == context.packageName
        }.getOrDefault(false)
        return BootAutostartStatusDto(
            isDefaultLauncher = isDefaultLauncher,
            canDrawOverlays = canDrawOverlays
        )
    }

    private suspend fun respondAsset(call: ApplicationCall, assetPath: String, contentType: ContentType) {
        val bytes = withContext(Dispatchers.IO) {
            context.assets.open(assetPath).use { it.readBytes() }
        }
        call.response.cacheControl(CacheControl.NoCache(null))
        call.respondBytes(bytes = bytes, contentType = contentType)
    }
}
