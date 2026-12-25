package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.bridge.BridgeProtocol
import com.example.bridge.BridgeResult
import com.example.bridge.DemoDataset
import com.example.bridge.ExtensionBridge
import com.example.bridge.WebSocketExtensionBridge
import com.example.core.AccountCheckResult
import com.example.core.AccountStatus
import com.example.core.BridgeConnectionState
import com.example.core.CsvExporter
import com.example.core.ExtensionCapabilities
import com.example.core.FinalReportSummary
import com.example.core.LogSeverity
import com.example.core.PageReadInput
import com.example.core.PauseReason
import com.example.core.ProtocolLogEntry
import com.example.core.RuleEngine
import com.example.core.RuleEvaluation
import com.example.core.RunMode
import com.example.core.RunState
import com.example.core.WorkflowStep
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class SandboxState(
    val text: String = "",
    val identityVerified: Boolean = true,
    val captchaDetected: Boolean = false,
    val twoFactorDetected: Boolean = false,
    val unexpectedRedirect: Boolean = false,
    val conflictingSignals: Boolean = false,
    val evaluation: RuleEvaluation? = null
)

data class GToolsUiState(
    val runMode: RunMode = RunMode.DEMO_LOCAL,
    val runState: RunState = RunState.IDLE,
    val currentStep: WorkflowStep = WorkflowStep.CONNECT,
    val activeGmailId: String? = null,
    val pauseReason: PauseReason? = null,
    val totalPlanned: Int = DemoDataset.samples.size,
    val results: List<AccountCheckResult> = emptyList(),
    val statusFilter: AccountStatus? = null,
    val selectedResult: AccountCheckResult? = null,
    val showFinalReportSheet: Boolean = false,
    val startedAtEpochMs: Long? = null,
    val endedAtEpochMs: Long? = null,
    val bridgeEndpoint: String = BridgeProtocol.DEFAULT_ENDPOINT,
    val bridgeConnectionState: BridgeConnectionState = BridgeConnectionState.DISCONNECTED,
    val bridgeCapabilities: ExtensionCapabilities = ExtensionCapabilities(),
    val bridgeError: String? = null,
    val protocolLogs: List<ProtocolLogEntry> = emptyList(),
    val sandbox: SandboxState = SandboxState()
) {
    val totalCount: Int get() = results.size
    val availableCount: Int get() = results.count { it.status == AccountStatus.AVAILABLE }
    val unavailableCount: Int get() = results.count { it.status == AccountStatus.UNAVAILABLE }
    val unknownCount: Int get() = results.count { it.status == AccountStatus.UNKNOWN }

    val progressFraction: Float
        get() = when {
            runMode == RunMode.DEMO_LOCAL && totalPlanned > 0 ->
                (totalCount.toFloat() / totalPlanned.toFloat()).coerceIn(0f, 1f)
            runState == RunState.COMPLETED && totalCount > 0 -> 1f
            runState == RunState.RUNNING -> ((currentStep.stepNumber.toFloat()) / 8f).coerceIn(0f, 1f)
            else -> 0f
        }

    val filteredResults: List<AccountCheckResult>
        get() = if (statusFilter == null) results else results.filter { it.status == statusFilter }

    fun toFinalReport(): FinalReportSummary = FinalReportSummary(
        mode = runMode,
        totalChecked = totalCount,
        availableCount = availableCount,
        unavailableCount = unavailableCount,
        unknownCount = unknownCount,
        startedAtEpochMs = startedAtEpochMs,
        endedAtEpochMs = endedAtEpochMs,
        finalRunState = runState,
        pauseReason = pauseReason
    )
}

