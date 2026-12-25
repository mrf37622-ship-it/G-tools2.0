package com.example.bridge

import com.squareup.moshi.JsonClass

/**
 * JSON contract between G Tools Android app and a separately authorized browser extension.
 *
 * Strictly forbids transmitting passwords, OTPs, cookies, or authentication tokens.
 */
object BridgeProtocol {
    const val DEFAULT_ENDPOINT = "ws://127.0.0.1:47321/gtools-bridge"
    const val PROTOCOL_VERSION = "1.0"

    const val CMD_HELLO = "HELLO"
    const val CMD_GET_ACTIVE_IDENTITY = "GET_ACTIVE_IDENTITY"
    const val CMD_OPEN_EMAIL_PAGE = "OPEN_ACCOUNT_EMAIL_PAGE"
    const val CMD_READ_EMAIL_TEXT = "READ_EMAIL_TEXT"
    const val CMD_SWITCH_NEXT_ACCOUNT = "SWITCH_NEXT_ACCOUNT"

    val PROTOCOL_SPEC_JSON = """
        {
          "protocol": "gtools-bridge",
          "version": "1.0",
          "transport": "ws://127.0.0.1:<port>/gtools-bridge (loopback only)",
          "exclusions": [
            "NO passwords",
            "NO OTP codes",
            "NO cookies or auth tokens",
            "NO session backup/restore"
          ],
          "messages": {
            "HELLO": {
              "request": { "id": "1", "type": "HELLO", "version": "1.0" },
              "response": {
                "id": "1",
                "type": "HELLO_ACK",
                "ok": true,
                "extensionName": "G Tools Companion",
                "extensionVersion": "0.1.0",
                "capabilities": {
                  "detectIdentity": true,
                  "openEmailPage": true,
                  "readVisibleText": true,
                  "accountSwitching": false
                }
              }
            },
            "GET_ACTIVE_IDENTITY": {
              "request": { "id": "2", "type": "GET_ACTIVE_IDENTITY" },
              "response": {
                "id": "2",
                "ok": true,
                "gmailId": "user@gmail.com",
                "identityVerified": true
              }
            },
            "OPEN_ACCOUNT_EMAIL_PAGE": {
              "request": { "id": "3", "type": "OPEN_ACCOUNT_EMAIL_PAGE" },
              "response": { "id": "3", "ok": true, "unexpectedRedirect": false }
            },
            "READ_EMAIL_TEXT": {
              "request": { "id": "4", "type": "READ_EMAIL_TEXT" },
              "response": {
                "id": "4",
                "ok": true,
                "visibleText": "...",
                "captchaDetected": false,
                "twoFactorDetected": false,
                "unexpectedRedirect": false,
                "conflictingSignals": false
              }
            },
            "SWITCH_NEXT_ACCOUNT": {
              "request": { "id": "5", "type": "SWITCH_NEXT_ACCOUNT" },
              "response": { "id": "5", "ok": false, "hasNextAccount": false, "error": "UNSUPPORTED_BY_EXTENSION" }
            }
          }
        }
    """.trimIndent()
}

@JsonClass(generateAdapter = true)
data class BridgeRequest(
    val id: String,
    val type: String,
    val version: String? = null
)

@JsonClass(generateAdapter = true)
data class BridgeCapabilitiesDto(
    val detectIdentity: Boolean = false,
    val openEmailPage: Boolean = false,
    val readVisibleText: Boolean = false,
    val accountSwitching: Boolean = false
)

@JsonClass(generateAdapter = true)
data class BridgeResponse(
    val id: String? = null,
    val type: String? = null,
    val ok: Boolean = false,
    val error: String? = null,
    val extensionName: String? = null,
    val extensionVersion: String? = null,
    val capabilities: BridgeCapabilitiesDto? = null,
    val gmailId: String? = null,
    val identityVerified: Boolean = false,
    val visibleText: String? = null,
    val captchaDetected: Boolean = false,
    val twoFactorDetected: Boolean = false,
    val unexpectedRedirect: Boolean = false,
    val conflictingSignals: Boolean = false,
    val hasNextAccount: Boolean = false
)
