package no.kilemann.mediavault.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile

/**
 * Enkel lesing av Office- og OpenDocument-filer uten eksterne biblioteker.
 * DOCX/PPTX/ODF/XLSX er ZIP-filer med XML inni; vi henter ut tekst og tabeller (ikke formatering).
 */
object OfficeText {

    /** Lager XML-parseren. I appen Androids egen; testene bytter den ut. */
    var parserFactory: () -> XmlPullParser = { Xml.newPullParser() }

    data class Sheet(val name: String, val rows: List<List<String>>)

    private fun parser(input: InputStream): XmlPullParser = parserFactory().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        setInput(input, null)
    }

    /**
     * Samler tekst. [textTags]: tekst inni disse tas med (null = all tekst).
     * [paraTags] gir linjeskift når de slutter, [tabTags]/[brTags] gir tab/linjeskift.
     */
    private fun collect(
        input: InputStream,
        textTags: Set<String>?,
        paraTags: Set<String>,
        tabTags: Set<String> = emptySet(),
        brTags: Set<String> = emptySet(),
        sb: StringBuilder = StringBuilder(),
    ): StringBuilder {
        val p = parser(input)
        var inText = 0
        while (true) {
            when (p.next()) {
                XmlPullParser.END_DOCUMENT -> return sb
                XmlPullParser.START_TAG -> when (p.name) {
                    in tabTags -> sb.append('\t')
                    in brTags -> sb.append('\n')
                    else -> if (textTags != null && p.name in textTags) inText++
                }
                XmlPullParser.TEXT -> if (textTags == null || inText > 0) sb.append(p.text)
                XmlPullParser.END_TAG -> when {
                    textTags != null && p.name in textTags -> inText--
                    p.name in paraTags -> sb.append('\n')
                }
            }
        }
    }

    fun docx(file: File): String = ZipFile(file).use { z ->
        val e = z.getEntry("word/document.xml") ?: return ""
        collect(z.getInputStream(e), setOf("w:t"), setOf("w:p"), setOf("w:tab"), setOf("w:br")).toString().trim()
    }

    fun pptx(file: File): String = ZipFile(file).use { z ->
        val rx = Regex("""ppt/slides/slide(\d+)\.xml""")
        val slides = z.entries().toList().mapNotNull { e -> rx.matchEntire(e.name)?.let { it.groupValues[1].toInt() to e } }
            .sortedBy { it.first }
        val sb = StringBuilder()
        for ((n, e) in slides) {
            sb.append("— Lysbilde ").append(n).append(" —\n")
            collect(z.getInputStream(e), setOf("a:t"), setOf("a:p"), brTags = setOf("a:br"), sb = sb)
            sb.append('\n')
        }
        sb.toString().trim()
    }

    fun odf(file: File): String = ZipFile(file).use { z ->
        val e = z.getEntry("content.xml") ?: return ""
        collect(
            z.getInputStream(e), null, setOf("text:p", "text:h"),
            tabTags = setOf("text:tab"), brTags = setOf("text:line-break"),
        ).toString().trim()
    }

    private fun colIndex(ref: String): Int {
        var n = 0
        for (ch in ref) {
            if (!ch.isLetter()) break
            n = n * 26 + (ch.uppercaseChar() - 'A' + 1)
        }
        return (n - 1).coerceAtLeast(0)
    }

    fun xlsx(file: File, maxRows: Int = 1000, maxCols: Int = 40): List<Sheet> = ZipFile(file).use { z ->
        // Delte tekster
        val shared = ArrayList<String>()
        z.getEntry("xl/sharedStrings.xml")?.let { e ->
            val p = parser(z.getInputStream(e))
            var cur: StringBuilder? = null
            var inT = false
            loop@ while (true) {
                when (p.next()) {
                    XmlPullParser.END_DOCUMENT -> break@loop
                    XmlPullParser.START_TAG -> when (p.name) {
                        "si" -> cur = StringBuilder()
                        "t" -> inT = true
                    }
                    XmlPullParser.TEXT -> if (inT) cur?.append(p.text)
                    XmlPullParser.END_TAG -> when (p.name) {
                        "t" -> inT = false
                        "si" -> { shared += cur?.toString().orEmpty(); cur = null }
                    }
                }
            }
        }
        // Arknavn i rekkefølge
        val names = ArrayList<String>()
        z.getEntry("xl/workbook.xml")?.let { e ->
            val p = parser(z.getInputStream(e))
            while (true) {
                val ev = p.next()
                if (ev == XmlPullParser.END_DOCUMENT) break
                if (ev == XmlPullParser.START_TAG && p.name == "sheet") names += p.getAttributeValue(null, "name") ?: ""
            }
        }
        val rx = Regex("""xl/worksheets/sheet(\d+)\.xml""")
        val sheets = z.entries().toList().mapNotNull { e -> rx.matchEntire(e.name)?.let { it.groupValues[1].toInt() to e } }
            .sortedBy { it.first }
        sheets.mapIndexed { i, (n, e) ->
            val rows = ArrayList<List<String>>()
            val p = parser(z.getInputStream(e))
            var row: MutableMap<Int, String>? = null
            var col = 0
            var type: String? = null
            var inV = false
            val value = StringBuilder()
            loop@ while (rows.size < maxRows) {
                when (p.next()) {
                    XmlPullParser.END_DOCUMENT -> break@loop
                    XmlPullParser.START_TAG -> when (p.name) {
                        "row" -> row = HashMap()
                        "c" -> {
                            col = colIndex(p.getAttributeValue(null, "r") ?: "A")
                            type = p.getAttributeValue(null, "t")
                            value.setLength(0)
                        }
                        "v", "t" -> inV = true
                    }
                    XmlPullParser.TEXT -> if (inV) value.append(p.text)
                    XmlPullParser.END_TAG -> when (p.name) {
                        "v", "t" -> inV = false
                        "c" -> if (col < maxCols) {
                            val raw = value.toString()
                            row?.set(col, when (type) {
                                "s" -> shared.getOrElse(raw.toIntOrNull() ?: -1) { raw }
                                "b" -> if (raw == "1") "SANN" else "USANN"
                                else -> raw
                            })
                        }
                        "row" -> {
                            val r = row ?: emptyMap()
                            val width = (r.keys.maxOrNull() ?: -1) + 1
                            rows += List(width) { r[it] ?: "" }
                            row = null
                        }
                    }
                }
            }
            Sheet(names.getOrNull(i)?.takeIf { it.isNotBlank() } ?: "Ark $n", rows)
        }
    }
}
