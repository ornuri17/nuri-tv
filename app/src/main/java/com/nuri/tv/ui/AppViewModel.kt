package com.nuri.tv.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nuri.tv.data.Category
import com.nuri.tv.data.Channel
import com.nuri.tv.data.ContinueEntity
import com.nuri.tv.data.EpgProgram
import com.nuri.tv.data.Episode
import com.nuri.tv.data.FavoriteEntity
import com.nuri.tv.data.NuriDb
import com.nuri.tv.data.RecentEntity
import com.nuri.tv.data.Repository
import com.nuri.tv.data.SettingsStore
import com.nuri.tv.data.SourceKind
import com.nuri.tv.data.VodItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val settings = SettingsStore(app)
    private val dao = NuriDb.get(app).dao()
    private val repo = Repository(dao, settings)

    val language = MutableStateFlow(settings.language)
    val bufferSeconds = MutableStateFlow(settings.bufferSeconds)
    /** Session-only: Hebrew categories by default; "Show all" at the end of
     *  the category list expands to every country. Not a settings toggle. */
    val showAllCategories = MutableStateFlow(false)
    val syncing = MutableStateFlow(false)
    val syncError = MutableStateFlow<String?>(null)
    val syncMessage = MutableStateFlow<String?>(null)
    val syncSummary = MutableStateFlow("")
    val updates = UpdateManager(app)

    val categories: StateFlow<List<Category>> = dao.categories()
        .map { list -> list.map { it.toModel() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val channels: StateFlow<List<Channel>> = dao.channels()
        .map { list -> list.map { it.toModel() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val vod: StateFlow<List<VodItem>> = dao.vod()
        .map { list -> list.map { it.toModel() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favorites: StateFlow<List<FavoriteEntity>> = dao.favorites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recents: StateFlow<List<RecentEntity>> = dao.recents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val continueWatching: StateFlow<List<ContinueEntity>> = dao.continueWatching()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val epg: StateFlow<List<EpgProgram>> = dao.epgWindow(
        System.currentTimeMillis() - 6 * 3600_000L,
        System.currentTimeMillis() + 48 * 3600_000L
    ).map { list -> list.map { it.toModel() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        if (settings.isConfigured) refresh(silent = true)
    }

    fun refresh(silent: Boolean = false, onDone: ((Boolean) -> Unit)? = null) {
        if (syncing.value) return
        syncing.value = true
        if (!silent) syncError.value = null
        viewModelScope.launch {
            try {
                repo.syncAll()
                syncSummary.value = repo.lastSyncSummary
                syncMessage.value = "ok"
                onDone?.invoke(true)
            } catch (e: Exception) {
                syncError.value = e.message ?: "sync failed"
                onDone?.invoke(false)
            } finally {
                syncing.value = false
            }
        }
    }

    fun connectXtream(server: String, user: String, pass: String, m3u: String, onDone: (Boolean) -> Unit) {
        settings.server = server
        settings.username = user
        settings.password = pass
        settings.m3uUrl = m3u
        settings.sourceKind = SourceKind.XTREAM
        refresh(onDone = onDone)
    }

    fun connectM3u(m3u: String, onDone: (Boolean) -> Unit) {
        settings.m3uUrl = m3u
        settings.sourceKind = SourceKind.M3U
        refresh(onDone = onDone)
    }

    fun useDemo(onDone: (Boolean) -> Unit) {
        settings.sourceKind = SourceKind.DEMO
        refresh(onDone = onDone)
    }

    fun disconnect() {
        settings.clearConnection()
        showAllCategories.value = false
    }

    fun setLanguage(lang: String) {
        settings.language = lang
        language.value = lang
    }

    fun setBuffer(seconds: Int) {
        settings.bufferSeconds = seconds
        bufferSeconds.value = seconds
    }

    fun checkForUpdates() {
        viewModelScope.launch { updates.check() }
    }

    fun downloadUpdate() {
        val info = when (val st = updates.state.value) {
            is UpdateState.Available -> st.info
            is UpdateState.NeedsInstallPermission -> st.info
            else -> return
        }
        viewModelScope.launch { updates.downloadAndInstall(info) }
    }

    fun toggleShowAll() {
        showAllCategories.value = !showAllCategories.value
    }

    fun toggleFavorite(channel: Channel) {
        viewModelScope.launch {
            val current = favorites.value
            if (current.any { it.channelId == channel.id }) {
                dao.deleteFavorite(channel.id)
            } else {
                dao.upsertFavorite(FavoriteEntity(channel.id, dao.maxFavoriteOrder() + 1))
            }
        }
    }

    fun moveFavorite(channelId: String, delta: Int) {
        viewModelScope.launch {
            val list = favorites.value.toMutableList()
            val idx = list.indexOfFirst { it.channelId == channelId }
            val target = idx + delta
            if (idx < 0 || target !in list.indices) return@launch
            val tmp = list[idx]
            list[idx] = list[target]
            list[target] = tmp
            list.forEachIndexed { i, fav ->
                dao.upsertFavorite(fav.copy(sortOrder = i))
            }
        }
    }

    fun markRecent(channel: Channel) {
        viewModelScope.launch {
            dao.upsertRecent(RecentEntity(channel.id))
        }
    }

    fun saveProgress(key: String, title: String, poster: String, url: String, pos: Long, dur: Long) {
        if (pos < 10_000) return
        viewModelScope.launch {
            if (dur > 0 && pos > dur - 30_000) {
                dao.deleteContinue(key)
            } else {
                dao.upsertContinue(ContinueEntity(key, title, poster, url, pos, dur))
            }
        }
    }

    suspend fun episodesFor(series: VodItem): List<Episode> {
        val api = repo.xtream() ?: return emptyList()
        return runCatching { api.episodes(series.id) }.getOrDefault(emptyList())
    }

    suspend fun guideFor(channel: Channel): List<EpgProgram> {
        val cached = dao.epgForChannel(channel.epgId, System.currentTimeMillis() - 3600_000L)
            .map { it.toModel() }
        val now = System.currentTimeMillis()
        // Cached guide without a currently-airing programme is stale or
        // mismatched; try the provider's short EPG before giving up.
        if (cached.any { it.startMs <= now && it.endMs > now }) return cached
        val api = repo.xtream() ?: return emptyList()
        val fetched = runCatching { api.shortEpg(channel.id, channel.epgId) }
            .getOrDefault(emptyList())
        if (fetched.isNotEmpty()) {
            dao.upsertEpg(fetched.map { com.nuri.tv.data.EpgEntity.of(it) })
            return fetched
        }
        return cached
    }
}
