// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.UncachedInputMethodManagerUtils

internal enum class KeyboardSetupStage { Enable, Select, Ready }

@Composable
internal fun rememberKeyboardSetupStage(): KeyboardSetupStage {
    if (LocalInspectionMode.current) return KeyboardSetupStage.Ready
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val manager = remember(context) { context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager }
    fun readStage() = when {
        !UncachedInputMethodManagerUtils.isThisImeEnabled(context, manager) -> KeyboardSetupStage.Enable
        !UncachedInputMethodManagerUtils.isThisImeCurrent(context, manager) -> KeyboardSetupStage.Select
        else -> KeyboardSetupStage.Ready
    }
    var stage by remember(context) { mutableStateOf(readStage()) }
    DisposableEffect(context, lifecycle) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                stage = readStage()
            }
        }
        val events = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) stage = readStage()
        }
        val resolver = context.contentResolver
        for (setting in listOf(Settings.Secure.ENABLED_INPUT_METHODS, Settings.Secure.DEFAULT_INPUT_METHOD)) {
            resolver.registerContentObserver(Settings.Secure.getUriFor(setting), false, observer)
        }
        lifecycle.addObserver(events)
        onDispose {
            lifecycle.removeObserver(events)
            resolver.unregisterContentObserver(observer)
        }
    }
    return stage
}

@Composable
internal fun WelcomeWizard(
    onOpenLanguages: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val stage = rememberKeyboardSetupStage()
    val appName = stringResource(context.applicationInfo.labelRes)
    val manager = remember(context) { context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager }

    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Image(painterResource(R.drawable.ultra_launcher), null, Modifier.size(46.dp))
                    Text(
                        appName,
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                }
                SetupProgress(stage)

                when (stage) {
                    KeyboardSetupStage.Enable -> SetupAction(
                        title = stringResource(R.string.ultra_setup_enable_title, appName),
                        detail = stringResource(R.string.ultra_setup_enable_detail, appName),
                        action = stringResource(R.string.ultra_setup_enable_action),
                    ) {
                        try {
                            context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, R.string.ultra_setup_settings_unavailable, Toast.LENGTH_LONG).show()
                        }
                    }
                    KeyboardSetupStage.Select -> SetupAction(
                        title = stringResource(R.string.ultra_setup_select_title, appName),
                        detail = stringResource(R.string.ultra_setup_select_detail, appName),
                        action = stringResource(R.string.ultra_setup_select_action),
                        onClick = manager::showInputMethodPicker,
                    )
                    KeyboardSetupStage.Ready -> KeyboardTestPanel()
                }

                OutlinedButton(
                    onClick = onOpenLanguages,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.language_and_layouts_title))
                }
                TextButton(onClick = onOpenSettings, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(R.string.ultra_setup_open_settings))
                }
            }
        }
    }
}

@Composable
private fun SetupAction(
    title: String,
    detail: String,
    action: String,
    onClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
            )
            Text(detail, style = MaterialTheme.typography.bodyLarge)
            Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(action)
            }
        }
    }
}

@Composable
private fun SetupProgress(stage: KeyboardSetupStage) {
    val labels = listOf(
        stringResource(if (stage > KeyboardSetupStage.Enable) R.string.ultra_setup_enabled else R.string.ultra_setup_enable),
        stringResource(if (stage > KeyboardSetupStage.Select) R.string.ultra_setup_selected else R.string.ultra_setup_select),
        stringResource(R.string.ultra_setup_test),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((index, label) in labels.withIndex()) {
            val status = stringResource(
                when {
                    index < stage.ordinal -> R.string.ultra_setup_complete
                    index == stage.ordinal -> R.string.ultra_setup_current
                    else -> R.string.ultra_setup_pending
                }
            )
            val current = stage.ordinal == index
            val colors = MaterialTheme.colorScheme
            Surface(
                color = if (current) colors.primary else colors.surfaceContainerHigh,
                contentColor = if (current) colors.onPrimary else colors.onSurface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).semantics { stateDescription = status },
            ) {
                Text(
                    label,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 9.dp),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
