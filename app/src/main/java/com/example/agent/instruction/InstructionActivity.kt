package com.example.agent.instruction

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.agent.GToolsAccessibilityService
import com.example.ui.theme.GToolsTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val CONSENT =
    "What goes to Google's Gemini API: (1) your plain-language lines, with URLs, email addresses and long numbers replaced " +
    "by placeholders; (2) for goal steps: the goal, the app's package name, labels of navigation buttons (account-related words, " +
    "or a label you named in the goal), and notes about failed tries. Names or other words inside those lines and labels " +
    "are NOT hidden. Input, password and code fields are never read into it. Nothing is sent if you only use direct commands.\n\n" +
    "Gemini-তে যা যায়: (১) সাধারণ ভাষায় লেখা আপনার লাইন, যেখানে URL, email ও লম্বা সংখ্যার বদলে প্রতীক বসে; (২) goal ধাপে: লক্ষ্য, " +
    "অ্যাপের package নাম, নেভিগেশন বোতামের লেখা (অ্যাকাউন্ট-সংক্রান্ত শব্দ, বা goal-এ আপনার লেখা নাম) এবং ব্যর্থ চেষ্টার নোট। " +
    "এসবের ভেতরের নাম বা অন্য শব্দ ঢাকা হয় না। ইনপুট, পাসওয়ার্ড বা কোডের ঘর কখনো এতে নেওয়া হয় না। শুধু সরাসরি কমান্ড ব্যবহার করলে কিছুই যায় না।"

class InstructionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = InstructionStore(this)
        setContent {
            GToolsTheme {
                var items by remember { mutableStateOf(store.all()) }
                var editing by remember { mutableStateOf<Instruction?>(null) }
                var deleting by remember { mutableStateOf<Instruction?>(null) }
                var key by remember { mutableStateOf(store.apiKey) }
                var model by remember { mutableStateOf(store.model) }
                var plan by remember { mutableStateOf<Pair<Instruction, List<Step>>?>(null) }
                var message by remember { mutableStateOf("") }
                var busy by remember { mutableStateOf(false) }
                var history by remember { mutableStateOf(store.history) }
                var on by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                var planJob by remember { mutableStateOf<Job?>(null) }
                var sending by remember { mutableStateOf<Instruction?>(null) }
                var apps by remember { mutableStateOf(store.allowedApps) }
                var domains by remember { mutableStateOf(store.allowedDomains) }
                LaunchedEffect(Unit) {
                    while (true) { on = GToolsAccessibilityService.instance != null; history = store.history; delay(1000) }
                }

                fun makePlan(item: Instruction) {
                    planJob = scope.launch {
                        busy = true; plan = null; message = "Planning…"
                        try {
                            var steps = InstructionParser.steps(item.text)
                            if (steps.any { it.natural }) {
                                if (store.apiKey.isEmpty()) throw PlanError("Natural-language steps need a Gemini API key")
                                steps = Planner(GeminiBrain(store.apiKey, store.model)::ask).plan(item.text)
                            }
                            InstructionParser.expand(steps, InstructionParser.variables(item.text))
                            plan = item to steps
                            message = "Review the plan, then approve it."
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) { message = "Planning failed: ${e.message}" }
                        busy = false
                    }
                }

                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Instructions", style = MaterialTheme.typography.headlineSmall)
                        Button({
                            planJob?.cancel(); busy = false; plan = null; sending = null; message = "Stopped."
                            GToolsAccessibilityService.instance?.stopInstruction()
                        }, Modifier.fillMaxWidth()) { Text("STOP Instruction") }
                        Text(CONSENT, style = MaterialTheme.typography.bodySmall)
                        if (!on) {
                            Text("Accessibility permission is off. Running needs it. / Accessibility চালু নেই; Run করতে এটি লাগবে।")
                            TextButton({ startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("Accessibility Settings") }
                        }
                        OutlinedTextField(key, { key = it; store.apiKey = it }, Modifier.fillMaxWidth(),
                            label = { Text("Gemini API key (encrypted on this phone)") },
                            visualTransformation = PasswordVisualTransformation(), singleLine = true)
                        OutlinedTextField(model, { model = it; store.model = it }, Modifier.fillMaxWidth(),
                            label = { Text("Gemini model") }, singleLine = true)

                        OutlinedTextField(apps, { apps = it; store.allowedApps = it; plan = null }, Modifier.fillMaxWidth(),
                            label = { Text("Allowed apps (package names) / অনুমোদিত অ্যাপ") })
                        OutlinedTextField(domains, { domains = it; store.allowedDomains = it; plan = null }, Modifier.fillMaxWidth(),
                            label = { Text("Allowed sites (exact host) / অনুমোদিত সাইট") })

                        val draft = editing
                        if (draft == null) {
                            Button({ editing = Instruction(name = "", text = "") }) { Text("Create Instruction") }
                        } else {
                            OutlinedTextField(draft.name, { editing = draft.copy(name = it) }, Modifier.fillMaxWidth(), label = { Text("Name") })
                            OutlinedTextField(draft.text, { editing = draft.copy(text = it) }, Modifier.fillMaxWidth(),
                                label = { Text("Steps") }, minLines = 5)
                            Text("One step per line. @name = value, then {{name}}.\n" + Tool.values().joinToString("\n") { it.help },
                                style = MaterialTheme.typography.bodySmall)
                            Row {
                                TextButton({
                                    val old = items.firstOrNull { it.id == draft.id }
                                    store.save(old?.edited(draft.name, draft.text) ?: draft)
                                    items = store.all(); editing = null; plan = null
                                }, enabled = draft.name.isNotBlank() && draft.text.isNotBlank()) { Text("Save") }
                                TextButton({ editing = null }) { Text("Cancel") }
                                if (draft.revisions.isNotEmpty()) {
                                    TextButton({ editing = draft.copy(text = draft.revisions.first()) }) { Text("Load previous") }
                                }
                            }
                        }

                        items.forEach { item ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp)) {
                                    Row {
                                        Text(item.name, Modifier.weight(1f))
                                        Switch(item.enabled, { store.save(item.copy(enabled = it)); items = store.all(); plan = null })
                                    }
                                    Row {
                                        TextButton({
                                            plan = null
                                            val natural = runCatching { InstructionParser.steps(item.text).any { it.natural } }.getOrDefault(false)
                                            if (natural) sending = item else makePlan(item)
                                        }, enabled = item.enabled && !busy) { Text("Run Instruction") }
                                        TextButton({ editing = item }) { Text("Edit") }
                                        TextButton({ deleting = item }) { Text("Delete") }
                                    }
                                }
                            }
                        }

                        Text(message)
                        plan?.let { (item, steps) ->
                            Text(steps.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n"))
                            Button({
                                val agent = GToolsAccessibilityService.instance
                                if (agent != null) {
                                    val refused = agent.runInstruction(item.name, item.text, steps)
                                    if (refused == null) plan = null
                                    message = refused ?: "Running. Use the STOP overlay at any time."
                                }
                            }, enabled = on) { Text("Approve & run") }
                        }

                        Text("Progress, history and errors", style = MaterialTheme.typography.titleMedium)
                        Text(history.takeLast(60).asReversed().joinToString("\n"), style = MaterialTheme.typography.bodySmall)
                    }
                }
                sending?.let { item ->
                    val outgoing = runCatching { InstructionParser.steps(item.text).filter { it.natural }.joinToString("\n") { Planner.outgoing(it.arg).text } }
                        .getOrElse { "Cannot send: ${it.message}" }
                    AlertDialog(onDismissRequest = { sending = null },
                        title = { Text("Send to Gemini? / Gemini-তে পাঠাবেন?") },
                        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
                            Text("Exactly these lines, with a fixed list of tool names / টুলের নামের স্থির তালিকাসহ ঠিক এই লাইনগুলো:\n\n$outgoing")
                        } },
                        confirmButton = { TextButton({ sending = null; makePlan(item) }) { Text("Send / পাঠান") } },
                        dismissButton = { TextButton({ sending = null }) { Text("Cancel") } })
                }
                deleting?.let { item ->
                    AlertDialog(onDismissRequest = { deleting = null },
                        title = { Text("Delete ${item.name}?") },
                        confirmButton = { TextButton({ store.delete(item.id); items = store.all(); deleting = null; plan = null }) { Text("Delete") } },
                        dismissButton = { TextButton({ deleting = null }) { Text("Cancel") } })
                }
            }
        }
    }
}
