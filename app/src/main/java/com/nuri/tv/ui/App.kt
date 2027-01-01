package com.nuri.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.key
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.nuri.tv.data.Category
import com.nuri.tv.data.CategoryFilter
import com.nuri.tv.data.Channel
import com.nuri.tv.data.EpgMatch
import com.nuri.tv.data.EpgProgram
import com.nuri.tv.data.Episode
import com.nuri.tv.data.VodItem
import com.nuri.tv.player.MiniPlayer
import com.nuri.tv.player.MultiViewScreen
import com.nuri.tv.player.PlayRequest
import com.nuri.tv.player.PlaybackController
import com.nuri.tv.player.PlayerScreen
import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface Screen {
    data object Setup : Screen
    data object Home : Screen
    data object Live : Screen
    data object Movies : Screen
    data object Series : Screen
    data object Favorites : Screen
    data object Search : Screen
    data object MultiPick : Screen
    data object Settings : Screen
    data class Guide(val channel: Channel) : Screen
    data class SeriesDetail(val item: VodItem) : Screen
    data class Multi(val channels: List<Channel>) : Screen
}

@Composable
fun NuriTvApp(vm: AppViewModel = viewModel()) {
    val language by vm.language.collectAsState()
    val strings = stringsFor(language)
    val direction = if (language == "he") LayoutDirection.Rtl else LayoutDirection.Ltr
    val context = LocalContext.current
    val bufferSeconds by vm.bufferSeconds.collectAsState()
    val channels by vm.channels.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val epg by vm.epg.collectAsState()
    val showAll by vm.showAllCategories.collectAsState()
    val updateState by vm.updates.state.collectAsState()

    val isPhone = remember(context) { !isTelevision(context) }
    var screen by remember {
        mutableStateOf<Screen>(if (vm.settings.isConfigured) Screen.Home else Screen.Setup)
    }
    var fullscreen by remember { mutableStateOf(false) }

    // One playback engine for fullscreen + mini browse window: one stream.
    val controller = remember { PlaybackController(context, vm.settings.bufferSeconds) }
    DisposableEffect(controller) {
        controller.onChannelChanged = { vm.markRecent(it) }
        onDispose { controller.release() }
    }
    LaunchedEffect(Unit) {
        if (vm.settings.isConfigured) vm.checkForUpdates()
    }
    // TV always landscape; phone browses portrait, plays landscape.
    LaunchedEffect(isPhone, fullscreen, screen) {
        val activity = context as? Activity ?: return@LaunchedEffect
        activity.requestedOrientation = when {
            !isPhone -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            fullscreen || screen is Screen.Multi ->
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
    // Arm picture-in-picture while a stream plays fullscreen on a phone.
    DisposableEffect(isPhone, fullscreen, controller.current?.streamUrl) {
        com.nuri.tv.MainActivity.pictureInPictureArmed =
            isPhone && fullscreen && controller.current != null
        onDispose { com.nuri.tv.MainActivity.pictureInPictureArmed = false }
    }
    // Save VOD progress periodically, whichever window is showing.
    LaunchedEffect(controller.current?.streamUrl) {
        while (true) {
            kotlinx.coroutines.delay(10_000)
            val cur = controller.current
            if (cur != null && !cur.isLive && cur.continueKey != null) {
                vm.saveProgress(
                    cur.continueKey, cur.title, cur.poster, cur.streamUrl,
                    controller.player.currentPosition,
                    controller.player.duration.coerceAtLeast(0)
                )
            }
        }
    }

    fun playRequest(req: PlayRequest) {
        controller.play(req)
        fullscreen = true
    }
    fun stopPlayback() {
        val cur = controller.current
        if (cur != null && !cur.isLive && cur.continueKey != null) {
            vm.saveProgress(
                cur.continueKey, cur.title, cur.poster, cur.streamUrl,
                controller.player.currentPosition,
                controller.player.duration.coerceAtLeast(0)
            )
        }
        controller.stop()
        fullscreen = false
    }

    val visibleChannels = remember(channels, showAll) {
        CategoryFilter.filterByCategoryName(channels, showAll) { it.categoryName }
    }
    val epgGrouped = remember(epg) { EpgMatch.groupByChannel(epg) }
    val updateAvailable = updateState is UpdateState.Available ||
        updateState is UpdateState.NeedsInstallPermission

    CompositionLocalProvider(LocalLayoutDirection provides direction, LocalIsPhone provides isPhone) {
        Box(modifier = Modifier.fillMaxSize().background(NuriColors.ScreenGradient)) {
            Box(modifier = Modifier.fillMaxSize().background(NuriColors.GoldGlow))
            when {
                fullscreen && controller.current != null -> {
                    PlayerScreen(
                        controller = controller,
                        channelList = visibleChannels,
                        strings = strings,
                        epgGrouped = epgGrouped,
                        isFavorite = { ch -> favorites.any { it.channelId == ch.id } },
                        onToggleFavorite = { vm.toggleFavorite(it) },
                        guideLoader = { vm.guideFor(it) },
                        onBrowse = { fullscreen = false },
                        onStop = { stopPlayback() }
                    )
                }
                screen is Screen.Multi -> {
                    val multi = screen as Screen.Multi
                    BackHandler { screen = Screen.MultiPick }
                    MultiViewScreen(
                        channels = multi.channels,
                        bufferSeconds = bufferSeconds,
                        strings = strings
                    )
                }
                screen is Screen.Setup -> SetupScreen(vm, strings) { screen = Screen.Home }
                else -> {
                    if (isPhone) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            PhoneTopBar(strings, updateAvailable) { screen = Screen.Settings }
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                MainScreenContent(
                                    screen = screen, vm = vm, strings = strings,
                                    updateAvailable = updateAvailable,
                                    goSettings = { screen = Screen.Settings },
                                    navigate = { screen = it },
                                    playChannel = { playRequest(it.toPlayRequest()) },
                                    playRequest = { playRequest(it) },
                                    stopPlayback = { stopPlayback() }
                                )
                            }
                            BottomNav(
                                strings = strings,
                                current = screen,
                                updateAvailable = updateAvailable,
                                nowPlayingTitle = controller.current?.title,
                                onNowPlaying = { fullscreen = true }
                            ) { screen = it }
                        }
                    } else {
                    Row(modifier = Modifier.fillMaxSize()) {
                        SideNav(
                            strings = strings,
                            current = screen,
                            updateAvailable = updateAvailable,
                            nowPlayingTitle = controller.current?.title,
                            onNowPlaying = { fullscreen = true }
                        ) { screen = it }
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            key(screen) {
                                ScreenTransition {
                                    when (val s = screen) {
                                        Screen.Home -> HomeScreen(vm, strings,
                                            updateAvailable = updateAvailable,
                                            goSettings = { screen = Screen.Settings },
                                            playChannel = { playRequest(it.toPlayRequest()) },
                                            playContinue = { key, title, poster, url, pos ->
                                                playRequest(
                                                    PlayRequest(
                                                        title, url, isLive = false,
                                                        resumePositionMs = pos,
                                                        continueKey = key, poster = poster
                                                    )
                                                )
                                            })
                                        Screen.Live -> LiveScreen(vm, strings,
                                            play = { playRequest(it.toPlayRequest()) },
                                            guide = { screen = Screen.Guide(it) })
                                        Screen.Movies -> VodScreen(vm, strings, isSeries = false,
                                            playMovie = { item ->
                                                playRequest(
                                                    PlayRequest(
                                                        item.name, item.streamUrl, isLive = false,
                                                        continueKey = item.id, poster = item.poster
                                                    )
                                                )
                                            },
                                            openSeries = { screen = Screen.SeriesDetail(it) })
                                        Screen.Series -> VodScreen(vm, strings, isSeries = true,
                                            playMovie = {},
                                            openSeries = { screen = Screen.SeriesDetail(it) })
                                        Screen.Favorites -> FavoritesScreen(vm, strings) {
                                            playRequest(it.toPlayRequest())
                                        }
                                        Screen.Search -> SearchScreen(vm, strings,
                                            playChannel = { playRequest(it.toPlayRequest()) },
                                            playMovie = { item ->
                                                playRequest(
                                                    PlayRequest(
                                                        item.name, item.streamUrl, isLive = false,
                                                        continueKey = item.id, poster = item.poster
                                                    )
                                                )
                                            },
                                            openSeries = { screen = Screen.SeriesDetail(it) })
                                        Screen.MultiPick -> MultiPickScreen(vm, strings) {
                                            // Multi-view owns its streams; stop the
                                            // single player so streams do not pile up.
                                            stopPlayback()
                                            screen = Screen.Multi(it)
                                        }
                                        Screen.Settings -> SettingsScreen(vm, strings,
                                            onDisconnected = {
                                                stopPlayback()
                                                screen = Screen.Setup
                                            })
                                        is Screen.Guide -> {
                                            BackHandler { screen = Screen.Live }
                                            GuideScreen(vm, strings, s.channel) {
                                                playRequest(s.channel.toPlayRequest())
                                            }
                                        }
                                        is Screen.SeriesDetail -> {
                                            BackHandler { screen = Screen.Series }
                                            SeriesDetailScreen(vm, strings, s.item) { ep ->
                                                playRequest(
                                                    PlayRequest(
                                                        "${s.item.name} S${ep.season}E${ep.episode}",
                                                        ep.streamUrl, isLive = false,
                                                        continueKey = "ep-${ep.id}",
                                                        poster = s.item.poster
                                                    )
                                                )
                                            }
                                        }
                                        else -> {}
                                    }
                                }
                            }
                        }
                    }
                    }
                    // Browse while watching: stream keeps playing in the corner.
                    if (controller.current != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = if (isPhone) 76.dp else 18.dp)
                        ) {
                            MiniPlayer(
                                controller = controller,
                                strings = strings,
                                onExpand = { fullscreen = true },
                                onStop = { stopPlayback() }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun Channel.toPlayRequest() = PlayRequest(name, streamUrl, channel = this, isLive = true)

/** Fade + gentle rise when switching main screens. Alpha/offset only, never blocks input. */
@Composable
private fun ScreenTransition(content: @Composable () -> Unit) {
    val alpha = remember { Animatable(0f) }
    val rise = remember { Animatable(18f) }
    LaunchedEffect(Unit) {
        alpha.animateTo(1f, tween(260))
    }
    LaunchedEffect(Unit) {
        rise.animateTo(0f, tween(300))
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(alpha.value)
            .offset { IntOffset(0, rise.value.toInt()) }
    ) { content() }
}

/** Programme progress 0..1 for the currently airing show, null when unknown. */
private fun EpgProgram?.progress(): Float? {
    val p = this ?: return null
    val span = p.endMs - p.startMs
    if (span <= 0) return null
    val done = System.currentTimeMillis() - p.startMs
    if (done < 0 || done > span) return null
    return done.toFloat() / span.toFloat()
}


/** TV detection: leanback feature or television UI mode. Everything else is touch. */
private fun isTelevision(context: Context): Boolean {
    val uiMode = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    return uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
}

/** Phone top bar: wordmark plus update shortcut. */
@Composable
private fun PhoneTopBar(strings: Strings, updateAvailable: Boolean, goSettings: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xFF161410), Color(0xFF0B0B0C))))
            .border(width = 1.dp, color = NuriColors.BorderSoft)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        NuriWordmark(fontSize = 19.sp)
        Spacer(Modifier.weight(1f))
        if (updateAvailable) {
            TvButton("● ${strings.updateAvailable}") { goSettings() }
        }
    }
}

