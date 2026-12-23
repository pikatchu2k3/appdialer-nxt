package de.minipc.appdialer.nxt

import androidx.compose.runtime.Immutable
import java.text.Normalizer

// Reine Suchlogik ohne Android-Abhaengigkeit: per JUnit testbar (SearchTest).

/** SHORTCUT (v0.14): statischer App-Shortcut aus dem Manifest einer anderen App, nur wenn einzeln freigegeben. */
enum class Kind { APP, CONTACT, CALL, SHORTCUT }
enum class Sort { HAEUFIG, ZULETZT, ALPHABETISCH }

/** Ein Suchziel (unveraenderlich). [key] ist stabil: "a:paket/klasse" bzw. "c:kontaktId:nummer". */
@Immutable
data class Entry(
    val key: String,
    val kind: Kind,
    val name: String,
    val sub: String = "",        // Paketname bzw. Telefonnummer
    val pkg: String = "",
    val cls: String = "",
    val number: String = "",
    val contactId: Long = 0,
    val photo: String? = null,
    val installed: Long = 0,     // Installationszeit neuer Apps (0 = schon vor dieser App da); zaehlt als "zuletzt genutzt"
    // ---- v0.14: App-Shortcuts (Kind.SHORTCUT): pkg = App des Shortcuts, cls = Ziel "paket/klasse" ----
    val action: String = "",
    val data: String = "",
    val extras: String = "",     // encodeMap: String-Extras des Intents
    val iconRes: Int = 0,        // Symbol-Ressource in der App des Shortcuts
    val disabled: Boolean = false, // App ist deaktiviert (pm disable-user): startet nur ueber App Ops Shizuku
) {
    // Einmal pro Index berechnet, nicht pro Tastendruck
    val nameText = buildKey(name, t9 = false)
    val nameT9 = buildKey(name, t9 = true)
    val subText = buildKey(sub, t9 = false)
    val subT9 = buildKey(sub, t9 = true)
}

/** [count] = alle Starts, [typed] = nur Starts bei nicht-leerer Eingabe (v0.10, getrennter Zaehler). */
data class Usage(val count: Int, val last: Long, val typed: Int = 0)

/** Suchschluessel: Text ohne Trennzeichen + Positionen der Wortanfaenge darin. */
@Immutable
class Key(val s: String, val starts: IntArray)

private const val T9 = "22233344455566677778889999"

/** Kleinbuchstaben ohne Diakritika; "" fuer Trennzeichen (Leerzeichen, Punkt, Bindestrich, Apostroph ...). */
fun fold(ch: Char): String {
    val c = ch.lowercaseChar()
    return when (c) {
        in 'a'..'z', in '0'..'9' -> c.toString()
        'ß' -> "ss"; 'æ' -> "ae"; 'œ' -> "oe"; 'ø' -> "o"; 'ł' -> "l"; 'đ' -> "d"
        else -> Normalizer.normalize(c.toString(), Normalizer.Form.NFD).filter { it.isLetterOrDigit() }
    }
}

/** Ziffernfolge eines Zeichens auf der T9-Tastatur (ä→2, ö→6, ü→8, ß→7). */
fun t9(ch: Char): String =
    if (ch == 'ß' || ch == 'ẞ') "7"
    else fold(ch).mapNotNull { if (it in 'a'..'z') T9[it - 'a'] else if (it in '0'..'9') it else null }.joinToString("")

fun buildKey(raw: String, t9: Boolean): Key {
    val sb = StringBuilder()
    val starts = ArrayList<Int>()
    var newWord = true
    var prevLower = false
    for (ch in raw) {
        val mapped = if (t9) t9(ch) else fold(ch)
        if (mapped.isEmpty()) { newWord = true; prevLower = false; continue }
        if (ch.isUpperCase() && prevLower) newWord = true   // CamelCase: "WhatsApp" -> "Whats" "App"
        if (newWord) starts += sb.length
        sb.append(mapped)
        newWord = false
        prevLower = ch.isLowerCase()
    }
    return Key(sb.toString(), starts.toIntArray())
}

fun toT9(s: String) = buildKey(s, t9 = true).s

/**
 * 0 exakt, 1 Praefix am Anfang, 2 Praefix eines spaeteren Worts, 3 Teilstring, 4 Fuzzy (ein Fehler), -1 kein Treffer.
 * [maxTier]: schlechtere Stufen werden gar nicht erst geprueft (-1), das spart v. a. das Fuzzy-Verfahren.
 */
