package com.nuri.tv.player

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.nuri.tv.data.Channel
import com.nuri.tv.ui.NuriColors
import com.nuri.tv.ui.Strings
import com.nuri.tv.ui.TvButton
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

@Composable
fun PlayerScreen(
    request: PlayRequest,
    channelList: List<Channel>,
    bufferSeconds: Int,
    strings: Strings,
    nowPlaying: String = "",
    onChannelChanged: (Channel) -> Unit,
    onProgress: (positionMs: Long, durationMs: Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var current by remember(request.streamUrl) { mutableStateOf(request) }
    var previous by remember { mutableStateOf<PlayRequest?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var showOverlay by remember { mutableStateOf(true) }
    var showTracks by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf<Tracks?>(null) }

    val player = remember {
        buildPlayer(context, bufferSeconds).apply {
            playWhenReady = true
            addListener(object : Player.Listener {
                override fun onPlayerError(e: PlaybackException) {
                    error = e.errorCodeName
                }
                override fun onTracksChanged(t: Tracks) {
                    tracks = t
                }
            })
        }
    }

    fun play(req: PlayRequest, keepPrevious: Boolean = true) {
        if (keepPrevious && req.streamUrl != current.streamUrl) previous = current
        current = req
        error = null
        showOverlay = true
        player.setMediaItem(MediaItem.fromUri(req.streamUrl))
        player.prepare()
        if (req.resumePositionMs > 0) player.seekTo(req.resumePositionMs)
        player.play()
        req.channel?.let(onChannelChanged)
    }

    LaunchedEffect(Unit) { play(request, keepPrevious = false) }

    // Save VOD progress periodically
    LaunchedEffect(current.streamUrl) {
        while (true) {
            delay(10_000)
            if (!current.isLive) {
                onProgress(player.currentPosition, player.duration.coerceAtLeast(0))
            }
        }
    }

    // Auto-hide overlay
    LaunchedEffect(showOverlay, current.streamUrl) {
        if (showOverlay) {
            delay(6_000)
            if (!showTracks) showOverlay = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (!current.isLive) {
                onProgress(player.currentPosition, player.duration.coerceAtLeast(0))
            }
            player.release()
        }
    }

    fun zap(delta: Int) {
        val ch = current.channel ?: return
        if (channelList.isEmpty()) return
        val idx = channelList.indexOfFirst { it.id == ch.id }
        if (idx < 0) return
        val next = channelList[(idx + delta + channelList.size) % channelList.size]
        play(PlayRequest(next.name, next.streamUrl, next, isLive = true))
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (ev.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                        if (current.isLive) { zap(1); true } else false
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        if (current.isLive) { zap(-1); true } else false
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        showOverlay = !showOverlay; true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        if (player.isPlaying) player.pause() else player.play(); true
                    }
                    KeyEvent.KEYCODE_MEDIA_REWIND -> {
                        player.seekBack(); true
                    }
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        player.seekForward(); true
                    }
                    else -> false
                }
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    keepScreenOn = true
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (error != null) {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(strings.playbackError, color = NuriColors.Error, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(strings.streamBlocked, color = NuriColors.TextPrimary, fontSize = 18.sp)
                Text(error ?: "", color = NuriColors.TextSecondary, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 16.dp)) {
                    TvButton(strings.play) { play(current, keepPrevious = false) }
                    TvButton(strings.close) { onBack() }
                }
            }
        }

        if (showOverlay && error == null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(28.dp)
                    .background(Color(0xCC000000))
                    .padding(18.dp)
            ) {
                Text(current.title, color = NuriColors.Yellow, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                if (nowPlaying.isNotBlank() && current.isLive) {
                    Text(nowPlaying, color = NuriColors.TextPrimary, fontSize = 18.sp)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(top = 14.dp)
                ) {
                    if (previous != null) {
                        TvButton("↩ ${strings.previousChannel}") {
                            val prev = previous!!
                            previous = current
                            play(prev, keepPrevious = false)
                        }
                    }
                    TvButton(strings.audio) { showTracks = true }
                    TvButton(strings.subtitles) { showTracks = true }
                    TvButton(if (player.isPlaying) "⏸" else "▶") {
                        if (player.isPlaying) player.pause() else player.play()
                    }
                    TvButton(strings.close) { onBack() }
                }
            }
        }

        if (showTracks) {
            TrackPicker(
                tracks = tracks,
                strings = strings,
                onSelectAudio = { group, index ->
                    player.trackSelectionParameters = player.trackSelectionParameters
                        .buildUpon()
                        .setOverrideForType(TrackSelectionOverride(group, index))
                        .build()
                },
                onSelectSubtitle = { group, index ->
                    val builder = player.trackSelectionParameters.buildUpon()
                    if (group == null) {
                        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    } else {
                        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(TrackSelectionOverride(group, index))
                    }
                    player.trackSelectionParameters = builder.build()
                },
                onClose = { showTracks = false }
            )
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE6000000))
            .padding(40.dp)
    ) {
        Text(strings.audio, color = NuriColors.Yellow, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        val audioGroups = tracks?.groups?.filter { it.type == C.TRACK_TYPE_AUDIO } ?: emptyList()
        if (audioGroups.isEmpty()) {
            Text("-", color = NuriColors.TextSecondary, fontSize = 17.sp)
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
                    modifier = Modifier.padding(top = 8.dp)
                ) { onSelectAudio(group.mediaTrackGroup, i) }
            }
        }
        Text(
            strings.subtitles, color = NuriColors.Yellow, fontSize = 24.sp,
            fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 24.dp)
        )
        TvButton(strings.off, modifier = Modifier.padding(top = 8.dp)) { onSelectSubtitle(null, 0) }
        val textGroups = tracks?.groups?.filter { it.type == C.TRACK_TYPE_TEXT } ?: emptyList()
        textGroups.forEach { group ->
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                val label = listOfNotNull(format.language, format.label)
                    .joinToString(" · ").ifBlank { "Subtitle ${i + 1}" }
                TvButton(
                    text = (if (group.isTrackSelected(i)) "✓ " else "") + label,
                    modifier = Modifier.padding(top = 8.dp)
                ) { onSelectSubtitle(group.mediaTrackGroup, i) }
            }
        }
        TvButton(strings.close, modifier = Modifier.padding(top = 28.dp)) { onClose() }
    }
}
