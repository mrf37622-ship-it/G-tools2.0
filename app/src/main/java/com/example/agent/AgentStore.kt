package com.example.agent

import android.content.Context

class AgentStore(context: Context) {
    private val p = context.getSharedPreferences("agent", Context.MODE_PRIVATE)
    var emails: String
        get() = p.getString("emails", "") ?: ""
        set(v) { p.edit().putString("emails", v).apply() }
    var results: String
        get() = p.getString("results", "") ?: ""
        set(v) { p.edit().putString("results", v).apply() }
    fun queue() = emails.lines().map { it.trim().lowercase() }.filter { "@" in it }.distinct()
    var pending: List<String>
        get() = (p.getString("pending", "") ?: "").lines().filter { it.isNotEmpty() }
        set(v) { p.edit().putString("pending", v.joinToString("\n")).apply() }
    fun resultLines() = results.lines().filter { it.isNotEmpty() }
    fun record(email: String, line: String) { results = QueueOps.record(resultLines(), email, line).joinToString("\n") }
    fun add(line: String) { results = (resultLines() + line).joinToString("\n") }
}
