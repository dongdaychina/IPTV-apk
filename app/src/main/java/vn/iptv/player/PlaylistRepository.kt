package vn.iptv.player

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

class PlaylistRepository(private val ctx: Context) {

    private val prefs = ctx.getSharedPreferences("iptv", Context.MODE_PRIVATE)

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val epgClient = client.newBuilder()
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    var playlists: List<Playlist>
        get() {
            val s = prefs.getString("playlists_json", null) ?: return emptyList()
            return runCatching {
                val arr = JSONArray(s)
                (0 until arr.length()).map {
                    val o = arr.getJSONObject(it)
                    Playlist(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        url = o.getString("url"),
                        epgUrl = o.optString("epg", "")
                    )
                }
            }.getOrDefault(emptyList())
        }
        set(v) {
            val arr = JSONArray()
            v.forEach {
                arr.put(
                    JSONObject()
                        .put("id", it.id)
                        .put("name", it.name)
                        .put("url", it.url)
                        .put("epg", it.epgUrl)
                )
            }
            prefs.edit().putString("playlists_json", arr.toString()).apply()
        }

    var activeId: String
        get() = prefs.getString("active", "") ?: ""
        set(v) = prefs.edit().putString("active", v).apply()

    var favorites: Set<String>
        get() = prefs.getStringSet("fav", emptySet()) ?: emptySet()
        set(v) = prefs.edit().putStringSet("fav", HashSet(v)).apply()

    init {
        // Chuyển từ bản cũ (1 nguồn duy nhất) sang danh sách nhiều nguồn.
        // Đặt SAU các khai báo playlists/activeId để Kotlin cho phép dùng.
        if (!prefs.contains("playlists_json")) {
            val old = prefs.getString("source", "").orEmpty()
            if (old.isNotBlank()) {
                val p = Playlist(UUID.randomUUID().toString(), "Danh sách 1", old)
                playlists = listOf(p)
                activeId = p.id
            }
        }
    }

    private fun cacheFile(id: String) = File(ctx.filesDir, "playlist_$id.m3u")
    private fun epgFile(id: String) = File(ctx.filesDir, "epg_$id.bin")

    fun deleteCaches(id: String) {
        cacheFile(id).delete()
        epgFile(id).delete()
        prefs.edit().remove("cache_src_$id").remove("epg_src_$id").apply()
    }

    /** Tải danh sách kênh; nếu mạng lỗi thì dùng bản cache của đúng nguồn đó. */
    suspend fun load(p: Playlist): Result<ParsedPlaylist> = withContext(Dispatchers.IO) {
        runCatching {
            val file = cacheFile(p.id)
            val text = try {
                fetchText(p.url).also {
                    file.writeText(it)
                    prefs.edit().putString("cache_src_${p.id}", p.url).apply()
                }
            } catch (e: Exception) {
                if (file.exists() && prefs.getString("cache_src_${p.id}", null) == p.url) {
                    file.readText()
                } else throw e
            }
            val parsed = M3uParser.parse(text)
            require(parsed.channels.isNotEmpty()) { "Không tìm thấy kênh nào trong danh sách" }
            parsed
        }
    }

    /** Tải EPG (XMLTV, có thể .gz), cache 6 giờ, rồi lọc theo các kênh của danh sách. */
    suspend fun loadEpg(
        playlistId: String,
        url: String,
        channels: List<Channel>
    ): Result<EpgStore> = withContext(Dispatchers.IO) {
        runCatching {
            val file = epgFile(playlistId)
            val sameSource = prefs.getString("epg_src_$playlistId", null) == url
            val fresh = file.exists() && sameSource &&
                System.currentTimeMillis() - file.lastModified() < 6 * 3_600_000L
            if (!fresh) {
                try {
                    downloadTo(url, file)
                    prefs.edit().putString("epg_src_$playlistId", url).apply()
                } catch (e: Exception) {
                    if (!(file.exists() && sameSource)) throw e
                }
            }
            val tvgIds = channels.mapNotNull { it.tvgId?.lowercase() }.toSet()
            val names = channels.map { EpgText.norm(it.name) }.toSet()
            file.inputStream().buffered().use { raw ->
                EpgParser.parse(maybeGunzip(raw), tvgIds, names, System.currentTimeMillis())
            }
        }
    }

    private fun maybeGunzip(input: BufferedInputStream): InputStream {
        input.mark(2)
        val b0 = input.read()
        val b1 = input.read()
        input.reset()
        return if (b0 == 0x1f && b1 == 0x8b) GZIPInputStream(input) else input
    }

    private fun isLocal(src: String) = src.startsWith("content://") || src.startsWith("file://")

    private fun fetchText(src: String): String {
        if (isLocal(src)) {
            val stream = ctx.contentResolver.openInputStream(Uri.parse(src))
                ?: throw IOException("Không mở được file")
            return stream.bufferedReader().use { it.readText() }
        }
        client.newCall(request(src)).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Lỗi máy chủ: HTTP ${resp.code}")
            return resp.body?.string() ?: throw IOException("Phản hồi rỗng")
        }
    }

    private fun downloadTo(src: String, dest: File) {
        val tmp = File(dest.path + ".tmp")
        if (isLocal(src)) {
            val stream = ctx.contentResolver.openInputStream(Uri.parse(src))
                ?: throw IOException("Không mở được file EPG")
            stream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
        } else {
            epgClient.newCall(request(src)).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Lỗi máy chủ EPG: HTTP ${resp.code}")
                val body = resp.body ?: throw IOException("Phản hồi EPG rỗng")
                body.byteStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
            }
        }
        dest.delete()
        if (!tmp.renameTo(dest)) throw IOException("Không lưu được cache EPG")
    }

    private fun request(url: String) = Request.Builder()
        .url(url)
        .header("User-Agent", "Mozilla/5.0 (Linux; Android) IPTVPlayer/1.0")
        .build()
}
