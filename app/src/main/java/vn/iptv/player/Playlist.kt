package vn.iptv.player

/** Một nguồn danh sách phát (link hoặc file) kèm link EPG tùy chọn. */
data class Playlist(
    val id: String,
    val name: String,
    val url: String,
    val epgUrl: String = ""
)

data class ParsedPlaylist(
    val channels: List<Channel>,
    /** Link EPG khai báo trong dòng #EXTM3U (url-tvg / x-tvg-url), nếu có. */
    val epgUrl: String?
)
