package pl.webglobe.sejf

import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.material.icons.filled.Settings
import java.io.File
import androidx.compose.material.icons.filled.Warning
import android.view.inputmethod.EditorInfo
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.ExperimentalComposeUiApi
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Pending
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity

class CreateDocumentFor : ActivityResultContract<Vault.Entry, Uri?>() {
    override fun createIntent(context: Context, input: Vault.Entry): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(mimeType(input.name))
            .putExtra(Intent.EXTRA_TITLE, input.name)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}

@Composable
fun SejfApp(model: SejfModel, activity: FragmentActivity) {
    val dark = model.dark
    val view = LocalView.current
    LaunchedEffect(dark) {
        WindowCompat.getInsetsController(activity.window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    IosTheme(dark) {
        PrivateKeyboard {
            Screens(model, activity)
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PrivateKeyboard(content: @Composable () -> Unit) {
    val interceptor = remember {
        PlatformTextInputInterceptor { request, next ->
            val private = PlatformTextInputMethodRequest { info ->
                request.createInputConnection(info).also {
                    info.imeOptions = info.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                }
            }
            next.startInputMethod(private)
        }
    }
    InterceptPlatformTextInput(interceptor, content)
}

@Composable
private fun Screens(model: SejfModel, activity: FragmentActivity) {
    val vault = model.vault
    if (vault == null) {
        UnlockScreen(model, activity)
    } else {
        val preview = model.preview
        val editing = model.editing
        when {
            preview != null -> PreviewScreen(preview) { model.closePreview() }
            model.settingsOpen -> SettingsScreen(model, activity)
            editing != null -> NoteEditor(vault, editing, onActivity = model::touched) {
                model.editing = null
                model.reloadNotes()
            }
            else -> Contents(model)
        }
    }
}

@Composable
fun IosTextButton(
    text: String,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
    enabled: Boolean = true,
    color: Color = Ios.colors.tint,
    onClick: () -> Unit,
) {
    Text(
        text,
        style = if (bold) Ios.headline else Ios.body,
        color = color.copy(alpha = if (enabled) 1f else 0.35f),
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { role = Role.Button }
            .padding(horizontal = 8.dp, vertical = 8.dp),
    )
}

@Composable
fun ThemeToggle(model: SejfModel) {
    val label = stringResource(if (model.dark) R.string.theme_light else R.string.theme_dark)
    Icon(
        if (model.dark) Icons.Filled.LightMode else Icons.Filled.DarkMode,
        contentDescription = label,
        tint = Ios.colors.tint,
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable { model.toggleTheme() }
            .padding(10.dp)
            .size(22.dp),
    )
}

@Composable
private fun UnlockScreen(model: SejfModel, activity: FragmentActivity) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Ios.colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        UnlockContent(model, activity)
        Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { ThemeToggle(model) }
    }
}

@Composable
private fun UnlockContent(model: SejfModel, activity: FragmentActivity) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
    ) {
        Image(
            painter = painterResource(R.drawable.logo),
            contentDescription = null,
            modifier = Modifier.size(112.dp).clip(RoundedCornerShape(25.dp)),
        )
        Text(stringResource(R.string.app_name), style = Ios.largeTitle, color = Ios.colors.label)
        if (model.incoming != null) {
            Text(stringResource(R.string.unlock_incoming), style = Ios.callout, color = Ios.colors.label, textAlign = TextAlign.Center)
        }
        val enabled = !model.unlocking
        val secret = model.needsSecret
        if (secret != null) {
            SecretUnlock(model, secret)
        } else Text(
            stringResource(R.string.unlock),
            style = Ios.body,
            color = Color.White,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Ios.colors.tint.copy(alpha = if (enabled) 1f else 0.4f))
                .clickable(enabled = enabled) { model.unlock(activity) }
                .semantics { role = Role.Button }
                .padding(horizontal = 14.dp, vertical = 7.dp),
        )
        model.unlockError?.let {
            Text(stringResource(it), style = Ios.body, color = Ios.colors.label, textAlign = TextAlign.Center)
        }
        if (model.keyLost && !model.unlocking) {
            IosTextButton(stringResource(R.string.reset_vault)) { model.resetting = true }
        }
        Text(
            stringResource(R.string.unlock_hint),
            style = Ios.footnote,
            color = Ios.colors.secondary,
            textAlign = TextAlign.Center,
        )
        Text("Maciej Malinowski - webglobe.pl", style = Ios.caption, color = Ios.colors.secondary)
    }
    if (model.resetting) {
        IosAlert(
            title = stringResource(R.string.reset_title),
            message = stringResource(R.string.reset_message),
            buttons = listOf(
                AlertButton(stringResource(R.string.reset_confirm), AlertRole.DESTRUCTIVE) { model.resetVault() },
                AlertButton(stringResource(R.string.cancel), AlertRole.CANCEL) { model.resetting = false },
            ),
            onDismiss = { model.resetting = false },
        )
    }
    if (model.erasing) {
        IosAlert(
            title = stringResource(R.string.erase_title),
            message = stringResource(R.string.erase_message),
            buttons = listOf(
                AlertButton(stringResource(R.string.erase_confirm), AlertRole.DESTRUCTIVE) { model.eraseApp(activity) },
                AlertButton(stringResource(R.string.cancel), AlertRole.CANCEL) { model.erasing = false },
            ),
            onDismiss = { model.erasing = false },
        )
    }
}

