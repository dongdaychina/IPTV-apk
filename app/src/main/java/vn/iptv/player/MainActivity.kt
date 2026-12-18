package vn.iptv.player

import android.app.UiModeManager
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            // Một số nhà cung cấp file không cho giữ quyền lâu dài; bỏ qua lỗi đó.
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            vm.pickedUri = uri.toString()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uiMode = getSystemService(UI_MODE_SERVICE) as UiModeManager
        val isTv = uiMode.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION

        setContent {
            IptvTheme {
                IptvApp(vm = vm, isTv = isTv, onPickFile = { pickFile.launch(arrayOf("*/*")) })
            }
        }
    }

    /** Phím CH+/CH- (hoặc Page Up/Down) trên remote để đổi kênh khi đang xem. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (vm.playing != null && event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> { vm.zap(+1); return true }
                KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> { vm.zap(-1); return true }
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
