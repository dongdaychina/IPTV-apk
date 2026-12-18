package vn.iptv.player

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class Programme(
    val start: Long,
    val stop: Long,
    val title: String,
    val desc: String?
)

object EpgText {
    private val strip = Regex("[^\\p{L}\\p{N}]")

    /** Chuẩn hóa tên kênh để so khớp (bỏ khoảng trắng, dấu câu, không phân biệt hoa thường). */
    fun norm(s: String): String = s.lowercase().replace(strip, "")
}

/** Dữ liệu EPG đã lọc theo các kênh của danh sách phát hiện tại. */
class EpgStore(
    private val data: Map<String, List<Programme>>,
    private val nameToId: Map<String, String>
) {
    val isEmpty: Boolean get() = data.isEmpty()

    fun forChannel(ch: Channel): List<Programme> {
        ch.tvgId?.lowercase()?.let { id -> data[id]?.let { return it } }
        nameToId[EpgText.norm(ch.name)]?.let { id -> data[id]?.let { return it } }
        return emptyList()
    }

    /** (đang chiếu, kế tiếp) tại thời điểm [now]. */
    fun nowNext(ch: Channel, now: Long): Pair<Programme?, Programme?> {
        val list = forChannel(ch)
        if (list.isEmpty()) return null to null
        val i = list.indexOfFirst { now >= it.start && now < it.stop }
        return if (i >= 0) list[i] to list.getOrNull(i + 1)
        else null to list.firstOrNull { it.start >= now }
    }
}

/** Đọc XMLTV theo luồng, chỉ giữ chương trình của kênh cần dùng trong cửa sổ thời gian gần. */
object EpgParser {

    fun parse(input: InputStream, tvgIds: Set<String>, names: Set<String>, now: Long): EpgStore {
        val parser = Xml.newPullParser()
        parser.setInput(input, null)

        val fmtTz = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US)
        val fmtUtc = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        fun parseTime(s: String?): Long {
            if (s == null) return -1L
            var t = s.trim()
            return try {
                if (t.length > 14) {
                    if (t[14] != ' ') t = t.substring(0, 14) + " " + t.substring(14)
                    fmtTz.parse(t)?.time ?: -1L
                } else {
                    fmtUtc.parse(t)?.time ?: -1L
                }
            } catch (e: ParseException) {
                -1L
            }
        }

        val minStop = now - 2 * 3_600_000L
        val maxStart = now + 48 * 3_600_000L

        val wanted = HashSet<String>()
        val nameToId = HashMap<String, String>()
        val data = HashMap<String, MutableList<Programme>>()

        var chanId: String? = null
        val chanNames = ArrayList<String>()

        var inProg = false
        var pStart = -1L
        var pStop = -1L
        var pChan = ""
        var pTitle: String? = null
        var pDesc: String? = null

        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "channel" -> {
                        chanId = parser.getAttributeValue(null, "id")?.lowercase()
                        chanNames.clear()
                    }
                    "display-name" -> {
                        if (chanId != null) chanNames.add(parser.nextText())
                    }
                    "programme" -> {
                        inProg = true
                        pStart = parseTime(parser.getAttributeValue(null, "start"))
                        pStop = parseTime(parser.getAttributeValue(null, "stop"))
                        pChan = parser.getAttributeValue(null, "channel")?.lowercase().orEmpty()
                        pTitle = null
                        pDesc = null
                    }
                    "title" -> {
                        if (inProg && pTitle == null) pTitle = parser.nextText()
                    }
                    "desc" -> {
                        if (inProg && pDesc == null) pDesc = parser.nextText()
                    }
                }
            } else if (ev == XmlPullParser.END_TAG) {
                when (parser.name) {
                    "channel" -> {
                        val id = chanId
                        if (id != null) {
                            val match = id in tvgIds || chanNames.any { EpgText.norm(it) in names }
                            if (match) {
                                wanted.add(id)
                                for (n in chanNames) {
                                    val key = EpgText.norm(n)
                                    if (key in names) nameToId.putIfAbsent(key, id)
                                }
                            }
                        }
                        chanId = null
                    }
                    "programme" -> {
                        inProg = false
                        if (pStart > 0 && pStop > 0 && pStop > minStop && pStart < maxStart &&
                            (pChan in wanted || pChan in tvgIds)
                        ) {
                            val title = pTitle?.trim().orEmpty().ifBlank { "(Không có tiêu đề)" }
                            val desc = pDesc?.trim()?.ifBlank { null }
                            data.getOrPut(pChan) { ArrayList() }
                                .add(Programme(pStart, pStop, title, desc))
                        }
                    }
                }
            }
            ev = parser.next()
        }

        data.values.forEach { list -> list.sortBy { it.start } }
        return EpgStore(data, nameToId)
    }
}
