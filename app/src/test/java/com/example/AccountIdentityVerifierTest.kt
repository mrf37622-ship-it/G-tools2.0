package com.example

import com.example.agent.AccountIdentityVerifier as V
import com.example.agent.PageParser
import com.example.core.RuleEngine
import org.junit.Assert.*
import org.junit.Test

class AccountIdentityVerifierTest {
    @Test fun singleIdentity() =
        assertEquals("a@gmail.com", V.activeEmail(listOf("Google Account: A (A@gmail.com)")))

    @Test fun conflictingIdentities() =
        assertNull(V.activeEmail(listOf("Google Account: A (a@gmail.com)", "Google Account: B (b@gmail.com)")))

    @Test fun emailOutsideControlIsNotIdentity() = assertNull(V.activeEmail(listOf("a@gmail.com")))

    @Test fun strictUrl() {
        assertTrue(V.isTargetUrl("myaccount.google.com/email?continue=x"))
        assertFalse(V.isTargetUrl("myaccount.google.com/emails"))
        assertFalse(V.isTargetUrl("myaccount.google.com.evil.test/email"))
    }

    @Test fun numberedAccountUrl() {
        assertTrue(V.isTargetUrl("myaccount.google.com/u/1/email"))
        assertFalse(V.isTargetUrl("myaccount.google.com/u/x/email"))
        assertFalse(V.isTargetUrl("evil.test/myaccount.google.com/email"))
    }

    @Test fun accountRowNeedsWholeAddress() {
        assertTrue(V.rowMatches("Name\nA@gmail.com", "a@gmail.com"))
        assertFalse(V.rowMatches("aa@gmail.com", "a@gmail.com"))
    }

    @Test fun sectionWithoutItsOwnEmailIsRejected() = assertNull(
        PageParser.parse(listOf("a@gmail.com", "Google Account email", RuleEngine.UNAVAILABLE_EXACT), "a@gmail.com"))
}
