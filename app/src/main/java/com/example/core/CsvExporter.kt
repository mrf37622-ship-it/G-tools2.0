package com.example.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure Kotlin CSV & Final Report generator.
 * Contains zero credentials, tokens, or cookies — only Gmail ID, Status, Rule, Timestamp, and Mode.
 */
object CsvExporter {

    private val isoFormat: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }

    fun toCsv(results: List<AccountCheckResult>): String {
        val sb = StringBuilder()
        sb.appendLine("Gmail ID,Status,Rule Code,Source,Checked At (UTC),Reason")
        results.forEach { row ->
            val timestamp = isoFormat.get()?.format(Date(row.checkedAtEpochMs)) ?: ""
            val source = if (row.isDemo) "DEMO" else "EXTENSION"
            sb.append(escapeCsvCell(row.gmailId)).append(',')
            sb.append(escapeCsvCell(row.status.label)).append(',')
            sb.append(escapeCsvCell(row.ruleCode)).append(',')
            sb.append(escapeCsvCell(source)).append(',')
            sb.append(escapeCsvCell(timestamp)).append(',')
            sb.append(escapeCsvCell(row.reason))
            sb.appendLine()
        }
        return sb.toString()
    }

    fun toTextReport(summary: FinalReportSummary, results: List<AccountCheckResult>): String {
        val sb = StringBuilder()
        sb.appendLine("G Tools — Final Report")
        sb.appendLine("======================")
        sb.appendLine("Mode: ${summary.mode.label}")
        sb.appendLine("State: ${summary.finalRunState.name}")
        if (summary.pauseReason != null) {
            sb.appendLine("Pause Reason: ${summary.pauseReason.label}")
        }
        sb.appendLine()
        sb.appendLine("Total:       ${summary.totalChecked}")
        sb.appendLine("AVAILABLE:   ${summary.availableCount} (${summary.availableRatePercent}%)")
        sb.appendLine("UNAVAILABLE: ${summary.unavailableCount}")
        sb.appendLine("UNKNOWN:     ${summary.unknownCount}")
        sb.appendLine()
        sb.appendLine("Results (Gmail ID | Status)")
        sb.appendLine("---------------------------")
        if (results.isEmpty()) {
            sb.appendLine("(no records)")
        } else {
            results.forEach { row ->
                sb.appendLine("${row.gmailId} | ${row.status.label}")
            }
        }
        return sb.toString()
    }

    /**
     * Escapes RFC 4180 CSV values and neutralizes spreadsheet formula injection prefixes.
     */
    internal fun escapeCsvCell(raw: String): String {
        val sanitized = if (
            raw.isNotEmpty() && (raw[0] == '=' || raw[0] == '+' || raw[0] == '-' || raw[0] == '@')
        ) {
            "'$raw"
        } else {
            raw
        }
        val needsQuotes = sanitized.contains(',') ||
            sanitized.contains('"') ||
            sanitized.contains('\n') ||
            sanitized.contains('\r')
        return if (needsQuotes) {
            "\"${sanitized.replace("\"", "\"\"")}\""
        } else {
            sanitized
        }
    }
}
