package com.example.agent.instruction

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Instruction(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val text: String,
    val enabled: Boolean = true,
    /** Previous texts, newest first. */
    val revisions: List<String> = emptyList()
) {
    fun edited(newName: String, newText: String) = copy(
        name = newName, text = newText,
        revisions = if (newText == text) revisions else (listOf(text) + revisions).take(10))
}

/** App-private storage. Backup is disabled in the manifest. */
class InstructionStore(context: Context) {
    private val p = context.getSharedPreferences("instructions", Context.MODE_PRIVATE)

    fun all(): List<Instruction> {
        val a = JSONArray(p.getString("list", "[]") ?: "[]")
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val r = o.getJSONArray("revisions")
            Instruction(o.getString("id"), o.getString("name"), o.getString("text"),
                o.getBoolean("enabled"), (0 until r.length()).map(r::getString))
        }
    }

    fun save(item: Instruction) {
        val list = all()
        write(if (list.any { it.id == item.id }) list.map { if (it.id == item.id) item else it } else list + item)
    }

    fun delete(id: String) = write(all().filterNot { it.id == id })

    private fun write(list: List<Instruction>) {
        val a = JSONArray()
        list.forEach {
            a.put(JSONObject().put("id", it.id).put("name", it.name).put("text", it.text)
                .put("enabled", it.enabled).put("revisions", JSONArray(it.revisions)))
        }
        p.edit().putString("list", a.toString()).apply()
    }

    private val cipher = SecretCipher(KeystoreKey::get)

    /** Encrypted at rest. A plaintext key from an older build is migrated and erased on first read. */
    var apiKey: String
        get() {
            p.getString("key", null)?.let { old -> apiKey = old }
            return p.getString("key_enc", null)?.let(cipher::decrypt) ?: ""
        }
        set(v) {
            val enc = v.trim().takeIf { it.isNotEmpty() }?.let { runCatching { cipher.encrypt(it) }.getOrNull() }
            p.edit().remove("key").apply { if (enc == null) remove("key_enc") else putString("key_enc", enc) }.apply()
        }
    var allowedApps: String
        get() = p.getString("apps", null) ?: AccessPolicy.DEFAULT_APPS.joinToString("\n")
        set(v) { p.edit().putString("apps", v).apply() }
    var allowedDomains: String
        get() = p.getString("domains", null) ?: AccessPolicy.DEFAULT_DOMAINS.joinToString("\n")
        set(v) { p.edit().putString("domains", v).apply() }
    fun policy() = AccessPolicy(AccessPolicy.parseList(allowedApps), AccessPolicy.parseList(allowedDomains))
    var model: String
        get() = p.getString("model", GeminiBrain.DEFAULT_MODEL) ?: GeminiBrain.DEFAULT_MODEL
        set(v) { p.edit().putString("model", v.trim()).apply() }
    val history: List<String>
        get() = (p.getString("history", "") ?: "").lines().filter { it.isNotEmpty() }
    fun log(line: String) {
        p.edit().putString("history", (history + line.replace('\n', ' ')).takeLast(200).joinToString("\n")).apply()
    }
}
