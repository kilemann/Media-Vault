package no.kilemann.mediavault.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RemoteNamesTest {

    @Test fun ledigNavnBeholdes() {
        assertEquals("bilde.jpg", RemoteNames.freeName("bilde.jpg") { false })
    }

    @Test fun overskriverAldri_finnerNesteLedige() {
        val finnes = setOf("bilde.jpg", "bilde (2).jpg", "bilde (3).jpg")
        assertEquals("bilde (4).jpg", RemoteNames.freeName("bilde.jpg") { it in finnes })
    }

    @Test fun utenEndelseOgMedFlerePunktum() {
        assertEquals("README (2)", RemoteNames.freeName("README") { it == "README" })
        assertEquals("backup.tar (2).gz", RemoteNames.freeName("backup.tar.gz") { it == "backup.tar.gz" })
        assertEquals(".bashrc (2)", RemoteNames.freeName(".bashrc") { it == ".bashrc" })
    }

    @Test fun mappeMedPunktumFaarNummerPaaSlutten() {
        assertEquals("Ferie.2025 (2)", RemoteNames.freeName("Ferie.2025", isDir = true) { it == "Ferie.2025" })
        assertEquals("Ferie (3)", RemoteNames.freeName("Ferie", isDir = true) { it == "Ferie" || it == "Ferie (2)" })
    }

    @Test fun stier() {
        assertEquals("fil.jpg", RemoteNames.join("", "fil.jpg"))
        assertEquals("Bilder\\2026\\fil.jpg", RemoteNames.join("Bilder\\2026", "fil.jpg"))
        assertEquals("Bilder\\fil.jpg", RemoteNames.join("Bilder/", "fil.jpg"))
        assertEquals("Bilder", RemoteNames.parent("Bilder\\2026"))
        assertEquals("", RemoteNames.parent("Bilder"))
    }
}
