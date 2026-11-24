package com.droidnova.notificationhistory.presentation.screens.app_settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.droidnova.notificationhistory.R
import com.droidnova.notificationhistory.utils.AppLanguage
import com.droidnova.notificationhistory.utils.Language

/** The name shown for the current choice: the language itself, or "Phone language". */
@Composable
fun languageLabel(): String {
    val tag = AppLanguage.current(LocalContext.current)
    return AppLanguage.supported.firstOrNull { it.tag.equals(tag, ignoreCase = true) }?.name
        ?: stringResource(R.string.language_phone)
}

/** Picks the app's language; "Phone language" follows the system. The app redraws in the new language at once. */
@Composable
fun LanguageDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val current = AppLanguage.current(context)
    val options = listOf(Language("", stringResource(R.string.language_phone))) + AppLanguage.supported
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.language_title)) },
        text = {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .selectableGroup(),
            ) {
                for (language in options) {
                    val chosen = language.tag.equals(current, ignoreCase = true)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = chosen, role = Role.RadioButton) {
                                onDismiss()
                                if (!chosen) context.findActivity()?.let { AppLanguage.set(it, language.tag) }
                            }
                            .padding(vertical = 8.dp),
                    ) {
                        RadioButton(selected = chosen, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(language.name, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
