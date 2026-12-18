package vn.iptv.player

import android.app.Application
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val GROUP_FAVORITES = "★ Yêu thích"

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = PlaylistRepository(app)
    private var loadJob: Job? = null
    private var epgJob: Job? = null

    // --- Danh sách phát ---
    var playlists by mutableStateOf(repo.playlists)
        private set
    var activeId by mutableStateOf(repo.activeId)
        private set
    val active: Playlist? get() = playlists.firstOrNull { it.id == activeId }

    // --- Kênh ---
    var all by mutableStateOf<List<Channel>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var favorites by mutableStateOf(repo.favorites)
        private set

    /** null = tất cả kênh */
    var group by mutableStateOf<String?>(null)
    var query by mutableStateOf("")
    var playing by mutableStateOf<Channel?>(null)

    /** File vừa chọn từ bộ nhớ, để hộp thoại thêm/sửa danh sách lấy dùng. */
    var pickedUri by mutableStateOf<String?>(null)

    // --- EPG ---
    var epg by mutableStateOf<EpgStore?>(null)
        private set
    var epgLoading by mutableStateOf(false)
        private set
    var epgMessage by mutableStateOf<String?>(null)
        private set
    var nowMs by mutableStateOf(System.currentTimeMillis())
        private set

    val groups by derivedStateOf { all.map { it.group }.distinct() }

    val visible by derivedStateOf {
        val q = query.trim()
        all.filter { ch ->
            val inGroup = when (group) {
                null -> true
                GROUP_FAVORITES -> ch.url in favorites
                else -> ch.group == group
            }
            inGroup && (q.isEmpty() || ch.name.contains(q, ignoreCase = true))
        }
    }

    init {
        viewModelScope.launch {
            while (true) {
                delay(30_000)
                nowMs = System.currentTimeMillis()
            }
        }
        if (active == null && playlists.isNotEmpty()) {
            selectPlaylist(playlists.first().id)
        } else if (active != null) {
            refresh()
        }
    }

    fun selectPlaylist(id: String) {
        activeId = id
        repo.activeId = id
        group = null
        all = emptyList()
        error = null
        epg = null
        epgMessage = null
        refresh()
    }

    fun savePlaylist(p: Playlist) {
        val old = playlists.firstOrNull { it.id == p.id }
        playlists = if (old != null) playlists.map { if (it.id == p.id) p else it } else playlists + p
        repo.playlists = playlists
        when {
            old == null -> selectPlaylist(p.id)
            p.id == activeId && (old.url != p.url || old.epgUrl != p.epgUrl) -> refresh()
        }
    }

    fun deletePlaylist(id: String) {
        playlists = playlists.filterNot { it.id == id }
        repo.playlists = playlists
        repo.deleteCaches(id)
        if (id == activeId) {
            val next = playlists.firstOrNull()
            if (next != null) {
                selectPlaylist(next.id)
            } else {
                loadJob?.cancel()
                epgJob?.cancel()
                activeId = ""
                repo.activeId = ""
                all = emptyList()
                epg = null
                epgMessage = null
                loading = false
                epgLoading = false
                error = null
                playing = null
            }
        }
    }

    fun refresh() {
        val p = active ?: return
        loadJob?.cancel()
        epgJob?.cancel()
        loadJob = viewModelScope.launch {
            loading = true
            error = null
            val result = repo.load(p)
            if (activeId != p.id) return@launch
            result
                .onSuccess {
                    all = it.channels
                    loadEpg(p, it.epgUrl)
                }
                .onFailure { error = it.message ?: "Không tải được danh sách" }
            loading = false
        }
    }

    private fun loadEpg(p: Playlist, headerUrl: String?) {
        epgJob?.cancel()
        epg = null
        epgMessage = null
        val url = p.epgUrl.ifBlank { headerUrl.orEmpty() }
        if (url.isBlank()) return
        val channels = all
        epgJob = viewModelScope.launch {
            epgLoading = true
            val result = repo.loadEpg(p.id, url, channels)
            if (activeId != p.id) return@launch
            result
                .onSuccess {
                    epg = it
                    epgMessage = if (it.isEmpty) "EPG không có dữ liệu khớp với các kênh này" else null
                }
                .onFailure { epgMessage = "Không tải được EPG: ${it.message ?: "lỗi không rõ"}" }
            epgLoading = false
        }
    }

    fun toggleFavorite(ch: Channel) {
        favorites = if (ch.url in favorites) favorites - ch.url else favorites + ch.url
        repo.favorites = favorites
    }

    fun nowNext(ch: Channel): Pair<Programme?, Programme?> =
        epg?.nowNext(ch, nowMs) ?: (null to null)

    fun programmes(ch: Channel): List<Programme> = epg?.forChannel(ch) ?: emptyList()

    /** Chuyển kênh trong danh sách đang hiển thị (delta = +1 / -1). */
    fun zap(delta: Int) {
        val list = visible
        val i = list.indexOfFirst { it.url == playing?.url }
        if (i < 0 || list.isEmpty()) return
        playing = list[(i + delta + list.size) % list.size]
    }
}