/** Phone bottom navigation: horizontally scrollable touch targets. */
@Composable
private fun BottomNav(
    strings: Strings,
    current: Screen,
    updateAvailable: Boolean,
    nowPlayingTitle: String?,
    onNowPlaying: () -> Unit,
    onSelect: (Screen) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xFF14120E), Color(0xFF070708))))
            .border(width = 1.dp, color = NuriColors.BorderSoft)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        val items = listOf(
            Screen.Home to strings.home,
            Screen.Live to strings.live,
            Screen.Movies to strings.movies,
            Screen.Series to strings.series,
            Screen.Favorites to "★ ${strings.favorites}",
            Screen.Search to strings.search,
            Screen.MultiPick to strings.multiView,
            Screen.Settings to if (updateAvailable) "${strings.settings} ●" else strings.settings
        )
        items.forEach { (target, label) ->
            TvButton(text = label, selected = current == target) { onSelect(target) }
        }
        if (nowPlayingTitle != null) {
            TvButton(text = "▶ ${strings.nowPlaying}", selected = true) { onNowPlaying() }
        }
    }
}

/** Main screen switch, shared by the phone layout (TV keeps its inline copy). */
@Composable
private fun MainScreenContent(
    screen: Screen,
    vm: AppViewModel,
    strings: Strings,
    updateAvailable: Boolean,
    goSettings: () -> Unit,
    navigate: (Screen) -> Unit,
    playChannel: (Channel) -> Unit,
    playRequest: (PlayRequest) -> Unit,
    stopPlayback: () -> Unit
) {
    key(screen) {
        ScreenTransition {
            when (val s = screen) {
                Screen.Home -> HomeScreen(vm, strings,
                    updateAvailable = updateAvailable,
                    goSettings = goSettings,
                    playChannel = playChannel,
                    playContinue = { key, title, poster, url, pos ->
                        playRequest(
                            PlayRequest(
                                title, url, isLive = false,
                                resumePositionMs = pos,
                                continueKey = key, poster = poster
                            )
                        )
                    })
                Screen.Live -> LiveScreen(vm, strings,
                    play = playChannel,
                    guide = { navigate(Screen.Guide(it)) })
                Screen.Movies -> VodScreen(vm, strings, isSeries = false,
                    playMovie = { item ->
                        playRequest(
                            PlayRequest(
                                item.name, item.streamUrl, isLive = false,
                                continueKey = item.id, poster = item.poster
                            )
                        )
                    },
                    openSeries = { navigate(Screen.SeriesDetail(it)) })
                Screen.Series -> VodScreen(vm, strings, isSeries = true,
                    playMovie = {},
                    openSeries = { navigate(Screen.SeriesDetail(it)) })
                Screen.Favorites -> FavoritesScreen(vm, strings) { playChannel(it) }
                Screen.Search -> SearchScreen(vm, strings,
                    playChannel = playChannel,
                    playMovie = { item ->
                        playRequest(
                            PlayRequest(
                                item.name, item.streamUrl, isLive = false,
                                continueKey = item.id, poster = item.poster
                            )
                        )
                    },
                    openSeries = { navigate(Screen.SeriesDetail(it)) })
                Screen.MultiPick -> MultiPickScreen(vm, strings) {
                    stopPlayback()
                    navigate(Screen.Multi(it))
                }
                Screen.Settings -> SettingsScreen(vm, strings,
                    onDisconnected = {
                        stopPlayback()
                        navigate(Screen.Setup)
                    })
                is Screen.Guide -> {
                    BackHandler { navigate(Screen.Live) }
                    GuideScreen(vm, strings, s.channel) { playChannel(s.channel) }
                }
                is Screen.SeriesDetail -> {
                    BackHandler { navigate(Screen.Series) }
                    SeriesDetailScreen(vm, strings, s.item) { ep ->
                        playRequest(
                            PlayRequest(
                                "${s.item.name} S${ep.season}E${ep.episode}",
                                ep.streamUrl, isLive = false,
                                continueKey = "ep-${ep.id}",
                                poster = s.item.poster
                            )
                        )
                    }
                }
                else -> {}
            }
        }
    }
}

