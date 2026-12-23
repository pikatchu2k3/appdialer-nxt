package de.minipc.appdialer.nxt

import android.Manifest
import androidx.compose.runtime.Immutable
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone as P
import android.provider.Settings as SysSettings
import android.util.LruCache
import android.widget.Toast
import androidx.core.graphics.drawable.toBitmap
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

val Context.dataStore: DataStore<Preferences> by preferencesDataStore("nxt")

enum class ThemeMode { SYSTEM, HELL, DUNKEL, AMOLED }

/** Alles Persistente der App (DataStore "nxt"). Die Collections werden nirgends in-place veraendert (nur kopiert). */
@Immutable
data class Settings(
    val t9: Boolean = true,
    val qwertz: Boolean = false,                  // Buchstabenfeld: QWERTZ statt QWERTY
    val theme: ThemeMode = ThemeMode.DUNKEL,      // dunkel als Standard (Nutzerwunsch)
    val dynamicColor: Boolean = true,
    val iconPack: String = "",                    // "" = System-Icons
    val searchApps: Boolean = true,
    val searchContacts: Boolean = false,          // erst nach Zustimmung
    val haptics: Boolean = true,
    val sort: Sort = Sort.HAEUFIG,
    val startView: StartView = StartView.ZULETZT,   // v0.2: zuletzt gestartete Apps als Standard
    val fullscreen: Boolean = false,              // v0.2: Standard ist das kompakte Overlay
    val dim: Boolean = true,                      // Hintergrund hinter dem Overlay abdunkeln
    val typedFirst: Boolean = true,               // v0.10: oft per Eingabe gestartete Apps zuerst
    val hideFromRecents: Boolean = false,         // v0.9: nicht in der App-Uebersicht (Verlauf) anzeigen
    val anchor: Anchor = Anchor.UNTEN,            // v0.3: Position der Karte
    val pos: Float = 1f,                          // zuletzt gezogener Anteil (0 = oben, 1 = unten)
    val width: Float = 0.95f,                     // Breiten-Anteil 0.85 / 0.95 / 1.0
    val rows: Int = 1,                            // sichtbare Zeilen im Inhaltsbereich (v0.6: 1 = kompakt)
    val keyScale: Float = 1f,                     // Tastengroesse 0.85 / 1.0 / 1.15
    val keyDesign: String = "system",             // Tastenfeld-Vorlage (KEY_DESIGNS)
    val accent: Long = 0,                         // eigene Akzentfarbe, 0 = keine
    val tiles: Boolean = true,                    // v0.4: Treffer als Kacheln seitlich (false = Liste untereinander)
    val openLocked: Boolean = true,               // v0.13: eingefrorene "Nur bei Bedarf"-Apps ueber App Ops Shizuku oeffnen
    val showDisabled: Boolean = true,             // deaktivierte Apps (pm disable-user) in der Suche zeigen
    // ---- v0.13: Themen, Popups, Effekte, Transparenz ----
    val palette: String = "STANDARD",             // Farbthema der App (ui.theme.Palette), STANDARD = Material You
    val keyPopup: Boolean = false,                // vergroesserte Taste ueber dem Finger
    val colorfulPopup: Boolean = false,           // Popups in wechselnden, leuchtenden Farben
    val popupTransparency: Int = 0,               // Prozent 0..MAX_POPUP_TRANSPARENCY, 0 = deckend
    val iconPop: IconPop = IconPop.AUS,           // vergroessertes App-Symbol ueber der Kachel beim Antippen
    val pressEffect: PressEffect = PressEffect.KEINE,   // Teilcheneffekt beim Antippen (Tasten und Symbole)
    val cardTransparency: Int = 0,                // Prozent 0..MAX_CARD_TRANSPARENCY, Overlay-Karte durchscheinend
    // ---- v0.14 ----
    val blur: Int = 0,                            // Unschaerfe hinter dem Fenster in Prozent (0 = aus, Android 12+)
    val gestures: List<Gesture> = emptyList(),    // Wischgesten auf dem Tastenfeld
    val quick: Map<String, String> = emptyMap(),  // Schnellzugriff: quickKey -> Eintragsschluessel
    val searchShortcuts: Boolean = false,         // App-Shortcuts durchsuchen (nur die freigegebenen)
    val shortcutsOn: Set<String> = emptySet(),    // einzeln freigegebene App-Shortcuts
    val tileSize: TileSize = TileSize.NORMAL,
    val iconShape: IconShape = IconShape.ORIGINAL,
    val notifDots: Boolean = false,               // Benachrichtigungspunkte (braucht Benachrichtigungszugriff)
    val widgetTransparent: Boolean = false,
    val widgetSearchBar: Boolean = true,
    val frameDesign: Boolean = true,              // v0.15: Kartenrahmen in den Farben der Tastenfeld-Vorlage
    val usage: Map<String, Usage> = emptyMap(),
    val learned: Learned = emptyMap(),            // Eingabe -> danach gestartete Eintraege (typedFirst)
    val hidden: Set<String> = emptySet(),
    val favorites: Set<String> = emptySet(),
    val iconOverrides: Map<String, String> = emptyMap(),  // Eintrag -> Pack ("" = System-Icon)
) {
    fun packFor(key: String) = iconOverrides[key] ?: iconPack

    private fun sources(idx: List<Entry>) =
        idx.filter {
            (it.kind == Kind.APP && searchApps) || (it.kind == Kind.CONTACT && searchContacts) ||
                (it.kind == Kind.SHORTCUT && searchShortcuts && it.key in shortcutsOn)
        }

    /** Treffer und Startansicht - fuer Kacheln und Liste dieselben Eintraege in derselben Reihenfolge. */
    fun find(idx: List<Entry>, q: String, checkCancel: () -> Unit = {}) =
        search(sources(idx), q, t9, usage, hidden, favorites, sort, typedFirst = typedFirst, learned = learned, checkCancel = checkCancel)
    fun start(idx: List<Entry>) = home(sources(idx), usage, hidden, favorites, startView)
}

