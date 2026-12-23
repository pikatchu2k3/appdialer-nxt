package de.minipc.appdialer.nxt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {
    private fun app(name: String, pkg: String) = Entry("a:$pkg/$pkg.Main", Kind.APP, name, sub = pkg, pkg = pkg, cls = "$pkg.Main")
    private fun contact(id: Long, name: String, number: String) =
        Entry("c:$id:${number.filter { it.isDigit() }}", Kind.CONTACT, name, sub = number, number = number, contactId = id)

    private val calc = app("Calculator", "com.google.android.calculator")
    private val cal = app("Calendar", "com.google.android.calendar")
    private val cam = app("Camera", "com.android.camera2")
    private val chrome = app("Chrome", "com.android.chrome")
    private val maps = app("Google Maps", "com.google.android.apps.maps")
    private val all = listOf(calc, cal, cam, chrome, maps)

    private fun names(r: List<Entry>) = r.map { it.name }

    // ---- T9-Mapping ----
    @Test fun t9_buchstaben() = assertEquals("22233344455566677778889999", toT9("abcdefghijklmnopqrstuvwxyz"))
    @Test fun t9_grossbuchstaben() = assertEquals("2255", toT9("CALL"))
    @Test fun t9_umlaute() = assertEquals("268", toT9("äöü"))
    @Test fun t9_eszett() = assertEquals("7", toT9("ß"))
    @Test fun t9_strasse() = assertEquals("787273", toT9("Straße"))
    @Test fun t9_diakritika() = assertEquals("23333", toT9("çéèêë"))
    @Test fun t9_trennzeichenIgnoriert() = assertEquals(toT9("hanspeterobrien"), toT9("Hans-Peter O'Brien. "))
    @Test fun t9_ziffernBleiben() = assertEquals("2048", toT9("2048"))
    @Test fun t9_leereEingabe() {
        assertEquals("", toT9(""))
        assertTrue(search(all, "", true).isEmpty())
        assertTrue(search(all, " -.'", false).isEmpty())
    }

    @Test fun wortanfaenge_camelCase() {
        val k = buildKey("WhatsApp Business", t9 = false)
        assertEquals("whatsappbusiness", k.s)
        assertEquals(listOf(0, 5, 8), k.starts.toList())
    }

    // ---- Suche / Ranking ----
    @Test fun t9_ca_findetCalculatorUndCalendar() {
        val r = names(search(all, "22", true))
        assertTrue(r.containsAll(listOf("Calculator", "Calendar", "Camera")))
    }

    @Test fun qwerty_umlautEingabeFindetOhneUmlaut() {
        val e = app("Müller Bäckerei", "de.mueller")
        assertEquals("Müller Bäckerei", search(listOf(e), "mull", false).single().name)
        assertEquals("Müller Bäckerei", search(listOf(e), "bäck", false).single().name)
    }

    @Test fun ranking_exaktVorPraefixVorWortVorTeilstring() {
        val exact = app("Map", "x.a")
        val prefix = app("Maps Go", "x.b")
        val word = app("Google Maps", "x.c")
        val sub = app("Roadmap", "x.d")
        val r = search(listOf(sub, word, prefix, exact), "map", false)
        assertEquals(listOf("Map", "Maps Go", "Google Maps", "Roadmap"), names(r))
    }

    @Test fun ranking_t9Reihenfolge() {
        // "6277" ist auch eine waehlbare Nummer: der Namenstreffer steht zuerst, der Anruf-Eintrag danach
        val r = search(listOf(maps, chrome), toT9("maps"), true)
        assertEquals("Google Maps", r[0].name)
        assertEquals(Kind.CALL, r[1].kind)
        assertEquals("6277", r[1].number)
    }

    @Test fun anrufEintragHinterPraefixtreffern() {
        // T9 "247" = c-h-r: Chrome ist Praefixtreffer und darf nicht vom Anruf-Eintrag verdraengt werden
        val r = search(all, "247", true)
        assertEquals("Chrome", r[0].name)
        assertEquals(Kind.CALL, r[1].kind)
    }

    @Test fun anrufEintragVorTeilstringTreffern() {
        // "266" ist als Nummer waehlbar; "Hanna" (T9 42662) trifft nur als Teilstring -> Anruf zuerst
        val hanna = app("Hanna", "x.h")
        val r = search(listOf(hanna), "266", true)
        assertEquals(Kind.CALL, r[0].kind)
        assertEquals("Hanna", r[1].name)
    }

    @Test fun ranking_nameVorPaketname() {
        val a = app("Chronik", "x.y")
        val b = app("Notizen", "org.chro.notes")
        assertEquals(listOf("Chronik", "Notizen"), names(search(listOf(b, a), "chro", false)))
    }

    @Test fun paketname_nurWortanfang() {
        assertEquals(listOf("Google Maps"), names(search(all, "apps", false)))
        // "com" als Teilstring irgendwo im Paket darf nicht jede App treffen
        assertTrue(search(listOf(app("Xyz", "org.telecom.app")), "ecom", false).isEmpty())
    }

    @Test fun fuzzy_einTippfehler() {
        assertEquals("Calculator", search(all, "calcl", false).first().name)  // Auslassung
        assertEquals("Chrome", search(all, "chrmoe", false).first().name)    // Vertauschung
    }

    @Test fun fuzzy_zweiFehlerKeinTreffer() = assertTrue(search(all, "xqlcul", false).isEmpty())

    @Test fun fuzzy_hinterExaktenTreffern() {
        val r = search(listOf(app("Kamera", "x.k"), app("Camera", "x.c")), "camer", false)
        assertEquals(listOf("Camera", "Kamera"), names(r))
    }

    @Test fun gleichstand_haeufigkeitEntscheidet() {
        val usage = mapOf(cal.key to Usage(5, 1), calc.key to Usage(2, 9))
        assertEquals(listOf("Calendar", "Calculator"), names(search(listOf(calc, cal), "cal", false, usage)))
    }

    @Test fun gleichstand_zuletztEntscheidet() {
        val usage = mapOf(cal.key to Usage(5, 1), calc.key to Usage(2, 9))
        assertEquals(listOf("Calculator", "Calendar"), names(search(listOf(calc, cal), "cal", false, usage, sort = Sort.ZULETZT)))
    }

    @Test fun favoritBeiGleichstandVorn() {
        val r = search(listOf(calc, cal), "cal", false, favorites = setOf(cal.key), sort = Sort.ALPHABETISCH)
        assertEquals("Calendar", r.first().name)
    }

    // ---- Ausblenden ----
    @Test fun ausgeblendeteNichtInSuche() =
        assertFalse(names(search(all, "cal", false, hidden = setOf(calc.key))).contains("Calculator"))

    @Test fun startansicht_ausgeblendeteNichtAlsAbschnitt() {
        // v0.6: kein "Favoriten"-Abschnitt mehr -> nur die eine Verlaufszeile
        val usage = mapOf(calc.key to Usage(3, 3), cal.key to Usage(1, 1))
        val h = home(all, usage, setOf(calc.key), setOf(calc.key), StartView.HAEUFIG)
        assertEquals(listOf("Häufig verwendet" to listOf(cal)), h)
    }

    // ---- MRU / Häufigkeit ----
    @Test fun bumpZaehltUndMerktZeit() {
        val u = emptyMap<String, Usage>().bump("k", 10).bump("k", 20)
        assertEquals(Usage(2, 20), u["k"])
    }

    @Test fun startansicht_haeufigVsZuletzt_max8() {
        val many = (1..12).map { app("App$it", "p.a$it") }
        val usage = many.mapIndexed { i, e -> e.key to Usage(count = 12 - i, last = i.toLong()) }.toMap()
        val haeufig = home(many, usage, emptySet(), emptySet(), StartView.HAEUFIG).single().second
        val zuletzt = home(many, usage, emptySet(), emptySet(), StartView.ZULETZT).single().second
        assertEquals(8, haeufig.size)
        assertEquals("App1", haeufig.first().name)
        assertEquals("App12", zuletzt.first().name)
    }

    @Test fun startansicht_favoritenNichtAlsAbschnitt() {
        // v0.6: Favoriten bekommen keinen eigenen Abschnitt mehr (waeren eine zweite Zeile).
        // Sie bleiben wie bisher aus dem Verlauf ausgenommen. Die EINE Verlaufszeile ist daher
        // leer, wenn der Verlauf ausschliesslich Favoriten enthaelt.
        val h = home(all, mapOf(chrome.key to Usage(1, 1)), emptySet(), setOf(chrome.key, maps.key), StartView.HAEUFIG)
        assertEquals(listOf("Häufig verwendet"), h.map { it.first })
        assertTrue("Favoriten erscheinen nicht im Verlauf", h.single().second.isEmpty())
        // Nicht-Favoriten bleiben in der Zeile sichtbar
        val h2 = home(all, homeUsage, emptySet(), setOf(maps.key), StartView.ZULETZT)
        assertEquals(listOf("Camera", "Calculator", "Calendar"), h2.map { it.second }.single().map { it.name })
    }

    // ---- Startansicht v0.2 (Einstellung "Startansicht") ----
    // v0.6: KEIN eigener "Favoriten"-Abschnitt mehr. Beim Oeffnen zeigt die App genau eine Zeile
    // "zuletzt genutzt"; Favoriten wuerden einen zweiten Abschnitt anlegen und die Karte strecken.
    // cal: oft, lange her; cam: selten, zuletzt; calc: mittel
    private val homeUsage = mapOf(cal.key to Usage(9, 100), cam.key to Usage(1, 300), calc.key to Usage(4, 200))

    @Test fun startansicht_standardIstZuletzt() = assertEquals(StartView.ZULETZT, Settings().startView)

    @Test fun startansicht_zuletzt_nachLetzterNutzung() {
        val h = home(all, homeUsage, emptySet(), emptySet(), StartView.ZULETZT)
        assertEquals(listOf("Zuletzt verwendet"), h.map { it.first })
        assertEquals(listOf("Camera", "Calculator", "Calendar"), names(h.single().second))
    }

    @Test fun startansicht_neuInstallierteApp_stehtWieZuletztGeoeffnetVorn() {
        val neu = app("Neu", "com.neu").copy(installed = 250)
        val h = home(all + neu, homeUsage, emptySet(), emptySet(), StartView.ZULETZT)
        assertEquals(listOf("Camera", "Neu", "Calculator", "Calendar"), names(h.single().second))
        // gestartet: zaehlt die echte Nutzung, nicht mehr die Installationszeit
        val gestartet = home(all + neu, homeUsage + (neu.key to Usage(1, 400)), emptySet(), emptySet(), StartView.ZULETZT)
        assertEquals("Neu", names(gestartet.single().second).first())
        // in "Haeufig" erscheint sie erst nach dem ersten Start
        assertEquals(listOf("Calendar", "Calculator", "Camera"), names(home(all + neu, homeUsage, emptySet(), emptySet(), StartView.HAEUFIG).single().second))
    }

    @Test fun startansicht_haeufig_nachZaehlung() {
        val h = home(all, homeUsage, emptySet(), emptySet(), StartView.HAEUFIG)
        assertEquals(listOf("Häufig verwendet"), h.map { it.first })
        assertEquals(listOf("Calendar", "Calculator", "Camera"), names(h.single().second))
    }

    @Test fun startansicht_beides_zuletztZuerst() {
        // Die erste Zeile ist die sichtbare: "zuletzt verwendet" steht vorn, "häufig" folgt scrollbar
        val h = home(all, homeUsage, emptySet(), setOf(maps.key), StartView.BEIDES)
        assertEquals(listOf("Zuletzt verwendet", "Häufig verwendet"), h.map { it.first })
        assertEquals("Camera", h[0].second.first().name)
        assertEquals("Calendar", h[1].second.first().name)
    }

    @Test fun startansicht_ohneFavoritenAbschnitt() {
        // v0.6: Favoriten tauchen NICHT als eigener Abschnitt auf
        for (v in StartView.entries) {
            val h = home(all, homeUsage, emptySet(), setOf(chrome.key, maps.key), v)
            assertFalse("$v", h.any { it.first == "Favoriten" })
        }
    }

    @Test fun startansicht_keine_zeileMitFavoriten() {
        // Ohne Verlauf: eine Zeile mit den Favoriten, damit der Bereich nicht leer bleibt
        assertEquals(listOf("Zuletzt verwendet" to listOf(chrome)),
            home(all, homeUsage, emptySet(), setOf(chrome.key), StartView.KEINE))
        assertEquals(listOf("Zuletzt verwendet" to emptyList<Entry>()),
            home(all, homeUsage, emptySet(), emptySet(), StartView.KEINE))
    }

    @Test fun startansicht_favoritenNichtImVerlauf() {
        // Favoriten erscheinen nicht doppelt in der Verlaufszeile (wie bisher)
        val h = home(all, homeUsage, emptySet(), setOf(cam.key), StartView.ZULETZT)
        assertEquals(listOf("Zuletzt verwendet"), h.map { it.first })
        assertFalse(names(h.first().second).contains("Camera"))
    }

    @Test fun startansicht_max8_jeAbschnitt() {
        val many = (1..12).map { app("App$it", "p.a$it") }
        val usage = many.mapIndexed { i, e -> e.key to Usage(i + 1, i.toLong()) }.toMap()
        val hidden = many.take(10).map { it.key }.toSet()
        val h = home(many, usage, emptySet(), hidden, StartView.BEIDES)
        // 2 nicht ausgeblendete Apps (App11, App12) -> je Abschnitt max. 8, hier also 2 und 2.
        // Mit einer Zeile sichtbar ist der erste Abschnitt; der zweite ist scrollbar.
        assertEquals(listOf(2, 2), h.map { it.second.size })
        assertEquals(listOf("Zuletzt verwendet", "Häufig verwendet"), h.map { it.first })
        // Mit Favoriten (die aus dem Verlauf herausfallen) bleibt es bei einer Zeile
        val h2 = home(many, usage, emptySet(), many.map { it.key }.toSet(), StartView.ZULETZT)
        assertEquals(listOf("Zuletzt verwendet"), h2.map { it.first })
        assertTrue(h2.single().second.isEmpty())
    }

    @Test fun startansicht_ausgeblendeteFehlen() {
        val h = home(all, homeUsage, setOf(cam.key, maps.key), setOf(maps.key), StartView.BEIDES)
        assertEquals(listOf("Zuletzt verwendet", "Häufig verwendet"), h.map { it.first })
        h.forEach { assertFalse(names(it.second).contains("Camera")) }
    }

    @Test fun usage_kodierungRundreise() {
        val u = mapOf("a:x/y" to Usage(3, 1700000000000), "c:1:0171" to Usage(1, 5))
        assertEquals(u, decodeUsage(encodeUsage(u)))
        assertEquals(emptyMap<String, Usage>(), decodeUsage("kaputt\tzeile\n\tx\ty"))
        assertEquals(mapOf("k" to "pack.x"), decodeMap(encodeMap(mapOf("k" to "pack.x"))))
    }

    // ---- Kontakte / Nummernerkennung ----
    @Test fun nummernerkennung() {
        assertTrue(isDialable("0171"))
        assertTrue(isDialable("+49170"))
        assertFalse(isDialable("12"))
        assertFalse(isDialable("12a3"))
        assertFalse(isDialable(""))
    }

    @Test fun anrufEintragObenNurImZiffernmodus() {
        val r = search(all, "0301234", true)
        assertEquals(Kind.CALL, r.first().kind)
        assertEquals("0301234", r.first().number)
        assertTrue(search(all, "22", true).none { it.kind == Kind.CALL })
        assertTrue(search(all, "0301234", false).none { it.kind == Kind.CALL })
    }

    @Test fun kontaktNachNameUndNummer() {
        val anna = contact(1, "Anna Groß", "+49 171 555-1234")
        // Nummerntreffer: der Kontakt steht als Wortpraefix-Treffer oben, der Anruf-Eintrag darunter
        val byNumber = search(listOf(anna), "5551234", true)
        assertEquals("Anna Groß", byNumber.first().name)
        assertEquals(Kind.CALL, byNumber.last().kind)
        assertEquals("Anna Groß", search(listOf(anna), toT9("gro"), true).single { it.kind == Kind.CONTACT }.name)
        assertEquals("Anna Groß", search(listOf(anna), "gross", false).single().name)
    }

    // ---- Leistung ----
    @Test fun suche500EintraegeUnter100ms() {
        val words = listOf("Alpha", "Beta", "Gamma", "Delta", "Echo", "Foxtrot", "Golf", "Hotel", "India", "Juliett")
        val entries = (0 until 500).map { i -> app("${words[i % 10]} ${words[(i / 10) % 10]} $i", "com.test.app$i") }
        search(entries, "4253", true) // Aufwaermen (JIT)
        val t0 = System.nanoTime()
        listOf("4", "42", "425", "4253", "42536").forEach { search(entries, it, true) }
        val ms = (System.nanoTime() - t0) / 1_000_000 / 5
        println("Suche 500 Eintraege: $ms ms pro Anfrage")
        assertTrue("zu langsam: $ms ms", ms < 100)
    }

    @Test fun darstellungKachelnOderListe_aendertEintraegeNicht() {
        val usage = mapOf(cal.key to Usage(5, 10), cam.key to Usage(1, 99), chrome.key to Usage(2, 50))
        val idx = all + contact(7, "Carla", "+49 151 2222")
        for (base in listOf(Settings(usage = usage, favorites = setOf(maps.key)), Settings(usage = usage, searchContacts = true, startView = StartView.BEIDES))) {
            val kacheln = base.copy(tiles = true); val liste = base.copy(tiles = false)
            for (q in listOf("2", "22", "227", "247", "c", "0151")) assertEquals(q, liste.find(idx, q), kacheln.find(idx, q))
            assertEquals(liste.start(idx), kacheln.start(idx))
        }
        assertTrue(Settings().tiles)   // Standard: Kacheln seitlich
    }

    // ---- v0.10: haeufig getippte Apps zuerst ----
    @Test fun typed_nurBeiEingabeErhoeht() {
        val u = emptyMap<String, Usage>().bump("k", 1, typed = true).bump("k", 2).bump("k", 3, typed = true)
        assertEquals(Usage(3, 3, 2), u["k"])   // count zaehlt alle, typed nur die mit Eingabe
    }

    @Test fun typed_hoehererZaehlerVorNiedrigerem() {
        val usage = mapOf(cam.key to Usage(1, 1, 3), cal.key to Usage(9, 9, 1))
        assertEquals(listOf("Calendar", "Camera", "Calculator"), names(search(all, "22", true, usage)))   // aus: alte Ordnung nach count
        assertEquals(listOf("Camera", "Calendar", "Calculator"), names(search(all, "22", true, usage, typedFirst = true)))
    }

    @Test fun typed_aus_identischZurAltenReihenfolge() {
        val mit = mapOf(cam.key to Usage(1, 1, 5), cal.key to Usage(2, 2, 0))
        val ohne = mit.mapValues { it.value.copy(typed = 0) }
        assertEquals(search(all, "22", true, ohne), search(all, "22", true, mit, typedFirst = false))
    }

    @Test fun typed_trefferqualitaetBleibtErstes() {
        val kurz = app("Cal", "x.cal")      // "225" exakt
        val usage = mapOf(calc.key to Usage(9, 9, 99))
        val r = search(listOf(calc, kurz), "225", true, usage, typedFirst = true)
        assertEquals(listOf("Cal", "Calculator"), names(r.filter { it.kind == Kind.APP }))
    }

    @Test fun typed_dreiFeldZeilenWeiterLesbar() {
        assertEquals(mapOf("k" to Usage(4, 7, 0)), decodeUsage("k\t4\t7"))
        assertEquals(mapOf("k" to Usage(4, 7, 2)), decodeUsage("k\t4\t7\t2"))
        assertEquals(emptyMap<String, Usage>(), decodeUsage("k\t4\t7\tx"))
        val u = mapOf("k" to Usage(4, 7, 2))
        assertEquals(u, decodeUsage(encodeUsage(u)))
    }

    @Test fun typed_standardAn() = assertTrue(Settings().typedFirst)

    // ---- Gelernte Eingaben: Zahlenfolge -> zuletzt dazu gestartete App ----
    private val mastodon = app("Mastodon", "org.joinmastodon")

    @Test fun gelernt_schlaegtBessereTrefferstufe() {
        val q = toT9("ma")
        assertEquals("Mastodon", search(listOf(mastodon, maps), q, true, typedFirst = true).first().name)
        val l = emptyMap<String, Map<String, Int>>().learn(q, maps.key)
        assertEquals("Google Maps", search(listOf(mastodon, maps), q, true, typedFirst = true, learned = l).first().name)
        // Schalter aus: gelernte Eingaben zaehlen nicht
        assertEquals("Mastodon", search(listOf(mastodon, maps), q, true, typedFirst = false, learned = l).first().name)
    }

    @Test fun gelernt_giltAuchFuerAnfaenge_undOefterGewinnt() {
        val l = emptyMap<String, Map<String, Int>>().learn("627", maps.key).learn("62", mastodon.key).learn("62", mastodon.key)
        assertEquals(mapOf(maps.key to 1), l["6"]?.filterKeys { it == maps.key })
        assertEquals("Google Maps", search(listOf(mastodon, maps), "627", true, typedFirst = true, learned = l).first().name)
        assertEquals("Mastodon", search(listOf(mastodon, maps), "62", true, typedFirst = true, learned = l).first().name)
    }

    @Test fun gelernt_vorDemAnrufEintrag() {
        // "277" = "aps": nur Teilstring von "Gaps" -> ohne Lernen steht der Anruf-Eintrag vorn
        val gaps = app("Gaps", "x.y")
        assertEquals(Kind.CALL, search(listOf(gaps), "277", true, typedFirst = true).first().kind)
        val l = emptyMap<String, Map<String, Int>>().learn("277", gaps.key)
        assertEquals("Gaps", search(listOf(gaps), "277", true, typedFirst = true, learned = l).first().name)
    }

    @Test fun gelernt_persistenzUndObergrenze() {
        val l = emptyMap<String, Map<String, Int>>().learn("627", maps.key).learn("62", cal.key)
        assertEquals(l, decodeLearned(encodeLearned(l)))
        assertTrue(decodeLearned(null).isEmpty())
        var big: Learned = emptyMap()
        repeat(LEARN_MAX_QUERIES + 50) { big = big.learn("x$it", maps.key) }
        assertTrue(big.size <= LEARN_MAX_QUERIES)
        assertTrue("x${LEARN_MAX_QUERIES + 49}" in big)   // neueste Eingabe bleibt
        assertEquals(LEARN_MAX_LEN, emptyMap<String, Map<String, Int>>().learn("1234567890", maps.key).size)
    }
}

