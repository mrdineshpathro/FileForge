package com.mrdineshpathro.fileforge.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mrdineshpathro.fileforge.feature.about.AboutScreen
import com.mrdineshpathro.fileforge.feature.dashboard.DashboardScreen
import com.mrdineshpathro.fileforge.feature.explorer.ExplorerScreen
import com.mrdineshpathro.fileforge.feature.favorites.FavoritesScreen
import com.mrdineshpathro.fileforge.feature.onboarding.OnboardingScreen
import com.mrdineshpathro.fileforge.feature.search.SearchScreen
import com.mrdineshpathro.fileforge.feature.settings.SettingsScreen
import com.mrdineshpathro.fileforge.feature.trash.TrashScreen
import com.mrdineshpathro.fileforge.feature.update.UpdateScreen
import com.mrdineshpathro.fileforge.feature.viewer.ViewerScreen

object Routes {
    const val ONBOARDING = "onboarding"
    const val DASHBOARD = "dashboard"
    const val SEARCH = "search"
    const val SETTINGS = "settings"
    const val FAVORITES = "favorites"
    const val TRASH = "trash"
    const val UPDATE = "update"
    const val ABOUT = "about"
    const val EXPLORER = "explorer?path={path}&select={select}"
    const val VIEWER = "viewer?path={path}"

    fun explorerAt(path: String, selectName: String?): String =
        "explorer?path=${Uri.encode(path)}&select=${Uri.encode(selectName ?: "")}"

    fun viewerAt(path: String): String = "viewer?path=${Uri.encode(path)}"
}

@Composable
fun FileForgeRoot(
    startDestination: String,
    openUpdateOnStart: Boolean
) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = startDestination) {
        composable(Routes.ONBOARDING) {
            OnboardingScreen(
                onFinished = {
                    navController.navigate(Routes.DASHBOARD) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }
        composable(Routes.DASHBOARD) {
            DashboardScreen(navController = navController)
        }
        composable(
            route = Routes.EXPLORER,
            arguments = listOf(
                navArgument("path") { type = NavType.StringType; defaultValue = "" },
                navArgument("select") { type = NavType.StringType; defaultValue = "" }
            )
        ) { entry ->
            val path = entry.arguments?.getString("path").orEmpty().ifBlank { null }
            val select = entry.arguments?.getString("select").orEmpty().ifBlank { null }
            ExplorerScreen(
                initialPath = path,
                selectName = select,
                navController = navController
            )
        }
        composable(
            route = Routes.VIEWER,
            arguments = listOf(navArgument("path") { type = NavType.StringType; defaultValue = "" })
        ) { entry ->
            ViewerScreen(
                path = entry.arguments?.getString("path").orEmpty(),
                navController = navController
            )
        }
        composable(Routes.SEARCH) { SearchScreen(navController = navController) }
        composable(Routes.FAVORITES) { FavoritesScreen(navController = navController) }
        composable(Routes.TRASH) { TrashScreen(navController = navController) }
        composable(Routes.SETTINGS) { SettingsScreen(navController = navController) }
        composable(Routes.UPDATE) { UpdateScreen(navController = navController) }
        composable(Routes.ABOUT) { AboutScreen(navController = navController) }
    }

    if (openUpdateOnStart) {
        LaunchedEffect(Unit) {
            navController.navigate(Routes.UPDATE)
        }
    }
}