fun tier(q: String, k: Key, maxTier: Int = 4): Int = when {
    q.isEmpty() || k.s.isEmpty() -> -1
    k.s == q -> 0
    maxTier < 1 -> -1
    k.s.startsWith(q) -> 1
    maxTier < 2 -> -1
    k.starts.any { it > 0 && k.s.startsWith(q, it) } -> 2
    maxTier < 3 -> -1
    k.s.contains(q) -> 3
    maxTier < 4 -> -1
    q.length >= 3 && k.starts.any { fuzzyPrefix(q, k.s.substring(it)) } -> 4
    else -> -1
}

/** Passt q mit hoechstens einer Aenderung (ersetzen/einfuegen/loeschen/vertauschen) auf einen Anfang von s? */
fun fuzzyPrefix(q: String, s: String): Boolean =
    (q.length - 1..q.length + 1).any { len -> len in 1..s.length && dist(q, s, len, 1) <= 1 }

/**
 * Damerau-Levenshtein (eingeschraenkt) zwischen [a] und den ersten [bLen] Zeichen von [b], mit drei Rollzeilen.
 * Genau, solange das Ergebnis <= [max] ist; sonst ein Wert > [max] (fruehes Aufgeben).
 */
fun dist(a: String, b: String, bLen: Int = b.length, max: Int = Int.MAX_VALUE): Int {
    if (Math.abs(a.length - bLen) > max) return max + 1
    var prev2 = IntArray(bLen + 1)
    var prev = IntArray(bLen + 1) { it }
    var cur = IntArray(bLen + 1)
    var prevMin = 0
    for (i in 1..a.length) {
        cur[0] = i
        var rowMin = i
        for (j in 1..bLen) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            var v = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = minOf(v, prev2[j - 2] + 1)
            cur[j] = v
            if (v < rowMin) rowMin = v
        }
        // Spaetere Zeilen speisen sich nur aus den zwei letzten: liegen beide ueber max, bleibt es dabei
        if (i > 1 && rowMin > max && prevMin > max) return max + 1
        prevMin = rowMin
        val t = prev2; prev2 = prev; prev = cur; cur = t
    }
    return prev[bLen]
}

/** Rang eines Eintrags (kleiner = besser), -1 = kein Treffer. Name vor Zusatzfeld gleicher Stufe. */
fun score(e: Entry, q: String, t9Mode: Boolean): Int {
    val name = tier(q, if (t9Mode) e.nameT9 else e.nameText)
    // Das Zusatzfeld gewinnt nur mit einer echten besseren Stufe als der Name; Paketnamen nur ueber
    // Wortanfaenge (Stufe <= 2), sonst trifft "266" (com) jede App. Schlechtere Stufen gar nicht erst suchen.
    var cap = if (name >= 0) name - 1 else 4
    if (e.kind == Kind.APP) cap = minOf(cap, 2)
    val sub = if (cap < 0) -1 else tier(q, if (t9Mode) e.subT9 else e.subText, cap)
    val a = if (name >= 0) name * 2 else Int.MAX_VALUE
    val b = if (sub >= 0) sub * 2 + 1 else Int.MAX_VALUE
    return minOf(a, b).let { if (it == Int.MAX_VALUE) -1 else it }
}

fun usageOrder(sort: Sort, usage: Map<String, Usage>): Comparator<Entry> {
    val n = { e: Entry -> usage[e.key]?.count ?: 0 }
    val t = { e: Entry -> usage[e.key]?.last ?: 0L }
    val byName = compareBy<Entry> { it.name.lowercase() }
    return when (sort) {
        Sort.HAEUFIG -> compareByDescending(n).thenByDescending(t).then(byName)
        Sort.ZULETZT -> compareByDescending(t).thenByDescending(n).then(byName)
        Sort.ALPHABETISCH -> byName
    }
}

/** Gilt die Eingabe als waehlbare Telefonnummer (>= 3 Ziffern)? */
fun isDialable(q: String): Boolean =
    q.count { it.isDigit() } >= 3 && q.all { it.isDigit() || it in "+*# " }

