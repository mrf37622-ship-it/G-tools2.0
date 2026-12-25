package com.example

import com.example.agent.QueueOps
import com.example.agent.RunCoordinator
import com.example.agent.instruction.*
import com.example.agent.nav.UiElement
import javax.crypto.KeyGenerator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

private class Phone(var screen: Screen) : Device {
    override val ownPackage = "me"
    var taps = 0
    var allow = false
    var questions = 0
    var opens = 0
    var onTap: () -> Unit = {}
    override suspend fun openApp(nameOrPackage: String): String? { opens++; return screen.pkg }
    override suspend fun openUrl(url: String, browser: String?): String? { opens++; return browser }
    override suspend fun observe() = screen
    override suspend fun tap(element: UiElement): Boolean { taps++; onTap(); return true }
    override suspend fun scroll() = true
    override suspend fun back() = true
    override suspend fun confirm(question: String): Boolean { questions++; return allow }
    override suspend fun gmailCheck(email: String) = "UNKNOWN X"
}

class SafetyFixTest {
    private val policy = AccessPolicy(setOf("app", "com.android.chrome"), setOf("example.com"))
    private fun el(label: String, key: String = label, id: Int = 0) = UiElement(id, label, true, key = key)
    private fun screen(vararg e: UiElement) = Screen("app", e.toList(), emptyList())
    private val open = Step(Tool.OPEN_APP, "App")
    private val goal = Step(Tool.GOAL, "open the menu")
    private fun runner(d: Device, brain: Brain? = null) = InstructionRunner(d, brain, policy = policy) {}

    // 1. stale nodes
    private fun staleAfterReply(after: Screen) = runTest {
        val d = Phone(screen(el("Menu", "a")))
        val report = runner(d, Brain { _, _, _ -> d.screen = after; "TAP 0" }).run(listOf(open, goal))
        assertEquals(0, d.taps)
        assertEquals(Outcome.FAILED, report.outcome)
    }
    @Test fun movedNodeIsNotTapped() {
        var n = 0
        val d = Phone(screen(el("Menu", "a")))
        runTest {
            runner(d, Brain { _, _, _ -> d.screen = screen(el("Menu", "moved${n++}")); "TAP 0" }).run(listOf(open, goal))
            assertEquals(0, d.taps)
        }
    }
    @Test fun relabelledNodeIsNotTapped() = staleAfterReply(screen(el("Delete account", "a")))
    @Test fun otherWindowIsNotTapped() = runTest {
        var window = 0
        val d = Phone(screen(el("Menu", "a")))
        runner(d, Brain { _, _, _ -> d.screen = d.screen.copy(windowId = ++window); "TAP 0" }).run(listOf(open, goal))
        assertEquals(0, d.taps)
    }
    @Test fun changeDuringConfirmationCancelsTap() = runTest {
        val d = Phone(screen(el("Delete", "a")))
        val asking = object : Device by d {
            override suspend fun confirm(question: String): Boolean { d.screen = screen(el("Delete", "b")); return true }
        }
        val report = runner(asking).run(listOf(open, Step(Tool.TAP, "Delete")))
        assertEquals(0, d.taps)
        assertTrue("Screen changed" in report.detail)
    }

    // 2 + 3. what reaches Gemini
    private val secretTree = RawNode(className = "Frame", children = listOf(
        RawNode(text = "Menu", clickable = true),
        RawNode(clickable = true, description = "Email menu typed-secret-1",
            children = listOf(RawNode(editable = true, text = "typed-secret-1"))),
        RawNode(password = true, text = "hunter2", clickable = true),
        RawNode(viewId = "a:id/otp_box", clickable = true, children = listOf(RawNode(text = "934", clickable = true))),
        RawNode(editable = true, clickable = true, children = listOf(RawNode(text = "account child-secret", clickable = true))),
        RawNode(text = "Private chat: see you at the menu tonight, bring the papers", clickable = true),
        RawNode(text = "Your balance is secret-balance")))

    @Test fun fieldContentIsNeverRead() {
        val s = ScreenReader.read("app", 1, secretTree).first
        val all = (s.texts + s.elements.map { it.label }).joinToString()
        listOf("typed-secret", "hunter2", "934", "child-secret").forEach { assertFalse(it, it in all) }
        assertTrue(s.hasPasswordField)
    }

