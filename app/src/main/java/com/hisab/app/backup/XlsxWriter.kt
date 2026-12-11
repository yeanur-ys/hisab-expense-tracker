package com.hisab.app.backup

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * A minimal Excel (.xlsx) writer: text and number cells, fonts, fills, borders, alignment,
 * wrapping, number formats, merged cells and column widths. An .xlsx file is a zip of XML
 * documents, so no library is needed. Opens in Excel, Google Sheets, Numbers and LibreOffice.
 */
object XlsxWriter {

    enum class Align(val xml: String?) { GENERAL(null), LEFT("left"), CENTER("center"), RIGHT("right") }

    /** How a cell looks. Colors are ARGB hex like "FF2E7D32". */
    data class Style(
        val bold: Boolean = false,
        val size: Double = 11.0,
        val color: String? = null,
        val fill: String? = null,
        val border: Boolean = false,
        val align: Align = Align.GENERAL,
        val wrap: Boolean = false,
        /** Excel number format such as "#,##0"; null = General. */
        val numberFormat: String? = null,
    )

    sealed interface Cell {
        data class Text(val value: String, val style: Style = Style()) : Cell

        /** [value] is a plain decimal string like "1250.50", written exactly as given. */
        data class Number(val value: String, val style: Style = Style()) : Cell

        /** Draws borders/fill without content, e.g. inside a merged range. */
        data class Blank(val style: Style = Style()) : Cell
        data object Empty : Cell
    }

    class Sheet(val name: String, val columnWidths: List<Double>) {
        val rows = mutableListOf<List<Cell>>()
        /** Merged ranges like "A7:F7". */
        val merges = mutableListOf<String>()

        fun row(vararg cells: Cell) {
            rows += cells.toList()
        }

        fun blank() {
            rows += emptyList<Cell>()
        }

        /** Row number (1-based) the next [row] call will write. */
        val nextRow: Int get() = rows.size + 1
    }

