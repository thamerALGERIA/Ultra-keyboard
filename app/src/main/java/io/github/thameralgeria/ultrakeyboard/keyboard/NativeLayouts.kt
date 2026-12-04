package io.github.thameralgeria.ultrakeyboard.keyboard

// Adapts key assignments from AnySoftKeyboard and Keyman for Ultra-keyboard.
// See assets/licenses/layouts.txt for source revisions and license notices.
internal fun arabicLayout() = KeyboardLayout(
    id = "ar-standard",
    languageName = "العربية",
    optionName = "قياسي",
    rows = listOf(
        listOf(
            key("ض", "َ", "١"), key("ص", "ً", "٢"), key("ث", "ُ", "٣"),
            key("ق", "ٌ", "٤", "ڨ"), key("ف", "ِ", "٥", "ڤ"), key("غ", "ٍ", "٦"),
            key("ع", "ْ", "٧"), key("ه", "ّ", "٨"), key("خ", null, "٩"),
            key("ح", null, "٠"), key("ج", null, "چ"),
        ),
        listOf(
            key("ش"), key("س"), key("ي", "ئ", "ى"), key("ب", null, "پ"),
            key("ل", "لا", "لأ", "لإ", "لآ"), key("ا", "أ", "إ", "آ", "ٱ"),
            key("ت"), key("ن"), key("م"), key("ك", null, "گ", "ک"), key("ط"),
        ),
        listOf(
            key("ذ"), key("ء"), key("ؤ"), key("ر"), key("ى", null, "ئ"),
            key("ة", null, "ه"), key("و", null, "ؤ"), key("ز", null, "ژ"), key("ظ"),
            key("د", null, "،", "؛", "؟", "ـ"),
        ),
    ),
)

internal fun urduLayout() = KeyboardLayout(
    id = "ur-phonetic",
    languageName = "اردو",
    optionName = "صوتی · Phonetic",
    rows = listOf(
        listOf(
            key("ق", "ْ", "۱"), key("و", "ؤ", "۲"), key("ع", "ؑ", "۳"),
            key("ر", "ڑ", "۴"), key("ت", "ٹ", "۵"), key("ے", "َ", "۶", "ۓ"),
            key("ء", "ٔ", "۷", "ئ"), key("ی", "ِ", "۸", "ئ"),
            key("ہ", "ھ", "۹", "ۃ"), key("پ", "ُ", "۰"),
        ),
        listOf(
            key("ا", "آ", "أ", "إ"), key("س", "ص"), key("د", "ڈ"), key("ف", "ّ"),
            key("گ", "غ"), key("ح", "ٰ"), key("ج", "ض"), key("ک", "خ"), key("ل", "ً"),
        ),
        listOf(
            // Match the common phonetic Z key position. Dhal remains on its shift layer.
            key("ز", "ذ"), key("ش", "ژ"), key("چ", "ث"), key("ط", "ظ"),
            key("ب", "ٍ"), key("ن", "ں"), key("م", "ٌ"), key("،", "۔", "؛", "؟"),
        ),
    ),
)

internal fun hindiLayout() = KeyboardLayout(
    id = "hi-inscript",
    languageName = "हिन्दी",
    optionName = "InScript · देवनागरी",
    rows = listOf(
        // Keep the InScript letter positions. Native numerals are on the symbols page.
        listOf(
            key("ौ", "औ"), key("ै", "ऐ", "ऍ", "ॅ", "ॲ"), key("ा", "आ", "ऄ"), key("ी", "ई"),
            key("ू", "ऊ"), key("ब", "भ"), key("ह", "ङ"), key("ग", "घ", "ग़"),
            key("द", "ध"), key("ज", "झ", "ज्ञ", "ज़"), key("ड", "ढ", "ड़", "ढ़"),
        ),
        listOf(
            key("ो", "ओ", "ॉ", "ऑ", "ॊ"), key("े", "ए", "ऎ", "॓"), key("्", "अ"), key("ि", "इ"),
            key("ु", "उ"), key("प", "फ", "फ़"), key("र", "ऋ", "ऱ"), key("क", "ख", "क्ष", "क़", "ख़"),
            key("त", "थ", "त्र"), key("च", "छ"), key("ट", "ठ"),
        ),
        listOf(
            key("़", "ृ", "ॄ"), key("ं", "ॐ", "ः"), key("म", "ँ"), key("न", "ण", "ऩ"),
            key("व", "ञ"), key("ल", "ळ", "ऌ"), key("स", "श", "श्र"), key("ष"), key("य", null, "य़"),
        ),
    ),
)

internal fun bengaliLayout() = KeyboardLayout(
    id = "bn-inscript",
    languageName = "বাংলা",
    optionName = "InScript · বাংলা",
    rows = listOf(
        listOf(
            key("ৌ", "ঔ"), key("ৈ", "ঐ"), key("া", "আ"), key("ী", "ঈ"), key("ূ", "ঊ"),
            key("ব", "ভ"), key("হ", "ঙ"), key("গ", "ঘ"), key("দ", "ধ"), key("জ", "ঝ", "জ্ঞ"),
            key("ড", "ঢ", "ড়", "ঢ়"),
        ),
        listOf(
            key("ো", "ও"), key("ে", "এ"), key("্", "অ"), key("ি", "ই"), key("ু", "উ"),
            key("প", "ফ"), key("র", "ৎ", "্র", "র্"), key("ক", "খ", "ক্ষ"), key("ত", "থ", "ত্র"), key("চ", "ছ"),
            key("ট", "ঠ"),
        ),
        listOf(
            key("ং", "ঁ"), key("ম", "ণ"), key("ন", null, "ঞ"), key("ল", null, "়"),
            key("স", "শ", "ষ", "শ্র"), key("য়", "য"), key("ৃ", "ঋ"), key("।", "॥", "ঃ", "৳"),
        ),
    ),
)

private fun key(text: String, shiftedText: String? = null, vararg alternatives: String): KeySpec {
    val options = listOfNotNull(shiftedText).plus(alternatives).filterNot { it == text }.distinct()
    return KeySpec(text, options, shiftedText)
}
