package io.github.thameralgeria.ultrakeyboard.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import io.github.thameralgeria.ultrakeyboard.R

internal data class EditorProfile(
    val numberPad: Boolean,
    val phonePad: Boolean,
    val dateTimePad: Boolean,
    val signed: Boolean,
    val decimal: Boolean,
    val decimalSeparator: String,
    val sensitive: Boolean,
    val compositionAllowed: Boolean,
    val capitalizationModes: Int,
    val action: Int?,
    val actionLabel: String?,
    val lineBreakAllowed: Boolean,
) {
    val actionLabelResource: Int
        get() = when (action) {
            EditorInfo.IME_ACTION_GO -> R.string.ime_go
            EditorInfo.IME_ACTION_SEARCH -> R.string.ime_search
            EditorInfo.IME_ACTION_SEND -> R.string.ime_send
            EditorInfo.IME_ACTION_NEXT -> R.string.ime_next
            EditorInfo.IME_ACTION_PREVIOUS -> R.string.ime_previous
            EditorInfo.IME_ACTION_DONE -> R.string.ime_done
            else -> R.string.ime_newline
        }

    companion object {
        fun from(
            inputType: Int,
            imeOptions: Int,
            actionId: Int = 0,
            actionLabel: String? = null,
            decimalSeparator: String = ".",
        ): EditorProfile {
            val fieldClass = inputType and InputType.TYPE_MASK_CLASS
            val variation = inputType and InputType.TYPE_MASK_VARIATION
            val isText = fieldClass == InputType.TYPE_CLASS_TEXT
            val isPhone = fieldClass == InputType.TYPE_CLASS_PHONE
            val isNumber = fieldClass == InputType.TYPE_CLASS_NUMBER
            val isSensitive = (isText && variation in PASSWORD_VARIATIONS) ||
                (isNumber && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
            val noEnterAction = imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
            val standardAction = imeOptions and EditorInfo.IME_MASK_ACTION
            val customAction = actionId.takeIf { it != 0 && !actionLabel.isNullOrBlank() }
            val action = if (noEnterAction) null else customAction ?: standardAction.takeIf {
                it in EditorInfo.IME_ACTION_GO..EditorInfo.IME_ACTION_PREVIOUS
            }
            val isDateTime = fieldClass == InputType.TYPE_CLASS_DATETIME
            val acceptsComposedText = isText && !isSensitive && variation !in DIRECT_TEXT_VARIATIONS
            return EditorProfile(
                numberPad = isNumber || isPhone || isDateTime,
                phonePad = isPhone,
                dateTimePad = isDateTime,
                signed = isNumber && inputType and InputType.TYPE_NUMBER_FLAG_SIGNED != 0,
                decimal = isNumber && inputType and InputType.TYPE_NUMBER_FLAG_DECIMAL != 0,
                decimalSeparator = decimalSeparator,
                sensitive = isSensitive,
                compositionAllowed = acceptsComposedText,
                capitalizationModes = if (acceptsComposedText) inputType and CAPITALIZATION_FLAGS else 0,
                action = action,
                actionLabel = actionLabel.takeIf { action != null && customAction != null },
                lineBreakAllowed = isText && inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0,
            )
        }

        private const val CAPITALIZATION_FLAGS = InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
            InputType.TYPE_TEXT_FLAG_CAP_WORDS or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES

        private val PASSWORD_VARIATIONS = setOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
        )

        private val DIRECT_TEXT_VARIATIONS = setOf(
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_URI,
            InputType.TYPE_TEXT_VARIATION_FILTER,
        )
    }
}