@Composable
private fun SideNav(
    strings: Strings,
    current: Screen,
    updateAvailable: Boolean,
    nowPlayingTitle: String?,
    onNowPlaying: () -> Unit,
    onSelect: (Screen) -> Unit
) {
    Column(
        modifier = Modifier
            .width(190.dp)
            .fillMaxHeight()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF161410), Color(0xFF0B0B0C), Color(0xFF070708))
                )
            )
            .border(width = 1.dp, color = NuriColors.BorderSoft)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        NuriWordmark(fontSize = 21.sp)
        Spacer(Modifier.height(10.dp))
        val items = listOf(
            Screen.Home to strings.home,
            Screen.Live to strings.live,
            Screen.Movies to strings.movies,
            Screen.Series to strings.series,
            Screen.Favorites to "★ ${strings.favorites}",
            Screen.Search to strings.search,
            Screen.MultiPick to strings.multiView,
            Screen.Settings to if (updateAvailable) "${strings.settings} ●" else strings.settings
        )
        items.forEach { (target, label) ->
            TvButton(
                text = label,
                selected = current == target,
                modifier = Modifier.fillMaxWidth()
            ) { onSelect(target) }
        }
        if (nowPlayingTitle != null) {
            Spacer(Modifier.height(8.dp))
            TvButton(
                text = "▶ ${strings.nowPlaying}",
                selected = true,
                modifier = Modifier.fillMaxWidth()
            ) { onNowPlaying() }
            Text(
                nowPlayingTitle,
                color = NuriColors.TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }
    }
}

