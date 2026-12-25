package com.example.agent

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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.agent.instruction.InstructionActivity
import com.example.ui.theme.GToolsTheme
import kotlinx.coroutines.delay

class AgentActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = AgentStore(this)
        setContent {
            GToolsTheme {
                var emails by remember { mutableStateOf(store.emails) }
                var results by remember { mutableStateOf(store.results) }
                var on by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    while (true) { on = GToolsAccessibilityService.instance != null; results = store.results; delay(1000) }
                }
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
                        Text("Accessibility: " + if (on) "ENABLED" else "DISABLED")
                        Text("চালু করলে G Tools স্ক্রিন পড়তে ও ট্যাপ করতে পারে: Gmail checker Chrome-এ, আর আপনার অনুমোদিত Instruction শুধু অনুমোদিত অ্যাপে। " +
                            "Checker Gemini-তে কিছু পাঠায় না; Instruction-এর goal বা সাধারণ ভাষার লাইন পাঠায় (Instructions পেজে বিস্তারিত)। শুধু নিজের অ্যাকাউন্ট ব্যবহার করুন।\n" +
                            "When enabled, G Tools can read the screen and tap: in Chrome for the Gmail checker, and only in allowed apps " +
                            "for an instruction you approve. The checker sends nothing to Gemini; goal and plain-language instruction lines do.")
                        Button({ startActivity(Intent(this@AgentActivity, InstructionActivity::class.java)) }) { Text("Instructions") }
                        Button({ startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("Accessibility Settings") }
                        OutlinedTextField(emails, { emails = it; store.emails = it }, Modifier.fillMaxWidth(),
                            label = { Text("প্রতি লাইনে একটি email") })
                        Button({ GToolsAccessibilityService.instance?.start() }, enabled = on) { Text("START") }
                        val agent = GToolsAccessibilityService.instance
                        Row { TextButton({ agent?.pause() }) { Text("PAUSE") }; TextButton({ agent?.resume() }) { Text("RESUME") }; TextButton({ agent?.stopAll() }) { Text("STOP") } }
                        Row { TextButton({ agent?.skip() }) { Text("SKIP") }; TextButton({ agent?.retryUnknown() }) { Text("RETRY UNKNOWN") } }
                        Text("বাকি: ${store.pending.size}")
                        val clipboard = LocalClipboardManager.current
                        TextButton({ clipboard.setText(AnnotatedString(results)) }) { Text("COPY RESULTS") }
                        Text(results)
                    }
                }
            }
        }
    }
}
