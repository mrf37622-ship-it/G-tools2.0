package com.example.agent.nav

/** Apps the agent may operate. Account screens opened by Google apps live in Play services. */
enum class TargetApp(val packageName: String, val extraPackages: Set<String> = emptySet()) {
    CHROME("com.android.chrome"),
    YOUTUBE("com.google.android.youtube", setOf("com.google.android.gms")),
    PLAY_STORE("com.android.vending", setOf("com.google.android.gms"));

    fun allows(pkg: String) = pkg == packageName || pkg in extraPackages
}

data class UiElement(val id: Int, val label: String, val clickable: Boolean, val password: Boolean = false,
    /** Where the node is, to detect that it changed. Never leaves the device. */
    val key: String = "")

sealed interface NavAction {
    data class Tap(val id: Int) : NavAction
    data object Scroll : NavAction
    data object Back : NavAction
    data object GiveUp : NavAction
}

/** Gemini implements this. It only chooses navigation; it never sees or produces a check result. */
fun interface NavigationAdvisor {
    suspend fun next(app: TargetApp, screen: List<UiElement>): NavAction
}

/** The only view of a screen that may leave the device: navigation controls, with addresses masked. */
object UiSanitizer {
    private val email = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val words = Regex("(?i)\\b(account|google|manage|settings|personal info|email|profile|menu|more|switch|you|navigate up|back)\\b")

    private val digits = Regex("\\d(?:[ -]?\\d){3,}")

    private fun named(goal: String, label: String) = label.length >= 3 &&
        Regex("(?i)(?<![\\p{L}\\p{N}])" + Regex.escape(label) + "(?![\\p{L}\\p{N}])").containsMatchIn(goal)

    fun sanitize(elements: List<UiElement>, target: String): List<UiElement> = sanitize(elements, listOf(target), "")

    /** A label also passes if the person wrote it, whole, in the goal. */
    fun sanitize(elements: List<UiElement>, targets: Collection<String>, goal: String): List<UiElement> = elements
        .filter { it.clickable && !it.password }
        .mapNotNull { e ->
            val found = email.findAll(e.label).map { it.value.lowercase() }.toList()
            val label = when {
                found.isNotEmpty() -> if (found.all { f -> targets.any { it.equals(f, ignoreCase = true) } }) "[TARGET_ACCOUNT]" else "[OTHER_ACCOUNT]"
                e.label.length <= 40 && (words.containsMatchIn(e.label) || named(goal, e.label)) ->
                    e.label.replace(digits, "[NUMBER]").replace('\n', ' ')
                else -> return@mapNotNull null
            }
            e.copy(label = label)
        }
}

/** Every advisor choice is checked here before the controller executes it. */
class NavigationGuard(private val maxSteps: Int = 15) {
    private val banned = Regex("(?i)(delete|remove|sign out|log out|password|security|buy|pay|purchase|subscribe|install|send)")
    private var steps = 0

    fun approve(action: NavAction, offered: List<UiElement>): NavAction {
        if (++steps > maxSteps) return NavAction.GiveUp
        if (action is NavAction.Tap) {
            val element = offered.firstOrNull { it.id == action.id } ?: return NavAction.GiveUp
            if (banned.containsMatchIn(element.label)) return NavAction.GiveUp
        }
        return action
    }
}
