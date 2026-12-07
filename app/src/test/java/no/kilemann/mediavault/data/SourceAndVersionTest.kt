package no.kilemann.mediavault.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceClassifierTest {

    private fun src(dir: String, name: String = "x.jpg", owner: String? = null) = SourceClassifier.classify(dir, name, owner)

    @Test fun kameraOgSkjermbilder() {
        assertEquals(Source.CAMERA, src("DCIM/Camera/"))
        assertEquals(Source.SCREENSHOTS, src("Pictures/Screenshots/"))
        // Samsung legger skjermbilder under DCIM – skal likevel bli skjermbilder, ikke kamera
        assertEquals(Source.SCREENSHOTS, src("DCIM/Screenshots/"))
        assertEquals(Source.SCREENSHOTS, src("Pictures/", "Screenshot_20261206.png"))
        assertEquals(Source.SCREEN_RECORDINGS, src("Movies/", "Screen_recording_20261206.mp4"))
    }

    @Test fun apperPaaMappe() {
        assertEquals(Source.WHATSAPP, src("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/"))
        assertEquals(Source.SNAPCHAT, src("Pictures/Snapchat/"))
        assertEquals(Source.TELEGRAM, src("Pictures/Telegram/"))
        assertEquals(Source.DOWNLOADS, src("Download/"))
    }

    @Test fun apperPaaEier() {
        assertEquals(Source.MESSENGER, src("Pictures/", owner = "com.facebook.orca"))
        assertEquals(Source.INSTAGRAM, src("Pictures/", owner = "com.instagram.android"))
        assertEquals(Source.CAMERA, src("Pictures/", owner = "com.google.android.GoogleCamera"))
    }

    @Test fun ukjent() {
        assertEquals(Source.OTHER, src("Pictures/Redigert/"))
    }
}

class VersionsTest {
    @Test fun nyere() {
        assertTrue(Versions.isNewer("0.10.0", "0.9.0"))   // tallsammenligning, ikke tekst
        assertTrue(Versions.isNewer("v1.0.0", "0.99.9"))
        assertTrue(Versions.isNewer("0.8.1", "0.8.0"))
        assertTrue(Versions.isNewer("1.0.1", "1.0"))
    }

    @Test fun ikkeNyere() {
        assertFalse(Versions.isNewer("0.9.0", "0.10.0"))
        assertFalse(Versions.isNewer("0.8.0", "0.8.0"))
        assertFalse(Versions.isNewer("1.0", "1.0.0"))
    }
}
