package com.example.vocabapp.data

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/** 轻量 XLSX（.xlsx）解析：读取首个工作表，无需额外第三方依赖 */
object XlsxParser {

    fun parse(bytes: ByteArray): ParseResult {
        var sharedStringsXml: ByteArray? = null
        var firstSheetXml: ByteArray? = null
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    when (entry.name) {
                        "xl/sharedStrings.xml" -> sharedStringsXml = zip.readBytes()
                        else -> if (firstSheetXml == null &&
                            entry.name.matches(Regex("""xl/worksheets/sheet\d+\.xml"""))
                        ) {
                            firstSheetXml = zip.readBytes()
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
            val sheet = firstSheetXml ?: return ParseResult(errorMessage = "Excel 文件中没有找到工作表")
            val strings = sharedStringsXml?.let(::readSharedStrings).orEmpty()
            return readSheet(sheet, strings)
        } catch (e: Exception) {
            return ParseResult(errorMessage = "XLSX 解析失败：${e.message ?: "文件可能已损坏"}")
        }
    }

    private fun newParser(xml: ByteArray): XmlPullParser =
        XmlPullParserFactory.newInstance().newPullParser().apply {
            setInput(ByteArrayInputStream(xml), "UTF-8")
        }

    private fun readSharedStrings(xml: ByteArray): List<String> {
        val parser = newParser(xml)
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inSi = false
        var inT = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "si" -> { inSi = true; current.clear() }
                    "t" -> if (inSi) inT = true
                }
                XmlPullParser.TEXT -> if (inT) current.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "t" -> inT = false
                    "si" -> { result.add(current.toString().trim()); inSi = false }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun readSheet(xml: ByteArray, sharedStrings: List<String>): ParseResult {
        val parser = newParser(xml)
        val skipped = mutableListOf<String>()
        val raw = mutableListOf<Word>()
        var headerSkipped = false
        var rowIndex = 0
        var colIndex = 0
        var cellType: String? = null
        var inValue = false
        val cellText = StringBuilder()
        val rowCells = mutableMapOf<Int, String>()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> { rowCells.clear(); colIndex = 0; rowIndex++ }
                    "c" -> {
                        cellText.clear()
                        cellType = parser.getAttributeValue(null, "t")
                        colIndex = columnIndex(parser.getAttributeValue(null, "r"), colIndex)
                        inValue = true
                    }
                }
                XmlPullParser.TEXT -> if (inValue) cellText.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v", "t" -> if (inValue) inValue = false
                    "c" -> {
                        val value = cellText.toString().trim()
                        val resolved = when (cellType) {
                            "s" -> value.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                            else -> value
                        }
                        if (resolved.isNotEmpty()) rowCells[colIndex] = resolved
                        colIndex++
                    }
                    "row" -> {
                        if (rowCells.isNotEmpty()) {
                            val cells = (0..(rowCells.keys.maxOrNull() ?: 0)).map { rowCells[it].orEmpty() }
                            var skipHeader = false
                            if (!headerSkipped) {
                                headerSkipped = true
                                skipHeader = DeckParser.looksLikeHeader(cells)
                            }
                            if (!skipHeader) {
                                DeckParser.addRow(cells, raw, skipped, "第 $rowIndex 行")
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }
        return DeckParser.finalizeParse(raw, skipped)
    }

    private fun columnIndex(ref: String?, fallback: Int): Int {
        if (ref == null) return fallback
        val letters = ref.takeWhile { it.isLetter() }.uppercase()
        if (letters.isEmpty()) return fallback
        var index = 0
        letters.forEach { index = index * 26 + (it - 'A' + 1) }
        return index - 1
    }
}
