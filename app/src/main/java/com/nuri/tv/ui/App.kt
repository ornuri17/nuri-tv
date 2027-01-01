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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import com.nuri.tv.data.EpgLogic
import com.nuri.tv.data.EpgProgram
import com.nuri.tv.data.Episode
import com.nuri.tv.data.VodItem
import com.nuri.tv.player.MultiViewScreen
import com.nuri.tv.player.PlayRequest
import com.nuri.tv.player.PlayerScreen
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
    data class Playing(val request: PlayRequest) : Screen
    data class Multi(val channels: List<Channel>) : Screen
}

@Composable
fun NuriTvApp(vm: AppViewModel = viewModel()) {
    val language by vm.language.collectAsState()
    val strings = stringsFor(language)
    val direction = if (language == "he") LayoutDirection.Rtl else LayoutDirection.Ltr

    var screen by remember {
        mutableStateOf<Screen>(if (vm.settings.isConfigured) Screen.Home else Screen.Setup)
    }

    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        Box(modifier = Modifier.fillMaxSize().background(NuriColors.ScreenGradient)) {
            Box(modifier = Modifier.fillMaxSize().background(NuriColors.GoldGlow))
            when (val s = screen) {
                is Screen.Playing -> {
                    val channels by vm.channels.collectAsState()
                    val showAll by vm.showAllCategories.collectAsState()
                    val visible = remember(channels, showAll) {
                        CategoryFilter.filterByCategoryName(channels, showAll) { it.categoryName }
                    }
                    val epg by vm.epg.collectAsState()
                    val nowProgram = remember(epg, s.request.channel?.epgId) {
                        val ch = s.request.channel ?: return@remember null
                        EpgLogic.nowAndNext(epg.filter { it.channelEpgId == ch.epgId }).first
                    }
                    val nowTitle = remember(epg, s.request.channel?.epgId) {
                        val ch = s.request.channel ?: return@remember ""
                        val programs = epg.filter { it.channelEpgId == ch.epgId }
                        val (now, next) = EpgLogic.nowAndNext(programs)
                        listOfNotNull(
                            now?.let { "${strings.now}: ${it.title}" },
                            next?.let { "${strings.next}: ${it.title}" }
                        ).joinToString("   •   ")
                    }
                    BackHandler { screen = Screen.Home }
                    PlayerScreen(
                        request = s.request,
                        channelList = visible,
                        bufferSeconds = vm.bufferSeconds.collectAsState().value,
                        strings = strings,
                        nowPlaying = nowTitle,
                        epgProgress = nowProgram.progress(),
                        onChannelChanged = { vm.markRecent(it) },
                        onProgress = { pos, dur ->
                            val key = s.request.continueKey
                            if (key != null) {
                                vm.saveProgress(key, s.request.title, s.request.poster, s.request.streamUrl, pos, dur)
                            }
                        },
                        onBack = { screen = Screen.Home }
                    )
                }
                is Screen.Multi -> {
                    BackHandler { screen = Screen.MultiPick }
                    MultiViewScreen(
                        channels = s.channels,
                        bufferSeconds = vm.bufferSeconds.collectAsState().value,
                        strings = strings
                    )
                }
                is Screen.Setup -> SetupScreen(vm, strings) { screen = Screen.Home }
                else -> {
                    Row(modifier = Modifier.fillMaxSize()) {
                        SideNav(strings, screen) { screen = it }
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                          key(s) {
                            ScreenTransition {
                            when (s) {
                                Screen.Home -> HomeScreen(vm, strings,
                                    playChannel = { screen = Screen.Playing(it.toPlayRequest()) },
                                    playContinue = { key, title, poster, url, pos ->
                                        screen = Screen.Playing(
                                            PlayRequest(title, url, isLive = false, resumePositionMs = pos, continueKey = key, poster = poster)
                                        )
                                    })
                                Screen.Live -> LiveScreen(vm, strings,
                                    play = { screen = Screen.Playing(it.toPlayRequest()) },
                                    guide = { screen = Screen.Guide(it) })
                                Screen.Movies -> VodScreen(vm, strings, isSeries = false,
                                    playMovie = { item ->
                                        screen = Screen.Playing(
                                            PlayRequest(item.name, item.streamUrl, isLive = false,
                                                continueKey = item.id, poster = item.poster)
                                        )
                                    },
                                    openSeries = { screen = Screen.SeriesDetail(it) })
                                Screen.Series -> VodScreen(vm, strings, isSeries = true,
                                    playMovie = {},
                                    openSeries = { screen = Screen.SeriesDetail(it) })
                                Screen.Favorites -> FavoritesScreen(vm, strings) {
                                    screen = Screen.Playing(it.toPlayRequest())
                                }
                                Screen.Search -> SearchScreen(vm, strings,
                                    playChannel = { screen = Screen.Playing(it.toPlayRequest()) },
                                    playMovie = { item ->
                                        screen = Screen.Playing(
                                            PlayRequest(item.name, item.streamUrl, isLive = false,
                                                continueKey = item.id, poster = item.poster)
                                        )
                                    },
                                    openSeries = { screen = Screen.SeriesDetail(it) })
                                Screen.MultiPick -> MultiPickScreen(vm, strings) {
                                    screen = Screen.Multi(it)
                                }
                                Screen.Settings -> SettingsScreen(vm, strings,
                                    onDisconnected = { screen = Screen.Setup })
                                is Screen.Guide -> {
                                    BackHandler { screen = Screen.Live }
                                    GuideScreen(vm, strings, s.channel) {
                                        screen = Screen.Playing(s.channel.toPlayRequest())
                                    }
                                }
                                is Screen.SeriesDetail -> {
                                    BackHandler { screen = Screen.Series }
                                    SeriesDetailScreen(vm, strings, s.item) { ep ->
                                        screen = Screen.Playing(
                                            PlayRequest(
                                                "${s.item.name} S${ep.season}E${ep.episode}",
                                                ep.streamUrl, isLive = false,
                                                continueKey = "ep-${ep.id}", poster = s.item.poster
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

@Composable
private fun SideNav(strings: Strings, current: Screen, onSelect: (Screen) -> Unit) {
    Column(
        modifier = Modifier
            .width(224.dp)
            .fillMaxHeight()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF161410), Color(0xFF0B0B0C), Color(0xFF070708))
                )
            )
            .border(width = 1.dp, color = NuriColors.BorderSoft)
            .padding(horizontal = 18.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("NURI TV", style = GoldTextStyle, fontSize = 32.sp, letterSpacing = 1.sp)
        Text("🖤💛", fontSize = 17.sp)
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(NuriColors.YellowDim, Color.Transparent)
                    )
                )
        )
        Spacer(Modifier.height(12.dp))
        val items = listOf(
            Screen.Home to strings.home,
            Screen.Live to strings.live,
            Screen.Movies to strings.movies,
            Screen.Series to strings.series,
            Screen.Favorites to "★ ${strings.favorites}",
            Screen.Search to "🔍 ${strings.search}",
            Screen.MultiPick to strings.multiView,
            Screen.Settings to strings.settings
        )
        items.forEach { (target, label) ->
            TvButton(
                text = label,
                selected = current == target,
                modifier = Modifier.fillMaxWidth()
            ) { onSelect(target) }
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
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    TvCard(modifier = modifier.width(300.dp), onClick = onClick, onLongClick = onLongClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (channel.logo.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(NuriColors.SurfaceRaised)
                        .border(1.dp, NuriColors.BorderSoft, RoundedCornerShape(14.dp))
                        .padding(7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = channel.logo, contentDescription = null,
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit
                    )
                }
                Spacer(Modifier.width(14.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    (if (isFavorite) "★ " else "") + channel.name,
                    color = NuriColors.TextPrimary, fontSize = 18.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (nowTitle.isNotBlank()) {
                    Text(
                        "${strings.now}: $nowTitle", color = NuriColors.Yellow,
                        fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (nextTitle.isNotBlank()) {
                    Text(
                        "${strings.next}: $nextTitle", color = NuriColors.TextSecondary,
                        fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    channel.categoryName, color = NuriColors.TextMuted,
                    fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (progress != null) {
                    Spacer(Modifier.height(9.dp))
                    NuriProgressBar(progress)
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(
    vm: AppViewModel, strings: Strings,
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
    val recentChannels = recents.mapNotNull { byId[it.channelId] }
    val sports = remember(visible) {
        visible.filter { CategoryFilter.isSports(it.name, it.categoryName) }.take(30)
    }
    val nowByEpg = remember(epg) {
        epg.groupBy { it.channelEpgId }.mapValues { (_, programs) ->
            EpgLogic.nowAndNext(programs).first?.title ?: ""
        }
    }
    val nowProgramByEpg = remember(epg) {
        epg.groupBy { it.channelEpgId }.mapValues { (_, programs) ->
            EpgLogic.nowAndNext(programs).first
        }
    }
    val nextProgramByEpg = remember(epg) {
        epg.groupBy { it.channelEpgId }.mapValues { (_, programs) ->
            EpgLogic.nowAndNext(programs).second
        }
    }
    val hero = favChannels.firstOrNull() ?: sports.firstOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(NuriDimens.ScreenPadding)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScreenTitle(strings.home)
                if (syncing) {
                    Spacer(Modifier.width(18.dp))
                    CircularProgressIndicator(color = NuriColors.Yellow, modifier = Modifier.size(24.dp))
                }
            }
            if (channels.isEmpty() && !syncing) {
                Text(
                    strings.emptyLibrary, color = NuriColors.TextSecondary, fontSize = 18.sp,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
            if (channels.isEmpty() && syncing) {
                Spacer(Modifier.height(22.dp))
                SkeletonRow(cards = 3)
                Spacer(Modifier.height(16.dp))
                SkeletonRow(cards = 3)
            }
        }
        if (hero != null) {
            item {
                Spacer(Modifier.height(20.dp))
                HeroCard(
                    channel = hero,
                    nowTitle = nowByEpg[hero.epgId] ?: "",
                    nowProgram = nowProgramByEpg[hero.epgId],
                    nextTitle = nextProgramByEpg[hero.epgId]?.title ?: "",
                    progress = nowProgramByEpg[hero.epgId].progress(),
                    strings = strings,
                    onClick = { playChannel(hero) },
                    onLongClick = { vm.toggleFavorite(hero) }
                )
            }
        }
        if (favChannels.isNotEmpty()) {
            item { SectionTitle("★ ${strings.favoritesTitle}") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(NuriDimens.CardSpacing), contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(favChannels, key = { it.id }) { ch ->
                        ChannelCard(ch, nowByEpg[ch.epgId] ?: "", true, strings,
                            progress = nowProgramByEpg[ch.epgId].progress(),
                            onClick = { playChannel(ch) },
                            onLongClick = { vm.toggleFavorite(ch) })
                    }
                }
            }
        }
        if (sports.isNotEmpty()) {
            item { SectionTitle("⚽ ${strings.sportsNow}") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(NuriDimens.CardSpacing), contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(sports, key = { it.id }) { ch ->
                        ChannelCard(ch, nowByEpg[ch.epgId] ?: "",
                            favorites.any { it.channelId == ch.id }, strings,
                            progress = nowProgramByEpg[ch.epgId].progress(),
                            onClick = { playChannel(ch) },
                            onLongClick = { vm.toggleFavorite(ch) })
                    }
                }
            }
        }
        if (recentChannels.isNotEmpty()) {
            item { SectionTitle(strings.recent) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(NuriDimens.CardSpacing), contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(recentChannels, key = { it.id }) { ch ->
                        ChannelCard(ch, nowByEpg[ch.epgId] ?: "",
                            favorites.any { it.channelId == ch.id }, strings,
                            progress = nowProgramByEpg[ch.epgId].progress(),
                            onClick = { playChannel(ch) },
                            onLongClick = { vm.toggleFavorite(ch) })
                    }
                }
            }
        }
        if (continueWatching.isNotEmpty()) {
            item { SectionTitle(strings.continueWatching) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(NuriDimens.CardSpacing), contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(continueWatching, key = { it.itemKey }) { item ->
                        TvCard(
                            modifier = Modifier.width(240.dp),
                            onClick = {
                                playContinue(item.itemKey, item.title, item.poster, item.streamUrl, item.positionMs)
                            }
                        ) {
                            Column {
                                if (item.poster.isNotBlank()) {
                                    AsyncImage(item.poster, null,
                                        Modifier.fillMaxWidth().height(124.dp)
                                            .clip(RoundedCornerShape(12.dp)),
                                        contentScale = ContentScale.Crop)
                                    Spacer(Modifier.height(10.dp))
                                }
                                Text(item.title, color = NuriColors.TextPrimary, fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (item.durationMs > 0) {
                                    val pct = (item.positionMs * 100 / item.durationMs).toInt()
                                    Spacer(Modifier.height(9.dp))
                                    NuriProgressBar(item.positionMs.toFloat() / item.durationMs.toFloat())
                                    Spacer(Modifier.height(5.dp))
                                    Text("$pct%", color = NuriColors.Yellow, fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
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
                .padding(horizontal = 26.dp, vertical = 22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (channel.logo.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0x33FFFFFF))
                            .border(1.dp, Color(0x33FFD400), RoundedCornerShape(18.dp))
                            .padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = channel.logo, contentDescription = null,
                            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit
                        )
                    }
                    Spacer(Modifier.width(22.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    LiveBadge()
                    Spacer(Modifier.height(10.dp))
                    Text(
                        nowTitle.ifBlank { channel.name },
                        color = NuriColors.TextPrimary, fontSize = 36.sp,
                        fontWeight = FontWeight.Black, letterSpacing = (-0.4).sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        listOf(channel.name, channel.categoryName)
                            .filter { it.isNotBlank() }.joinToString("  ·  "),
                        color = Color(0xFFE8E0C8), fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    if (progress != null && nowProgram != null) {
                        Spacer(Modifier.height(14.dp))
                        NuriProgressBar(progress, height = 6.dp)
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
                            fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.width(18.dp))
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(32.dp))
                        .background(NuriColors.GoldGradient),
                    contentAlignment = Alignment.Center
                ) {
                    Text("▶", color = Color(0xFF141200), fontSize = 26.sp, fontWeight = FontWeight.Black)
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
    onToggleShowAll: () -> Unit
) {
    val visible = remember(categories, showAll) {
        CategoryFilter.filterByCategoryName(categories, showAll) { it.name }
    }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        item {
            TvButton(strings.allCategories, selected = selectedId == null) { onSelect(null) }
        }
        items(visible, key = { it.id }) { cat ->
            TvButton(cat.name, selected = selectedId == cat.id) { onSelect(cat.id) }
        }
        item {
            // Always last: expands the list to every country, or back to Hebrew only.
            TvButton(
                text = if (showAll) strings.showHebrewOnly else "🌍 ${strings.showAll}",
                selected = showAll,
                dashedBorder = !showAll
            ) { onToggleShowAll() }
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
    val epgByChannel = remember(epg) { epg.groupBy { it.channelEpgId } }

    Column(modifier = Modifier.fillMaxSize().padding(NuriDimens.ScreenPadding)) {
        ScreenTitle(strings.live)
        Text(strings.longPressFavorite, color = NuriColors.TextMuted, fontSize = 14.sp,
            modifier = Modifier.padding(top = 10.dp))
        CategoryRow(liveCats, selectedCat, showAll, strings,
            onSelect = { selectedCat = it },
            onToggleShowAll = { vm.toggleShowAll(); selectedCat = null })
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            items(visibleChannels, key = { it.id }) { ch ->
                val (now, next) = EpgLogic.nowAndNext(epgByChannel[ch.epgId] ?: emptyList())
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
        Text(strings.guide, color = NuriColors.TextSecondary, fontSize = 18.sp,
            modifier = Modifier.padding(top = 10.dp))
        TvButton("▶ ${strings.play}", modifier = Modifier.padding(vertical = 14.dp)) { play() }
        if (loading) {
            SkeletonRow(cards = 1, cardHeight = 72.dp)
            Spacer(Modifier.height(12.dp))
            SkeletonRow(cards = 1, cardHeight = 72.dp)
            Spacer(Modifier.height(12.dp))
            SkeletonRow(cards = 1, cardHeight = 72.dp)
        } else if (programs.isEmpty()) {
            Text(strings.noResults, color = NuriColors.TextSecondary, fontSize = 18.sp)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(programs, key = { it.startMs }) { p ->
                val isNow = p.isNow()
                TvCard(modifier = Modifier.fillMaxWidth(), onClick = { play() }) {
                    Row {
                        Text(
                            "${timeFmt.format(Date(p.startMs))} - ${timeFmt.format(Date(p.endMs))}",
                            color = if (isNow) NuriColors.Yellow else NuriColors.TextSecondary,
                            fontSize = 16.sp, fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(
                                (if (isNow) "● " else "") + p.title,
                                color = NuriColors.TextPrimary, fontSize = 18.sp,
                                fontWeight = if (isNow) FontWeight.Bold else FontWeight.Normal
                            )
                            if (p.description.isNotBlank()) {
                                Text(p.description, color = NuriColors.TextSecondary, fontSize = 14.sp,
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
    val items = remember(vod, showAll, selectedCat, isSeries) {
        val base = vod.filter { it.isSeries == isSeries }
        val filtered = CategoryFilter.filterByCategoryName(base, showAll) { it.categoryName }
        if (selectedCat == null) filtered else filtered.filter { it.categoryId == selectedCat }
    }

    Column(modifier = Modifier.fillMaxSize().padding(NuriDimens.ScreenPadding)) {
        ScreenTitle(if (isSeries) strings.series else strings.movies)
        Spacer(Modifier.height(8.dp))
        CategoryRow(cats, selectedCat, showAll, strings,
            onSelect = { selectedCat = it },
            onToggleShowAll = { vm.toggleShowAll(); selectedCat = null })
        if (items.isEmpty()) {
            Text(strings.emptyLibrary, color = NuriColors.TextSecondary, fontSize = 18.sp)
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(180.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            items(items, key = { it.id }) { item ->
                TvCard(onClick = { if (item.isSeries) openSeries(item) else playMovie(item) }) {
                    Column {
                        if (item.poster.isNotBlank()) {
                            AsyncImage(item.poster, null,
                                Modifier.fillMaxWidth().height(224.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop)
                            Spacer(Modifier.height(10.dp))
                        }
                        Text(item.name, color = NuriColors.TextPrimary, fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (item.rating.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text("★ ${item.rating}", color = NuriColors.Yellow, fontSize = 14.sp,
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
        Text(strings.episodes, color = NuriColors.TextSecondary, fontSize = 18.sp,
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
            Text(strings.noResults, color = NuriColors.TextSecondary, fontSize = 18.sp)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(episodes, key = { it.id }) { ep ->
                TvCard(modifier = Modifier.fillMaxWidth(), onClick = { playEpisode(ep) }) {
                    Text(
                        "${strings.season} ${ep.season} · E${ep.episode} · ${ep.title}",
                        color = NuriColors.TextPrimary, fontSize = 18.sp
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
    val nowByEpg = remember(epg) {
        epg.groupBy { it.channelEpgId }.mapValues { (_, p) ->
            EpgLogic.nowAndNext(p).first?.title ?: ""
        }
    }
    Column(modifier = Modifier.fillMaxSize().padding(NuriDimens.ScreenPadding)) {
        ScreenTitle("★ ${strings.favoritesTitle}")
        Spacer(Modifier.height(8.dp))
        if (favChannels.isEmpty()) {
            Text(strings.noFavorites, color = NuriColors.TextSecondary, fontSize = 18.sp)
        }
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            items(favChannels, key = { it.id }) { ch ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    ChannelCard(ch, nowByEpg[ch.epgId] ?: "", true, strings,
                        modifier = Modifier.weight(1f),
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
    val showAll by vm.showAllCategories.collectAsState()
    var query by remember { mutableStateOf("") }

    val visibleChannels = remember(channels, showAll) {
        CategoryFilter.filterByCategoryName(channels, showAll) { it.categoryName }
    }
    val visibleVod = remember(vod, showAll) {
        CategoryFilter.filterByCategoryName(vod, showAll) { it.categoryName }
    }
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
            Text(strings.noResults, color = NuriColors.TextSecondary, fontSize = 18.sp)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(channelResults, key = { it.id }) { ch ->
                ChannelCard(ch, "", false, strings, modifier = Modifier.fillMaxWidth(),
                    onClick = { playChannel(ch) },
                    onLongClick = { vm.toggleFavorite(ch) })
            }
            items(vodResults, key = { it.id }) { item ->
                TvCard(modifier = Modifier.fillMaxWidth(),
                    onClick = { if (item.isSeries) openSeries(item) else playMovie(item) }) {
                    Text(
                        "${if (item.isSeries) strings.series else strings.movies} · ${item.name}",
                        color = NuriColors.TextPrimary, fontSize = 18.sp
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

    val visible = remember(channels, showAll, favorites) {
        val base = CategoryFilter.filterByCategoryName(channels, showAll) { it.categoryName }
        val favIds = favorites.map { it.channelId }.toSet()
        base.sortedByDescending { it.id in favIds }
    }

    Column(modifier = Modifier.fillMaxSize().padding(NuriDimens.ScreenPadding)) {
        ScreenTitle(strings.multiView)
        Text(strings.multiPick, color = NuriColors.Yellow, fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
        Text(strings.multiHint, color = NuriColors.TextSecondary, fontSize = 15.sp)
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(vertical = 14.dp)
        ) {
            TvButton("${strings.startMulti} (${selected.size})") {
                if (selected.size == 2 || selected.size == 4) start(selected)
            }
            TvButton(strings.remove) { selected = emptyList() }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(visible.take(200), key = { it.id }) { ch ->
                val isSelected = selected.any { it.id == ch.id }
                ChannelCard(
                    ch, if (isSelected) "✓ ${selected.indexOfFirst { it.id == ch.id } + 1}" else "",
                    favorites.any { it.channelId == ch.id }, strings,
                    modifier = Modifier.fillMaxWidth(),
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
}

@Composable
private fun SettingsScreen(vm: AppViewModel, strings: Strings, onDisconnected: () -> Unit) {
    val language by vm.language.collectAsState()
    val buffer by vm.bufferSeconds.collectAsState()
    val syncing by vm.syncing.collectAsState()
    val syncError by vm.syncError.collectAsState()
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
        Text(strings.bufferHint, color = NuriColors.TextSecondary, fontSize = 15.sp)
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
                Text(strings.refreshing, color = NuriColors.TextPrimary, fontSize = 17.sp)
            }
        } else {
            TvButton(strings.refreshContent) {
                message = null
                vm.refresh { ok -> message = if (ok) strings.refreshed else strings.connectionFailed }
            }
        }
        message?.let {
            Text(it, color = NuriColors.Yellow, fontSize = 16.sp, modifier = Modifier.padding(top = 10.dp))
        }
        syncError?.let {
            Text(it, color = NuriColors.Error, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
        }

        Spacer(Modifier.height(32.dp))
        TvButton(strings.disconnect) {
            vm.disconnect()
            onDisconnected()
        }
        Text(
            "Nuri TV 1.0.0 · 🖤💛",
            color = NuriColors.TextSecondary, fontSize = 14.sp,
            modifier = Modifier.padding(top = 20.dp)
        )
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
        modifier = Modifier.fillMaxSize().padding(48.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text("NURI TV 🖤💛", style = GoldTextStyle, fontSize = 48.sp, letterSpacing = 1.sp)
        Spacer(Modifier.height(10.dp))
        Text(strings.setupTitle, color = NuriColors.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(strings.credentialsNote, color = NuriColors.TextSecondary, fontSize = 16.sp,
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
                Text(strings.connecting, color = NuriColors.TextPrimary, fontSize = 18.sp)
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
            Text(strings.connectionFailed, color = NuriColors.Error, fontSize = 18.sp)
        }
    }
}