@Composable
private fun ChannelCard(
    channel: Channel,
    nowTitle: String,
    isFavorite: Boolean,
    strings: Strings,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    nextTitle: String = "",
    onToggleFavorite: (() -> Unit)? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    TvCard(modifier = modifier.width(262.dp), onClick = onClick, onLongClick = onLongClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (channel.logo.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(NuriColors.SurfaceRaised)
                        .border(1.dp, NuriColors.BorderSoft, RoundedCornerShape(10.dp))
                        .padding(5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = channel.logo, contentDescription = null,
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit
                    )
                }
                Spacer(Modifier.width(11.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    channel.name,
                    color = NuriColors.TextPrimary, fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (nowTitle.isNotBlank()) {
                    Text(
                        "${strings.now}: $nowTitle", color = NuriColors.Yellow,
                        fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (nextTitle.isNotBlank()) {
                    Text(
                        "${strings.next}: $nextTitle", color = NuriColors.TextSecondary,
                        fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (channel.categoryName.isNotBlank()) {
                    Text(
                        channel.categoryName, color = NuriColors.TextMuted,
                        fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (progress != null) {
                    Spacer(Modifier.height(7.dp))
                    NuriProgressBar(progress, height = 4.dp)
                }
            }
            if (onToggleFavorite != null) {
                Spacer(Modifier.width(8.dp))
                TvButton(
                    text = if (isFavorite) "★" else "☆",
                    selected = isFavorite
                ) { onToggleFavorite() }
            }
        }
    }
}

/**
 * Horizontal channel row whose focus always enters at the first card, so
 * pressing Down from above lands on the first channel, not the nearest one.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ChannelRow(
    channels: List<Channel>,
    vm: AppViewModel,
    strings: Strings,
    favorites: List<com.nuri.tv.data.FavoriteEntity>,
    epgGrouped: Map<String, List<EpgProgram>>,
    playChannel: (Channel) -> Unit
) {
    val firstFocus = remember(channels.firstOrNull()?.id) { FocusRequester() }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(NuriDimens.CardSpacing),
        contentPadding = PaddingValues(vertical = 5.dp),
        modifier = Modifier.focusProperties {
            enter = { firstFocus }
        }
    ) {
        items(channels, key = { it.id }) { ch ->
            val (now, next) = EpgMatch.nowNextFor(epgGrouped, ch)
            ChannelCard(
                ch, now?.title ?: "",
                favorites.any { it.channelId == ch.id }, strings,
                modifier = if (ch.id == channels.firstOrNull()?.id) {
                    Modifier.focusRequester(firstFocus)
                } else Modifier,
                progress = now.progress(),
                nextTitle = next?.title ?: "",
                onToggleFavorite = { vm.toggleFavorite(ch) },
                onClick = { playChannel(ch) },
                onLongClick = { vm.toggleFavorite(ch) }
            )
        }
    }
}

@Composable
private fun HomeScreen(
    vm: AppViewModel, strings: Strings,
    updateAvailable: Boolean,
    goSettings: () -> Unit,
    playChannel: (Channel) -> Unit,
    playContinue: (String, String, String, String, Long) -> Unit
) {
    val channels by vm.channels.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val recents by vm.recents.collectAsState()
    val continueWatching by vm.continueWatching.collectAsState()
    val epg by vm.epg.collectAsState()
    val showAll by vm.showAllCategories.collectAsState()
    val syncing by vm.syncing.collectAsState()

    val visible = remember(channels, showAll) {
        CategoryFilter.filterByCategoryName(channels, showAll) { it.categoryName }
    }
    val byId = remember(channels) { channels.associateBy { it.id } }
    val favChannels = favorites.mapNotNull { byId[it.channelId] }
    val recentChannels = recents.mapNotNull { byId[it.channelId] }.take(12)
    val sports = remember(visible) {
        visible.filter { CategoryFilter.isSports(it.name, it.categoryName) }.take(30)
    }
    val epgGrouped = remember(epg) { EpgMatch.groupByChannel(epg) }
    val hero = favChannels.firstOrNull() ?: sports.firstOrNull()
    val heroNowNext = hero?.let { EpgMatch.nowNextFor(epgGrouped, it) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(NuriDimens.ScreenPadding)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScreenTitle(strings.home)
                if (syncing) {
                    Spacer(Modifier.width(14.dp))
                    CircularProgressIndicator(
                        color = NuriColors.Yellow, modifier = Modifier.size(19.dp)
                    )
                }
                if (updateAvailable) {
                    Spacer(Modifier.width(14.dp))
                    TvButton("● ${strings.updateAvailable}") { goSettings() }
                }
            }
            if (channels.isEmpty() && !syncing) {
                Text(
                    strings.emptyLibrary, color = NuriColors.TextSecondary, fontSize = 14.sp,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
            if (channels.isEmpty() && syncing) {
                Spacer(Modifier.height(16.dp))
                SkeletonRow(cards = 3)
                Spacer(Modifier.height(12.dp))
                SkeletonRow(cards = 3)
            }
        }
        if (hero != null) {
            item {
                Spacer(Modifier.height(14.dp))
                // Not full width: focus below should land on the first card.
                Box(modifier = Modifier.fillMaxWidth(0.74f)) {
                    HeroCard(
                        channel = hero,
                        nowTitle = heroNowNext?.first?.title ?: "",
                        nowProgram = heroNowNext?.first,
                        nextTitle = heroNowNext?.second?.title ?: "",
                        progress = heroNowNext?.first.progress(),
                        strings = strings,
                        onClick = { playChannel(hero) },
                        onLongClick = { vm.toggleFavorite(hero) }
                    )
                }
            }
        }
        if (favChannels.isNotEmpty()) {
            item { SectionTitle("★ ${strings.favoritesTitle}") }
            item { ChannelRow(favChannels, vm, strings, favorites, epgGrouped, playChannel) }
        }
        if (sports.isNotEmpty()) {
            item { SectionTitle(strings.sportsNow) }
            item { ChannelRow(sports, vm, strings, favorites, epgGrouped, playChannel) }
        }
        if (visible.isNotEmpty()) {
            item { SectionTitle(strings.allChannels) }
            item {
                ChannelRow(
                    visible.take(60), vm, strings, favorites, epgGrouped, playChannel
                )
            }
        }
        if (recentChannels.isNotEmpty()) {
            item { SectionTitle(strings.recent) }
            item {
                // Compact chips: recents are a shortcut, not a big row.
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(recentChannels, key = { it.id }) { ch ->
                        TvButton(ch.name) { playChannel(ch) }
                    }
                }
            }
        }
        if (continueWatching.isNotEmpty()) {
            item { SectionTitle(strings.continueWatching) }
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(NuriDimens.CardSpacing),
                    contentPadding = PaddingValues(vertical = 5.dp)
                ) {
                    items(continueWatching, key = { it.itemKey }) { item ->
                        TvCard(
                            modifier = Modifier.width(204.dp),
                            onClick = {
                                playContinue(
                                    item.itemKey, item.title, item.poster,
                                    item.streamUrl, item.positionMs
                                )
                            }
                        ) {
                            Column {
                                if (item.poster.isNotBlank()) {
                                    AsyncImage(
                                        item.poster, null,
                                        Modifier.fillMaxWidth().height(96.dp)
                                            .clip(RoundedCornerShape(9.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                    Spacer(Modifier.height(8.dp))
                                }
                                Text(
                                    item.title, color = NuriColors.TextPrimary, fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis
                                )
                                if (item.durationMs > 0) {
                                    val pct = (item.positionMs * 100 / item.durationMs).toInt()
                                    Spacer(Modifier.height(7.dp))
                                    NuriProgressBar(
                                        item.positionMs.toFloat() / item.durationMs.toFloat(),
                                        height = 4.dp
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "$pct%", color = NuriColors.Yellow, fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(14.dp))
            Text(
                strings.favoriteHint,
                color = NuriColors.TextMuted,
                fontSize = 12.sp
            )
        }
    }
}

/** Home hero: featured channel on a warm gold-glow gradient, LIVE badge, EPG progress. */
@Composable
private fun HeroCard(
    channel: Channel,
    nowTitle: String,
    nowProgram: EpgProgram? = null,
    nextTitle: String = "",
    progress: Float?,
    strings: Strings,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    TvCard(modifier = Modifier.fillMaxWidth(), onClick = onClick, onLongClick = onLongClick) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(NuriColors.HeroGradient)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (channel.logo.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(Color(0x33FFFFFF))
                            .border(1.dp, Color(0x33FFD400), RoundedCornerShape(13.dp))
                            .padding(7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = channel.logo, contentDescription = null,
                            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    LiveBadge()
                    Spacer(Modifier.height(7.dp))
                    Text(
                        nowTitle.ifBlank { channel.name },
                        color = NuriColors.TextPrimary, fontSize = 22.sp,
                        fontWeight = FontWeight.Black, letterSpacing = (-0.4).sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        listOf(channel.name, channel.categoryName)
                            .filter { it.isNotBlank() }.joinToString("  ·  "),
                        color = Color(0xFFE8E0C8), fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    if (progress != null && nowProgram != null) {
                        Spacer(Modifier.height(10.dp))
                        NuriProgressBar(progress, height = 4.dp)
                        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(fmt.format(Date(nowProgram.startMs)),
                                color = NuriColors.TextMuted, fontSize = 13.sp)
                            if (nextTitle.isNotBlank()) {
                                Text("${strings.next}: $nextTitle",
                                    color = NuriColors.TextSecondary, fontSize = 13.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(fmt.format(Date(nowProgram.endMs)),
                                color = NuriColors.TextMuted, fontSize = 13.sp)
                        }
                    } else if (nextTitle.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text("${strings.next}: $nextTitle", color = NuriColors.TextSecondary,
                            fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.width(18.dp))
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(23.dp))
                        .background(NuriColors.GoldGradient),
                    contentAlignment = Alignment.Center
                ) {
                    Text("▶", color = Color(0xFF141200), fontSize = 18.sp, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

/** Category row: Hebrew categories by default, "Show all" button at the end. */
@Composable
private fun CategoryRow(
    categories: List<Category>,
    selectedId: String?,
    showAll: Boolean,
    strings: Strings,
    onSelect: (String?) -> Unit,
    onToggleShowAll: () -> Unit,
    vodAll: Boolean = false
) {
    val visible = remember(categories, showAll, vodAll) {
        if (vodAll) {
            // VOD: everything visible, Hebrew categories first.
            CategoryFilter.hebrewFirst(categories) { it.name }
        } else {
            CategoryFilter.filterByCategoryName(categories, showAll) { it.name }
        }
    }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 6.dp)
    ) {
        item {
            TvButton(strings.allCategories, selected = selectedId == null) { onSelect(null) }
        }
        items(visible, key = { it.id }) { cat ->
            TvButton(cat.name, selected = selectedId == cat.id) { onSelect(cat.id) }
        }
        if (!vodAll) {
            item {
                // Always last: expands the list to every country, or back to Hebrew only.
                TvButton(
                    text = if (showAll) strings.showHebrewOnly else strings.showAll,
                    selected = showAll,
                    dashedBorder = !showAll
                ) { onToggleShowAll() }
            }
        }
    }
}

@Composable
private fun LiveScreen(
    vm: AppViewModel, strings: Strings,
    play: (Channel) -> Unit, guide: (Channel) -> Unit
) {
    val channels by vm.channels.collectAsState()
    val categories by vm.categories.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val epg by vm.epg.collectAsState()
    val showAll by vm.showAllCategories.collectAsState()
    var selectedCat by remember { mutableStateOf<String?>(null) }

    val liveCats = categories.filter { it.kind == "live" }
    val visibleChannels = remember(channels, showAll, selectedCat) {
        val base = CategoryFilter.filterByCategoryName(channels, showAll) { it.categoryName }
        if (selectedCat == null) base else base.filter { it.categoryId == selectedCat }
    }
    val epgGrouped = remember(epg) { EpgMatch.groupByChannel(epg) }

    Column(modifier = Modifier.fillMaxSize().padding(NuriDimens.ScreenPadding)) {
        ScreenTitle(strings.live)
        Text(strings.favoriteHint, color = NuriColors.TextMuted, fontSize = 12.sp,
            modifier = Modifier.padding(top = 7.dp))
        CategoryRow(liveCats, selectedCat, showAll, strings,
            onSelect = { selectedCat = it },
            onToggleShowAll = { vm.toggleShowAll(); selectedCat = null })
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            items(visibleChannels, key = { it.id }) { ch ->
                val (now, next) = EpgMatch.nowNextFor(epgGrouped, ch)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChannelCard(
                        ch, now?.title ?: "",
                        favorites.any { it.channelId == ch.id }, strings,
                        modifier = Modifier.weight(1f),
                        progress = now.progress(),
                        nextTitle = next?.title ?: "",
                        onToggleFavorite = { vm.toggleFavorite(ch) },
                        onClick = { play(ch) },
                        onLongClick = { vm.toggleFavorite(ch) }
                    )
                    TvButton(strings.guide) { guide(ch) }
                }
            }
        }
    }
}

@Composable
private fun GuideScreen(
    vm: AppViewModel, strings: Strings, channel: Channel, play: () -> Unit
) {
    var programs by remember { mutableStateOf<List<EpgProgram>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(channel.id) {
        programs = vm.guideFor(channel)
        loading = false
    }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    Column(modifier = Modifier.fillMaxSize().padding(NuriDimens.ScreenPadding)) {
        ScreenTitle(channel.name)
        Text(strings.guide, color = NuriColors.TextSecondary, fontSize = 14.sp,
            modifier = Modifier.padding(top = 10.dp))
        TvButton("▶ ${strings.play}", modifier = Modifier.padding(vertical = 14.dp)) { play() }
        if (loading) {
            SkeletonRow(cards = 1, cardHeight = 72.dp)
            Spacer(Modifier.height(12.dp))
            SkeletonRow(cards = 1, cardHeight = 72.dp)
            Spacer(Modifier.height(12.dp))
            SkeletonRow(cards = 1, cardHeight = 72.dp)
        } else if (programs.isEmpty()) {
            Text(strings.noResults, color = NuriColors.TextSecondary, fontSize = 14.sp)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(programs, key = { it.startMs }) { p ->
                val isNow = p.isNow()
                TvCard(modifier = Modifier.fillMaxWidth(), onClick = { play() }) {
                    Row {
                        Text(
                            "${timeFmt.format(Date(p.startMs))} - ${timeFmt.format(Date(p.endMs))}",
                            color = if (isNow) NuriColors.Yellow else NuriColors.TextSecondary,
                            fontSize = 13.sp, fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(
                                (if (isNow) "● " else "") + p.title,
                                color = NuriColors.TextPrimary, fontSize = 14.sp,
                                fontWeight = if (isNow) FontWeight.Bold else FontWeight.Normal
                            )
                            if (p.description.isNotBlank()) {
                                Text(p.description, color = NuriColors.TextSecondary, fontSize = 12.sp,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            if (isNow) {
                                p.progress()?.let { prog ->
                                    Spacer(Modifier.height(8.dp))
                                    NuriProgressBar(prog, modifier = Modifier.width(420.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VodScreen(
    vm: AppViewModel, strings: Strings, isSeries: Boolean,
    playMovie: (VodItem) -> Unit, openSeries: (VodItem) -> Unit
) {
    val vod by vm.vod.collectAsState()
    val categories by vm.categories.collectAsState()
    val showAll by vm.showAllCategories.collectAsState()
    var selectedCat by remember { mutableStateOf<String?>(null) }

    val kind = if (isSeries) "series" else "vod"
    val cats = categories.filter { it.kind == kind }
    // VOD shows all categories by default (Hebrew first), unlike live channels.
    val items = remember(vod, selectedCat, isSeries) {
        val base = vod.filter { it.isSeries == isSeries }
        val ordered = base.sortedWith(
            compareByDescending<VodItem> { CategoryFilter.isHebrewCategory(it.categoryName) }
                .thenBy { it.name.lowercase() }
        )
        if (selectedCat == null) ordered else ordered.filter { it.categoryId == selectedCat }
    }

    Column(modifier = Modifier.fillMaxSize().padding(NuriDimens.ScreenPadding)) {
        ScreenTitle(if (isSeries) strings.series else strings.movies)
        Spacer(Modifier.height(8.dp))
        CategoryRow(cats, selectedCat, showAll, strings,
            onSelect = { selectedCat = it },
            onToggleShowAll = { selectedCat = null },
            vodAll = true)
        if (items.isEmpty()) {
            Text(strings.emptyLibrary, color = NuriColors.TextSecondary, fontSize = 14.sp)
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(152.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            items(items, key = { it.id }) { item ->
                TvCard(onClick = { if (item.isSeries) openSeries(item) else playMovie(item) }) {
                    Column {
                        if (item.poster.isNotBlank()) {
                            AsyncImage(item.poster, null,
                                Modifier.fillMaxWidth().height(188.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop)
                            Spacer(Modifier.height(10.dp))
                        }
                        Text(item.name, color = NuriColors.TextPrimary, fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (item.rating.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text("★ ${item.rating}", color = NuriColors.Yellow, fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesDetailScreen(
    vm: AppViewModel, strings: Strings, item: VodItem, playEpisode: (Episode) -> Unit
) {
    var episodes by remember { mutableStateOf<List<Episode>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(item.id) {
        episodes = vm.episodesFor(item)
        loading = false
    }
    Column(modifier = Modifier.fillMaxSize().padding(NuriDimens.ScreenPadding)) {
        ScreenTitle(item.name)
        Text(strings.episodes, color = NuriColors.TextSecondary, fontSize = 14.sp,
            modifier = Modifier.padding(top = 10.dp))
        Spacer(Modifier.height(14.dp))
        if (loading) {
            SkeletonRow(cards = 1, cardHeight = 64.dp)
            Spacer(Modifier.height(12.dp))
            SkeletonRow(cards = 1, cardHeight = 64.dp)
            Spacer(Modifier.height(12.dp))
            SkeletonRow(cards = 1, cardHeight = 64.dp)
        }
        else if (episodes.isEmpty()) {
            Text(strings.noResults, color = NuriColors.TextSecondary, fontSize = 14.sp)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(episodes, key = { it.id }) { ep ->
                TvCard(modifier = Modifier.fillMaxWidth(), onClick = { playEpisode(ep) }) {
                    Text(
                        "${strings.season} ${ep.season} · E${ep.episode} · ${ep.title}",
                        color = NuriColors.TextPrimary, fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoritesScreen(vm: AppViewModel, strings: Strings, play: (Channel) -> Unit) {
    val channels by vm.channels.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val epg by vm.epg.collectAsState()
    val byId = remember(channels) { channels.associateBy { it.id } }
    val favChannels = favorites.mapNotNull { byId[it.channelId] }
    val epgGrouped = remember(epg) { EpgMatch.groupByChannel(epg) }
    Column(modifier = Modifier.fillMaxSize().padding(NuriDimens.ScreenPadding)) {
        ScreenTitle("★ ${strings.favoritesTitle}")
        Spacer(Modifier.height(8.dp))
        if (favChannels.isEmpty()) {
            Text(strings.noFavorites, color = NuriColors.TextSecondary, fontSize = 14.sp)
        }
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            items(favChannels, key = { it.id }) { ch ->
                val (now, next) = EpgMatch.nowNextFor(epgGrouped, ch)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    ChannelCard(ch, now?.title ?: "", true, strings,
                        modifier = Modifier.weight(1f),
                        progress = now.progress(),
                        nextTitle = next?.title ?: "",
                        onToggleFavorite = { vm.toggleFavorite(ch) },
                        onClick = { play(ch) },
                        onLongClick = { vm.toggleFavorite(ch) })
                    TvButton("↑ ${strings.moveUp}") { vm.moveFavorite(ch.id, -1) }
                    TvButton("↓ ${strings.moveDown}") { vm.moveFavorite(ch.id, 1) }
                    TvButton(strings.remove) { vm.toggleFavorite(ch) }
                }
            }
        }
    }
}

@Composable
private fun SearchScreen(
    vm: AppViewModel, strings: Strings,
    playChannel: (Channel) -> Unit,
    playMovie: (VodItem) -> Unit,
    openSeries: (VodItem) -> Unit
) {
    val channels by vm.channels.collectAsState()
    val vod by vm.vod.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val epg by vm.epg.collectAsState()
    val showAll by vm.showAllCategories.collectAsState()
    var query by remember { mutableStateOf("") }

    val visibleChannels = remember(channels, showAll) {
        CategoryFilter.filterByCategoryName(channels, showAll) { it.categoryName }
    }
    // VOD search covers everything, like the VOD screens.
    val visibleVod = vod
    val epgGrouped = remember(epg) { EpgMatch.groupByChannel(epg) }
    val q = query.trim().lowercase()
    val channelResults = if (q.isEmpty()) emptyList()
        else visibleChannels.filter { it.name.lowercase().contains(q) }.take(50)
    val vodResults = if (q.isEmpty()) emptyList()
        else visibleVod.filter { it.name.lowercase().contains(q) }.take(50)

    Column(modifier = Modifier.fillMaxSize().padding(NuriDimens.ScreenPadding)) {
        ScreenTitle(strings.search)
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            placeholder = { Text(strings.searchHint, color = NuriColors.TextSecondary) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = NuriColors.TextPrimary,
                unfocusedTextColor = NuriColors.TextPrimary,
                focusedBorderColor = NuriColors.Yellow,
                unfocusedBorderColor = Color(0xFF444444)
            ),
            shape = RoundedCornerShape(NuriDimens.ButtonRadius),
            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp)
        )
        if (q.isNotEmpty() && channelResults.isEmpty() && vodResults.isEmpty()) {
            Text(strings.noResults, color = NuriColors.TextSecondary, fontSize = 14.sp)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(channelResults, key = { it.id }) { ch ->
                val (now, next) = EpgMatch.nowNextFor(epgGrouped, ch)
                ChannelCard(
                    ch, now?.title ?: "",
                    favorites.any { it.channelId == ch.id }, strings,
                    modifier = Modifier.fillMaxWidth(),
                    progress = now.progress(),
                    nextTitle = next?.title ?: "",
                    onToggleFavorite = { vm.toggleFavorite(ch) },
                    onClick = { playChannel(ch) },
                    onLongClick = { vm.toggleFavorite(ch) }
                )
            }
            items(vodResults, key = { it.id }) { item ->
                TvCard(modifier = Modifier.fillMaxWidth(),
                    onClick = { if (item.isSeries) openSeries(item) else playMovie(item) }) {
                    Text(
                        "${if (item.isSeries) strings.series else strings.movies} · ${item.name}",
                        color = NuriColors.TextPrimary, fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiPickScreen(vm: AppViewModel, strings: Strings, start: (List<Channel>) -> Unit) {
    val channels by vm.channels.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val showAll by vm.showAllCategories.collectAsState()
    var selected by remember { mutableStateOf<List<Channel>>(emptyList()) }
    val canStart = selected.size == 2 || selected.size == 4

    val visible = remember(channels, showAll, favorites) {
        val base = CategoryFilter.filterByCategoryName(channels, showAll) { it.categoryName }
        val favIds = favorites.map { it.channelId }.toSet()
        base.sortedByDescending { it.id in favIds }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onKeyEvent { ev ->
                // Remote Play button starts immediately, wherever focus is.
                if (ev.type == KeyEventType.KeyDown && canStart &&
                    (ev.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PLAY ||
                        ev.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                ) {
                    start(selected)
                    true
                } else false
            }
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(NuriDimens.ScreenPadding)) {
            ScreenTitle(strings.multiView)
            Text(
                strings.multiPick, color = NuriColors.Yellow, fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 9.dp)
            )
            Text(strings.multiHint, color = NuriColors.TextSecondary, fontSize = 13.sp)
            Text(strings.multiStartHint, color = NuriColors.TextMuted, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(bottom = 86.dp)
            ) {
                items(visible.take(200), key = { it.id }) { ch ->
                    val isSelected = selected.any { it.id == ch.id }
                    ChannelCard(
                        ch,
                        if (isSelected) "✓ ${selected.indexOfFirst { it.id == ch.id } + 1}" else "",
                        favorites.any { it.channelId == ch.id }, strings,
                        modifier = Modifier.fillMaxWidth(),
                        onToggleFavorite = { vm.toggleFavorite(ch) },
                        onClick = {
                            selected = when {
                                isSelected -> selected.filter { it.id != ch.id }
                                selected.size < 4 -> selected + ch
                                else -> selected
                            }
                        },
                        onLongClick = { vm.toggleFavorite(ch) }
                    )
                }
            }
        }
        // Sticky start bar: always reachable, no scrolling back to the top.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0xE60B0B0C))
                .border(width = 1.dp, color = NuriColors.BorderSoft)
                .padding(horizontal = 22.dp, vertical = 12.dp)
        ) {
            Text(
                if (canStart) "${selected.size} ✓" else strings.pickMore,
                color = if (canStart) NuriColors.Yellow else NuriColors.TextSecondary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (selected.isNotEmpty()) {
                TvButton(strings.remove) { selected = emptyList() }
            }
            TvButton(
                text = "${strings.startMulti} (${selected.size})",
                selected = canStart
            ) {
                if (canStart) start(selected)
            }
        }
    }
}

@Composable
private fun SettingsScreen(vm: AppViewModel, strings: Strings, onDisconnected: () -> Unit) {
    val language by vm.language.collectAsState()
    val buffer by vm.bufferSeconds.collectAsState()
    val syncing by vm.syncing.collectAsState()
    val syncError by vm.syncError.collectAsState()
    val syncSummary by vm.syncSummary.collectAsState()
    val updateState by vm.updates.state.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().padding(NuriDimens.ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        ScreenTitle(strings.settings)

        SectionTitle(strings.language)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TvButton("English", selected = language == "en") { vm.setLanguage("en") }
            TvButton("עברית", selected = language == "he") { vm.setLanguage("he") }
        }

        SectionTitle(strings.buffer)
        Text(strings.bufferHint, color = NuriColors.TextSecondary, fontSize = 13.sp)
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(top = 10.dp)
        ) {
            listOf(5, 15, 30, 60).forEach { sec ->
                TvButton("$sec ${strings.seconds}", selected = buffer == sec) { vm.setBuffer(sec) }
            }
        }

        SectionTitle(strings.refreshContent)
        if (syncing) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = NuriColors.Yellow, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Text(strings.refreshing, color = NuriColors.TextPrimary, fontSize = 13.5.sp)
            }
        } else {
            TvButton(strings.refreshContent) {
                message = null
                vm.refresh { ok -> message = if (ok) strings.refreshed else strings.connectionFailed }
            }
        }
        message?.let {
            Text(it, color = NuriColors.Yellow, fontSize = 13.5.sp, modifier = Modifier.padding(top = 10.dp))
        }
        syncError?.let {
            Text(it, color = NuriColors.Error, fontSize = 13.5.sp, modifier = Modifier.padding(top = 6.dp))
        }

        SectionTitle(strings.updateTitle)
        Text(
            "${strings.currentVersion}: ${vm.updates.currentVersionName} " +
                "(${vm.updates.currentVersionCode})",
            color = NuriColors.TextSecondary, fontSize = 13.5.sp
        )
        Spacer(Modifier.height(10.dp))
        when (val st = updateState) {
            is UpdateState.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = NuriColors.Yellow, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(10.dp))
                Text(strings.loading, color = NuriColors.TextPrimary, fontSize = 13.5.sp)
            }
            is UpdateState.Available -> {
                Text(
                    "${strings.updateAvailable}: ${st.info.versionName} (${st.info.versionCode})",
                    color = NuriColors.Yellow, fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                if (st.info.notes.isNotBlank()) {
                    Text(st.info.notes, color = NuriColors.TextSecondary, fontSize = 13.sp)
                }
                Spacer(Modifier.height(9.dp))
                TvButton(strings.downloadInstall, selected = true) { vm.downloadUpdate() }
            }
            is UpdateState.Downloading -> {
                Text(
                    "${strings.downloading} ${st.percent}%",
                    color = NuriColors.Yellow, fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                NuriProgressBar(st.percent / 100f, modifier = Modifier.width(360.dp), height = 5.dp)
            }
            is UpdateState.NeedsInstallPermission -> {
                Text(strings.allowInstall, color = NuriColors.Yellow, fontSize = 13.5.sp)
                Spacer(Modifier.height(9.dp))
                TvButton(strings.downloadInstall, selected = true) { vm.downloadUpdate() }
            }
            is UpdateState.UpToDate -> {
                Text(strings.upToDate, color = NuriColors.TextSecondary, fontSize = 13.5.sp)
                Spacer(Modifier.height(9.dp))
                TvButton(strings.checkUpdates) { vm.checkForUpdates() }
            }
            is UpdateState.Failed -> {
                Text(strings.updateFailed, color = NuriColors.Error, fontSize = 13.5.sp)
                Spacer(Modifier.height(9.dp))
                TvButton(strings.checkUpdates) { vm.checkForUpdates() }
            }
            is UpdateState.Idle -> TvButton(strings.checkUpdates) { vm.checkForUpdates() }
        }
        if (syncSummary.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Text(
                "${strings.syncSummary}: $syncSummary",
                color = NuriColors.TextMuted, fontSize = 12.sp
            )
        }

        Spacer(Modifier.height(26.dp))
        TvButton(strings.disconnect) {
            vm.disconnect()
            onDisconnected()
        }
        Spacer(Modifier.height(18.dp))
        NuriWordmark(fontSize = 16.sp)
    }
}

@Composable
private fun SetupScreen(vm: AppViewModel, strings: Strings, onConnected: () -> Unit) {
    var server by remember { mutableStateOf(vm.settings.server) }
    var user by remember { mutableStateOf(vm.settings.username) }
    var pass by remember { mutableStateOf("") }
    var m3u by remember { mutableStateOf(vm.settings.m3uUrl) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val language by vm.language.collectAsState()

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = NuriColors.TextPrimary,
        unfocusedTextColor = NuriColors.TextPrimary,
        focusedBorderColor = NuriColors.Yellow,
        unfocusedBorderColor = Color(0xFF444444),
        focusedLabelColor = NuriColors.Yellow,
        unfocusedLabelColor = NuriColors.TextSecondary
    )

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = if (LocalIsPhone.current) 20.dp else 40.dp, vertical = 28.dp)
            .verticalScroll(rememberScrollState())
    ) {
        NuriWordmark(fontSize = 30.sp)
        Spacer(Modifier.height(10.dp))
        Text(strings.setupTitle, color = NuriColors.TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Text(strings.credentialsNote, color = NuriColors.TextSecondary, fontSize = 13.sp,
            modifier = Modifier.padding(top = 6.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(vertical = 16.dp)
        ) {
            TvButton("English", selected = language == "en") { vm.setLanguage("en") }
            TvButton("עברית", selected = language == "he") { vm.setLanguage("he") }
        }

        OutlinedTextField(server, { server = it }, label = { Text(strings.server) },
            singleLine = true, colors = fieldColors, shape = RoundedCornerShape(NuriDimens.ButtonRadius),
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
        OutlinedTextField(user, { user = it }, label = { Text(strings.username) },
            singleLine = true, colors = fieldColors, shape = RoundedCornerShape(NuriDimens.ButtonRadius),
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
        OutlinedTextField(pass, { pass = it }, label = { Text(strings.password) },
            singleLine = true, colors = fieldColors, shape = RoundedCornerShape(NuriDimens.ButtonRadius),
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
        OutlinedTextField(m3u, { m3u = it }, label = { Text(strings.m3uUrl) },
            singleLine = true, colors = fieldColors, shape = RoundedCornerShape(NuriDimens.ButtonRadius),
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))

        if (busy) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 18.dp)
            ) {
                CircularProgressIndicator(color = NuriColors.Yellow)
                Spacer(Modifier.width(14.dp))
                Text(strings.connecting, color = NuriColors.TextPrimary, fontSize = 14.sp)
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(vertical = 18.dp)
            ) {
                TvButton(strings.connect) {
                    busy = true; failed = false
                    vm.connectXtream(server, user, pass, m3u) { ok ->
                        busy = false
                        if (ok) onConnected() else failed = true
                    }
                }
                TvButton(strings.useM3u) {
                    busy = true; failed = false
                    vm.connectM3u(m3u) { ok ->
                        busy = false
                        if (ok) onConnected() else failed = true
                    }
                }
                TvButton(strings.demoMode) {
                    busy = true; failed = false
                    vm.useDemo { ok ->
                        busy = false
                        if (ok) onConnected() else failed = true
                    }
                }
            }
        }
        if (failed) {
            Text(strings.connectionFailed, color = NuriColors.Error, fontSize = 14.sp)
        }
    }
}
