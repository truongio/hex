package ly.anoma.hex.keyboard

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import ly.anoma.hex.R
import ly.anoma.hex.useInter
import kotlin.math.roundToInt

internal class RoutedTarget(private val inner: KeyboardTextTarget) : KeyboardTextTarget {
    private var query: StringBuilder? = null
    var changed: (String) -> Unit = {}
    var entered: () -> Unit = {}
    val searching get() = query != null
    val text get() = query?.toString().orEmpty()

    fun begin() { query = StringBuilder(); changed("") }
    fun end() { query = null }

    private fun edit(block: StringBuilder.() -> Unit): Boolean {
        val q = query ?: return false
        q.block(); changed(q.toString()); return true
    }

    override val connected get() = searching || inner.connected
    override fun before(length: Int) = query?.let { it.takeLast(length).toString() } ?: inner.before(length)
    override fun after(length: Int) = if (searching) "" else inner.after(length)
    override fun selected() = if (searching) null else inner.selected()
    override fun capsMode(mask: Int) = if (searching) 0 else inner.capsMode(mask)
    override fun commit(text: String): Boolean {
        if (!searching) return inner.commit(text)
        if ('\n' in text) { entered(); return true }
        return edit { append(text) }
    }
    override fun deleteBefore(length: Int) =
        if (searching) edit { setLength(maxOf(0, this.length - length)) } else inner.deleteBefore(length)
    override fun deleteCodePointsBefore(count: Int): Boolean {
        if (!searching) return inner.deleteCodePointsBefore(count)
        return edit {
            var end = length
            repeat(count) { if (end > 0) end = offsetByCodePoints(end, -1) }
            setLength(end)
        }
    }
    override fun beginBatch() { if (!searching) inner.beginBatch() }
    override fun endBatch() { if (!searching) inner.endBatch() }
    override fun setSelection(start: Int, end: Int) = if (searching) false else inner.setSelection(start, end)
    override fun performEditorAction(id: Int): Boolean {
        if (!searching) return inner.performEditorAction(id)
        entered(); return true
    }
    override fun defaultEditorAction(): Boolean {
        if (!searching) return inner.defaultEditorAction()
        entered(); return true
    }
    override fun sendKey(code: Int) {
        if (!searching) return inner.sendKey(code)
        when (code) {
            KeyEvent.KEYCODE_DEL -> deleteCodePointsBefore(1)
            KeyEvent.KEYCODE_ENTER -> entered()
        }
    }

    companion object {
        fun editor(packageName: String) = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            this.packageName = packageName
            initialSelStart = 0; initialSelEnd = 0
        }
    }
}

internal class ClipSearchView(context: Context, stripHeight: Int, private val paste: (String) -> Unit,
                              private val close: () -> Unit) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(n: Float) = (density * n).roundToInt()
    private fun color(id: Int) = context.getColor(id)
    private val queryText = text(15f, 450, R.color.ink).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.START }
    private val results = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4f), 0, dp(4f), 0) }
    private val scroller = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(results) }
    private var folded = HashMap<String, String>()
    var matches: List<CopiedText> = emptyList()
        private set

    init {
        orientation = VERTICAL
        val bar = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4f), 0, dp(12f), 0) }
        bar.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_cancel); imageTintList = android.content.res.ColorStateList.valueOf(color(R.color.ink))
            scaleType = ImageView.ScaleType.CENTER; contentDescription = context.getString(R.string.keyboard_clipboard_search_close)
            background = round(); isFocusable = true; setOnClickListener { close() }
        }, LayoutParams(dp(44f), dp(44f)))
        val field = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12f), 0, dp(12f), 0)
            background = GradientDrawable().apply { cornerRadius = dp(18f).toFloat(); setColor(color(R.color.key)) }
        }
        field.addView(queryText, LayoutParams(0, -2, 1f))
        bar.addView(field, LayoutParams(0, dp(36f), 1f).apply { marginStart = dp(4f) })
        addView(bar, LayoutParams(-1, stripHeight))
        addView(scroller, LayoutParams(-1, dp(52f)))
    }

    fun show(query: String) {
        queryText.text = if (query.isEmpty()) context.getString(R.string.keyboard_clipboard_search_hint) else "$query|"
        queryText.setTextColor(color(if (query.isEmpty()) R.color.quiet else R.color.ink))
        val items = ClipboardHistory.items(context)
        if (folded.size > items.size * 2) folded = HashMap()
        matches = ClipboardRules.search(items, query) { folded.getOrPut(it.text) { ClipboardRules.fold(it.text) } }
        results.removeAllViews()
        if (matches.isEmpty()) {
            results.addView(text(13f, 450, R.color.quiet).apply {
                text = context.getString(if (items.isEmpty()) R.string.keyboard_clipboard_empty else R.string.keyboard_clipboard_search_none)
                setPadding(dp(12f), 0, dp(12f), 0)
            })
        } else matches.take(MAX_SHOWN).forEach(::chip)
        scroller.scrollTo(0, 0)
    }

    private fun chip(item: CopiedText) {
        results.addView(text(14f, 450, R.color.ink).apply {
            text = ClipboardRules.preview(item.text).replace('\n', ' ')
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END; maxWidth = dp(240f)
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14f), 0, dp(14f), 0)
            background = pill(); isFocusable = true; contentDescription = item.text
            setOnClickListener { paste(item.text) }
        }, LayoutParams(-2, dp(40f)).apply { marginStart = dp(3f); marginEnd = dp(3f) })
    }

    private fun pill(): StateListDrawable {
        fun shape(c: Int) = GradientDrawable().apply { cornerRadius = KeyboardMetrics.CORNER * density; setColor(color(c)) }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), shape(R.color.pressed))
            addState(intArrayOf(), shape(R.color.key))
        }
    }

    private fun round() = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color(R.color.pressed)) })
        addState(intArrayOf(), GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(android.graphics.Color.TRANSPARENT) })
    }

    private fun text(size: Float, weight: Int, color: Int) = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, size); useInter(weight); includeFontPadding = false; setTextColor(color(color))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
    }

    companion object {
        const val MAX_SHOWN = 30
    }
}
