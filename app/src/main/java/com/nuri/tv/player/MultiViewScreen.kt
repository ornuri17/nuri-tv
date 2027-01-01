package com.nuri.tv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import com.nuri.tv.data.Channel
import com.nuri.tv.ui.NuriColors
import com.nuri.tv.ui.Strings

/**
 * 2 or 4 simultaneous live streams. Sound follows the focused pane.
 * Note: some provider accounts allow only one active stream; extra panes
 * then show a clear blocked message. We do not try to bypass that limit.
 */
@Composable
fun MultiViewScreen(
    channels: List<Channel>,
    bufferSeconds: Int,
    strings: Strings
) {
    val panes = channels.take(4)
    var focusedIndex by remember { mutableStateOf(0) }

    if (panes.size <= 2) {
        Row(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            panes.forEachIndexed { index, channel ->
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    MultiPane(
                        channel = channel,
                        bufferSeconds = bufferSeconds,
                        focused = focusedIndex == index,
                        strings = strings,
                        onFocused = { focusedIndex = index }
                    )
                }
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            for (row in 0 until 2) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    for (col in 0 until 2) {
                        val index = row * 2 + col
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            if (index < panes.size) {
                                MultiPane(
                                    channel = panes[index],
                                    bufferSeconds = bufferSeconds,
                                    focused = focusedIndex == index,
                                    strings = strings,
                                    onFocused = { focusedIndex = index }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiPane(
    channel: Channel,
    bufferSeconds: Int,
    focused: Boolean,
    strings: Strings,
    onFocused: () -> Unit
) {
    val context = LocalContext.current
    var error by remember(channel.id) { mutableStateOf<String?>(null) }
    val player = remember(channel.id) {
        buildPlayer(context, bufferSeconds).apply {
            // Only the focused pane may ever output sound; others start muted.
            volume = if (focused) 1f else 0f
            playWhenReady = true
            addListener(object : Player.Listener {
                override fun onPlayerError(e: PlaybackException) {
                    error = e.errorCodeName
                }
            })
            setMediaItem(MediaItem.fromUri(channel.streamUrl))
            prepare()
            play()
        }
    }

    LaunchedEffect(focused) {
        player.volume = if (focused) 1f else 0f
    }

    DisposableEffect(channel.id) {
        onDispose { player.release() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .border(
                width = if (focused) 4.dp else 1.dp,
                color = if (focused) NuriColors.Yellow else Color(0xFF333333)
            )
            .onFocusChanged { if (it.isFocused) onFocused() }
            .clickable { onFocused() }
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
        Text(
            text = (if (focused) "🔊 " else "") + channel.name,
            color = if (focused) NuriColors.Yellow else Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .background(Color(0xAA000000))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        )
        if (error != null) {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(strings.playbackError, color = NuriColors.Error, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(strings.streamBlocked, color = Color.White, fontSize = 14.sp)
            }
        }
    }
}