@Composable
private fun Contents(model: SejfModel) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        model.awaitingExternal = false
        model.picked(it)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        model.awaitingExternal = false
        model.picked(it)
    }
    val hideFlow = remember { HideFlow() }
    HideFlowDialogs(hideFlow)
    var choosingSource by remember { mutableStateOf(false) }
    if (choosingSource) {
        IosAlert(
            title = stringResource(R.string.move_to_vault),
            message = stringResource(R.string.source_message),
            buttons = listOf(
                AlertButton(stringResource(R.string.source_file)) {
                    choosingSource = false
                    model.awaitingExternal = true
                    pick.launch(arrayOf("*/*"))
                },
                AlertButton(stringResource(R.string.source_gallery)) {
                    choosingSource = false
                    model.awaitingExternal = true
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                },
                AlertButton(stringResource(R.string.source_app)) {
                    choosingSource = false
                    hideFlow.choosing = true
                },
                AlertButton(stringResource(R.string.cancel), AlertRole.CANCEL) { choosingSource = false },
            ),
            onDismiss = { choosingSource = false },
        )
    }
    val create = rememberLauncherForActivityResult(CreateDocumentFor()) { uri ->
        model.awaitingExternal = false
        model.exporting?.let { model.export(it, uri) }
    }
    val busy = model.worker != null
    var removingDamaged by remember { mutableStateOf<File?>(null) }
    Column(
        Modifier
            .fillMaxSize()
            .background(Ios.colors.grouped)
            .statusBarsPadding(),
    ) {
        Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            ThemeToggle(model)
            val settings = stringResource(R.string.settings)
            Icon(
                Icons.Filled.Settings,
                contentDescription = settings,
                tint = Ios.colors.tint,
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(enabled = !busy) { model.settingsOpen = true }
                    .padding(10.dp)
                    .size(22.dp),
            )
            val lock = stringResource(R.string.lock)
            Icon(
                Icons.Filled.Lock,
                contentDescription = lock,
                tint = Ios.colors.tint,
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .clickable { model.lock() }
                    .padding(10.dp)
                    .size(22.dp),
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 32.dp),
        ) {
            Text(
                stringResource(R.string.app_name),
                style = Ios.largeTitle,
                color = Ios.colors.label,
                modifier = Modifier.padding(start = 16.dp, top = 3.dp, bottom = 8.dp),
            )
            ActionSection(model, busy) { choosingSource = true }
            NotesSection(model, enabled = !busy)
            HiddenAppsSection(hideFlow, enabled = !busy)
            IosSection(header = stringResource(R.string.files_header, model.entries.size)) {
                model.entries.forEachIndexed { index, entry ->
                    if (index > 0) IosSeparator(inset = 50.dp)
                    EntryRow(
                        entry,
                        enabled = !busy,
                        removable = model.moving != entry.file,
                        onOpen = { model.open(entry) },
                        onExport = {
                            model.exporting = entry
                            model.awaitingExternal = true
                            create.launch(entry)
                        },
                        onRemove = { model.removing = entry },
                    )
                }
            }
            if (model.damaged.isNotEmpty()) {
                IosSection(
                    header = stringResource(R.string.damaged_header, model.damaged.size),
                    footer = stringResource(R.string.damaged_footer),
                ) {
                    model.damaged.forEachIndexed { index, file ->
                        if (index > 0) IosSeparator(inset = 50.dp)
                        IosRow(onClick = { removingDamaged = file }, enabled = !busy) {
                            IosLabel(
                                stringResource(if (file.name.endsWith(".s1note")) R.string.damaged_note else R.string.damaged_file),
                                Icons.Filled.Warning,
                                Ios.colors.red,
                                enabled = !busy,
                            )
                        }
                    }
                }
            }
        }
    }

    removingDamaged?.let { file ->
        IosAlert(
            title = stringResource(R.string.remove_damaged_title),
            message = stringResource(R.string.damaged_footer),
            buttons = listOf(
                AlertButton(stringResource(R.string.remove), AlertRole.DESTRUCTIVE) {
                    removingDamaged = null
                    model.removeDamaged(file)
                },
                AlertButton(stringResource(R.string.cancel), AlertRole.CANCEL) { removingDamaged = null },
            ),
            onDismiss = { removingDamaged = null },
        )
    }

    model.pending?.let { request ->
        val name = request.source.name
        val buttons = buildList {
            if (!request.copyOnly) {
                add(AlertButton(stringResource(R.string.move), AlertRole.DESTRUCTIVE) { model.importFile(request, move = true) })
            }
            add(AlertButton(stringResource(R.string.copy_only)) { model.importFile(request, move = false) })
            add(AlertButton(stringResource(R.string.cancel), AlertRole.CANCEL) { model.pending = null })
        }
        IosAlert(
            title = stringResource(if (request.copyOnly) R.string.copy_title else R.string.move_title),
            message = stringResource(
                when {
                    request.shared -> R.string.copy_message_shared
                    request.copyOnly -> R.string.copy_message_readonly
                    else -> R.string.move_message
                },
                name,
            ),
            buttons = buttons,
            onDismiss = { model.pending = null },
        )
    }

    model.removing?.let { entry ->
        IosAlert(
            title = stringResource(R.string.remove_title),
            message = entry.name,
            buttons = listOf(
                AlertButton(stringResource(R.string.remove), AlertRole.DESTRUCTIVE) {
                    model.removing = null
                    model.remove(entry)
                },
                AlertButton(stringResource(R.string.cancel), AlertRole.CANCEL) { model.removing = null },
            ),
            onDismiss = { model.removing = null },
        )
    }

    model.removingNote?.let { note ->
        IosAlert(
            title = stringResource(R.string.delete_note_title),
            message = note.label(stringResource(R.string.untitled)),
            buttons = listOf(
                AlertButton(stringResource(R.string.delete), AlertRole.DESTRUCTIVE) {
                    model.removingNote = null
                    model.deleteNote(note)
                },
                AlertButton(stringResource(R.string.cancel), AlertRole.CANCEL) { model.removingNote = null },
            ),
            onDismiss = { model.removingNote = null },
        )
    }
}

