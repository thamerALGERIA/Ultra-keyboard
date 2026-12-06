// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.widget.doAfterTextChanged
import helium314.keyboard.latin.R

@Composable
internal fun KeyboardTestPanel(modifier: Modifier = Modifier) {
    var editor by remember { mutableStateOf<EditText?>(null) }
    var hasText by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val hint = stringResource(R.string.ultra_setup_test_hint)
    val fieldPadding = with(LocalDensity.current) { 12.dp.roundToPx() }
    Surface(
        color = colors.surfaceContainerLow,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 15.dp, top = 10.dp, end = 15.dp, bottom = 14.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    stringResource(R.string.ultra_setup_test_title),
                    modifier = Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                TextButton(onClick = { editor?.text?.clear() }, enabled = hasText) {
                    Text(stringResource(R.string.ultra_setup_test_clear))
                }
            }
            Surface(color = colors.surface, shape = RoundedCornerShape(12.dp)) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 84.dp),
                    factory = { context ->
                        EditText(context).apply {
                            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
                            }
                            isSaveEnabled = false
                            background = null
                            gravity = Gravity.START or Gravity.TOP
                            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
                            textSize = 17f
                            maxLines = 3
                            doAfterTextChanged { hasText = !it.isNullOrEmpty() }
                            editor = this
                        }
                    },
                    update = {
                        it.hint = hint
                        it.setTextColor(colors.onSurface.toArgb())
                        it.setHintTextColor(colors.onSurfaceVariant.toArgb())
                        it.setPaddingRelative(fieldPadding, fieldPadding, fieldPadding, fieldPadding)
                    },
                )
            }
        }
    }
}
