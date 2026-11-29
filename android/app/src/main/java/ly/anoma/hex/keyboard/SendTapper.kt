package ly.anoma.hex.keyboard

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Rect
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

internal data class SendNode(val label: String, val enabled: Boolean, val left: Int, val top: Int, val right: Int, val bottom: Int)

internal object SendButtons {
    private val words = Regex("\\b(send|skicka|submit)\\b", RegexOption.IGNORE_CASE)

    fun pick(field: SendNode, nodes: List<SendNode>): Int? {
        val reach = maxOf(field.bottom - field.top, 1) * 3
        val centreY = (field.top + field.bottom) / 2
        return nodes.withIndex()
            .filter { (_, n) -> n.enabled && words.containsMatchIn(n.label) && n.right > n.left && n.bottom > n.top &&
                kotlin.math.abs((n.top + n.bottom) / 2 - centreY) <= reach }
            .minByOrNull { (_, n) ->
                val dx = maxOf(0, maxOf(field.left - n.right, n.left - field.right))
                val dy = kotlin.math.abs((n.top + n.bottom) / 2 - centreY)
                dx + dy + if (n.label.trim().length > 12) 1_000 else 0
            }?.index
    }
}

class SendTapper : AccessibilityService() {
    override fun onServiceConnected() { instance = this }
    override fun onDestroy() { if (instance === this) instance = null; super.onDestroy() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    private fun root(app: String): AccessibilityNodeInfo? {
        rootInActiveWindow?.takeIf { it.packageName == app }?.let { return it }
        return windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.root?.packageName == app }?.root
    }

    private fun editable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestBottom = Int.MIN_VALUE
        val r = Rect()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (depth > 40) return
            if (n.isEditable) { n.getBoundsInScreen(r); if (n.isFocused) { best = n; bestBottom = Int.MAX_VALUE } else if (r.bottom > bestBottom) { best = n; bestBottom = r.bottom } }
            for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1) }
        }
        walk(root, 0)
        return best
    }

    private fun tapIn(app: String): Pair<Boolean, String> {
        val root = root(app) ?: return false to "Can't see $app (front: ${rootInActiveWindow?.packageName})"
        val focus = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: editable(root) ?: return false to "No text box found in $app"
        val bounds = Rect()
        fun node(n: AccessibilityNodeInfo, label: String) = Rect().also(n::getBoundsInScreen).let {
            SendNode(label, n.isEnabled, it.left, it.top, it.right, it.bottom)
        }
        focus.getBoundsInScreen(bounds)
        val field = SendNode("", true, bounds.left, bounds.top, bounds.right, bounds.bottom)
        val found = ArrayList<Pair<AccessibilityNodeInfo, SendNode>>()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (depth > 40 || found.size > 200) return
            val label = (n.contentDescription ?: n.text)?.toString()
            if (!label.isNullOrBlank() && n != focus) found.add(n to node(n, label))
            for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1) }
        }
        walk(root, 0)
        val best = SendButtons.pick(field, found.map { it.second })
        if (best == null) {
            val near = found.map { it.second }.filter { kotlin.math.abs((it.top + it.bottom) / 2 - (field.top + field.bottom) / 2) <= maxOf(field.bottom - field.top, 1) * 3 }
            return false to "No Send button; near the box: " + near.take(6).joinToString(", ") { "“${it.label.take(24)}”" }.ifEmpty { "nothing labelled" }
        }
        val label = found[best].second.label
        var target: AccessibilityNodeInfo? = found[best].first
        repeat(4) { if (target?.isClickable == false) target = target?.parent }
        val clicked = target?.takeIf { it.isClickable }?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        return clicked to if (clicked) "Tapped “$label”" else "“$label” can't be tapped"
    }

    companion object {
        @Volatile private var instance: SendTapper? = null
        fun tap(app: String): Pair<Boolean, String> = instance?.let { s -> s.runCatching { tapIn(app) }.getOrElse { false to "Error: ${it.message}" } }
            ?: (false to "Turn on Hex flick to send in Accessibility")
        fun enabled(context: Context): Boolean =
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                .orEmpty().split(':').any { it.endsWith("/" + SendTapper::class.java.name) || it.endsWith("/.keyboard.SendTapper") }
    }
}
