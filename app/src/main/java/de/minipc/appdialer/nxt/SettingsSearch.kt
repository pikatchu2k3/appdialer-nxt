package de.minipc.appdialer.nxt

// v0.15: Suche in den Einstellungen. Die Logik ist reines Kotlin (SettingsSearchTest) und nutzt dieselben
// Bausteine wie die App-Suche (buildKey/tier): Umlaute egal, Wortanfaenge zuerst, ein Tippfehler im Titel erlaubt.

/** Ein Eintrag im Katalog. [title], [summary] und [category] kommen zur Laufzeit aus den String-Ressourcen. */
data class SettingHit(val id: Int, val title: String, val summary: String, val category: String)

/**
 * Rang eines Eintrags fuer [query] (kleiner = besser), -1 = kein Treffer. Jedes Wort der Anfrage muss passen:
 * im Titel (Rang 0-4 wie in der App-Suche, inkl. Tippfehler), sonst in der Beschreibung oder im Kategorienamen
 * (nur exakte Teilstuecke, Rang 5+ bzw. 10+ - ein Tippfehler dort braechte zu viel Rauschen).
 */
fun settingScore(h: SettingHit, query: String): Int {
    val words = query.split(' ', '\t', '-', '/').map { buildKey(it, t9 = false).s }.filter { it.isNotEmpty() }
    if (words.isEmpty()) return -1
    val title = buildKey(h.title, false); val summary = buildKey(h.summary, false); val cat = buildKey(h.category, false)
    var total = 0
    for (w in words) {
        val t = tier(w, title)
        val s = tier(w, summary).takeIf { it in 0..3 }
        val c = tier(w, cat).takeIf { it in 0..3 }
        total += when {
            t >= 0 -> t
            s != null -> 5 + s
            c != null -> 10 + c
            else -> return -1
        }
    }
    return total
}

/** Treffer sortiert: bester Rang zuerst, bei Gleichstand alphabetisch. Leere Anfrage = keine Treffer. */
fun searchSettings(hits: List<SettingHit>, query: String): List<SettingHit> =
    hits.mapNotNull { h -> settingScore(h, query).takeIf { it >= 0 }?.let { h to it } }
        .sortedWith(compareBy<Pair<SettingHit, Int>> { it.second }.thenBy { it.first.title.lowercase() })
        .map { it.first }

/** Wohin ein Treffer fuehrt: Kategorie, optional eine Unterseite (Gesten, ...) und [key] = LazyColumn-Key der Zeile ("" = keine). */
class SettingRef(val title: Int, val summary: Int, val page: SettingsPage, val screen: Screen? = null, val key: String = "")

