package io.github.thameralgeria.ultrakeyboard.keyboard

import java.util.Locale

private const val QUICK_DIGITS = "1234567890"

// Adapts key orders from AnySoftKeyboard. See assets/licenses/layouts.txt for provenance.
object LayoutCatalog {
    val defaultIds: Set<String> = setOf("en-qwerty", "ar-standard")

    val layouts: List<KeyboardLayout> = listOf(
        latinLayout("en", "English", LatinArrangement.QWERTY),
        latinLayout("en", "English", LatinArrangement.QWERTZ),
        latinLayout("en", "English", LatinArrangement.DVORAK),
        latinLayout("en", "English", LatinArrangement.COLEMAK),
        latinLayout("zh-Hans", "简体中文", LatinArrangement.QWERTY, pinyin = true),
        hindiLayout(),
        latinLayout("es", "Español", LatinArrangement.QWERTY),
        latinLayout("es", "Español", LatinArrangement.QWERTZ),
        arabicLayout(),
        latinLayout("fr", "Français", LatinArrangement.AZERTY),
        latinLayout("fr", "Français", LatinArrangement.QWERTY),
        latinLayout("fr", "Français", LatinArrangement.QWERTZ),
        bengaliLayout(),
        latinLayout("pt", "Português", LatinArrangement.QWERTY),
        latinLayout("pt", "Português", LatinArrangement.QWERTZ),
        latinLayout("id", "Bahasa Indonesia", LatinArrangement.QWERTY),
        latinLayout("id", "Bahasa Indonesia", LatinArrangement.QWERTZ),
        urduLayout(),
    )

    val symbols: List<List<KeySpec>> = listOf(
        QUICK_DIGITS.map { KeySpec(it.toString()) },
        listOf(
            KeySpec("@"), KeySpec("#"), KeySpec("\$", listOf("€", "£", "¥", "₹", "₨", "৳")),
            KeySpec("%", listOf("٪", "‰")), KeySpec("&"), KeySpec("-", listOf("–", "—", "_")),
            KeySpec("+", listOf("±", "=")), KeySpec("(", listOf("[", "{", "<")),
            KeySpec(")", listOf("]", "}", ">")), KeySpec("/", listOf("\\", "|", "÷")),
        ),
        listOf(
            KeySpec("*", listOf("×", "^", "~")), KeySpec(":"), KeySpec(";", listOf("؛")),
            KeySpec("\"", listOf("“", "”", "«", "»")), KeySpec("'", listOf("‘", "’", "`")),
            KeySpec("!", listOf("¡")), KeySpec("?", listOf("¿", "؟")),
            KeySpec(",", listOf("،", "，")), KeySpec(".", listOf("…", "。", "।", "۔")),
        ),
    )

    val numbers: List<List<KeySpec>> = listOf("123", "456", "789", "0").map { row ->
        row.map { KeySpec(it.toString()) }
    }

    fun symbolsFor(layout: KeyboardLayout): List<List<KeySpec>> {
        val localizedDigits = when (layout.languageTag) {
            "ar" -> "٠١٢٣٤٥٦٧٨٩"
            "ur" -> "۰۱۲۳۴۵۶۷۸۹"
            "hi" -> "०१२३४५६७८९"
            "bn" -> "০১২৩৪৫৬৭৮৯"
            else -> null
        }
        val punctuation = localizedPunctuation(layout.languageTag)
        if (localizedDigits == null && punctuation.isEmpty()) return symbols

        return symbols.map { row ->
            row.map { key ->
                val digit = key.text.singleOrNull()?.digitToIntOrNull()
                val nativeDigit = digit?.let { localizedDigits?.get(it)?.toString() }
                val localizedOptions = listOfNotNull(nativeDigit) + punctuation[key.text].orEmpty()
                if (localizedOptions.isEmpty()) key else
                    key.copy(alternatives = (localizedOptions + key.alternatives).distinct())
            }
        }
    }
}