object K {
    val t9 = booleanPreferencesKey("t9")
    val qwertz = booleanPreferencesKey("qwertz")
    val theme = stringPreferencesKey("theme")
    val dynamic = booleanPreferencesKey("dynamic")
    val iconPack = stringPreferencesKey("icon_pack")
    val apps = booleanPreferencesKey("src_apps")
    val contacts = booleanPreferencesKey("src_contacts")
    val haptics = booleanPreferencesKey("haptics")
    val sort = stringPreferencesKey("sort")
    val startView = stringPreferencesKey("start_view")
    val fullscreen = booleanPreferencesKey("fullscreen")
    val dim = booleanPreferencesKey("dim")
    val hideFromRecents = booleanPreferencesKey("hide_from_recents")
    val typedFirst = booleanPreferencesKey("typed_first")
    val anchor = stringPreferencesKey("anchor")
    val pos = floatPreferencesKey("pos_y")
    val width = floatPreferencesKey("width")
    val rows = intPreferencesKey("rows")
    val keyScale = floatPreferencesKey("key_scale")
    val keyDesign = stringPreferencesKey("key_design")
    val accent = longPreferencesKey("accent")
    val tiles = booleanPreferencesKey("tiles")
    val openLocked = booleanPreferencesKey("open_locked")
    val showDisabled = booleanPreferencesKey("show_disabled")
    val palette = stringPreferencesKey("palette")
    val keyPopup = booleanPreferencesKey("key_popup")
    val colorfulPopup = booleanPreferencesKey("colorful_popup")
    val popupTransparency = intPreferencesKey("popup_transparency")
    val iconPop = stringPreferencesKey("icon_pop")
    val pressEffect = stringPreferencesKey("press_effect")
    val cardTransparency = intPreferencesKey("card_transparency")
    val blur = intPreferencesKey("blur")
    val gestures = stringPreferencesKey("gestures")
    val quick = stringPreferencesKey("quick")
    val searchShortcuts = booleanPreferencesKey("src_shortcuts")
    val shortcutsOn = stringSetPreferencesKey("shortcuts_on")
    val tileSize = stringPreferencesKey("tile_size")
    val iconShape = stringPreferencesKey("icon_shape")
    val notifDots = booleanPreferencesKey("notif_dots")
    val widgetTransparent = booleanPreferencesKey("widget_transparent")
    val widgetSearchBar = booleanPreferencesKey("widget_search_bar")
    val frameDesign = booleanPreferencesKey("frame_design")
    val usage = stringPreferencesKey("usage")
    val learned = stringPreferencesKey("learned")
    val hidden = stringSetPreferencesKey("hidden")
    val favorites = stringSetPreferencesKey("favorites")
    val overrides = stringPreferencesKey("icon_overrides")
}

