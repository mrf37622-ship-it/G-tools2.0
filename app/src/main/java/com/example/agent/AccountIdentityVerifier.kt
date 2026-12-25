package com.example.agent

/** Identity of the signed-in account, taken from the page's "Google Account: Name (email)" control. */
object AccountIdentityVerifier {
    private val email = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")

    /** Null unless all such controls agree on exactly one address. */
    fun activeEmail(labels: List<String>): String? =
        labels.filter { it.startsWith("Google Account:") }
            .flatMap { l -> email.findAll(l).map { it.value.lowercase() } }
            .distinct().singleOrNull()

    /** Signed-in accounts other than the first can be served under /u/<n>/. Identity is still checked by address. */
    private val target = Regex("(https://)?myaccount\\.google\\.com/(u/\\d+/)?email(\\?.*)?")

    fun isTargetUrl(url: String): Boolean = target.matches(url)

    /** True only if the label holds the address as a whole token (spaces, newlines or brackets around it). */
    fun rowMatches(label: String, address: String) =
        label.lowercase().split(Regex("[\\s\\u00A0()<>,]+")).contains(address.lowercase())
}
