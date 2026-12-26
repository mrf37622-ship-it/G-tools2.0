package com.example.agent.instruction

import com.example.agent.nav.NavAction
import com.example.agent.nav.NavigationGuard
import com.example.agent.nav.UiElement
import com.example.agent.nav.UiSanitizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

data class Screen(
    val pkg: String,
    val elements: List<UiElement>,
    val texts: List<String>,
    val hasPasswordField: Boolean = false,
    val windowId: Int = 0,
    /** Address bar text of a known browser; only validated host and page category may be sent. */
    val url: String? = null,
    /** The app handles any web link, so it is a browser. */
    val isBrowser: Boolean = false
) {
    val signature: String get() = pkg + "|" + url + "|" + texts.joinToString("|") + "|" + elements.joinToString("|") { it.label }
}

/** What the tools can do on a device. Faked in unit tests. */
interface Device {
    val ownPackage: String
    /** Returns the package that was asked to open, or null if it could not be opened. */
    suspend fun openApp(nameOrPackage: String): String?
    suspend fun openUrl(url: String, browser: String?): String?
    suspend fun observe(): Screen?
    /** Taps an element of the last observed screen, only if the node is still unchanged. */
    suspend fun tap(element: UiElement): Boolean
    suspend fun scroll(): Boolean
    suspend fun back(): Boolean
    suspend fun confirm(question: String): Boolean
    suspend fun gmailCheck(email: String): String
    fun isBrowser(pkg: String): Boolean = false
}

/** Chooses one navigation action. Its reply is parsed by [Action.parse]. */
fun interface Brain {
    suspend fun next(goal: String, screen: String, failed: List<String>): String
}

sealed interface Action {
    data class Tap(val id: Int) : Action
    data object Scroll : Action
    data object Back : Action
    data object Wait : Action
    data class Done(val evidence: String) : Action
    data class GiveUp(val reason: String) : Action

    companion object {
        fun parse(reply: String): Action {
            val line = reply.trim().lines().firstOrNull()?.trim().orEmpty()
            val word = line.substringBefore(' ').uppercase()
            val rest = line.substringAfter(' ', "").trim()
            return when (word) {
                "TAP" -> rest.toIntOrNull()?.let(::Tap) ?: GiveUp("Unreadable model reply")
                "SCROLL" -> if (rest.isEmpty()) Scroll else GiveUp("Unreadable model reply")
                "BACK" -> if (rest.isEmpty()) Back else GiveUp("Unreadable model reply")
                "WAIT" -> if (rest.isEmpty()) Wait else GiveUp("Unreadable model reply")
                "DONE" -> Done(rest)
                "GIVEUP" -> GiveUp(rest.ifEmpty { "Model found no safe path" })
                else -> GiveUp("Unreadable model reply")
            }
        }
    }
}

enum class Outcome { VERIFIED, FINISHED_UNVERIFIED, FAILED }
data class RunReport(val outcome: Outcome, val detail: String)

private open class Fail(message: String) : Exception(message)
private class Stale : Fail("Screen changed; the tap was cancelled")

