package com.opensolr.photos.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.opensolr.photos.R
import com.opensolr.photos.data.Words
import com.opensolr.photos.ui.theme.LocalPalette

/**
 * One person's name replaced by another: typed, or picked from the people the library already has; then how many photos
 * change has to be typed. [everywhere]: on every photo that carries the name, else on the ticked ones. [onRemove]: the name
 * can also come off them instead.
 */
@Composable
fun RenamePerson(person: String, count: Int, everywhere: Boolean, suggest: suspend (String) -> List<String>, onDismiss: () -> Unit, onRemove: (() -> Unit)? = null, onRename: (String) -> Unit) {
    val p = LocalPalette.current
    val view = LocalView.current
    var typed by remember { mutableStateOf("") }
    var names by remember { mutableStateOf(emptyList<String>()) }
    var chosen by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(typed) { names = suggest(typed).filter { !it.equals(person, ignoreCase = true) } }
    val to = chosen
    if (to != null) {
        CountedDelete(
            title = stringResource(R.string.fc_rename_q, person, to),
            text = stringResource(if (everywhere) R.string.fc_rename_all else R.string.fc_rename_some, Actions.formatCount(count.toLong())), count = count,
            onDismiss = { chosen = null }, okLabel = stringResource(R.string.tg_replace),
        ) { onRename(to) }
        return
    }
    val clean = Words.tidy(typed.replace(',', ' '))
    val ready = clean.isNotEmpty() && clean != person
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (onRemove != null) person else stringResource(R.string.fc_rename_title, person)) },
        text = {
            KeyboardBack()
            Column {
                OutlinedTextField(
                    value = typed, onValueChange = { typed = it }, singleLine = true,
                    label = { Text(stringResource(R.string.fc_rename_new)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.hairline, cursorColor = p.accent, focusedTextColor = p.ink, unfocusedTextColor = p.ink, focusedLabelColor = p.accent, unfocusedLabelColor = p.muted),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Column(Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                    names.forEach { name ->
                        Text(
                            name, style = MaterialTheme.typography.bodyMedium, color = p.ink,
                            modifier = Modifier.fillMaxWidth().clickable { Haptics.tap(view); chosen = name }.padding(vertical = 11.dp, horizontal = 4.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            com.opensolr.photos.ui.DialogDock {
                if (onRemove != null) TextButton(onClick = onRemove) { Text(stringResource(R.string.fc_remove_go), color = p.accent) }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = p.ink) }
                TextButton(onClick = { chosen = clean }, enabled = ready) { Text(stringResource(R.string.tg_replace), color = if (ready) p.accent else p.muted) }
            }
        },
        containerColor = p.paper,
        titleContentColor = p.ink,
        textContentColor = p.muted,
    )
}
