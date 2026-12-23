package de.minipc.appdialer.nxt

// Reine Logik fuer Verknuepfungen und ankommende Intents, ohne Android-Abhaengigkeit: per JUnit testbar (ShortcutsTest).

/** Intent-Extras der statischen Verknuepfungen (res/xml/shortcuts.xml) und der App Action OPEN_APP_FEATURE. */
const val EXTRA_MODE = "mode"
const val MODE_CONTACTS = "contacts"
const val EXTRA_FEATURE = "feature"

/** Anzahl der statischen Verknuepfungen in shortcuts.xml (zaehlen gegen maxShortcutCountPerActivity). */
const val STATIC_SHORTCUTS = 2

/** Was ein ankommender Intent in der Suche ausloest: vorbefuellte Eingabe und ggf. nur eine Art von Treffern. */
data class LaunchRequest(val query: String = "", val only: Kind? = null)

/**
 * Auswertung eines Intents (Launcher, ASSIST, SEARCH_LONG_PRESS, Verknuepfung, App Action). Jeder Weg landet in der
 * Suche; nur die Extras unterscheiden sich. [feature] kommt von fremden Apps -> Steuerzeichen raus, Laenge begrenzt.
 */
fun launchRequest(mode: String?, feature: String?): LaunchRequest = LaunchRequest(
    query = feature.orEmpty().filterNot { it.isISOControl() }.trim().take(64),
    only = if (mode == MODE_CONTACTS) Kind.CONTACT else null,
)

/** Wie viele dynamische Verknuepfungen neben den statischen erlaubt sind (hoechstens 5). */
fun shortcutSlots(maxPerActivity: Int, static: Int = STATIC_SHORTCUTS): Int = (maxPerActivity - static).coerceIn(0, 5)

/** Die meistgenutzten Apps (Verlauf), ausgeblendete und nie gestartete nicht, Reihenfolge wie "Haeufig". */
fun frequentEntries(entries: List<Entry>, usage: Map<String, Usage>, hidden: Set<String>, max: Int): List<Entry> =
    // Deaktivierte Apps nicht: eine Verknuepfung startet direkt und liefe ins Leere
    entries.filter { it.kind == Kind.APP && !it.disabled && it.key !in hidden && (usage[it.key]?.count ?: 0) > 0 }
        .sortedWith(usageOrder(Sort.HAEUFIG, usage))
        .take(max.coerceAtLeast(0))

/** Kennung der dynamischen Verknuepfung - eigener Praefix, damit angeheftete Verknuepfungen (Kennung = key) unberuehrt bleiben. */
fun shortcutId(e: Entry) = "top:${e.key}"