class GToolsViewModel(
    private val extensionBridge: ExtensionBridge = WebSocketExtensionBridge(),
    private val demoStepDelayMs: Long = 260L
) : ViewModel() {

    private val _uiState = MutableStateFlow(GToolsUiState())
    val uiState: StateFlow<GToolsUiState> = _uiState.asStateFlow()

    private val logIdGen = AtomicLong(1L)
    private val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.US)

    private var runnerJob: Job? = null
    private var nextDemoIndex = 0
    private val seenLiveEmails = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            extensionBridge.connectionState.collect { conn ->
                _uiState.update { it.copy(bridgeConnectionState = conn) }
            }
        }
        viewModelScope.launch {
            extensionBridge.capabilities.collect { caps ->
                _uiState.update { it.copy(bridgeCapabilities = caps) }
            }
        }
        viewModelScope.launch {
            extensionBridge.lastError.collect { err ->
                _uiState.update { it.copy(bridgeError = err) }
            }
        }
        appendLog("SYSTEM", "G Tools initialized. No credentials, cookies, or tokens stored.", LogSeverity.INFO)
    }

    fun selectMode(mode: RunMode) {
        if (_uiState.value.runState == RunState.RUNNING) return
        stop()
        _uiState.update {
            it.copy(
                runMode = mode,
                runState = RunState.IDLE,
                currentStep = WorkflowStep.CONNECT,
                activeGmailId = null,
                pauseReason = null,
                totalPlanned = if (mode == RunMode.DEMO_LOCAL) DemoDataset.samples.size else 0
            )
        }
        appendLog("MODE", "Switched to ${mode.label}.", LogSeverity.INFO)
    }

    fun startOrResume() {
        val current = _uiState.value
        if (current.runState == RunState.RUNNING) return

        val isResuming = current.runState == RunState.PAUSED || current.runState == RunState.PAUSED_SAFETY
        if (!isResuming) {
            nextDemoIndex = 0
            seenLiveEmails.clear()
            _uiState.update {
                it.copy(
                    results = emptyList(),
                    pauseReason = null,
                    startedAtEpochMs = System.currentTimeMillis(),
                    endedAtEpochMs = null,
                    activeGmailId = null,
                    statusFilter = null,
                    showFinalReportSheet = false,
                    totalPlanned = if (it.runMode == RunMode.DEMO_LOCAL) DemoDataset.samples.size else 0
                )
            }
        }

        if (current.runMode == RunMode.DEMO_LOCAL) {
            launchDemoRun(isResuming)
        } else {
            launchLiveExtensionRun(isResuming)
        }
    }

    fun pause() {
        if (_uiState.value.runState != RunState.RUNNING) return
        runnerJob?.cancel()
        runnerJob = null
        _uiState.update {
            it.copy(
                runState = RunState.PAUSED,
                pauseReason = PauseReason.USER_PAUSED
            )
        }
        appendLog("CONTROL", "Workflow paused by user.", LogSeverity.WARN)
    }

    fun stop() {
        runnerJob?.cancel()
        runnerJob = null
        val prev = _uiState.value.runState
        if (prev == RunState.IDLE || prev == RunState.COMPLETED) return
        _uiState.update {
            it.copy(
                runState = RunState.STOPPED,
                activeGmailId = null,
                endedAtEpochMs = System.currentTimeMillis(),
                pauseReason = null
            )
        }
        appendLog("CONTROL", "Workflow stopped. Recorded results retained in memory for export.", LogSeverity.WARN)
    }

    fun clearResults() {
        if (_uiState.value.runState == RunState.RUNNING) return
        nextDemoIndex = 0
        seenLiveEmails.clear()
        _uiState.update {
            it.copy(
                results = emptyList(),
                runState = RunState.IDLE,
                currentStep = WorkflowStep.CONNECT,
                activeGmailId = null,
                pauseReason = null,
                startedAtEpochMs = null,
                endedAtEpochMs = null,
                statusFilter = null,
                selectedResult = null,
                showFinalReportSheet = false
            )
        }
        appendLog("RESULTS", "In-memory results cleared.", LogSeverity.INFO)
    }

    fun setStatusFilter(filter: AccountStatus?) {
        _uiState.update { it.copy(statusFilter = filter) }
    }

    fun selectResult(result: AccountCheckResult?) {
        _uiState.update { it.copy(selectedResult = result) }
    }

    fun setFinalReportVisible(visible: Boolean) {
        _uiState.update { it.copy(showFinalReportSheet = visible) }
    }

    fun updateBridgeEndpoint(endpoint: String) {
        _uiState.update { it.copy(bridgeEndpoint = endpoint, bridgeError = null) }
    }

    fun connectBridge() {
        val endpoint = _uiState.value.bridgeEndpoint
        viewModelScope.launch {
            appendLog("BRIDGE", "Connecting to $endpoint…", LogSeverity.INFO)
            when (val res = extensionBridge.connect(endpoint)) {
                is BridgeResult.Success -> {
                    val caps = res.value
                    appendLog(
                        "BRIDGE",
                        "Connected: ${caps.extensionName} v${caps.extensionVersion} | switchVerified=${caps.accountSwitchingVerified}",
                        LogSeverity.SUCCESS
                    )
                }
                is BridgeResult.Failure -> {
                    appendLog("BRIDGE", "Connect failed: ${res.reason}", LogSeverity.ERROR)
                }
            }
        }
    }

    fun disconnectBridge() {
        extensionBridge.disconnect()
        appendLog("BRIDGE", "Disconnected from extension bridge.", LogSeverity.INFO)
    }

    fun buildCsvContent(): String = CsvExporter.toCsv(_uiState.value.results)

    fun buildReportText(): String {
        val state = _uiState.value
        return CsvExporter.toTextReport(state.toFinalReport(), state.results)
    }

    // Rule Evaluator Sandbox actions
    fun updateSandboxText(text: String) {
        _uiState.update { it.copy(sandbox = it.sandbox.copy(text = text)) }
    }

    fun updateSandboxFlags(
        identityVerified: Boolean = _uiState.value.sandbox.identityVerified,
        captchaDetected: Boolean = _uiState.value.sandbox.captchaDetected,
        twoFactorDetected: Boolean = _uiState.value.sandbox.twoFactorDetected,
        unexpectedRedirect: Boolean = _uiState.value.sandbox.unexpectedRedirect,
        conflictingSignals: Boolean = _uiState.value.sandbox.conflictingSignals
    ) {
        _uiState.update {
            it.copy(
                sandbox = it.sandbox.copy(
                    identityVerified = identityVerified,
                    captchaDetected = captchaDetected,
                    twoFactorDetected = twoFactorDetected,
                    unexpectedRedirect = unexpectedRedirect,
                    conflictingSignals = conflictingSignals
                )
            )
        }
    }

    fun evaluateSandbox() {
        val s = _uiState.value.sandbox
        val result = RuleEngine.evaluate(
            PageReadInput(
                visibleText = s.text,
                identityVerified = s.identityVerified,
                captchaDetected = s.captchaDetected,
                twoFactorDetected = s.twoFactorDetected,
                unexpectedRedirect = s.unexpectedRedirect,
                conflictingSignals = s.conflictingSignals
            )
        )
        _uiState.update { it.copy(sandbox = it.sandbox.copy(evaluation = result)) }
    }

    fun loadSandboxPreset(preset: String) {
        when (preset) {
            "AVAILABLE" -> _uiState.update {
                it.copy(
                    sandbox = SandboxState(
                        text = "${RuleEngine.AVAILABLE_PREFIX} across Google services, ${RuleEngine.AVAILABLE_SUFFIX}"
                    )
                )
            }
            "UNAVAILABLE" -> _uiState.update {
                it.copy(sandbox = SandboxState(text = RuleEngine.UNAVAILABLE_EXACT))
            }
            "CAPTCHA" -> _uiState.update {
                it.copy(sandbox = SandboxState(text = "", captchaDetected = true))
            }
            "UNKNOWN" -> _uiState.update {
                it.copy(sandbox = SandboxState(text = "Managed by organization policy."))
            }
        }
        evaluateSandbox()
    }

    private fun launchDemoRun(isResuming: Boolean) {
        runnerJob?.cancel()
        runnerJob = viewModelScope.launch {
            try {
                _uiState.update { it.copy(runState = RunState.RUNNING, pauseReason = null) }
                appendLog(
                    "DEMO",
                    if (isResuming) "Resuming synthetic demo walkthrough at #${nextDemoIndex + 1}."
                    else "Starting synthetic demo walkthrough (${DemoDataset.samples.size} sample accounts).",
                    LogSeverity.INFO
                )

                val samples = DemoDataset.samples
                while (nextDemoIndex < samples.size) {
                    val sample = samples[nextDemoIndex]

                    _uiState.update { it.copy(currentStep = WorkflowStep.CONNECT) }
                    delay(demoStepDelayMs / 2)

                    _uiState.update {
                        it.copy(
                            currentStep = WorkflowStep.DETECT_IDENTITY,
                            activeGmailId = sample.gmailId
                        )
                    }
                    delay(demoStepDelayMs)

                    _uiState.update { it.copy(currentStep = WorkflowStep.OPEN_EMAIL_PAGE) }
                    delay(demoStepDelayMs)

                    _uiState.update { it.copy(currentStep = WorkflowStep.READ_TEXT) }
                    delay(demoStepDelayMs)

                    _uiState.update { it.copy(currentStep = WorkflowStep.APPLY_RULES) }
                    val evaluation = RuleEngine.evaluate(sample.pageInput)
                    delay(demoStepDelayMs / 2)

                    _uiState.update { it.copy(currentStep = WorkflowStep.RECORD_RESULT) }
                    val record = AccountCheckResult(
                        id = "demo-$nextDemoIndex-${System.currentTimeMillis()}",
                        gmailId = sample.gmailId,
                        status = evaluation.status,
                        ruleCode = evaluation.ruleCode,
                        reason = evaluation.reason,
                        observedText = evaluation.normalizedSnippet,
                        checkedAtEpochMs = System.currentTimeMillis(),
                        isDemo = true
                    )
                    _uiState.update { it.copy(results = it.results + record) }
                    appendLog(
                        "RESULT",
                        "${sample.gmailId} -> ${evaluation.status.label} (${evaluation.ruleCode})",
                        severityForStatus(evaluation.status)
                    )

                    nextDemoIndex++

                    if (evaluation.shouldPause && evaluation.pauseReason != null) {
                        _uiState.update {
                            it.copy(
                                currentStep = WorkflowStep.SAFETY_PAUSE,
                                runState = RunState.PAUSED_SAFETY,
                                pauseReason = evaluation.pauseReason
                            )
                        }
                        appendLog(
                            "SAFETY",
                            "Paused on ${sample.gmailId}: ${evaluation.pauseReason.label}. Tap RESUME after review.",
                            LogSeverity.WARN
                        )
                        return@launch
                    }

                    if (nextDemoIndex < samples.size) {
                        _uiState.update { it.copy(currentStep = WorkflowStep.SWITCH_ACCOUNT) }
                        delay(demoStepDelayMs)
                    }
                }

                _uiState.update {
                    it.copy(
                        runState = RunState.COMPLETED,
                        activeGmailId = null,
                        pauseReason = null,
                        endedAtEpochMs = System.currentTimeMillis()
                    )
                }
                appendLog("DEMO", "Demo walkthrough completed. Ready for Final Report & CSV export.", LogSeverity.SUCCESS)
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    private fun launchLiveExtensionRun(isResuming: Boolean) {
        if (extensionBridge.connectionState.value != BridgeConnectionState.CONNECTED) {
            _uiState.update {
                it.copy(
                    runState = RunState.PAUSED_SAFETY,
                    pauseReason = PauseReason.EXTENSION_DISCONNECTED
                )
            }
            appendLog(
                "BRIDGE",
                "Cannot start Live mode: browser extension is not connected.",
                LogSeverity.ERROR
            )
            return
        }

        runnerJob?.cancel()
        runnerJob = viewModelScope.launch {
            try {
                _uiState.update { it.copy(runState = RunState.RUNNING, pauseReason = null) }
                appendLog(
                    "LIVE",
                    if (isResuming) "Resuming Live Extension workflow."
                    else "Starting Live Extension workflow.",
                    LogSeverity.INFO
                )

                var continueLoop = true
                while (continueLoop) {
                    _uiState.update { it.copy(currentStep = WorkflowStep.DETECT_IDENTITY) }
                    val identityRes = extensionBridge.detectActiveIdentity()
                    if (identityRes is BridgeResult.Failure) {
                        pauseForSafety(PauseReason.IDENTITY_UNCERTAIN, identityRes.reason)
                        return@launch
                    }
                    val identity = (identityRes as BridgeResult.Success).value
                    _uiState.update { it.copy(activeGmailId = identity.gmailId) }

                    if (!identity.verified) {
                        recordResult(
                            gmailId = identity.gmailId,
                            evaluation = RuleEngine.evaluate(
                                PageReadInput(visibleText = "", identityVerified = false)
                            ),
                            isDemo = false
                        )
                        pauseForSafety(
                            PauseReason.IDENTITY_UNCERTAIN,
                            "Active Gmail identity ${identity.gmailId} was not verified."
                        )
                        return@launch
                    }

                    if (!seenLiveEmails.add(identity.gmailId)) {
                        appendLog(
                            "LIVE",
                            "Identity ${identity.gmailId} already checked; stopping to prevent loop.",
                            LogSeverity.INFO
                        )
                        break
                    }

                    _uiState.update { it.copy(currentStep = WorkflowStep.OPEN_EMAIL_PAGE) }
                    val openRes = extensionBridge.openAccountEmailPage()
                    if (openRes is BridgeResult.Failure) {
                        pauseForSafety(
                            if (openRes.isSafetyPause) PauseReason.UNEXPECTED_REDIRECT
                            else PauseReason.EXTENSION_DISCONNECTED,
                            openRes.reason
                        )
                        return@launch
                    }

                    _uiState.update { it.copy(currentStep = WorkflowStep.READ_TEXT) }
                    val readRes = extensionBridge.readVisibleEmailText()
                    if (readRes is BridgeResult.Failure) {
                        pauseForSafety(PauseReason.EXTENSION_DISCONNECTED, readRes.reason)
                        return@launch
                    }
                    val pageInput = (readRes as BridgeResult.Success).value

                    _uiState.update { it.copy(currentStep = WorkflowStep.APPLY_RULES) }
                    val evaluation = RuleEngine.evaluate(pageInput)

                    _uiState.update { it.copy(currentStep = WorkflowStep.RECORD_RESULT) }
                    recordResult(identity.gmailId, evaluation, isDemo = false)

                    if (evaluation.shouldPause && evaluation.pauseReason != null) {
                        pauseForSafety(evaluation.pauseReason, evaluation.reason)
                        return@launch
                    }

                    if (!extensionBridge.capabilities.value.accountSwitchingVerified) {
                        appendLog(
                            "SWITCH",
                            "Account switching is not verified by the connected extension. Completed active account only.",
                            LogSeverity.WARN
                        )
                        break
                    }

                    _uiState.update { it.copy(currentStep = WorkflowStep.SWITCH_ACCOUNT) }
                    when (val switchRes = extensionBridge.switchToNextAccount()) {
                        is BridgeResult.Failure -> {
                            pauseForSafety(PauseReason.SWITCHING_UNVERIFIED, switchRes.reason)
                            return@launch
                        }
                        is BridgeResult.Success -> {
                            continueLoop = switchRes.value
                        }
                    }
                }

                _uiState.update {
                    it.copy(
                        runState = RunState.COMPLETED,
                        activeGmailId = null,
                        pauseReason = null,
                        endedAtEpochMs = System.currentTimeMillis()
                    )
                }
                appendLog("LIVE", "Live Extension workflow completed.", LogSeverity.SUCCESS)
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    private fun recordResult(gmailId: String, evaluation: RuleEvaluation, isDemo: Boolean) {
        val record = AccountCheckResult(
            id = "${if (isDemo) "demo" else "live"}-${System.currentTimeMillis()}-${gmailId.hashCode()}",
            gmailId = gmailId,
            status = evaluation.status,
            ruleCode = evaluation.ruleCode,
            reason = evaluation.reason,
            observedText = evaluation.normalizedSnippet,
            checkedAtEpochMs = System.currentTimeMillis(),
            isDemo = isDemo
        )
        _uiState.update { it.copy(results = it.results + record) }
        appendLog(
            "RESULT",
            "$gmailId -> ${evaluation.status.label} (${evaluation.ruleCode})",
            severityForStatus(evaluation.status)
        )
    }

    private fun pauseForSafety(reason: PauseReason, message: String) {
        _uiState.update {
            it.copy(
                currentStep = WorkflowStep.SAFETY_PAUSE,
                runState = RunState.PAUSED_SAFETY,
                pauseReason = reason
            )
        }
        appendLog("SAFETY", message, LogSeverity.WARN)
    }

    private fun severityForStatus(status: AccountStatus): LogSeverity = when (status) {
        AccountStatus.AVAILABLE -> LogSeverity.SUCCESS
        AccountStatus.UNAVAILABLE -> LogSeverity.ERROR
        AccountStatus.UNKNOWN -> LogSeverity.WARN
    }

    private fun appendLog(tag: String, message: String, severity: LogSeverity) {
        val entry = ProtocolLogEntry(
            id = logIdGen.getAndIncrement(),
            timestampLabel = timeFormatter.format(Date()),
            tag = tag,
            message = message,
            severity = severity
        )
        _uiState.update { state ->
            state.copy(protocolLogs = (listOf(entry) + state.protocolLogs).take(100))
        }
    }

    override fun onCleared() {
        runnerJob?.cancel()
        extensionBridge.disconnect()
        super.onCleared()
    }
}
