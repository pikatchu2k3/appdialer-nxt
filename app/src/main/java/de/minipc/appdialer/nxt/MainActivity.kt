package de.minipc.appdialer.nxt

import androidx.compose.runtime.getValue
import android.content.Intent
import android.graphics.Color as AColor
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material.icons.filled.Build
import kotlin.math.roundToInt
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch


class MainActivity : ComponentActivity() {
    private val vm by lazy { ViewModelProvider(this)[MainVm::class.java] }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Schwebendes Fenster (Thema) trotzdem bildschirmgross: Abdunkeln, Tippen ausserhalb der Karte
        // und der Vollbildmodus laufen dann alle in Compose bzw. ueber FLAG_DIM_BEHIND.
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        setContent { App(vm, onDark = ::barStyle, onDim = ::dim, onBlur = ::blur, onClose = ::finish) }
        if (savedInstanceState == null) handle(intent)   // Kaltstart per ASSIST/Verknuepfung/App Action
    }

    /** Jeder Aufruf (Launcher, ASSIST, SEARCH_LONG_PRESS, Verknuepfung, App Action) oeffnet die Suche, ggf. vorbefuellt. */
    private fun handle(i: Intent?) {
        val r = runCatching { launchRequest(i?.getStringExtra(EXTRA_MODE), i?.getStringExtra(EXTRA_FEATURE)) }
            .getOrDefault(LaunchRequest())
        vm.screen = Screen.MAIN
        vm.only.value = r.only
        vm.query.value = r.query
        // Kontakte-Verknuepfung bei ausgeschalteter Kontaktsuche: in die Einstellungen statt einer leeren Suche
        if (r.only == Kind.CONTACT) lifecycleScope.launch {
            if (!(dataStore.data.first().toSettings().searchContacts && hasContactsPermission(this@MainActivity))) {
                vm.only.value = null
                vm.openSettings(SettingsPage.SUCHE)
                Toast.makeText(this@MainActivity, R.string.toast_contacts_off, Toast.LENGTH_LONG).show()
            }
        }
    }

    /** v0.14: Unschaerfe hinter dem Fenster (Android 12+, nur wenn das System Fenster-Unschaerfe erlaubt). */
    private fun blur(percent: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val on = percent > 0 && windowManager.isCrossWindowBlurEnabled
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        window.attributes = window.attributes.apply {
            blurBehindRadius = if (on) (percent / 100f * MAX_BLUR_DP * resources.displayMetrics.density).roundToInt() else 0
        }
    }

    private fun dim(on: Boolean) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    }

    private fun barStyle(dark: Boolean) {
        val t = AColor.TRANSPARENT
        val style = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)
        enableEdgeToEdge(style, style)
    }

    override fun onStart() {
        super.onStart()
        vm.session++   // Kachelreihen wieder beim ersten Eintrag beginnen lassen (zuletzt genutzt = links sichtbar)
        lifecycleScope.launch { setHideFromRecents(dataStore.data.first().toSettings().hideFromRecents) }
    }

    // onResume statt onStart: schwebende System-Dialoge (Deinstallieren, Berechtigungen) pausieren nur, ohne onStop/onStart
    override fun onResume() {
        super.onResume()
        vm.rebuild(ifChanged = true)   // neue/entfernte Apps und Kontakte; im Hintergrund, nur bei Aenderung
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    /** Hardware-/adb-Tastatur tippt direkt in die Suche (keine System-Tastatur noetig). */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (vm.screen == Screen.MAIN && event.action == KeyEvent.ACTION_DOWN) {
            val ch = event.unicodeChar
            when {
                event.keyCode == KeyEvent.KEYCODE_DEL -> { vm.backspace(); return true }
                event.keyCode == KeyEvent.KEYCODE_ENTER -> {
                    vm.results.value.firstOrNull()?.let { vm.open(this, it) }; return true
                }
                ch > 0 && !Character.isISOControl(ch) -> { vm.type(ch.toChar()); return true }
            }
        }
        return super.dispatchKeyEvent(event)
    }
}

