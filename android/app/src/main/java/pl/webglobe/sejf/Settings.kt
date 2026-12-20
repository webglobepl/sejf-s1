package pl.webglobe.sejf

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.NoEncryption
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.fragment.app.FragmentActivity

private enum class SecretMode { SET, CHANGE, REMOVE }

private class SecretRequest(val mode: SecretMode, val kind: SecretKind)

@Composable
fun SecretField(
    value: String,
    onValueChange: (String) -> Unit,
    kind: SecretKind,
    placeholder: String,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Done,
    onAction: () -> Unit = {},
) {
    var visible by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = { text -> onValueChange(if (kind == SecretKind.PIN) text.filter { it in '0'..'9' }.take(32) else text.take(256)) },
        textStyle = Ios.body.copy(color = Ios.colors.label),
        singleLine = true,
        cursorBrush = SolidColor(Ios.colors.tint),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (kind == SecretKind.PIN) KeyboardType.NumberPassword else KeyboardType.Password,
            autoCorrectEnabled = false,
            imeAction = imeAction,
        ),
        keyboardActions = KeyboardActions(onDone = { onAction() }, onNext = { onAction() }),
        modifier = modifier.fillMaxWidth().semantics { contentDescription = placeholder },
        decorationBox = { field ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, style = Ios.body, color = Ios.colors.secondary.copy(alpha = 0.6f))
                    field()
                }
                Icon(
                    if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = stringResource(if (visible) R.string.hide_secret else R.string.show_secret),
                    tint = Ios.colors.secondary,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(22.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .clickable { visible = !visible },
                )
            }
        },
    )
}

@Composable
private fun NavigationBar(title: String, leading: @Composable () -> Unit = {}, trailing: @Composable () -> Unit = {}) {
    Box(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 8.dp)) {
        Box(Modifier.align(Alignment.CenterStart)) { leading() }
        Text(title, style = Ios.headline, color = Ios.colors.label, modifier = Modifier.align(Alignment.Center))
        Box(Modifier.align(Alignment.CenterEnd)) { trailing() }
    }
}

