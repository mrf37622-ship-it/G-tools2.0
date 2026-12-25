package com.example.agent

import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import com.example.agent.instruction.AndroidDevice
import com.example.agent.instruction.GeminiBrain
import com.example.agent.instruction.InstructionParser
import com.example.agent.instruction.InstructionRunner
import com.example.agent.instruction.InstructionStore
import com.example.agent.instruction.SafetyPolicy
import com.example.agent.instruction.Step
import com.example.agent.instruction.UrlPolicy
import com.example.core.PageReadInput
import com.example.core.RuleEngine
import kotlinx.coroutines.*

class GToolsAccessibilityService : AccessibilityService() {
    companion object {
        var instance: GToolsAccessibilityService? = null
        const val CHROME = "com.android.chrome"
        const val URL = "https://myaccount.google.com/email?continue=https%3A%2F%2Fmyaccount.google.com%2Fpersonal-info%3Fpli%3D1"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val runs = RunCoordinator(scope)
    private var stopButton: Button? = null
    private var instructionStopButton: Button? = null

    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() { stopAll() }
    override fun onDestroy() { stopAll(); instance = null; scope.cancel(); super.onDestroy() }

    private val store by lazy { AgentStore(this) }

    fun start() {
        if (runs.instructionRunning) return
        pause(); store.results = ""; store.pending = store.queue(); run()
    }
    fun resume() { run() }
    fun pause() { runs.stopChecker(); hideStop() }
    /** Ends the checker run. The queue is kept, so RESUME and RETRY UNKNOWN still work. */
    fun stop() { pause() }
    fun stopInstruction() { runs.stopInstruction(); hideInstructionStop() }
    fun stopAll() { stopInstruction(); stop() }

    /** Null when started, otherwise why it was refused. */
    fun runInstruction(name: String, text: String, steps: List<Step>): String? {
        if (runs.checkerRunning) return "The Gmail checker is running. PAUSE it first."
        if (runs.instructionRunning) return "Another instruction is running. STOP it first."
        val instructions = InstructionStore(this)
        val policy = instructions.policy()
        showInstructionStop()
        runs.startInstruction {
            instructions.log("--- $name")
            try {
                val vars = InstructionParser.variables(text)
                val brain = instructions.apiKey.takeIf { it.isNotEmpty() }?.let { GeminiBrain(it, instructions.model) }
                val device = AndroidDevice(this@GToolsAccessibilityService, policy::allowsApp) { check(it) }
                val runner = InstructionRunner(device, brain, vars.values, policy, vars, instructions::log)
                if (withTimeoutOrNull(300_000) { runner.run(InstructionParser.expand(steps, vars)) } == null) {
                    instructions.log("FAILED: 5 minute time limit reached")
                }
            } catch (e: CancellationException) {
                instructions.log("STOPPED")
                throw e
            } catch (e: Exception) {
                instructions.log("FAILED: ${SafetyPolicy.mask(e.message ?: e.javaClass.simpleName)}")
            }
            hideInstructionStop()
        }
        return null
    }
    fun skip() {
        if (runs.instructionRunning) return
        pause()
        store.pending.firstOrNull()?.let { store.record(it, "$it: UNKNOWN SKIPPED") }
        store.pending = QueueOps.next(store.pending)
        run()
    }
    fun retryUnknown() {
        if (runs.instructionRunning) return
        pause(); store.pending = QueueOps.retry(store.pending, store.resultLines()); run()
    }

    private fun run() {
        if (store.pending.isEmpty() || runs.checkerRunning || runs.instructionRunning) return
        showStop()
        runs.startChecker {
            var challenges = 0
            while (store.pending.isNotEmpty()) {
                val email = store.pending.first()
                var outcome = "UNKNOWN NAVIGATION_FAILED"
                for (attempt in 1..3) {
                    outcome = check(email)
                    if (!outcome.endsWith("NAVIGATION_FAILED")) break
                }
                store.record(email, "$email: $outcome [$diag]")
                store.pending = QueueOps.next(store.pending)
                challenges = if (outcome.endsWith("_REQUIRED")) challenges + 1 else 0
                if (challenges >= 3) { store.add("BATCH PAUSED: repeated security challenges"); break }
                delay(3000)
            }
            hideStop()
        }
    }

    private var diag = ""

    private fun note(nodes: List<AccessibilityNodeInfo>) {
        diag = "onTarget=${onTarget(nodes)} urlLen=${url(nodes).length} avatar=${activeEmail(nodes) != null} " + "heading=${nodes.any { label(it) == "Google Account email" }} nodes=${nodes.size}"
    }


    private suspend fun check(email: String): String {
        diag = "no Chrome window"
        if (!openPage()) return "UNKNOWN NAVIGATION_FAILED"
        delay(6000)
        var nodes = snapshot() ?: return "UNKNOWN NAVIGATION_FAILED"
        challenge(nodes)?.let { return "UNKNOWN $it" }
        if (!onTarget(nodes)) return "UNKNOWN NAVIGATION_FAILED"
        if (activeEmail(nodes) != email) {
            val avatar = web(nodes).firstOrNull { label(it).startsWith("Google Account:") } ?: return "UNKNOWN ACCOUNT_SWITCH_FAILED"
            if (!click(avatar)) return "UNKNOWN ACCOUNT_SWITCH_FAILED"
            delay(2500)
            // the address must still be verifiable before anything in the account menu is tapped
            val menu = snapshot()?.takeIf(::onTarget) ?: return "UNKNOWN NAVIGATION_FAILED"
            val row = menu.firstOrNull { AccountIdentityVerifier.rowMatches(label(it), email) }
            if (row == null || !click(row)) return "UNKNOWN ACCOUNT_SWITCH_FAILED"
            delay(6000)
            nodes = snapshot() ?: return "UNKNOWN NAVIGATION_FAILED"
            if (!onTarget(nodes)) {
                // a sign-in or challenge page must be reported, not navigated away from
                if (UrlPolicy.shown(url(nodes))?.let(UrlPolicy::hostOf) != "myaccount.google.com") challenge(nodes)?.let { return "UNKNOWN $it" }
                if (!openPage()) return "UNKNOWN NAVIGATION_FAILED"
                delay(6000)
                nodes = snapshot() ?: return "UNKNOWN NAVIGATION_FAILED"
            }
            challenge(nodes)?.let { return "UNKNOWN $it" }
        }
        val first = read(nodes, email) ?: return "UNKNOWN IDENTITY_OR_SECTION_UNVERIFIED"
        // read again: identity, URL and section must be unchanged and fully loaded
        delay(2500)
        val again = snapshot() ?: return "UNKNOWN NAVIGATION_FAILED"
        challenge(again)?.let { return "UNKNOWN $it" }
        if (read(again, email) != first) return "UNKNOWN IDENTITY_OR_SECTION_UNVERIFIED"
        val e = RuleEngine.evaluate(first)
        return "${e.status.label} ${e.ruleCode}"
    }

    private fun openPage(): Boolean = try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(URL)).setPackage(CHROME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        diag = "Chrome not found or disabled"
        false
    }

