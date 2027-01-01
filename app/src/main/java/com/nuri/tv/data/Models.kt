package com.nuri.tv.data

enum class SourceKind { XTREAM, M3U, DEMO }

data class Category(
    val id: String,
    val name: String,
    val kind: String // live, vod, series
)

data class Channel(
    val id: String,
    val name: String,
    val categoryId: String,
    val categoryName: String = "",
    val logo: String = "",
    val epgId: String = "",
    val streamUrl: String = "",
    val number: Int = 0
)

data class VodItem(
    val id: String,
    val name: String,
    val categoryId: String,
    val categoryName: String = "",
    val poster: String = "",
    val streamUrl: String = "",
    val extension: String = "mp4",
    val rating: String = "",
    val isSeries: Boolean = false
)

data class Episode(
    val id: String,
    val title: String,
    val season: Int,
    val episode: Int,
    val streamUrl: String,
    val extension: String = "mp4"
)

data class EpgProgram(
    val channelEpgId: String,
    val title: String,
    val description: String = "",
    val startMs: Long,
    val endMs: Long
) {
    fun isNow(now: Long = System.currentTimeMillis()) = now in startMs until endMs
}

object CategoryFilter {
    private val hebrewMarkers = listOf("hebrew", "israel", "עברית", "ישראל", "ישראלי")

    fun isHebrewCategory(name: String): Boolean {
        val n = name.lowercase()
        return hebrewMarkers.any { n.contains(it) }
    }

    /**
     * Default view: only Hebrew/Israel categories (Or's provider groups Israeli
     * content under "Hebrew"). If nothing matches, fall back to everything so
     * the app is never empty because of provider naming.
     */
    fun <T> filterByCategoryName(items: List<T>, showAll: Boolean, name: (T) -> String): List<T> {
        if (showAll) return items
        val filtered = items.filter { isHebrewCategory(name(it)) }
        return if (filtered.isEmpty()) items else filtered
    }

    /** VOD shows everything by default; Hebrew categories first. */
    fun <T> hebrewFirst(items: List<T>, name: (T) -> String): List<T> =
        items.sortedWith(
            compareByDescending<T> { isHebrewCategory(name(it)) }
                .thenBy { name(it).lowercase() }
        )

    fun isSports(name: String, categoryName: String): Boolean {
        val s = (name + " " + categoryName).lowercase()
        return listOf("sport", "ספורט", "football", "כדורגל", "beitar", "בית\"ר", "ביתר")
            .any { s.contains(it) }
    }
}

object EpgLogic {
    fun nowAndNext(programs: List<EpgProgram>, now: Long = System.currentTimeMillis()):
        Pair<EpgProgram?, EpgProgram?> {
        val sorted = programs.sortedBy { it.startMs }
        val current = sorted.firstOrNull { it.isNow(now) }
        val next = sorted.firstOrNull { it.startMs > now }
        return current to next
    }
}

/** Tolerant EPG id/name matching: providers differ in case, spacing and suffixes. */
object EpgMatch {
    fun normalizeId(raw: String): String =
        raw.lowercase().trim().replace(Regex("[\\s_\\-.]+"), "")

    fun normalizeName(raw: String): String =
        raw.lowercase()
            .replace(Regex("\\[[^]]*]"), " ")
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")

    /** Group programs by normalized channel epg id. */
    fun groupByChannel(programs: List<EpgProgram>): Map<String, List<EpgProgram>> =
        programs.groupBy { normalizeId(it.channelEpgId) }

    fun programsFor(
        grouped: Map<String, List<EpgProgram>>,
        channel: Channel
    ): List<EpgProgram> {
        if (channel.epgId.isBlank()) return emptyList()
        return grouped[normalizeId(channel.epgId)] ?: emptyList()
    }

    fun nowNextFor(
        grouped: Map<String, List<EpgProgram>>,
        channel: Channel,
        now: Long = System.currentTimeMillis()
    ): Pair<EpgProgram?, EpgProgram?> = EpgLogic.nowAndNext(programsFor(grouped, channel), now)
}

/** Channel quality variants: "Sport 1 HD" vs "Sport 1 FHD" vs "Sport 1 4K". */
object QualityLogic {
    private val qualityTokens = mapOf(
        "4k" to 2160, "uhd" to 2160, "2160p" to 2160, "2160" to 2160,
        "fhd" to 1080, "1080p" to 1080, "1080" to 1080, "fullhd" to 1080,
        "hd" to 720, "720p" to 720, "720" to 720,
        "sd" to 480, "576p" to 576, "480p" to 480
    )

    fun rankOf(name: String): Int {
        val tokens = name.lowercase().replace(Regex("[^a-z0-9]+"), " ")
            .split(" ").filter { it.isNotBlank() }
        return tokens.mapNotNull { qualityTokens[it] }.maxOrNull() ?: 0
    }

    /** Name with quality markers removed, for same-channel comparison. */
    fun baseName(name: String): String {
        val cleaned = name.lowercase()
            .replace(Regex("\\[[^]]*]"), " ")
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        return cleaned.split(" ")
            .filter { it.isNotBlank() && it !in qualityTokens }
            .joinToString(" ")
    }

    /**
     * Highest-quality other channel with the same base name, only when it is
     * strictly higher than the current channel's named quality. When the
     * current name has no quality marker, only offer FHD or better so we do
     * not suggest a sideways move.
     */
    fun higherQualityVariant(current: Channel, all: List<Channel>): Channel? {
        val base = baseName(current.name)
        if (base.isBlank()) return null
        val currentRank = rankOf(current.name)
        val threshold = if (currentRank == 0) 1080 else currentRank + 1
        return all
            .filter { it.id != current.id && baseName(it.name) == base }
            .filter { rankOf(it.name) >= threshold }
            .maxByOrNull { rankOf(it.name) }
    }

    fun qualityLabel(name: String): String = when (rankOf(name)) {
        2160 -> "4K"
        1080 -> "FHD"
        720 -> "HD"
        576, 480 -> "SD"
        else -> ""
    }
}

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String = ""
)

object UpdateLogic {
    const val VERSION_URL =
        "https://raw.githubusercontent.com/ornuri17/nuri-tv/main/version.json"
    const val DEFAULT_APK_URL =
        "https://github.com/ornuri17/nuri-tv/releases/download/latest/nuri-tv-debug.apk"

    fun isNewer(remote: UpdateInfo, currentVersionCode: Int): Boolean =
        remote.versionCode > currentVersionCode

    /** Minimal tolerant parse of version.json without depending on org.json. */
    fun parse(json: String): UpdateInfo? {
        fun intField(name: String): Int? =
            Regex("\"$name\"\\s*:\\s*(\\d+)").find(json)?.groupValues?.get(1)?.toIntOrNull()
        fun strField(name: String): String =
            Regex("\"$name\"\\s*:\\s*\"([^\"]*)\"").find(json)?.groupValues?.get(1) ?: ""
        val code = intField("versionCode") ?: return null
        return UpdateInfo(
            versionCode = code,
            versionName = strField("versionName"),
            apkUrl = strField("apkUrl").ifBlank { DEFAULT_APK_URL },
            notes = strField("notes")
        )
    }
}
