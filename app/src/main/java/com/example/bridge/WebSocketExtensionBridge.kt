package com.example.bridge

import com.example.core.BridgeConnectionState
import com.example.core.ExtensionCapabilities
import com.example.core.PageReadInput
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Real OkHttp WebSocket client for connecting to a separately authorized local G Tools
 * browser extension bridge (e.g., ws://127.0.0.1:47321/gtools-bridge).
 *
 * Never fakes responses or simulates account switching.
 */
class WebSocketExtensionBridge(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build(),
    private val moshi: Moshi = Moshi.Builder().build()
) : ExtensionBridge {

    private val requestAdapter = moshi.adapter(BridgeRequest::class.java)
    private val responseAdapter = moshi.adapter(BridgeResponse::class.java)
    private val counter = AtomicInteger(1)
    private val pending = ConcurrentHashMap<String, CompletableDeferred<BridgeResponse>>()

    private var webSocket: WebSocket? = null

    private val _connectionState = MutableStateFlow(BridgeConnectionState.DISCONNECTED)
    override val connectionState: StateFlow<BridgeConnectionState> = _connectionState.asStateFlow()

    private val _capabilities = MutableStateFlow(ExtensionCapabilities())
    override val capabilities: StateFlow<ExtensionCapabilities> = _capabilities.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    override val lastError: StateFlow<String?> = _lastError.asStateFlow()

    override suspend fun connect(endpoint: String): BridgeResult<ExtensionCapabilities> {
        disconnect()

        if (!BridgeEndpointValidator.isValid(endpoint)) {
            val msg = "Invalid endpoint. Use ws://127.0.0.1, ws://localhost, or wss://."
            _lastError.value = msg
            _connectionState.value = BridgeConnectionState.ERROR
            return BridgeResult.Failure(msg)
        }

        _connectionState.value = BridgeConnectionState.CONNECTING
        _lastError.value = null

        val opened = CompletableDeferred<Boolean>()
        val request = Request.Builder().url(endpoint.trim()).build()

        webSocket = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(ws: WebSocket, response: Response) {
                    if (!opened.isCompleted) opened.complete(true)
                }

                override fun onMessage(ws: WebSocket, text: String) {
                    val parsed = runCatching { responseAdapter.fromJson(text) }.getOrNull()
                    if (parsed?.id != null) {
                        pending.remove(parsed.id)?.complete(parsed)
                    }
                }

                override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                    ws.close(1000, null)
                    failAllPending("Extension bridge closed ($code).")
                    _capabilities.value = ExtensionCapabilities()
                    _connectionState.value = BridgeConnectionState.DISCONNECTED
                }

                override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                    val msg = t.message ?: "Connection refused by local bridge."
                    _lastError.value = msg
                    _capabilities.value = ExtensionCapabilities()
                    _connectionState.value = BridgeConnectionState.ERROR
                    if (!opened.isCompleted) opened.complete(false)
                    failAllPending(msg)
                }
            }
        )

        val didOpen = withTimeoutOrNull(6_000L) { opened.await() } ?: false
        if (!didOpen) {
            val msg = _lastError.value ?: "Timed out waiting for local extension bridge."
            disconnect()
            _lastError.value = msg
            _connectionState.value = BridgeConnectionState.ERROR
            return BridgeResult.Failure(msg)
        }

        val helloResp = sendCommand(
            BridgeRequest(
                id = nextId(),
                type = BridgeProtocol.CMD_HELLO,
                version = BridgeProtocol.PROTOCOL_VERSION
            )
        )

        return when (helloResp) {
            is BridgeResult.Failure -> {
                disconnect()
                _lastError.value = helloResp.reason
                _connectionState.value = BridgeConnectionState.ERROR
                helloResp
            }
            is BridgeResult.Success -> {
                val r = helloResp.value
                if (!r.ok || r.capabilities == null) {
                    val msg = r.error ?: "Extension did not verify its capabilities."
                    disconnect()
                    _lastError.value = msg
                    _connectionState.value = BridgeConnectionState.ERROR
                    BridgeResult.Failure(msg)
                } else {
                    val verified = ExtensionCapabilities(
                        detectIdentityVerified = r.capabilities.detectIdentity,
                        openEmailPageVerified = r.capabilities.openEmailPage,
                        readVisibleTextVerified = r.capabilities.readVisibleText,
                        accountSwitchingVerified = r.capabilities.accountSwitching,
                        extensionName = r.extensionName ?: "Authorized Extension",
                        extensionVersion = r.extensionVersion ?: "unknown"
                    )
                    _capabilities.value = verified
                    _connectionState.value = BridgeConnectionState.CONNECTED
                    BridgeResult.Success(verified)
                }
            }
        }
    }

    override fun disconnect() {
        webSocket?.close(1000, "Client disconnected")
        webSocket = null
        failAllPending("Bridge disconnected.")
        _capabilities.value = ExtensionCapabilities()
        if (_connectionState.value != BridgeConnectionState.ERROR) {
            _connectionState.value = BridgeConnectionState.DISCONNECTED
        } else {
            _connectionState.value = BridgeConnectionState.DISCONNECTED
        }
    }

    override suspend fun detectActiveIdentity(): BridgeResult<ActiveIdentity> {
        if (!_capabilities.value.detectIdentityVerified) {
            return BridgeResult.Failure("Identity detection is not verified by the extension.", isSafetyPause = true)
        }
        return when (val resp = sendCommand(BridgeRequest(nextId(), BridgeProtocol.CMD_GET_ACTIVE_IDENTITY))) {
            is BridgeResult.Failure -> resp
            is BridgeResult.Success -> {
                val r = resp.value
                val email = r.gmailId?.trim().orEmpty()
                if (!r.ok || email.isEmpty()) {
                    BridgeResult.Failure(r.error ?: "Active Gmail identity missing.", isSafetyPause = true)
                } else {
                    BridgeResult.Success(ActiveIdentity(gmailId = email, verified = r.identityVerified))
                }
            }
        }
    }

    override suspend fun openAccountEmailPage(): BridgeResult<Unit> {
        if (!_capabilities.value.openEmailPageVerified) {
            return BridgeResult.Failure("Opening email page is not verified by the extension.")
        }
        return when (val resp = sendCommand(BridgeRequest(nextId(), BridgeProtocol.CMD_OPEN_EMAIL_PAGE))) {
            is BridgeResult.Failure -> resp
            is BridgeResult.Success -> {
                val r = resp.value
                when {
                    r.unexpectedRedirect -> BridgeResult.Failure(
                        "Unexpected redirect while opening Google Account email page.",
                        isSafetyPause = true
                    )
                    !r.ok -> BridgeResult.Failure(r.error ?: "Could not open Google Account email page.")
                    else -> BridgeResult.Success(Unit)
                }
            }
        }
    }

    override suspend fun readVisibleEmailText(): BridgeResult<PageReadInput> {
        if (!_capabilities.value.readVisibleTextVerified) {
            return BridgeResult.Failure("Reading visible email text is not verified by the extension.")
        }
        return when (val resp = sendCommand(BridgeRequest(nextId(), BridgeProtocol.CMD_READ_EMAIL_TEXT))) {
            is BridgeResult.Failure -> resp
            is BridgeResult.Success -> {
                val r = resp.value
                if (!r.ok) {
                    BridgeResult.Failure(r.error ?: "Failed to read Google Account email text.")
                } else {
                    BridgeResult.Success(
                        PageReadInput(
                            visibleText = r.visibleText.orEmpty(),
                            identityVerified = !r.unexpectedRedirect,
                            captchaDetected = r.captchaDetected,
                            twoFactorDetected = r.twoFactorDetected,
                            unexpectedRedirect = r.unexpectedRedirect,
                            conflictingSignals = r.conflictingSignals
                        )
                    )
                }
            }
        }
    }

    override suspend fun switchToNextAccount(): BridgeResult<Boolean> {
        // Strictly refuse to pretend switching works if the extension hasn't verified support.
        if (!_capabilities.value.accountSwitchingVerified) {
            return BridgeResult.Success(false)
        }
        return when (val resp = sendCommand(BridgeRequest(nextId(), BridgeProtocol.CMD_SWITCH_NEXT_ACCOUNT))) {
            is BridgeResult.Failure -> resp
            is BridgeResult.Success -> {
                val r = resp.value
                if (!r.ok) {
                    BridgeResult.Failure(r.error ?: "Account switch failed.", isSafetyPause = true)
                } else {
                    BridgeResult.Success(r.hasNextAccount)
                }
            }
        }
    }

    private suspend fun sendCommand(request: BridgeRequest): BridgeResult<BridgeResponse> {
        val ws = webSocket ?: return BridgeResult.Failure("Extension bridge is not connected.")
        val deferred = CompletableDeferred<BridgeResponse>()
        pending[request.id] = deferred

        val json = runCatching { requestAdapter.toJson(request) }.getOrNull()
            ?: run {
                pending.remove(request.id)
                return BridgeResult.Failure("Failed to serialize command.")
            }

        val sent = ws.send(json)
        if (!sent) {
            pending.remove(request.id)
            return BridgeResult.Failure("WebSocket send failed.")
        }

        val response = withTimeoutOrNull(10_000L) { deferred.await() }
        if (response == null) {
            pending.remove(request.id)
            return BridgeResult.Failure("Timed out waiting for extension response to ${request.type}.")
        }
        return BridgeResult.Success(response)
    }

    private fun failAllPending(reason: String) {
        pending.forEach { (_, d) ->
            if (!d.isCompleted) {
                d.complete(BridgeResponse(ok = false, error = reason))
            }
        }
        pending.clear()
    }

    private fun nextId(): String = counter.getAndIncrement().toString()
}
