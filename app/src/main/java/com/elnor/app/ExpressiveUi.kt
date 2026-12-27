package com.elnor.app

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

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

/** The scroll behaviour of [ElnorLargeTopBar]: the bar is big at the top and shrinks while the page scrolls. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberLargeTopBarScroll(): TopAppBarScrollBehavior =
    TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

/**
 * The top bar of a page with a big title (Settings, Backup & restore). The title is large while the
 * page is at the top and gets small, next to the Back button, when the page is scrolled. The
 * Scaffold of the page needs `Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)`.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ElnorLargeTopBar(
    title: String,
    bgColor: Color,
    scrollBehavior: TopAppBarScrollBehavior,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {}
) {
    MediumFlexibleTopAppBar(
        title = {
            Text(
                title,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = bgColor,
            scrolledContainerColor = bgColor
        ),
        scrollBehavior = scrollBehavior
    )
}
