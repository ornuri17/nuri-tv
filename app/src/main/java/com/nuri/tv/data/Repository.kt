package com.nuri.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class Repository(
    private val dao: NuriDao,
    private val settings: SettingsStore
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun xtream(): XtreamApi? =
        if (settings.hasXtream) XtreamApi(settings.server, settings.username, settings.password)
        else null

    /** Full refresh into the Room cache. UI reads only from cache. */
    suspend fun syncAll(): String {
        return when {
            settings.sourceKind == SourceKind.DEMO -> { loadDemo(); "demo" }
            settings.hasXtream -> { syncXtream(); "xtream" }
            settings.hasM3u -> { syncM3u(settings.m3uUrl); "m3u" }
            else -> throw IllegalStateException("No connection configured")
        }
    }

    private suspend fun syncXtream() {
        val api = xtream() ?: throw IllegalStateException("Xtream not configured")
        if (!api.authenticate()) throw IllegalStateException("Authentication failed")

        val liveCats = runCatching { api.liveCategories() }.getOrDefault(emptyList())
        val vodCats = runCatching { api.vodCategories() }.getOrDefault(emptyList())
        val seriesCats = runCatching { api.seriesCategories() }.getOrDefault(emptyList())
        val allCats = liveCats + vodCats + seriesCats
        val catNames = allCats.associate { it.id to it.name }

        val channels = api.liveStreams(catNames)
        val movies = runCatching { api.vodStreams(catNames) }.getOrDefault(emptyList())
        val series = runCatching { api.seriesList(catNames) }.getOrDefault(emptyList())

        dao.clearCategories()
        dao.clearChannels()
        dao.clearVod()
        dao.upsertCategories(allCats.map { CategoryEntity.of(it) })
        channels.chunked(500).forEach { chunk ->
            dao.upsertChannels(chunk.map { ChannelEntity.of(it) })
        }
        (movies + series).chunked(500).forEach { chunk ->
            dao.upsertVod(chunk.map { VodEntity.of(it) })
        }
        syncEpg(api, channels)
    }

    private suspend fun syncEpg(api: XtreamApi, channels: List<Channel>) {
        val wanted = channels.map { it.epgId }.filter { it.isNotBlank() }.toSet()
        val programs = runCatching { api.xmltvEpg(wanted) }.getOrDefault(emptyList())
        if (programs.isNotEmpty()) {
            programs.chunked(500).forEach { chunk ->
                dao.upsertEpg(chunk.map { EpgEntity.of(it) })
            }
        }
        dao.pruneEpg(System.currentTimeMillis() - 12 * 3600_000L)
    }

    private suspend fun syncM3u(url: String) {
        val text = withContext(Dispatchers.IO) {
            val req = Request.Builder().url(url)
                .header("User-Agent", "NuriTV/1.0 (Android TV)")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                resp.body?.string() ?: throw IllegalStateException("Empty playlist")
            }
        }
        val result = M3uParser.parse(text)
        dao.clearCategories()
        dao.clearChannels()
        dao.clearVod()
        dao.upsertCategories(result.categories.map { CategoryEntity.of(it) })
        result.channels.chunked(500).forEach { chunk ->
            dao.upsertChannels(chunk.map { ChannelEntity.of(it) })
        }
        if (result.epgUrl.isNotBlank()) {
            val wanted = result.channels.map { it.epgId }.filter { it.isNotBlank() }.toSet()
            val epgText = runCatching {
                withContext(Dispatchers.IO) {
                    val req = Request.Builder().url(result.epgUrl).build()
                    http.newCall(req).execute().use { it.body?.string() ?: "" }
                }
            }.getOrDefault("")
            if (epgText.isNotBlank()) {
                val programs = XmltvParser.parse(epgText, wanted)
                programs.chunked(500).forEach { chunk ->
                    dao.upsertEpg(chunk.map { EpgEntity.of(it) })
                }
            }
        }
    }

    /** Local mock data so the UI can be explored without any account. */
    private suspend fun loadDemo() {
        val now = System.currentTimeMillis()
        val cats = listOf(
            Category("live-demo-sport", "Hebrew | Sport", "live"),
            Category("live-demo-general", "Hebrew | General", "live"),
            Category("vod-demo", "Hebrew | Movies", "vod")
        )
        val sample = "https://devstreaming-cdn.apple.com/videos/streaming/examples/" +
            "img_bipbop_adv_example_fmp4/master.m3u8"
        val channels = listOf(
            Channel("live-demo-1", "Demo Sport 1", cats[0].id, cats[0].name, "", "demo1", sample, 1),
            Channel("live-demo-2", "Demo Sport 2", cats[0].id, cats[0].name, "", "demo2", sample, 2),
            Channel("live-demo-3", "Demo Sport 3", cats[0].id, cats[0].name, "", "demo3", sample, 3),
            Channel("live-demo-4", "Demo Sport 4", cats[0].id, cats[0].name, "", "demo4", sample, 4),
            Channel("live-demo-5", "Demo General", cats[1].id, cats[1].name, "", "demo5", sample, 5)
        )
        val epg = channels.flatMap { ch ->
            listOf(
                EpgProgram(ch.epgId, "Demo match: Beitar vs The Rest", "", now - 1800_000, now + 3600_000),
                EpgProgram(ch.epgId, "Demo studio show", "", now + 3600_000, now + 7200_000),
                EpgProgram(ch.epgId, "Demo highlights", "", now + 7200_000, now + 10800_000)
            )
        }
        dao.clearCategories()
        dao.clearChannels()
        dao.clearVod()
        dao.upsertCategories(cats.map { CategoryEntity.of(it) })
        dao.upsertChannels(channels.map { ChannelEntity.of(it) })
        dao.upsertEpg(epg.map { EpgEntity.of(it) })
    }
}
