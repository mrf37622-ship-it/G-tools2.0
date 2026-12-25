# Feature preservation: V4 -> V5 -> this version

Method: git diff against the V4 ZIP. This is a source comparison, not a runtime test.
Paths are under app/src/main/java/com/example unless stated.

## Byte-identical to V4
- [x] Rule engine, statuses, CSV export: core/
- [x] Extension bridge, WebSocket protocol, demo dataset: bridge/
- [x] Dashboard, Rules and Bridge screens, report sheets, ViewModel, theme: ui/
- [x] Main launcher: MainActivity.kt
- [x] Section parser: agent/PageParser.kt
- [x] Result storage: agent/AgentStore.kt
- [x] App Mode groundwork (TargetApp, NavigationAdvisor, UiSanitizer, NavigationGuard): agent/nav/
- [x] CI workflow, Gradle files, signing config: .github/, gradle/, app/build.gradle.kts
- [x] All existing test cases are still present (lines were only added)

## Changed since V4 (feature kept, behaviour differs)
| File | Change | Version |
|---|---|---|
| agent/AccountIdentityVerifier.kt | also accepts /u/<n>/email URLs (URL check is wider); email match unchanged; adds row matching | V5 |
| agent/GToolsAccessibilityService.kt | challenge check before reopening page; Chrome-missing handling; avatar read from web content only | V5 |
| agent/QueueOps.kt | RETRY UNKNOWN keeps unchecked accounts | V5 |
| agent/AgentActivity.kt | Copy results button | V5 |
| agent/AgentActivity.kt | Instructions button | new |
| agent/GToolsAccessibilityService.kt | runs instructions; STOP during an instruction keeps the checker queue | new |
| res/xml/agent_service.xml | no longer limited to Chrome's package (needed to operate other apps); description added | new |
| AndroidManifest.xml | InstructionActivity and launcher-app query | new |

## Not present in V4 or V5, so nothing to preserve
- A working App Mode checker or a connected Gemini Brain (V4/V5 had interfaces only).
- A separate architecture document in the V4 ZIP.

## Safety fixes: intentional behaviour changes from the original V6
- Checker STOP keeps the pending queue (it used to empty it).
- Only one of checker and instruction can run; the second is refused.
- open_url accepts https only, and the host must be in Allowed sites.
- Apps must be in Allowed apps; sensitive names are always blocked.
- Gemini gets navigation labels only; unknown or destructive model taps are denied.
- Only plain-language lines go to the planner; direct commands are kept as written.
- agent/PageParser.kt, agent/AccountIdentityVerifier.kt, agent/QueueOps.kt, agent/AgentStore.kt, core/, bridge/, ui/: unchanged.
