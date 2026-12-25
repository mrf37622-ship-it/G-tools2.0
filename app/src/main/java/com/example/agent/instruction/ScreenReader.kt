package com.example.agent.instruction

import com.example.agent.nav.UiElement

/** Platform-free copy of an accessibility node, so the privacy filter can be unit tested. */
class RawNode(
    val text: String = "",
    val description: String = "",
    val hint: String = "",
    val viewId: String = "",
    val className: String = "",
    val bounds: String = "",
    val visible: Boolean = true,
    val clickable: Boolean = false,
    val editable: Boolean = false,
    val password: Boolean = false,
    val children: List<RawNode> = emptyList(),
    val handle: Any? = null
)

/** Turns a node tree into a [Screen]. Input fields and everything inside them are never copied. */
object ScreenReader {
    private val secretField = Regex("(?i)(otp|passcode|password|(^|[_\\W])pin([_\\W]|$)|cvv|one.?time|verification.?code)")
    fun isPrivate(n: RawNode): Boolean = n.editable || n.password || n.className.endsWith("EditText") ||
        isSecret(n)

    private fun isSecret(n: RawNode) =
        secretField.containsMatchIn(n.viewId.substringAfter('/')) || secretField.containsMatchIn(n.hint)

    private fun tainted(n: RawNode): Boolean = isPrivate(n) || n.children.any(::tainted)

    private fun own(n: RawNode) = n.text.ifBlank { n.description }.trim()

    /** A container holding a field may echo its content in its own label, so that label is dropped. */
    fun labelOf(n: RawNode): String {
        if (tainted(n)) return ""
        return own(n).ifEmpty { n.children.map(::labelOf).filter { it.isNotEmpty() }.take(3).joinToString(" ") }
    }

    fun key(n: RawNode) = "${n.viewId}|${n.className}|${n.bounds}"

    /** Element ids index into the returned node list. */
    fun read(pkg: String, windowId: Int, root: RawNode): Pair<Screen, List<RawNode>> {
        val nodes = mutableListOf<RawNode>()
        val elements = mutableListOf<UiElement>()
        val texts = mutableListOf<String>()
        var password = false
        var url: String? = null
        val urlBars = AccessPolicy.URL_BARS[pkg].orEmpty()
        fun walk(n: RawNode, hidden: Boolean) {
            if (n.viewId in urlBars && url == null) url = n.text.trim()
            // a password or code field stops the run, even when it is not flagged as a password
            if (n.visible && (n.password || (n.editable && isSecret(n)))) password = true
            val secret = hidden || isPrivate(n)
            if (!secret && n.visible && !tainted(n)) {
                own(n).takeIf { it.isNotEmpty() }?.let { texts += it }
            }
            if (!secret && n.visible && n.clickable) {
                val label = labelOf(n)
                if (label.isNotEmpty()) {
                    elements += UiElement(nodes.size, label, true, key = key(n))
                    nodes += n
                }
            }
            n.children.forEach { walk(it, secret) }
        }
        walk(root, false)
        return Screen(pkg, elements, texts, password, windowId, url) to nodes
    }
}
