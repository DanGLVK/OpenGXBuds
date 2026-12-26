package com.galaxybuds.client.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.galaxybuds.client.R
import com.galaxybuds.client.state.RenameError
import com.galaxybuds.client.state.RenameUiState

@Composable
fun RenameDialog(
    state: RenameUiState,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit,
    onSuccessDismiss: () -> Unit,
) {
    val nameState = rememberTextFieldState(initialText = state.currentName)
    LaunchedEffect(state.visible, state.currentName) {
        if (state.visible && state.currentName.isNotEmpty() && nameState.text.isEmpty()) {
            nameState.setTextAndPlaceCursorAtEnd(state.currentName)
        }
    }
    val name = nameState.text.toString()
    val maxBytes = state.maxBytes
    val nameBytes = name.toByteArray(Charsets.UTF_8).size
    val tooLong = maxBytes != null && nameBytes > maxBytes

    AlertDialog(
        onDismissRequest = {
            if (!state.submitting) {
                if (state.success) onSuccessDismiss() else onCancel()
            }
        },
        title = {
            Text(
                stringResource(
                    if (state.success) R.string.rename_ok_title else R.string.rename
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    state.success -> Text(stringResource(R.string.rename_ok_desc))
                    state.loading -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(stringResource(R.string.rename_reading_name))
                    }
                    else -> {
                        if (state.currentName.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.rename_current_name, state.currentName),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedTextField(
                            state = nameState,
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.rename_label)) },
                            placeholder = { Text(stringResource(R.string.rename_hint)) },
                            lineLimits = TextFieldLineLimits.SingleLine,
                            enabled = !state.submitting,
                            isError = state.error == RenameError.InvalidName || tooLong,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            onKeyboardAction = {
                                if (!state.submitting && name.isNotEmpty() && !tooLong) {
                                    onSubmit(name)
                                }
                            },
                            supportingText = if (maxBytes != null) {
                                {
                                    Text(
                                        if (tooLong) stringResource(R.string.rename_too_long, maxBytes)
                                        else stringResource(R.string.rename_byte_count, nameBytes, maxBytes)
                                    )
                                }
                            } else null,
                        )
                        state.error?.let { error ->
                            val message = when (error) {
                                RenameError.Unsupported -> R.string.rename_error_unsupported
                                RenameError.ConnectionFailed -> R.string.rename_error_connection
                                RenameError.InvalidName -> R.string.rename_error_invalid
                                RenameError.WriteFailed -> R.string.rename_error_write
                            }
                            Text(
                                text = stringResource(message),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.rename_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            when {
                state.loading -> Unit
                state.success -> TextButton(onClick = onSuccessDismiss) {
                    Text(stringResource(R.string.close))
                }
                else -> Button(
                    onClick = { onSubmit(name) },
                    enabled = !state.submitting && name.isNotEmpty() && !tooLong,
                ) {
                    if (state.submitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.rename_submitting))
                    } else {
                        Text(stringResource(R.string.rename))
                    }
                }
            }
        },
        dismissButton = {
            if (!state.loading && !state.success) {
                TextButton(onClick = onCancel, enabled = !state.submitting) {
                    Text(stringResource(R.string.cancel))
                }
            }
        },
    )
}
