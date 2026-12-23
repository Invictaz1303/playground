package th.lotto.scan.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import th.lotto.scan.R
import th.lotto.scan.ui.check.CheckScreen
import th.lotto.scan.ui.panel.PanelScreen
import th.lotto.scan.ui.random.RandomScreen
import th.lotto.scan.ui.stats.StatsScreen

/** The four bottom-navigation destinations. */
enum class LottoTab(
    val route: String,
    @StringRes val labelRes: Int,
    @StringRes val titleRes: Int,
    @DrawableRes val iconRes: Int,
) {
    CHECK("check", R.string.tab_check, R.string.title_check, R.drawable.ic_tab_check),
    RANDOM("random", R.string.tab_random, R.string.title_random, R.drawable.ic_tab_random),
    PANEL("panel", R.string.tab_panel, R.string.title_panel, R.drawable.ic_tab_panel),
    STATS("stats", R.string.tab_stats, R.string.title_stats, R.drawable.ic_tab_stats),
}

/**
 * App shell: top bar (title of the current tab) + bottom navigation + the four screens.
 * Screens receive a Modifier that already accounts for the bars; they must NOT add their own
 * Scaffold/TopAppBar and should make their own content scrollable.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LottoNavHost(modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val currentTab = LottoTab.entries.firstOrNull { it.route == currentRoute } ?: LottoTab.CHECK

    Scaffold(
        modifier = modifier,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(text = stringResource(currentTab.titleRes)) },
            )
        },
        bottomBar = {
            NavigationBar {
                LottoTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = tab == currentTab,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                painter = painterResource(tab.iconRes),
                                contentDescription = null,
                            )
                        },
                        label = { Text(text = stringResource(tab.labelRes)) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = LottoTab.CHECK.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(LottoTab.CHECK.route) { CheckScreen(modifier = Modifier.fillMaxSize()) }
            composable(LottoTab.RANDOM.route) { RandomScreen(modifier = Modifier.fillMaxSize()) }
            composable(LottoTab.PANEL.route) { PanelScreen(modifier = Modifier.fillMaxSize()) }
            composable(LottoTab.STATS.route) { StatsScreen(modifier = Modifier.fillMaxSize()) }
        }
    }
}
