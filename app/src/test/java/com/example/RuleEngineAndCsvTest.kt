package com.example

import com.example.bridge.BridgeEndpointValidator
import com.example.core.AccountCheckResult
import com.example.core.AccountStatus
import com.example.core.CsvExporter
import com.example.core.PageReadInput
import com.example.core.PauseReason
import com.example.core.RuleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleEngineAndCsvTest {

    @Test
    fun `AVAILABLE rule matches exact prefix and suffix`() {
        val text = "${RuleEngine.AVAILABLE_PREFIX} to help personalize Google services, ${RuleEngine.AVAILABLE_SUFFIX}"
        val eval = RuleEngine.evaluate(PageReadInput(visibleText = text))
        assertEquals(AccountStatus.AVAILABLE, eval.status)
        assertEquals(RuleEngine.CODE_AVAILABLE_EXACT_BOUNDARY, eval.ruleCode)
        assertFalse(eval.shouldPause)
    }

    @Test
    fun `AVAILABLE rule rejects wrong suffix`() {
        val text = "${RuleEngine.AVAILABLE_PREFIX} to help personalize Google services."
        val eval = RuleEngine.evaluate(PageReadInput(visibleText = text))
        assertEquals(AccountStatus.UNKNOWN, eval.status)
    }

    @Test
    fun `UNAVAILABLE rule matches exact verbatim string with curly apostrophe`() {
        val eval = RuleEngine.evaluate(PageReadInput(visibleText = RuleEngine.UNAVAILABLE_EXACT))
        assertEquals(AccountStatus.UNAVAILABLE, eval.status)
        assertEquals(RuleEngine.CODE_UNAVAILABLE_EXACT_TEXT, eval.ruleCode)
        assertFalse(eval.shouldPause)
    }

    @Test
    fun `UNAVAILABLE rule accepts straight apostrophe`() {
        val straight = "The address used to identify your Google Account to you and others. You can't change this address."
        val eval = RuleEngine.evaluate(PageReadInput(visibleText = straight))
        assertEquals(AccountStatus.UNAVAILABLE, eval.status)
    }

    @Test
    fun `CAPTCHA always overrides valid AVAILABLE text and pauses`() {
        val validText = "${RuleEngine.AVAILABLE_PREFIX} x ${RuleEngine.AVAILABLE_SUFFIX}"
        val eval = RuleEngine.evaluate(PageReadInput(visibleText = validText, captchaDetected = true))
        assertEquals(AccountStatus.UNKNOWN, eval.status)
        assertTrue(eval.shouldPause)
        assertEquals(PauseReason.CAPTCHA, eval.pauseReason)
    }

    @Test
    fun `twoFactor redirect and unverified identity all return UNKNOWN and pause`() {
        val twoFa = RuleEngine.evaluate(PageReadInput("x", twoFactorDetected = true))
        assertEquals(AccountStatus.UNKNOWN, twoFa.status)
        assertEquals(PauseReason.TWO_FACTOR, twoFa.pauseReason)

        val redirect = RuleEngine.evaluate(PageReadInput("x", unexpectedRedirect = true))
        assertEquals(AccountStatus.UNKNOWN, redirect.status)
        assertEquals(PauseReason.UNEXPECTED_REDIRECT, redirect.pauseReason)

        val unverified = RuleEngine.evaluate(PageReadInput("x", identityVerified = false))
        assertEquals(AccountStatus.UNKNOWN, unverified.status)
        assertEquals(PauseReason.IDENTITY_UNCERTAIN, unverified.pauseReason)
    }

    @Test
    fun `missing and conflicting signals return UNKNOWN`() {
        val missing = RuleEngine.evaluate(PageReadInput("   "))
        assertEquals(AccountStatus.UNKNOWN, missing.status)
        assertEquals(RuleEngine.CODE_UNKNOWN_MISSING, missing.ruleCode)

        val conflict = RuleEngine.evaluate(
            PageReadInput(RuleEngine.UNAVAILABLE_EXACT, conflictingSignals = true)
        )
        assertEquals(AccountStatus.UNKNOWN, conflict.status)
        assertEquals(RuleEngine.CODE_UNKNOWN_CONFLICT, conflict.ruleCode)
    }

    @Test
    fun `CsvExporter escapes commas quotes and neutralizes formulas`() {
        val csv = CsvExporter.toCsv(
            listOf(
                AccountCheckResult(
                    id = "1",
                    gmailId = "=cmd@gmail.com",
                    status = AccountStatus.AVAILABLE,
                    ruleCode = "TEST",
                    reason = "Matched, \"quoted\"",
                    observedText = "",
                    checkedAtEpochMs = 0L,
                    isDemo = true
                )
            )
        )
        assertTrue(csv.contains("Gmail ID,Status,Rule Code,Source,Checked At (UTC),Reason"))
        assertTrue(csv.contains("'=cmd@gmail.com"))
        assertTrue(csv.contains("\"Matched, \"\"quoted\"\"\""))
    }

    @Test
    fun `BridgeEndpointValidator allows only loopback ws or tls wss`() {
        assertTrue(BridgeEndpointValidator.isValid("ws://127.0.0.1:47321/gtools-bridge"))
        assertTrue(BridgeEndpointValidator.isValid("ws://localhost:8080/bridge"))
        assertTrue(BridgeEndpointValidator.isValid("wss://bridge.example.com/ws"))
        assertFalse(BridgeEndpointValidator.isValid("ws://example.com/ws"))
        assertFalse(BridgeEndpointValidator.isValid("http://127.0.0.1:8080"))
        assertFalse(BridgeEndpointValidator.isValid("not-a-url"))
    }
}