@Composable
fun SettingsScreen(model: SejfModel, activity: FragmentActivity) {
    var request by remember { mutableStateOf<SecretRequest?>(null) }
    val current = request
    if (current != null) {
        SecretForm(model, activity, current) { request = null }
        return
    }
    BackHandler { model.settingsOpen = false }
    Column(Modifier.fillMaxSize().background(Ios.colors.grouped).statusBarsPadding().navigationBarsPadding()) {
        NavigationBar(stringResource(R.string.settings), trailing = {
            IosTextButton(stringResource(R.string.done), bold = true) { model.settingsOpen = false }
        })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            IosSection(header = stringResource(R.string.appearance)) {
                IosRow(onClick = { model.toggleTheme() }) {
                    IosLabel(stringResource(R.string.dark_mode), Icons.Filled.DarkMode, Ios.colors.label, iconColor = Ios.colors.tint)
                    Spacer(Modifier.weight(1f))
                    Switch(
                        checked = model.dark,
                        onCheckedChange = { model.toggleTheme() },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = Color(0xFF34C759),
                            checkedThumbColor = Color.White,
                            checkedBorderColor = Color.Transparent,
                            uncheckedTrackColor = Ios.colors.separator,
                            uncheckedThumbColor = Color.White,
                            uncheckedBorderColor = Color.Transparent,
                        ),
                    )
                }
            }
            IosSection(header = stringResource(R.string.language)) {
                val chosen = remember { AppLanguage.current(activity) }
                AppLanguage.tags.forEachIndexed { index, tag ->
                    if (index > 0) IosSeparator(inset = 50.dp)
                    IosRow(onClick = { AppLanguage.set(activity, tag) }) {
                        IosLabel(
                            when (tag) {
                                "" -> stringResource(R.string.language_system)
                                "pl" -> "Polski"
                                else -> "English"
                            },
                            Icons.Filled.Language,
                            Ios.colors.label,
                            iconColor = if (index == 0) Ios.colors.tint else Color.Transparent,
                        )
                        Spacer(Modifier.weight(1f))
                        if (chosen == tag) Icon(Icons.Filled.Check, contentDescription = null, tint = Ios.colors.tint, modifier = Modifier.size(20.dp))
                    }
                }
            }
            IosSection(header = stringResource(R.string.app_icon), footer = stringResource(R.string.app_icon_footer)) {
                val icon = remember { AppIcon.current(activity) }
                var pending by remember { mutableStateOf<AppIcon?>(null) }
                pending?.let { choice ->
                    IosAlert(
                        title = stringResource(R.string.icon_change_title, stringResource(choice.label)),
                        message = stringResource(R.string.icon_change_message),
                        buttons = listOf(
                            AlertButton(stringResource(R.string.icon_change_confirm)) {
                                pending = null
                                AppIcon.set(activity, choice)
                            },
                            AlertButton(stringResource(R.string.cancel), AlertRole.CANCEL) { pending = null },
                        ),
                        onDismiss = { pending = null },
                    )
                }
                AppIcon.entries.forEachIndexed { index, option ->
                    if (index > 0) IosSeparator(inset = 62.dp)
                    IosRow(onClick = { if (option != icon) pending = option }) {
                        val bitmap = remember(option) {
                            ContextCompat.getDrawable(activity, option.icon)!!.toBitmap(96, 96).asImageBitmap()
                        }
                        Image(bitmap, contentDescription = null, modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)))
                        Text(stringResource(option.label), style = Ios.body, color = Ios.colors.label, modifier = Modifier.padding(start = 12.dp).weight(1f))
                        if (icon == option) Icon(Icons.Filled.Check, contentDescription = null, tint = Ios.colors.tint, modifier = Modifier.size(20.dp))
                    }
                }
            }
            val kind = model.secretKind
            IosSection(header = stringResource(R.string.vault_code), footer = stringResource(R.string.vault_code_footer)) {
                IosRow {
                    IosLabel(
                        stringResource(
                            when (kind) {
                                SecretKind.PIN -> R.string.code_pin_on
                                SecretKind.PASSWORD -> R.string.code_password_on
                                null -> R.string.code_off
                            },
                        ),
                        Icons.Filled.Key,
                        Ios.colors.label,
                        iconColor = Ios.colors.tint,
                    )
                }
                val enabled = !model.securing
                if (kind == null) {
                    IosSeparator(inset = 50.dp)
                    IosRow(onClick = { request = SecretRequest(SecretMode.SET, SecretKind.PIN) }, enabled = enabled) {
                        IosLabel(stringResource(R.string.set_pin), Icons.Filled.Pin, Ios.colors.tint, enabled = enabled)
                    }
                    IosSeparator(inset = 50.dp)
                    IosRow(onClick = { request = SecretRequest(SecretMode.SET, SecretKind.PASSWORD) }, enabled = enabled) {
                        IosLabel(stringResource(R.string.set_password), Icons.Filled.Password, Ios.colors.tint, enabled = enabled)
                    }
                } else {
                    IosSeparator(inset = 50.dp)
                    IosRow(onClick = { request = SecretRequest(SecretMode.CHANGE, kind) }, enabled = enabled) {
                        IosLabel(stringResource(R.string.change_code), Icons.Filled.LockReset, Ios.colors.tint, enabled = enabled)
                    }
                    IosSeparator(inset = 50.dp)
                    IosRow(onClick = { request = SecretRequest(SecretMode.REMOVE, kind) }, enabled = enabled) {
                        IosLabel(stringResource(R.string.remove_code), Icons.Filled.NoEncryption, Ios.colors.red, enabled = enabled)
                    }
                }
            }
            model.settingsMessage?.let {
                Text(it, style = Ios.footnote, color = Ios.colors.label, modifier = Modifier.padding(horizontal = 32.dp))
            }
        }
    }
}

