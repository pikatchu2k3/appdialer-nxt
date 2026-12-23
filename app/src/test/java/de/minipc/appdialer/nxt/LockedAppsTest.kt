package de.minipc.appdialer.nxt

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wann geht ein Start ueber App Ops Shizuku statt direkt? */
class LockedAppsTest {
    @Test fun eingefroreneApp_mitSchalterUndAppOps_gehtUeberAppOps() =
        assertTrue(viaAppOps(Kind.APP, suspended = true, enabled = true, appOpsInstalled = true))

    @Test fun nichtEingefroren_startetDirekt() =
        assertFalse(viaAppOps(Kind.APP, suspended = false, enabled = true, appOpsInstalled = true))

    @Test fun schalterAus_startetDirekt() =
        assertFalse(viaAppOps(Kind.APP, suspended = true, enabled = false, appOpsInstalled = true))

    @Test fun ohneAppOps_startetDirekt() =
        assertFalse(viaAppOps(Kind.APP, suspended = true, enabled = true, appOpsInstalled = false))

    @Test fun kontakteUndAnrufe_nie() {
        assertFalse(viaAppOps(Kind.CONTACT, suspended = true, enabled = true, appOpsInstalled = true))
        assertFalse(viaAppOps(Kind.CALL, suspended = true, enabled = true, appOpsInstalled = true))
    }

    @Test fun standard_istEingeschaltet() = assertTrue(Settings().openLocked)

    // ---- deaktivierte Apps in der Liste ----
    @Test fun deaktivierteApp_mitNormalemIcon_wirdGezeigt() {
        assertTrue(showsAsDisabled(appEnabled = false, componentSetting = 0, manifestEnabled = true))
        assertTrue(showsAsDisabled(appEnabled = false, componentSetting = 1, manifestEnabled = false))
    }

    @Test fun einzelnAbgeschaltetesIcon_bleibtDraussen() {
        // App aktiv, nur das Icon aus (z. B. ausgeblendetes Zweit-Icon): keine "deaktivierte App"
        assertFalse(showsAsDisabled(appEnabled = true, componentSetting = 2, manifestEnabled = true))
        assertFalse(showsAsDisabled(appEnabled = true, componentSetting = 0, manifestEnabled = false))
        // App deaktiviert UND Icon zusaetzlich aus: auch nicht
        assertFalse(showsAsDisabled(appEnabled = false, componentSetting = 2, manifestEnabled = true))
        assertFalse(showsAsDisabled(appEnabled = false, componentSetting = 0, manifestEnabled = false))
    }

    @Test fun deaktivierteNurZeigen_wennSieSichOeffnenLassen() {
        assertTrue(listDisabled(Settings(), appOpsInstalled = true))
        assertFalse(listDisabled(Settings(), appOpsInstalled = false))
        assertFalse(listDisabled(Settings(openLocked = false), appOpsInstalled = true))
        assertFalse(listDisabled(Settings(showDisabled = false), appOpsInstalled = true))
    }

    @Test fun deaktivierteApps_bekommenKeineDynamischeVerknuepfung() {
        val on = Entry("a:on/.M", Kind.APP, "on", pkg = "on", cls = ".M")
        val off = Entry("a:off/.M", Kind.APP, "off", pkg = "off", cls = ".M", disabled = true)
        val usage = mapOf(on.key to Usage(1, 1), off.key to Usage(9, 9))
        assertTrue(frequentEntries(listOf(on, off), usage, emptySet(), 5) == listOf(on))
    }
}
