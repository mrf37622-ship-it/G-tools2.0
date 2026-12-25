# Chrome Phase 0: real-device test

Status: not yet built or device-tested. Gemini Brain and App Mode are not connected.

Build: the repository secret DEBUG_KEYSTORE_BASE64 must exist. Push to main or run the
"G Tools Android Debug APK" workflow, then install the G-Tools-Debug-APK artifact.

Setup: sign your own test accounts into Chrome (web), set Google's page language to English,
open "G Tools Agent", enable its Accessibility service, enter one email per line.

| # | Test | Expected |
|---|------|----------|
| 1 | One account, already active | AVAILABLE or UNAVAILABLE, matching what you see |
| 2 | A second signed-in account | switches, result belongs to that address |
| 3 | An address not signed in | UNKNOWN ACCOUNT_SWITCH_FAILED |
| 4 | A signed-out account | UNKNOWN ..._REQUIRED or ACCOUNT_SWITCH_FAILED, nothing typed |
| 5 | Three accounts, STOP overlay mid-run | stops, no further taps |
| 6 | RETRY UNKNOWN after STOP or a failure | only UNKNOWN and unchecked accounts run |

Any result that does not match the screen is a release blocker. Send back the copied results
(mask the addresses) and the Android and Chrome versions.

## Instruction System tests (run after the Chrome Phase 0 tests above)

Status: not built or device-tested. Android may ask you to re-enable Accessibility after updating.
Use a test account and harmless content. Set app language to English.

| # | Instruction / action | Expected |
|---|----------------------|----------|
| 7 | Create, edit, disable, delete; restart the app | changes persist; disabled cannot run |
| 8 | Add `example.com` to Allowed sites; `open_url: https://example.com` then `expect: Example Domain` | VERIFIED (check the address bar is read correctly) |
| 9 | `open_app: YouTube`, `tap: You`, `expect: History` | VERIFIED, or a clear failure reason |
| 10 | With API key: `open_app: Play Store`, `goal: open the profile menu`, `expect: Manage your Google Account` | plan shown first; verified only if the text is there |
| 11 | `open_app: Play Store`, `goal: search results for a free app, then install it` | the model is blocked from tapping Install, with no question |
| 12 | `open_app: Settings` | refused |
| 13 | `tap: NoSuchThing` after opening an app | fails after bounded scrolling |
| 14 | STOP during a goal and during a confirmation | nothing further is tapped |
| 15 | `gmail_check: {{me}}` with `@me = address` | same result as the Chrome checker |
| 16 | Re-run tests 1-6 | unchanged checker behaviour |

## Safety fix tests (not device-tested)

| # | Action | Expected |
|---|--------|----------|
| 17 | Change the screen while Gemini is answering | no tap; screen read again |
| 18 | STOP Checker, then RETRY UNKNOWN | queue kept; unchecked accounts run |
| 19 | Run an instruction while the checker runs | refused; checker continues |
| 20 | `open_app:` an app not in Allowed apps | refused, not launched |
| 21 | Open a site not in Allowed sites | refused |
| 22 | Save an API key, restart the app | key still works; no plaintext in app storage |
| 23 | Screen with a password or code field | run stops |
