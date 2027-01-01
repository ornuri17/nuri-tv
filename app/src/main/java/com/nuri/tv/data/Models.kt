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