/** Alle Einstellungs-Schluessel (K) mit Typ (b/i/l/f/s/ss) - die Whitelist fuer Sicherung und Wiederherstellung. */
val KEY_TYPES: Map<String, String> = mapOf(
    "t9" to "b",
    "qwertz" to "b",
    "theme" to "s",
    "dynamic" to "b",
    "icon_pack" to "s",
    "src_apps" to "b",
    "src_contacts" to "b",
    "haptics" to "b",
    "sort" to "s",
    "start_view" to "s",
    "fullscreen" to "b",
    "dim" to "b",
    "hide_from_recents" to "b",
    "typed_first" to "b",
    "anchor" to "s",
    "pos_y" to "f",
    "width" to "f",
    "rows" to "i",
    "key_scale" to "f",
    "key_design" to "s",
    "accent" to "l",
    "tiles" to "b",
    "open_locked" to "b",
    "show_disabled" to "b",
    "palette" to "s",
    "key_popup" to "b",
    "colorful_popup" to "b",
    "popup_transparency" to "i",
    "icon_pop" to "s",
    "press_effect" to "s",
    "card_transparency" to "i",
    "blur" to "i",
    "gestures" to "s",
    "quick" to "s",
    "src_shortcuts" to "b",
    "shortcuts_on" to "ss",
    "tile_size" to "s",
    "icon_shape" to "s",
    "notif_dots" to "b",
    "widget_transparent" to "b",
    "widget_search_bar" to "b",
    "frame_design" to "b",
    "usage" to "s",
    "learned" to "s",
    "hidden" to "ss",
    "favorites" to "ss",
    "icon_overrides" to "s",
)

/** Nicht Teil der Sicherung: Zwischenspeicher-Metadaten der App-Liste ("v2|<Sprache>|<Boot>:<Sequenz>"). */
val APPS_CACHE_META = stringPreferencesKey("apps.cache.meta")

fun Preferences.toSettings() = Settings(
    t9 = this[K.t9] ?: true,
    qwertz = this[K.qwertz] ?: false,
    theme = runCatching { ThemeMode.valueOf(this[K.theme]!!) }.getOrDefault(ThemeMode.DUNKEL),
    dynamicColor = this[K.dynamic] ?: true,
    iconPack = this[K.iconPack] ?: "",
    searchApps = this[K.apps] ?: true,
    searchContacts = this[K.contacts] ?: false,
    haptics = this[K.haptics] ?: true,
    sort = runCatching { Sort.valueOf(this[K.sort]!!) }.getOrDefault(Sort.HAEUFIG),
    startView = runCatching { StartView.valueOf(this[K.startView]!!) }.getOrDefault(StartView.ZULETZT),
    fullscreen = this[K.fullscreen] ?: false,
    dim = this[K.dim] ?: true,
    typedFirst = this[K.typedFirst] ?: true,
    hideFromRecents = this[K.hideFromRecents] ?: false,
    anchor = runCatching { Anchor.valueOf(this[K.anchor]!!) }.getOrDefault(Anchor.UNTEN),
    pos = this[K.pos] ?: 1f,
    width = clampWidth(this[K.width] ?: 0.95f),
    rows = (this[K.rows] ?: 1).coerceIn(1, 10),
    keyScale = (this[K.keyScale] ?: 1f).coerceIn(0.85f, 1.15f),
    keyDesign = designFor(this[K.keyDesign]).id,
    accent = this[K.accent] ?: 0,
    tiles = this[K.tiles] ?: true,
    openLocked = this[K.openLocked] ?: true,
    showDisabled = this[K.showDisabled] ?: true,
    palette = this[K.palette] ?: "STANDARD",
    keyPopup = this[K.keyPopup] ?: false,
    colorfulPopup = this[K.colorfulPopup] ?: false,
    popupTransparency = (this[K.popupTransparency] ?: 0).coerceIn(0, MAX_POPUP_TRANSPARENCY),
    iconPop = runCatching { IconPop.valueOf(this[K.iconPop]!!) }.getOrDefault(IconPop.AUS),
    pressEffect = runCatching { PressEffect.valueOf(this[K.pressEffect]!!) }.getOrDefault(PressEffect.KEINE),
    cardTransparency = (this[K.cardTransparency] ?: 0).coerceIn(0, MAX_CARD_TRANSPARENCY),
    blur = (this[K.blur] ?: 0).coerceIn(0, 100),
    gestures = decodeGestures(this[K.gestures]),
    quick = decodeMap(this[K.quick]),
    searchShortcuts = this[K.searchShortcuts] ?: false,
    shortcutsOn = this[K.shortcutsOn] ?: emptySet(),
    tileSize = runCatching { TileSize.valueOf(this[K.tileSize]!!) }.getOrDefault(TileSize.NORMAL),
    iconShape = runCatching { IconShape.valueOf(this[K.iconShape]!!) }.getOrDefault(IconShape.ORIGINAL),
    notifDots = this[K.notifDots] ?: false,
    widgetTransparent = this[K.widgetTransparent] ?: false,
    widgetSearchBar = this[K.widgetSearchBar] ?: true,
    frameDesign = this[K.frameDesign] ?: true,
    usage = decodeUsage(this[K.usage]),
    learned = decodeLearned(this[K.learned]),
    hidden = this[K.hidden] ?: emptySet(),
    favorites = this[K.favorites] ?: emptySet(),
    iconOverrides = decodeMap(this[K.overrides]),
)

