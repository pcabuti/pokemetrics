package com.pokemetrics.app.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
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
    NavHost(navController = nav, startDestination = "list") {
        composable("list") {
            ListScreen(
                vm = vm,
                onOpen = { id -> nav.navigate("detail/$id") },
                onFilters = { nav.navigate("filters") },
                onColumns = { nav.navigate("columns") },
            )
        }
        composable("columns") {
            ColumnsScreen(vm = vm, onBack = { nav.popBackStack() })
        }
        composable("filters") {
            FiltersScreen(vm = vm, onBack = { nav.popBackStack() })
        }
        composable("detail/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { entry ->
            DetailScreen(
                vm = vm,
                id = entry.arguments?.getInt("id") ?: 0,
                onBack = { nav.popBackStack() },
                onOpen = { id -> nav.navigate("detail/$id") },
            )
        }
    }
}
