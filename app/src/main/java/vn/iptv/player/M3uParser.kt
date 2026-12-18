package vn.iptv.player

/** Phân tích danh sách phát M3U / M3U8 (định dạng IPTV phổ biến). */
object M3uParser {
    private val attrRegex = Regex("""([\w-]+)="([^"]*)"""")
    const val DEFAULT_GROUP = "Khác"

    fun parse(text: String): ParsedPlaylist {
        val out = ArrayList<Channel>()
        var epgUrl: String? = null
        var name: String? = null
        var logo: String? = null
        var group = ""
        var tvgId: String? = null

        for (raw in text.lineSequence()) {
            val line = raw.trim()
            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> {
                    val attrs = attrRegex.findAll(line)
                        .associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    epgUrl = (attrs["url-tvg"] ?: attrs["x-tvg-url"])
                        ?.split(',')?.firstOrNull()?.trim()?.ifBlank { null }
                }
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val attrs = attrRegex.findAll(line)
                        .associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    logo = attrs["tvg-logo"]?.ifBlank { null }
                    group = attrs["group-title"]?.trim().orEmpty()
                    tvgId = attrs["tvg-id"]?.ifBlank { null }
                    name = line.substringAfterLast(',', "").trim()
                        .ifBlank { attrs["tvg-name"] }
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    if (group.isBlank()) group = line.substringAfter(':').trim()
                }
                line.isEmpty() || line.startsWith("#") -> Unit
                line.contains("://") -> {
                    out += Channel(
                        id = out.size.toString(),
                        name = name?.takeIf { it.isNotBlank() } ?: line.substringAfterLast('/'),
                        url = line,
                        logo = logo,
                        group = group.ifBlank { DEFAULT_GROUP },
                        tvgId = tvgId
                    )
                    name = null; logo = null; group = ""; tvgId = null
                }
            }
        }
        return ParsedPlaylist(out, epgUrl)
    }
}
