// Settings on the TV, the way Android TV's own settings work: a list of rows
// showing their value; OK on a row opens its editor, and only then the
// keyboard. Every change is saved as soon as it is confirmed. They can also be
// set over ADB (ProvisionActivity), since typing an Access secret with a
// remote is no fun.
package com.costardrouge.metubetv

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Button
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.material3.MaterialTheme as M3Theme
import androidx.compose.material3.OutlinedTextField as M3TextField
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.darkColorScheme as m3Dark

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AppTheme { SettingsScreen() } }
    }
}

/** A text setting: its label, how to read it from Settings and write it back. */
private class TextSetting(
    val label: Int,
    val secret: Boolean = false,
    val keyboard: KeyboardType = KeyboardType.Text,
    val read: (Settings) -> String,
    val write: (Settings, String) -> Settings,
)

private val TEXT_SETTINGS = listOf(
    TextSetting(R.string.field_url, keyboard = KeyboardType.Uri, read = { it.baseUrl }, write = { s, v -> s.copy(baseUrl = v) }),
    TextSetting(R.string.field_access_id, read = { it.accessClientId }, write = { s, v -> s.copy(accessClientId = v) }),
    TextSetting(R.string.field_access_secret, secret = true, read = { it.accessClientSecret }, write = { s, v -> s.copy(accessClientSecret = v) }),
    TextSetting(R.string.field_username, read = { it.username }, write = { s, v -> s.copy(username = v) }),
    TextSetting(R.string.field_password, secret = true, read = { it.password }, write = { s, v -> s.copy(password = v) }),
    TextSetting(R.string.field_subtitle_langs, read = { it.subtitleLangs }, write = { s, v -> s.copy(subtitleLangs = v) }),
)

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var s by remember { mutableStateOf(SettingsStore.load(context)) }
    var editing by remember { mutableStateOf<TextSetting?>(null) }
    var testResult by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }

    fun save(next: Settings) {
        SettingsStore.save(context, next)
        s = SettingsStore.load(context)
        testResult = null
    }

    Row(Modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 48.dp)) {
        Column(Modifier.width(360.dp).fillMaxHeight().padding(end = 48.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.settings), style = MaterialTheme.typography.displaySmall)
            Text(stringResource(R.string.settings_hint), style = MaterialTheme.typography.bodyLarge, color = Muted)
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            TEXT_SETTINGS.forEachIndexed { i, setting ->
                item {
                    val value = setting.read(s)
                    SettingRow(
                        title = stringResource(setting.label),
                        value = when {
                            value.isEmpty() -> stringResource(R.string.not_set)
                            setting.secret -> stringResource(R.string.set_hidden)
                            else -> value
                        },
                        modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
                        onClick = { editing = setting },
                    )
                }
            }
            item {
                SettingRow(
                    title = stringResource(R.string.field_ask_delete),
                    value = stringResource(if (s.askDeleteAtEnd) R.string.on else R.string.off),
                    onClick = { save(s.copy(askDeleteAtEnd = !s.askDeleteAtEnd)) },
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.field_mini_on_back),
                    value = stringResource(if (s.miniOnBack) R.string.on else R.string.off),
                    onClick = { save(s.copy(miniOnBack = !s.miniOnBack)) },
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.test),
                    value = testResult ?: stringResource(R.string.test_hint),
                    onClick = {
                        testResult = resources.getString(R.string.testing)
                        scope.launch {
                            testResult = try {
                                val (metube, ytdlp) = MeTubeClient(s).version()
                                resources.getString(R.string.connected, metube, ytdlp)
                            } catch (e: Exception) {
                                describeError(context, e)
                            }
                        }
                    },
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        delay(100)
        runCatching { first.requestFocus() }
    }

    editing?.let { setting ->
        EditDialog(
            title = stringResource(setting.label),
            initial = setting.read(s),
            secret = setting.secret,
            keyboard = setting.keyboard,
            onDismiss = { editing = null },
            onSave = {
                save(setting.write(s, it))
                editing = null
            },
        )
    }
}

@Composable
private fun SettingRow(title: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    ListItem(
        selected = false,
        onClick = onClick,
        modifier = modifier,
        headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(value, maxLines = 2, overflow = TextOverflow.Ellipsis) },
    )
}

/** The one place the keyboard opens: OK on a row brings this up, focused. */
@Composable
private fun EditDialog(
    title: String,
    initial: String,
    secret: Boolean,
    keyboard: KeyboardType,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val field = remember { FocusRequester() }
    val ime = LocalSoftwareKeyboardController.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            colors = SurfaceDefaults.colors(containerColor = Color(0xFF1F1F23), contentColor = OnBackground),
        ) {
            Column(Modifier.padding(28.dp).widthIn(min = 520.dp, max = 720.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                M3Theme(colorScheme = m3Dark(primary = Accent)) {
                    M3TextField(
                        value = value,
                        onValueChange = { value = it },
                        singleLine = true,
                        label = { M3Text(title) },
                        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (secret) KeyboardType.Password else keyboard,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { onSave(value.text) }),
                        modifier = Modifier.fillMaxWidth().focusRequester(field),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { onSave(value.text) }) { Text(stringResource(R.string.save)) }
                    OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        delay(100)
        runCatching { field.requestFocus() }
        ime?.show()
    }
}

/**
 * Sets the settings from intent extras, then opens Home. Exported for
 * `adb shell am start`, but guarded by WRITE_SECURE_SETTINGS in the manifest:
 * the shell holds it, other apps on the TV don't, so none can point the app
 * (and its Access token) at another server.
 */
class ProvisionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val e = intent.extras
        if (e != null) {
            val s = SettingsStore.load(this)
            SettingsStore.save(
                this,
                s.copy(
                    baseUrl = e.getString("url") ?: s.baseUrl,
                    accessClientId = e.getString("access_id") ?: s.accessClientId,
                    accessClientSecret = e.getString("access_secret") ?: s.accessClientSecret,
                    username = e.getString("username") ?: s.username,
                    password = e.getString("password") ?: s.password,
                    subtitleLangs = e.getString("subtitle_langs") ?: s.subtitleLangs,
                ),
            )
        }
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }
}
