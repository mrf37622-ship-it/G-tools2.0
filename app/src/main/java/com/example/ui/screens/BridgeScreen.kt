package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.bridge.BridgeEndpointValidator
import com.example.bridge.BridgeProtocol
import com.example.core.BridgeConnectionState
import com.example.core.LogSeverity
import com.example.ui.GToolsUiState
import com.example.ui.components.ConsoleSectionCard
import com.example.ui.components.LiveDotIndicator
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianBorderSubtle
import com.example.ui.theme.StatusAvailable
import com.example.ui.theme.StatusCyan
import com.example.ui.theme.StatusUnavailable
import com.example.ui.theme.StatusUnknown
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun BridgeScreen(
    state: GToolsUiState,
    onEndpointChange: (String) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onCopySpec: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isConnected = state.bridgeConnectionState == BridgeConnectionState.CONNECTED
    val isConnecting = state.bridgeConnectionState == BridgeConnectionState.CONNECTING
    val endpointValid = BridgeEndpointValidator.isValid(state.bridgeEndpoint)

    val statusColor = when (state.bridgeConnectionState) {
        BridgeConnectionState.CONNECTED -> StatusAvailable
        BridgeConnectionState.CONNECTING -> StatusCyan
        BridgeConnectionState.ERROR -> StatusUnavailable
        BridgeConnectionState.DISCONNECTED -> StatusUnknown
    }
    val statusText = when (state.bridgeConnectionState) {
        BridgeConnectionState.CONNECTED -> stringResource(R.string.status_bridge_connected)
        BridgeConnectionState.CONNECTING -> stringResource(R.string.status_bridge_connecting)
        BridgeConnectionState.ERROR -> stringResource(R.string.status_bridge_error)
        BridgeConnectionState.DISCONNECTED -> stringResource(R.string.status_bridge_disconnected)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ConsoleSectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Extension,
                                contentDescription = null,
                                tint = ElectricBlueBright,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = stringResource(R.string.section_extension_bridge),
                                style = MaterialTheme.typography.titleLarge.copy(color = TextPrimary)
                            )
                        }
                        LiveDotIndicator(color = statusColor, label = statusText)
                    }

                    Text(
                        text = "Pair G Tools with a separately authorized browser extension over localhost WebSocket. Account switching stays off until the extension implements and verifies it.",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                    )

                    OutlinedTextField(
                        value = state.bridgeEndpoint,
                        onValueChange = onEndpointChange,
                        enabled = !isConnected && !isConnecting,
                        singleLine = true,
                        label = { Text(stringResource(R.string.bridge_endpoint_label)) },
                        placeholder = { Text(stringResource(R.string.bridge_endpoint_hint)) },
                        isError = !endpointValid && state.bridgeEndpoint.isNotBlank(),
                        supportingText = {
                            if (!endpointValid && state.bridgeEndpoint.isNotBlank()) {
                                Text(stringResource(R.string.loopback_only_error))
                            } else {
                                Text("Loopback ws://127.0.0.1 or ws://localhost, or TLS wss://")
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = if (endpointValid) ElectricBlueBright else StatusUnavailable,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            color = TextPrimary
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricBlue,
                            unfocusedBorderColor = ObsidianBorder,
                            focusedContainerColor = ObsidianBase,
                            unfocusedContainerColor = ObsidianBase
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bridge_endpoint_input")
                    )

                    if (state.bridgeError != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = StatusUnavailable.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, StatusUnavailable.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = state.bridgeError,
                                style = MaterialTheme.typography.bodySmall.copy(color = StatusUnavailable),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onConnect,
                            enabled = !isConnected && !isConnecting && endpointValid,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("bridge_connect_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                        ) {
                            Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_connect))
                        }
                        OutlinedButton(
                            onClick = onDisconnect,
                            enabled = isConnected || isConnecting,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("bridge_disconnect_button")
                        ) {
                            Icon(Icons.Outlined.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_disconnect))
                        }
                    }
                }
            }
        }

        // Verified Capabilities Matrix
        item {
            ConsoleSectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = stringResource(R.string.section_capabilities))
                    val caps = state.bridgeCapabilities
                    CapabilityRow("Detect active Gmail identity", caps.detectIdentityVerified)
                    HorizontalDivider(color = ObsidianBorderSubtle)
                    CapabilityRow("Open Google Account email page", caps.openEmailPageVerified)
                    HorizontalDivider(color = ObsidianBorderSubtle)
                    CapabilityRow("Read visible account email text", caps.readVisibleTextVerified)
                    HorizontalDivider(color = ObsidianBorderSubtle)
                    CapabilityRow(
                        "Switch to next signed-in account",
                        caps.accountSwitchingVerified,
                        unverifiedNote = "Disabled until verified by extension"
                    )
                }
            }
        }

        // Protocol Specification Card
        item {
            ConsoleSectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = stringResource(R.string.section_protocol_spec),
                        trailing = {
                            IconButton(
                                onClick = { onCopySpec(BridgeProtocol.PROTOCOL_SPEC_JSON) },
                                modifier = Modifier.testTag("copy_protocol_spec_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = stringResource(R.string.cd_copy_spec),
                                    tint = ElectricBlueBright,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    )
                    Text(
                        text = "Implement this minimal JSON contract in your browser extension or a local Termux test server:",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ObsidianBase)
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        Text(
                            text = BridgeProtocol.PROTOCOL_SPEC_JSON,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                color = ElectricBlueBright
                            )
                        )
                    }
                }
            }
        }

        // Protocol Event Log
        item {
            SectionHeader(title = stringResource(R.string.section_protocol_log))
        }

        if (state.protocolLogs.isEmpty()) {
            item {
                ConsoleSectionCard {
                    Text(
                        text = stringResource(R.string.empty_log_subtitle),
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                    )
                }
            }
        } else {
            items(state.protocolLogs.take(25), key = { it.id }) { entry ->
                val color = when (entry.severity) {
                    LogSeverity.SUCCESS -> StatusAvailable
                    LogSeverity.WARN -> StatusUnknown
                    LogSeverity.ERROR -> StatusUnavailable
                    LogSeverity.INFO -> ElectricBlueBright
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = ObsidianBase,
                    border = BorderStroke(1.dp, ObsidianBorderSubtle)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = color.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = entry.tag,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = color,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = entry.timestampLabel,
                                style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
                            )
                        }
                        Text(
                            text = entry.message,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                color = TextPrimary
                            )
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.heightIn(min = 8.dp)) }
    }
}

@Composable
private fun CapabilityRow(
    label: String,
    verified: Boolean,
    unverifiedNote: String = "Unverified"
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (verified) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (verified) StatusAvailable else TextMuted,
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary)
                )
                if (!verified) {
                    Text(
                        text = unverifiedNote,
                        style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
                    )
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (verified) StatusAvailable.copy(alpha = 0.16f) else ElectricBlueContainer.copy(alpha = 0.35f)
        ) {
            Text(
                text = if (verified) "VERIFIED" else "PENDING",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (verified) StatusAvailable else TextSecondary,
                    fontWeight = FontWeight.Bold
                ),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}
