package de.minipc.appdialer.nxt

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.content.res.XmlResourceParser
import android.net.Uri
import org.xmlpull.v1.XmlPullParser

// v0.14: Statische App-Shortcuts anderer Apps (z. B. "Neue Nachricht", "Selfie").
//
// Android gibt die Shortcuts fremder Apps ueber LauncherApps nur an den Standard-Launcher heraus. Statische
// Shortcuts stehen aber offen im Manifest (meta-data android.app.shortcuts) - die werden hier gelesen.
// Dynamische Shortcuts (z. B. "zuletzt gechattet") sind so nicht erreichbar. Nur Ziele, die eine fremde App
// starten darf (exportiert, ohne Berechtigung), werden aufgenommen - sonst gaebe es beim Antippen nur Fehler.

private const val NS = "http://schemas.android.com/apk/res/android"

private class Raw(val id: String, val label: String, val icon: Int, val enabled: Boolean) {
    var action = ""; var target: ComponentName? = null; var data = ""
    val extras = LinkedHashMap<String, String>()
}

private fun XmlResourceParser.str(res: Resources, name: String): String {
    val id = getAttributeResourceValue(NS, name, 0)
    return if (id != 0) runCatching { res.getString(id) }.getOrDefault("") else getAttributeValue(NS, name).orEmpty()
}

/**
 * Blockierend (IO-Thread). Je App die Shortcuts ihrer Launcher-Aktivitaet, als Kind.SHORTCUT.
 * [cache]: je (App, lastUpdateTime, Name) einmal geparst; nur beim vollen Neuaufbau leeren.
 */
fun loadAppShortcuts(ctx: Context, apps: List<Entry>, cache: MutableMap<String, List<Entry>> = HashMap()): List<Entry> {
    val pm = ctx.packageManager
    val out = ArrayList<Entry>()
    val used = HashSet<String>()
    for (app in apps.filter { it.kind == Kind.APP }.distinctBy { it.pkg }) runCatching {
        val stamp = runCatching { pm.getPackageInfo(app.pkg, 0).lastUpdateTime }.getOrDefault(0L)
        val ck = "${app.key}|$stamp|${app.name}"
        used += ck
        synchronized(cache) { cache[ck] }?.let { out += it; return@runCatching }
        val mine = ArrayList<Entry>()
        try {
        val ai = pm.getActivityInfo(ComponentName(app.pkg, app.cls), PackageManager.GET_META_DATA)
        val xmlId = ai.metaData?.getInt("android.app.shortcuts") ?: 0
        if (xmlId == 0) return@runCatching
        val res = pm.getResourcesForApplication(ai.applicationInfo)
        val parser = res.getXml(xmlId)
        var cur: Raw? = null
        var inIntent = false
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "shortcut" -> cur = Raw(parser.getAttributeValue(NS, "shortcutId").orEmpty(),
                        parser.str(res, "shortcutShortLabel"), parser.getAttributeResourceValue(NS, "icon", 0),
                        parser.getAttributeBooleanValue(NS, "enabled", true))
                    // mehrere <intent> = Rueckstapel; das letzte ist das eigentliche Ziel
                    "intent" -> cur?.let { c ->
                        inIntent = true
                        c.extras.clear()
                        c.action = parser.getAttributeValue(NS, "action") ?: Intent.ACTION_VIEW
                        c.data = parser.getAttributeValue(NS, "data").orEmpty()
                        val tp = parser.getAttributeValue(NS, "targetPackage")
                        val tc = parser.getAttributeValue(NS, "targetClass")
                        c.target = if (tp != null && tc != null) ComponentName(tp, tc) else null
                    }
                    "extra" -> if (inIntent) cur?.let { c ->
                        val n = parser.getAttributeValue(NS, "name"); val v = parser.getAttributeValue(NS, "value")
                        if (n != null && v != null) c.extras[n] = v
                    }
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "intent" -> inIntent = false
                    "shortcut" -> {
                        val c = cur; cur = null
                        val t = c?.target
                        if (c != null && t != null && c.enabled && c.id.isNotEmpty() && c.label.isNotBlank() && launchable(pm, t)) {
                            mine += Entry("s:${app.pkg}/${c.id}", Kind.SHORTCUT, c.label, sub = app.name, pkg = app.pkg,
                                cls = t.flattenToString(), action = c.action, data = c.data,
                                extras = encodeMap(c.extras), iconRes = c.icon)
                        }
                    }
                }
            }
        }
        parser.close()
        synchronized(cache) { cache[ck] = mine }
        } finally { out += mine }
    }
    // ein abgebrochener Rebuild kann parallel zum neuen noch laufen: jeder Zugriff unter demselben Lock
    synchronized(cache) { cache.keys.retainAll(used) }
    return out
}

private fun launchable(pm: PackageManager, c: ComponentName) = runCatching {
    pm.getActivityInfo(c, 0).let { it.exported && it.permission == null && it.enabled }
}.getOrDefault(false)

fun shortcutIntent(e: Entry): Intent = Intent(e.action.ifEmpty { Intent.ACTION_VIEW }).apply {
    ComponentName.unflattenFromString(e.cls)?.let { component = it }
    if (e.data.isNotEmpty()) data = Uri.parse(e.data)
    decodeMap(e.extras).forEach { (k, v) -> putExtra(k, v) }
    // wie beim Launcher: eigene Aufgabe, frisch gestartet
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
}
