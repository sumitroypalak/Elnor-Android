@file:OptIn(ExperimentalMaterial3Api::class)

package com.elnor.app

import android.os.Build
import android.view.View
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

// ----------------------------- Settings screen -----------------------------

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    trashRetention: TrashRetention,
    onTrashRetentionChange: (TrashRetention) -> Unit,
    appLockEnabled: Boolean,
    onOpenAppLock: () -> Unit,
    onOpenBackup: () -> Unit,
    onBack: () -> Unit,
    fontSize: FontSizeChoice,
    onFontSizeChange: (FontSizeChoice) -> Unit,
    dynamicColorSupported: Boolean,
    dynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
    hapticEnabled: Boolean,
    onHapticEnabledChange: (Boolean) -> Unit
) {
    val uriHandler = LocalUriHandler.current
    val bgColor = MaterialTheme.colorScheme.background
    // rememberSaveable: the dialog stays open if the screen is recreated (rotation, phone theme change)
    var showThemeDialog by rememberSaveable { mutableStateOf(false) }
    var showTrashDialog by rememberSaveable { mutableStateOf(false) }
    // A shorter time deletes notes at once, so it is only applied after the user confirms. Saved as
    // the stored text (null = no question open), because an enum cannot be saved as it is.
    var pendingShorterStorage by rememberSaveable { mutableStateOf<String?>(null) }
    val pendingShorter = pendingShorterStorage?.let { stored ->
        TrashRetention.entries.firstOrNull { it.storageValue == stored }
    }
    var showFontSizeDialog by rememberSaveable { mutableStateOf(false) }

    val topBarScroll = rememberLargeTopBarScroll()
    Scaffold(
        modifier = Modifier.nestedScroll(topBarScroll.nestedScrollConnection),
        containerColor = bgColor,
        topBar = {
            ElnorLargeTopBar(
                title = "Settings",
                bgColor = bgColor,
                scrollBehavior = topBarScroll,
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .centeredMaxWidth(ReadingMaxWidth)
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            // ---- Appearance ----
            SectionLabel("Appearance")
            SegmentedGroup(
                buildList<SegmentRow> {
                    // The current choice fades into the new one when it changes
                    add { shape ->
                        SegmentedRow(
                            shape = shape,
                            title = "Theme",
                            interaction = Modifier.clickable(role = Role.Button) { showThemeDialog = true }
                        ) {
                            Crossfade(
                                targetState = themeMode.label(),
                                animationSpec = Motion.effects(),
                                label = "themeLabel"
                            ) { label -> SegmentedSupportingText(label) }
                        }
                    }
                    // The size of all text
                    add { shape ->
                        SegmentedRow(
                            shape = shape,
                            title = "Font size",
                            interaction = Modifier.clickable(role = Role.Button) { showFontSizeDialog = true }
                        ) {
                            Crossfade(
                                targetState = fontSize.label(),
                                animationSpec = Motion.effects(),
                                label = "fontSizeLabel"
                            ) { label -> SegmentedSupportingText(label) }
                        }
                    }
                    // The colours of the wallpaper. Only phones with Android 12 or newer can do it,
                    // so the others do not see a switch that would do nothing.
                    if (dynamicColorSupported) {
                        add { shape ->
                            SegmentedRow(
                                shape = shape,
                                title = "Dynamic color",
                                // The whole row is the switch (better for screen readers and for thumbs)
                                interaction = Modifier.toggleable(
                                    value = dynamicColor,
                                    onValueChange = onDynamicColorChange,
                                    role = Role.Switch
                                ),
                                // onCheckedChange = null: the row is the button
                                trailing = { Switch(checked = dynamicColor, onCheckedChange = null) }
                            ) { SegmentedSupportingText("Use the colors of your wallpaper") }
                        }
                    }
                }
            )

            if (showThemeDialog) {
                ThemeDialog(
                    current = themeMode,
                    onSelect = { mode ->
                        showThemeDialog = false
                        if (mode != themeMode) onThemeModeChange(mode) // applies and saves, see ElnorRoot
                    },
                    onDismiss = { showThemeDialog = false }
                )
            }

            // ---- Feedback ----
            // The light vibrations (pin, delete, select, ...). On every phone.
            SectionLabel("Feedback")
            SegmentedGroup(
                listOf<SegmentRow>({ shape ->
                    SegmentedRow(
                        shape = shape,
                        title = "Haptic feedback",
                        interaction = Modifier.toggleable(
                            value = hapticEnabled,
                            onValueChange = onHapticEnabledChange,
                            role = Role.Switch
                        ),
                        trailing = { Switch(checked = hapticEnabled, onCheckedChange = null) }
                    ) { SegmentedSupportingText("Light vibration when you pin, delete or select") }
                })
            )

            // ---- Notes ----
            SectionLabel("Notes")
            SegmentedGroup(
                buildList<SegmentRow> {
                    // Android 13 and newer can add the "New note" tile of the Quick Settings panel from
                    // here (the system asks to confirm). Older phones add it by hand, see the README.
                    if (canRequestTile(Build.VERSION.SDK_INT)) {
                        add { shape ->
                            val tileContext = LocalContext.current
                            SegmentedRow(
                                shape = shape,
                                title = "Quick Settings tile",
                                interaction = Modifier.clickable(role = Role.Button) {
                                    requestAddNewNoteTile(tileContext)
                                }
                            ) { SegmentedSupportingText("Add a \"New note\" button to the notification panel") }
                        }
                    }
                    add { shape ->
                        SegmentedRow(
                            shape = shape,
                            title = "Keep deleted notes for",
                            interaction = Modifier.clickable(role = Role.Button) { showTrashDialog = true }
                        ) { SegmentedSupportingText(trashRetention.label()) }
                    }
                }
            )

            if (showTrashDialog) {
                TrashRetentionDialog(
                    current = trashRetention,
                    onSelect = { choice ->
                        showTrashDialog = false
                        when {
                            choice == trashRetention -> Unit
                            // Shorter: notes that are already older than that go for good, so ask first
                            choice.isShorterThan(trashRetention) -> pendingShorterStorage = choice.storageValue
                            else -> onTrashRetentionChange(choice)
                        }
                    },
                    onDismiss = { showTrashDialog = false }
                )
            }

            if (pendingShorter != null) {
                LockAwareAlertDialog(
                    onDismissRequest = { pendingShorterStorage = null },
                    title = { Text("Keep deleted notes for ${pendingShorter.label()}?", fontWeight = FontWeight.Bold) },
                    text = {
                        Text(
                            "Notes that have been in the Trash for more than ${pendingShorter.days} days " +
                                "will be deleted for good now. This cannot be undone."
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            pendingShorterStorage = null
                            onTrashRetentionChange(pendingShorter) // saves, then cleans the Trash, see ElnorRoot
                        }) {
                            Text("Change", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingShorterStorage = null }) { Text("Cancel") }
                    }
                )
            }

            if (showFontSizeDialog) {
                FontSizeDialog(
                    current = fontSize,
                    onSelect = { choice ->
                        showFontSizeDialog = false
                        if (choice != fontSize) onFontSizeChange(choice) // applies and saves, see ElnorRoot
                    },
                    onDismiss = { showFontSizeDialog = false }
                )
            }

            // ---- Data & privacy ----
            SectionLabel("Data & privacy")
            SegmentedGroup(
                listOf<SegmentRow>(
                    { shape ->
                        SegmentedRow(
                            shape = shape,
                            title = "Backup & restore",
                            interaction = Modifier.clickable(role = Role.Button) { onOpenBackup() }
                        ) { SegmentedSupportingText("Save your notes to a file, or add them back") }
                    },
                    { shape ->
                        SegmentedRow(
                            shape = shape,
                            title = "App lock",
                            interaction = Modifier.clickable(role = Role.Button) { onOpenAppLock() }
                        ) { SegmentedSupportingText(if (appLockEnabled) "On" else "Off") }
                    }
                )
            )

            // ---- About developer ----
            SectionLabel("About developer")
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .background(
                                MaterialTheme.colorScheme.primaryContainer,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            DEVELOPER_NAME.first().uppercase(),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        DEVELOPER_NAME,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        DEVELOPER_ROLE,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Elnor is a simple, beautiful note-taking app built with Kotlin and Jetpack Compose.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )

                    Spacer(Modifier.height(18.dp))
                    MorphTonalButton(
                        onClick = { uriHandler.openUri(DEVELOPER_GITHUB) }
                    ) {
                        Text("View on GitHub")
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Text(
                "Elnor v$APP_VERSION",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** The text of each theme, in the Settings row and in the dialog. */
private fun ThemeMode.label(): String = when (this) {
    ThemeMode.LIGHT -> "Light"
    ThemeMode.DARK -> "Dark"
    ThemeMode.SYSTEM -> "System default"
    ThemeMode.AMOLED -> "Pure black (AMOLED)"
}

private val themeChoices =
    listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM, ThemeMode.AMOLED)

/**
 * "Choose theme": four radio buttons, the current one is checked.
 * Tapping a row selects it at once (the caller applies it and closes the dialog).
 * Tapping outside, the Back button or Cancel closes it without a change.
 */
@Composable
private fun ThemeDialog(
    current: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
    onDismiss: () -> Unit
) {
    LockAwareAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose theme", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.selectableGroup()) {
                for (mode in themeChoices) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = mode == current,
                                onClick = { onSelect(mode) },
                                role = Role.RadioButton
                            )
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // onClick = null: the whole row is the button (better for screen readers)
                        RadioButton(selected = mode == current, onClick = null)
                        Spacer(Modifier.width(16.dp))
                        Text(
                            mode.label(),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * "Keep deleted notes for": 7, 30 or 90 days as radio buttons, the current one is checked.
 * Tapping a row selects it at once (the caller applies it, or asks first when it is shorter, and
 * closes the dialog). Tapping outside, Back or Cancel closes it without a change.
 */
@Composable
private fun TrashRetentionDialog(
    current: TrashRetention,
    onSelect: (TrashRetention) -> Unit,
    onDismiss: () -> Unit
) {
    LockAwareAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Keep deleted notes for", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.selectableGroup()) {
                for (choice in TrashRetention.entries) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = choice == current,
                                onClick = { onSelect(choice) },
                                role = Role.RadioButton
                            )
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // onClick = null: the whole row is the button (better for screen readers)
                        RadioButton(selected = choice == current, onClick = null)
                        Spacer(Modifier.width(16.dp))
                        Text(
                            choice.label(),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * "Font size": Small / Medium / Large as radio buttons, the current one is checked. Each name is
 * shown in its own size, so the choice can be seen before it is made. Tapping a row selects it at
 * once (the caller applies it and closes the dialog), like the theme dialog.
 */
@Composable
private fun FontSizeDialog(
    current: FontSizeChoice,
    onSelect: (FontSizeChoice) -> Unit,
    onDismiss: () -> Unit
) {
    // The dialog itself is drawn in the size that is chosen now, so a row's own size is its scale
    // divided by the current scale, times the text size of the dialog
    val base = MaterialTheme.typography.bodyLarge
    LockAwareAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Font size", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.selectableGroup()) {
                for (choice in FontSizeChoice.entries) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = choice == current,
                                onClick = { onSelect(choice) },
                                role = Role.RadioButton
                            )
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // onClick = null: the whole row is the button (better for screen readers)
                        RadioButton(selected = choice == current, onClick = null)
                        Spacer(Modifier.width(16.dp))
                        val factor = choice.scale / current.scale
                        Text(
                            "${choice.label()} · My note",
                            style = base.copy(
                                fontSize = base.fontSize * factor,
                                lineHeight = base.lineHeight * factor
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 8.dp)
    )
}
