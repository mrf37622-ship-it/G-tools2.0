package com.example.core

/**
 * Deterministic result statuses for Google Account email availability checks.
 * AI must never override these values.
 */
enum class AccountStatus(val label: String) {
    AVAILABLE("AVAILABLE"),
    UNAVAILABLE("UNAVAILABLE"),
    UNKNOWN("UNKNOWN")
}

/**
 * Execution mode for the dashboard.
 * LIVE_EXTENSION communicates strictly with a separately authorized browser extension.
 * DEMO_LOCAL runs a clearly labeled local walkthrough using synthetic records.
 */
enum class RunMode(val label: String) {
    DEMO_LOCAL("Demo Mode"),
    LIVE_EXTENSION("Live Extension")
}

/**
 * Overall state machine for the check runner.
 */
enum class RunState {
    IDLE,
    RUNNING,
    PAUSED,
    PAUSED_SAFETY,
    STOPPED,
    COMPLETED
}

/**
 * 8-step workflow defined for G Tools.
 */
enum class WorkflowStep(val stepNumber: Int, val title: String, val detail: String) {
    CONNECT(
        1,
        "Connect extension",
        "Connect to the separately authorized G Tools browser extension."
    ),
    DETECT_IDENTITY(
        2,
        "Detect active identity",
        "Read the currently active Gmail identity from the verified browser tab."
    ),
    OPEN_EMAIL_PAGE(
        3,
        "Open email page",
        "Navigate the browser tab to the Google Account email settings page."
    ),
    READ_TEXT(
        4,
        "Read visible text",
        "Extract the visible explanatory text from the Google Account email page."
    ),
    APPLY_RULES(
        5,
        "Apply exact rules",
        "Run the deterministic rule matcher with zero AI override."
    ),
    RECORD_RESULT(
        6,
        "Record Gmail ID & status",
        "Append the verified Gmail ID and deterministic status to in-memory results."
    ),
    SWITCH_ACCOUNT(
        7,
        "Switch to next account",
        "Advance only where extension permissions and supported APIs verify switching."
    ),
    SAFETY_PAUSE(
        8,
        "Safety pause guard",
        "Pause immediately on CAPTCHA, 2FA, unexpected redirects, or identity uncertainty."
    )
}

enum class PauseReason(val label: String) {
    USER_PAUSED("Paused by user"),
    CAPTCHA("CAPTCHA detected"),
    TWO_FACTOR("2FA prompt detected"),
    UNEXPECTED_REDIRECT("Unexpected redirect detected"),
    IDENTITY_UNCERTAIN("Active Gmail identity could not be verified"),
    EXTENSION_DISCONNECTED("Browser extension disconnected"),
    SWITCHING_UNVERIFIED("Account switching is not verified by this extension")
}

data class PageReadInput(
    val visibleText: String,
    val identityVerified: Boolean = true,
    val captchaDetected: Boolean = false,
    val twoFactorDetected: Boolean = false,
    val unexpectedRedirect: Boolean = false,
    val conflictingSignals: Boolean = false
)

data class RuleEvaluation(
    val status: AccountStatus,
    val ruleCode: String,
    val reason: String,
    val shouldPause: Boolean,
    val pauseReason: PauseReason? = null,
    val normalizedSnippet: String = ""
)

data class AccountCheckResult(
    val id: String,
    val gmailId: String,
    val status: AccountStatus,
    val ruleCode: String,
    val reason: String,
    val observedText: String,
    val checkedAtEpochMs: Long,
    val isDemo: Boolean
)

data class ExtensionCapabilities(
    val detectIdentityVerified: Boolean = false,
    val openEmailPageVerified: Boolean = false,
    val readVisibleTextVerified: Boolean = false,
    val accountSwitchingVerified: Boolean = false,
    val extensionName: String = "",
    val extensionVersion: String = ""
) {
    val allCoreVerified: Boolean
        get() = detectIdentityVerified && openEmailPageVerified && readVisibleTextVerified
}

enum class BridgeConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

enum class LogSeverity {
    INFO,
    SUCCESS,
    WARN,
    ERROR
}

data class ProtocolLogEntry(
    val id: Long,
    val timestampLabel: String,
    val tag: String,
    val message: String,
    val severity: LogSeverity
)

data class FinalReportSummary(
    val mode: RunMode,
    val totalChecked: Int,
    val availableCount: Int,
    val unavailableCount: Int,
    val unknownCount: Int,
    val startedAtEpochMs: Long?,
    val endedAtEpochMs: Long?,
    val finalRunState: RunState,
    val pauseReason: PauseReason?
) {
    val availableRatePercent: Int
        get() = if (totalChecked == 0) 0 else ((availableCount * 100f) / totalChecked).toInt()
}
