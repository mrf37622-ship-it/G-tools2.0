package com.example.agent

/** Pure batch-queue rules. An account leaves the queue only after its result is saved or it is skipped. */
object QueueOps {
    fun next(pending: List<String>) = pending.drop(1)

    fun record(results: List<String>, email: String, line: String) =
        results.filterNot { it.startsWith("$email: ") } + line

    /** UNKNOWN accounts first, without losing accounts that were never checked. */
    fun retry(pending: List<String>, results: List<String>) = (unknown(results) + pending).distinct()

    fun unknown(results: List<String>) =
        results.filter { ": UNKNOWN" in it }.map { it.substringBefore(": ") }
}