    @Test fun editableCodeFieldStopsTheRun() = assertTrue(ScreenReader.read("app", 1,
        RawNode(editable = true, hint = "Enter verification code")).first.hasPasswordField)

    @Test fun promptHoldsOnlyNavigationLabels() = runTest {
        val s = ScreenReader.read("app", 1, secretTree.let { RawNode(children = it.children.filterNot { c -> c.password }) }).first
        val sent = mutableListOf<String>()
        runner(Phone(s), Brain { g, view, failed -> sent += "$g $view $failed"; "GIVEUP no" }).run(listOf(open, goal))
        val prompt = sent.single()
        assertTrue("Menu" in prompt)
        listOf("typed-secret", "934", "child-secret", "Private chat", "secret-balance").forEach { assertFalse(it, it in prompt) }
    }

    @Test fun variableValuesAreNotSentWithGoals() = runTest {
        var sent = ""
        InstructionRunner(Phone(screen(el("Menu"))), Brain { g, _, _ -> sent = g; "GIVEUP no" }, listOf("Rahim Uddin", "a@x.com"),
            policy, mapOf("name" to "Rahim Uddin", "me" to "a@x.com")) {}
            .run(listOf(open, Step(Tool.GOAL, "find Rahim Uddin and a@x.com 12345")))
        assertEquals("find {{name}} and [TARGET_ACCOUNT] [NUMBER]", sent)
    }

    // 4. sensitive and unknown actions
    private fun modelTap(label: String, allow: Boolean): Phone {
        val d = Phone(screen(el(label))).also { it.allow = allow }
        d.onTap = { d.screen = screen(el("Back")) }
        runTest { runner(d).run(listOf(open, Step(Tool.TAP, label, byModel = true))) }
        return d
    }

    @Test fun destructiveModelTapsAreDeniedEvenIfUserWouldAllow() {
        listOf("Delete", "Pay now", "Install", "Security", "Send", "Sign out", "মুছে ফেলুন", "✓").forEach {
            val d = modelTap(it, allow = true)
            assertEquals(it, 0, d.taps)
            assertEquals(it, 0, d.questions)
        }
    }

    @Test fun uncertainModelTapNeedsApproval() {
        assertEquals(0, modelTap("Shorts", allow = false).taps)
        assertEquals(1, modelTap("Shorts", allow = true).taps)
        assertEquals(0, modelTap("Menu", allow = false).questions)
    }

    @Test fun unknownModelRepliesDoNothing() {
        listOf("TYPE hello", "BACK and delete", "SCROLL 2", "TAP 9", "").forEach { reply ->
            val d = Phone(screen(el("Menu")))
            runTest {
                assertEquals(reply, Outcome.FAILED, runner(d, Brain { _, _, _ -> reply }).run(listOf(open, goal)).outcome)
            }
            assertEquals(reply, 0, d.taps)
        }
    }

    // 5. URLs and instruction preservation
    @Test fun deceptiveUrlsAreRejected() {
        val want = "https://example.com/a?x=1"
        assertTrue(UrlPolicy.matchesShown(want, "example.com/a?x=1"))
        assertTrue(UrlPolicy.matchesShown("https://www.example.com/", "example.com"))
        listOf("example.com.evil.test/a?x=1", "evil.test/example.com/a?x=1", "example.com@evil.test/a?x=1",
            "http://example.com/a?x=1", "example.com/a?x=2", "example.com/a", "exаmple.com/a?x=1", "xn--exmple-cua.com/a?x=1",
            "example.com:8443/a?x=1", "example.com").forEach { assertFalse(it, UrlPolicy.matchesShown(want, it)) }
        listOf("intent://x", "javascript:alert(1)", "file:///a", "http://example.com", "https://a.com\\@b.com")
            .forEach { assertNull(it, UrlPolicy.normalize(it)) }
    }