@Composable
private fun ActionSection(model: SejfModel, busy: Boolean, onPick: () -> Unit) {
    IosSection(footer = stringResource(R.string.footer)) {
        val progress = model.progress
        when {
            busy -> {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val label = when {
                        progress == null -> stringResource(if (model.previewing) R.string.opening_preview else R.string.exporting)
                        progress == 0.0 -> stringResource(R.string.checking)
                        progress < 0.5 -> stringResource(R.string.encrypting)
                        else -> stringResource(R.string.verifying)
                    }
                    Text(label, style = Ios.body, color = Ios.colors.label)
                    if (progress == null || progress == 0.0) {
                        LinearProgressIndicator(
                            Modifier.fillMaxWidth(),
                            color = Ios.colors.tint,
                            trackColor = Ios.colors.separator,
                            strokeCap = StrokeCap.Round,
                        )
                    } else {
                        LinearProgressIndicator(
                            progress = { progress.toFloat() },
                            modifier = Modifier.fillMaxWidth(),
                            color = Ios.colors.tint,
                            trackColor = Ios.colors.separator,
                            strokeCap = StrokeCap.Round,
                            gapSize = 0.dp,
                            drawStopIndicator = {},
                        )
                    }
                }
                IosSeparator()
                IosRow(onClick = { model.cancel() }, enabled = !model.cancelling) {
                    Text(
                        stringResource(if (model.cancelling) R.string.cancelling else R.string.cancel),
                        style = Ios.body,
                        color = Ios.colors.tint.copy(alpha = if (model.cancelling) 0.35f else 1f),
                    )
                }
            }
            model.moving != null -> {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.deleting_original), style = Ios.body, color = Ios.colors.label)
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = Ios.colors.tint, trackColor = Ios.colors.separator)
                }
                IosSeparator()
                IosRow {
                    Text(stringResource(R.string.copy_already), style = Ios.footnote, color = Ios.colors.label)
                }
            }
            else -> IosRow(onClick = onPick, enabled = model.loaded) {
                IosLabel(stringResource(R.string.move_to_vault), Icons.Filled.EnhancedEncryption, Ios.colors.tint, enabled = model.loaded)
            }
        }
        if (model.message.isNotEmpty()) {
            IosSeparator()
            IosRow { Text(model.message, style = Ios.callout, color = Ios.colors.label) }
        }
    }
}

