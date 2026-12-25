package com.example.agent.instruction

/** Code-level policy. The model cannot change or bypass it. Keyword based, English UI. */
object SafetyPolicy {
    private val sensitive = Regex("(?i)\\b(buy|pay|payment|purchase|order|checkout|subscribe|join|rent|donate|transfer|redeem|upgrade|" +
        "install|uninstall|update|delete|remove|erase|clear|reset|discard|block|report|send|post|publish|share|reply|comment|" +
        "upload|call|invite|password|passkey|security|recovery|2-step|sign out|log out|sign in|log in|add account|change|allow|grant|" +
        "withdraw|withdrawal|unsubscribe|deactivate|disable|turn[ -]off|switch[ -]off|opt[ -]out|unlink|disconnect|revoke|" +
        "unfollow|unfriend|wipe|format|terminate|close (my |your )?account|" +
        "cancel (my |your )?(subscription|membership|order|plan))\\b")
    private val spaces = Regex("[\\s\\u00A0]+")
    private val generic = Regex("(?i)(ok|okay|yes|continue|confirm|agree|i agree|accept|next|done|submit|save|proceed|got it)")
    private val challenges = listOf("captcha", "not a robot", "2-step verification", "verification code",
        "enter the code", "verify it", "one-time password")

    fun needsConfirmation(label: String, screenTexts: List<String>): Boolean {
        // line breaks and non-breaking spaces must not split "Turn off"
        val l = label.replace(spaces, " ").trim()
        return sensitive.containsMatchIn(l) || l.none { it in 'a'..'z' || it in 'A'..'Z' } ||
            (generic.matches(l) && screenTexts.any { sensitive.containsMatchIn(it.replace(spaces, " ")) })
    }

    /** Apps the agent never operates: system settings, permission and install dialogs, and itself. */
    fun blockedPackage(pkg: String, own: String) = pkg == own || pkg == "android" || pkg == "com.android.systemui" ||
        listOf("settings", "permissioncontroller", "packageinstaller").any { it in pkg }

    fun challenge(screen: Screen): String? {
        if (screen.hasPasswordField) return "PASSWORD_REQUIRED"
        val all = (screen.texts + screen.elements.map { it.label }).joinToString(" ").lowercase()
        return if (challenges.any { it in all }) "SECURITY_CHALLENGE_REQUIRED" else null
    }

    private val email = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val digits = Regex("\\d(?:[ -]?\\d){3,}")

    /** Addresses and long numbers never leave the device or enter history. */
    fun mask(s: String, targets: Collection<String> = emptyList()): String {
        val masked = email.replace(s) { m ->
            if (targets.any { it.equals(m.value, ignoreCase = true) }) "[TARGET_ACCOUNT]" else "[EMAIL]"
        }
        return digits.replace(masked, "[NUMBER]")
    }
}
