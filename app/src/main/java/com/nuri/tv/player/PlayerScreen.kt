package com.nuri.tv.player

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.nuri.tv.data.Channel
import com.nuri.tv.data.EpgMatch
import com.nuri.tv.data.EpgProgram
import com.nuri.tv.data.QualityLogic
import com.nuri.tv.ui.LiveBadge
import com.nuri.tv.ui.LocalIsPhone
import com.nuri.tv.ui.NuriColors
import com.nuri.tv.ui.NuriProgressBar
import com.nuri.tv.ui.Strings
import com.nuri.tv.ui.TvButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

data class PlayRequest(
    val title: String,
    val streamUrl: String,
    val channel: Channel? = null,
    val isLive: Boolean = true,
    val resumePositionMs: Long = 0,
    val continueKey: String? = null,
    val poster: String = ""
)

fun buildPlayer(context: android.content.Context, bufferSeconds: Int): ExoPlayer {
    val bufferMs = (bufferSeconds.coerceIn(3, 120)) * 1000
    val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            /* minBufferMs = */ bufferMs,
            /* maxBufferMs = */ (bufferMs * 3).coerceAtMost(180_000),
            /* bufferForPlaybackMs = */ 1_500,
            /* bufferForPlaybackAfterRebufferMs = */ 3_000
        )
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()
    return ExoPlayer.Builder(context)
        .setLoadControl(loadControl)
        .build()
}

/**
 * Single playback engine shared by the fullscreen player and the mini
 * browse-while-watching window, so there is never more than one stream.
 */
class PlaybackController(context: android.content.Context, bufferSeconds: Int) {
    var current by mutableStateOf<PlayRequest?>(null)
        private set
    var previous by mutableStateOf<PlayRequest?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var tracks by mutableStateOf<Tracks?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var qualityText by mutableStateOf("")
        private set

    var onChannelChanged: ((Channel) -> Unit)? = null

    val player: ExoPlayer = buildPlayer(context, bufferSeconds).apply {
        playWhenReady = true
        addListener(object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) {
                error = e.errorCodeName
            }

            override fun onTracksChanged(t: Tracks) {
                tracks = t
                qualityText = qualityFromTracks(t)
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                this@PlaybackController.isPlaying = playing
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0 &&
                    !qualityText.contains("×")
                ) {
                    qualityText = "${videoSize.width}×${videoSize.height}"
                }
            }
        })
    }

    private fun qualityFromTracks(t: Tracks): String {
        val video = t.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO } ?: return qualityText
        for (i in 0 until video.length) {
            if (video.isTrackSelected(i)) {
                val f = video.getTrackFormat(i)
                val parts = mutableListOf<String>()
                if (f.width > 0 && f.height > 0) parts += "${f.width}×${f.height}"
                if (f.bitrate > 0) {
                    parts += String.format(Locale.US, "%.1f Mbps", f.bitrate / 1_000_000.0)
                }
                if (parts.isNotEmpty()) return parts.joinToString(" · ")
            }
        }
        return qualityText
    }

    fun play(req: PlayRequest, keepPrevious: Boolean = true) {
        val cur = current
        if (keepPrevious && cur != null && req.streamUrl != cur.streamUrl) previous = cur
        current = req
        error = null
        qualityText = ""
        player.setMediaItem(MediaItem.fromUri(req.streamUrl))
        player.prepare()
        if (req.resumePositionMs > 0) player.seekTo(req.resumePositionMs)
        player.play()
        req.channel?.let { onChannelChanged?.invoke(it) }
    }

    fun zap(channelList: List<Channel>, delta: Int) {
        val ch = current?.channel ?: return
        if (channelList.isEmpty()) return
        val idx = channelList.indexOfFirst { it.id == ch.id }
        if (idx < 0) return
        val next = channelList[(idx + delta + channelList.size) % channelList.size]
        play(PlayRequest(next.name, next.streamUrl, next, isLive = true))
    }

    fun playPrevious() {
        val prev = previous ?: return
        previous = current
        play(prev, keepPrevious = false)
    }

    fun togglePlayPause() {
        if (player.isPlaying) player.pause() else player.play()
    }

    fun stop() {
        player.stop()
        player.clearMediaItems()
        current = null
        previous = null
        error = null
        qualityText = ""
    }

    fun release() = player.release()
}

