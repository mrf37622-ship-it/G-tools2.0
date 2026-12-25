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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.core.AccountStatus
import com.example.core.RuleEngine
import com.example.core.WorkflowStep
import com.example.ui.GToolsUiState
import com.example.ui.components.ConsoleSectionCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.ElectricBlueOnContainer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianBorderSubtle
import com.example.ui.theme.StatusAvailable
import com.example.ui.theme.StatusUnavailable
import com.example.ui.theme.StatusUnknown
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun RulesScreen(
    state: GToolsUiState,
    onSandboxTextChange: (String) -> Unit,
    onToggleIdentityVerified: (Boolean) -> Unit,
    onToggleCaptcha: (Boolean) -> Unit,
    onToggleTwoFactor: (Boolean) -> Unit,
    onToggleRedirect: (Boolean) -> Unit,
    onToggleConflict: (Boolean) -> Unit,
    onEvaluateSandbox: () -> Unit,
    onLoadPreset: (String) -> Unit,
    onCopyText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strictExclusions = listOf(
        "No password collection",
        "No OTP collection",
        "No cookie or authentication-token storage",
        "No session backup or session restore",
        "No login system",
        "No cloud account database",
        "No password or session settings"
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Exact Rules Header & Non-Override Banner
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = ElectricBlueContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Gavel,
                        contentDescription = null,
                        tint = ElectricBlueBright,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.section_exact_rules),
                            style = MaterialTheme.typography.titleMedium.copy(color = ElectricBlueOnContainer)
                        )
                        Text(
                            text = stringResource(R.string.ai_never_overrides),
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                        )
                    }
                }
            }
        }

        // Exact Rule Cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExactRuleCard(
                    status = AccountStatus.AVAILABLE,
                    description = "Text starts with the exact prefix AND ends with the exact suffix:",
                    verbatimText = "STARTS WITH: \"${RuleEngine.AVAILABLE_PREFIX}\"\nENDS WITH:   \"${RuleEngine.AVAILABLE_SUFFIX}\"",
                    onCopy = {
                        onCopyText("${RuleEngine.AVAILABLE_PREFIX} ... ${RuleEngine.AVAILABLE_SUFFIX}")
                    }
                )
                ExactRuleCard(
                    status = AccountStatus.UNAVAILABLE,
                    description = "Text must match this exact string verbatim (note curly apostrophe U+2019 in can\u2019t):",
                    verbatimText = RuleEngine.UNAVAILABLE_EXACT,
                    onCopy = { onCopyText(RuleEngine.UNAVAILABLE_EXACT) }
                )
                ExactRuleCard(
                    status = AccountStatus.UNKNOWN,
                    description = "Assigned whenever text is missing, conflicting, unmatched, or when safety guards fire:",
                    verbatimText = "Missing text | Conflicting signals | CAPTCHA | 2FA | Unexpected redirect | Unverified identity",
                    onCopy = null
                )
            }
        }

        // Interactive Rule Evaluator Sandbox
        item {
            ConsoleSectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = stringResource(R.string.section_rule_sandbox))
                    Text(
                        text = "Test how the deterministic rule engine classifies any pasted text or safety condition:",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = { onLoadPreset("AVAILABLE") },
                            label = { Text("Sample AVAILABLE") }
                        )
                        AssistChip(
                            onClick = { onLoadPreset("UNAVAILABLE") },
                            label = { Text("Sample UNAVAILABLE") }
                        )
                        AssistChip(
                            onClick = { onLoadPreset("CAPTCHA") },
                            label = { Text("Sample CAPTCHA") }
                        )
                        AssistChip(
                            onClick = { onLoadPreset("UNKNOWN") },
                            label = { Text("Sample Other") }
                        )
                    }

                    OutlinedTextField(
                        value = state.sandbox.text,
                        onValueChange = onSandboxTextChange,
                        minLines = 3,
                        maxLines = 5,
                        label = { Text(stringResource(R.string.sandbox_input_label)) },
                        placeholder = { Text(stringResource(R.string.sandbox_input_placeholder)) },
                        textStyle = MaterialTheme.typography.bodySmall.copy(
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
                            .testTag("sandbox_text_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !state.sandbox.identityVerified,
                            onClick = { onToggleIdentityVerified(!state.sandbox.identityVerified) },
                            label = { Text("Unverified ID") }
                        )
                        FilterChip(
                            selected = state.sandbox.captchaDetected,
                            onClick = { onToggleCaptcha(!state.sandbox.captchaDetected) },
                            label = { Text("CAPTCHA") }
                        )
                        FilterChip(
                            selected = state.sandbox.twoFactorDetected,
                            onClick = { onToggleTwoFactor(!state.sandbox.twoFactorDetected) },
                            label = { Text("2FA") }
                        )
                        FilterChip(
                            selected = state.sandbox.unexpectedRedirect,
                            onClick = { onToggleRedirect(!state.sandbox.unexpectedRedirect) },
                            label = { Text("Redirect") }
                        )
                        FilterChip(
                            selected = state.sandbox.conflictingSignals,
                            onClick = { onToggleConflict(!state.sandbox.conflictingSignals) },
                            label = { Text("Conflict") }
                        )
                    }

                    Button(
                        onClick = onEvaluateSandbox,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("sandbox_evaluate_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayCircleOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_evaluate))
                    }

                    val eval = state.sandbox.evaluation
                    if (eval != null) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sandbox_result_card"),
                            shape = RoundedCornerShape(12.dp),
                            color = ObsidianBase,
                            border = BorderStroke(1.dp, ObsidianBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(status = eval.status)
                                    Text(
                                        text = eval.ruleCode,
                                        style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
                                    )
                                }
                                Text(
                                    text = eval.reason,
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextPrimary)
                                )
                                if (eval.shouldPause) {
                                    Text(
                                        text = "Action: PAUSE workflow (${eval.pauseReason?.label ?: "safety review"})",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = StatusUnknown,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Strict Exclusions Card
        item {
            ConsoleSectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = stringResource(R.string.section_security_exclusions),
                        trailing = {
                            Icon(
                                imageVector = Icons.Outlined.VerifiedUser,
                                contentDescription = null,
                                tint = StatusAvailable,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )
                    strictExclusions.forEachIndexed { idx, rule ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Block,
                                contentDescription = null,
                                tint = StatusUnavailable,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = rule,
                                style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary)
                            )
                        }
                        if (idx != strictExclusions.lastIndex) {
                            HorizontalDivider(color = ObsidianBorderSubtle)
                        }
                    }
                }
            }
        }

        // 8-Step Workflow Reference
        item {
            ConsoleSectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = stringResource(R.string.section_workflow_steps))
                    WorkflowStep.entries.forEachIndexed { index, step ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(ElectricBlueContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = step.stepNumber.toString(),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = ElectricBlueBright,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = step.title,
                                    style = MaterialTheme.typography.titleSmall.copy(color = TextPrimary)
                                )
                                Text(
                                    text = step.detail,
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                                )
                            }
                        }
                        if (index != WorkflowStep.entries.lastIndex) {
                            HorizontalDivider(color = ObsidianBorderSubtle)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun ExactRuleCard(
    status: AccountStatus,
    description: String,
    verbatimText: String,
    onCopy: (() -> Unit)?
) {
    ConsoleSectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(status = status)
                if (onCopy != null) {
                    IconButton(onClick = onCopy) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_rule),
                            tint = ElectricBlueBright,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(ObsidianBase)
                    .padding(10.dp)
            ) {
                Text(
                    text = verbatimText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        color = TextPrimary
                    )
                )
            }
        }
    }
}