@Composable
private fun SecretForm(model: SejfModel, activity: FragmentActivity, request: SecretRequest, onClose: () -> Unit) {
    var kind by remember { mutableStateOf(request.kind) }
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    val second = remember { FocusRequester() }
    val third = remember { FocusRequester() }
    val oldKind = model.secretKind
    val needsCurrent = request.mode != SecretMode.SET && oldKind != null
    val needsNew = request.mode != SecretMode.REMOVE
    val mismatch = stringResource(R.string.codes_differ)
    val tooShort = stringResource(if (kind == SecretKind.PIN) R.string.pin_rule else R.string.password_rule)

    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) {
        model.settingsMessage = null
        first.requestFocus()
    }

    fun submit() {
        if (model.securing) return
        error = null
        if (needsNew) {
            if (!model.validSecret(kind, next)) {
                error = tooShort
                return
            }
            if (next != repeat) {
                error = mismatch
                return
            }
        }
        model.changeSecret(
            activity,
            current.takeIf { needsCurrent },
            kind.takeIf { needsNew },
            next.takeIf { needsNew },
        ) {
            current = ""
            next = ""
            repeat = ""
            onClose()
        }
    }

    val title = stringResource(
        when (request.mode) {
            SecretMode.SET -> if (kind == SecretKind.PIN) R.string.set_pin else R.string.set_password
            SecretMode.CHANGE -> R.string.change_code
            SecretMode.REMOVE -> R.string.remove_code
        },
    )
    Column(Modifier.fillMaxSize().background(Ios.colors.grouped).statusBarsPadding().navigationBarsPadding().imePadding()) {
        NavigationBar(
            title,
            leading = { IosTextButton(stringResource(R.string.cancel), onClick = onClose) },
            trailing = {
                IosTextButton(
                    stringResource(if (request.mode == SecretMode.REMOVE) R.string.remove_code_short else R.string.save),
                    bold = true,
                    enabled = !model.securing,
                ) { submit() }
            },
        )
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            if (needsCurrent && oldKind != null) {
                IosSection(header = stringResource(if (oldKind == SecretKind.PIN) R.string.current_pin else R.string.current_password)) {
                    IosRow {
                        SecretField(
                            current,
                            { current = it },
                            oldKind,
                            stringResource(if (oldKind == SecretKind.PIN) R.string.current_pin else R.string.current_password),
                            Modifier.focusRequester(first),
                            imeAction = if (needsNew) ImeAction.Next else ImeAction.Done,
                            onAction = { if (needsNew) second.requestFocus() else submit() },
                        )
                    }
                }
            }
            if (needsNew) {
                if (request.mode == SecretMode.CHANGE) {
                    IosSection(header = stringResource(R.string.code_type)) {
                        SecretKind.entries.forEachIndexed { index, option ->
                            if (index > 0) IosSeparator()
                            IosRow(onClick = {
                                kind = option
                                next = ""
                                repeat = ""
                            }) {
                                Text(
                                    stringResource(if (option == SecretKind.PIN) R.string.pin else R.string.password),
                                    style = Ios.body,
                                    color = Ios.colors.label,
                                    modifier = Modifier.weight(1f),
                                )
                                if (kind == option) Icon(Icons.Filled.Check, contentDescription = null, tint = Ios.colors.tint, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
                val newLabel = stringResource(if (kind == SecretKind.PIN) R.string.new_pin else R.string.new_password)
                IosSection(header = newLabel, footer = "$tooShort ${stringResource(R.string.vault_code_footer)}") {
                    IosRow {
                        SecretField(
                            next,
                            { next = it },
                            kind,
                            newLabel,
                            if (needsCurrent) Modifier.focusRequester(second) else Modifier.focusRequester(first),
                            imeAction = ImeAction.Next,
                            onAction = { third.requestFocus() },
                        )
                    }
                    IosSeparator()
                    IosRow {
                        SecretField(
                            repeat,
                            { repeat = it },
                            kind,
                            stringResource(R.string.repeat_code),
                            Modifier.focusRequester(third),
                            onAction = { submit() },
                        )
                    }
                }
            }
            val message = error ?: model.settingsMessage
            if (message != null) {
                Text(message, style = Ios.footnote, color = Ios.colors.red, modifier = Modifier.padding(horizontal = 32.dp))
            }
        }
    }
}

@Composable
fun SecretUnlock(model: SejfModel, kind: SecretKind) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun submit() {
        if (text.isEmpty()) return
        model.submitSecret(text)
        text = ""
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(if (kind == SecretKind.PIN) R.string.enter_pin else R.string.enter_password),
            style = Ios.body,
            color = Ios.colors.label,
            textAlign = TextAlign.Center,
        )
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Ios.colors.cell)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            SecretField(
                text,
                { text = it },
                kind,
                stringResource(if (kind == SecretKind.PIN) R.string.pin else R.string.password),
                Modifier.focusRequester(focus),
                onAction = { submit() },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IosTextButton(stringResource(R.string.cancel)) { model.cancelSecret() }
            IosTextButton(stringResource(R.string.open), bold = true, enabled = !model.checkingSecret && text.isNotEmpty()) { submit() }
        }
        model.secretError?.let {
            Text(it, style = Ios.body, color = Ios.colors.red, textAlign = TextAlign.Center)
        }
        Column(Modifier.padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(if (kind == SecretKind.PIN) R.string.forgot_pin else R.string.forgot_password),
                style = Ios.footnote,
                color = Ios.colors.secondary,
            )
            IosTextButton(stringResource(R.string.erase_app), color = Ios.colors.red) { model.erasing = true }
        }
    }
}
