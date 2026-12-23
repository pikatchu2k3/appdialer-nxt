# AppDialer NXT

**English** · [Deutsch](#deutsch)

A T9 search launcher for apps and contacts. It opens as a small overlay: start typing on the keypad, results
appear instantly, tap one to open the app or dial the contact. No trackers, no ads, no network.

## Privacy

- No analytics, no crash reporting, no Firebase or Google Play services
- **No `INTERNET` permission**
- `READ_CONTACTS` (optional, only for contact search)
- `REQUEST_DELETE_PACKAGES` (only to open the system uninstall dialog; you always confirm there)
- Notification access (optional, off by default, only for notification dots)

## Features

- **Search:** apps (name and package name) and optionally contacts (name and number), live while typing,
  handles umlauts and diacritics, forgives one typo
- **Ranking:** exact, word prefix, prefix, substring, fuzzy; your own usage breaks ties; favorites on top,
  entries can be hidden
- **Two keyboards:** T9 keypad or QWERTZ/QWERTY; type a number and call it (opens the dialer)
- **Overlay window:** position, width, number of rows and key size are adjustable; the keyboard stays in place
  while you type
- **Keyboard themes:** gallery with live previews, light and dark, custom accent color
- **Gestures and shortcuts:** configurable swipes on the keypad, long press a key to open an assigned app
- **Extras:** icon packs, two widgets, key popups and tap effects (off by default), settings backup to a file,
  optional default assistant, disabled apps via App Ops Shizuku
- **Languages:** English, German, Spanish, French, Hindi, Japanese, Portuguese (Brazil), Russian,
  Chinese (Simplified)

![Keyboard themes](docs/tastatur-themen-v0.15.png)

## Build

JDK 17 or 21 and the Android SDK (platform 36). minSdk 26, targetSdk 35.

```bash
./gradlew assembleRelease          # unsigned release APK (this is what F-Droid builds)
./gradlew testDebugUnitTest        # unit tests
```

A signed release needs your own key: set `APPDIALER_KEYSTORE`, `APPDIALER_KEYSTORE_PASSWORD`,
`APPDIALER_KEY_ALIAS` and add `-PreleaseSigned=true`.

## Signature

From 0.15.1 on, release APKs are signed with a dedicated release key. Earlier versions were signed with a debug
key and cannot be updated in place: export your settings, uninstall, install the new APK, import.

Certificate SHA-256: `0d09deaf2dd20391ae19c5eff29d83f7564fc8d925126f2f87ec1043d00a55e7`

## License

[GPL-3.0-only](LICENSE)

---

# Deutsch

[English](#appdialer-nxt) · **Deutsch**

Eine T9-Suche für Apps und Kontakte. Sie öffnet sich als kleines Overlay: auf dem Tastenfeld lostippen, Treffer
erscheinen sofort, antippen startet die App oder wählt den Kontakt. Keine Tracker, keine Werbung, kein Netzwerk.

## Datenschutz

- Keine Analytics, kein Crash-Reporting, kein Firebase, keine Google-Play-Dienste
- **Keine `INTERNET`-Berechtigung**
- `READ_CONTACTS` (optional, nur für die Kontaktsuche)
- `REQUEST_DELETE_PACKAGES` (nur um den System-Dialog zum Deinstallieren zu öffnen; bestätigt wird immer dort)
- Benachrichtigungszugriff (optional, standardmäßig aus, nur für Benachrichtigungspunkte)

## Funktionen

- **Suche:** Apps (Name und Paketname), wahlweise Kontakte (Name und Nummer), Treffer schon beim Tippen,
  Umlaute und Diakritika korrekt, ein Tippfehler wird verziehen
- **Ranking:** exakt, Wortanfang, Präfix, Teilstring, Fuzzy; bei Gleichstand zählt die eigene Nutzung;
  Favoriten oben, Einträge ausblendbar
- **Zwei Tastaturen:** T9-Ziffernblock oder QWERTZ/QWERTY; Nummer tippen und anrufen (öffnet die Telefon-App)
- **Overlay-Fenster:** Position, Breite, Zeilenzahl und Tastengröße einstellbar; die Tastatur bleibt beim Tippen
  an ihrem Platz
- **Tastatur-Themen:** Galerie mit echter Vorschau, hell und dunkel, eigene Akzentfarbe
- **Gesten und Schnellzugriff:** frei belegbare Wischgesten, Langdruck auf eine Taste öffnet die zugewiesene App
- **Extras:** Icon-Packs, zwei Widgets, Tasten-Popups und Antipp-Effekte (standardmäßig aus), Einstellungen als
  Datei sichern, optional Standard-Assistent, deaktivierte Apps über App Ops Shizuku
- **Sprachen:** Englisch, Deutsch, Spanisch, Französisch, Hindi, Japanisch, Portugiesisch (Brasilien),
  Russisch, Chinesisch (vereinfacht)

## Bauen

JDK 17 oder 21 und das Android-SDK (Plattform 36). minSdk 26, targetSdk 35.

```bash
./gradlew assembleRelease          # unsignierte Release-APK (so baut F-Droid)
./gradlew testDebugUnitTest        # Unit-Tests
```

Für eine signierte Release-APK braucht es einen eigenen Schlüssel: `APPDIALER_KEYSTORE`,
`APPDIALER_KEYSTORE_PASSWORD`, `APPDIALER_KEY_ALIAS` setzen und `-PreleaseSigned=true` anhängen.

## Signatur

Ab 0.15.1 sind Release-APKs mit einem eigenen Release-Schlüssel signiert. Frühere Versionen trugen einen
Debug-Schlüssel und lassen sich nicht darüber aktualisieren: Einstellungen exportieren, deinstallieren, neue APK
installieren, importieren.

SHA-256 des Zertifikats: `0d09deaf2dd20391ae19c5eff29d83f7564fc8d925126f2f87ec1043d00a55e7`

## Lizenz

[GPL-3.0-only](LICENSE)
