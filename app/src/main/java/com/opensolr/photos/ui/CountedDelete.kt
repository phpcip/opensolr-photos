package com.opensolr.photos.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.opensolr.photos.R
import com.opensolr.photos.ui.theme.LocalPalette

/**
 * The question before something goes for good. One item: a yes is enough. More than one: how many go has to be typed,
 * so no tap in a row, and no finger on the wrong button, ever takes a library away.
 */
@Composable
fun CountedDelete(title: String, text: String, count: Int, onDismiss: () -> Unit, okLabel: String? = null, noLabel: String? = null, onDelete: () -> Unit) {
    val p = LocalPalette.current
    var typed by remember(count) { mutableStateOf("") }
    val sure = count <= 1 || typed == count.toString()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            KeyboardBack()
            Column {
                Text(text)
                if (count > 1) {
                    Spacer(Modifier.height(14.dp))
                    Text(stringResource(if (okLabel == null) R.string.delete_type_count else R.string.confirm_type_count, count.toString()), color = p.ink)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = typed, onValueChange = { v -> typed = v.filter { it.isDigit() }.take(9) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.hairline, cursorColor = p.accent, focusedTextColor = p.ink, unfocusedTextColor = p.ink),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            com.opensolr.photos.ui.DialogDock {
                TextButton(onClick = onDismiss) { Text(noLabel ?: stringResource(R.string.cancel), color = p.ink) }
                TextButton(onClick = onDelete, enabled = sure) { Text(okLabel ?: stringResource(R.string.delete), color = if (sure) p.accent else p.muted) }
            }
        },
        containerColor = p.paper,
        titleContentColor = p.ink,
        textContentColor = p.muted,
    )
}
