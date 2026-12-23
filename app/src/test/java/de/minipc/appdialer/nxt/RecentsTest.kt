package de.minipc.appdialer.nxt

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentsTest {
    @Test fun standard_istSichtbar() = assertFalse(emptyPreferences().toSettings().hideFromRecents)

    @Test fun gesetzterWert_wirdGelesen() {
        assertTrue(mutablePreferencesOf(K.hideFromRecents to true).toSettings().hideFromRecents)
        assertFalse(mutablePreferencesOf(K.hideFromRecents to false).toSettings().hideFromRecents)
    }
}
