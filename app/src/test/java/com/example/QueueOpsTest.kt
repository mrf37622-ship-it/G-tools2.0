package com.example

import com.example.agent.QueueOps
import org.junit.Assert.assertEquals
import org.junit.Test

class QueueOpsTest {
    @Test fun nextDropsOnlyHead() = assertEquals(listOf("b"), QueueOps.next(listOf("a", "b")))

    @Test fun recordReplacesOldResult() = assertEquals(
        listOf("a: AVAILABLE"), QueueOps.record(listOf("a: UNKNOWN x"), "a", "a: AVAILABLE"))

    @Test fun retryKeepsUncheckedAccounts() = assertEquals(
        listOf("b", "c"), QueueOps.retry(listOf("c"), listOf("a: AVAILABLE r", "b: UNKNOWN r")))

    @Test fun findsUnknownOnly() = assertEquals(
        listOf("b"), QueueOps.unknown(listOf("a: AVAILABLE r", "b: UNKNOWN r")))
}