suspend fun Context.editPrefs(block: (MutablePreferences) -> Unit) {
    dataStore.edit { block(it) }
}

fun MutablePreferences.toggle(key: Preferences.Key<Set<String>>, value: String) {
    val s = this[key] ?: emptySet()
    this[key] = if (value in s) s - value else s + value
}

// ---------- Index ----------

fun hasContactsPermission(ctx: Context) =
    ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

/** Startbare Launcher-Aktivitaeten (sichtbar ueber <queries> im Manifest). */
/**
 * Gehoert eine Launcher-Aktivitaet einer DEAKTIVIERTEN App in die Liste? Nur, wenn allein die App
 * abgeschaltet ist - eine vom Entwickler/Nutzer einzeln abgeschaltete Aktivitaet (z. B. ein
 * ausgeblendetes Zweit-Icon) bleibt draussen.
 * [componentSetting]: PackageManager.COMPONENT_ENABLED_STATE_* (0 Standard, 1 an, sonst aus).
 */
fun showsAsDisabled(appEnabled: Boolean, componentSetting: Int, manifestEnabled: Boolean): Boolean =
    !appEnabled && when (componentSetting) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> manifestEnabled
        else -> false
    }

/**
 * @param withDisabled auch deaktivierte Apps (pm disable-user, z. B. "Nur bei Bedarf" mit Sperrart
 *   "Deaktivieren") auffuehren; sie starten nur ueber App Ops Shizuku.
 */
fun loadApps(ctx: Context, known: Map<String, Entry> = emptyMap(), withDisabled: Boolean = false): List<Entry> {
    val pm = ctx.packageManager
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    // Nur Apps, die nach dieser App dazukamen, gelten als "neu" (sonst stuenden alle Vorinstallierten vorn)
    val since = runCatching { pm.getPackageInfo(ctx.packageName, 0).firstInstallTime }.getOrDefault(Long.MAX_VALUE)
    fun entry(ri: android.content.pm.ResolveInfo, disabled: Boolean): Entry {
        val a = ri.activityInfo
        // Bekannte Apps (Zwischenspeicher): Name und Installationszeit unveraendert, spart das langsame Laden
        known["a:${a.packageName}/${a.name}"]?.let { return if (it.disabled == disabled) it else it.copy(disabled = disabled) }
        val t = runCatching { pm.getPackageInfo(a.packageName, 0).firstInstallTime }.getOrDefault(0L)
        return Entry("a:${a.packageName}/${a.name}", Kind.APP, ri.loadLabel(pm).toString(),
            sub = a.packageName, pkg = a.packageName, cls = a.name, installed = if (t > since) t else 0, disabled = disabled)
    }
    val enabled = pm.queryIntentActivities(launcher, 0)
        .filter { it.activityInfo.packageName != ctx.packageName }
        .map { entry(it, disabled = false) }
    if (!withDisabled) return enabled
    // Zweite Abfrage inkl. Abgeschaltetem; davon nur Aktivitaeten, deren APP deaktiviert ist
    val seen = enabled.mapTo(HashSet()) { it.key }
    val off = runCatching {
        pm.queryIntentActivities(launcher, PackageManager.MATCH_DISABLED_COMPONENTS).filter { ri ->
            val a = ri.activityInfo
            a.packageName != ctx.packageName && "a:${a.packageName}/${a.name}" !in seen &&
                showsAsDisabled(a.applicationInfo.enabled,
                    runCatching { pm.getComponentEnabledSetting(ComponentName(a.packageName, a.name)) }
                        .getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT),
                    a.enabled)
        }.map { entry(it, disabled = true) }
    }.getOrDefault(emptyList())
    return enabled + off
}

