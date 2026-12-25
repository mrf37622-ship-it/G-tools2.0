package com.example.agent.instruction

/** What leaves the phone for one natural-language line, and how to restore the reply. */
data class Outgoing(val text: String, val values: Map<String, String>)

/**
 * Only natural-language lines go to the model. Lines written as tool calls are kept exactly, in place.
 * Addresses, numbers and URLs are swapped for placeholders before sending.
 */
class Planner(private val ask: suspend (String) -> String) {
    suspend fun plan(text: String): List<Step> {
        val out = InstructionParser.steps(text).flatMap { step ->
            if (!step.natural) listOf(step) else translate(step.arg)
        }
        if (out.size > InstructionParser.MAX_STEPS) throw PlanError("More than ${InstructionParser.MAX_STEPS} steps")
        return out
    }

    private suspend fun translate(line: String): List<Step> {
        val outgoing = outgoing(line)
        val reply = ask(prompt(outgoing.text))
        val lines = reply.lines().map { it.trim().removePrefix("- ") }.filter { it.isNotEmpty() && !it.startsWith("```") }
        val planned = InstructionParser.steps(lines.joinToString("\n"))
        if (planned.any { it.natural }) throw PlanError("The model replied with an unknown action")
        val used = planned.joinToString("\n") { it.arg }
        placeholder.findAll(outgoing.text).map { it.value }.forEach {
            if (it !in used) throw PlanError("The model dropped $it from your line: $line")
        }
        return planned.map { s ->
            val arg = outgoing.values.entries.fold(s.arg) { a, (k, v) -> a.replace(k, v) }
            if (s.tool == Tool.OPEN_URL && arg.substringBefore('|').trim() !in urls(line) &&
                !placeholder.matches(arg.substringBefore('|').trim())) throw PlanError("Plan added a URL that is not in the instruction")
            s.copy(arg = arg, byModel = true)
        }
    }

    companion object {
        private val placeholder = Regex("\\{\\{\\s*\\w+\\s*\\}\\}")
        // ASCII only, not ending in punctuation, so a Bengali suffix such as "-এ" stays outside
        private const val URL = "\\b[a-z][a-z0-9+.-]*://[a-z0-9._~:/?#\\[\\]@!$&()*+,;=%-]*[a-z0-9/_=#%~&]"
        private val url = Regex("(?i)$URL")
        private val private = Regex("(?i)($URL|[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}|\\d(?:[ -]?\\d){3,})")

        /** A URL running into foreign letters (look-alike characters) is refused, not cut short. */
        private fun requireWhole(text: String) = url.findAll(text).forEach {
            val next = text.getOrNull(it.range.last + 1) ?: return@forEach
            if (next.code > 127 && next.code !in 0x0964..0x09FF && !next.isWhitespace()) {
                throw PlanError("The URL contains characters that are not allowed: ${it.value}")
            }
        }

        fun urls(text: String): List<String> { requireWhole(text); return url.findAll(text).map { it.value }.toList() }

        fun outgoing(line: String): Outgoing {
            requireWhole(line)
            val values = linkedMapOf<String, String>()
            val text = private.replace(line) { m -> "{{gtools${values.size + 1}}}".also { values[it] = m.value } }
            return Outgoing(text, values)
        }

        fun prompt(task: String) = "Convert the task into steps, one per line, using only these tools:\n" +
            Tool.values().joinToString("\n") { it.help } +
            "\nKeep every {{placeholder}} exactly as written. Cover every part of the task. Never invent URLs. " +
            "Never add purchases, messages, deletions or security changes. Never type passwords or codes. " +
            "Reply with step lines only.\n\nTask:\n" + task
    }
}
