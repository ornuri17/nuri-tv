package com.nuri.tv.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Xtream Codes client. Talks only to the provider server the user entered.
 * Stream URLs are built locally; credentials never leave the device except
 * to that server, exactly like every other IPTV player.
 */
class XtreamApi(
    private val server: String,
    private val username: String,
    private val password: String
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val base: String get() = server.trim().trimEnd('/').let {
        if (it.startsWith("http://") || it.startsWith("https://")) it else "http://$it"
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun apiUrl(action: String? = null, extra: String = ""): String {
        val sb = StringBuilder("$base/player_api.php?username=${enc(username)}&password=${enc(password)}")
        if (action != null) sb.append("&action=").append(action)
        if (extra.isNotEmpty()) sb.append(extra)
        return sb.toString()
    }

    fun liveUrl(streamId: String) = "$base/live/${enc(username)}/${enc(password)}/$streamId.m3u8"
    fun movieUrl(streamId: String, ext: String) =
        "$base/movie/${enc(username)}/${enc(password)}/$streamId.$ext"
    fun seriesUrl(episodeId: String, ext: String) =
        "$base/series/${enc(username)}/${enc(password)}/$episodeId.$ext"
    fun xmltvUrl() = "$base/xmltv.php?username=${enc(username)}&password=${enc(password)}"

    private suspend fun getText(url: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url)
            .header("User-Agent", "NuriTV/1.0 (Android TV)")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            resp.body?.string() ?: throw IllegalStateException("Empty response")
        }
    }

    suspend fun authenticate(): Boolean {
        val json = JSONObject(getText(apiUrl()))
        val userInfo = json.optJSONObject("user_info") ?: return false
        return userInfo.optInt("auth", 0) == 1
    }

    /**
     * Some Xtream panels return a JSON object keyed by index instead of an
     * array, especially for huge VOD lists. Accept both shapes.
     */
    private fun toJsonArray(text: String): JSONArray {
        val trimmed = text.trim()
        if (trimmed.startsWith("[")) return JSONArray(trimmed)
        if (trimmed.startsWith("{")) {
            val obj = JSONObject(trimmed)
            val arr = JSONArray()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val v = obj.opt(keys.next())
                if (v is JSONObject) arr.put(v)
            }
            return arr
        }
        return JSONArray()
    }

    private suspend fun categories(action: String, kind: String): List<Category> {
        val arr = toJsonArray(getText(apiUrl(action)))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Category(
                id = "$kind-${o.optString("category_id")}",
                name = o.optString("category_name"),
                kind = kind
            )
        }
    }

    suspend fun liveCategories() = categories("get_live_categories", "live")
    suspend fun vodCategories() = categories("get_vod_categories", "vod")
    suspend fun seriesCategories() = categories("get_series_categories", "series")

    suspend fun liveStreams(categoryNames: Map<String, String>): List<Channel> {
        val arr = toJsonArray(getText(apiUrl("get_live_streams")))
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val streamId = o.optString("stream_id")
            if (streamId.isBlank()) return@mapNotNull null
            val catId = "live-${o.optString("category_id")}"
            Channel(
                id = "live-$streamId",
                name = o.optString("name"),
                categoryId = catId,
                categoryName = categoryNames[catId] ?: "",
                logo = o.optString("stream_icon"),
                epgId = o.optString("epg_channel_id"),
                streamUrl = liveUrl(streamId),
                number = o.optInt("num", i + 1)
            )
        }
    }

    suspend fun vodStreams(categoryNames: Map<String, String>): List<VodItem> {
        val arr = toJsonArray(getText(apiUrl("get_vod_streams")))
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val streamId = o.optString("stream_id")
            if (streamId.isBlank()) return@mapNotNull null
            val ext = o.optString("container_extension").ifBlank { "mp4" }
            val catId = "vod-${o.optString("category_id")}"
            VodItem(
                id = "vod-$streamId",
                name = o.optString("name"),
                categoryId = catId,
                categoryName = categoryNames[catId] ?: "",
                poster = o.optString("stream_icon").ifBlank { o.optString("cover") },
                streamUrl = movieUrl(streamId, ext),
                extension = ext,
                rating = o.optString("rating"),
                isSeries = false
            )
        }
    }

    suspend fun seriesList(categoryNames: Map<String, String>): List<VodItem> {
        val arr = toJsonArray(getText(apiUrl("get_series")))
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val seriesId = o.optString("series_id")
            if (seriesId.isBlank()) return@mapNotNull null
            val catId = "series-${o.optString("category_id")}"
            VodItem(
                id = "series-$seriesId",
                name = o.optString("name"),
                categoryId = catId,
                categoryName = categoryNames[catId] ?: "",
                poster = o.optString("cover"),
                rating = o.optString("rating"),
                isSeries = true
            )
        }
    }

    suspend fun episodes(seriesItemId: String): List<Episode> {
        val seriesId = seriesItemId.removePrefix("series-")
        val json = JSONObject(getText(apiUrl("get_series_info", "&series_id=${enc(seriesId)}")))
        val episodesObj = json.optJSONObject("episodes") ?: return emptyList()
        val result = mutableListOf<Episode>()
        val seasons = episodesObj.keys()
        while (seasons.hasNext()) {
            val seasonKey = seasons.next()
            val arr = episodesObj.optJSONArray(seasonKey) ?: continue
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val epId = o.optString("id")
                if (epId.isBlank()) continue
                val ext = o.optString("container_extension").ifBlank { "mp4" }
                result += Episode(
                    id = epId,
                    title = o.optString("title").ifBlank { "Episode ${o.optInt("episode_num")}" },
                    season = o.optInt("season", seasonKey.toIntOrNull() ?: 1),
                    episode = o.optInt("episode_num", i + 1),
                    streamUrl = seriesUrl(epId, ext),
                    extension = ext
                )
            }
        }
        return result.sortedWith(compareBy({ it.season }, { it.episode }))
    }

    /** Short EPG for one channel; titles/descriptions arrive base64-encoded. */
    suspend fun shortEpg(streamId: String, epgId: String, limit: Int = 12): List<EpgProgram> {
        val id = streamId.removePrefix("live-")
        val json = JSONObject(
            getText(apiUrl("get_short_epg", "&stream_id=${enc(id)}&limit=$limit"))
        )
        val arr = json.optJSONArray("epg_listings") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val start = o.optLong("start_timestamp", 0) * 1000
            val end = o.optLong("stop_timestamp", 0) * 1000
            if (start <= 0 || end <= start) return@mapNotNull null
            EpgProgram(
                channelEpgId = epgId.ifBlank { id },
                title = decodeB64(o.optString("title")),
                description = decodeB64(o.optString("description")),
                startMs = start,
                endMs = end
            )
        }
    }

    private fun decodeB64(s: String): String = try {
        String(Base64.decode(s, Base64.DEFAULT), Charsets.UTF_8)
    } catch (e: Exception) {
        s
    }

    /**
     * Full XMLTV guide, filtered to channels we actually have and to a
     * 48-hour window, so a huge provider guide cannot blow up storage.
     */
    suspend fun xmltvEpg(
        wantedEpgIds: Set<String>,
        wantedNames: Map<String, String> = emptyMap()
    ): List<EpgProgram> {
        val text = getText(xmltvUrl())
        return withContext(Dispatchers.Default) {
            XmltvParser.parse(text, wantedEpgIds, wantedNames = wantedNames)
        }
    }
}