/** Ab diesem Rang gilt ein Treffer als "stark": exakt, Praefix am Anfang, Praefix eines spaeteren Worts. */
const val STRONG_MAX = 5

fun search(
    entries: List<Entry>, query: String, t9Mode: Boolean,
    usage: Map<String, Usage> = emptyMap(), hidden: Set<String> = emptySet(),
    favorites: Set<String> = emptySet(), sort: Sort = Sort.HAEUFIG, limit: Int = 60,
    typedFirst: Boolean = false, learned: Learned = emptyMap(), checkCancel: () -> Unit = {},
): List<Entry> {
    val q = buildKey(query, t9Mode).s
    if (q.isEmpty()) return emptyList()
    val tie = usageOrder(sort, usage)
    // Gelernt: nach genau dieser Eingabe schon gestartet -> vor jeder Trefferstufe (oefter = weiter vorn)
    val picks = if (typedFirst) learned[q].orEmpty() else emptyMap()
    val ranked = entries.asSequence()
        .filter { it.key !in hidden }
        .mapNotNull { e -> checkCancel(); score(e, q, t9Mode).takeIf { it >= 0 }?.let { e to it } }
        .sortedWith(compareByDescending<Pair<Entry, Int>> { picks[it.first.key] ?: 0 }
            .thenBy { it.second }
            .thenBy { if (it.first.key in favorites) 0 else 1 }
            .thenByDescending { if (typedFirst) usage[it.first.key]?.typed ?: 0 else 0 }
            .thenComparator { x, y -> tie.compare(x.first, y.first) })
        .take(limit).toList()
    if (!t9Mode || !isDialable(query)) return ranked.map { it.first }
    // Anruf-Eintrag: nur dann ganz oben, wenn nichts Starkes passt. Sonst verdraengt die
    // Ziffernfolge den Namen, den der Nutzer gerade getippt hat ("247" -> soll Chrome zeigen).
    // Vor Teilstring-/Fuzzy-Treffern steht der Anruf-Eintrag weiterhin.
    val call = Entry("call:$query", Kind.CALL, query, number = query)
    val strong = ranked.takeWhile { it.second <= STRONG_MAX || it.first.key in picks }.map { it.first }
    return strong + listOf(call) + ranked.drop(strong.size).map { it.first }
}

/** Abschnittstitel von [home]; die Oberflaeche zeigt dazu die Ressourcen start_recent/start_frequent. */
const val HOME_RECENT = "Zuletzt verwendet"
const val HOME_FREQUENT = "Häufig verwendet"

/** Einstellung "Startansicht": was bei leerer Eingabe unter den Favoriten steht. */
enum class StartView { ZULETZT, HAEUFIG, BEIDES, KEINE }

/**
 * Startansicht bei leerer Eingabe als Abschnitte (Titel, Eintraege): Favoriten immer oben,
 * jede Liste max. [limit], Favoriten erscheinen in keinem anderen Abschnitt, leere Abschnitte entfallen.
 */
fun home(
    entries: List<Entry>, usage: Map<String, Usage>, hidden: Set<String>,
    favorites: Set<String>, view: StartView, limit: Int = 8,
): List<Pair<String, List<Entry>>> {
    val visible = entries.filter { it.key !in hidden }
    // v0.6: Beim Oeffnen GENAU EINE Zeile "zuletzt genutzt" (Nutzerwunsch). Favoriten und
    // "Haeufig verwendet" wuerden weitere Abschnitte anlegen und die Karte wieder strecken.
    val favs = visible.filter { it.key in favorites }.sortedBy { it.name.lowercase() }.take(limit)
    val used = visible.filter { it.key !in favorites && (usage[it.key]?.count ?: 0) > 0 }
    // Neu installierte, noch nie gestartete Apps reihen sich wie eben geoeffnet ein (Installationszeit als Zeitpunkt)
    val fresh = visible.filter { it.key !in favorites && it.installed > 0 && (usage[it.key]?.count ?: 0) == 0 }
    val recentUsage = usage + fresh.associate { it.key to Usage(0, it.installed) }
    val recent = { HOME_RECENT to (used + fresh).sortedWith(usageOrder(Sort.ZULETZT, recentUsage)).take(limit) }
    val frequent = { HOME_FREQUENT to used.sortedWith(usageOrder(Sort.HAEUFIG, usage)).take(limit) }
    val rest = when (view) {
        StartView.ZULETZT -> listOf(recent())
        StartView.HAEUFIG -> listOf(frequent())
        // BEIDES waere zwei Abschnitte -> die erste Zeile zeigt "zuletzt", der Rest ist scrollbar
        StartView.BEIDES -> listOf(recent(), frequent())
        // KEINE: nur Favoriten, als "zuletzt genutzt" beschriftet (ein Abschnitt, eine Zeile)
        StartView.KEINE -> listOf(HOME_RECENT to favs)
    }
    // Ohne Verlauf bleibt die Reihe leer statt einen zweiten Abschnitt anzulegen.
    return rest
}