private fun appCache(ctx: Context) = java.io.File(ctx.filesDir, "apps.cache")

/** Metadaten des Zwischenspeichers: Sprache (Labels) und Paket-Stand (Boot-Zaehler + Sequenznummer des PackageManagers). */
class CacheMeta(val locale: String, val boot: Int, val seq: Int) {
    fun encode() = "v2|$locale|$boot:$seq"
}

/** null bei fehlender oder fremder Fassung: der Zwischenspeicher wird dann verworfen (nur Neuladen, kein Datenverlust). */
fun parseCacheMeta(s: String?): CacheMeta? {
    val p = s?.split('|') ?: return null
    if (p.size != 3 || p[0] != "v2") return null
    val t = p[2].split(':')
    val boot = t.getOrNull(0)?.toIntOrNull() ?: return null
    val seq = t.getOrNull(1)?.toIntOrNull() ?: return null
    return CacheMeta(p[1], boot, seq)
}

fun localeTag(ctx: Context) = ctx.resources.configuration.locales[0].toLanguageTag()
private fun bootCount(ctx: Context) = SysSettings.Global.getInt(ctx.contentResolver, SysSettings.Global.BOOT_COUNT, -1)

/** Stand der Pakete seit dem Zwischenspeicher. [changed] null = unbekannt (alles pruefen), leer = nichts geaendert. */
class PkgState(val changed: Set<String>?, val boot: Int, val seq: Int)

/**
 * getChangedPackages (API 26) als Fingerabdruck; die Sequenznummer gilt nur bis zum naechsten Neustart, darum
 * zaehlt der Boot-Zaehler mit. Die Sequenz wird VOR dem Lesen der Apps geholt, damit nichts dazwischen verloren geht.
 */
fun packageState(ctx: Context, stored: CacheMeta?): PkgState {
    val pm = ctx.packageManager
    val boot = bootCount(ctx)
    if (stored != null && boot >= 0 && stored.boot == boot) {
        val cp = runCatching { pm.getChangedPackages(stored.seq) }
        if (cp.isSuccess) return PkgState(cp.getOrNull()?.packageNames?.toSet() ?: emptySet(), boot, cp.getOrNull()?.sequenceNumber ?: stored.seq)
    }
    return PkgState(null, boot, runCatching { pm.getChangedPackages(0)?.sequenceNumber }.getOrNull() ?: 0)
}

/** App-Liste der letzten Sitzung: steht sofort bereit, waehrend loadApps (Labels laden) noch laeuft. Nur mit passender Meta. */
suspend fun loadCachedApps(ctx: Context): List<Entry> = runCatching {
    val meta = parseCacheMeta(ctx.dataStore.data.first()[APPS_CACHE_META])
    if (meta == null || meta.locale != localeTag(ctx)) return@runCatching emptyList()
    appCache(ctx).readLines().mapNotNull { line ->
        val p = line.split('\t')
        if (p.size != 5) null
        else Entry("a:${p[1]}/${p[2]}", Kind.APP, p[0], sub = p[1], pkg = p[1], cls = p[2], installed = p[4].toLongOrNull() ?: 0,
            disabled = p[3] == "d")
    }
}.getOrDefault(emptyList())

suspend fun saveCachedApps(ctx: Context, apps: List<Entry>, st: PkgState) {
    runCatching {
        appCache(ctx).writeText(apps.joinToString("\n") { "${it.name.replace('\t', ' ').replace('\n', ' ')}\t${it.pkg}\t${it.cls}\t${if (it.disabled) "d" else ""}\t${it.installed}" })
        ctx.editPrefs { it[APPS_CACHE_META] = CacheMeta(localeTag(ctx), st.boot, st.seq).encode() }
    }
}

