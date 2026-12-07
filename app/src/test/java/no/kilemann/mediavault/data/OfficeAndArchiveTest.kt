package no.kilemann.mediavault.data

import kotlinx.coroutines.runBlocking
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.kxml2.io.KXmlParser
import java.io.File
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Lager en ZIP-fil med gitte filer (navn → innhold). Office-filer er ZIP-filer med XML inni. */
private fun zip(file: File, entries: Map<String, String>): File {
    ZipOutputStream(file.outputStream()).use { z ->
        for ((name, body) in entries) {
            z.putNextEntry(ZipEntry(name))
            z.write(body.toByteArray())
            z.closeEntry()
        }
    }
    return file
}

class OfficeTextTest {

    companion object {
        @JvmStatic @BeforeClass fun setup() {
            // Androids XML-parser finnes ikke i JVM-tester; kXML har samme API
            OfficeText.parserFactory = { KXmlParser() }
        }
    }

    @get:Rule val tmp = TemporaryFolder()

    @Test fun docxGirAvsnittOgTab() {
        val f = zip(tmp.newFile("a.docx"), mapOf(
            "word/document.xml" to """<?xml version="1.0"?>
                <w:document xmlns:w="w"><w:body>
                  <w:p><w:r><w:t>Hei</w:t></w:r><w:r><w:t xml:space="preserve"> verden</w:t></w:r></w:p>
                  <w:p><w:r><w:t>A</w:t><w:tab/><w:t>B</w:t></w:r></w:p>
                </w:body></w:document>""",
        ))
        assertEquals("Hei verden\nA\tB", OfficeText.docx(f))
    }

    @Test fun pptxSorterterLysbilderNumerisk() {
        val f = zip(tmp.newFile("a.pptx"), mapOf(
            "ppt/slides/slide10.xml" to """<p:sld xmlns:p="p" xmlns:a="a"><a:p><a:r><a:t>Ti</a:t></a:r></a:p></p:sld>""",
            "ppt/slides/slide2.xml" to """<p:sld xmlns:p="p" xmlns:a="a"><a:p><a:r><a:t>To</a:t></a:r></a:p></p:sld>""",
        ))
        val text = OfficeText.pptx(f)
        assertTrue(text, text.indexOf("To") < text.indexOf("Ti"))
        assertTrue(text.contains("Lysbilde 2"))
    }

    @Test fun xlsxDelteTeksterTallBoolOgHull() {
        val f = zip(tmp.newFile("a.xlsx"), mapOf(
            "xl/sharedStrings.xml" to """<sst><si><t>Navn</t></si><si><r><t>Ol</t></r><r><t>a</t></r></si></sst>""",
            "xl/workbook.xml" to """<workbook><sheets><sheet name="Budsjett" sheetId="1"/></sheets></workbook>""",
            "xl/worksheets/sheet1.xml" to """<worksheet><sheetData>
                <row r="1"><c r="A1" t="s"><v>0</v></c><c r="C1"><v>42.5</v></c></row>
                <row r="2"><c r="A2" t="s"><v>1</v></c><c r="B2" t="b"><v>1</v></c><c r="C2" t="inlineStr"><is><t>inline</t></is></c></row>
                </sheetData></worksheet>""",
        ))
        val sheets = OfficeText.xlsx(f)
        assertEquals(1, sheets.size)
        assertEquals("Budsjett", sheets[0].name)
        assertEquals(listOf("Navn", "", "42.5"), sheets[0].rows[0])   // tom celle B1 beholdes som hull
        assertEquals(listOf("Ola", "SANN", "inline"), sheets[0].rows[1])
    }

    @Test fun odtTarMedAllTekst() {
        val f = zip(tmp.newFile("a.odt"), mapOf(
            "content.xml" to """<office:document-content xmlns:office="o" xmlns:text="t"><office:body><office:text>
                <text:h>Tittel</text:h><text:p>Linje <text:span>med span</text:span></text:p>
                </office:text></office:body></office:document-content>""",
        ))
        val lines = OfficeText.odf(f).lines().map { it.trim() }.filter { it.isNotEmpty() }
        assertEquals(listOf("Tittel", "Linje med span"), lines)
    }
}

class ArchiveReaderTest {

    @get:Rule val tmp = TemporaryFolder()

    @Test fun listerZip() {
        val f = zip(tmp.newFile("a.zip"), mapOf("mappe/" to "", "mappe/fil.txt" to "hei", "rot.txt" to "x"))
        val names = ArchiveReader.list(f, FileKind.ZIP).map { it.name }
        assertEquals(listOf("mappe/", "mappe/fil.txt", "rot.txt"), names)
    }

    @Test fun listerTarGz() {
        val f = tmp.newFile("a.tar.gz")
        TarArchiveOutputStream(GZIPOutputStream(f.outputStream())).use { t ->
            val data = "innhold".toByteArray()
            t.putArchiveEntry(TarArchiveEntry("dok/notat.txt").apply { size = data.size.toLong() })
            t.write(data)
            t.closeArchiveEntry()
        }
        val e = ArchiveReader.list(f, FileKind.TGZ)
        assertEquals("dok/notat.txt", e.single().name)
        assertEquals(7L, e.single().size)
    }

    @Test fun pakkerUtTilNyMappeUtenAaRoreArkivet() = runBlocking {
        val dir = tmp.newFolder("nedlast")
        val f = zip(File(dir, "bilder.zip"), mapOf("a/b.txt" to "hei"))
        val before = f.readBytes()
        File(dir, "bilder").mkdirs()   // finnes fra før → ny mappe skal få nytt navn
        val res = ArchiveReader.extract(f, FileKind.ZIP) {}
        assertEquals("bilder (2)", res.dir.name)
        assertEquals("hei", File(res.dir, "a/b.txt").readText())
        assertTrue(before.contentEquals(f.readBytes()))   // arkivet er urørt
    }

    @Test fun zipSlipBlokkeres() = runBlocking {
        val dir = tmp.newFolder("trygg")
        val f = zip(File(dir, "ond.zip"), mapOf("../../utenfor.txt" to "hack", "ok.txt" to "ok"))
        val res = ArchiveReader.extract(f, FileKind.ZIP) {}
        assertFalse(File(tmp.root, "utenfor.txt").exists())
        assertFalse(File(dir.parentFile, "utenfor.txt").exists())
        assertEquals(listOf("ok.txt"), res.files.map { File(it).name })
    }
}
