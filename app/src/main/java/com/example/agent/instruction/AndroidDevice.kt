package com.example.agent.instruction

import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.example.agent.nav.UiElement
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class AndroidDevice(
    private val service: AccessibilityService,
    private val mayLaunch: (String) -> Boolean,
    private val checker: suspend (String) -> String
) : Device {
    override val ownPackage: String get() = service.packageName
    private var nodes = listOf<RawNode>()
    private var all = listOf<AccessibilityNodeInfo>()

    private fun start(intent: Intent) = try {
        service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (e: ActivityNotFoundException) { false }

    /** Only a general browser answers for a host that no app can have claimed. */
    override fun isBrowser(pkg: String): Boolean = service.packageManager.queryIntentActivities(
        Intent(Intent.ACTION_VIEW, Uri.parse("https://unlisted.invalid/")).addCategory(Intent.CATEGORY_BROWSABLE),
        PackageManager.MATCH_ALL).any { it.activityInfo.packageName == pkg }

    private fun unsupported(pkg: String) = pkg !in AccessPolicy.BROWSERS && isBrowser(pkg)

    override suspend fun openApp(nameOrPackage: String): String? {
        val pm = service.packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val pkg = apps.filter {
            it.activityInfo.packageName == nameOrPackage || it.loadLabel(pm).toString().equals(nameOrPackage, true)
        }.map { it.activityInfo.packageName }.distinct().singleOrNull() ?: return null
        if (SafetyPolicy.blockedPackage(pkg, ownPackage) || !mayLaunch(pkg) || unsupported(pkg)) return pkg // refused by the runner, never launched
        val intent = pm.getLaunchIntentForPackage(pkg) ?: return null
        return if (start(intent)) pkg else null
    }

    override suspend fun openUrl(url: String, browser: String?): String? {
        val pkg = browser ?: return null
        if (!mayLaunch(pkg) || unsupported(pkg)) return pkg // refused by the runner, never launched
        return if (start(Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(pkg))) pkg else null
    }

    private fun raw(n: AccessibilityNodeInfo): RawNode {
        val r = Rect().also(n::getBoundsInScreen)
        return RawNode(
            text = n.text?.toString().orEmpty(),
            description = n.contentDescription?.toString().orEmpty(),
            hint = if (Build.VERSION.SDK_INT >= 26) n.hintText?.toString().orEmpty() else "",
            viewId = n.viewIdResourceName.orEmpty(),
            className = n.className?.toString().orEmpty(),
            bounds = "${r.left},${r.top},${r.right},${r.bottom}",
            visible = n.isVisibleToUser,
            clickable = n.isClickable,
            editable = n.isEditable,
            password = n.isPassword,
            children = (0 until n.childCount).mapNotNull { n.getChild(it) }.map(::raw),
            handle = n)
    }

    override suspend fun observe(): Screen? {
        val root = service.rootInActiveWindow ?: return null
        val pkg = root.packageName?.toString() ?: return null
        all = mutableListOf<AccessibilityNodeInfo>().also { out ->
            fun walk(n: AccessibilityNodeInfo) {
                if (n.isVisibleToUser) out += n
                for (i in 0 until n.childCount) n.getChild(i)?.let(::walk)
            }
            walk(root)
        }
        val (screen, found) = ScreenReader.read(pkg, root.windowId, raw(root))
        nodes = found
        return screen.copy(isBrowser = isBrowser(pkg))
    }

    override suspend fun tap(element: UiElement): Boolean {
        val node = nodes.getOrNull(element.id)?.handle as AccessibilityNodeInfo? ?: return false
        if (!node.refresh()) return false
        val now = raw(node)
        if (!now.visible || !now.clickable || ScreenReader.key(now) != element.key || ScreenReader.labelOf(now) != element.label) return false
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    override suspend fun scroll() =
        all.firstOrNull { it.isScrollable }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) == true

    override suspend fun back() = service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)

    /** Overlay question; no answer within 30 seconds counts as No. */
    override suspend fun confirm(question: String): Boolean {
        val windows = service.getSystemService(WindowManager::class.java)
        var view: LinearLayout? = null
        fun close() { view?.let { windows.removeView(it) }; view = null }
        return try {
            withTimeoutOrNull(30_000) {
                suspendCancellableCoroutine<Boolean> { c ->
                    val box = LinearLayout(service).apply {
                        orientation = LinearLayout.VERTICAL
                        setBackgroundColor(Color.BLACK)
                        setPadding(32, 32, 32, 32)
                        addView(TextView(service).apply { text = question; setTextColor(Color.WHITE) })
                        addView(Button(service).apply { text = "ALLOW"; setOnClickListener { if (c.isActive) c.resume(true) } })
                        addView(Button(service).apply { text = "DENY"; setOnClickListener { if (c.isActive) c.resume(false) } })
                    }
                    windows.addView(box, WindowManager.LayoutParams(-2, -2,
                        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT))
                    view = box
                }
            } ?: false
        } finally { close() }
    }

    override suspend fun gmailCheck(email: String) = checker(email)
}