/** Kontakte mit Telefonnummer; ohne Berechtigung leer (kein Absturz, kein Nachfragen). */
fun loadContacts(ctx: Context): List<Entry> {
    if (!hasContactsPermission(ctx)) return emptyList()
    val out = LinkedHashMap<String, Entry>()
    runCatching {
        ctx.contentResolver.query(P.CONTENT_URI,
            arrayOf(P.CONTACT_ID, P.DISPLAY_NAME_PRIMARY, P.NUMBER, P.PHOTO_THUMBNAIL_URI), null, null, null)
            ?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val name = c.getString(1) ?: continue
                    val number = c.getString(2) ?: continue
                    val digits = number.filter { it.isDigit() || it == '+' }
                    val key = "c:$id:$digits"
                    out.getOrPut(key) { Entry(key, Kind.CONTACT, name, sub = number, number = number, contactId = id, photo = c.getString(3)) }
                }
            }
    }
    return out.values.toList()
}

// ---------- Icons (off-thread, gecacht) ----------

/** Nach Bytes begrenzt (nicht nach Anzahl): 144-px-Symbole brauchen ~81 KB, Kontaktfotos koennen weit mehr sein. */
private val iconCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

fun clearIconCache() = iconCache.evictAll()

/** Nur die Symbole dieser Pakete verwerfen (App-Update), alle Packs und Pixelgroessen. */
fun clearIconCacheFor(pkgs: Set<String>) {
    for (k in iconCache.snapshot().keys) if (iconKeyPkg(k) in pkgs) iconCache.remove(k)
}

/** Paket einer App aus einem [iconKey] ("pack|a:pkg/cls|px"), sonst null. Pack und px enthalten kein '|'. */
fun iconKeyPkg(k: String): String? =
    k.substringAfter('|').substringBeforeLast('|').takeIf { it.startsWith("a:") }?.substring(2)?.substringBefore('/')

const val ICON_PX = 144

/** Gleiches Symbol in anderer Pixelgroesse (Widget 96, Kacheln 144) ist ein eigener Eintrag. */
fun iconKey(pack: String, key: String, px: Int) = "$pack|$key|$px"

fun cachedIcon(e: Entry, pack: String, px: Int = ICON_PX): Bitmap? = iconCache.get(iconKey(pack, e.key, px))

/** Blockierend, im IO-Thread aufrufen. App: Pack -> System-Icon; Kontakt: Foto oder null. */
/** Symbol der Aktivitaet; bei deaktivierten Apps liefert die normale Abfrage nichts, dann mit Abgeschaltetem bzw. das App-Symbol. */
private fun activityIcon(pm: PackageManager, e: Entry): android.graphics.drawable.Drawable {
    val cn = ComponentName(e.pkg, e.cls)
    return runCatching { pm.getActivityIcon(cn) }
        .recoverCatching { pm.getActivityInfo(cn, PackageManager.MATCH_DISABLED_COMPONENTS).loadIcon(pm) }
        .getOrElse { pm.getApplicationIcon(e.pkg) }
}

fun loadIcon(ctx: Context, e: Entry, pack: String, px: Int = ICON_PX): Bitmap? {
    val ck = iconKey(pack, e.key, px)
    iconCache.get(ck)?.let { return it }
    val bmp = runCatching {
        when (e.kind) {
            Kind.APP -> {
                val d = (if (pack.isNotEmpty()) IconPacks.drawable(ctx, pack, e.pkg, e.cls) else null)
                    ?: activityIcon(ctx.packageManager, e)
                d.toBitmap(px, px)
            }
            Kind.CONTACT -> e.photo?.let { uri ->
                ctx.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it) }
            }
            Kind.CALL -> null
            // Shortcut: eigenes Symbol aus der App, sonst das App-Symbol
            Kind.SHORTCUT -> {
                val pm = ctx.packageManager
                val d = (if (e.iconRes != 0) runCatching { pm.getResourcesForApplication(e.pkg).getDrawable(e.iconRes, null) }.getOrNull() else null)
                    ?: pm.getApplicationIcon(e.pkg)
                d.toBitmap(px, px)
            }
        }
    }.getOrNull()
    if (bmp != null) iconCache.put(ck, bmp)
    return bmp
}

