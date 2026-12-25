package com.example

import com.example.agent.instruction.*
import com.example.agent.nav.UiElement
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

private class FakeDevice(var screen: Screen) : Device {
    override val ownPackage = "me"
    var taps = 0
    var scrolls = 0
    var allow = false
    var onTap: () -> Unit = {}
    var checkResult = "UNKNOWN X"
    override suspend fun openApp(nameOrPackage: String): String? = screen.pkg
    override suspend fun openUrl(url: String, browser: String?): String? = screen.pkg
    override suspend fun observe() = screen
    override suspend fun tap(element: UiElement): Boolean { taps++; onTap(); return true }
    override suspend fun scroll(): Boolean { scrolls++; return true }
    override suspend fun back() = true
    override suspend fun confirm(question: String) = allow
    override suspend fun gmailCheck(email: String) = checkResult
}

class InstructionTest {
    private fun screen(vararg labels: String, texts: List<String> = emptyList()) =
        Screen("app", labels.mapIndexed { i, l -> UiElement(i, l, true) }, texts)
    private val policy = AccessPolicy(setOf("app", "com.android.chrome"), emptySet())
    private fun runner(d: Device, brain: Brain? = null) = InstructionRunner(d, brain, policy = policy) {}
    private val open = Step(Tool.OPEN_APP, "App")

    @Test fun parsesToolsGoalsAndVariables() {
        val text = "@site = https://a.test\n# note\nopen_url: {{site}} | chrome\nTap the profile picture\nback"
        val steps = InstructionParser.expand(InstructionParser.steps(text), InstructionParser.variables(text))
        assertEquals(listOf(Tool.OPEN_URL, Tool.GOAL, Tool.BACK), steps.map { it.tool })
        assertEquals("https://a.test | chrome", steps[0].arg)
        assertFalse("a.test" in InstructionParser.template(text))
    }

    @Test(expected = PlanError::class) fun rejectsOtherSchemes() {
        InstructionParser.expand(listOf(Step(Tool.OPEN_URL, "intent://x")), emptyMap())
    }

    @Test(expected = PlanError::class) fun rejectsMissingVariable() {
        InstructionParser.expand(listOf(Step(Tool.TAP, "{{x}}")), emptyMap())
    }

    @Test(expected = PlanError::class) fun plannerCannotInventUrls() {
        InstructionParser.checkPlanned(listOf(Step(Tool.OPEN_URL, "https://evil.test")), "open the site")
    }

    @Test fun safetyPolicy() {
        assertTrue(SafetyPolicy.needsConfirmation("Buy now", emptyList()))
        assertTrue(SafetyPolicy.needsConfirmation("OK", listOf("Delete this file?")))
        assertFalse(SafetyPolicy.needsConfirmation("Library", emptyList()))
        assertTrue(SafetyPolicy.blockedPackage("com.android.settings", "me"))
        assertEquals("[TARGET_ACCOUNT] [EMAIL] [NUMBER]",
            SafetyPolicy.mask("a@x.com b@x.com 123 456", listOf("a@x.com")))
    }

    @Test fun unreadableModelReplyGivesUp() = assertTrue(Action.parse("please tap it") is Action.GiveUp)

    @Test fun verifiedOnlyAfterExpect() = runTest {
        val d = FakeDevice(screen("Home"))
        assertEquals(Outcome.FINISHED_UNVERIFIED, runner(d).run(listOf(open)).outcome)
        assertEquals(Outcome.VERIFIED, runner(d).run(listOf(open, Step(Tool.EXPECT, "home"))).outcome)
    }

    @Test fun missingElementStopsAfterBoundedScrolls() = runTest {
        val d = FakeDevice(screen("Home"))
        assertEquals(Outcome.FAILED, runner(d).run(listOf(open, Step(Tool.TAP, "Nope"))).outcome)
        assertEquals(4, d.scrolls)
    }

    @Test fun deniedSensitiveTapIsNotPerformed() = runTest {
        val d = FakeDevice(screen("Delete"))
        assertEquals(Outcome.FAILED, runner(d).run(listOf(open, Step(Tool.TAP, "Delete"))).outcome)
        assertEquals(0, d.taps)
    }

    @Test fun ineffectiveModelTapsAreBounded() = runTest {
        val d = FakeDevice(screen("Menu"))
        val report = runner(d, Brain { _, _, _ -> "TAP 0" }).run(listOf(open, Step(Tool.GOAL, "library")))
        assertEquals(Outcome.FAILED, report.outcome)
        assertEquals(3, d.taps)
    }

    @Test fun modelCannotClaimSuccessWithoutEvidence() = runTest {
        val d = FakeDevice(screen("Home"))
        val report = runner(d, Brain { _, _, _ -> "DONE Library opened" }).run(listOf(open, Step(Tool.GOAL, "library")))
        assertEquals(Outcome.FAILED, report.outcome)
    }

    @Test fun passwordFieldStopsTheRun() = runTest {
        val d = FakeDevice(screen("Next").copy(hasPasswordField = true))
        assertTrue("PASSWORD_REQUIRED" in runner(d).run(listOf(open)).detail)
    }

    @Test fun checkerUnknownIsNeverUpgraded() = runTest {
        val d = FakeDevice(screen("Home"))
        val check = listOf(Step(Tool.GMAIL_CHECK, "a@x.com"))
        assertEquals(Outcome.FINISHED_UNVERIFIED, runner(d).run(check).outcome)
    }
}
