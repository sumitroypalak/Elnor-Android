package com.elnor.app

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

// Dialogs and menus open in windows of their own, ABOVE the lock screen. So while the app is locked
// they are not shown at all. Their state lives with the caller, so they come back after unlocking.
// Always use these instead of the Compose ones (LockAwareWindowsTest checks it).

@Composable
private fun appLocked(): Boolean {
    val locked by AppLock.locked.collectAsState()
    return locked
}

@Composable
internal fun LockAwareDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit
) {
    if (!appLocked()) Dialog(onDismissRequest, properties, content)
}

@Composable
internal fun LockAwareAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties()
) {
    if (!appLocked()) {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
            title = title,
            text = text,
            properties = properties
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LockAwareDatePickerDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!appLocked()) {
        DatePickerDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
            content = content
        )
    }
}

@Composable
internal fun LockAwareDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    DropdownMenu(
        expanded = expanded && !appLocked(),
        onDismissRequest = onDismissRequest,
        content = content
    )
}
