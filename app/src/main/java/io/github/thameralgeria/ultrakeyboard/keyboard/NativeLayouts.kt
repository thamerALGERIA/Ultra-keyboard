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
            key("ع", "ْ", "٧"), key("ه", "ّ", "٨"), key("خ", "خ", "٩"),
            key("ح", "ح", "٠"), key("ج", "ج", "چ"),
        ),
        listOf(
            key("ش"), key("س"), key("ي", "ئ", "ى"), key("ب", "ب", "پ"),
            key("ل", "لا", "لأ", "لإ", "لآ"), key("ا", "أ", "إ", "آ", "ٱ"),
            key("ت"), key("ن"), key("م"), key("ك", "ك", "گ", "ک"), key("ط"),
        ),
        listOf(
            key("ذ"), key("ء"), key("ؤ"), key("ر"), key("ى", "ى", "ئ"),
            key("ة", "ة", "ه"), key("و", "و", "ؤ"), key("ز"), key("ظ"),
            key("د", "د", "،", "؛", "؟", "ـ"),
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
            key("ذ", "ز"), key("ش", "ژ"), key("چ", "ث"), key("ط", "ظ"),
            key("ب", "ٍ"), key("ن", "ں"), key("م", "ٌ"), key("،", "۔", "؛", "؟"),
        ),
    ),
)

internal fun hindiLayout() = KeyboardLayout(
    id = "hi-inscript",
    languageName = "हिन्दी",
    optionName = "InScript · देवनागरी",
    rows = listOf(
        listOf(
            key("ॉ", "ऑ", "ॲ", "ऄ"), key("१", "ॅ"), key("२", "॓"), key("३", "ॊ"),
            key("४", "ः"), key("५", "।", "॥"), key("६", "६"), key("७", "ज्ञ"),
            key("८", "क्ष"), key("९", "त्र"), key("०", "श्र"),
        ),
        listOf(
            key("ौ", "औ"), key("ै", "ऐ", "ऍ"), key("ा", "आ"), key("ी", "ई"),
            key("ू", "ऊ"), key("ब", "भ"), key("ह", "ङ"), key("ग", "घ", "ग़"),
            key("द", "ध"), key("ज", "झ", "ज़"), key("ड", "ढ", "ड़", "ढ़"),
        ),
        listOf(
            key("ो", "ओ"), key("े", "ए", "ऎ"), key("्", "अ"), key("ि", "इ"),
            key("ु", "उ"), key("प", "फ", "फ़"), key("र", "ऋ", "ऱ"), key("क", "ख", "क़", "ख़"),
            key("त", "थ"), key("च", "छ"), key("ट", "ठ"),
        ),
        listOf(
            key("़", "ृ", "ॄ"), key("ं", "ॐ"), key("म", "ँ"), key("न", "ण", "ऩ"),
            key("व", "ञ"), key("ल", "ळ", "ऌ"), key("स", "श"), key("ष"), key("य", "य", "य़"),
        ),
    ),
)

internal fun bengaliLayout() = KeyboardLayout(
    id = "bn-inscript",
    languageName = "বাংলা",
    optionName = "InScript · বাংলা",
    rows = listOf(
        listOf(
            key("১", "!"), key("২", "@"), key("৩", "্র"), key("৪", "র্"), key("৫", "জ্ঞ"),
            key("৬", "ত্র"), key("৭", "ক্ষ"), key("৮", "শ্র"), key("৯", "("), key("০", ")"),
        ),
        listOf(
            key("ৌ", "ঔ"), key("ৈ", "ঐ"), key("া", "আ"), key("ী", "ঈ"), key("ূ", "ঊ"),
            key("ব", "ভ"), key("হ", "ঙ"), key("গ", "ঘ"), key("দ", "ধ"), key("জ", "ঝ"),
            key("ড", "ঢ", "ড়", "ঢ়"),
        ),
        listOf(
            key("ো", "ও"), key("ে", "এ"), key("্", "অ"), key("ি", "ই"), key("ু", "উ"),
            key("প", "ফ"), key("র", "ৎ"), key("ক", "খ"), key("ত", "থ"), key("চ", "ছ"),
            key("ট", "ঠ"),
        ),
        listOf(
            key("ং", "ঁ"), key("ম", "ণ"), key("ন", "ন", "ঞ"), key("ল", "ল", "়"),
            key("স", "শ", "ষ"), key("য়", "য"), key("ৃ", "ঋ"), key("।", "॥", "ঃ", "৳"),
        ),
    ),
)

private fun key(text: String, shiftedText: String? = null, vararg alternatives: String): KeySpec {
    val options = listOfNotNull(shiftedText).plus(alternatives).filterNot { it == text }.distinct()
    return KeySpec(text, options, shiftedText)
}
