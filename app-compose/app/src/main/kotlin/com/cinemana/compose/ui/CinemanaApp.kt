package com.cinemana.compose.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.cinemana.compose.core.Route
import com.cinemana.compose.core.Tab
import com.cinemana.compose.ui.theme.Coral
import com.cinemana.compose.ui.theme.Muted

private fun Tab.icon(): ImageVector = when (this) {
    Tab.HOME -> Icons.Filled.Home
    Tab.CATEGORIES -> Icons.Filled.GridView
    Tab.SEARCH -> Icons.Filled.Search
    Tab.DOWNLOADS -> Icons.Filled.Download
    Tab.ACCOUNT -> Icons.Filled.AccountCircle
}

/**
 * تطبيق مستقل بواجهة جديدة كاملة فقط.
 * خمسة تبويبات RTL، البحث وسطاً؛ لا واجهة قديمة، لا WebView، لا عمل ثقيل على الواجهة.
 */
@Composable
fun CinemanaApp(
    navController: NavHostController = rememberNavController(),
    viewModel: OwnerViewModel = viewModel(),
) {
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val selectedTab = Tab.fromRoute(currentRoute)
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        containerColor = com.cinemana.compose.ui.theme.Obsidian,
        bottomBar = {
            // ترتيب RTL الفعلي يضع البحث وسطاً.
            NavigationBar(containerColor = com.cinemana.compose.ui.theme.Panel) {
                Tab.rtlOrder.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab && currentRoute == tab.route,
                        onClick = {
                            viewModel.onTabSelected(tab)
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon(), contentDescription = tab.titleAr) },
                        label = { Text(tab.titleAr) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Coral,
                            selectedTextColor = Coral,
                            unselectedIconColor = Muted,
                            unselectedTextColor = Muted,
                            indicatorColor = com.cinemana.compose.ui.theme.Obsidian,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            NavHost(navController = navController, startDestination = Tab.HOME.route) {
                // التبويبات الخمسة
                composable(Tab.HOME.route) { HomeScreen(state = state, onRefresh = { viewModel.refresh() }, onLoadMore = { viewModel.loadMore() }) }
                composable(Tab.CATEGORIES.route) { CategoriesScreen(state = state, onRefresh = { viewModel.refresh() }) }
                composable(Tab.SEARCH.route) {
                    SearchScreen(
                        state = state,
                        onQueryChange = viewModel::onSearchQueryChanged,
                        onRefresh = { viewModel.refresh() },
                    )
                }
                composable(Tab.DOWNLOADS.route) {
                    DownloadsScreen(
                        state = state,
                        onRefresh = { viewModel.refresh() },
                        onLoadMore = { viewModel.loadMore() },
                        onToggleSelection = viewModel::onSelectionToggled,
                        onScrollAnchor = viewModel::onScrollAnchorChanged,
                    )
                }
                composable(Tab.ACCOUNT.route) { AccountScreen(onOpenSettings = { navController.navigate(Route.SETTINGS.path) }) }

                // المسارات المتداخلة التسعة (المطابقة لمصفوفة التكافؤ)
                composable(Route.DETAIL.path) { DetailScreen(onBack = { navController.popBackStack() }, onOpenMultiDownload = { key -> navController.navigate("multi-download/$key") }, onOpenPlayer = { key -> navController.navigate("player/$key") }) }
                composable(Route.MULTI_DOWNLOAD.path) { MultiDownloadScreen(onBack = { navController.popBackStack() }) }
                composable(Route.SETTINGS.path) { SettingsScreen(onBack = { navController.popBackStack() }) }
                composable(Route.PLAYER.path) { PlayerScreen(onBack = { navController.popBackStack() }) }
            }
        }
    }
}