private fun localizedPunctuation(languageTag: String): Map<String, List<String>> = when (languageTag) {
    "ar" -> mapOf(
        "," to listOf("،", "٬"), "." to listOf("٫"), "?" to listOf("؟"),
    )
    "ur" -> mapOf(
        "," to listOf("،", "٬"), "." to listOf("۔", "٫"), "?" to listOf("؟"),
    )
    "hi", "bn" -> mapOf("." to listOf("।", "॥"))
    "zh-Hans" -> mapOf(
        "," to listOf("，", "、"), "." to listOf("。"), "!" to listOf("！"), "?" to listOf("？"),
        ":" to listOf("："), ";" to listOf("；"), "(" to listOf("（", "【"), ")" to listOf("）", "】"),
    )
    else -> emptyMap()
}

private enum class LatinArrangement(val title: String, val letterRows: List<String>) {
    QWERTY("QWERTY", listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")),
    QWERTZ("QWERTZ", listOf("qwertzuiop", "asdfghjkl", "yxcvbnm")),
    AZERTY("AZERTY", listOf("azertyuiop", "qsdfghjklm", "wxcvbn'")),
    DVORAK("Dvorak", listOf("',.pyfgcrl", "aoeuidhtns", "qjkxbmwvz")),
    COLEMAK("Colemak", listOf("qwfpgjluy;", "arstdhneio", "zxcvbkm")),
}

private fun latinLayout(
    languageTag: String,
    languageName: String,
    arrangement: LatinArrangement,
    pinyin: Boolean = false,
): KeyboardLayout {
    val rows = arrangement.letterRows.toMutableList()
    // The standard Spanish and Portuguese mobile layouts give these letters a full-size key.
    when (languageTag) {
        "es" -> rows[1] = rows[1] + "ñ"
        "pt" -> rows[1] = rows[1] + "ç"
    }
    val alternatives = latinAlternatives(languageTag)
    return KeyboardLayout(
        id = if (pinyin) "zh-pinyin" else "$languageTag-${arrangement.name.lowercase(Locale.ROOT)}",
        languageName = languageName,
        optionName = if (pinyin) "拼音 · Pinyin" else arrangement.title,
        rows = rows.mapIndexed { rowIndex, row ->
            row.mapIndexed { column, letter ->
                val digit = QUICK_DIGITS.getOrNull(column).takeIf { rowIndex == 0 }
                KeySpec(
                    text = letter.toString(),
                    alternatives = (alternatives[letter].orEmpty() + digit?.toString().orEmpty()).map(Char::toString),
                    shiftedText = when (letter) {
                        '\'' -> "\""
                        ',' -> "<"
                        '.' -> ">"
                        ';' -> ":"
                        else -> letter.uppercase()
                    },
                )
            }
        },
        isPinyin = pinyin,
        languageTag = languageTag,
    )
}

private fun latinAlternatives(languageTag: String): Map<Char, String> = when (languageTag) {
    "en" -> mapOf(
        'a' to "áàäâãåæ", 'c' to "ç", 'e' to "éèëê", 'i' to "íìïî",
        'n' to "ñ", 'o' to "óòöôõœø", 'u' to "úùüû", 'y' to "ýÿ",
    )
    "es" -> mapOf('a' to "á", 'e' to "é", 'i' to "í", 'o' to "ó", 'u' to "úü")
    "fr" -> mapOf(
        'a' to "àâæ", 'c' to "ç", 'e' to "éèêë", 'i' to "îï",
        'o' to "ôœ", 'u' to "ùûü", 'y' to "ÿ",
    )
    "pt" -> mapOf('a' to "áàâã", 'e' to "éê", 'i' to "í", 'o' to "óôõ", 'u' to "úü")
    "id" -> mapOf('e' to "éèê")
    "zh-Hans" -> mapOf('u' to "ü")
    else -> emptyMap()
}
