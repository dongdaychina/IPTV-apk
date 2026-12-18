package vn.iptv.player

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private const val SAMPLE_URL = "https://iptv-org.github.io/iptv/countries/vn.m3u"
private const val SAMPLE_NAME = "iptv-org Việt Nam"

fun fmtTime(ms: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))

@Composable
fun IptvApp(vm: MainViewModel, isTv: Boolean, onPickFile: () -> Unit) {
    var showPlaylists by remember { mutableStateOf(vm.playlists.isEmpty()) }
    var showEdit by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<Playlist?>(null) }
    val gridState = rememberLazyGridState()
    val playing = vm.playing

    if (playing == null) {
        ChannelBrowser(
            vm = vm,
            isTv = isTv,
            gridState = gridState,
            onOpenPlaylists = { showPlaylists = true }
        )
    } else {
        val (now, next) = vm.nowNext(playing)
        PlayerScreen(
            channel = playing,
            isFavorite = playing.url in vm.favorites,
            now = now,
            next = next,
            schedule = vm.programmes(playing),
            nowMs = vm.nowMs,
            onBack = { vm.playing = null },
            onPrev = { vm.zap(-1) },
            onNext = { vm.zap(+1) },
            onToggleFavorite = { vm.toggleFavorite(playing) }
        )
    }

    if (showPlaylists) {
        PlaylistsDialog(
            playlists = vm.playlists,
            activeId = vm.activeId,
            onSelect = {
                vm.selectPlaylist(it.id)
                showPlaylists = false
            },
            onAdd = {
                editTarget = null
                showEdit = true
            },
            onEdit = {
                editTarget = it
                showEdit = true
            },
            onDelete = { vm.deletePlaylist(it.id) },
            onDismiss = { showPlaylists = false }
        )
    }

    if (showEdit) {
        EditPlaylistDialog(
            initial = editTarget,
            pickedUri = vm.pickedUri,
            onPickedConsumed = { vm.pickedUri = null },
            onPickFile = onPickFile,
            onSave = {
                vm.savePlaylist(it)
                showEdit = false
                showPlaylists = false
            },
            onDismiss = { showEdit = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChannelBrowser(
    vm: MainViewModel,
    isTv: Boolean,
    gridState: LazyGridState,
    onOpenPlaylists: () -> Unit
) {
    val pad = if (isTv) 32.dp else 12.dp
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = pad, vertical = if (isTv) 24.dp else 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.LiveTv, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(8.dp))
            Text(
                vm.active?.name ?: "IPTV Player",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { vm.refresh() }) {
                Icon(Icons.Default.Refresh, "Tải lại", tint = MaterialTheme.colorScheme.onBackground)
            }
            IconButton(onClick = onOpenPlaylists) {
                Icon(Icons.Default.VideoLibrary, "Danh sách phát", tint = MaterialTheme.colorScheme.onBackground)
            }
        }

        OutlinedTextField(
            value = vm.query,
            onValueChange = { vm.query = it },
            singleLine = true,
            placeholder = { Text("Tìm kênh…") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val tabs = listOf<String?>(null, GROUP_FAVORITES) + vm.groups
            items(tabs) { g ->
                FilterChip(
                    selected = vm.group == g,
                    onClick = { vm.group = g },
                    label = { Text(g ?: "Tất cả") }
                )
            }
        }

        if (vm.loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        vm.error?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        if (vm.epgLoading) {
            Text(
                "Đang tải EPG…",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        vm.epgMessage?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        if (!vm.loading && vm.error == null && vm.all.isEmpty()) {
            Text(
                "Chưa có kênh nào. Bấm biểu tượng thư viện để thêm hoặc chọn danh sách phát.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp)
            )
        }

        Spacer(Modifier.height(8.dp))

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(if (isTv) 210.dp else 160.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(vm.visible, key = { it.id }) { ch ->
                val now = vm.nowNext(ch).first
                ChannelCard(
                    channel = ch,
                    isFavorite = ch.url in vm.favorites,
                    nowTitle = now?.title,
                    progress = now?.let {
                        ((vm.nowMs - it.start).toFloat() / (it.stop - it.start).coerceAtLeast(1L))
                            .coerceIn(0f, 1f)
                    },
                    onClick = { vm.playing = ch },
                    onLongClick = { vm.toggleFavorite(ch) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChannelCard(
    channel: Channel,
    isFavorite: Boolean,
    nowTitle: String?,
    progress: Float?,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .onFocusChanged { focused = it.isFocused }
            .border(
                width = if (focused) 3.dp else 0.dp,
                color = MaterialTheme.colorScheme.primary,
                shape = shape
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(
            Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.fillMaxWidth().height(72.dp), contentAlignment = Alignment.Center) {
                if (channel.logo != null) {
                    AsyncImage(
                        model = channel.logo,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        Icons.Default.LiveTv, null,
                        modifier = Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isFavorite) {
                    Icon(
                        Icons.Default.Star, "Yêu thích",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.align(Alignment.TopEnd).size(18.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                channel.name,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (nowTitle != null) {
                Text(
                    "▶ $nowTitle",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(3.dp)
                    )
                }
            } else {
                Text(
                    channel.group,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PlaylistsDialog(
    playlists: List<Playlist>,
    activeId: String,
    onSelect: (Playlist) -> Unit,
    onAdd: () -> Unit,
    onEdit: (Playlist) -> Unit,
    onDelete: (Playlist) -> Unit,
    onDismiss: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf<Playlist?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Danh sách phát") },
        text = {
            Column {
                if (playlists.isEmpty()) {
                    Text("Chưa có danh sách nào. Bấm “Thêm danh sách” để bắt đầu.")
                }
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(playlists, key = { it.id }) { p ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(p) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = p.id == activeId, onClick = null)
                            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                                Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    p.url,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (p.epgUrl.isNotBlank()) {
                                    Text(
                                        "EPG: ${p.epgUrl}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { onEdit(p) }) { Icon(Icons.Default.Edit, "Sửa") }
                            IconButton(onClick = { confirmDelete = p }) { Icon(Icons.Default.Delete, "Xóa") }
                        }
                    }
                }
                TextButton(onClick = onAdd) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Thêm danh sách")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Xong") } }
    )

    confirmDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Xóa danh sách?") },
            text = { Text("Xóa “${p.name}” khỏi ứng dụng. File hoặc link gốc không bị ảnh hưởng.") },
            confirmButton = {
                Button(onClick = {
                    onDelete(p)
                    confirmDelete = null
                }) { Text("Xóa") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Hủy") } }
        )
    }
}

@Composable
private fun EditPlaylistDialog(
    initial: Playlist?,
    pickedUri: String?,
    onPickedConsumed: () -> Unit,
    onPickFile: () -> Unit,
    onSave: (Playlist) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var url by remember { mutableStateOf(initial?.url.orEmpty()) }
    var epg by remember { mutableStateOf(initial?.epgUrl.orEmpty()) }

    LaunchedEffect(pickedUri) {
        if (pickedUri != null) {
            url = pickedUri
            onPickedConsumed()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Thêm danh sách" else "Sửa danh sách") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Tên") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    singleLine = true,
                    label = { Text("Link M3U/M3U8 hoặc file") },
                    placeholder = { Text("https://…/playlist.m3u") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = epg,
                    onValueChange = { epg = it },
                    singleLine = true,
                    label = { Text("Link EPG XMLTV (không bắt buộc)") },
                    supportingText = { Text("Để trống sẽ tự dùng link EPG khai báo trong danh sách (nếu có).") },
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = onPickFile) { Text("Chọn file .m3u từ thiết bị") }
                TextButton(onClick = {
                    url = SAMPLE_URL
                    if (name.isBlank()) name = SAMPLE_NAME
                }) { Text("Điền thử danh sách công khai (iptv-org VN)") }
            }
        },
        confirmButton = {
            Button(
                enabled = url.isNotBlank(),
                onClick = {
                    onSave(
                        Playlist(
                            id = initial?.id ?: UUID.randomUUID().toString(),
                            name = name.trim().ifBlank { "Danh sách" },
                            url = url.trim(),
                            epgUrl = epg.trim()
                        )
                    )
                }
            ) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}

/** Lịch phát sóng của một kênh: chương trình đang chiếu và các chương trình sắp tới. */
@Composable
fun ScheduleDialog(
    channelName: String,
    programmes: List<Programme>,
    nowMs: Long,
    onDismiss: () -> Unit
) {
    val upcoming = remember(programmes, nowMs) {
        programmes.filter { it.stop > nowMs }.take(60)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lịch phát sóng · $channelName", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            if (upcoming.isEmpty()) {
                Text("Chưa có dữ liệu EPG cho kênh này. Hãy kiểm tra link EPG trong danh sách phát.")
            } else {
                LazyColumn(
                    state = rememberLazyListState(),
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(upcoming) { p ->
                        ProgrammeRow(p, isNow = nowMs >= p.start && nowMs < p.stop)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng") } }
    )
}

@Composable
private fun ProgrammeRow(p: Programme, isNow: Boolean) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .border(if (focused) 2.dp else 0.dp, MaterialTheme.colorScheme.primary, shape)
            .clickable { }
            .padding(8.dp)
    ) {
        Text(
            "${fmtTime(p.start)} – ${fmtTime(p.stop)}" + if (isNow) "  • Đang chiếu" else "",
            style = MaterialTheme.typography.labelMedium,
            color = if (isNow) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            p.title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        p.desc?.let {
            Text(
                it,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