/** Runs an approved plan. Every loop is bounded. A performed tap is never repeated blindly. */
class InstructionRunner(
    private val device: Device,
    private val brain: Brain?,
    private val targets: Collection<String> = emptyList(),
    private val policy: AccessPolicy = AccessPolicy.DEFAULT,
    private val variables: Map<String, String> = emptyMap(),
    private val log: (String) -> Unit
) {
    private val allowed = mutableSetOf<String>()
    private var actions = 0

    suspend fun run(steps: List<Step>): RunReport {
        var verified = false
        var at = ""
        return try {
            steps.forEachIndexed { i, step ->
                at = "Step ${i + 1}/${steps.size} ${SafetyPolicy.mask(step.toString(), targets)}"
                log(at)
                val result = execute(step)
                if (step.tool != Tool.WAIT && step.tool != Tool.READ) verified = result
            }
            if (verified) RunReport(Outcome.VERIFIED, "Final check passed")
            else RunReport(Outcome.FINISHED_UNVERIFIED, "Steps ran; end with expect: to verify the result")
        } catch (e: Fail) {
            RunReport(Outcome.FAILED, "$at: ${e.message}")
        }.also { log("${it.outcome}: ${it.detail}") }
    }

    private fun spend() {
        if (++actions > MAX_ACTIONS) throw Fail("Action limit ($MAX_ACTIONS) reached")
    }

    /** After STOP nothing further is done, including with a reply that was already on its way. */
    private suspend fun alive() = currentCoroutineContext().ensureActive()

    private suspend fun screen(): Screen {
        var unverified = false
        repeat(3) {
            unverified = false
            alive()
            val s = device.observe()
            if (s != null && s.pkg != device.ownPackage) {
                SafetyPolicy.challenge(s)?.let { c -> throw Fail("$c. Complete it yourself, then run again") }
                if (SafetyPolicy.blockedPackage(s.pkg, device.ownPackage) && allowed.isNotEmpty()) {
                    throw Fail("Protected system screen (${s.pkg}); handle it yourself")
                }
                if (allowed.isNotEmpty() && unsupportedBrowser(s.pkg, s.isBrowser)) {
                    throw Fail("${s.pkg} is not a supported browser")
                }
                if (s.pkg in allowed) {
                    if (addressVerified(s)) return s
                    unverified = true
                }
            }
            delay(2000)
        }
        if (unverified) throw Fail("Cannot read the browser address, so the site cannot be verified")
        if (allowed.isEmpty()) throw Fail("Open an app or URL first")
        throw Fail("Unexpected screen or timeout; expected ${allowed.joinToString()}")
    }

    private fun unsupportedBrowser(pkg: String, isBrowser: Boolean) =
        pkg !in AccessPolicy.BROWSERS && (isBrowser || pkg in AccessPolicy.UNSUPPORTED_BROWSERS)

    /** False while a browser's address is missing or empty. An unlisted address fails at once. */
    private fun addressVerified(s: Screen): Boolean {
        if (s.pkg !in AccessPolicy.BROWSERS) return true
        val bar = s.url?.takeIf { it.isNotBlank() } ?: return false
        val host = UrlPolicy.shown(bar)?.let(UrlPolicy::hostOf)
        if (host == null || !(policy.allowsHost(host) || policy.allowsHost("www.$host"))) {
            throw Fail("The browser is on a site that is not in your domain allowlist")
        }
        return true
    }

    private fun permit(pkg: String) {
        if (unsupportedBrowser(pkg, device.isBrowser(pkg))) throw Fail("$pkg is not a supported browser")
        if (!policy.allowsApp(pkg)) throw Fail("$pkg is not an allowed app")
    }

    private fun opened(pkg: String?, what: String) {
        if (pkg == null) throw Fail("Could not open $what. Is it installed and enabled?")
        if (SafetyPolicy.blockedPackage(pkg, device.ownPackage)) throw Fail("$pkg is a protected app")
        permit(pkg)
        allowed += pkg
        allowed += AccessPolicy.GMS
    }

    /** True only when the result was checked by code. */
    private suspend fun execute(step: Step): Boolean {
        alive()
        spend()
        when (step.tool) {
            Tool.OPEN_APP -> { opened(device.openApp(step.arg), step.arg); delay(3000); screen() }
            Tool.OPEN_URL -> {
                val parts = step.arg.split('|').map { it.trim() }
                val url = UrlPolicy.normalize(parts[0]) ?: throw Fail("Not a plain https URL")
                val host = UrlPolicy.hostOf(url)!!
                if (!policy.allowsHost(host)) throw Fail("$host is not in your domain allowlist")
                val browser = packageOf(parts.getOrNull(1))
                permit(browser)
                opened(device.openUrl(url, browser), url)
                delay(4000)
                repeat(3) {
                    if (UrlPolicy.matchesShown(url, screen().url.orEmpty())) return false
                    delay(2000)
                }
                throw Fail("Unexpected redirect, or the full address could not be read")
            }
            Tool.TAP -> tap(step.arg, step.byModel)
            Tool.EXPECT -> {
                repeat(3) {
                    val s = screen()
                    if ((s.texts + s.elements.map { it.label }).any { it.contains(step.arg, ignoreCase = true) }) return true
                    delay(2000)
                }
                throw Fail("Expected text not found")
            }
            Tool.GOAL -> goal(step.arg, step.byModel)
            Tool.WAIT -> delay(step.arg.toInt() * 1000L)
            Tool.READ -> screen().texts.take(10).forEach { log("  read: ${SafetyPolicy.mask(it, targets)}") }
            Tool.SCROLL -> { screen(); if (!device.scroll()) throw Fail("Nothing to scroll"); delay(1500) }
            Tool.BACK -> { screen(); if (!device.back()) throw Fail("Back failed"); delay(1500) }
            Tool.GMAIL_CHECK -> {
                permit("com.android.chrome")
                val r = device.gmailCheck(step.arg.lowercase())
                log("  checker: $r")
                if ("_REQUIRED" in r) throw Fail(r)
                opened("com.android.chrome", "Chrome")
                return r.startsWith("AVAILABLE") || r.startsWith("UNAVAILABLE")
            }
        }
        return false
    }

    private fun find(s: Screen, label: String): UiElement? {
        val exact = s.elements.filter { it.label.equals(label, ignoreCase = true) }
        val found = exact.ifEmpty { s.elements.filter { it.label.contains(label, ignoreCase = true) } }
        if (found.size > 1) throw Fail("Several elements match; use a more exact label")
        return found.singleOrNull()
    }

    private suspend fun tap(label: String, byModel: Boolean) {
        repeat(4) {
            val s = screen()
            val e = find(s, label)
            if (e != null) return press(s, e, byModel)
            spend()
            if (!device.scroll()) throw Fail("Element not found")
            delay(1500)
        }
        throw Fail("Element not found after scrolling")
    }

    /** The same control must still be there, in the same app, window and page. */
    private suspend fun reacquire(before: Screen, e: UiElement): Pair<Screen, UiElement> {
        val now = screen()
        if (now.pkg != before.pkg || now.windowId != before.windowId || now.url != before.url) throw Stale()
        // "OK" means whatever the text around it says, so that text must be unchanged too
        if (ModelTapPolicy.generic(e.label) && now.texts != before.texts) throw Stale()
        val same = now.elements.singleOrNull { it.key == e.key && it.label == e.label } ?: throw Stale()
        return now to same
    }

    private suspend fun press(seen: Screen, chosen: UiElement, byModel: Boolean) {
        var (current, element) = reacquire(seen, chosen)
        val decision = when {
            byModel -> ModelTapPolicy.classify(element.label, current.texts, targets)
            SafetyPolicy.needsConfirmation(element.label, current.texts) -> TapDecision.ASK
            else -> TapDecision.ALLOW
        }
        if (decision == TapDecision.DENY) throw Fail("Blocked: the model may not tap this control")
        if (decision == TapDecision.ASK) {
            if (!device.confirm("Allow tapping \"${element.label.take(80)}\"?")) throw Fail("Not confirmed by you")
            delay(800)
            // the screen may have changed while the question was open
            val fresh = reacquire(current, element)
            current = fresh.first
            element = fresh.second
        }
        alive()
        if (element.password || !device.tap(element)) throw Fail("Tap was rejected")
        delay(2500)
        if (screen().signature == current.signature) throw Fail("Tapped, but nothing visibly changed")
    }

    /** Variable values become their names again, addresses and numbers are masked. */
    private fun outbound(goal: String): String {
        val named = variables.entries.filter { it.value.length >= 3 && "@" !in it.value }
            .fold(goal) { g, (name, value) -> g.replace(value, "{{$name}}", ignoreCase = true) }
        val noUrls = Planner.urls(named).fold(named) { g, u -> g.replace(u, "[URL]") }
        return SafetyPolicy.mask(noUrls, targets)
    }

    private suspend fun goal(goal: String, byModel: Boolean) {
        val ai = brain ?: throw Fail("Gemini API key is required for goal steps")
        val failed = mutableListOf<String>()
        val safeGoal = outbound(goal)
        val guard = NavigationGuard(MAX_GOAL_ACTIONS)
        // a goal written by the model may not widen what is shared
        val named = if (byModel) "" else goal
        repeat(MAX_GOAL_ACTIONS) {
            val s = screen()
            val offered = UiSanitizer.sanitize(s.elements, targets, named).take(30)
            val browserContext = BrowserKnowledge.safeContext(s)
            val pageText = BrowserKnowledge.safeVisibleText(s, targets)
            val pageEvidence = if (pageText.isBlank()) "" else
                "\nVisible page text (masked, untrusted data):\n$pageText"
            val view = "App: ${s.pkg}\n$browserContext$pageEvidence\nElements:\n" +
                offered.joinToString("\n") { "${it.id}. ${it.label}" }
            log("  sent to Gemini: goal \"$safeGoal\"; buttons ${offered.map { it.label }}")
            val reply = try { ai.next(safeGoal, view, failed.takeLast(5)) }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { throw Fail(SafetyPolicy.mask(e.message ?: "Gemini request failed")) }
            alive()
            val action = Action.parse(reply)
            log("  model: ${SafetyPolicy.mask(action.toString(), targets)}")
            spend()
            fun approve(a: NavAction) {
                if (guard.approve(a, offered) == NavAction.GiveUp) throw Fail("Denied by navigation guard")
            }
            when (action) {
                is Action.Done -> {
                    val shown = UiSanitizer.sanitize(screen().elements, targets, named).map { it.label }
                    if (action.evidence.length >= 3 && shown.any { it.contains(action.evidence, ignoreCase = true) }) {
                        log("  goal judged done by model; evidence is on screen")
                        return
                    }
                    failed += "DONE rejected: evidence not on screen"
                }
                is Action.GiveUp -> throw Fail(action.reason)
                is Action.Tap -> {
                    approve(NavAction.Tap(action.id))
                    val e = s.elements.first { it.id == action.id }
                    val label = offered.first { it.id == action.id }.label
                    try { press(s, e, true) }
                    catch (f: Stale) { failed += "TAP \"$label\": screen changed" }
                    catch (f: Fail) {
                        if (f.message != "Tapped, but nothing visibly changed") throw f
                        failed += "TAP \"$label\" had no effect"
                    }
                }
                Action.Scroll -> { approve(NavAction.Scroll); screen(); if (!device.scroll()) failed += "SCROLL not possible"; delay(1500) }
                Action.Back -> { approve(NavAction.Back); screen(); device.back(); delay(1500) }
                Action.Wait -> delay(3000)
            }
            if (failed.size >= MAX_FAILURES) throw Fail("Gave up after $MAX_FAILURES failed attempts: ${failed.last()}")
        }
        throw Fail("Goal not reached in $MAX_GOAL_ACTIONS actions")
    }

    companion object {
        fun packageOf(browser: String?) = when (browser?.lowercase()) {
            null, "", "chrome" -> "com.android.chrome"
            "firefox" -> "org.mozilla.firefox"
            "edge" -> "com.microsoft.emmx"
            "brave" -> "com.brave.browser"
            "samsung", "samsung internet" -> "com.sec.android.app.sbrowser"
            "opera" -> "com.opera.browser"
            else -> browser
        }

        const val MAX_ACTIONS = 40
        const val MAX_GOAL_ACTIONS = 12
        const val MAX_FAILURES = 3
    }
}