// ---------- Aktionen ----------

fun launchIntent(e: Entry): Intent = when (e.kind) {
    Kind.APP -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        .setComponent(ComponentName(e.pkg, e.cls))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    Kind.SHORTCUT -> shortcutIntent(e)
    // ACTION_DIAL statt CALL_PHONE: keine Anruf-Berechtigung noetig
    else -> Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", e.number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

// ---------- Gesperrte Apps (App Ops Shizuku, "Nur bei Bedarf") ----------

const val APPOPS_PKG = "de.minipc.appopsshizuku"
const val APPOPS_ACTION_OPEN = "de.minipc.appopsshizuku.action.OPEN_ON_DEMAND"
const val REQ_APPOPS = 4711

/** Nur gesperrte (eingefrorene oder deaktivierte) Apps gehen den Umweg; alles andere startet wie bisher direkt. */
fun viaAppOps(kind: Kind, suspended: Boolean, enabled: Boolean, appOpsInstalled: Boolean) =
    kind == Kind.APP && enabled && suspended && appOpsInstalled

/** Deaktivierte Apps nur zeigen, wenn sie sich auch oeffnen lassen (Schalter an + App Ops Shizuku da). */
fun listDisabled(s: Settings, appOpsInstalled: Boolean) = s.showDisabled && s.openLocked && appOpsInstalled

/** Eingefroren ODER deaktiviert: in beiden Faellen startet Android die App nicht direkt. */
fun isLocked(ctx: Context, pkg: String): Boolean = runCatching {
    val ai = ctx.packageManager.getApplicationInfo(pkg, 0)
    !ai.enabled || ai.flags and ApplicationInfo.FLAG_SUSPENDED != 0
}.getOrDefault(false)

/** Gleiche (nicht leere) Menge an Signaturzertifikaten? Vergleich nach Inhalt, Reihenfolge egal. */
fun sameSigners(a: List<ByteArray>, b: List<ByteArray>): Boolean =
    a.isNotEmpty() && a.map { it.toList() }.toSet() == b.map { it.toList() }.toSet()

@Suppress("DEPRECATION")
private fun signers(pm: PackageManager, pkg: String): List<ByteArray> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
        pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners.orEmpty().map { it.toByteArray() }
    else pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures.orEmpty().map { it.toByteArray() }

/** Zertifikat (SHA-256) der App-Ops-Shizuku-Releases ab 1.24.5 (dort README "Signatur"); vorher Debug-Zertifikat wie diese App. */
const val APPOPS_CERT_SHA256 = "f44a2fd8d67be3fe53f87e767e0421c2eb64b84594bcfa1825c90d5ef30f25d5"

/** Echtes App Ops Shizuku: gleicher Signierer wie diese App ODER genau dessen Release-Zertifikat. */
fun trustedAppOps(own: List<ByteArray>, appOps: List<ByteArray>): Boolean =
    sameSigners(own, appOps) || appOps.size == 1 &&
        java.security.MessageDigest.getInstance("SHA-256").digest(appOps[0]).joinToString("") { "%02x".format(it) } == APPOPS_CERT_SHA256

/** App Ops Shizuku zaehlt nur mit bekanntem Zertifikat (kein Fremdpaket gleichen Namens). */
fun appOpsInstalled(ctx: Context): Boolean = runCatching {
    trustedAppOps(signers(ctx.packageManager, ctx.packageName), signers(ctx.packageManager, APPOPS_PKG))
}.getOrDefault(false)

fun appOpsOpenIntent(pkg: String): Intent =
    Intent(APPOPS_ACTION_OPEN).setPackage(APPOPS_PKG).putExtra("pkg", pkg)

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Eingefrorene App ueber App Ops Shizuku freigeben und starten. Bewusst per startActivityForResult und
 * ohne NEW_TASK: nur so meldet Android App Ops Shizuku, wer anfragt (sonst lehnt es ab).
 * Klappt das nicht, normaler Start (dann kommt eben der Systemdialog).
 */
@Suppress("DEPRECATION")
fun Context.startViaAppOps(e: Entry): Boolean {
    val act = findActivity() ?: return startSafely(launchIntent(e))
    return runCatching { act.startActivityForResult(appOpsOpenIntent(e.pkg), REQ_APPOPS); true }
        .getOrElse { startSafely(launchIntent(e)) }
}

fun Context.startSafely(i: Intent): Boolean = try {
    startActivity(i); true
} catch (ex: Exception) {
    Toast.makeText(this, getString(R.string.toast_cannot_open), Toast.LENGTH_SHORT).show(); false
}

fun Context.openInfo(e: Entry) = startSafely(
    if (e.kind != Kind.CONTACT) Intent(SysSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", e.pkg, null))
    else Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, e.contactId))
)