/** Punkt 10: schnelle tier/dist/score liefern dieselben Ergebnisse wie die urspruenglichen Fassungen. */
class SearchEquivalenceTest {
    private fun oldDist(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }

    private fun oldTier(q: String, k: Key): Int = when {
        q.isEmpty() || k.s.isEmpty() -> -1
        k.s == q -> 0
        k.s.startsWith(q) -> 1
        k.starts.any { it > 0 && k.s.startsWith(q, it) } -> 2
        k.s.contains(q) -> 3
        q.length >= 3 && k.starts.any { start ->
            val s = k.s.substring(start)
            (q.length - 1..q.length + 1).any { len -> len in 1..s.length && oldDist(q, s.substring(0, len)) <= 1 }
        } -> 4
        else -> -1
    }

    private fun oldScore(e: Entry, q: String, t9Mode: Boolean): Int {
        val name = oldTier(q, if (t9Mode) e.nameT9 else e.nameText)
        var sub = oldTier(q, if (t9Mode) e.subT9 else e.subText)
        if (e.kind == Kind.APP && sub > 2) sub = -1
        val a = if (name >= 0) name * 2 else Int.MAX_VALUE
        val b = if (sub >= 0) sub * 2 + 1 else Int.MAX_VALUE
        return minOf(a, b).let { if (it == Int.MAX_VALUE) -1 else it }
    }

