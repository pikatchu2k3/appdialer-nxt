package de.minipc.appdialer.nxt

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.Manifest
import android.app.ActivityManager
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import android.database.ContentObserver
import android.provider.ContactsContract
import android.widget.Toast
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.datastore.preferences.core.MutablePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { MAIN, SETTINGS, HIDDEN, GESTURES, QUICK, SHORTCUTS, DESIGNS }

class MainVm(app: Application) : AndroidViewModel(app) {
    private val ctx: Context get() = getApplication()

    /** false bis die gespeicherten Einstellungen zum ersten Mal da sind: bis dahin wird nichts Inhaltliches gezeichnet. */
    val ready = MutableStateFlow(false)
    val settings = ctx.dataStore.data.map { it.toSettings() }.onEach { ready.value = true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    val query = MutableStateFlow("")
    val index = MutableStateFlow<List<Entry>>(emptyList())
    val packs = MutableStateFlow<List<IconPackInfo>?>(null)
    /** v0.14: alle gefundenen App-Shortcuts (Auswahlseite); null = noch nicht geladen. */
    val shortcuts = MutableStateFlow<List<Entry>?>(null)
    /** Nur eine Art von Treffern (Verknuepfung "Kontakte durchsuchen"); gilt bis zum naechsten Aufruf der App. */
    val only = MutableStateFlow<Kind?>(null)
    var screen by mutableStateOf(Screen.MAIN)
    /** v0.15: geoeffnete Kategorie der Einstellungen, null = Uebersicht. */
    var settingsPage by mutableStateOf<SettingsPage?>(null)

    /** Einstellungen von der Suche aus oeffnen: immer bei der Uebersicht (bzw. [page]) beginnen. */
    fun openSettings(page: SettingsPage? = null) {
        // aus der Vorschau (Zahnrad, Wischgeste, Langdruck) zurueck an die alte Stelle statt zur Uebersicht
        if (preview && page == null) { endPreview(); return }
        preview = false; previewScroll = null
        settingsPage = page; settingsQuery = ""; settingsTarget = null; settingsGlow = null; screen = Screen.SETTINGS
    }

    /**
     * v0.13.3: Vorschau aus den Einstellungen - die Suche mit den gerade geaenderten Einstellungen zeigen, ohne die
     * Einstellungen zu verlassen. Eine schwebende Taste fuehrt an dieselbe Stelle (Kategorie, Scrollposition) zurueck.
     */
    var preview by mutableStateOf(false)
    /** Scrollposition (erstes sichtbares Element, Versatz) der Einstellungsseite beim Wechsel in die Vorschau. */
    var previewScroll: Pair<Int, Int>? = null
    /** Seite, von der aus die Vorschau geoeffnet wurde (Einstellungen oder Themen-Galerie). */
    private var previewFrom = Screen.SETTINGS

    /** v0.15: Filter der Themen-Galerie: null = alle, true = nur helle, false = nur dunkle. */
    var designFilter by mutableStateOf<Boolean?>(null)

    fun startPreview(firstItem: Int, offset: Int) {
        previewScroll = firstItem to offset
        settingsGlow = null
        previewFrom = screen
        preview = true
        screen = Screen.MAIN
    }

    /** Aus der Vorschau zurueck: Kategorie, Suchtext und Scrollposition bleiben erhalten. */
    fun endPreview() {
        preview = false
        clear()
        screen = previewFrom
    }

    /** v0.15: Suchtext im Suchfeld der Einstellungs-Uebersicht. */
    var settingsQuery by mutableStateOf("")

    /** v0.15: Ziel eines Suchtreffers (Schluessel = Ressourcenname des Titels): erst hinscrollen ... */
    var settingsTarget by mutableStateOf<String?>(null)
    /** ... dann aufleuchten lassen. */
    var settingsGlow by mutableStateOf<String?>(null)

    /** Zurueck in den Einstellungen: Kategorie -> Uebersicht -> Suche. */
    fun settingsBack() {
        when {
            settingsPage != null -> settingsPage = null
            settingsQuery.isNotEmpty() -> settingsQuery = ""   // erst die Suche leeren, dann raus
            else -> screen = Screen.MAIN
        }
    }

    /**
     * Steigt bei jedem (Wieder-)Eintritt in die App. Die Kachelreihen haengen daran: beim Oeffnen muss der
     * zuletzt genutzte Eintrag links sichtbar sein, nicht die vom letzten Mal stehengebliebene Wischposition.
     */
    var session by mutableStateOf(0)

    // Suche komplett ausserhalb des Main-Threads
    private val visible = combine(index, only) { idx, k -> if (k == null) idx else idx.filter { it.kind == k } }

    // mapLatest: ein neuer Tastendruck bricht die laufende Suche ab (ensureActive in der Schleife)
    @OptIn(ExperimentalCoroutinesApi::class)
    val results = combine(query, visible, settings) { q, idx, s -> Triple(q, idx, s) }
        .mapLatest { (q, idx, s) -> val cc = currentCoroutineContext(); s.find(idx, q) { cc.ensureActive() } }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val home = combine(visible, settings) { idx, s -> s.start(idx) }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Zwischenspeicher der letzten Sitzung: Startansicht sofort fuellen. rebuild() wartet darauf (nie leeres known). */
    private val cacheLoad = viewModelScope.launch(Dispatchers.IO) {
        val cached = loadCachedApps(ctx)
        if (index.value.isEmpty()) index.value = cached
    }

    // Nur diese Klassen von Aenderungen laufen ueber rebuild(); Kontakte melden sich per ContentObserver, solange die Suche an ist
    @Volatile private var contactsDirty = true
    private var contacts: List<Entry> = emptyList()
    // geladen (auch mit null Kontakten) - nicht contacts.isEmpty(), sonst fragt ein Geraet ohne Kontakte bei jedem Start neu
    private var contactsLoaded = false
    private val shortcutCache = HashMap<String, List<Entry>>()
    private var lastShortcutUsage: Map<String, Usage>? = null

    init {
        viewModelScope.launch {
            settings.map { it.searchContacts && hasContactsPermission(ctx) }.distinctUntilChanged().collectLatest { on ->
                if (!on) return@collectLatest
                val obs = object : ContentObserver(null) { override fun onChange(selfChange: Boolean) { contactsDirty = true } }
                contactsDirty = true
                ctx.contentResolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, obs)
                try { awaitCancellation() } finally { ctx.contentResolver.unregisterContentObserver(obs) }
            }
        }
        // Paketaenderungen direkt: der Deinstallations-Dialog ist transluzent, MainActivity bleibt dabei RESUMED (kein onResume)
        viewModelScope.launch {
            var pending: Job? = null
            val rcv = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    pending?.cancel()   // entprellen: ein Update schickt REMOVED+ADDED+REPLACED
                    pending = viewModelScope.launch { delay(300); rebuild() }   // nicht ifChanged: getChangedPackages hinkt nach
                }
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED); addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            ContextCompat.registerReceiver(ctx, rcv, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            try { awaitCancellation() } finally { ctx.unregisterReceiver(rcv) }   // viewModelScope endet in onCleared
        }
    }

    /** Icon-Pack-Liste erst laden, wenn sie gebraucht wird (Darstellungs-Seite, Pack-Dialog); das Ergebnis steht pro Prozess. */
    fun ensurePacks() {
        if (packs.value == null) viewModelScope.launch(Dispatchers.IO) { packs.value = IconPacks.installed(ctx) }
    }

    private var job: Job? = null

    /**
     * [full]: echter Neuaufbau (alles neu lesen, Zwischenspeicher leeren). [ifChanged]: nur lesen, wenn sich Pakete
     * (getChangedPackages) bzw. Kontakte geaendert haben - fuer onResume; Einstellungsaenderungen rufen ohne.
     */
    fun rebuild(full: Boolean = false, ifChanged: Boolean = false) {
        job?.cancel()
        job = viewModelScope.launch(Dispatchers.IO) {
            cacheLoad.join()
            val s = ctx.dataStore.data.first().toSettings()
            val hadPacks = packs.value != null
            if (full) {
                IconPacks.reset(); clearIconCache(); synchronized(shortcutCache) { shortcutCache.clear() }; packs.value = null; lastShortcutUsage = null
            }
            val stored = parseCacheMeta(ctx.dataStore.data.first()[APPS_CACHE_META])
            val st = packageState(ctx, stored)
            if (!full && !st.changed.isNullOrEmpty()) clearIconCacheFor(st.changed)
            val haveApps = index.value.any { it.kind == Kind.APP }
            val appsStale = full || !ifChanged || !haveApps || st.changed == null || st.changed.isNotEmpty() ||
                stored?.locale != localeTag(ctx)
            val contactsStale = s.searchContacts && (!ifChanged || contactsDirty || !contactsLoaded && hasContactsPermission(ctx))
            val scStale = s.searchShortcuts && (!ifChanged || appsStale || shortcuts.value == null)
            val current = index.value
            val apps = if (!appsStale) current.filter { it.kind == Kind.APP } else {
                // Bekannte Apps (Zwischenspeicher) ohne die geaenderten Pakete: deren Namen werden neu gelesen
                val known = current.filter { it.kind == Kind.APP && (st.changed == null || it.pkg !in st.changed) }.associateBy { it.key }
                loadApps(ctx, known, listDisabled(s, appOpsInstalled(ctx)))
            }
            if (contactsStale) { contacts = loadContacts(ctx); contactsDirty = false; contactsLoaded = true }
            if (!s.searchContacts) { contacts = emptyList(); contactsLoaded = false }
            // App-Shortcuts nur, wenn eingeschaltet (das Lesen der Manifeste kostet etwas Zeit)
            val scs = when {
                !s.searchShortcuts -> emptyList()
                scStale -> loadAppShortcuts(ctx, apps, shortcutCache)
                else -> shortcuts.value.orEmpty()
            }
            shortcuts.value = if (s.searchShortcuts) scs else emptyList()
            val all = apps + contacts + scs
            if (all != current) index.value = all
            if (appsStale) {
                saveCachedApps(ctx, apps, st)
                pruneUsage(apps)
            }
            if (appsStale || s.usage != lastShortcutUsage) { lastShortcutUsage = s.usage; updateShortcuts(ctx, index.value, s) }
            // Packs nur mit gesetztem Pack bzw. Ueberschreibungen; sonst erst auf der Darstellungs-Seite
            if (s.iconPack.isNotEmpty() || s.iconOverrides.isNotEmpty() || hadPacks) packs.value = IconPacks.installed(ctx)
        }
    }

    /** Verlauf von nicht mehr installierten Apps entfernen; geschrieben wird nur bei einer Aenderung. */
    private suspend fun pruneUsage(apps: List<Entry>) {
        val present = apps.mapTo(HashSet()) { it.pkg }
        val gone = ctx.dataStore.data.first().toSettings().usage.keys.filter { k ->
            k.startsWith("a:") && k.substring(2).substringBefore('/') !in present &&
                runCatching { ctx.packageManager.getPackageInfo(k.substring(2).substringBefore('/'), 0) }.isFailure
        }.toSet()
        if (gone.isNotEmpty()) ctx.editPrefs { p ->
            p[K.usage] = encodeUsage(decodeUsage(p[K.usage]).filterKeys { it !in gone })
        }
    }

    fun type(c: Char) {
        query.value += if (settings.value.t9 && c.isLetter()) t9(c) else c.toString()
    }
    fun backspace() { query.value = query.value.dropLast(1) }
    fun clear() { query.value = "" }

    /** v0.14: Eintrag per Schluessel starten (Schnellzugriff, Geste "App"). */
    fun openKey(from: Context, key: String) {
        val e = index.value.find { it.key == key }
        if (e != null) open(from, e) else Toast.makeText(from, R.string.target_missing, Toast.LENGTH_SHORT).show()
    }

    /** Schnellzugriff per Langdruck; false, wenn die Taste frei ist. */
    fun quick(from: Context, k: String): Boolean = settings.value.quick[k]?.let { openKey(from, it); true } ?: false

    /** v0.14: ausgeloeste Wischgeste ausfuehren. */
    fun gesture(from: Context, g: Gesture, onClose: () -> Unit) {
        val s = settings.value
        when (g.action) {
            SwipeAction.LOESCHEN -> backspace()
            SwipeAction.ALLES_LOESCHEN -> clear()
            SwipeAction.TASTATUR -> { clear(); set { it[K.t9] = !s.t9 } }
            SwipeAction.EINSTELLUNGEN -> openSettings()
            SwipeAction.SCHLIESSEN -> onClose()
            SwipeAction.ERSTER_TREFFER ->
                (if (query.value.isEmpty()) home.value.flatMap { it.second } else results.value).firstOrNull()?.let { open(from, it) }
            SwipeAction.LETZTE_APP -> s.usage.entries.filter { it.key !in s.hidden }.sortedByDescending { it.value.last }
                .firstNotNullOfOrNull { u -> index.value.find { it.key == u.key } }?.let { open(from, it) }
            SwipeAction.APP -> openKey(from, g.target)
        }
    }

    fun open(from: Context, e: Entry) {
        val typed = query.value.isNotEmpty()
        val q = buildKey(query.value, settings.value.t9).s
        val openLocked = settings.value.openLocked
        clear()
        viewModelScope.launch {
            // Paketabfragen (Sperre, App Ops Shizuku) nicht auf dem Main-Thread
            val (locked, ops) = if (e.kind == Kind.APP && openLocked) withContext(Dispatchers.IO) {
                val l = isLocked(from, e.pkg); l to (l && appOpsInstalled(from))
            } else false to false
            val started = if (viaAppOps(e.kind, locked, openLocked, ops)) from.startViaAppOps(e) else from.startSafely(launchIntent(e))
            if (started && e.kind != Kind.CALL) withContext(Dispatchers.IO) {
                ctx.editPrefs {
                    it[K.usage] = encodeUsage(decodeUsage(it[K.usage]).bump(e.key, System.currentTimeMillis(), typed))
                    // Eingabe lernt ihre App: nach genau dieser Eingabe gestartet -> bei derselben Eingabe zuerst
                    if (typed) it[K.learned] = encodeLearned(decodeLearned(it[K.learned]).learn(q, e.key))
                }
                Widget.refresh(ctx)
            }
        }
    }

    fun set(block: (MutablePreferences) -> Unit) { viewModelScope.launch { ctx.editPrefs(block) } }

    /** Einstellung setzen und danach die Widgets neu zeichnen (Widget-Aussehen, Favoriten). */
    fun setAndRefreshWidgets(block: (MutablePreferences) -> Unit) {
        viewModelScope.launch { ctx.editPrefs(block); withContext(Dispatchers.IO) { Widget.refresh(ctx) } }
    }

    /** Einstellung setzen und erst nach dem Schreiben neu aufbauen (rebuild liest den DataStore). */
    fun setAndRebuild(block: (MutablePreferences) -> Unit) { viewModelScope.launch { ctx.editPrefs(block); rebuild() } }

    /** Einstellung setzen, die Symbole aendert: danach Widgets und die Verknuepfungen am App-Symbol neu zeichnen. */
    fun setIcons(block: (MutablePreferences) -> Unit) {
        viewModelScope.launch {
            ctx.editPrefs(block)
            withContext(Dispatchers.IO) {
                Widget.refresh(ctx)
                updateShortcuts(ctx, index.value, ctx.dataStore.data.first().toSettings())
            }
        }
    }

    fun setOverride(key: String, pack: String?) = setIcons {
        val m = decodeMap(it[K.overrides]).toMutableMap()
        if (pack == null) m.remove(key) else m[key] = pack
        it[K.overrides] = encodeMap(m)
    }
}

/** Task aus der App-Uebersicht (Verlauf) ausnehmen oder wieder zeigen; zur Laufzeit umschaltbar (kein Manifest-Flag). */
fun Context.setHideFromRecents(hide: Boolean) {
    getSystemService(ActivityManager::class.java)?.appTasks?.forEach { it.setExcludeFromRecents(hide) }
}