@Composable
private fun EntryRow(
    entry: Vault.Entry,
    enabled: Boolean,
    removable: Boolean,
    onOpen: () -> Unit,
    onExport: () -> Unit,
    onRemove: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val hint = stringResource(R.string.opens_preview)
    val alpha = if (enabled) 1f else 0.35f
    Row(
        modifier = Modifier.fillMaxWidth().height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .height(48.dp)
                .clickable(enabled = enabled, onClick = onOpen)
                .semantics { onClick(label = hint) { onOpen(); true } }
                .padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Filled.Description, contentDescription = null, tint = Ios.colors.label.copy(alpha = alpha), modifier = Modifier.size(22.dp))
            Text(
                entry.name,
                style = Ios.body,
                color = Ios.colors.label.copy(alpha = alpha),
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
        }
        Box {
            val options = stringResource(R.string.options_for, entry.name)
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(enabled = enabled) { menu = true }
                    .semantics {
                        contentDescription = options
                        role = Role.Button
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Pending, contentDescription = null, tint = Ios.colors.tint.copy(alpha = alpha), modifier = Modifier.size(24.dp))
            }
            DropdownMenu(
                expanded = menu,
                onDismissRequest = { menu = false },
                shape = RoundedCornerShape(13.dp),
                containerColor = Ios.colors.cell,
                modifier = Modifier.widthIn(min = 250.dp),
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.export_plain), style = Ios.body, color = Ios.colors.label) },
                    trailingIcon = { Icon(Icons.Outlined.IosShare, contentDescription = null, tint = Ios.colors.label) },
                    onClick = {
                        menu = false
                        onExport()
                    },
                )
                IosSeparator(inset = 0.dp)
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.remove_from_vault), style = Ios.body, color = Ios.colors.red.copy(alpha = if (removable) 1f else 0.35f)) },
                    trailingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = Ios.colors.red.copy(alpha = if (removable) 1f else 0.35f)) },
                    enabled = removable,
                    onClick = {
                        menu = false
                        onRemove()
                    },
                )
            }
        }
    }
}
