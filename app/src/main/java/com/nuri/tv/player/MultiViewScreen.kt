package com.nuri.tv.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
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
import com.nuri.tv.ui.NuriMotion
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
        Row(modifier = Modifier.fillMaxSize().background(Color.Black).padding(8.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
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
        Column(modifier = Modifier.fillMaxSize().background(Color.Black).padding(8.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
            for (row in 0 until 2) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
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

    val frameWidth by animateDpAsState(
        targetValue = if (focused) 5.dp else 1.dp,
        animationSpec = spring(stiffness = 420f),
        label = "paneFrameWidth"
    )
    val frameColor by animateColorAsState(
        targetValue = if (focused) NuriColors.Yellow else Color(0xFF2B2B2E),
        animationSpec = tween(200),
        label = "paneFrameColor"
    )
    val labelBg by animateColorAsState(
        targetValue = if (focused) NuriColors.Yellow else Color(0xB3000000),
        animationSpec = tween(200),
        label = "paneLabelBg"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .border(width = frameWidth, color = frameColor, shape = RoundedCornerShape(16.dp))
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
        // Audio state pill, top corner: gold when this pane has sound.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(14.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (focused) NuriColors.GoldGradient else androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0x99000000), Color(0x99000000))))
                .padding(horizontal = 13.dp, vertical = 6.dp)
        ) {
            Text(
                text = if (focused) strings.audio else strings.muted,
                color = if (focused) Color(0xFF141200) else Color(0xFFBBBBBB),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        // Channel name tag, bottom corner.
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(labelBg)
                .padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(
                text = channel.name,
                color = if (focused) Color(0xFF141200) else Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
        if (error != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xE6141416))
                    .border(1.dp, NuriColors.Border, RoundedCornerShape(18.dp))
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(strings.playbackError, color = NuriColors.Error, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(strings.streamBlocked, color = Color.White, fontSize = 13.5.sp)
            }
        }
    }
}
