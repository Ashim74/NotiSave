package com.droidnova.notificationhistory.presentation.screens.notes

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.droidnova.notificationhistory.MainViewModel
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.data.db.NoteEntity
import com.droidnova.notificationhistory.presentation.components.EmptyState
import com.droidnova.notificationhistory.presentation.components.HistoryLoadingState
import com.droidnova.notificationhistory.presentation.components.ScreenTopBar
import com.droidnova.notificationhistory.presentation.navigation.Screens
import com.droidnova.notificationhistory.presentation.navigation.navigateToTab
import com.droidnova.notificationhistory.presentation.ui.theme.Dimens

/** Every sticky note, newest first, taped up a little crooked. A tap opens it in the editor. */
@Composable
fun NotesWallScreen(navController: NavController, mainViewModel: MainViewModel) {
    val notes by mainViewModel.notes.collectAsStateWithLifecycle()
    val deleted by mainViewModel.deletedNote.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val deletedText = stringResource(R.string.note_deleted)
    val undo = stringResource(R.string.keyword_undo)
    LaunchedEffect(deleted) {
        val note = deleted ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(deletedText, actionLabel = undo, duration = SnackbarDuration.Short)
        mainViewModel.finishNoteDelete(note, restore = result == SnackbarResult.ActionPerformed)
    }
    val context = LocalContext.current
    val pickHint = stringResource(R.string.note_pick_hint)
    var choosing by remember { mutableStateOf(false) }
    val writeNew = { mainViewModel.startNote(text = "", author = "") }

    Scaffold(
        topBar = {
            ScreenTopBar(title = stringResource(R.string.notes_wall_title), onBack = { navController.popBackStack() })
        },
        floatingActionButton = {
            Box {
                FloatingActionButton(onClick = { choosing = true }) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.note_new))
                }
                DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.note_from_message)) },
                        leadingIcon = { Icon(Icons.Outlined.Forum, contentDescription = null) },
                        onClick = {
                            choosing = false
                            Toast.makeText(context, pickHint, Toast.LENGTH_LONG).show()
                            navController.navigateToTab(Screens.History.route)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.note_write_own)) },
                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                        onClick = {
                            choosing = false
                            writeNew()
                        }
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        val list = notes
        when {
            list == null -> HistoryLoadingState(Modifier.fillMaxSize().padding(padding))
            list.isEmpty() -> EmptyState(
                title = stringResource(R.string.notes_empty),
                description = stringResource(R.string.notes_empty_desc),
                icon = Icons.AutoMirrored.Outlined.StickyNote2,
                modifier = Modifier.fillMaxSize().padding(padding)
            )
            else -> LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Adaptive(150.dp),
                modifier = Modifier.fillMaxSize().padding(padding),
                // Room at the end so the last note is not under the add button.
                contentPadding = PaddingValues(
                    start = Dimens.ScreenHorizontal, end = Dimens.ScreenHorizontal, top = 8.dp, bottom = 96.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalItemSpacing = 14.dp
            ) {
                items(list, key = { it.id }) { note ->
                    WallNote(note, onClick = { mainViewModel.editNote(note) }, modifier = Modifier.animateItem())
                }
            }
        }
    }
}

@Composable
private fun WallNote(note: NoteEntity, onClick: () -> Unit, modifier: Modifier) {
    val style = NoteStyle.of(note.style)
    StickyPaper(
        style = style,
        // From the id, so a note always hangs at the same angle.
        modifier = modifier
            .fillMaxWidth()
            .rotate((note.id % 5 - 2) * 0.8f)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = note.text,
                style = noteTextStyle(style, note.handwriting),
                maxLines = 9,
                overflow = TextOverflow.Ellipsis
            )
            if (note.author.isNotBlank()) {
                Text(
                    text = "— " + note.author,
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 8.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(style.ink).copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
