package io.github.lionblaze55.slipstick

import io.github.lionblaze55.slipstick.update.AppUpdater
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppUpdaterTest {
    @Test fun comparesVersionsByNumber() {
        assertTrue(AppUpdater.isNewer("v1.10.0", "1.9.2"))
        assertTrue(AppUpdater.isNewer("2.0", "1.9.9"))
        assertFalse(AppUpdater.isNewer("1.0.0", "1.0.0"))
        assertFalse(AppUpdater.isNewer("v1.0", "1.0.1"))
    }

    @Test fun tidiesReleaseNotes() {
        val md = "- A **new** thing with a\n  second line\n- See [the wiki](https://example.com)\n\n**Install:** download it"
        assertEquals("• A new thing with a second line\n• See the wiki", AppUpdater.cleanNotes(md))
    }
}
