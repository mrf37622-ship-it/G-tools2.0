package com.example.core

/**
 * Pure Kotlin deterministic rule engine for G Tools.
 *
 * Strictly zero AI involvement, zero fuzzy matching, zero heuristic overrides.
 * Designed to be standalone and easy to unit-test on JVM or Termux.
 */
object RuleEngine {

    const val AVAILABLE_PREFIX = "Your Google Account email is used"
    const val AVAILABLE_SUFFIX = "including to provide more relevant ads."

    // Exact text includes typographic apostrophe (U+2019: ’) as specified.
    const val UNAVAILABLE_EXACT =
        "The address used to identify your Google Account to you and others. You can\u2019t change this address."

    const val CODE_AVAILABLE_EXACT_BOUNDARY = "RULE_AVAILABLE_PREFIX_SUFFIX"
    const val CODE_UNAVAILABLE_EXACT_TEXT = "RULE_UNAVAILABLE_EXACT"
    const val CODE_UNKNOWN_CAPTCHA = "GUARD_CAPTCHA"
    const val CODE_UNKNOWN_TWO_FACTOR = "GUARD_TWO_FACTOR"
    const val CODE_UNKNOWN_REDIRECT = "GUARD_REDIRECT"
    const val CODE_UNKNOWN_IDENTITY = "GUARD_UNVERIFIED_IDENTITY"
    const val CODE_UNKNOWN_CONFLICT = "GUARD_CONFLICTING_SIGNALS"
    const val CODE_UNKNOWN_MISSING = "RULE_UNKNOWN_MISSING_TEXT"
    const val CODE_UNKNOWN_UNMATCHED = "RULE_UNKNOWN_NO_EXACT_MATCH"

    fun evaluate(input: PageReadInput): RuleEvaluation {
        val trimmed = input.visibleText.trim()
        val snippet = if (trimmed.length > 220) trimmed.take(220) + "…" else trimmed

        // Safety & identity uncertainty guards always take priority and pause the workflow.
        if (input.captchaDetected) {
            return RuleEvaluation(
                status = AccountStatus.UNKNOWN,
                ruleCode = CODE_UNKNOWN_CAPTCHA,
                reason = "CAPTCHA challenge detected on the page. Workflow must pause.",
                shouldPause = true,
                pauseReason = PauseReason.CAPTCHA,
                normalizedSnippet = snippet
            )
        }
        if (input.twoFactorDetected) {
            return RuleEvaluation(
                status = AccountStatus.UNKNOWN,
                ruleCode = CODE_UNKNOWN_TWO_FACTOR,
                reason = "2FA verification prompt detected. Workflow must pause.",
                shouldPause = true,
                pauseReason = PauseReason.TWO_FACTOR,
                normalizedSnippet = snippet
            )
        }
        if (input.unexpectedRedirect) {
            return RuleEvaluation(
                status = AccountStatus.UNKNOWN,
                ruleCode = CODE_UNKNOWN_REDIRECT,
                reason = "Browser redirected away from the expected Google Account email page.",
                shouldPause = true,
                pauseReason = PauseReason.UNEXPECTED_REDIRECT,
                normalizedSnippet = snippet
            )
        }
        if (!input.identityVerified) {
            return RuleEvaluation(
                status = AccountStatus.UNKNOWN,
                ruleCode = CODE_UNKNOWN_IDENTITY,
                reason = "Active Gmail identity could not be verified reliably.",
                shouldPause = true,
                pauseReason = PauseReason.IDENTITY_UNCERTAIN,
                normalizedSnippet = snippet
            )
        }
        if (input.conflictingSignals) {
            return RuleEvaluation(
                status = AccountStatus.UNKNOWN,
                ruleCode = CODE_UNKNOWN_CONFLICT,
                reason = "Conflicting status text blocks detected on the page.",
                shouldPause = false,
                normalizedSnippet = snippet
            )
        }
        if (trimmed.isEmpty()) {
            return RuleEvaluation(
                status = AccountStatus.UNKNOWN,
                ruleCode = CODE_UNKNOWN_MISSING,
                reason = "Visible Google Account email text is missing or empty.",
                shouldPause = false,
                normalizedSnippet = ""
            )
        }

        val matchesAvailable =
            trimmed.startsWith(AVAILABLE_PREFIX) && trimmed.endsWith(AVAILABLE_SUFFIX)
        val matchesUnavailable = trimmed.replace('\'', '\u2019') == UNAVAILABLE_EXACT

        return when {
            matchesAvailable && matchesUnavailable -> RuleEvaluation(
                status = AccountStatus.UNKNOWN,
                ruleCode = CODE_UNKNOWN_CONFLICT,
                reason = "Text unexpectedly satisfied both rules simultaneously.",
                shouldPause = false,
                normalizedSnippet = snippet
            )
            matchesAvailable -> RuleEvaluation(
                status = AccountStatus.AVAILABLE,
                ruleCode = CODE_AVAILABLE_EXACT_BOUNDARY,
                reason = "Starts with \"$AVAILABLE_PREFIX\" and ends with \"$AVAILABLE_SUFFIX\".",
                shouldPause = false,
                normalizedSnippet = snippet
            )
            matchesUnavailable -> RuleEvaluation(
                status = AccountStatus.UNAVAILABLE,
                ruleCode = CODE_UNAVAILABLE_EXACT_TEXT,
                reason = "Matched exact UNAVAILABLE text verbatim.",
                shouldPause = false,
                normalizedSnippet = snippet
            )
            else -> RuleEvaluation(
                status = AccountStatus.UNKNOWN,
                ruleCode = CODE_UNKNOWN_UNMATCHED,
                reason = "Text did not satisfy the exact AVAILABLE boundary rule or exact UNAVAILABLE string.",
                shouldPause = false,
                normalizedSnippet = snippet
            )
        }
    }
}
