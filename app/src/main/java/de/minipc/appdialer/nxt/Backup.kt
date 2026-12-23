package de.minipc.appdialer.nxt

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.first

// Einstellungen sichern/wiederherstellen als Textdatei - ohne Netzwerk, ohne Konto.
// Das Format ist eigenstaendig (kein org.json), damit es im Unit-Test laeuft (BackupTest).

const val BACKUP_HEADER = "AppDialerNXT-Backup\t1"

private fun esc(s: String) = s.replace("\\", "\\\\").replace("\n", "\\n").replace("\t", "\\t")

private fun unesc(s: String): String {
    val sb = StringBuilder()
    var i = 0
    while (i < s.length) {
        val c = s[i]
        if (c == '\\' && i + 1 < s.length) {
            when (s[i + 1]) { 'n' -> sb.append('\n'); 't' -> sb.append('\t'); else -> sb.append(s[i + 1]) }
            i += 2
        } else { sb.append(c); i++ }
    }
    return sb.toString()
}

/** Werte nach Typ: b/i/l/f/d/s und ss (String-Menge, Elemente tab-getrennt). Unbekannte Typen fallen weg. */
fun encodeBackup(items: Map<String, Any>): String = buildString {
    append(BACKUP_HEADER).append('\n')
    for ((k, v) in items.toSortedMap()) {
        val (t, value) = when (v) {
            is Boolean -> "b" to v.toString()
            is Int -> "i" to v.toString()
            is Long -> "l" to v.toString()
            is Float -> "f" to v.toString()
            is Double -> "d" to v.toString()
            is String -> "s" to esc(v)
            is Set<*> -> "ss" to v.map { esc(it.toString()) }.sorted().joinToString("\t")
            else -> continue
        }
        append(t).append('\t').append(esc(k)).append('\t').append(value).append('\n')
    }
}

/** Liest eine Sicherung; wirft IllegalArgumentException, wenn es keine AppDialer-Sicherung ist. */
fun decodeBackup(text: String): Map<String, Any> {
    val lines = text.replace("\r\n", "\n").split('\n')
    require(lines.firstOrNull() == BACKUP_HEADER) { "keine AppDialer-Sicherung" }
    val out = LinkedHashMap<String, Any>()
    for (line in lines.drop(1)) {
        if (line.isEmpty()) continue
        val p = line.split('\t')
        if (p.size < 2) continue
        val key = unesc(p[1])
        val raw = p.drop(2)
        val v: Any? = when (p[0]) {
            "b" -> raw.singleOrNull()?.toBooleanStrictOrNull()
            "i" -> raw.singleOrNull()?.toIntOrNull()
            "l" -> raw.singleOrNull()?.toLongOrNull()
            "f" -> raw.singleOrNull()?.toFloatOrNull()
            "d" -> raw.singleOrNull()?.toDoubleOrNull()
            "s" -> raw.singleOrNull()?.let(::unesc) ?: ""
            "ss" -> raw.filter { it.isNotEmpty() }.map(::unesc).toSet()
            else -> null
        }
        if (v != null) out[key] = v
    }
    return out
}

suspend fun Context.exportSettings(uri: Uri) {
    val text = encodeBackup(dataStore.data.first().asMap().mapKeys { it.key.name }.filterKeys { it in KEY_TYPES })
    contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
}

const val BACKUP_MAX_BYTES = 1024 * 1024

/** Liest hoechstens [max] Bytes; mehr -> IllegalArgumentException (vor dem Zusammenbauen im Speicher). */
fun readCapped(input: java.io.InputStream, max: Int = BACKUP_MAX_BYTES): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (true) {
        val n = input.read(buf)
        if (n < 0) break
        out.write(buf, 0, n)
        require(out.size() <= max) { "Sicherung zu gross" }
    }
    return out.toByteArray()
}

/** Nur bekannte Einstellungs-Schluessel (K) mit passendem Typ; sonst IllegalArgumentException (ganze Datei abgelehnt). */
fun validateBackup(items: Map<String, Any>): Map<String, Any> {
    for ((k, v) in items) {
        val t = KEY_TYPES[k]
        val ok = when (v) {
            is Boolean -> t == "b"; is Int -> t == "i"; is Long -> t == "l"; is Float -> t == "f" && v.isFinite()   // NaN ueberstuende jedes coerceIn
            is String -> t == "s"; is Set<*> -> t == "ss" && v.all { it is String }
            else -> false
        }
        require(ok) { "unbekannter Schluessel oder Typ: $k" }
    }
    return items
}

/** Ersetzt alle Einstellungen durch die Sicherung. Liefert die Zahl der Werte. */
suspend fun Context.importSettings(uri: Uri): Int {
    val text = contentResolver.openInputStream(uri)!!.use { readCapped(it) }.decodeToString()
    val items = validateBackup(decodeBackup(text))
    dataStore.edit { p ->
        p.clear()
        @Suppress("UNCHECKED_CAST")
        for ((k, v) in items) when (v) {
            is Boolean -> p[booleanPreferencesKey(k)] = v
            is Int -> p[intPreferencesKey(k)] = v
            is Long -> p[longPreferencesKey(k)] = v
            is Float -> p[floatPreferencesKey(k)] = v
            is String -> p[stringPreferencesKey(k)] = v
            is Set<*> -> p[stringSetPreferencesKey(k)] = v as Set<String>
        }
    }
    return items.size
}
