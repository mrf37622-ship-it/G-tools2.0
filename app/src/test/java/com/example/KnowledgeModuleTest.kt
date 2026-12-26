package com.example

import com.example.agent.instruction.AppKnowledge
import com.example.agent.instruction.BrowserKnowledge
import com.example.agent.instruction.Screen
import org.junit.Assert.*
import org.junit.Test

class KnowledgeModuleTest {

    @Test
    fun `Google email page context excludes query and fragment`() {
        val screen = Screen(
            pkg = "com.android.chrome",
            elements = emptyList(),
            texts = emptyList(),
            url = "https://myaccount.google.com/email?authuser=private@example.com#secret",
            isBrowser = true
        )

        val context = BrowserKnowledge.safeContext(screen)

        assertTrue(context.contains("GOOGLE_ACCOUNT_EMAIL"))
        assertTrue(context.contains("myaccount.google.com"))
        assertFalse(context.contains("private@example.com"))
        assertFalse(context.contains("authuser"))
        assertFalse(context.contains("secret"))
    }

    @Test
    fun `unverified browser URL does not expose raw address`() {
        val screen = Screen(
            pkg = "com.android.chrome",
            elements = emptyList(),
            texts = emptyList(),
            url = "not a valid address private@example.com",
            isBrowser = true
        )

        val context = BrowserKnowledge.safeContext(screen)

        assertEquals("Browser context: BROWSER_URL_UNVERIFIED", context)
        assertFalse(context.contains("private@example.com"))
    }

    @Test
    fun `non browser screen is identified locally`() {
        val screen = Screen(
            pkg = "com.google.android.youtube",
            elements = emptyList(),
            texts = emptyList()
        )

        assertEquals("Browser context: NOT_BROWSER", BrowserKnowledge.safeContext(screen))
    }

    @Test
    fun `browser knowledge contains exact Fixed4 boundaries`() {
        val knowledge = BrowserKnowledge.instructionsForContext(
            "Browser context: GOOGLE_ACCOUNT_EMAIL; host=myaccount.google.com"
        )

        assertTrue(knowledge.contains("Google Account email"))
        assertTrue(knowledge.contains("Ignore Contact email"))
        assertTrue(knowledge.contains("UNKNOWN"))
        assertTrue(knowledge.contains("CAPTCHA"))
    }

    @Test
    fun `app knowledge recognizes supported apps`() {
        assertTrue(
            AppKnowledge.instructionsForPackage("com.google.android.youtube")
                .contains("YouTube")
        )
        assertTrue(
            AppKnowledge.instructionsForPackage("com.android.chrome")
                .contains("Browser")
        )
    }

    @Test
    fun `target email page sends only masked visible text`() {
        val screen = Screen(
            pkg = "com.android.chrome",
            elements = emptyList(),
            texts = listOf(
                "Google Account email",
                "Your Google Account email is used for user@example.com",
                "Contact email other@example.com",
                "Reference number 123456",
                "https://example.com/private"
            ),
            url = "https://myaccount.google.com/email",
            isBrowser = true
        )

        val result = BrowserKnowledge.safeVisibleText(
            screen,
            listOf("user@example.com")
        )

        assertTrue(result.contains("Google Account email"))
        assertTrue(result.contains("[TARGET_ACCOUNT]"))
        assertTrue(result.contains("[EMAIL]"))
        assertTrue(result.contains("[NUMBER]"))
        assertTrue(result.contains("[URL]"))
        assertFalse(result.contains("user@example.com"))
        assertFalse(result.contains("other@example.com"))
        assertFalse(result.contains("123456"))
        assertFalse(result.contains("https://"))
    }

    @Test
    fun `other Google page never sends visible page text`() {
        val screen = Screen(
            pkg = "com.android.chrome",
            elements = emptyList(),
            texts = listOf("Private page content user@example.com"),
            url = "https://myaccount.google.com/security",
            isBrowser = true
        )

        assertEquals("", BrowserKnowledge.safeVisibleText(screen, emptyList()))
    }

    @Test
    fun `non browser app never sends browser page text`() {
        val screen = Screen(
            pkg = "com.google.android.youtube",
            elements = emptyList(),
            texts = listOf("Private page content"),
            url = "https://myaccount.google.com/email",
            isBrowser = false
        )

        assertEquals("", BrowserKnowledge.safeVisibleText(screen, emptyList()))
    }

    @Test
    fun `URL masking failure blocks all page text`() {
        val screen = Screen(
            pkg = "com.android.chrome",
            elements = emptyList(),
            texts = listOf("https://example.comЖ"),
            url = "https://myaccount.google.com/email",
            isBrowser = true
        )

        assertEquals("", BrowserKnowledge.safeVisibleText(screen, emptyList()))
    }

}
