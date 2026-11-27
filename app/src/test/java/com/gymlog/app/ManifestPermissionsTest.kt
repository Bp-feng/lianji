package com.gymlog.app

import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

/**
 * Guards the privacy stance: no Bluetooth, location or contacts. INTERNET is allowed only
 * for the optional cloud sync (off until the user signs in). Unit tests run with the module
 * dir (`app/`) as the working directory.
 */
class ManifestPermissionsTest {

    @Test
    fun `manifest declares no bluetooth, location or contacts permission`() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertFalse(
            "no location permission may be requested",
            Regex("""android\.permission\.ACCESS_(FINE|COARSE|BACKGROUND)_LOCATION""").containsMatchIn(manifest),
        )
        assertFalse("no contacts permission may be requested", manifest.contains("android.permission.READ_CONTACTS"))
        assertFalse(
            "no BLUETOOTH* permission may be requested",
            Regex("android\\.permission\\.BLUETOOTH").containsMatchIn(manifest),
        )
    }
}
