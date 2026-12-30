package com.droidnova.notificationhistory.presentation.screens.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.db.NoteEntity
import com.droidnova.notificationhistory.presentation.components.CrownBadge
import com.droidnova.notificationhistory.utils.NoteCard

/** Writes and styles one sticky note; what is on the paper is what gets saved and shared. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NoteEditorSheet(
    note: NoteEntity,
    isPremium: Boolean,
    onSave: (NoteEntity) -> Unit,
    onDelete: () -> Unit,
    /** A crowned paper was tapped. */
    onPremium: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var text by rememberSaveable(note) { mutableStateOf(note.text) }
    var style by rememberSaveable(note) { mutableStateOf(NoteStyle.of(note.style)) }
    var handwriting by rememberSaveable(note) { mutableStateOf(note.handwriting) }
    val edited = note.copy(text = text.trim(), style = style.name, handwriting = handwriting)

    ModalBottomSheet(
        onDismissRequest = { if (keepOnClose(note, edited)) onSave(edited) else onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            StickyPaper(style, Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth()) {
                    val textStyle = noteTextStyle(style, handwriting)
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it.take(MAX_NOTE_LENGTH) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 260.dp),
                        textStyle = textStyle,
                        cursorBrush = SolidColor(Color(style.ink)),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        decorationBox = { field ->
                            if (text.isEmpty()) {
                                Text(
                                    stringResource(R.string.note_hint),
                                    style = textStyle,
                                    color = Color(style.ink).copy(alpha = 0.6f)
                                )
                            }
                            field()
                        }
                    )
                    if (note.author.isNotBlank()) {
                        Text(
                            text = "— " + note.author,
                            modifier = Modifier
                                .align(Alignment.End)
                                .padding(top = 8.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color(style.ink).copy(alpha = 0.75f)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                NoteStyle.entries.forEach { option ->
                    val locked = option.premium && !isPremium
                    PaperChoice(
                        option = option,
                        selected = option == style,
                        locked = locked,
                        onClick = { if (locked) onPremium() else style = option }
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(value = handwriting, role = Role.Switch, onValueChange = { handwriting = it })
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.note_handwriting),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge
                )
                Switch(checked = handwriting, onCheckedChange = null)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (note.id != 0L) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
                IconButton(onClick = { NoteCard.share(context, edited) }, enabled = edited.text.isNotEmpty()) {
                    Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.content_description_share))
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { onSave(edited) },
                    enabled = edited.text.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.btn_save), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PaperChoice(option: NoteStyle, selected: Boolean, locked: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.note_paper, option.ordinal + 1)
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(option.brush(), CircleShape)
                .border(
                    if (selected) 3.dp else 1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = Color(option.ink), modifier = Modifier.size(18.dp))
            }
        }
        if (locked) CrownBadge(Modifier.align(Alignment.TopEnd), size = 18.dp)
    }
}