    fun write(out: OutputStream, sheets: List<Sheet>) {
        require(sheets.isNotEmpty())
        val styles = StyleTable()
        // Index every style first so the sheets can refer to them.
        sheets.forEach { s -> s.rows.forEach { r -> r.forEach { c -> styleOf(c)?.let(styles::indexOf) } } }

        val zip = ZipOutputStream(out)
        fun put(path: String, xml: String) {
            zip.putNextEntry(ZipEntry(path))
            zip.write(xml.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        put("[Content_Types].xml", contentTypes(sheets.size))
        put("_rels/.rels", ROOT_RELS)
        put("xl/workbook.xml", workbook(sheets))
        put("xl/_rels/workbook.xml.rels", workbookRels(sheets.size))
        put("xl/styles.xml", styles.xml())
        sheets.forEachIndexed { i, sheet -> put("xl/worksheets/sheet${i + 1}.xml", sheetXml(sheet, styles)) }
        zip.finish()
    }

    /** 0 → A, 25 → Z, 26 → AA. */
    fun columnName(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val r = (n - 1) % 26
            sb.append('A' + r)
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    fun escape(text: String): String {
        val sb = StringBuilder(text.length)
        for (c in text) {
            when {
                c == '&' -> sb.append("&amp;")
                c == '<' -> sb.append("&lt;")
                c == '>' -> sb.append("&gt;")
                c == '"' -> sb.append("&quot;")
                // XML 1.0 forbids most control characters.
                c < ' ' && c != '\t' && c != '\n' && c != '\r' -> Unit
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun styleOf(cell: Cell): Style? = when (cell) {
        is Cell.Text -> cell.style
        is Cell.Number -> cell.style
        is Cell.Blank -> cell.style
        Cell.Empty -> null
    }

    private fun safeSheetName(name: String): String =
        name.replace(Regex("[\\[\\]:*?/\\\\]"), " ").take(31).ifBlank { "Sheet" }

    private fun sheetXml(sheet: Sheet, styles: StyleTable): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        if (sheet.columnWidths.isNotEmpty()) {
            sb.append("<cols>")
            sheet.columnWidths.forEachIndexed { i, w ->
                sb.append("""<col min="${i + 1}" max="${i + 1}" width="$w" customWidth="1"/>""")
            }
            sb.append("</cols>")
        }
        sb.append("<sheetData>")
        sheet.rows.forEachIndexed { r, cells ->
            val rowNumber = r + 1
            sb.append("""<row r="$rowNumber">""")
            cells.forEachIndexed { c, cell ->
                val ref = columnName(c) + rowNumber
                val s = styleOf(cell)?.let(styles::indexOf) ?: 0
                when (cell) {
                    is Cell.Text -> sb.append(
                        """<c r="$ref" t="inlineStr" s="$s"><is><t xml:space="preserve">${escape(cell.value)}</t></is></c>""",
                    )
                    is Cell.Number -> sb.append("""<c r="$ref" s="$s"><v>${escape(cell.value)}</v></c>""")
                    is Cell.Blank -> sb.append("""<c r="$ref" s="$s"/>""")
                    Cell.Empty -> Unit
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData>")
        if (sheet.merges.isNotEmpty()) {
            sb.append("""<mergeCells count="${sheet.merges.size}">""")
            sheet.merges.forEach { sb.append("""<mergeCell ref="$it"/>""") }
            sb.append("</mergeCells>")
        }
        sb.append("</worksheet>")
        return sb.toString()
    }

    /** Collects the distinct fonts, fills, borders and formats used, and writes styles.xml. */
    private class StyleTable {
        private val styles = LinkedHashMap<Style, Int>().apply { put(Style(), 0) }
        private val fonts = LinkedHashMap<Triple<Boolean, Double, String?>, Int>()
        private val fills = LinkedHashMap<String?, Int>()
        private val formats = LinkedHashMap<String, Int>()

        fun indexOf(style: Style): Int = styles.getOrPut(style) { styles.size }

        fun xml(): String {
            fonts.clear(); fills.clear(); formats.clear()
            fills[null] = 0
            fills["gray125"] = 1
            val xfs = styles.keys.map { st ->
                val fontId = fonts.getOrPut(Triple(st.bold, st.size, st.color)) { fonts.size }
                val fillId = if (st.fill == null) 0 else fills.getOrPut(st.fill) { fills.size }
                val fmtId = st.numberFormat?.let { formats.getOrPut(it) { 164 + formats.size } } ?: 0
                val borderId = if (st.border) 1 else 0
                val alignment = if (st.align.xml != null || st.wrap) {
                    "<alignment" + (st.align.xml?.let { " horizontal=\"$it\"" } ?: "") +
                        " vertical=\"center\"" + (if (st.wrap) " wrapText=\"1\"" else "") + "/>"
                } else {
                    ""
                }
                """<xf numFmtId="$fmtId" fontId="$fontId" fillId="$fillId" borderId="$borderId" xfId="0"""" +
                    """ applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1">$alignment</xf>"""
            }
            val sb = StringBuilder()
            sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            sb.append("""<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            if (formats.isNotEmpty()) {
                sb.append("""<numFmts count="${formats.size}">""")
                formats.forEach { (code, id) -> sb.append("""<numFmt numFmtId="$id" formatCode="${escape(code)}"/>""") }
                sb.append("</numFmts>")
            }
            sb.append("""<fonts count="${fonts.size}">""")
            fonts.keys.forEach { (bold, size, color) ->
                sb.append("<font>")
                if (bold) sb.append("<b/>")
                sb.append("""<sz val="$size"/>""")
                if (color != null) sb.append("""<color rgb="$color"/>""")
                sb.append("""<name val="Calibri"/></font>""")
            }
            sb.append("</fonts>")
            sb.append("""<fills count="${fills.size}">""")
            sb.append("""<fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill>""")
            fills.keys.drop(2).forEach { color ->
                sb.append("""<fill><patternFill patternType="solid"><fgColor rgb="$color"/><bgColor indexed="64"/></patternFill></fill>""")
            }
            sb.append("</fills>")
            val side = """style="thin"><color rgb="FF3C4043"/>"""
            sb.append("""<borders count="2"><border><left/><right/><top/><bottom/><diagonal/></border>""")
            sb.append("""<border><left $side</left><right $side</right><top $side</top><bottom $side</bottom><diagonal/></border></borders>""")
            sb.append("""<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""")
            sb.append("""<cellXfs count="${xfs.size}">""")
            xfs.forEach { sb.append(it) }
            sb.append("</cellXfs>")
            sb.append("""<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>""")
            sb.append("</styleSheet>")
            return sb.toString()
        }
    }

    private fun workbook(sheets: List<Sheet>): String {
        val list = sheets.mapIndexed { i, s ->
            """<sheet name="${escape(safeSheetName(s.name))}" sheetId="${i + 1}" r:id="rId${i + 1}"/>"""
        }.joinToString("")
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" """ +
            """xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>$list</sheets></workbook>"""
    }

    private fun workbookRels(count: Int): String {
        val sheets = (1..count).joinToString("") {
            """<Relationship Id="rId$it" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$it.xml"/>"""
        }
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">$sheets""" +
            """<Relationship Id="rId${count + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""" +
            "</Relationships>"
    }

    private fun contentTypes(count: Int): String {
        val sheets = (1..count).joinToString("") {
            """<Override PartName="/xl/worksheets/sheet$it.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
        }
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
            """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
            """<Default Extension="xml" ContentType="application/xml"/>""" +
            """<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""" +
            """<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
            sheets + "</Types>"
    }

    private const val ROOT_RELS =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            "</Relationships>"
}
