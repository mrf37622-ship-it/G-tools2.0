package com.example.agent.instruction

/** Tool registry: the only actions an instruction or the model can ask for. */
enum class Tool(val verb: String, val needsArg: Boolean, val help: String) {
    OPEN_URL("open_url", true, "open_url: https://address | browser (browser optional)"),
    OPEN_APP("open_app", true, "open_app: app name or package"),
    TAP("tap", true, "tap: visible label"),
    EXPECT("expect", true, "expect: text that must be on screen"),
    GOAL("goal", true, "goal: what to reach on the current app"),
    WAIT("wait", true, "wait: seconds (1-30)"),
    GMAIL_CHECK("gmail_check", true, "gmail_check: address (runs the existing strict checker)"),
    READ("read", false, "read"),
    SCROLL("scroll", false, "scroll"),
    BACK("back", false, "back")
}

data class Step(
    val tool: Tool,
    val arg: String = "",
    /** Chosen by the model, so model tap rules apply. */
    val byModel: Boolean = false,
    /** A line in plain language, the only kind sent to the planner. */
    val natural: Boolean = false
) {
    override fun toString() = if (tool.needsArg) "${tool.verb}: $arg" else tool.verb
}

class PlanError(message: String) : Exception(message)

/**
 * One step per line. "@name = value" defines a variable used as {{name}}. "#" starts a comment.
 * A line that is not a tool call is a natural-language goal.
 */
object InstructionParser {
    const val MAX_STEPS = 30
    private val variable = Regex("@(\\w+)\\s*=\\s*(.+)")
    private val call = Regex("(\\w+)\\s*:\\s*(.*)")
    private val ref = Regex("\\{\\{\\s*(\\w+)\\s*\\}\\}")

    private fun lines(text: String) = text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

    fun variables(text: String): Map<String, String> =
        lines(text).mapNotNull { variable.matchEntire(it) }.associate { it.groupValues[1] to it.groupValues[2].trim() }

    /** Text without variable values: what may be sent to the planner. */
    fun template(text: String) = lines(text).filterNot { variable.matches(it) }.joinToString("\n")

    fun steps(text: String): List<Step> {
        val out = lines(template(text)).map { line ->
            val bare = Tool.values().firstOrNull { !it.needsArg && it.verb == line.lowercase() }
            val m = call.matchEntire(line)
            val tool = m?.let { c -> Tool.values().firstOrNull { it.verb == c.groupValues[1].lowercase() } }
            when {
                bare != null -> Step(bare)
                tool != null -> {
                    val arg = m!!.groupValues[2].trim()
                    if (tool.needsArg && arg.isEmpty()) throw PlanError("${tool.verb} needs a value")
                    Step(tool, if (tool.needsArg) arg else "")
                }
                else -> Step(Tool.GOAL, line, natural = true)
            }
        }
        if (out.isEmpty()) throw PlanError("The instruction has no steps")
        if (out.size > MAX_STEPS) throw PlanError("More than $MAX_STEPS steps")
        return out
    }

    fun expand(steps: List<Step>, vars: Map<String, String>) = steps.map { s ->
        s.copy(arg = ref.replace(s.arg) { vars[it.groupValues[1]] ?: throw PlanError("Missing variable @${it.groupValues[1]}") })
            .also(::validate)
    }

    private fun validate(s: Step) {
        when (s.tool) {
            Tool.OPEN_URL -> if (UrlPolicy.normalize(s.arg.substringBefore('|').trim()) == null)
                throw PlanError("Only plain https URLs are allowed: ${s.arg}")
            Tool.WAIT -> if (s.arg.toIntOrNull() !in 1..30) throw PlanError("wait must be 1-30 seconds")
            Tool.GMAIL_CHECK -> if ('@' !in s.arg) throw PlanError("gmail_check needs an email address")
            else -> {}
        }
    }

    /** A model-made plan may not introduce web addresses the person did not write. */
    fun checkPlanned(planned: List<Step>, original: String): List<Step> {
        planned.filter { it.tool == Tool.OPEN_URL }.forEach {
            if (it.arg.substringBefore('|').trim() !in Planner.urls(original)) throw PlanError("Plan added a URL that is not in the instruction")
        }
        return planned
    }
}
