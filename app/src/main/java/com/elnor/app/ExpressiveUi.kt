package com.elnor.app

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

// Material 3 Expressive parts that are still marked experimental in the library. They are used
// through the small functions below, so the opt-in is in one place and a change of the library
// has to be fixed here only.

/**
 * The spinner of the app: a shape that morphs between rounded shapes while it turns. It replaces
 * the round CircularProgressIndicator.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ElnorLoadingIndicator(modifier: Modifier = Modifier) {
    LoadingIndicator(modifier = modifier)
}
