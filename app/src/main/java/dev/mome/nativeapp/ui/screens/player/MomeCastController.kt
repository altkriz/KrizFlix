package dev.mome.nativeapp.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.mediarouter.media.MediaControlIntent
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import coil.compose.AsyncImage
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.MediaTrack
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.common.images.WebImage
import dev.mome.nativeapp.R
import dev.mome.nativeapp.SourceSubtitle
import kotlin.math.roundToInt

internal enum class CastConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
}

internal data class CastMediaRequest(
    val title: String,
    val subtitle: String = "",
    val url: String,
    val artworkUrl: String = "",
    val streamType: String = "",
    val startPositionMs: Long = 0L,
    val subtitles: List<SourceSubtitle> = emptyList(),
)

internal data class CastTrackOption(
    val id: Long,
    val name: String,
    val language: String,
    val type: Int,
)

internal val LocalMomeCastState = staticCompositionLocalOf<MomeCastState?> { null }

@Stable
internal class MomeCastState(
    private val context: Context,
    internal val router: MediaRouter?,
    internal val castContext: CastContext?,
    internal val selector: MediaRouteSelector,
) {
    var routes by mutableStateOf<List<MediaRouter.RouteInfo>>(emptyList())
        internal set

    var connectionState by mutableStateOf(CastConnectionState.DISCONNECTED)
        internal set

    var connectedDeviceName by mutableStateOf("")
        internal set

    var connectedRouteId by mutableStateOf<String?>(null)
        internal set

    var isCastingMedia by mutableStateOf(false)
        internal set

    var isPlaying by mutableStateOf(false)
        internal set

    var isBuffering by mutableStateOf(false)
        internal set

    var mediaTitle by mutableStateOf("")
        internal set

    var mediaSubtitle by mutableStateOf("")
        internal set

    var artworkUrl by mutableStateOf("")
        internal set

    var currentSourceUrl by mutableStateOf("")
        internal set

    var positionMs by mutableLongStateOf(0L)
        internal set

    var durationMs by mutableLongStateOf(0L)
        internal set

    var volume by mutableFloatStateOf(0.8f)
        internal set

    var isMuted by mutableStateOf(false)
        internal set

    var playbackRate by mutableFloatStateOf(1f)
        internal set

    var availableTracks by mutableStateOf<List<CastTrackOption>>(emptyList())
        internal set

    var activeTrackIds by mutableStateOf<Set<Long>>(emptySet())
        internal set

    var statusMessage by mutableStateOf("")
        internal set

    var controllerSheetOpen by mutableStateOf(false)

    internal var pendingMedia: CastMediaRequest? = null
    private var attachedClient: RemoteMediaClient? = null

    private val progressListener = RemoteMediaClient.ProgressListener { progressMs, totalDurationMs ->
        positionMs = progressMs.coerceAtLeast(0L)
        if (totalDurationMs > 0L) {
            durationMs = totalDurationMs
        }
    }

    private val clientCallback = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() = syncFromSession()
        override fun onMetadataUpdated() = syncFromSession()
        override fun onQueueStatusUpdated() = syncFromSession()
        override fun onPreloadStatusUpdated() = syncFromSession()
        override fun onSendingRemoteMediaRequest() {
            isBuffering = true
        }
    }

    val isConnected: Boolean
        get() = connectionState == CastConnectionState.CONNECTED

    val isConnecting: Boolean
        get() = connectionState == CastConnectionState.CONNECTING

    internal fun attachClient(client: RemoteMediaClient?) {
        if (attachedClient === client) return
        attachedClient?.let { old ->
            runCatching {
                old.unregisterCallback(clientCallback)
                old.removeProgressListener(progressListener)
            }
        }
        attachedClient = client
        client?.let { active ->
            runCatching {
                active.registerCallback(clientCallback)
                active.addProgressListener(progressListener, 500L)
            }
        }
    }

    internal fun syncFromSession() {
        val session = runCatching { castContext?.sessionManager?.currentCastSession }.getOrNull()
        val selectedRoute = runCatching { router?.selectedRoute?.takeIf { !it.isDefault && it.matchesSelector(selector) } }.getOrNull()

        if (session != null && session.isConnected) {
            connectionState = CastConnectionState.CONNECTED
            connectedDeviceName = runCatching { session.castDevice?.friendlyName }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: selectedRoute?.name
                ?: "Cast Device"
            connectedRouteId = selectedRoute?.id
            runCatching {
                volume = session.volume.toFloat().coerceIn(0f, 1f)
                isMuted = session.isMute
            }
            val client = runCatching { session.remoteMediaClient }.getOrNull()
            attachClient(client)

            val pending = pendingMedia
            if (pending != null && client != null) {
                pendingMedia = null
                loadMediaInternal(client, pending)
            }

            if (client != null && client.hasMediaSession()) {
                isCastingMedia = true
                isPlaying = client.isPlaying
                isBuffering = client.isBuffering || client.isLoadingNextItem
                val pos = client.approximateStreamPosition
                val dur = client.streamDuration
                if (pos >= 0L) positionMs = pos
                if (dur > 0L) durationMs = dur

                val info = client.mediaInfo
                val meta = info?.metadata
                if (info != null) {
                    currentSourceUrl = info.contentId.orEmpty().ifBlank { currentSourceUrl }
                    val remoteTitle = meta?.getString(MediaMetadata.KEY_TITLE).orEmpty()
                    val remoteSubtitle = meta?.getString(MediaMetadata.KEY_SUBTITLE).orEmpty()
                    val remoteArt = meta?.images?.firstOrNull()?.url?.toString().orEmpty()
                    if (remoteTitle.isNotBlank()) mediaTitle = remoteTitle
                    if (remoteSubtitle.isNotBlank()) mediaSubtitle = remoteSubtitle
                    if (remoteArt.isNotBlank()) artworkUrl = remoteArt

                    availableTracks = info.mediaTracks.orEmpty().map { track ->
                        CastTrackOption(
                            id = track.id,
                            name = track.name?.takeIf { it.isNotBlank() }
                                ?: track.language?.takeIf { it.isNotBlank() }
                                ?: "Track ${track.id}",
                            language = track.language.orEmpty(),
                            type = track.type,
                        )
                    }
                }

                val mediaStatus = client.mediaStatus
                if (mediaStatus != null) {
                    playbackRate = mediaStatus.playbackRate.toFloat().takeIf { it > 0f } ?: 1f
                    activeTrackIds = mediaStatus.activeTrackIds?.toSet().orEmpty()
                }
                statusMessage = if (isBuffering) "Buffering on $connectedDeviceName…" else "Casting to $connectedDeviceName"
            } else {
                isCastingMedia = false
                isPlaying = false
                isBuffering = false
                statusMessage = "Connected to $connectedDeviceName"
            }
        } else if (session != null && session.isConnecting) {
            connectionState = CastConnectionState.CONNECTING
            connectedDeviceName = runCatching { session.castDevice?.friendlyName }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: selectedRoute?.name
                ?: "Cast Device"
            connectedRouteId = selectedRoute?.id
            statusMessage = "Connecting to $connectedDeviceName…"
        } else if (selectedRoute != null) {
            // MediaRouter route selected (e.g., non-Cast remote playback route or connecting)
            val connecting = selectedRoute.connectionState == MediaRouter.RouteInfo.CONNECTION_STATE_CONNECTING
            connectionState = if (connecting) CastConnectionState.CONNECTING else CastConnectionState.CONNECTED
            connectedDeviceName = selectedRoute.name
            connectedRouteId = selectedRoute.id
            statusMessage = if (connecting) "Connecting to ${selectedRoute.name}…" else "Connected to ${selectedRoute.name}"
        } else {
            attachClient(null)
            connectionState = CastConnectionState.DISCONNECTED
            connectedDeviceName = ""
            connectedRouteId = null
            isCastingMedia = false
            isPlaying = false
            isBuffering = false
            statusMessage = ""
        }
    }

    fun refreshRoutes() {
        val activeRouter = router ?: return
        routes = runCatching {
            activeRouter.routes.filter { route ->
                !route.isDefault && route.isEnabled && route.matchesSelector(selector)
            }
        }.getOrDefault(emptyList())
        syncFromSession()
    }

    fun connectToRoute(route: MediaRouter.RouteInfo, mediaRequest: CastMediaRequest? = null) {
        val validRequest = mediaRequest?.takeIf {
            it.url.isNotBlank() && (it.url.startsWith("http://", true) || it.url.startsWith("https://", true))
        }
        val alreadySelected = connectedRouteId == route.id && isConnected
        if (alreadySelected) {
            if (validRequest != null) {
                castMedia(validRequest)
            }
            return
        }
        if (validRequest != null) {
            pendingMedia = validRequest
            mediaTitle = validRequest.title
            mediaSubtitle = validRequest.subtitle
            artworkUrl = validRequest.artworkUrl
            currentSourceUrl = validRequest.url
            positionMs = validRequest.startPositionMs
        }
        connectionState = CastConnectionState.CONNECTING
        connectedDeviceName = route.name
        connectedRouteId = route.id
        statusMessage = "Connecting to ${route.name}…"
        runCatching {
            router?.selectRoute(route)
        }.onFailure {
            connectionState = CastConnectionState.DISCONNECTED
            statusMessage = "Could not connect to ${route.name}"
        }
    }

    fun castMedia(request: CastMediaRequest) {
        if (request.url.isBlank()) return
        val scheme = Uri.parse(request.url).scheme?.lowercase()
        if (scheme !in setOf("http", "https")) {
            Toast.makeText(context, "Only HTTP/HTTPS network streams can be cast directly", Toast.LENGTH_SHORT).show()
            return
        }
        mediaTitle = request.title
        mediaSubtitle = request.subtitle
        artworkUrl = request.artworkUrl
        currentSourceUrl = request.url
        positionMs = request.startPositionMs

        val client = runCatching { castContext?.sessionManager?.currentCastSession?.remoteMediaClient }.getOrNull()
        if (client != null) {
            loadMediaInternal(client, request)
        } else {
            pendingMedia = request
            statusMessage = "Waiting for Cast device connection…"
        }
    }

    private fun loadMediaInternal(client: RemoteMediaClient, request: CastMediaRequest) {
        runCatching {
            attachClient(client)
            val meta = MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE).apply {
                putString(MediaMetadata.KEY_TITLE, request.title)
                if (request.subtitle.isNotBlank()) {
                    putString(MediaMetadata.KEY_SUBTITLE, request.subtitle)
                }
                if (request.artworkUrl.startsWith("http", ignoreCase = true)) {
                    addImage(WebImage(Uri.parse(request.artworkUrl)))
                }
            }

            val tracks = request.subtitles.mapIndexedNotNull { index, sub ->
                if (!sub.url.startsWith("http", ignoreCase = true)) return@mapIndexedNotNull null
                val subMime = when {
                    sub.mimeType.isNotBlank() -> sub.mimeType
                    sub.url.substringBefore('?').endsWith(".vtt", true) -> "text/vtt"
                    sub.url.substringBefore('?').endsWith(".ttml", true) -> "application/ttml+xml"
                    else -> "application/x-subrip"
                }
                MediaTrack.Builder((index + 1).toLong(), MediaTrack.TYPE_TEXT)
                    .setName(sub.title.ifBlank { sub.language.ifBlank { "Subtitle ${index + 1}" } })
                    .setSubtype(MediaTrack.SUBTYPE_SUBTITLES)
                    .setContentId(sub.url)
                    .setContentType(subMime)
                    .setLanguage(sub.language.ifBlank { "en" })
                    .build()
            }

            val cleanPath = request.url.substringBefore('?').lowercase()
            val contentType = when {
                request.streamType.equals("hls", true) || cleanPath.endsWith(".m3u8") -> "application/x-mpegurl"
                request.streamType.equals("dash", true) || cleanPath.endsWith(".mpd") -> "application/dash+xml"
                cleanPath.endsWith(".webm") -> "video/webm"
                cleanPath.endsWith(".mkv") -> "video/x-matroska"
                else -> "video/mp4"
            }

            val mediaInfoBuilder = MediaInfo.Builder(request.url)
                .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                .setContentType(contentType)
                .setMetadata(meta)

            if (tracks.isNotEmpty()) {
                mediaInfoBuilder.setMediaTracks(tracks)
            }

            val loadRequest = MediaLoadRequestData.Builder()
                .setMediaInfo(mediaInfoBuilder.build())
                .setAutoplay(true)
                .setCurrentTime(request.startPositionMs.coerceAtLeast(0L))
                .build()

            isBuffering = true
            isCastingMedia = true
            statusMessage = "Loading on $connectedDeviceName…"
            client.load(loadRequest)
        }.onFailure {
            statusMessage = "Failed to load stream on $connectedDeviceName"
        }
    }

    fun togglePlayPause() {
        val client = attachedClient ?: runCatching {
            castContext?.sessionManager?.currentCastSession?.remoteMediaClient
        }.getOrNull() ?: return

        runCatching {
            if (client.isPlaying) {
                client.pause()
                isPlaying = false
            } else {
                client.play()
                isPlaying = true
            }
        }
    }

    fun seekTo(targetMs: Long) {
        val clamped = if (durationMs > 0L) targetMs.coerceIn(0L, durationMs) else targetMs.coerceAtLeast(0L)
        positionMs = clamped
        val client = attachedClient ?: runCatching {
            castContext?.sessionManager?.currentCastSession?.remoteMediaClient
        }.getOrNull() ?: return

        runCatching {
            val options = MediaSeekOptions.Builder()
                .setPosition(clamped)
                .setResumeState(MediaSeekOptions.RESUME_STATE_UNCHANGED)
                .build()
            client.seek(options)
        }
    }

    fun seekRelative(deltaMs: Long) {
        seekTo(positionMs + deltaMs)
    }

    fun updateVolume(newVolume: Float) {
        val clamped = newVolume.coerceIn(0f, 1f)
        volume = clamped
        if (clamped > 0f && isMuted) isMuted = false
        runCatching {
            val session = castContext?.sessionManager?.currentCastSession
            if (session != null && session.isConnected) {
                if (session.isMute && clamped > 0f) session.isMute = false
                session.volume = clamped.toDouble()
            } else {
                router?.selectedRoute?.requestSetVolume((clamped * (router.selectedRoute.volumeMax.coerceAtLeast(1))).roundToInt())
            }
        }
    }

    fun toggleMute() {
        val targetMute = !isMuted
        isMuted = targetMute
        runCatching {
            val session = castContext?.sessionManager?.currentCastSession
            if (session != null && session.isConnected) {
                session.isMute = targetMute
            }
        }
    }

    fun updatePlaybackSpeed(rate: Float) {
        val clamped = rate.coerceIn(0.5f, 2.0f)
        playbackRate = clamped
        runCatching {
            attachedClient?.setPlaybackRate(clamped.toDouble())
        }
    }

    fun selectTrack(track: CastTrackOption?, type: Int) {
        val client = attachedClient ?: return
        val keptIds = activeTrackIds.filter { id ->
            availableTracks.firstOrNull { it.id == id }?.type != type
        }.toMutableList()
        if (track != null) {
            keptIds.add(track.id)
        }
        val updatedArray = keptIds.toLongArray()
        activeTrackIds = keptIds.toSet()
        runCatching {
            client.setActiveMediaTracks(updatedArray)
        }
    }

    fun stopCastingMedia() {
        runCatching {
            attachedClient?.stop()
        }
        isCastingMedia = false
        isPlaying = false
        isBuffering = false
    }

    fun disconnectSession() {
        pendingMedia = null
        runCatching {
            attachedClient?.stop()
        }
        attachClient(null)
        runCatching {
            castContext?.sessionManager?.endCurrentSession(true)
        }
        runCatching {
            router?.unselect(MediaRouter.UNSELECT_REASON_STOPPED)
        }
        connectionState = CastConnectionState.DISCONNECTED
        connectedDeviceName = ""
        connectedRouteId = null
        isCastingMedia = false
        isPlaying = false
        isBuffering = false
        statusMessage = ""
    }

    fun openSystemCastSettings() {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            Toast.makeText(context, "Cast settings unavailable", Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
internal fun rememberMomeCastState(): MomeCastState {
    val context = LocalContext.current
    val router = remember(context) { runCatching { MediaRouter.getInstance(context) }.getOrNull() }
    val castContext = remember(context) { runCatching { CastContext.getSharedInstance(context) }.getOrNull() }
    val selector = remember(castContext) {
        runCatching { castContext?.mergedSelector }.getOrNull()
            ?: MediaRouteSelector.Builder()
                .addControlCategory(MediaControlIntent.CATEGORY_REMOTE_PLAYBACK)
                .addControlCategory(MediaControlIntent.CATEGORY_LIVE_VIDEO)
                .build()
    }
    val state = remember(context, router, castContext, selector) {
        MomeCastState(context.applicationContext, router, castContext, selector)
    }

    DisposableEffect(state, router, castContext, selector) {
        val routerCallback = object : MediaRouter.Callback() {
            override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = state.refreshRoutes()
            override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = state.refreshRoutes()
            override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = state.refreshRoutes()
            override fun onRouteSelected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) = state.refreshRoutes()
            override fun onRouteUnselected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) = state.refreshRoutes()
        }

        val sessionListener = object : SessionManagerListener<CastSession> {
            override fun onSessionStarting(session: CastSession) = state.syncFromSession()
            override fun onSessionStarted(session: CastSession, sessionId: String) = state.syncFromSession()
            override fun onSessionStartFailed(session: CastSession, error: Int) {
                state.pendingMedia = null
                state.syncFromSession()
            }
            override fun onSessionEnding(session: CastSession) = state.syncFromSession()
            override fun onSessionEnded(session: CastSession, error: Int) = state.syncFromSession()
            override fun onSessionResuming(session: CastSession, sessionId: String) = state.syncFromSession()
            override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = state.syncFromSession()
            override fun onSessionResumeFailed(session: CastSession, error: Int) = state.syncFromSession()
            override fun onSessionSuspended(session: CastSession, reason: Int) = state.syncFromSession()
        }

        runCatching {
            router?.addCallback(
                selector,
                routerCallback,
                MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY or MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN,
            )
        }
        runCatching {
            castContext?.sessionManager?.addSessionManagerListener(sessionListener, CastSession::class.java)
        }
        state.refreshRoutes()

        onDispose {
            runCatching { router?.removeCallback(routerCallback) }
            runCatching { castContext?.sessionManager?.removeSessionManagerListener(sessionListener, CastSession::class.java) }
            state.attachClient(null)
        }
    }

    return state
}