    @Test fun redirectAndUnlistedSitesFail() = runTest {
        fun at(bar: String?) = Phone(Screen("com.android.chrome", emptyList(), emptyList(), url = bar))
        val step = listOf(Step(Tool.OPEN_URL, "https://example.com/a"))
        assertEquals(Outcome.FINISHED_UNVERIFIED, runner(at("example.com/a")).run(step).outcome)
        assertEquals(Outcome.FAILED, runner(at("example.com/login")).run(step).outcome)
        assertEquals(Outcome.FAILED, runner(at("evil.test/a")).run(step).outcome)
        assertEquals(Outcome.FAILED, runner(at(null)).run(step).outcome)
        val d = at("example.com/a")
        runner(d).run(listOf(Step(Tool.OPEN_URL, "https://other.test/")))
        assertEquals(0, d.opens)
    }

    @Test fun plannerKeepsExplicitStepsAndSendsOnlyNaturalLines() = runTest {
        val sent = mutableListOf<String>()
        val steps = Planner { p -> sent += p.substringAfter("Task:\n"); "open_url: {{gtools1}} | chrome" }
            .plan("back\nএই লিংকটি https://example.com/item/123456-এ ওপেন করো\nexpect: Secret Title")
        assertEquals(listOf("back", "open_url: https://example.com/item/123456 | chrome", "expect: Secret Title"),
            steps.map { it.toString() })
        assertEquals(listOf("এই লিংকটি {{gtools1}}-এ ওপেন করো"), sent)
        assertEquals(listOf(false, true, false), steps.map { it.byModel })
    }

    @Test fun plannerCannotDropOrInvent() {
        val cases = listOf(
            "open https://example.com/a" to "back",
            "open the thing for {{me}}" to "back",
            "go back" to "",
            "go back" to "type: hello",
            "go back" to "open_url: https://evil.test",
            "open https://example.com.еvil.test/" to "back")
        cases.forEach { (line, reply) ->
            runTest {
                assertTrue("$line -> $reply", runCatching { Planner { reply }.plan(line) }.exceptionOrNull() is PlanError)
            }
        }
    }

    // 6. STOP and queue
    @Test fun instructionStopLeavesCheckerAndQueueAlone() = runTest {
        var pending = listOf("a@x.com", "b@x.com")
        val release = CompletableDeferred<Unit>()
        coroutineScope {
            val runs = RunCoordinator(this)
            assertTrue(runs.startChecker { release.await(); pending = QueueOps.next(pending) })
            assertFalse(runs.startInstruction { })
            runs.stopInstruction()
            assertTrue(runs.checkerRunning)
            assertEquals(2, pending.size)
            release.complete(Unit)
        }
        assertEquals(listOf("b@x.com"), pending)
        coroutineScope {
            val runs = RunCoordinator(this)
            runs.startInstruction { awaitCancellation() }
            assertFalse(runs.startChecker { pending = emptyList() })
            yield()
            runs.stopInstruction()
        }
        assertEquals(listOf("b@x.com"), pending)
    }

    @Test fun stopDiscardsTheReplyAlreadyOnItsWay() = runTest {
        val d = Phone(screen(el("Menu")))
        val asked = CompletableDeferred<Unit>()
        val reply = CompletableDeferred<String>()
        val job = launch { runner(d, Brain { _, _, _ -> asked.complete(Unit); reply.await() }).run(listOf(open, goal)) }
        asked.await()
        job.cancel()
        reply.complete("TAP 0")
        job.join()
        assertEquals(0, d.taps)
    }

    // 7. allowlists and the key
    @Test fun defaultDenyForAppsAndSites() = runTest {
        val p = AccessPolicy(AccessPolicy.DEFAULT_APPS + "com.bkash.customerapp", AccessPolicy.DEFAULT_DOMAINS + "mybank.com")
        assertFalse(p.allowsApp("com.example.unknown"))
        assertFalse(p.allowsApp("com.bkash.customerapp"))
        assertFalse(p.allowsHost("mybank.com"))
        assertFalse(p.allowsHost("example.com"))
        val d = Phone(screen(el("Menu")).copy(pkg = "other.app"))
        assertEquals(Outcome.FAILED, runner(d).run(listOf(open)).outcome)
    }

    @Test fun keyIsEncryptedAndTamperingIsRejected() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val cipher = SecretCipher { key }
        val stored = cipher.encrypt("my-api-key")
        assertFalse("my-api-key" in stored)
        assertEquals("my-api-key", cipher.decrypt(stored))
        assertEquals("", cipher.decrypt(stored.dropLast(1) + if (stored.last() == '0') '1' else '0'))
    }
}
