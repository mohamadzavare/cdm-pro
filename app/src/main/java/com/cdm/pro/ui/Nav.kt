package com.cdm.pro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.cdm.pro.App
import com.cdm.pro.data.AppSettings
import com.cdm.pro.engine.UpdateChecker
import com.cdm.pro.engine.UpdateInfo
import com.cdm.pro.ui.theme.CdmColors
import com.cdm.pro.ui.theme.LocalAccent

private data class Tab(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val TABS = listOf(
    Tab("home", "دانلودها", Icons.Filled.Download),
    Tab("browser", "مرورگر", Icons.Filled.Language),
    Tab("files", "فایل‌ها", Icons.Filled.Folder),
    Tab("stats", "آمار", Icons.Filled.BarChart),
    Tab("settings", "تنظیمات", Icons.Filled.Settings),
)

@Composable
fun AppNav() {
    val nav = rememberNavController()
    val app = LocalContext.current.applicationContext as App
    val pendingUrl by app.pendingUrl.collectAsState()
    val pendingTorrent by app.pendingTorrentUri.collectAsState()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showTabs = route in TABS.map { it.route }

    // Auto update check on launch (once), if enabled in settings.
    val settings by app.prefs.settings.collectAsState(initial = AppSettings())
    var pendingUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
    var autoChecked by remember { mutableStateOf(false) }
    LaunchedEffect(settings.autoUpdateCheck, settings.updateRepo) {
        if (settings.autoUpdateCheck && !autoChecked) {
            autoChecked = true
            runCatching { UpdateChecker.check(app.httpClient, settings.updateRepo) }
                .onSuccess { if (it.isNewer) pendingUpdate = it }
        }
    }
    pendingUpdate?.let { info ->
        UpdateDialog(app = app, info = info, onDismiss = { pendingUpdate = null })
    }

    // A link shared into the app opens the Add screen directly.
    LaunchedEffect(pendingUrl, pendingTorrent) {
        if ((pendingUrl != null || pendingTorrent != null) && route != "add") {
            nav.navigate("add")
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0D1016), CdmColors.Background, Color(0xFF050607))
                )
            )
    ) {
        NavHost(navController = nav, startDestination = "home") {
            composable("home") { HomeScreen(nav) }
            composable("browser") { BrowserScreen(nav) }
            composable("files") { FilesScreen(nav) }
            composable("stats") { StatsScreen(nav) }
            composable("settings") { SettingsScreen(nav) }
            composable("add") { AddScreen(nav) }
            composable(
                "player/{path}/{title}",
                arguments = listOf(
                    navArgument("path") { type = NavType.StringType },
                    navArgument("title") { type = NavType.StringType },
                ),
            ) { entry ->
                PlayerScreen(
                    filePath = android.net.Uri.decode(entry.arguments?.getString("path") ?: ""),
                    title = android.net.Uri.decode(entry.arguments?.getString("title") ?: ""),
                    onBack = { nav.popBackStack() },
                )
            }
            composable(
                "details/{id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) { entry ->
                DetailsScreen(nav, entry.arguments?.getLong("id") ?: -1)
            }
        }

        if (showTabs) {
            BottomBar(
                current = route ?: "home",
                modifier = Modifier.align(Alignment.BottomCenter),
                onSelect = { tab ->
                    if (tab != route) {
                        nav.navigate(tab) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun BottomBar(current: String, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
    val accent = LocalAccent.current
    Box(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(Color(0xF211141A))
            .border(1.dp, CdmColors.CardBorder, RoundedCornerShape(26.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TABS.forEach { tab ->
                val selected = tab.route == current
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (selected) accent.gradient
                            else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                        )
                        .clickable { onSelect(tab.route) }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Icon(
                        tab.icon,
                        contentDescription = tab.label,
                        tint = if (selected) accent.onPrimary else CdmColors.TextSecondary,
                        modifier = Modifier.size(23.dp),
                    )
                    Text(
                        tab.label,
                        color = if (selected) accent.onPrimary else CdmColors.TextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}