private enum class CastSheetTab {
    CONTROLLER,
    DEVICES,
    CAPTIONS,
    AUDIO,
    SPEED,
}

/**
 * Full Google Cast UI Controller & Device Discovery Sheet.
 * Supports device scanning, route connection, media handoff, remote playback transport,
 * seekbar scrubbing, hardware volume control, subtitle/audio track switching, and playback speed.
 */
@Composable
internal fun MomeCastControllerSheet(
    castState: MomeCastState,
    currentMediaRequest: CastMediaRequest? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    onTransferToPhone: ((Long) -> Unit)? = null,
    onClose: () -> Unit,
    palette: SynopsisPalette? = null,
) {
    val hasValidLocalMedia = currentMediaRequest != null &&
        currentMediaRequest.url.isNotBlank() &&
        (currentMediaRequest.url.startsWith("http://", true) || currentMediaRequest.url.startsWith("https://", true))

    var activeTab by remember(castState.isConnected, castState.isCastingMedia) {
        mutableStateOf(if (castState.isConnected) CastSheetTab.CONTROLLER else CastSheetTab.DEVICES)
    }

    LaunchedEffect(Unit) {
        castState.refreshRoutes()
    }

    val sheetTitle = when (activeTab) {
        CastSheetTab.CONTROLLER -> "Cast Controller"
        CastSheetTab.DEVICES -> "Cast to device"
        CastSheetTab.CAPTIONS -> "Cast Captions"
        CastSheetTab.AUDIO -> "Cast Audio Track"
        CastSheetTab.SPEED -> "Cast Playback Speed"
    }

    val onBack: (() -> Unit)? = when (activeTab) {
        CastSheetTab.CAPTIONS, CastSheetTab.AUDIO, CastSheetTab.SPEED -> {
            { activeTab = CastSheetTab.CONTROLLER }
        }
        CastSheetTab.DEVICES -> if (castState.isConnected) {
            { activeTab = CastSheetTab.CONTROLLER }
        } else null
        CastSheetTab.CONTROLLER -> null
    }

    AppleGlassDialog(
        title = sheetTitle,
        palette = palette,
        onClose = onClose,
        onBack = onBack,
    ) {
        // Top Segmented Switcher when connected (Controller <-> Devices)
        if (castState.isConnected && (activeTab == CastSheetTab.CONTROLLER || activeTab == CastSheetTab.DEVICES)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(
                    CastSheetTab.CONTROLLER to "Remote Control",
                    CastSheetTab.DEVICES to "Devices (${castState.routes.size})",
                ).forEach { (tab, label) ->
                    val selected = activeTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                            .clickable { activeTab = tab }
                            .testTag("cast_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }

        when (activeTab) {
            CastSheetTab.DEVICES -> {
                CastDevicesListContent(
                    castState = castState,
                    currentMediaRequest = currentMediaRequest?.takeIf { hasValidLocalMedia },
                    onConnected = {
                        if (castState.isConnected) {
                            activeTab = CastSheetTab.CONTROLLER
                        }
                    },
                    onClose = onClose,
                )
            }
            CastSheetTab.CONTROLLER -> {
                CastRemoteControllerContent(
                    castState = castState,
                    currentMediaRequest = currentMediaRequest?.takeIf { hasValidLocalMedia },
                    onPrevious = onPrevious,
                    onNext = onNext,
                    onOpenDevices = { activeTab = CastSheetTab.DEVICES },
                    onOpenCaptions = { activeTab = CastSheetTab.CAPTIONS },
                    onOpenAudio = { activeTab = CastSheetTab.AUDIO },
                    onOpenSpeed = { activeTab = CastSheetTab.SPEED },
                    onTransferToPhone = {
                        val pos = castState.positionMs
                        castState.stopCastingMedia()
                        onTransferToPhone?.invoke(pos)
                        onClose()
                    },
                    onDisconnect = {
                        val pos = castState.positionMs
                        castState.disconnectSession()
                        if (pos > 0L) onTransferToPhone?.invoke(pos)
                        activeTab = CastSheetTab.DEVICES
                    },
                )
            }
            CastSheetTab.CAPTIONS -> {
                val textTracks = castState.availableTracks.filter { it.type == MediaTrack.TYPE_TEXT }
                val activeTextId = textTracks.firstOrNull { it.id in castState.activeTrackIds }?.id
                CastOptionRow(
                    label = "Off",
                    selected = activeTextId == null,
                    icon = R.drawable.settings_captions,
                ) {
                    castState.selectTrack(null, MediaTrack.TYPE_TEXT)
                    activeTab = CastSheetTab.CONTROLLER
                }
                if (textTracks.isEmpty()) {
                    Text(
                        text = "No subtitle tracks reported by the Cast stream.",
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 13.5.sp,
                    )
                } else {
                    textTracks.forEach { track ->
                        CastOptionRow(
                            label = if (track.language.isNotBlank() && !track.name.contains(track.language, true))
                                "${track.name} (${track.language})" else track.name,
                            selected = track.id == activeTextId,
                            icon = R.drawable.settings_captions,
                        ) {
                            castState.selectTrack(track, MediaTrack.TYPE_TEXT)
                            activeTab = CastSheetTab.CONTROLLER
                        }
                    }
                }
            }
            CastSheetTab.AUDIO -> {
                val audioTracks = castState.availableTracks.filter { it.type == MediaTrack.TYPE_AUDIO }
                val activeAudioId = audioTracks.firstOrNull { it.id in castState.activeTrackIds }?.id
                if (audioTracks.isEmpty()) {
                    Text(
                        text = "Default audio stream active on Cast receiver.",
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 13.5.sp,
                    )
                } else {
                    audioTracks.forEach { track ->
                        CastOptionRow(
                            label = if (track.language.isNotBlank() && !track.name.contains(track.language, true))
                                "${track.name} (${track.language})" else track.name,
                            selected = track.id == activeAudioId,
                            icon = R.drawable.watch_headphones,
                        ) {
                            castState.selectTrack(track, MediaTrack.TYPE_AUDIO)
                            activeTab = CastSheetTab.CONTROLLER
                        }
                    }
                }
            }
            CastSheetTab.SPEED -> {
                listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { rate ->
                    val label = if (rate % 1f == 0f) "${rate.toInt()}.0×" else "${rate}×"
                    CastOptionRow(
                        label = label,
                        selected = kotlin.math.abs(castState.playbackRate - rate) < 0.05f,
                        icon = R.drawable.flow_play,
                    ) {
                        castState.updatePlaybackSpeed(rate)
                        activeTab = CastSheetTab.CONTROLLER
                    }
                }
            }
        }
    }
}

@Composable
private fun CastDevicesListContent(
    castState: MomeCastState,
    currentMediaRequest: CastMediaRequest?,
    onConnected: () -> Unit,
    onClose: () -> Unit,
) {
    val pulseTransition = rememberInfiniteTransition(label = "cast_scan_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulseAlpha",
    )

    // Ready-to-cast media preview banner
    if (currentMediaRequest != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.07f))
                .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp, 36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MomeRaised),
                contentAlignment = Alignment.Center,
            ) {
                if (currentMediaRequest.artworkUrl.isNotBlank()) {
                    AsyncImage(
                        model = currentMediaRequest.artworkUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_cast),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = Color.White.copy(alpha = 0.7f),
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = "READY TO CAST",
                    color = Color(0xFF5AC8FA),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                )
                Text(
                    text = currentMediaRequest.title.ifBlank { "Current Stream" },
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (currentMediaRequest.startPositionMs > 0L) {
                    Text(
                        text = "Starts at ${watchTime(currentMediaRequest.startPositionMs)}",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 11.sp,
                    )
                }
            }
        }
    }

    // Scanning status header + refresh
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        if (castState.isConnected) Color(0xFF30D158)
                        else Color(0xFF0A84FF).copy(alpha = pulseAlpha)
                    ),
            )
            Text(
                text = when {
                    castState.isConnecting -> "Connecting to ${castState.connectedDeviceName}…"
                    castState.routes.isEmpty() -> "Searching for nearby Cast devices…"
                    else -> "Available Cast devices (${castState.routes.size})"
                },
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.08f))
                .clickable { castState.refreshRoutes() }
                .padding(horizontal = 10.dp, vertical = 5.dp)
                .testTag("cast_rescan_button"),
        ) {
            Text(
                text = "Rescan",
                color = Color.White,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }

    if (castState.routes.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.07f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.15f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_cast),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = Color.White.copy(alpha = 0.75f),
                )
            }
            Text(
                text = "No Chromecast or Google Cast receivers found yet",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Make sure your TV or Cast device is powered on and connected to the same Wi-Fi network.",
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center,
            )
        }
    } else {
        castState.routes.forEach { route ->
            val isRouteConnected = castState.connectedRouteId == route.id && castState.isConnected
            val isRouteConnecting = castState.connectedRouteId == route.id && castState.isConnecting
            val subtitle = when {
                isRouteConnected && castState.isCastingMedia -> "Casting · ${castState.mediaTitle.ifBlank { "Active stream" }}"
                isRouteConnected -> "Connected"
                isRouteConnecting -> "Connecting…"
                !route.description.isNullOrBlank() -> route.description.orEmpty()
                else -> "Google Cast receiver"
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 3.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (isRouteConnected) Color(0xFF0A84FF).copy(alpha = 0.18f)
                        else Color.White.copy(alpha = 0.05f)
                    )
                    .border(
                        0.6.dp,
                        if (isRouteConnected) Color(0xFF409CFF).copy(alpha = 0.45f)
                        else Color.White.copy(alpha = 0.10f),
                        RoundedCornerShape(16.dp),
                    )
                    .clickable {
                        castState.connectToRoute(route, currentMediaRequest)
                        onConnected()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("cast_route_${route.name}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (isRouteConnected) Color(0xFF0A84FF).copy(alpha = 0.32f)
                            else Color.White.copy(alpha = 0.10f)
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isRouteConnecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_cast),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = if (isRouteConnected) Color(0xFF70B8FF) else Color.White,
                        )
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = route.name + if (isRouteConnected) " (Connected)" else "",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = if (isRouteConnected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        color = if (isRouteConnected) Color(0xFF82C4FF) else Color.White.copy(alpha = 0.62f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isRouteConnected) {
                    TextButton(
                        onClick = { castState.disconnectSession() },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text("Disconnect", color = Color(0xFFFF6961), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = Color.White.copy(alpha = 0.4f),
                    )
                }
            }
        }
    }

    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        color = Color.White.copy(alpha = 0.08f),
        thickness = 0.5.dp,
    )

    CastOptionRow(
        label = "System Cast / Wireless Display",
        selected = false,
        icon = R.drawable.ic_cast,
    ) {
        onClose()
        castState.openSystemCastSettings()
    }
}