/** Nur normale, installierte Apps ausser dieser selbst: Systemapps lassen sich nicht (komplett) entfernen. */
fun Context.canUninstall(e: Entry): Boolean {
    if (e.kind != Kind.APP || e.pkg.isBlank() || e.pkg == packageName) return false
    val ai = try { packageManager.getApplicationInfo(e.pkg, 0) } catch (ex: PackageManager.NameNotFoundException) { return false }
    return ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
}

/** Oeffnet den System-Dialog zum Deinstallieren; bestaetigt wird immer dort, nie in dieser App. */
fun Context.uninstallApp(e: Entry) = startSafely(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", e.pkg, null)))

/** Verknuepfung auf dem Startbildschirm (ShortcutManager, API 26+, braucht keine Berechtigung). */
fun Context.pinShortcut(e: Entry, icon: Bitmap?) {
    val sm = getSystemService(ShortcutManager::class.java)
    if (sm == null || !sm.isRequestPinShortcutSupported) {
        Toast.makeText(this, getString(R.string.toast_no_shortcuts), Toast.LENGTH_SHORT).show(); return
    }
    val b = ShortcutInfo.Builder(this, e.key).setShortLabel(e.name.ifBlank { e.number }).setIntent(launchIntent(e))
    if (icon != null) b.setIcon(Icon.createWithBitmap(icon))
    else b.setIcon(Icon.createWithResource(this, R.mipmap.ic_launcher))
    runCatching { sm.requestPinShortcut(b.build(), null) }
}

/** Extra an der dynamischen Verknuepfung: Icon-Pack, mit dem ihr Symbol gezeichnet wurde. */
private const val SHORTCUT_PACK = "pack"

/**
 * Dynamische Verknuepfungen = meistgenutzte Apps (IO-Thread). Neu gesetzt nur, wenn sich Auswahl, Name oder Icon-Pack
 * gegenueber dem System-Stand aendern; setDynamicShortcuts ersetzt alles, veraltete fallen damit weg.
 */
fun updateShortcuts(ctx: Context, index: List<Entry>, s: Settings) {
    val sm = ctx.getSystemService(ShortcutManager::class.java) ?: return
    val top = frequentEntries(index, s.usage, s.hidden, shortcutSlots(sm.maxShortcutCountPerActivity))
    fun label(e: Entry) = e.name.ifBlank { e.pkg }
    val current = sm.dynamicShortcuts.sortedBy { it.rank }.map { Triple(it.id, it.shortLabel?.toString(), it.extras?.getString(SHORTCUT_PACK)) }
    if (top.map { Triple(shortcutId(it), label(it), s.packFor(it.key)) } == current) return
    val list = top.mapIndexed { i, e ->
        val icon = loadIcon(ctx, e, s.packFor(e.key))
        ShortcutInfo.Builder(ctx, shortcutId(e)).setShortLabel(label(e)).setIntent(launchIntent(e)).setRank(i)
            .setExtras(PersistableBundle().apply { putString(SHORTCUT_PACK, s.packFor(e.key)) })
            .setIcon(if (icon != null) Icon.createWithBitmap(icon) else Icon.createWithResource(ctx, R.mipmap.ic_launcher))
            .build()
    }
    runCatching { sm.setDynamicShortcuts(list) }
}

/** Assistenten-Auswahl des Systems; aeltere/abweichende Systeme: Standard-Apps bzw. Einstellungen. */
fun Context.openAssistantSettings() {
    listOf(SysSettings.ACTION_VOICE_INPUT_SETTINGS, SysSettings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, SysSettings.ACTION_SETTINGS)
        .firstOrNull { runCatching { startActivity(Intent(it)) }.isSuccess }
}