    private val entries = listOf(
        Entry("a:com.google.android.calculator/x", Kind.APP, "Calculator", sub = "com.google.android.calculator"),
        Entry("a:com.google.android.calendar/x", Kind.APP, "Calendar", sub = "com.google.android.calendar"),
        Entry("a:com.android.chrome/x", Kind.APP, "Chrome", sub = "com.android.chrome"),
        Entry("a:org.mozilla.firefox/x", Kind.APP, "Firefox", sub = "org.mozilla.firefox"),
        Entry("a:com.whatsapp/x", Kind.APP, "WhatsApp", sub = "com.whatsapp"),
        Entry("a:de.minipc.appopsshizuku/x", Kind.APP, "App Ops Shizuku", sub = "de.minipc.appopsshizuku"),
        Entry("a:com.x/x", Kind.APP, "Müller Straße", sub = "com.x"),
        Entry("c:1:+4930123", Kind.CONTACT, "Hans-Peter O'Brien", sub = "+49 30 123"),
        Entry("c:2:0171555", Kind.CONTACT, "Mama", sub = "0171 555"),
        Entry("s:com.a/b", Kind.SHORTCUT, "Neue Nachricht", sub = "WhatsApp"),
    )
    private val queries = listOf("c", "ca", "cal", "calc", "calk", "clac", "calcu", "chrom", "chorme", "chome", "fire", "frefox",
        "fiefox", "whats", "watsapp", "wahtsapp", "app", "ops", "shiz", "shzuku", "google", "goggle", "mozilla", "android",
        "droid", "com", "266", "225", "2252", "247", "4673", "9427", "mueller", "muller", "strasse", "pet", "obr", "0171", "555",
        "mama", "mam", "nachricht", "nacricht", "xyz", "zzzzzz", "a", "abcdefghij")