/** Alle durchsuchbaren Einstellungen. Neue Einstellung = hier eine Zeile ergaenzen (Test prueft Eindeutigkeit). */
val SETTINGS_CATALOG = listOf(
    // Suche
    SettingRef(R.string.assistant, R.string.assistant_summary_off, SettingsPage.SUCHE, key = "assistant"),
    SettingRef(R.string.assistant_settings, R.string.assistant_settings_summary, SettingsPage.SUCHE, key = "assistant_settings"),
    SettingRef(R.string.search_apps, R.string.search_apps_summary, SettingsPage.SUCHE, key = "search_apps"),
    SettingRef(R.string.search_contacts, R.string.search_contacts_summary, SettingsPage.SUCHE, key = "search_contacts"),
    SettingRef(R.string.open_locked, R.string.open_locked_summary, SettingsPage.SUCHE, key = "open_locked"),
    SettingRef(R.string.show_disabled, R.string.show_disabled_summary, SettingsPage.SUCHE, key = "show_disabled"),
    SettingRef(R.string.search_shortcuts, R.string.search_shortcuts_summary, SettingsPage.SUCHE, key = "search_shortcuts"),
    SettingRef(R.string.shortcuts_pick, R.string.shortcuts_intro, SettingsPage.SUCHE, Screen.SHORTCUTS, key = "shortcuts_pick"),
    SettingRef(R.string.sort, R.string.sort_frequent, SettingsPage.SUCHE, key = "sort"),
    SettingRef(R.string.typed_first, R.string.typed_first_summary, SettingsPage.SUCHE, key = "typed_first"),
    SettingRef(R.string.start_view, R.string.start_recent, SettingsPage.SUCHE, key = "start_view"),
    // Tastatur
    SettingRef(R.string.keyboard, R.string.keyboard_t9, SettingsPage.TASTATUR, key = "keyboard"),
    SettingRef(R.string.key_size, R.string.scale_normal, SettingsPage.TASTATUR, key = "key_size"),
    SettingRef(R.string.key_design, R.string.page_keyboard_summary, SettingsPage.TASTATUR, Screen.DESIGNS, key = "key_design"),
    SettingRef(R.string.frame_design, R.string.frame_design_summary, SettingsPage.TASTATUR, key = "frame_design"),
    SettingRef(R.string.accent, R.string.accent_other, SettingsPage.TASTATUR, key = "accent"),
    SettingRef(R.string.haptics, R.string.haptics_summary, SettingsPage.TASTATUR, key = "haptics"),
    SettingRef(R.string.gestures, R.string.gestures_intro, SettingsPage.TASTATUR, Screen.GESTURES, key = "gestures"),
    SettingRef(R.string.quick, R.string.quick_intro, SettingsPage.TASTATUR, Screen.QUICK, key = "quick"),
    // Fenster
    SettingRef(R.string.window_mode, R.string.window_compact, SettingsPage.FENSTER, key = "window_mode"),
    SettingRef(R.string.position, R.string.position_reset_summary, SettingsPage.FENSTER, key = "position"),
    SettingRef(R.string.position_reset, R.string.position_reset_summary, SettingsPage.FENSTER, key = "position_reset"),
    SettingRef(R.string.width, R.string.width_95, SettingsPage.FENSTER, key = "width"),
    SettingRef(R.string.rows, R.string.rows_one, SettingsPage.FENSTER, key = "rows"),
    SettingRef(R.string.results_layout, R.string.results_tiles, SettingsPage.FENSTER, key = "results_layout"),
    SettingRef(R.string.dim, R.string.dim_summary, SettingsPage.FENSTER, key = "dim"),
    SettingRef(R.string.blur, R.string.blur_summary, SettingsPage.FENSTER, key = "blur"),
    SettingRef(R.string.card_transparency, R.string.card_transparency_summary, SettingsPage.FENSTER, key = "card_transparency"),
    SettingRef(R.string.hide_from_recents, R.string.hide_from_recents_summary, SettingsPage.FENSTER, key = "hide_from_recents"),
    // Darstellung
    SettingRef(R.string.theme, R.string.theme_dark, SettingsPage.DARSTELLUNG, key = "theme"),
    SettingRef(R.string.palette, R.string.page_appearance_summary, SettingsPage.DARSTELLUNG, key = "palette"),
    SettingRef(R.string.dynamic_colors, R.string.dynamic_colors_summary, SettingsPage.DARSTELLUNG, key = "dynamic_colors"),
    SettingRef(R.string.tile_size, R.string.section_tiles, SettingsPage.DARSTELLUNG, key = "tile_size"),
    SettingRef(R.string.icon_shape, R.string.section_tiles, SettingsPage.DARSTELLUNG, key = "icon_shape"),
    SettingRef(R.string.notif_dots, R.string.notif_dots_summary, SettingsPage.DARSTELLUNG, key = "notif_dots"),
    SettingRef(R.string.icon_pack, R.string.icon_pack_choose, SettingsPage.DARSTELLUNG, key = "icon_pack"),
    // Popups & Effekte
    SettingRef(R.string.key_popup, R.string.key_popup_summary, SettingsPage.EFFEKTE, key = "key_popup"),
    SettingRef(R.string.icon_pop, R.string.page_effects_summary, SettingsPage.EFFEKTE, key = "icon_pop"),
    SettingRef(R.string.press_effect, R.string.page_effects_summary, SettingsPage.EFFEKTE, key = "press_effect"),
    SettingRef(R.string.colorful_popup, R.string.colorful_popup_summary, SettingsPage.EFFEKTE, key = "colorful_popup"),
    SettingRef(R.string.popup_transparency, R.string.popup_transparency_summary, SettingsPage.EFFEKTE, key = "popup_transparency"),
    // Widget
    SettingRef(R.string.widget_transparent, R.string.widget_transparent_summary, SettingsPage.WIDGET, key = "widget_transparent"),
    SettingRef(R.string.widget_search_bar, R.string.widget_search_bar_summary, SettingsPage.WIDGET, key = "widget_search_bar"),
    SettingRef(R.string.widget_variants, R.string.widget_variants_summary, SettingsPage.WIDGET, key = "widget_variants"),
    // Daten & Sicherung
    SettingRef(R.string.backup_export, R.string.backup_export_summary, SettingsPage.DATEN, key = "backup_export"),
    SettingRef(R.string.backup_import, R.string.backup_import_summary, SettingsPage.DATEN, key = "backup_import"),
    SettingRef(R.string.index_rebuild, R.string.section_index, SettingsPage.DATEN, key = "index_rebuild"),
    SettingRef(R.string.hidden_show, R.string.page_data_summary, SettingsPage.DATEN, Screen.HIDDEN, key = "hidden_show"),
)

/** Alle `item(key = ...)`-Zeilen der Einstellungsseiten (SettingsSearchTest gleicht sie mit dem Quelltext ab). */
val SETTING_ROW_KEYS: Set<String> = setOf(
    "accent",
    "assistant",
    "assistant_settings",
    "backup_export",
    "backup_import",
    "blur",
    "card_transparency",
    "colorful_popup",
    "dim",
    "dynamic_colors",
    "frame_design",
    "gestures",
    "haptics",
    "hidden_show",
    "hide_from_recents",
    "icon_pack",
    "icon_pop",
    "icon_shape",
    "index_rebuild",
    "key_design",
    "key_popup",
    "key_size",
    "keyboard",
    "notif_dots",
    "open_locked",
    "palette",
    "popup_transparency",
    "position",
    "position_reset",
    "press_effect",
    "quick",
    "results_layout",
    "rows",
    "search_apps",
    "search_contacts",
    "search_shortcuts",
    "shortcuts_pick",
    "show_disabled",
    "sort",
    "start_view",
    "theme",
    "tile_size",
    "typed_first",
    "widget_search_bar",
    "widget_transparent",
    "widget_variants",
    "width",
    "window_mode",
)
