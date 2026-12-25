package com.example.agent.instruction

import java.net.URI

/** Exact https URL handling. Anything that cannot be normalised is rejected. */
object UrlPolicy {
    private val host = Regex("[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+")

    fun normalize(url: String): String? {
        if (url.any { it.isWhitespace() || it.isISOControl() || it == '\\' || it.code > 126 }) return null
        val u = try { URI(url).normalize() } catch (e: Exception) { return null }
        if (!"https".equals(u.scheme, true) || u.rawUserInfo != null) return null
        val h = u.host?.lowercase() ?: return null
        if (!host.matches(h) || h.split('.').any { it.startsWith("xn--") }) return null
        if (u.port != -1 && u.port != 443) return null
        val path = u.rawPath.orEmpty().ifEmpty { "/" }
        if (path.startsWith("/..")) return null
        return "https://$h$path" + (u.rawQuery?.let { "?$it" } ?: "") + (u.rawFragment?.let { "#$it" } ?: "")
    }

    fun hostOf(url: String): String? = normalize(url)?.let { URI(it).host }

    /** An address bar omits "https://"; any other scheme stays visible and is rejected. */
    fun shown(bar: String): String? = normalize(if ("://" in bar) bar else "https://$bar")

    /** Whole-URL comparison. The one tolerated display difference is a hidden leading "www.". */
    fun matchesShown(requested: String, bar: String): Boolean {
        val want = normalize(requested) ?: return false
        val got = shown(bar) ?: return false
        return got == want || got == want.replaceFirst("https://www.", "https://")
    }
}

/** Default deny: only listed apps and hosts, and sensitive ones stay blocked even if listed. */
class AccessPolicy(val apps: Set<String>, val domains: Set<String>) {
    fun allowsApp(pkg: String) = !sensitive(pkg) && pkg !in UNSUPPORTED_BROWSERS && pkg in apps
    fun allowsHost(host: String) = !sensitive(host) && host.lowercase() in domains

    companion object {
        const val GMS = "com.google.android.gms"
        val DEFAULT_APPS = setOf("com.android.chrome", "com.android.vending", "com.google.android.youtube")
        val DEFAULT_DOMAINS = setOf("myaccount.google.com", "play.google.com", "youtube.com", "www.youtube.com", "m.youtube.com")
        /** Supported browsers and the view ids of their address bars. */
        val URL_BARS = mapOf(
            "com.android.chrome" to setOf("com.android.chrome:id/url_bar"),
            "org.mozilla.firefox" to setOf("org.mozilla.firefox:id/mozac_browser_toolbar_url_view"),
            "com.microsoft.emmx" to setOf("com.microsoft.emmx:id/url_bar"),
            "com.brave.browser" to setOf("com.brave.browser:id/url_bar"),
            "com.sec.android.app.sbrowser" to setOf("com.sec.android.app.sbrowser:id/location_bar_edit_text"),
            "com.opera.browser" to setOf("com.opera.browser:id/url_field", "com.opera.browser:id/url_bar"))
        val BROWSERS = URL_BARS.keys

        /** Known browsers whose address cannot be checked: denied even if listed in Allowed apps. */
        val UNSUPPORTED_BROWSERS = setOf("com.chrome.beta", "com.chrome.dev", "com.chrome.canary", "org.mozilla.firefox_beta",
            "org.mozilla.fenix", "org.mozilla.focus", "com.microsoft.emmx.beta", "com.brave.browser_beta",
            "com.brave.browser_nightly", "com.sec.android.app.sbrowser.beta", "com.opera.browser.beta", "com.opera.mini.native",
            "com.opera.gx", "com.duckduckgo.mobile.android", "com.vivaldi.browser", "com.kiwibrowser.browser",
            "com.UCMobile.intl", "com.mi.globalbrowser", "com.android.browser", "org.torproject.torbrowser")
        val DEFAULT = AccessPolicy(DEFAULT_APPS, DEFAULT_DOMAINS)

        private val sensitiveName = Regex("(?i)(bank|bkash|nagad|upay|dbbl|rocket|paypal|wallet|paisa|\\.pay\\b|pay\\.|payment|" +
            "finance|money|binance|crypto|authenticator|password|bitwarden|lastpass|keepass|messaging|\\.mms\\b|\\.sms\\b)")

        fun sensitive(name: String) = sensitiveName.containsMatchIn(name)

        fun parseList(text: String) = text.split(Regex("[\\s,]+")).map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
    }
}

enum class TapDecision { ALLOW, ASK, DENY }

/** Policy for taps chosen by the model. Only known navigation controls pass without a question. */
object ModelTapPolicy {
    private val blocked = Regex("(?i)\\b(buy|pay|payment|purchase|order|checkout|subscribe|unsubscribe|join|rent|donate|transfer|" +
        "withdraw|redeem|upgrade|install|uninstall|update|delete|remove|erase|clear|reset|discard|deactivate|disable|turn off|" +
        "block|report|send|post|publish|share|reply|comment|upload|call|invite|password|passkey|security|recovery|2-step|" +
        "sign out|log out|sign in|log in|add account|change|allow|grant)\\b")
    private val safe = setOf("menu", "more", "more options", "navigate up", "back", "you", "profile", "account", "accounts",
        "home", "library", "history", "settings", "switch account", "manage your google account", "personal info",
        "email", "google account email")
    private val avatar = Regex("(?i)google account: .*")
    private val confirmWords = Regex("(?i)(ok|okay|yes|continue|confirm|agree|i agree|accept|next|done|submit|save|proceed|got it)")

    fun generic(label: String) = confirmWords.matches(label.trim())

    fun classify(label: String, screenTexts: List<String>, targets: Collection<String>): TapDecision {
        val l = label.trim()
        // a label the keyword rules cannot read is unknown, so it is denied
        if (l.isEmpty() || l.any { it.isLetter() && it.code > 127 }) return TapDecision.DENY
        if (l.none { it in 'a'..'z' || it in 'A'..'Z' }) return TapDecision.DENY
        if (blocked.containsMatchIn(l)) return TapDecision.DENY
        if (generic(l) && screenTexts.any { blocked.containsMatchIn(it) }) return TapDecision.DENY
        val own = targets.any { t -> "@" in t && l.lowercase().split(Regex("[\\s()<>,]+")).contains(t.lowercase()) }
        return if (own || l.lowercase() in safe || avatar.matches(l)) TapDecision.ALLOW else TapDecision.ASK
    }
}