@Composable
private fun CastRemoteControllerContent(
    castState: MomeCastState,
    currentMediaRequest: CastMediaRequest?,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    onOpenDevices: () -> Unit,
    onOpenCaptions: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenSpeed: () -> Unit,
    onTransferToPhone: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val activeTitle = castState.mediaTitle.ifBlank { currentMediaRequest?.title.orEmpty() }.ifBlank { "Ready to Cast" }
    val activeSubtitle = castState.mediaSubtitle.ifBlank { currentMediaRequest?.subtitle.orEmpty() }
    val activeArtwork = castState.artworkUrl.ifBlank { currentMediaRequest?.artworkUrl.orEmpty() }
    val needsMediaLoad = currentMediaRequest != null &&
        (!castState.isCastingMedia || (currentMediaRequest.url.isNotBlank() && currentMediaRequest.url != castState.currentSourceUrl))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Connected Receiver Header Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFF0A84FF).copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.06f),
                        )
                    )
                )
                .border(0.6.dp, Color(0xFF409CFF).copy(alpha = 0.38f), RoundedCornerShape(18.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MomeRaised)
                    .border(0.5.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (activeArtwork.isNotBlank()) {
                    AsyncImage(
                        model = activeArtwork,
                        contentDescription = activeTitle,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_cast),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = Color(0xFF70B8FF),
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.5.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF30D158)),
                    )
                    Text(
                        text = "CASTING TO ${castState.connectedDeviceName.uppercase()}",
                        color = Color(0xFF70B8FF),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = activeTitle,
                    color = Color.White,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (activeSubtitle.isNotBlank()) {
                    Text(
                        text = activeSubtitle,
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Prompt to cast current video if not yet loaded onto the receiver
        if (needsMediaLoad && currentMediaRequest != null) {
            Button(
                onClick = { castState.castMedia(currentMediaRequest) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("cast_now_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0A84FF),
                    contentColor = Color.White,
                ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_cast),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Cast \"${currentMediaRequest.title.take(24)}\" Now",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Remote Seek Bar & Timestamps
        var scrubPreviewMs by remember { mutableStateOf<Long?>(null) }
        val displayPosition = scrubPreviewMs ?: castState.positionMs
        val duration = castState.durationMs.coerceAtLeast(0L)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(0.5.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MomeSeekBar(
                position = displayPosition,
                duration = duration,
                buffered = duration,
                seekable = castState.isCastingMedia && duration > 0L,
                barHeight = 4.dp,
                isLoading = castState.isBuffering,
                onScrubStart = { scrubPreviewMs = it },
                onScrubMove = { scrubPreviewMs = it },
                onScrubStop = { target, cancelled ->
                    scrubPreviewMs = null
                    if (!cancelled) castState.seekTo(target)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .testTag("cast_seek_bar"),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = watchTime(displayPosition),
                    color = Color.White.copy(alpha = 0.82f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = when {
                        castState.isBuffering -> "Buffering…"
                        castState.isPlaying -> "Playing on TV"
                        castState.isCastingMedia -> "Paused"
                        else -> "Idle"
                    },
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 11.5.sp,
                )
                Text(
                    text = if (duration > 0L) watchTime(duration) else "--:--",
                    color = Color.White.copy(alpha = 0.82f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Primary Remote Transport Controls Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CastTransportButton(
                    icon = R.drawable.flow_previous,
                    label = "Previous episode",
                    size = 42,
                    enabled = onPrevious != null,
                    onClick = { onPrevious?.invoke() },
                )
                CastPillButton(
                    text = "−10s",
                    label = "Rewind 10 seconds",
                    enabled = castState.isCastingMedia,
                    onClick = { castState.seekRelative(-10_000L) },
                )
                // Center Play / Pause / Buffering Button
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(
                            enabled = castState.isCastingMedia || currentMediaRequest != null,
                            role = Role.Button,
                        ) {
                            if (!castState.isCastingMedia && currentMediaRequest != null) {
                                castState.castMedia(currentMediaRequest)
                            } else {
                                castState.togglePlayPause()
                            }
                        }
                        .semantics { contentDescription = if (castState.isPlaying) "Pause Cast" else "Play Cast" }
                        .testTag("cast_play_pause_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    if (castState.isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = Color.Black,
                            strokeWidth = 2.5.dp,
                        )
                    } else {
                        Icon(
                            painter = painterResource(if (castState.isPlaying) R.drawable.flow_pause else R.drawable.flow_play),
                            contentDescription = null,
                            modifier = Modifier.size(26.dp),
                            tint = Color.Black,
                        )
                    }
                }
                CastPillButton(
                    text = "+10s",
                    label = "Forward 10 seconds",
                    enabled = castState.isCastingMedia,
                    onClick = { castState.seekRelative(10_000L) },
                )
                CastTransportButton(
                    icon = R.drawable.flow_next,
                    label = "Next episode",
                    size = 42,
                    enabled = onNext != null,
                    onClick = { onNext?.invoke() },
                )
            }
        }

        // Receiver Volume & Mute Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(0.5.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconButton(
                onClick = { castState.toggleMute() },
                modifier = Modifier
                    .size(40.dp)
                    .testTag("cast_mute_button"),
            ) {
                Icon(
                    painter = painterResource(
                        if (castState.isMuted || castState.volume == 0f) R.drawable.volume_off
                        else R.drawable.volume_up
                    ),
                    contentDescription = if (castState.isMuted) "Unmute Cast device" else "Mute Cast device",
                    modifier = Modifier.size(20.dp),
                    tint = if (castState.isMuted) Color(0xFFFF6961) else Color.White,
                )
            }
            Slider(
                value = if (castState.isMuted) 0f else castState.volume,
                onValueChange = { castState.updateVolume(it) },
                valueRange = 0f..1f,
                modifier = Modifier
                    .weight(1f)
                    .testTag("cast_volume_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                ),
            )
            Text(
                text = if (castState.isMuted) "Muted" else "${(castState.volume * 100).roundToInt()}%",
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.widthIn(min = 40.dp),
                textAlign = TextAlign.End,
            )
        }

        // Quick Track & Speed Chips Row
        val speedText = if (castState.playbackRate % 1f == 0f) "${castState.playbackRate.toInt()}.0×" else "${castState.playbackRate}×"
        val activeCaption = castState.availableTracks.firstOrNull {
            it.type == MediaTrack.TYPE_TEXT && it.id in castState.activeTrackIds
        }?.name ?: "Off"
        val activeAudio = castState.availableTracks.firstOrNull {
            it.type == MediaTrack.TYPE_AUDIO && it.id in castState.activeTrackIds
        }?.name ?: "Default"

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CastSettingChip(
                icon = R.drawable.settings_captions,
                label = "Captions · $activeCaption",
                onClick = onOpenCaptions,
            )
            CastSettingChip(
                icon = R.drawable.watch_headphones,
                label = "Audio · $activeAudio",
                onClick = onOpenAudio,
            )
            CastSettingChip(
                icon = R.drawable.flow_play,
                label = "Speed · $speedText",
                onClick = onOpenSpeed,
            )
            CastSettingChip(
                icon = R.drawable.ic_cast,
                label = "Switch Device",
                onClick = onOpenDevices,
            )
        }

        // Transfer to Phone & Disconnect Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (castState.isCastingMedia) {
                OutlinedButton(
                    onClick = onTransferToPhone,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("cast_play_on_phone_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(0.6.dp, Color.White.copy(alpha = 0.24f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                ) {
                    Text("Play on Phone", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Button(
                onClick = onDisconnect,
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .testTag("cast_disconnect_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFF453A).copy(alpha = 0.22f),
                    contentColor = Color(0xFFFF6961),
                ),
            ) {
                Text("Disconnect Cast", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/**
 * In-player stage overlay rendered in place of local video when actively casting to a connected TV/device.
 */
@Composable
internal fun WatchCastStageOverlay(
    castState: MomeCastState,
    title: String,
    subtitle: String,
    artworkUrl: String,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    onOpenController: () -> Unit,
    onPlayOnPhone: (Long) -> Unit,
    onClosePlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var scrubPreviewMs by remember { mutableStateOf<Long?>(null) }
    val displayPos = scrubPreviewMs ?: castState.positionMs
    val duration = castState.durationMs.coerceAtLeast(0L)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("watch_cast_stage_overlay"),
    ) {
        if (artworkUrl.isNotBlank()) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(26.dp)
                    .graphicsLayer { alpha = 0.35f },
                contentScale = ContentScale.Crop,
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.65f),
                            Color.Black.copy(alpha = 0.45f),
                            Color.Black.copy(alpha = 0.85f),
                        )
                    )
                )
        )

        // Top Bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            WatchIcon(R.drawable.expand_more, "Close player", 36, click = onClosePlayer)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF0A84FF).copy(alpha = 0.25f))
                    .border(0.6.dp, Color(0xFF409CFF).copy(alpha = 0.5f), RoundedCornerShape(50))
                    .clickable(onClick = onOpenController)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_cast),
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = Color(0xFF70B8FF),
                )
                Text(
                    text = "Casting to ${castState.connectedDeviceName}",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            WatchIcon(R.drawable.ic_settings_nav, "Cast settings", 36, click = onOpenController)
        }

        // Center Transport & Info
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CastTransportButton(
                    icon = R.drawable.flow_previous,
                    label = "Previous",
                    size = 40,
                    enabled = onPrevious != null,
                    onClick = { onPrevious?.invoke() },
                )
                CastPillButton(
                    text = "−10s",
                    label = "Back 10 seconds",
                    enabled = true,
                    onClick = { castState.seekRelative(-10_000L) },
                )
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable { castState.togglePlayPause() }
                        .semantics { contentDescription = if (castState.isPlaying) "Pause" else "Play" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (castState.isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = Color.Black,
                            strokeWidth = 2.2.dp,
                        )
                    } else {
                        Icon(
                            painter = painterResource(if (castState.isPlaying) R.drawable.flow_pause else R.drawable.flow_play),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint = Color.Black,
                        )
                    }
                }
                CastPillButton(
                    text = "+10s",
                    label = "Forward 10 seconds",
                    enabled = true,
                    onClick = { castState.seekRelative(10_000L) },
                )
                CastTransportButton(
                    icon = R.drawable.flow_next,
                    label = "Next",
                    size = 40,
                    enabled = onNext != null,
                    onClick = { onNext?.invoke() },
                )
            }
        }

        // Bottom Seek Bar & Quick Actions
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val durText = if (duration > 0L) watchTime(duration) else "--:--"
                Text(
                    text = "${watchTime(displayPos)} / $durText",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable {
                                val pos = castState.positionMs
                                castState.stopCastingMedia()
                                onPlayOnPhone(pos)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text("Play on Phone", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable(onClick = onOpenController)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text("Remote & Volume", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            MomeSeekBar(
                position = displayPos,
                duration = duration,
                buffered = duration,
                seekable = duration > 0L,
                barHeight = 3.dp,
                drawAtBottom = true,
                isLoading = castState.isBuffering,
                onScrubStart = { scrubPreviewMs = it },
                onScrubMove = { scrubPreviewMs = it },
                onScrubStop = { target, cancelled ->
                    scrubPreviewMs = null
                    if (!cancelled) castState.seekTo(target)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp),
            )
        }
    }
}

/**
 * Floating persistent Mini Cast Controller bar shown above the bottom navigation bar
 * when connected to a Cast receiver.
 */
@Composable
internal fun MomeMiniCastBar(
    castState: MomeCastState,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = castState.isConnected,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = modifier,
    ) {
        val shape = RoundedCornerShape(20.dp)
        val progressFraction = if (castState.durationMs > 0L) {
            (castState.positionMs.toFloat() / castState.durationMs).coerceIn(0f, 1f)
        } else 0f

        Box(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp)
                .shadow(16.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(shape)
                .background(Color(0xFF14161B).copy(alpha = 0.94f))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFF0A84FF).copy(alpha = 0.20f),
                            Color.Transparent,
                        )
                    )
                )
                .border(0.6.dp, Color(0xFF409CFF).copy(alpha = 0.38f), shape)
                .clickable(onClick = onExpand)
                .testTag("mome_mini_cast_bar"),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0A84FF).copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (castState.artworkUrl.isNotBlank()) {
                            AsyncImage(
                                model = castState.artworkUrl,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_cast),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = Color(0xFF70B8FF),
                            )
                        }
                    }

                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (castState.isCastingMedia && castState.mediaTitle.isNotBlank()) {
                                castState.mediaTitle
                            } else {
                                "Connected to ${castState.connectedDeviceName}"
                            },
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (castState.isCastingMedia) {
                                "Casting to ${castState.connectedDeviceName} · ${watchTime(castState.positionMs)}"
                            } else {
                                "Tap to open Cast remote controller"
                            },
                            color = Color(0xFF82C4FF),
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (castState.isCastingMedia) {
                        IconButton(
                            onClick = { castState.togglePlayPause() },
                            modifier = Modifier.size(38.dp),
                        ) {
                            if (castState.isBuffering) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    painter = painterResource(
                                        if (castState.isPlaying) R.drawable.flow_pause else R.drawable.flow_play
                                    ),
                                    contentDescription = if (castState.isPlaying) "Pause Cast" else "Play Cast",
                                    modifier = Modifier.size(20.dp),
                                    tint = Color.White,
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { castState.disconnectSession() },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.provider_close),
                            contentDescription = "Disconnect Cast",
                            modifier = Modifier.size(14.dp),
                            tint = Color.White.copy(alpha = 0.7f),
                        )
                    }
                }

                if (castState.isCastingMedia && castState.durationMs > 0L) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(Color.White.copy(alpha = 0.14f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progressFraction)
                                .background(Color(0xFF0A84FF)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CastTransportButton(
    icon: Int,
    label: String,
    size: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (enabled) 0.10f else 0.04f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size((size * 0.45f).dp),
            tint = Color.White.copy(alpha = if (enabled) 0.92f else 0.30f),
        )
    }
}

@Composable
private fun CastPillButton(
    text: String,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = if (enabled) 0.12f else 0.05f))
            .border(0.5.dp, Color.White.copy(alpha = if (enabled) 0.18f else 0.06f), RoundedCornerShape(50))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 13.dp)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color.White.copy(alpha = if (enabled) 0.95f else 0.35f),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun CastSettingChip(
    icon: Int,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = Color.White.copy(alpha = 0.85f),
        )
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun CastOptionRow(
    label: String,
    selected: Boolean,
    icon: Int,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "castOptionScale",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(14.dp))
            .background(
                when {
                    selected -> Color.White.copy(alpha = 0.14f)
                    isPressed -> Color.White.copy(alpha = 0.08f)
                    else -> Color.Transparent
                }
            )
            .clickable(interactionSource = interactionSource, indication = ripple(bounded = true), onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = if (selected) Color.White else Color.White.copy(alpha = 0.78f),
        )
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            color = if (selected) Color.White else Color.White.copy(alpha = 0.90f),
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.ic_check_simple),
                contentDescription = "Selected",
                modifier = Modifier.size(18.dp),
                tint = Color.White,
            )
        }
    }
}
