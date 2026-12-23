package de.robinrehbein.punkt.ui.text

import de.robinrehbein.punkt.game.CardStyle
import de.robinrehbein.punkt.game.Epithet
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.w3c.dom.Element
import org.w3c.dom.Node

/**
 * Verifies localization parity across en, de, es, pt, fr for both :ui Compose
 * resources and :app Android resources, and ensures every character used in
 * :ui strings is present in `bytesized_regular.ttf`.
 */
class LocalizationGlyphTest {

    private data class ParsedStrings(
        val strings: Map<String, String>,
        val arrays: Map<String, List<String>>
    )

    private val languages = listOf(
        "en" to "values",
        "de" to "values-de",
        "es" to "values-es",
        "pt" to "values-pt",
        "fr" to "values-fr"
    )

    private val formatRegex = Regex("""%\d+\$[a-zA-Z]""")

    private fun resolveRepoFile(relativePath: String): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        val candidates = listOf(File(cwd, relativePath), File(cwd.parentFile ?: cwd, relativePath))
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate $relativePath from ${cwd.absolutePath}")
    }

    private fun parseStringsXml(file: File): ParsedStrings {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        doc.documentElement.normalize()
        val strings = linkedMapOf<String, String>()
        val arrays = linkedMapOf<String, List<String>>()
        val children = doc.documentElement.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val el = node as Element
            when (el.tagName) {
                "string" -> {
                    if (el.getAttribute("translatable") == "false") continue
                    val name = el.getAttribute("name")
                    strings[name] = el.textContent ?: ""
                }
                "string-array" -> {
                    if (el.getAttribute("translatable") == "false") continue
                    val name = el.getAttribute("name")
                    val items = mutableListOf<String>()
                    val itemNodes = el.childNodes
                    for (j in 0 until itemNodes.length) {
                        val item = itemNodes.item(j)
                        if (item.nodeType == Node.ELEMENT_NODE && (item as Element).tagName == "item") {
                            items.add(item.textContent ?: "")
                        }
                    }
                    arrays[name] = items
                }
            }
        }
        return ParsedStrings(strings, arrays)
    }

    private fun loadUiResources(): Map<String, ParsedStrings> =
        languages.associate { (lang, dir) ->
            lang to parseStringsXml(resolveRepoFile("ui/src/commonMain/composeResources/$dir/strings.xml"))
        }

    private fun loadAppResources(): Map<String, ParsedStrings> =
        languages.associate { (lang, dir) ->
            lang to parseStringsXml(resolveRepoFile("app/src/main/res/$dir/strings.xml"))
        }

    private fun loadWearResources(): Map<String, ParsedStrings> =
        languages.associate { (lang, dir) ->
            lang to parseStringsXml(resolveRepoFile("wear/src/main/res/$dir/strings.xml"))
        }

    private fun extractFormatSpecifiers(text: String): List<String> =
        formatRegex.findAll(text).map { it.value }.sorted().toList()

    private fun unescapeAndroidXml(text: String): String =
        text.replace("\\'", "'")
            .replace("\\\"", "\"")
            .replace("\\n", "\n")
            .replace("\\t", "\t")
            .replace("\\\\", "\\")

    @Test
    fun uiStringKeysMatchAcrossAllLanguages() {
        val resources = loadUiResources()
        val baseKeys = resources.getValue("en").strings.keys
        for ((lang, parsed) in resources) {
            if (lang == "en") continue
            val keys = parsed.strings.keys
            val missing = baseKeys - keys
            val extra = keys - baseKeys
            assertTrue(
                missing.isEmpty() && extra.isEmpty(),
                "UI string keys mismatch for '$lang': missing=$missing, extra=$extra"
            )
        }
    }

    @Test
    fun uiStringArraysMatchAcrossAllLanguages() {
        val resources = loadUiResources()
        val baseArrays = resources.getValue("en").arrays
        for ((lang, parsed) in resources) {
            assertEquals(
                baseArrays.keys,
                parsed.arrays.keys,
                "UI string-array keys mismatch for '$lang'"
            )
            for ((name, baseItems) in baseArrays) {
                val items = parsed.arrays.getValue(name)
                assertEquals(
                    baseItems.size,
                    items.size,
                    "Array '$name' length mismatch for '$lang'"
                )
                items.forEachIndexed { idx, item ->
                    assertEquals(
                        extractFormatSpecifiers(baseItems[idx]),
                        extractFormatSpecifiers(item),
                        "Format specifiers mismatch in array '$name'[$idx] for '$lang'"
                    )
                }
            }
        }
    }

    @Test
    fun uiFormatSpecifiersMatchAcrossAllLanguages() {
        val resources = loadUiResources()
        val baseStrings = resources.getValue("en").strings
        for ((lang, parsed) in resources) {
            for ((key, baseValue) in baseStrings) {
                val value = parsed.strings[key] ?: continue
                assertEquals(
                    extractFormatSpecifiers(baseValue),
                    extractFormatSpecifiers(value),
                    "Format specifiers mismatch for UI key '$key' in '$lang'"
                )
            }
        }
    }

    @Test
    fun allUiStringsUseSupportedFontGlyphs() {
        val fontFile = resolveRepoFile("ui/src/commonMain/composeResources/font/bytesized_regular.ttf")
        val supportedCodePoints = parseTrueTypeCmapCodePoints(fontFile.readBytes())
        assertTrue(supportedCodePoints.isNotEmpty(), "Failed to parse cmap glyphs from bytesized_regular.ttf")

        val resources = loadUiResources()
        val failures = mutableListOf<String>()
        for ((lang, parsed) in resources) {
            for ((key, raw) in parsed.strings) {
                val text = unescapeAndroidXml(raw)
                for (cp in text.codePoints().toArray()) {
                    if (cp < 0x20) continue
                    if (cp !in supportedCodePoints) {
                        failures.add("$lang/$key: '${String(Character.toChars(cp))}' (U+${cp.toString(16).uppercase().padStart(4, '0')})")
                    }
                }
            }
            for ((arrKey, items) in parsed.arrays) {
                items.forEachIndexed { idx, raw ->
                    val text = unescapeAndroidXml(raw)
                    for (cp in text.codePoints().toArray()) {
                        if (cp < 0x20) continue
                        if (cp !in supportedCodePoints) {
                            failures.add("$lang/$arrKey[$idx]: '${String(Character.toChars(cp))}' (U+${cp.toString(16).uppercase().padStart(4, '0')})")
                        }
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), "Unsupported glyphs in bytesized_regular.ttf: ${failures.joinToString()}")
    }

    /** Die Beinamen stehen in :core und nicht in den Ressourcen — dieselbe Schrift malt sie. */
    @Test
    fun allCardEpithetsUseSupportedFontGlyphs() {
        val fontFile = resolveRepoFile("ui/src/commonMain/composeResources/font/bytesized_regular.ttf")
        val supportedCodePoints = parseTrueTypeCmapCodePoints(fontFile.readBytes())
        val failures = Epithet.entries.flatMap { epithet ->
            languages.flatMap { (lang, _) ->
                CardStyle.label(epithet, lang).codePoints().toArray()
                    .filter { it !in supportedCodePoints }
                    .map { "$lang/$epithet: '${String(Character.toChars(it))}'" }
            }
        }
        assertTrue(failures.isEmpty(), "Unsupported glyphs in card titles: ${failures.joinToString()}")
    }

    @Test
    fun uiStringsHaveNoLiteralEscapedApostrophes() {
        val resources = loadUiResources()
        val offending = mutableListOf<String>()
        for ((lang, parsed) in resources) {
            for ((key, raw) in parsed.strings) {
                if (raw.contains("\\'")) offending.add("$lang/$key")
            }
            for ((arrKey, items) in parsed.arrays) {
                items.forEachIndexed { idx, raw ->
                    if (raw.contains("\\'")) offending.add("$lang/$arrKey[$idx]")
                }
            }
        }
        assertTrue(
            offending.isEmpty(),
            "Compose Multiplatform strings render backslash-apostrophe literally; use plain ': ${offending.joinToString()}"
        )
    }

    @Test
    fun appStringKeysAndPlaceholdersMatchAcrossAllLanguages() {
        val resources = loadAppResources()
        val baseStrings = resources.getValue("en").strings
        for ((lang, parsed) in resources) {
            assertEquals(
                baseStrings.keys,
                parsed.strings.keys,
                ":app string keys mismatch for '$lang'"
            )
            for ((key, baseValue) in baseStrings) {
                val value = parsed.strings.getValue(key)
                assertEquals(
                    extractFormatSpecifiers(baseValue),
                    extractFormatSpecifiers(value),
                    "Format specifiers mismatch for :app key '$key' in '$lang'"
                )
            }
        }
    }

    @Test
    fun terminologyAndDailyArmedLabelsStayConsistentAcrossLocales() {
        val resources = loadUiResources()
        for ((lang, parsed) in resources) {
            val daily = parsed.strings.getValue("daily")
            val armed = parsed.strings.getValue("start_daily_armed")
            assertTrue(
                armed.startsWith(daily),
                "start_daily_armed '$armed' should start with daily '$daily' for '$lang'"
            )
        }

        val expectedRescueTerms = mapOf(
            "en" to ("STREAK SAVER" to "SAVER"),
            "de" to ("JOKER" to "JOKER"),
            "fr" to ("JOKER" to "JOKER"),
            "es" to ("SALVARRACHA" to "SALVARRACHA"),
            "pt" to ("SALVA-SEQUÊNCIA" to "SALVA-SEQUÊNCIA")
        )
        for ((lang, terms) in expectedRescueTerms) {
            val strings = resources.getValue(lang).strings
            val rescueText = strings.getValue("rescue_text")
            val rescueFine = strings.getValue("rescue_fine")
            assertTrue(
                terms.first in rescueText,
                "Expected '${terms.first}' in rescue_text for '$lang', was: '$rescueText'"
            )
            assertTrue(
                terms.second in rescueFine,
                "Expected '${terms.second}' in rescue_fine for '$lang', was: '$rescueFine'"
            )
        }

        assertTrue(
            "COMODÍN" !in resources.getValue("es").strings.getValue("rescue_fine"),
            "ES rescue_fine should not mix COMODÍN with SALVARRACHA"
        )
        assertTrue(
            "CURINGA" !in resources.getValue("pt").strings.getValue("rescue_fine"),
            "PT rescue_fine should not mix CURINGA with SALVA-SEQUÊNCIA"
        )
    }

    @Test
    fun wearStringKeysArraysPlaceholdersAndGlyphsMatchAcrossAllLanguages() {
        val resources = loadWearResources()
        val base = resources.getValue("en")
        val fontFile = resolveRepoFile("wear/src/main/res/font/bytesized_regular.ttf")
        val supportedCodePoints = parseTrueTypeCmapCodePoints(fontFile.readBytes())
        assertTrue(supportedCodePoints.isNotEmpty(), "Failed to parse cmap glyphs from wear bytesized_regular.ttf")

        val glyphFailures = mutableListOf<String>()
        for ((lang, parsed) in resources) {
            if (lang != "en") {
                val missing = base.strings.keys - parsed.strings.keys
                val extra = parsed.strings.keys - base.strings.keys
                assertTrue(
                    missing.isEmpty() && extra.isEmpty(),
                    "Wear string keys mismatch for '$lang': missing=$missing, extra=$extra"
                )
            }
            for ((key, baseValue) in base.strings) {
                val value = parsed.strings.getValue(key)
                assertEquals(
                    extractFormatSpecifiers(baseValue),
                    extractFormatSpecifiers(value),
                    "Format specifiers mismatch for Wear key '$key' in '$lang'"
                )
                for (cp in unescapeAndroidXml(value).codePoints().toArray()) {
                    if (cp < 0x20) continue
                    if (cp !in supportedCodePoints) {
                        glyphFailures.add("wear/$lang/$key: '${String(Character.toChars(cp))}' (U+${cp.toString(16).uppercase().padStart(4, '0')})")
                    }
                }
            }
            assertEquals(
                base.arrays.keys,
                parsed.arrays.keys,
                "Wear string-array keys mismatch for '$lang'"
            )
            for ((name, baseItems) in base.arrays) {
                val items = parsed.arrays.getValue(name)
                assertEquals(
                    baseItems.size,
                    items.size,
                    "Wear array '$name' length mismatch for '$lang'"
                )
                items.forEachIndexed { idx, raw ->
                    assertEquals(
                        extractFormatSpecifiers(baseItems[idx]),
                        extractFormatSpecifiers(raw),
                        "Format specifiers mismatch in Wear array '$name'[$idx] for '$lang'"
                    )
                    for (cp in unescapeAndroidXml(raw).codePoints().toArray()) {
                        if (cp < 0x20) continue
                        if (cp !in supportedCodePoints) {
                            glyphFailures.add("wear/$lang/$name[$idx]: '${String(Character.toChars(cp))}' (U+${cp.toString(16).uppercase().padStart(4, '0')})")
                        }
                    }
                }
            }
        }
        assertTrue(glyphFailures.isEmpty(), "Unsupported glyphs in wear bytesized_regular.ttf: ${glyphFailures.joinToString()}")
    }

    private fun parseTrueTypeCmapCodePoints(data: ByteArray): Set<Int> {
        fun u16(off: Int): Int =
            ((data[off].toInt() and 0xFF) shl 8) or (data[off + 1].toInt() and 0xFF)

        fun s16(off: Int): Int {
            val v = u16(off)
            return if (v >= 0x8000) v - 0x10000 else v
        }

        fun u32(off: Int): Long =
            ((data[off].toLong() and 0xFF) shl 24) or
                ((data[off + 1].toLong() and 0xFF) shl 16) or
                ((data[off + 2].toLong() and 0xFF) shl 8) or
                (data[off + 3].toLong() and 0xFF)

        val numTables = u16(4)
        var cmapOffset = -1
        for (i in 0 until numTables) {
            val rec = 12 + i * 16
            val tag = String(data, rec, 4, Charsets.US_ASCII)
            if (tag == "cmap") {
                cmapOffset = u32(rec + 8).toInt()
                break
            }
        }
        require(cmapOffset >= 0) { "TTF has no cmap table" }

        val codePoints = hashSetOf<Int>()
        val numSubtables = u16(cmapOffset + 2)
        for (i in 0 until numSubtables) {
            val subRec = cmapOffset + 4 + i * 8
            val subOffset = cmapOffset + u32(subRec + 4).toInt()
            when (u16(subOffset)) {
                4 -> {
                    val segCount = u16(subOffset + 6) / 2
                    val endCodeOff = subOffset + 14
                    val startCodeOff = endCodeOff + 2 * segCount + 2
                    val idDeltaOff = startCodeOff + 2 * segCount
                    val idRangeOff = idDeltaOff + 2 * segCount
                    for (j in 0 until segCount) {
                        val end = u16(endCodeOff + 2 * j)
                        val start = u16(startCodeOff + 2 * j)
                        if (start == 0xFFFF && end == 0xFFFF) continue
                        val delta = s16(idDeltaOff + 2 * j)
                        val rangeOffsetPos = idRangeOff + 2 * j
                        val rangeOffset = u16(rangeOffsetPos)
                        for (c in start..end) {
                            val glyphId = if (rangeOffset == 0) {
                                (c + delta) and 0xFFFF
                            } else {
                                val glyphIndexAddr = rangeOffsetPos + rangeOffset + 2 * (c - start)
                                val raw = u16(glyphIndexAddr)
                                if (raw == 0) 0 else (raw + delta) and 0xFFFF
                            }
                            if (glyphId != 0) codePoints.add(c)
                        }
                    }
                }
                12 -> {
                    val numGroups = u32(subOffset + 12).toInt()
                    for (j in 0 until numGroups) {
                        val groupOff = subOffset + 16 + j * 12
                        val startChar = u32(groupOff)
                        val endChar = u32(groupOff + 4)
                        val startGlyph = u32(groupOff + 8)
                        var c = startChar
                        while (c <= endChar) {
                            if (startGlyph + (c - startChar) != 0L) {
                                codePoints.add(c.toInt())
                            }
                            c++
                        }
                    }
                }
            }
        }
        return codePoints
    }
}
