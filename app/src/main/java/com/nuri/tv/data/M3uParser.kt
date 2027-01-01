package com.nuri.tv.data

data class M3uResult(
    val channels: List<Channel>,
    val categories: List<Category>,
    val epgUrl: String = ""
)

object M3uParser {
    private val attrRegex = Regex("""([\w-]+)="([^"]*)"""")

    fun parse(text: String): M3uResult {
        val channels = mutableListOf<Channel>()
        var epgUrl = ""
        var pending: Map<String, String> = emptyMap()
        var pendingName = ""
        var index = 0

        for (raw in text.lineSequence()) {
            val line = raw.trim()
            when {
                line.startsWith("#EXTM3U") -> {
                    val attrs = attrRegex.findAll(line).associate { it.groupValues[1] to it.groupValues[2] }
                    epgUrl = attrs["x-tvg-url"] ?: attrs["url-tvg"] ?: ""
                }
                line.startsWith("#EXTINF") -> {
                    pending = attrRegex.findAll(line).associate { it.groupValues[1] to it.groupValues[2] }
                    pendingName = line.substringAfterLast(',').trim()
                }
                line.isNotEmpty() && !line.startsWith("#") -> {
                    index++
                    val group = pending["group-title"]?.ifBlank { "Live" } ?: "Live"
                    val name = pendingName.ifBlank { pending["tvg-name"] ?: "Channel $index" }
                    channels += Channel(
                        id = "m3u-$index",
                        name = name,
                        categoryId = "m3u-cat-$group",
                        categoryName = group,
                        logo = pending["tvg-logo"] ?: "",
                        epgId = pending["tvg-id"] ?: "",
                        streamUrl = line,
                        number = index
                    )
                    pending = emptyMap()
                    pendingName = ""
                }
            }
        }
        val categories = channels.map { it.categoryName }.distinct()
            .map { Category(id = "m3u-cat-$it", name = it, kind = "live") }
        return M3uResult(channels, categories, epgUrl)
    }
}
