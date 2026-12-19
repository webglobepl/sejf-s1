package pl.webglobe.sejf

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay

@Composable
fun NotesSection(model: SejfModel, enabled: Boolean) {
    IosSection(header = stringResource(R.string.notes_header, model.notes.size)) {
        IosRow(onClick = { model.editing = Vault.Note() }, enabled = enabled) {
            IosLabel(stringResource(R.string.new_note), Icons.Outlined.EditNote, Ios.colors.tint, enabled = enabled)
        }
        model.notes.forEach { note ->
            IosSeparator(inset = 50.dp)
            NoteRow(note, enabled, onOpen = { model.editing = note }, onDelete = { model.removingNote = note })
        }
        if (model.notesError.isNotEmpty()) {
            IosSeparator()
            IosRow { Text(model.notesError, style = Ios.footnote, color = Ios.colors.red) }
        }
    }
}

@Composable
private fun NoteRow(note: Vault.Note, enabled: Boolean, onOpen: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val untitled = stringResource(R.string.untitled)
    val delete = stringResource(R.string.delete)
    val state = rememberSwipeToDismissBoxState()
    LaunchedEffect(state.currentValue) {
        if (state.currentValue == SwipeToDismissBoxValue.EndToStart) {
            onDelete()
            state.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        gesturesEnabled = enabled,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(Ios.colors.red).padding(end = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(delete, style = Ios.body, color = Color.White)
            }
        },
        modifier = Modifier.semantics {
            customActions = listOf(CustomAccessibilityAction(delete) { onDelete(); true })
        },
    ) {
        IosRow(modifier = Modifier.background(Ios.colors.cell), onClick = onOpen, enabled = enabled) {
            Icon(Icons.Outlined.Description, contentDescription = null, tint = Ios.colors.tint, modifier = Modifier.size(22.dp))
            Text(
                note.label(untitled),
                style = Ios.body,
                color = Ios.colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                DateUtils.formatDateTime(
                    context,
                    note.modified,
                    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
                ),
                style = Ios.caption,
                color = Ios.colors.secondary,
            )
        }
    }
}

@Composable
fun NoteEditor(vault: Vault, initial: Vault.Note, onActivity: () -> Unit, onClose: () -> Unit) {
    var draft by remember { mutableStateOf(initial) }
    var saved by remember { mutableStateOf(initial) }
    var failed by remember { mutableStateOf(false) }
    val title = remember { FocusRequester() }
    val body = remember { FocusRequester() }
    val noteText = stringResource(R.string.note_text)

    fun save() {
        if (draft == saved || draft.isEmpty) {
            failed = false
            return
        }
        try {
            val next = draft.copy(modified = System.currentTimeMillis())
            vault.saveNote(next)
            saved = next
            draft = next
            failed = false
        } catch (error: Exception) {
            failed = true
        }
    }

    fun close() {
        save()
        if (!failed) onClose()
    }

    LaunchedEffect(Unit) { if (draft.isEmpty) title.requestFocus() }
    LaunchedEffect(draft) {
        onActivity()
        delay(350)
        save()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { save() }
    BackHandler { close() }

    val keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, autoCorrectEnabled = false)

    Column(
        Modifier
            .fillMaxSize()
            .background(Ios.colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Box(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 8.dp)) {
            Text(stringResource(R.string.note), style = Ios.headline, color = Ios.colors.label, modifier = Modifier.align(Alignment.Center))
            IosTextButton(stringResource(R.string.done), Modifier.align(Alignment.CenterEnd), bold = true) { close() }
        }
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BasicTextField(
                value = draft.title,
                onValueChange = { draft = draft.copy(title = it) },
                textStyle = Ios.title2.copy(color = Ios.colors.label),
                singleLine = true,
                cursorBrush = SolidColor(Ios.colors.tint),
                keyboardOptions = keyboard.copy(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { body.requestFocus() }),
                modifier = Modifier.fillMaxWidth().focusRequester(title),
                decorationBox = { field ->
                    Box {
                        if (draft.title.isEmpty()) Text(stringResource(R.string.title), style = Ios.title2, color = Ios.colors.secondary.copy(alpha = 0.3f))
                        field()
                    }
                },
            )
            HorizontalDivider(thickness = 0.5.dp, color = Ios.colors.separator)
            BasicTextField(
                value = draft.text,
                onValueChange = { draft = draft.copy(text = it) },
                textStyle = Ios.body.copy(color = Ios.colors.label),
                cursorBrush = SolidColor(Ios.colors.tint),
                keyboardOptions = keyboard,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .focusRequester(body)
                    .semantics { contentDescription = noteText },
                decorationBox = { field ->
                    Box {
                        if (draft.text.isEmpty()) Text(stringResource(R.string.start_writing), style = Ios.body, color = Ios.colors.secondary)
                        field()
                    }
                },
            )
            when {
                failed -> Text(stringResource(R.string.not_saved), style = Ios.body, color = Ios.colors.red)
                draft.isEmpty && !saved.isEmpty -> Text(stringResource(R.string.empty_note_hint), style = Ios.body, color = Ios.colors.label)
                !saved.isEmpty && draft == saved -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(13.dp), tint = Ios.colors.secondary)
                    Spacer(Modifier.size(4.dp))
                    Text(stringResource(R.string.saved_label), style = Ios.footnote, color = Ios.colors.secondary)
                }
            }
        }
    }
}
