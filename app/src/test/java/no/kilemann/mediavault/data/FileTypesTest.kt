package no.kilemann.mediavault.data

import org.junit.Assert.assertEquals
import org.junit.Test

class FileTypesTest {

    private fun kind(name: String, mime: String = "") = FileTypes.kind(name, mime)

    @Test fun bilderOgVideoGjenkjennesPaaMime() {
        assertEquals(FileKind.IMAGE, kind("IMG_1.jpg", "image/jpeg"))
        assertEquals(FileKind.VIDEO, kind("klipp.mp4", "video/mp4"))
    }

    @Test fun dokumenter() {
        assertEquals(FileKind.PDF, kind("faktura.PDF"))
        assertEquals(FileKind.PDF, kind("uten-endelse", "application/pdf"))
        assertEquals(FileKind.DOCX, kind("rapport.docx"))
        assertEquals(FileKind.XLSX, kind("budsjett.xlsx"))
        assertEquals(FileKind.PPTX, kind("foredrag.pptx"))
        assertEquals(FileKind.ODF, kind("notat.odt"))
    }

    @Test fun tekstOgPlsKode() {
        assertEquals(FileKind.TEXT, kind("main.scl"))
        assertEquals(FileKind.TEXT, kind("data.csv"))
        assertEquals(FileKind.TEXT, kind("ukjent", "text/plain"))
    }

    @Test fun arkiver() {
        assertEquals(FileKind.ZIP, kind("pakke.zip"))
        assertEquals(FileKind.ZIP, kind("lib.jar"))
        assertEquals(FileKind.TGZ, kind("backup.tar.gz"))
        assertEquals(FileKind.TGZ, kind("backup.tgz"))
        assertEquals(FileKind.TAR, kind("backup.tar"))
        assertEquals(FileKind.SEVENZ, kind("bilder.7z"))
        assertEquals(FileKind.RAR, kind("gammel.rar"))
    }

    @Test fun lydOgApk() {
        assertEquals(FileKind.AUDIO, kind("sang.flac"))
        assertEquals(FileKind.AUDIO, kind("opptak", "audio/ogg"))
        assertEquals(FileKind.APK, kind("app.apk"))
    }

    @Test fun ukjentBlirAnnet() {
        assertEquals(FileKind.OTHER, kind("noe.xyz"))
        assertEquals(FileCategory.OTHER, FileTypes.category(FileKind.OTHER, "noe.xyz"))
    }

    @Test fun kategorier() {
        assertEquals(FileCategory.DOCUMENTS, FileTypes.category(FileKind.PDF, "a.pdf"))
        assertEquals(FileCategory.DOCUMENTS, FileTypes.category(FileKind.OTHER, "gammel.doc"))
        assertEquals(FileCategory.ARCHIVES, FileTypes.category(FileKind.OTHER, "fil.bz2"))
        assertEquals(FileCategory.ARCHIVES, FileTypes.category(FileKind.RAR, "a.rar"))
        assertEquals(FileCategory.AUDIO, FileTypes.category(FileKind.AUDIO, "a.mp3"))
        assertEquals(FileCategory.APK, FileTypes.category(FileKind.APK, "a.apk"))
        assertEquals(FileCategory.IMAGES, FileTypes.category(FileKind.IMAGE, "a.jpg"))
        assertEquals(FileCategory.VIDEOS, FileTypes.category(FileKind.VIDEO, "a.mp4"))
    }

    @Test fun endelse() {
        assertEquals("gz", FileTypes.ext("a.tar.GZ"))
        assertEquals("", FileTypes.ext("Makefile"))
    }
}