fun Map<String, Usage>.bump(key: String, now: Long, typed: Boolean = false): Map<String, Usage> {
    val u = this[key]
    return this + (key to Usage((u?.count ?: 0) + 1, now, (u?.typed ?: 0) + if (typed) 1 else 0))
}

/** Eingabe (Suchschluessel) -> (Eintrag -> Starts nach genau dieser Eingabe). */
typealias Learned = Map<String, Map<String, Int>>

const val LEARN_MAX_LEN = 8        // laengere Eingaben lernen nur ihre ersten 8 Zeichen
const val LEARN_MAX_QUERIES = 300  // darueber fallen die seltensten Eingaben weg

/**
 * Start von [key] nach Eingabe [q] (Suchschluessel) merken - fuer q und alle seine Anfaenge: wer "627" tippt und Maps
 * startet, bekommt Maps auch schon bei "6" und "62" vorn.
 */
fun Learned.learn(q: String, key: String): Learned {
    if (q.isEmpty()) return this
    val m = toMutableMap()
    val now = (1..minOf(q.length, LEARN_MAX_LEN)).map { q.substring(0, it) }
    for (p in now) {
        val c = m[p].orEmpty()
        m[p] = c + (key to (c[key] ?: 0) + 1)
    }
    if (m.size <= LEARN_MAX_QUERIES) return m
    // Die eben gelernten Eingaben bleiben immer, sonst koennte eine neue Eingabe nie Fuss fassen
    val keep = m.entries.filter { it.key !in now }.sortedByDescending { e -> e.value.values.sum() }
        .take(LEARN_MAX_QUERIES - now.size).map { it.key }
    return m.filterKeys { it in now || it in keep }
}

// Eine Zeile je Eingabe und Eintrag: "eingabe\teintrag\tanzahl"
fun encodeLearned(m: Learned): String =
    m.entries.flatMap { (q, keys) -> keys.map { (k, n) -> "$q\t$k\t$n" } }.joinToString("\n")

fun decodeLearned(s: String?): Learned {
    val m = LinkedHashMap<String, MutableMap<String, Int>>()
    s.orEmpty().lineSequence().forEach { line ->
        val p = line.split('\t')
        val n = p.getOrNull(2)?.toIntOrNull()
        if (p.size == 3 && p[0].isNotEmpty() && n != null) m.getOrPut(p[0]) { LinkedHashMap() }[p[1]] = n
    }
    return m
}

// Persistenz als ein String (DataStore): eine Zeile pro Eintrag, Tab-getrennt
fun encodeUsage(m: Map<String, Usage>): String =
    m.entries.joinToString("\n") { "${it.key}\t${it.value.count}\t${it.value.last}\t${it.value.typed}" }

fun decodeUsage(s: String?): Map<String, Usage> =
    s.orEmpty().lineSequence().mapNotNull { line ->
        val p = line.split('\t')
        val n = p.getOrNull(1)?.toIntOrNull()
        val t = p.getOrNull(2)?.toLongOrNull()
        // 3 Felder = Format bis v0.9 (typed = 0), 4 Felder = ab v0.10
        val ty = if (p.size == 4) p[3].toIntOrNull() else 0
        if ((p.size == 3 || p.size == 4) && n != null && t != null && ty != null) p[0] to Usage(n, t, ty) else null
    }.toMap()

fun encodeMap(m: Map<String, String>): String = m.entries.joinToString("\n") { "${it.key}\t${it.value}" }

fun decodeMap(s: String?): Map<String, String> =
    s.orEmpty().lineSequence().mapNotNull { line ->
        val i = line.indexOf('\t')
        if (i > 0) line.substring(0, i) to line.substring(i + 1) else null
    }.toMap()