    @Test fun dist_gleichAlt() {
        val words = listOf("", "a", "ab", "ba", "abc", "acb", "chrome", "chorme", "chrom", "firefox", "frefox", "fiefox", "calendar", "kalender")
        for (a in words) for (b in words) {
            val exact = oldDist(a, b)
            assertEquals("$a|$b", exact, dist(a, b))
            // mit Grenze: bis max exakt, darueber nur "mehr als max"
            for (max in 0..3) {
                val d = dist(a, b, b.length, max)
                if (exact <= max) assertEquals("$a|$b|$max", exact, d) else assertTrue("$a|$b|$max", d > max)
            }
        }
    }

    @Test fun tier_gleichAlt() {
        for (e in entries) for (t9 in listOf(false, true)) for (q0 in queries) {
            val q = buildKey(q0, t9).s
            for (k in listOf(if (t9) e.nameT9 else e.nameText, if (t9) e.subT9 else e.subText))
                assertEquals("$q0|${e.name}|$t9", oldTier(q, k), tier(q, k))
        }
    }

    @Test fun score_gleichAlt() {
        for (e in entries) for (t9 in listOf(false, true)) for (q0 in queries) {
            val q = buildKey(q0, t9).s
            assertEquals("$q0|${e.name}|$t9", oldScore(e, q, t9), score(e, q, t9))
        }
    }

    @Test fun suche_bricht_ab() {
        var n = 0
        val r = runCatching { search(entries, "ca", false, checkCancel = { if (++n == 3) throw IllegalStateException("abbruch") }) }
        assertTrue(r.exceptionOrNull() is IllegalStateException)
    }
}