/**
 * Fullscreen player.
 * Remote model: OSD hidden -> Up/Down zap, OK opens controls, Back browses
 * while watching. OSD visible -> arrows move between buttons, Back closes
 * the OSD first. Track/guide panels take focus and Back closes them.
 */
@Composable
fun PlayerScreen(
    controller: PlaybackController,
    channelList: List<Channel>,
    strings: Strings,
    epgGrouped: Map<String, List<EpgProgram>>,
    isFavorite: (Channel) -> Boolean,
    onToggleFavorite: (Channel) -> Unit,
    guideLoader: suspend (Channel) -> List<EpgProgram>,
    onBrowse: () -> Unit,
    onStop: () -> Unit
) {
    val current = controller.current ?: return
    var showOverlay by remember { mutableStateOf(true) }
    var showTracks by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }

    val channel = current.channel
    val (nowProgram, nextProgram) = remember(epgGrouped, channel?.id, current.streamUrl) {
        if (channel == null) null to null
        else EpgMatch.nowNextFor(epgGrouped, channel)
    }
    val higherQuality = remember(channel?.id, channelList) {
        channel?.let { QualityLogic.higherQualityVariant(it, channelList) }
    }

    // Auto-hide only while nobody is interacting with the OSD.
    LaunchedEffect(showOverlay, current.streamUrl, interactionTick) {
        if (showOverlay && !showTracks && !showGuide) {
            delay(8_000)
            showOverlay = false
        }
    }

    BackHandler {
        when {
            showTracks -> showTracks = false
            showGuide -> showGuide = false
            showOverlay -> showOverlay = false
            else -> onBrowse()
        }
    }

    val rootFocus = remember { FocusRequester() }
    val osdFocus = remember { FocusRequester() }
    LaunchedEffect(showOverlay, showTracks, showGuide) {
        runCatching {
            if (showOverlay && !showTracks && !showGuide) osdFocus.requestFocus()
            else if (!showOverlay) rootFocus.requestFocus()
        }
    }
    LaunchedEffect(Unit) { runCatching { osdFocus.requestFocus() } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .pointerInput(current.streamUrl) {
                detectTapGestures(
                    onTap = { showOverlay = !showOverlay; interactionTick++ },
                    onDoubleTap = { offset ->
                        if (!current.isLive) {
                            if (offset.x > size.width / 2) controller.player.seekForward()
                            else controller.player.seekBack()
                        }
                        showOverlay = true; interactionTick++
                    }
                )
            }
            .onKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onKeyEvent false
                // When a panel/OSD is open, arrows and OK belong to focus.
                if (showOverlay || showTracks || showGuide) {
                    return@onKeyEvent when (ev.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                            controller.togglePlayPause(); true
                        }
                        else -> false
                    }
                }
                when (ev.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                        if (current.isLive) { controller.zap(channelList, 1); true } else false
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        if (current.isLive) { controller.zap(channelList, -1); true } else false
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        showOverlay = true; interactionTick++; true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (current.isLive && controller.previous != null) {
                            controller.playPrevious(); true
                        } else if (!current.isLive) {
                            controller.player.seekBack(); true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (!current.isLive) { controller.player.seekForward(); true } else false
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        controller.togglePlayPause(); true
                    }
                    KeyEvent.KEYCODE_MEDIA_REWIND -> { controller.player.seekBack(); true }
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        controller.player.seekForward(); true
                    }
                    else -> false
                }
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = controller.player
                    useController = false
                    keepScreenOn = true
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (controller.error != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xE6141416))
                    .border(1.dp, NuriColors.Border, RoundedCornerShape(16.dp))
                    .padding(horizontal = 28.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(strings.playbackError, color = NuriColors.Error, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(strings.streamBlocked, color = NuriColors.TextPrimary, fontSize = 14.sp)
                Text(controller.error ?: "", color = NuriColors.TextSecondary, fontSize = 12.sp)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 14.dp)
                ) {
                    TvButton(strings.play) { controller.play(current, keepPrevious = false) }
                    TvButton(strings.close) { onStop() }
                }
            }
        }

        if (!showOverlay && controller.error == null) {
            Text(
                strings.playerHint,
                color = Color(0xCCFFFFFF),
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 28.dp, vertical = 18.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0x66000000))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }

        if (showOverlay && controller.error == null) {
            val osdAlpha = remember(current.streamUrl) { Animatable(0f) }
            val osdRise = remember(current.streamUrl) { Animatable(18f) }
            LaunchedEffect(current.streamUrl) { osdAlpha.animateTo(1f, tween(240)) }
            LaunchedEffect(current.streamUrl) { osdRise.animateTo(0f, tween(300)) }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .alpha(osdAlpha.value)
                    .offset { IntOffset(0, osdRise.value.toInt()) }
                    .background(NuriColors.ScrimGradient)
                    .padding(horizontal = if (LocalIsPhone.current) 16.dp else 32.dp, vertical = 18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (current.isLive) {
                        LiveBadge()
                        Spacer(Modifier.width(10.dp))
                    }
                    val quality = listOf(
                        controller.qualityText,
                        channel?.let { QualityLogic.qualityLabel(it.name) } ?: ""
                    ).filter { it.isNotBlank() }.distinct().joinToString(" · ")
                    if (quality.isNotBlank()) {
                        Text(
                            "${strings.quality}: $quality",
                            color = NuriColors.TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(Modifier.height(7.dp))
                Text(
                    current.title,
                    color = NuriColors.TextPrimary,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (current.isLive) {
                    Spacer(Modifier.height(5.dp))
                    if (nowProgram != null) {
                        Text(
                            "${strings.now}: ${nowProgram.title}" +
                                (nextProgram?.let { "   ·   ${strings.next}: ${it.title}" } ?: ""),
                            color = NuriColors.Yellow,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val span = nowProgram.endMs - nowProgram.startMs
                        if (span > 0) {
                            val progress = ((System.currentTimeMillis() - nowProgram.startMs)
                                .toFloat() / span.toFloat()).coerceIn(0f, 1f)
                            Spacer(Modifier.height(8.dp))
                            NuriProgressBar(progress, height = 4.dp)
                        }
                    } else {
                        Text(
                            strings.noEpg,
                            color = NuriColors.TextMuted,
                            fontSize = 13.sp
                        )
                    }
                }
                if (!current.isLive) {
                    var positionMs by remember(current.streamUrl) {
                        mutableStateOf(controller.player.currentPosition)
                    }
                    var scrubbing by remember(current.streamUrl) { mutableStateOf<Float?>(null) }
                    LaunchedEffect(current.streamUrl) {
                        while (true) {
                            if (scrubbing == null) {
                                positionMs = controller.player.currentPosition
                            }
                            delay(500)
                        }
                    }
                    val durationMs = controller.player.duration.coerceAtLeast(1)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                    ) {
                        Text(
                            formatTime(positionMs),
                            color = NuriColors.TextSecondary, fontSize = 12.sp
                        )
                        Slider(
                            value = (scrubbing ?: (positionMs.toFloat() / durationMs))
                                .coerceIn(0f, 1f),
                            onValueChange = { scrubbing = it; interactionTick++ },
                            onValueChangeFinished = {
                                scrubbing?.let {
                                    controller.player.seekTo((it * durationMs).toLong())
                                }
                                scrubbing = null
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = NuriColors.Yellow,
                                activeTrackColor = NuriColors.Yellow,
                                inactiveTrackColor = Color(0xFF3A382E)
                            ),
                            modifier = Modifier.weight(1f).padding(horizontal = 10.dp)
                        )
                        Text(
                            formatTime(durationMs),
                            color = NuriColors.TextSecondary, fontSize = 12.sp
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    modifier = Modifier
                        .padding(top = 14.dp)
                        .horizontalScroll(rememberScrollState())
                        .onFocusChanged { if (it.hasFocus) interactionTick++ }
                ) {
                    var firstButton = true
                    fun firstModifier(): Modifier =
                        if (firstButton) {
                            firstButton = false
                            Modifier.focusRequester(osdFocus)
                        } else Modifier

                    if (controller.previous != null) {
                        TvButton("↩ ${strings.previousChannel}", modifier = firstModifier()) {
                            controller.playPrevious(); interactionTick++
                        }
                    }
                    if (current.isLive) {
                        TvButton("▲", modifier = firstModifier()) {
                            controller.zap(channelList, 1); interactionTick++
                        }
                        TvButton("▼", modifier = firstModifier()) {
                            controller.zap(channelList, -1); interactionTick++
                        }
                    }
                    if (channel != null) {
                        TvButton(strings.guide, modifier = firstModifier()) {
                            showGuide = true
                        }
                        val fav = isFavorite(channel)
                        TvButton(
                            if (fav) "★ ${strings.removeFavorite}" else "☆ ${strings.addFavorite}",
                            modifier = firstModifier()
                        ) {
                            onToggleFavorite(channel); interactionTick++
                        }
                    }
                    if (higherQuality != null) {
                        TvButton(
                            "${strings.higherQuality}: ${QualityLogic.qualityLabel(higherQuality.name)}",
                            modifier = firstModifier()
                        ) {
                            controller.play(
                                PlayRequest(
                                    higherQuality.name, higherQuality.streamUrl,
                                    higherQuality, isLive = true
                                )
                            )
                            interactionTick++
                        }
                    }
                    TvButton(strings.audio, modifier = firstModifier()) { showTracks = true }
                    TvButton(strings.subtitles, modifier = firstModifier()) { showTracks = true }
                    TvButton(
                        if (controller.isPlaying) "⏸ ${strings.pause}" else "▶ ${strings.play}",
                        modifier = firstModifier()
                    ) {
                        controller.togglePlayPause(); interactionTick++
                    }
                    TvButton(strings.browseWhileWatching, modifier = firstModifier()) { onBrowse() }
                    TvButton(strings.close, modifier = firstModifier()) { onStop() }
                }
            }
        }

        if (showGuide && channel != null) {
            GuidePanel(
                channel = channel,
                strings = strings,
                guideLoader = guideLoader,
                onClose = { showGuide = false }
            )
        }

        if (showTracks) {
            TrackPicker(
                tracks = controller.tracks,
                strings = strings,
                onSelectAudio = { group, index ->
                    controller.player.trackSelectionParameters =
                        controller.player.trackSelectionParameters
                            .buildUpon()
                            .setOverrideForType(TrackSelectionOverride(group, index))
                            .build()
                },
                onSelectSubtitle = { group, index ->
                    val builder = controller.player.trackSelectionParameters.buildUpon()
                    if (group == null) {
                        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    } else {
                        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(TrackSelectionOverride(group, index))
                    }
                    controller.player.trackSelectionParameters = builder.build()
                },
                onClose = { showTracks = false }
            )
        }
    }
}

@Composable
private fun GuidePanel(
    channel: Channel,
    strings: Strings,
    guideLoader: suspend (Channel) -> List<EpgProgram>,
    onClose: () -> Unit
) {
    var programs by remember(channel.id) { mutableStateOf<List<EpgProgram>>(emptyList()) }
    var loading by remember(channel.id) { mutableStateOf(true) }
    LaunchedEffect(channel.id) {
        programs = guideLoader(channel)
        loading = false
    }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { closeFocus.requestFocus() } }
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(if (LocalIsPhone.current) 0.88f else 0.42f)
            .background(Color(0xF20B0B0C))
            .border(1.dp, NuriColors.BorderSoft)
            .padding(horizontal = 22.dp, vertical = 20.dp)
    ) {
        Text(channel.name, color = NuriColors.TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text(strings.guide, color = NuriColors.Yellow, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        if (loading) {
            Text(strings.loading, color = NuriColors.TextSecondary, fontSize = 13.5.sp)
        } else if (programs.isEmpty()) {
            Text(strings.noEpg, color = NuriColors.TextSecondary, fontSize = 13.5.sp)
        }
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(programs, key = { it.startMs }) { p ->
                val isNow = p.isNow()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isNow) NuriColors.SurfaceSelected else NuriColors.Surface)
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Text(
                        "${timeFmt.format(Date(p.startMs))} - ${timeFmt.format(Date(p.endMs))}",
                        color = if (isNow) NuriColors.Yellow else NuriColors.TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        (if (isNow) "● " else "") + p.title,
                        color = NuriColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = if (isNow) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        TvButton(strings.close, modifier = Modifier.focusRequester(closeFocus)) { onClose() }
    }
}

/** Mini window while browsing: same single stream, tap/OK returns fullscreen. */
@Composable
fun MiniPlayer(
    controller: PlaybackController,
    strings: Strings,
    onExpand: () -> Unit,
    onStop: () -> Unit
) {
    val current = controller.current ?: return
    Column(
        modifier = Modifier
            .width(if (LocalIsPhone.current) 224.dp else 292.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xF2141416))
            .border(1.dp, NuriColors.YellowDim, RoundedCornerShape(14.dp))
            .padding(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black)
                .clickable { onExpand() }
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = controller.player
                        useController = false
                        keepScreenOn = true
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            "${strings.nowPlaying}: ${current.title}",
            color = NuriColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(7.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TvButton(strings.backToPlayer) { onExpand() }
            TvButton(strings.stopPlayback) { onStop() }
        }
    }
}

@Composable
private fun TrackPicker(
    tracks: Tracks?,
    strings: Strings,
    onSelectAudio: (androidx.media3.common.TrackGroup, Int) -> Unit,
    onSelectSubtitle: (androidx.media3.common.TrackGroup?, Int) -> Unit,
    onClose: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    var first = true
    fun firstModifier(): Modifier =
        if (first) {
            first = false
            Modifier.focusRequester(firstFocus)
        } else Modifier

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xF2161410), Color(0xF2070708))
                )
            )
            .padding(horizontal = 36.dp, vertical = 28.dp)
    ) {
        Text(strings.audio, color = NuriColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        val audioGroups = tracks?.groups?.filter { it.type == C.TRACK_TYPE_AUDIO } ?: emptyList()
        if (audioGroups.isEmpty()) {
            Text("-", color = NuriColors.TextSecondary, fontSize = 13.5.sp)
        }
        audioGroups.forEach { group ->
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                val label = listOfNotNull(
                    format.language, format.label,
                    if (format.channelCount > 0) "${format.channelCount}ch" else null
                ).joinToString(" · ").ifBlank { "Audio ${i + 1}" }
                TvButton(
                    text = (if (group.isTrackSelected(i)) "✓ " else "") + label,
                    modifier = firstModifier().padding(top = 7.dp)
                ) { onSelectAudio(group.mediaTrackGroup, i) }
            }
        }
        Text(
            strings.subtitles,
            color = NuriColors.TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 20.dp)
        )
        TvButton(strings.off, modifier = firstModifier().padding(top = 7.dp)) {
            onSelectSubtitle(null, 0)
        }
        val textGroups = tracks?.groups?.filter { it.type == C.TRACK_TYPE_TEXT } ?: emptyList()
        textGroups.forEach { group ->
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                val label = listOfNotNull(format.language, format.label)
                    .joinToString(" · ").ifBlank { "Subtitle ${i + 1}" }
                TvButton(
                    text = (if (group.isTrackSelected(i)) "✓ " else "") + label,
                    modifier = firstModifier().padding(top = 7.dp)
                ) { onSelectSubtitle(group.mediaTrackGroup, i) }
            }
        }
        TvButton(strings.close, modifier = firstModifier().padding(top = 20.dp)) { onClose() }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val sec = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