object XmltvParser {
    fun parse(
        text: String,
        wantedEpgIds: Set<String>,
        now: Long = System.currentTimeMillis(),
        wantedNames: Map<String, String> = emptyMap()
    ): List<EpgProgram> {
        // normalized epg id -> original epg id, for tolerant matching
        val byNormalizedId = wantedEpgIds.associateBy { EpgMatch.normalizeId(it) }
        val result = mutableListOf<EpgProgram>()
        val windowStart = now - 6 * 3600_000L
        val windowEnd = now + 48 * 3600_000L
        try {
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(StringReader(text))
            var event = parser.eventType
            var channel = ""
            var start = 0L
            var end = 0L
            var title = ""
            var desc = ""
            var currentTag = ""
            var channelDefId = ""
            val displayNamesByChannelId = mutableMapOf<String, MutableList<String>>()
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        currentTag = parser.name ?: ""
                        if (currentTag == "channel") {
                            channelDefId = parser.getAttributeValue(null, "id") ?: ""
                        }
                        if (currentTag == "programme") {
                            channel = parser.getAttributeValue(null, "channel") ?: ""
                            start = parseXmltvTime(parser.getAttributeValue(null, "start") ?: "")
                            end = parseXmltvTime(parser.getAttributeValue(null, "stop") ?: "")
                            title = ""
                            desc = ""
                        }
                    }
                    XmlPullParser.TEXT -> {
                        val t = parser.text?.trim().orEmpty()
                        if (t.isNotEmpty()) {
                            when (currentTag) {
                                "title" -> title = t
                                "desc" -> desc = t
                                "display-name" -> {
                                    if (channelDefId.isNotEmpty()) {
                                        displayNamesByChannelId
                                            .getOrPut(channelDefId) { mutableListOf() }
                                            .add(EpgMatch.normalizeName(t))
                                    }
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "programme") {
                            // Resolve to one of our channels' epg ids: exact,
                            // normalized, or via the XMLTV display-name.
                            val resolved = when {
                                wantedEpgIds.isEmpty() -> channel
                                channel in wantedEpgIds -> channel
                                byNormalizedId.containsKey(EpgMatch.normalizeId(channel)) ->
                                    byNormalizedId.getValue(EpgMatch.normalizeId(channel))
                                else -> {
                                    displayNamesByChannelId[channel]
                                        ?.firstNotNullOfOrNull { wantedNames[it] }
                                }
                            }
                            if (!resolved.isNullOrEmpty() &&
                                end > windowStart && start < windowEnd && end > start
                            ) {
                                result += EpgProgram(resolved, title, desc, start, end)
                            }
                        }
                        currentTag = ""
                    }
                }
                event = parser.next()
            }
        } catch (e: Exception) {
            // Partial guide is fine; short EPG still works per channel.
        }
        return result
    }

    /** XMLTV time: yyyyMMddHHmmss +0000 */
    fun parseXmltvTime(raw: String): Long {
        val trimmed = raw.trim()
        if (trimmed.length < 14) return 0L
        return try {
            val fmt = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US)
            val normalized = if (trimmed.contains(" ")) trimmed else "$trimmed +0000"
            fmt.parse(normalized)?.time ?: 0L
        } catch (e: Exception) {
            try {
                val fmt = SimpleDateFormat("yyyyMMddHHmmss", Locale.US)
                fmt.parse(trimmed.take(14))?.time ?: 0L
            } catch (e2: Exception) {
                0L
            }
        }
    }
}
