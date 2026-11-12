package com.pokemetrics.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.pokemetrics.app.ui.columns.ColumnsScreen
import com.pokemetrics.app.ui.detail.DetailScreen
import com.pokemetrics.app.ui.filters.FiltersScreen
import com.pokemetrics.app.ui.list.ListScreen

/** Las pantallas: la lista (inicio), los filtros, las columnas de la lista y la ficha de cada Pokémon. */
@Composable
fun AppNavHost() {
    val nav = rememberNavController()
    // Un solo ViewModel para toda la app (el de la actividad).
    val vm: DexViewModel = viewModel()
    NavHost(
        navController = nav,
        startDestination = "list",
        // Eje horizontal de Material: la pantalla nueva entra un poco desde la
        // derecha mientras la otra se va; al volver, al revés (también con el
        // gesto de atrás de Android, que la deja ver mientras se arrastra).
        enterTransition = {
            slideInHorizontally(tween(MOTION, easing = FastOutSlowInEasing)) { it / 8 } +
                fadeIn(tween(MOTION - FADE_DELAY, delayMillis = FADE_DELAY))
        },
        exitTransition = {
            slideOutHorizontally(tween(MOTION, easing = FastOutSlowInEasing)) { -it / 8 } + fadeOut(tween(FADE_DELAY))
        },
        popEnterTransition = {
            slideInHorizontally(tween(MOTION, easing = FastOutSlowInEasing)) { -it / 8 } +
                fadeIn(tween(MOTION - FADE_DELAY, delayMillis = FADE_DELAY))
        },
        popExitTransition = {
            slideOutHorizontally(tween(MOTION, easing = FastOutSlowInEasing)) { it / 8 } + fadeOut(tween(FADE_DELAY))
        },
    ) {
        composable("list") { entry ->
            ListScreen(
                vm = vm,
                onOpen = { id -> if (entry.isActive()) nav.navigate("detail/$id") },
                onFilters = { if (entry.isActive()) nav.navigate("filters") },
                onColumns = { if (entry.isActive()) nav.navigate("columns") },
            )
        }
        composable("columns") { entry ->
            ColumnsScreen(vm = vm, onBack = { if (entry.isActive()) nav.popBackStack() })
        }
        composable("filters") { entry ->
            FiltersScreen(vm = vm, onBack = { if (entry.isActive()) nav.popBackStack() })
        }
        composable("detail/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { entry ->
            DetailScreen(
                vm = vm,
                id = entry.arguments?.getInt("id") ?: 0,
                onBack = { if (entry.isActive()) nav.popBackStack() },
                onOpen = { id -> if (entry.isActive()) nav.navigate("detail/$id") },
            )
        }
    }
}

/**
 * La pantalla es la de delante (no se está yendo): con dos toques rápidos,
 * el segundo no abre otra ficha ni cierra la lista.
 */
private fun NavBackStackEntry.isActive(): Boolean = lifecycle.currentState == Lifecycle.State.RESUMED

private const val MOTION = 300
private const val FADE_DELAY = 90
