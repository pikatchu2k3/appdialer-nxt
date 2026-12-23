package de.minipc.appdialer.nxt

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.util.concurrent.ConcurrentHashMap
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource

data class IconPackInfo(val pkg: String, val label: String)

private val COMPONENT = Regex("""ComponentInfo\{([^/}]+)/([^}]+)\}""")

/**
 * Nimmt ein appfilter-`<item>` in [map] auf: Schluessel "paket/klasse" sowie "paket"
 * (Fallback, wenn die App ihre Start-Aktivitaet umbenannt hat). Erstes Vorkommen gewinnt.
 */
fun addAppfilterItem(map: MutableMap<String, String>, component: String?, drawable: String?) {
    if (component == null || drawable.isNullOrBlank()) return
    val m = COMPONENT.find(component) ?: return
    val pkg = m.groupValues[1].trim()
    val cls = m.groupValues[2].trim().let { if (it.startsWith(".")) pkg + it else it }
    map.putIfAbsent("$pkg/$cls", drawable.trim())
    map.putIfAbsent(pkg, drawable.trim())
}

/** appfilter.xml als Text (assets/ bzw. res/raw). Kaputtes XML -> leere Map, nie Exception. */
fun parseAppfilter(xml: String): Map<String, String> = try {
    val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(InputSource(StringReader(xml)))
    val items = doc.getElementsByTagName("item")
    val map = LinkedHashMap<String, String>()
    for (i in 0 until items.length) {
        val el = items.item(i) as org.w3c.dom.Element
        addAppfilterItem(map, el.getAttribute("component"), el.getAttribute("drawable"))
    }
    map
} catch (e: Exception) {
    emptyMap()
}

/** Anzahl echter Komponenten-Zuordnungen (ohne Paket-Fallbacks). */
fun Map<String, String>.componentCount() = keys.count { '/' in it }

/**
 * Icon-Pack-Erkennung wie etablierte Launcher (KISS IconPackXML/IconsHandler,
 * Lawnchair-Doku "icon packs"): Activities mit den ueblichen Theme-Intents
 * plus sichtbare Apps, die eine appfilter.xml mitbringen.
 */
object IconPacks {
    private val ACTIONS = listOf(
        "org.adw.launcher.THEMES", "org.adw.ActivityStarter.THEMES", "com.novalauncher.THEME",
        "com.gau.go.launcherex.theme", "com.fede.launcher.THEME_ICONPACK", "fr.neamar.kiss.THEMES",
        "com.teslacoilsw.launcher.THEME", "com.dlto.atom.launcher.THEME",
    )
    private val maps = ConcurrentHashMap<String, Map<String, String>>()
    @Volatile private var installedCache: List<IconPackInfo>? = null

    fun reset() { maps.clear(); installedCache = null }

    /** Blockierend (IO-Thread). */
    fun installed(ctx: Context): List<IconPackInfo> = installedCache ?: run {
        val pm = ctx.packageManager
        val intents = ACTIONS.map { Intent(it) } +
            Intent(Intent.ACTION_MAIN).addCategory("com.anddoes.launcher.THEME")
        val found = LinkedHashMap<String, String>()
        for (i in intents) runCatching {
            pm.queryIntentActivities(i, 0).forEach { ri ->
                found.getOrPut(ri.activityInfo.packageName) { ri.loadLabel(pm).toString() }
            }
        }
        // Zusaetzlich: startbare Apps mit appfilter (res/xml, res/raw oder assets)
        runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .forEach { ri ->
                    val p = ri.activityInfo.packageName
                    if (p !in found && p != ctx.packageName && hasAppfilter(ctx, p))
                        found[p] = ri.activityInfo.applicationInfo.loadLabel(pm).toString()
                }
        }
        found.map { IconPackInfo(it.key, it.value) }.sortedBy { it.label.lowercase() }.also { installedCache = it }
    }

    private fun hasAppfilter(ctx: Context, pack: String): Boolean = runCatching {
        val res = ctx.packageManager.getResourcesForApplication(pack)
        res.getIdentifier("appfilter", "xml", pack) != 0 || res.getIdentifier("appfilter", "raw", pack) != 0 ||
            res.assets.list("")?.contains("appfilter.xml") == true
    }.getOrDefault(false)

    /** appfilter des Packs, pro Paket gecacht. Reihenfolge: res/xml, res/raw, assets. */
    fun appfilter(ctx: Context, pack: String): Map<String, String> = maps.getOrPut(pack) {
        val map = LinkedHashMap<String, String>()
        try {
            val res = ctx.packageManager.getResourcesForApplication(pack)
            val xmlId = res.getIdentifier("appfilter", "xml", pack)
            val rawId = res.getIdentifier("appfilter", "raw", pack)
            when {
                xmlId != 0 -> res.getXml(xmlId).use { p ->
                    var ev = p.eventType
                    while (ev != XmlPullParser.END_DOCUMENT) {
                        if (ev == XmlPullParser.START_TAG && p.name == "item")
                            addAppfilterItem(map, p.getAttributeValue(null, "component"), p.getAttributeValue(null, "drawable"))
                        ev = p.next()
                    }
                }
                rawId != 0 -> map += parseAppfilter(res.openRawResource(rawId).bufferedReader().use { it.readText() })
                else -> map += parseAppfilter(res.assets.open("appfilter.xml").bufferedReader().use { it.readText() })
            }
        } catch (e: Exception) {
            // defektes oder fehlendes appfilter: Pack liefert dann nur ueber die Namenskonvention
        }
        map
    }

    /** Icon aus dem Pack oder null (dann System-Icon). Wirft nie. */
    fun drawable(ctx: Context, pack: String, pkg: String, cls: String): Drawable? = try {
        val res = ctx.packageManager.getResourcesForApplication(pack)
        val map = appfilter(ctx, pack)
        val names = listOfNotNull(
            map["$pkg/$cls"], map[pkg],
            "${pkg}_$cls".lowercase().replace('.', '_'), pkg.lowercase().replace('.', '_'),
        )
        names.firstNotNullOfOrNull { n ->
            runCatching {
                val id = res.getIdentifier(n, "drawable", pack)
                if (id != 0) res.getDrawable(id, null) else null
            }.getOrNull()
        }
    } catch (e: Exception) {
        null
    }
}
