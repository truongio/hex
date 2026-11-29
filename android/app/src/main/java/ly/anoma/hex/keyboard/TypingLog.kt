package ly.anoma.hex.keyboard

import java.util.Locale
import ly.anoma.hex.typing.KeyGrid
import ly.anoma.hex.typing.KeyPoint

internal class TypingLog(
    private val enabled: () -> Boolean,
    private val sink: (String) -> Unit,
    private val flush: () -> Unit = {},
    private val clock: () -> Long = { android.os.SystemClock.uptimeMillis() },
    private val wall: () -> Long = { System.currentTimeMillis() },
    private val build: String = "",
) {
    private class Field(val app: String?, val inputType: Int, val imeOptions: Int, val language: String?,
                        val second: String?, val autocorrect: Boolean)

    private var session: Field? = null
    private var open = false
    private var start = 0L
    private var grid: KeyGrid? = null
    private val shadow = StringBuilder()
    private var resync = true
    private var silent = false
    private var fresh: String? = null
    private var freshWhole = false
    private var pending: String? = null

    val active get() = session != null

    fun field(app: String?, inputType: Int, imeOptions: Int, hint: String?, language: String?, second: String?,
              autocorrect: Boolean) {
        close()
        session = if (enabled() && TypingLogPolicy.allows(inputType, imeOptions, app, hint))
            Field(app, inputType, imeOptions, language, second, autocorrect) else null
        shadow.setLength(0); resync = true; silent = false; fresh = null; pending = null
    }

    fun leave() = close()

    fun key(text: String, x: Double, y: Double, grid: KeyGrid, explicit: Boolean, aimed: Boolean) {
        if (!begin()) return
        geometry(grid)
        line("key") {
            text("c", TypingLogPolicy.redact(text)); number("x", x); number("y", y)
            if (explicit) raw("held", "true")
            if (!aimed) raw("slid", "true")
        }
        pending = "key:$text"
    }

    fun space(point: KeyPoint?, grid: KeyGrid?) {
        if (!begin()) return
        if (grid != null) geometry(grid)
        line("space") { if (point != null) { number("x", point.x); number("y", point.y) } }
        pending = null
    }

    fun typed(value: String) {
        val last = pending
        if (last == "key:$value" || (last == "enter" && value == "\n")) { pending = null; return }
        if (!begin()) return
        line("type") { text("c", TypingLogPolicy.redact(value)) }
        pending = null
    }

    fun delete(kind: String) { if (begin()) { line(kind) {}; pending = null } }

    fun pick(text: String) { if (begin()) { line("pick") { text("c", TypingLogPolicy.redact(text)) }; pending = null } }

    fun undo() { if (begin()) { line("undo") {}; pending = null } }

    fun enter() { if (begin()) { line("enter") {}; pending = "enter" } }

    fun pasted() {
        if (!begin()) return
        line("paste") {}
        silent = true; resync = true; fresh = null; pending = null
    }

    fun dictation(language: String?) {
        if (begin()) { line("dictation") { if (language != null) text("lang", language) }; pending = null }
    }

    fun swipe(xs: DoubleArray, ys: DoubleArray, ts: DoubleArray, count: Int, grid: KeyGrid, readings: List<String>) {
        if (count <= 0 || !begin()) return
        geometry(grid)
        line("swipe") {
            val path = StringBuilder("[")
            for (i in 0 until count) {
                if (i > 0) path.append(',')
                path.append('[').append(decimal(xs[i])).append(',').append(decimal(ys[i])).append(',')
                    .append(Math.round((ts[i] - ts[0]) * 1000)).append(']')
            }
            raw("path", path.append(']').toString())
            raw("readings", readings.take(4).joinToString(",", "[", "]") { quote(TypingLogPolicy.redact(it)) })
        }
        pending = null
    }

    fun read(requested: Int, text: String?) {
        if (session == null || text == null || requested < FULL_READ) return
        val seen = TypingLogPolicy.redact(text)
        fresh = seen; freshWhole = text.length < requested
        if (resync) return
        val n = minOf(seen.length, shadow.length)
        if (!seen.regionMatches(seen.length - n, shadow, shadow.length - n, n) ||
            (freshWhole && shadow.length > seen.length)) resync = true
    }

    fun committed(text: String) {
        if (text.isEmpty()) return moved()
        if (!begin()) return
        val shown = TypingLogPolicy.redact(text)
        sync()
        line("+", timed = false) { text("s", shown) }
        shadow.append(shown)
        if (shadow.length > SHADOW) shadow.delete(0, shadow.length - SHADOW)
        fresh = null; pending = null
    }

    fun deleted(units: Int) {
        if (!begin()) return
        sync()
        line("-", timed = false) { raw("n", units.toString()) }
        if (shadow.length >= units) shadow.setLength(shadow.length - units) else { shadow.setLength(0); resync = true }
        fresh = null; pending = null
    }

    fun deletedCodePoints(count: Int) {
        if (!begin()) return
        sync()
        line("-", timed = false) { raw("cp", count.toString()) }
        var left = count
        while (left > 0 && shadow.isNotEmpty()) {
            val drop = if (shadow.length >= 2 && Character.isSurrogatePair(shadow[shadow.length - 2], shadow[shadow.length - 1])) 2 else 1
            shadow.setLength(shadow.length - drop); left--
        }
        if (left > 0) resync = true
        fresh = null; pending = null
    }

    fun moved() {
        if (session == null) return
        resync = true; fresh = null; pending = null
    }

    private fun begin(): Boolean {
        val f = session ?: return false
        if (!open) {
            if (!enabled()) { session = null; return false }
            open = true; start = clock(); grid = null
            val b = StringBuilder("{\"e\":\"field\",\"v\":1,\"at\":").append(wall())
            f.app?.let { b.append(",\"app\":").append(quote(it)) }
            b.append(",\"inputType\":").append(f.inputType).append(",\"imeOptions\":").append(f.imeOptions)
            f.language?.let { b.append(",\"lang\":").append(quote(it)) }
            f.second?.let { b.append(",\"lang2\":").append(quote(it)) }
            b.append(",\"autocorrect\":").append(f.autocorrect)
            if (build.isNotEmpty()) b.append(",\"build\":").append(quote(build))
            sink(b.append('}').toString())
        }
        return true
    }

    private fun sync() {
        val seen = fresh
        if (!resync || seen == null) return
        val tail = seen.takeLast(CONTEXT)
        if (silent) sink("{\"e\":\"context\"}")
        else sink("{\"e\":\"context\",\"s\":${quote(tail)}${if (freshWhole && seen.length <= CONTEXT) ",\"whole\":true" else ""}}")
        silent = false; resync = false
        shadow.setLength(0); shadow.append(tail)
    }

    private fun geometry(g: KeyGrid) {
        if (g === grid) return
        val known = grid
        grid = g
        if (known != null && known.pitchX == g.pitchX && known.pitchY == g.pitchY && known.centres == g.centres &&
            known.space == g.space) return
        val b = StringBuilder("{\"e\":\"grid\",\"pitchX\":").append(decimal(g.pitchX)).append(",\"pitchY\":")
            .append(decimal(g.pitchY))
        g.space?.let {
            b.append(",\"space\":[").append(decimal(it.left)).append(',').append(decimal(it.top)).append(',')
                .append(decimal(it.right)).append(',').append(decimal(it.bottom)).append(']')
        }
        b.append(",\"keys\":{")
        var first = true
        for ((c, p) in g.centres) {
            if (!first) b.append(',')
            first = false
            b.append(quote(c.toString())).append(":[").append(decimal(p.x)).append(',').append(decimal(p.y)).append(']')
        }
        sink(b.append("}}").toString())
    }

    private fun close() {
        if (open) {
            sink("{\"e\":\"end\",\"t\":${clock() - start}}")
            flush()
        }
        open = false; resync = true; fresh = null; pending = null; grid = null
    }

    private class Line(val b: StringBuilder) {
        fun text(name: String, value: String) { b.append(",\"").append(name).append("\":").append(quote(value)) }
        fun number(name: String, value: Double) { b.append(",\"").append(name).append("\":").append(decimal(value)) }
        fun raw(name: String, value: String) { b.append(",\"").append(name).append("\":").append(value) }
    }

    private inline fun line(event: String, timed: Boolean = true, fill: Line.() -> Unit) {
        val b = StringBuilder("{\"e\":\"").append(event).append('"')
        if (timed) b.append(",\"t\":").append(clock() - start)
        Line(b).fill()
        sink(b.append('}').toString())
    }

    companion object {
        const val FULL_READ = 32
        const val CONTEXT = 48
        const val SHADOW = 96

        fun decimal(value: Double): String = String.format(Locale.ROOT, "%.1f", value)

        fun quote(text: String): String {
            val b = StringBuilder(text.length + 2).append('"')
            for (c in text) when {
                c == '"' -> b.append("\\\"")
                c == '\\' -> b.append("\\\\")
                c == '\n' -> b.append("\\n")
                c == '\r' -> b.append("\\r")
                c == '\t' -> b.append("\\t")
                c < ' ' || c == ' ' || c == ' ' -> b.append(String.format(Locale.ROOT, "\\u%04x", c.code))
                else -> b.append(c)
            }
            return b.append('"').toString()
        }
    }
}

internal class LoggedTarget(private val inner: KeyboardTextTarget, private val log: TypingLog) : KeyboardTextTarget {
    override val connected get() = inner.connected
    override fun before(length: Int) = inner.before(length).also { log.read(length, it) }
    override fun after(length: Int) = inner.after(length)
    override fun selected() = inner.selected()
    override fun capsMode(mask: Int) = inner.capsMode(mask)
    override fun commit(text: String) = inner.commit(text).also { if (it) log.committed(text) }
    override fun deleteBefore(length: Int) = inner.deleteBefore(length).also { if (it) log.deleted(length) }
    override fun deleteCodePointsBefore(count: Int) =
        inner.deleteCodePointsBefore(count).also { if (it) log.deletedCodePoints(count) }
    override fun beginBatch() = inner.beginBatch()
    override fun endBatch() = inner.endBatch()
    override fun setSelection(start: Int, end: Int) = inner.setSelection(start, end).also { log.moved() }
    override fun performEditorAction(id: Int) = inner.performEditorAction(id).also { log.moved() }
    override fun defaultEditorAction() = inner.defaultEditorAction().also { log.moved() }
    override fun sendKey(code: Int) { inner.sendKey(code); log.moved() }
}
