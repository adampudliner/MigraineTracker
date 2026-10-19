package com.migrainetracker.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.migrainetracker.ui.analytics.AnalyticsScreen
import com.migrainetracker.ui.editor.EpisodeEditorScreen
import com.migrainetracker.ui.history.HistoryScreen
import com.migrainetracker.ui.settings.SettingsScreen

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("history", "Log", Icons.AutoMirrored.Filled.List),
    Tab("analytics", "Analytics", Icons.Filled.BarChart),
    Tab("settings", "Data & reports", Icons.Filled.Settings),
)

@Composable
fun AppNav(onBlockScreenshotsChanged: (Boolean) -> Unit) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showBar = tabs.any { it.route == route }

    Scaffold(
        bottomBar = {
            if (showBar) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { outer ->
        NavHost(nav, startDestination = "history", modifier = Modifier.padding(bottom = outer.calculateBottomPadding())) {
            composable("history") {
                HistoryScreen(onEdit = { id -> nav.navigate("editor?id=$id") })
            }
            composable("analytics") { AnalyticsScreen() }
            composable("settings") { SettingsScreen(onBlockScreenshotsChanged) }
            composable(
                "editor?id={id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L }),
            ) {
                EpisodeEditorScreen(onDone = { nav.popBackStack() })
            }
        }
    }
}
