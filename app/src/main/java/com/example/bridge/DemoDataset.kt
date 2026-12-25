package com.example.bridge

import com.example.core.PageReadInput
import com.example.core.RuleEngine

data class DemoAccountSample(
    val gmailId: String,
    val pageInput: PageReadInput,
    val note: String
)

/**
 * Clearly labeled synthetic demo dataset so the user can exercise START, PAUSE, STOP,
 * exact deterministic rule matching, safety pause recovery, final report, and CSV export
 * without connecting a real browser extension.
 */
object DemoDataset {
    val samples: List<DemoAccountSample> = listOf(
        DemoAccountSample(
            gmailId = "alex.rivera.demo@gmail.com",
            pageInput = PageReadInput(
                visibleText = "${RuleEngine.AVAILABLE_PREFIX} to identify you and across Google services, ${RuleEngine.AVAILABLE_SUFFIX}",
                identityVerified = true
            ),
            note = "Exact AVAILABLE prefix & suffix match"
        ),
        DemoAccountSample(
            gmailId = "billing.primary.demo@gmail.com",
            pageInput = PageReadInput(
                visibleText = RuleEngine.UNAVAILABLE_EXACT,
                identityVerified = true
            ),
            note = "Exact UNAVAILABLE verbatim match"
        ),
        DemoAccountSample(
            gmailId = "ops.alerts.demo@gmail.com",
            pageInput = PageReadInput(
                visibleText = "${RuleEngine.AVAILABLE_PREFIX} for sign-in, security alerts, and personalization, ${RuleEngine.AVAILABLE_SUFFIX}",
                identityVerified = true
            ),
            note = "Exact AVAILABLE prefix & suffix match"
        ),
        DemoAccountSample(
            gmailId = "verify.check.demo@gmail.com",
            pageInput = PageReadInput(
                visibleText = "",
                identityVerified = true,
                captchaDetected = true
            ),
            note = "Triggers safety pause on CAPTCHA"
        ),
        DemoAccountSample(
            gmailId = "archive.2019.demo@gmail.com",
            pageInput = PageReadInput(
                visibleText = RuleEngine.UNAVAILABLE_EXACT,
                identityVerified = true
            ),
            note = "Exact UNAVAILABLE verbatim match"
        ),
        DemoAccountSample(
            gmailId = "studio.notes.demo@gmail.com",
            pageInput = PageReadInput(
                visibleText = "This email address is managed by your workspace organization.",
                identityVerified = true
            ),
            note = "Unmatched copy produces UNKNOWN"
        )
    )
}
