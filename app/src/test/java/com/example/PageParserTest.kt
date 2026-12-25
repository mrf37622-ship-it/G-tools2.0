package com.example

import com.example.agent.PageParser
import com.example.core.RuleEngine
import org.junit.Assert.*
import org.junit.Test

class PageParserTest {
    private val me = "a@gmail.com"
    private val body = RuleEngine.UNAVAILABLE_EXACT

    @Test fun readsMatchingSection() =
        assertEquals(body, PageParser.parse(listOf("Google Account email", me, body), me)?.visibleText)

    @Test fun rejectsOtherAccount() =
        assertNull(PageParser.parse(listOf("Google Account email", "b@gmail.com", body), me))

    @Test fun rejectsContactSection() =
        assertNull(PageParser.parse(listOf("Google Account email", "Contact email", me, body), me))
}
