package com.example.bridge

import com.example.core.BridgeConnectionState
import com.example.core.ExtensionCapabilities
import com.example.core.PageReadInput
import kotlinx.coroutines.flow.StateFlow

sealed class BridgeResult<out T> {
    data class Success<T>(val value: T) : BridgeResult<T>()
    data class Failure(val reason: String, val isSafetyPause: Boolean = false) : BridgeResult<Nothing>()
}

data class ActiveIdentity(
    val gmailId: String,
    val verified: Boolean
)

/**
 * Decoupled integration interface for the separately authorized G Tools browser extension.
 * No cookies, tokens, passwords, or OTPs cross this boundary.
 */
interface ExtensionBridge {
    val connectionState: StateFlow<BridgeConnectionState>
    val capabilities: StateFlow<ExtensionCapabilities>
    val lastError: StateFlow<String?>

    suspend fun connect(endpoint: String): BridgeResult<ExtensionCapabilities>
    fun disconnect()

    suspend fun detectActiveIdentity(): BridgeResult<ActiveIdentity>
    suspend fun openAccountEmailPage(): BridgeResult<Unit>
    suspend fun readVisibleEmailText(): BridgeResult<PageReadInput>
    suspend fun switchToNextAccount(): BridgeResult<Boolean>
}

/**
 * Strict endpoint validation: only local loopback ws:// or secure wss:// URIs are permitted.
 */
object BridgeEndpointValidator {
    fun isValid(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val uri = java.net.URI(trimmed)
            val scheme = uri.scheme?.lowercase() ?: return false
            val host = uri.host?.lowercase() ?: return false
            when (scheme) {
                "wss" -> host.isNotBlank()
                "ws" -> host == "127.0.0.1" || host == "localhost"
                else -> false
            }
        } catch (_: Exception) {
            false
        }
    }
}