    /** Page text only from web content, and only when account identity and section address both match. */
    private fun read(nodes: List<AccessibilityNodeInfo>, email: String): PageReadInput? {
        if (!onTarget(nodes) || activeEmail(nodes) != email) return null
        val texts = web(nodes).filter { it.childCount == 0 }.map(::label)
        val input = PageParser.parse(texts, email)
        diag += " identityMatch=true sectionMatch=${input != null}"
        return input
    }

    private fun web(nodes: List<AccessibilityNodeInfo>) = nodes.filter { n ->
        generateSequence(n) { it.parent }.any { it.className == "android.webkit.WebView" }
    }

    private fun snapshot(): List<AccessibilityNodeInfo>? {
        val root = rootInActiveWindow ?: return null
        if (root.packageName?.toString() != CHROME) return null
        val out = mutableListOf<AccessibilityNodeInfo>()
        fun walk(n: AccessibilityNodeInfo) {
            if (n.isVisibleToUser) out += n
            for (i in 0 until n.childCount) n.getChild(i)?.let(::walk)
        }
        walk(root)
        note(out)
        return out
    }

    private fun label(n: AccessibilityNodeInfo) = (n.text?.takeIf { it.isNotBlank() } ?: n.contentDescription ?: "").toString()

    private fun url(nodes: List<AccessibilityNodeInfo>) =
        nodes.firstOrNull { it.viewIdResourceName == "$CHROME:id/url_bar" }?.text?.toString()?.removePrefix("https://") ?: ""

    private fun onTarget(nodes: List<AccessibilityNodeInfo>) = AccountIdentityVerifier.isTargetUrl(url(nodes))

    private fun challenge(nodes: List<AccessibilityNodeInfo>): String? {
        if (nodes.any { it.isPassword }) return "PASSWORD_REQUIRED"
        if (url(nodes).startsWith("accounts.google.com")) return "SIGN_IN_REQUIRED"
        if (onTarget(nodes)) return null
        val all = nodes.joinToString(" ") { label(it) }.lowercase()
        return when {
            "not a robot" in all || "captcha" in all -> "CAPTCHA_REQUIRED"
            "2-step verification" in all || "verify it" in all -> "TWO_FACTOR_REQUIRED"
            else -> null
        }
    }

    private fun activeEmail(nodes: List<AccessibilityNodeInfo>) =
        AccountIdentityVerifier.activeEmail(web(nodes).map(::label))

    private fun click(node: AccessibilityNodeInfo): Boolean {
        var n: AccessibilityNodeInfo? = node
        while (n != null && !n.isClickable) n = n.parent
        return n?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    private fun overlay(text: String, side: Int, onStop: () -> Unit): Button {
        val b = Button(this).apply { this.text = text; setOnClickListener { onStop() } }
        val lp = WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.BOTTOM or side }
        getSystemService(WindowManager::class.java).addView(b, lp)
        return b
    }

    private fun showStop() { hideStop(); stopButton = overlay("STOP Checker", Gravity.END) { stop() } }

    private fun showInstructionStop() {
        hideInstructionStop()
        instructionStopButton = overlay("STOP Instruction", Gravity.START) { stopInstruction() }
    }

    private fun hideStop() {
        stopButton?.let { getSystemService(WindowManager::class.java).removeView(it) }
        stopButton = null
    }

    private fun hideInstructionStop() {
        instructionStopButton?.let { getSystemService(WindowManager::class.java).removeView(it) }
        instructionStopButton = null
    }
}
