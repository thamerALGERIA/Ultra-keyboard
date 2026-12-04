package io.github.thameralgeria.ultrakeyboard.keyboard

data class KeySpec(
    val text: String,
    val alternatives: List<String> = emptyList(),
    val shiftedText: String? = null,
)

/** Rows describe the physical key order from left to right, even for RTL scripts. */
data class KeyboardLayout(
    val id: String,
    val languageName: String,
    val optionName: String,
    val rows: List<List<KeySpec>>,
    val isPinyin: Boolean = false,
    val languageTag: String = id.substringBefore('-'),
)
