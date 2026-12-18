package com.gymlog.app.ui.common

import androidx.core.view.WindowCompat
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gymlog.app.data.tr
import com.gymlog.app.ui.theme.LocalLianjiColors

/**
 * The top of a page opened from another, after openGym's: a back link in the accent, and the
 * title large and bold under it, shrinking into the bar as the page scrolls ([scrollBehavior],
 * with the Scaffold's nestedScroll). Without one, a plain bar with the title bold (sheets, chat).
 * Buttons on the right are in the accent. The bar is the page's own colour.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LianjiTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    scrollBehavior: TopAppBarScrollBehavior? = null,
) {
    val c = LocalLianjiColors.current
    val boldTitle: @Composable () -> Unit = {
        ProvideTextStyle(LocalTextStyle.current.copy(fontWeight = FontWeight.Bold), content = title)
    }
    if (scrollBehavior != null) {
        LargeTopAppBar(
            title = boldTitle,
            modifier = modifier,
            navigationIcon = navigationIcon,
            actions = actions,
            collapsedHeight = 56.dp,
            expandedHeight = 132.dp,
            scrollBehavior = scrollBehavior,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = c.page,
                scrolledContainerColor = c.bar,
                navigationIconContentColor = c.accentInk,
                titleContentColor = c.label,
                actionIconContentColor = c.accentInk,
            ),
        )
    } else {
        TopAppBar(
            title = boldTitle,
            modifier = modifier,
            navigationIcon = navigationIcon,
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = c.page,
                scrolledContainerColor = c.bar,
                navigationIconContentColor = c.accentInk,
                titleContentColor = c.label,
                actionIconContentColor = c.accentInk,
            ),
        )
    }
}

/** "‹ 返回" for a bar's left end. */
@Composable
fun BarBack(onClick: () -> Unit, label: String = tr("返回", "Back", "Indietro")) {
    androidx.compose.foundation.layout.Box(Modifier.padding(start = 4.dp)) { BackLink(label, onClick) }
}

/**
 * A whole page shown over the current one (the food library, the exercise picker): drawn edge to
 * edge like a page, so no grey band is left behind the status and gesture bars, with the bars'
 * icons dark or light to match.
 */
@Composable
fun PageDialog(onDismissRequest: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val dark = LocalLianjiColors.current.dark
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        DisposableEffect(window, dark) {
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            onDispose {}
        }
        content()
    }
}
