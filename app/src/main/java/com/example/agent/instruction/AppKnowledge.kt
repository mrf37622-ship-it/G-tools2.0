package com.example.agent.instruction

/** Trusted, static knowledge about supported Android apps. */
object AppKnowledge {

    fun instructionsForPackage(pkg: String): String = when (pkg) {
        "com.android.chrome",
        "org.mozilla.firefox",
        "com.microsoft.emmx",
        "com.brave.browser",
        "com.sec.android.app.sbrowser",
        "com.opera.browser" ->
            """
            APP KNOWLEDGE: Browser
            - Identify browser navigation controls from visible labels.
            - Use only the already-authorized website and navigation goal.
            - Never enter or request passwords, OTPs, recovery codes or passkeys.
            - Do not bypass CAPTCHA, 2FA or security warnings.
            """.trimIndent()

        "com.google.android.gm" ->
            """
            APP KNOWLEDGE: Gmail
            - Recognize inbox, account profile and ordinary navigation.
            - Do not send, delete, archive or modify messages unless explicitly authorized.
            - Never expose message contents or credentials unnecessarily.
            """.trimIndent()

        "com.google.android.vending" ->
            """
            APP KNOWLEDGE: Google Play Store
            - Recognize app search, app details and navigation.
            - Never purchase, subscribe, install or uninstall without explicit authorization.
            """.trimIndent()

        "com.google.android.youtube" ->
            """
            APP KNOWLEDGE: YouTube
            - Recognize home, search, library and navigation controls.
            - Do not publish, comment, subscribe or change account settings.
            """.trimIndent()

        else ->
            """
            APP KNOWLEDGE: Other Android app
            - Use only visible, clearly identified navigation controls.
            - Do not assume a button's purpose from its position alone.
            - Ask for user intervention when the screen is ambiguous.
            """.trimIndent()
    }
}
