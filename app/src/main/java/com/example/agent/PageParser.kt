package com.example.agent

import com.example.core.PageReadInput
import com.example.core.RuleEngine

/** Pure parser: ordered visible texts of the target page -> rule input. Null = fail closed. */
object PageParser {
    private val emailRegex = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val others = listOf("contact email", "recovery email", "alternate email", "other email")
    private fun clean(s: String) = s.replace(Regex("[\\s\\u00A0]+"), " ").trim()

    fun parse(texts: List<String>, target: String): PageReadInput? {
        val t = texts.map(::clean).filter { it.isNotEmpty() }
        val starts = t.indices.filter {
            t[it].startsWith(RuleEngine.AVAILABLE_PREFIX) || t[it].startsWith("The address used to identify")
        }
        if (starts.size != 1) return null
        val start = starts[0]
        val head = t.subList(0, start).indexOfLast { it == "Google Account email" }
        if (head < 0) return null
        val between = t.subList(head + 1, start)
        if (between.any { s -> others.any { s.lowercase().startsWith(it) } }) return null
        // the section itself must show the target address as its own element
        if (between.count { it.equals(target, ignoreCase = true) } != 1) return null
        var body = t[start]
        var end = start
        if (body.startsWith(RuleEngine.AVAILABLE_PREFIX)) {
            while (!body.endsWith(RuleEngine.AVAILABLE_SUFFIX) && end + 1 < t.size && end - start < 8) {
                body = clean(body + " " + t[++end])
            }
            if (!body.contains("Privacy Policy")) return null
        }
        val emails = t.subList(head + 1, end + 1).flatMap { s -> emailRegex.findAll(s).map { it.value.lowercase() } }.toSet()
        if (emails != setOf(target.lowercase())) return null
        return PageReadInput(visibleText = body)
    }
}
