package com.example

import com.example.agent.instruction.*
import com.example.agent.nav.UiElement
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

private class BrowserPhone(var screen: Screen, private val browsers: Set<String> = emptySet()) : Device {
    override val ownPackage = "me"
    var taps = 0
    var opens = 0
    var questions = 0
    var allow = false
    var onTap: () -> Unit = {}
    override suspend fun openApp(nameOrPackage: String): String? = screen.pkg
    override suspend fun openUrl(url: String, browser: String?): String? { opens++; return browser }
    override suspend fun observe() = screen
    override suspend fun tap(element: UiElement): Boolean { taps++; onTap(); return true }
    override suspend fun scroll() = true
    override suspend fun back() = true
    override suspend fun confirm(question: String): Boolean { questions++; return allow }
    override suspend fun gmailCheck(email: String) = "UNKNOWN X"
    override fun isBrowser(pkg: String) = pkg in browsers
}

class SafetyRegressionTest {
    private val apps = AccessPolicy.BROWSERS + AccessPolicy.UNSUPPORTED_BROWSERS + setOf("app", "new.browser")
    private val policy = AccessPolicy(apps, setOf("example.com"))
    private fun runner(d: Device) = InstructionRunner(d, null, policy = policy) {}
    private fun page(pkg: String, url: String?) = Screen(pkg, listOf(UiElement(0, "Menu", true, key = "m")), emptyList(), url = url)
    private val open = Step(Tool.OPEN_APP, "x")
    private val tapMenu = Step(Tool.TAP, "Menu")

    @Test fun unverifiableAddressStopsInEverySupportedBrowser() = runTest {
        for (pkg in AccessPolicy.BROWSERS) for (url in listOf(null, "", "   ", "Search or type URL", "evil.test")) {
            val d = BrowserPhone(page(pkg, url))
            assertEquals("$pkg $url", Outcome.FAILED, runner(d).run(listOf(open, tapMenu)).outcome)
            assertEquals("$pkg $url", 0, d.taps)
        }
    }

    @Test fun addressLostAfterOpeningStopsTheTap() = runTest {
        val d = BrowserPhone(page("com.android.chrome", "example.com"))
        val report = InstructionRunner(d, null, policy = policy) { if ("tap:" in it) d.screen = page("com.android.chrome", "") }
            .run(listOf(open, tapMenu))
        assertEquals(Outcome.FAILED, report.outcome)
        assertEquals(0, d.taps)
    }

    @Test fun samsungAndOperaUseTheSiteAllowlist() = runTest {
        for (name in listOf("samsung", "opera")) {
            val pkg = InstructionRunner.packageOf(name)
            val step = listOf(Step(Tool.OPEN_URL, "https://example.com/a | $name"))
            assertEquals(Outcome.FINISHED_UNVERIFIED, runner(BrowserPhone(page(pkg, "example.com/a"))).run(step).outcome)
            assertEquals(Outcome.FAILED, runner(BrowserPhone(page(pkg, "evil.test/a"))).run(step).outcome)
        }
    }

    @Test fun addressBarIsReadOnlyFromTheBrowsersOwnViewId() {
        for ((pkg, ids) in AccessPolicy.URL_BARS) for (id in ids) {
            val tree = RawNode(children = listOf(RawNode(viewId = id, text = "example.com")))
            assertEquals(id, "example.com", ScreenReader.read(pkg, 1, tree).first.url)
            assertNull(id, ScreenReader.read("other.app", 1, tree).first.url)
        }
    }

    @Test fun unsupportedBrowsersAreDenied() = runTest {
        // one from the fixed list, one only the device recognises
        for (pkg in listOf("com.opera.mini.native", "new.browser")) {
            val d = BrowserPhone(page(pkg, "example.com"), setOf("new.browser"))
            assertEquals(pkg, Outcome.FAILED, runner(d).run(listOf(open, tapMenu)).outcome)
            runner(d).run(listOf(Step(Tool.OPEN_URL, "https://example.com/ | $pkg")))
            assertEquals(pkg, 0, d.opens)
            assertEquals(pkg, 0, d.taps)
        }
    }

    private val risky = listOf("Withdraw", "Withdrawal", "Unsubscribe", "Disable", "Deactivate", "Turn off", "Turn\nOff",
        "Turn\u00A0off", "Turn-off", "Switch off", "Opt out", "Revoke access", "Unlink", "Disconnect",
        "Cancel subscription", "Close account", "Delete", "Pay")

    @Test fun userWrittenRiskyTapsNeedApproval() = runTest {
        for (label in risky) for (allow in listOf(false, true)) {
            val d = BrowserPhone(Screen("app", listOf(UiElement(0, label, true, key = "k")), emptyList()))
            d.allow = allow
            d.onTap = { d.screen = Screen("app", emptyList(), listOf("done")) }
            runner(d).run(listOf(open, Step(Tool.TAP, label)))
            assertEquals(label, 1, d.questions)
            assertEquals(label, if (allow) 1 else 0, d.taps)
        }
    }

    @Test fun genericButtonOnARiskyScreenNeedsApproval() =
        assertTrue(SafetyPolicy.needsConfirmation("OK", listOf("Turn\noff 2-step protection?")))

    @Test fun harmlessLabelsStayUnprompted() =
        listOf("Menu", "Library", "Switch account", "History", "Cancel", "Information")
            .forEach { assertFalse(it, SafetyPolicy.needsConfirmation(it, emptyList())) }
}
