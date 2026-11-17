@file:OptIn(ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backpack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CatchingPokemon
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.SportsMma
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.pokemetrics.app.model.LearnerFilter
import com.pokemetrics.app.model.Pick
import com.pokemetrics.app.model.PokeType
import com.pokemetrics.app.model.Query
import com.pokemetrics.app.model.StateCodec
import com.pokemetrics.app.ui.components.LocalTypeLink
import com.pokemetrics.app.ui.types.TypeScreen
import com.pokemetrics.app.ui.abilities.AbilitiesScreen
import com.pokemetrics.app.ui.builds.BuildItemScreen
import com.pokemetrics.app.ui.builds.BuildMonScreen
import com.pokemetrics.app.ui.builds.BuildMoveScreen
import com.pokemetrics.app.ui.builds.BuildScreen
import com.pokemetrics.app.ui.game.GameScreen
import com.pokemetrics.app.ui.game.PlanScreen
import com.pokemetrics.app.ui.game.ZoneFiltersScreen
import com.pokemetrics.app.ui.game.ZonePickerScreen
import com.pokemetrics.app.ui.game.ZoneScreen
import com.pokemetrics.app.ui.abilities.AbilityDetailScreen
import com.pokemetrics.app.ui.abilities.AbilityFiltersScreen
import com.pokemetrics.app.ui.columns.ColumnsScreen
import com.pokemetrics.app.ui.formulas.FormulaScreen
import com.pokemetrics.app.ui.formulas.FormulasScreen
import com.pokemetrics.app.ui.detail.DetailScreen
import com.pokemetrics.app.ui.filters.FiltersScreen
import com.pokemetrics.app.ui.list.ListCopyScreen
import com.pokemetrics.app.ui.list.ListScreen
import com.pokemetrics.app.ui.settings.SettingsScreen
import com.pokemetrics.app.ui.moves.HowLinks
import com.pokemetrics.app.ui.moves.MoveDetailScreen
import com.pokemetrics.app.ui.moves.MoveFiltersScreen
import com.pokemetrics.app.ui.moves.MovesScreen
import com.pokemetrics.app.ui.types.TypesScreen

/** Las secciones de la app, abajo: cada una es una puerta. */
private enum class Section(val route: String, val label: String, val icon: ImageVector) {
    POKEMON("list", "Pokémon", Icons.Filled.CatchingPokemon),
    MOVES("moves", "Movimientos", Icons.Filled.SportsMma),
    ABILITIES("abilities", "Habilidades", Icons.Filled.Psychology),
    TYPES("types", "Tipos", Icons.Filled.Category),
    GAME("partida", "Partida", Icons.Filled.Backpack),
}

private val topLevel = Section.entries.map { it.route }.toSet()

/**
 * Las pantallas. Abajo, las secciones (Pokémon, Movimientos, Habilidades,
 * Tipos y Partida: tus Pokémon, los builds y las zonas); encima de ellas se
 * abren las fichas, los filtros, las columnas, la página de cada build y la de
 * cada zona (sin la barra de abajo).
 */
@Composable
fun AppNavHost() {
    val nav = rememberNavController()
    // Un solo ViewModel para toda la app (el de la actividad).
    val vm: DexViewModel = viewModel()
    val current by nav.currentBackStackEntryAsState()
    val route = current?.destination?.route
    val showBar = route == null || route in topLevel

    /** A la lista de Pokémon, cerrando lo que haya encima (para "Ver en la lista"). */
    fun toSection(section: Section) {
        nav.navigate(section.route) {
            popUpTo(nav.graph.findStartDestination().id)
            launchSingleTop = true
        }
    }

    fun toList() = toSection(Section.POKEMON)

    /**
     * Los Pokémon que tienen esos tipos ([exact]: justo esos y ni uno más; si no,
     * al menos esos), con lo del juego de [game] si lo hay, en una COPIA de la
     * lista encima (suyo, 0.18.4: "que sea una «copia» de la sección... que pueda
     * volver a donde estaba pulsando atrás... y no modifique lo que tenía en la
     * sección de Pokémon"). El orden, el de la sección.
     */
    fun showTypes(keys: List<String>, exact: Boolean, game: Query? = null) {
        val q = vm.query.value
        val copy = Query(
            sort = q.sort,
            sortFormula = q.sortFormula,
            descending = q.descending,
            types = Pick(keys.toSet()),
            typesAll = true,
            typeCount = if (exact) keys.size else null,
            phases = game?.phases ?: Pick(),
            regional = game?.regional,
            progress = game?.progress,
        )
        nav.navigate("listCopy/${StateCodec.encodeRoute(copy)}")
    }

    Scaffold(
        // Los bordes del sistema los gestiona cada pantalla; aquí solo la barra de abajo.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            AnimatedVisibility(
                visible = showBar,
                enter = slideInVertically(tween(MOTION)) { it } + fadeIn(tween(MOTION)),
                exit = slideOutVertically(tween(MOTION)) { it } + fadeOut(tween(MOTION)),
            ) {
                SectionBar(selected = route) { section ->
                    nav.navigate(section.route) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            }
        },
    ) { padding ->
        val bottom = PaddingValues(bottom = padding.calculateBottomPadding())
        // Tocar un tipo (que no sea un botón) abre su página, desde cualquier pantalla.
        val openType: (PokeType) -> Unit = { t ->
            if (nav.currentBackStackEntry?.isActive() == true) nav.navigate("type/${t.key}")
        }
        CompositionLocalProvider(LocalTypeLink provides openType) {
        NavHost(
            navController = nav,
            startDestination = Section.POKEMON.route,
            modifier = Modifier
                .padding(bottom)
                .consumeWindowInsets(bottom),
            // Entre secciones, un fundido; hacia la ficha, los filtros o las
            // columnas, el eje horizontal de Material (la nueva entra un poco
            // desde la derecha; al volver, al revés, también con el gesto de
            // atrás de Android, que deja verla mientras se arrastra).
            enterTransition = {
                if (initialState.isTop() && targetState.isTop()) fadeIn(tween(MOTION))
                else slideInHorizontally(tween(MOTION, easing = FastOutSlowInEasing)) { it / 8 } +
                    fadeIn(tween(MOTION - FADE_DELAY, delayMillis = FADE_DELAY))
            },
            exitTransition = {
                if (initialState.isTop() && targetState.isTop()) fadeOut(tween(MOTION))
                else slideOutHorizontally(tween(MOTION, easing = FastOutSlowInEasing)) { -it / 8 } + fadeOut(tween(FADE_DELAY))
            },
            popEnterTransition = {
                if (initialState.isTop() && targetState.isTop()) fadeIn(tween(MOTION))
                else slideInHorizontally(tween(MOTION, easing = FastOutSlowInEasing)) { -it / 8 } +
                    fadeIn(tween(MOTION - FADE_DELAY, delayMillis = FADE_DELAY))
            },
            popExitTransition = {
                if (initialState.isTop() && targetState.isTop()) fadeOut(tween(MOTION))
                else slideOutHorizontally(tween(MOTION, easing = FastOutSlowInEasing)) { it / 8 } + fadeOut(tween(FADE_DELAY))
            },
        ) {
            composable(Section.POKEMON.route) { entry ->
                ListScreen(
                    vm = vm,
                    onOpen = { id -> if (entry.isActive()) nav.navigate("detail/$id") },
                    onFilters = { if (entry.isActive()) nav.navigate("filters") },
                    onColumns = { if (entry.isActive()) nav.navigate("columns") },
                    onSettings = { if (entry.isActive()) nav.navigate("settings") },
                    onFormula = { id -> if (entry.isActive()) nav.navigate("formula/${id ?: -1}") },
                )
            }
            composable(Section.MOVES.route) { entry ->
                MovesScreen(
                    vm = vm,
                    // Con un Pokémon elegido en "Lo aprende", la ficha explica cómo lo aprende él.
                    onOpen = { id ->
                        if (entry.isActive()) {
                            val mon = vm.moveQuery.value.learner?.takeIf { it.learning }?.mon
                            nav.navigate(if (mon != null) "move/$id?mon=$mon" else "move/$id")
                        }
                    },
                    onFilters = { if (entry.isActive()) nav.navigate("moveFilters") },
                    onSettings = { if (entry.isActive()) nav.navigate("settings") },
                )
            }
            composable(Section.ABILITIES.route) { entry ->
                AbilitiesScreen(
                    vm = vm,
                    onOpen = { id -> if (entry.isActive()) nav.navigate("ability/$id") },
                    onFilters = { if (entry.isActive()) nav.navigate("abilityFilters") },
                    onSettings = { if (entry.isActive()) nav.navigate("settings") },
                )
            }
            composable(Section.TYPES.route) { entry ->
                TypesScreen(
                    vm = vm,
                    onOpen = { id -> if (entry.isActive()) nav.navigate("detail/$id") },
                    // Justo esos tipos: todos los marcados y ni uno más.
                    onShowInList = { keys -> if (entry.isActive()) showTypes(keys, exact = true) },
                    onSettings = { if (entry.isActive()) nav.navigate("settings") },
                )
            }
            composable(Section.GAME.route) { entry ->
                GameScreen(
                    vm = vm,
                    onOpenBuild = { id -> if (entry.isActive()) nav.navigate("build/$id") },
                    onOpenZone = { i -> if (entry.isActive()) nav.navigate("zone/$i") },
                    onZoneFilters = { if (entry.isActive()) nav.navigate("zoneFilters") },
                    onOpenPlan = { id -> if (entry.isActive()) nav.navigate("plan/$id") },
                    onSettings = { if (entry.isActive()) nav.navigate("settings") },
                )
            }
            composable("plan/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                PlanScreen(
                    vm = vm,
                    id = entry.arguments?.getLong("id") ?: 0L,
                    onBack = { if (entry.isActive()) nav.popBackStack() },
                    onOpenZone = { i -> if (entry.isActive()) nav.navigate("zone/$i") },
                    onOpenMon = { mon -> if (entry.isActive()) nav.navigate("detail/$mon") },
                )
            }
            composable("zone/{index}", arguments = listOf(navArgument("index") { type = NavType.IntType })) { entry ->
                ZoneScreen(
                    vm = vm,
                    index = entry.arguments?.getInt("index") ?: 0,
                    onBack = { if (entry.isActive()) nav.popBackStack() },
                    onOpenMon = { mon -> if (entry.isActive()) nav.navigate("detail/$mon") },
                    onOpenBuild = { id -> if (entry.isActive()) nav.navigate("build/$id") },
                )
            }
            composable("zoneFilters") { entry ->
                ZoneFiltersScreen(vm = vm, onBack = { if (entry.isActive()) nav.popBackStack() })
            }
            composable("buildZone/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                ZonePickerScreen(
                    vm = vm,
                    buildId = entry.arguments?.getLong("id") ?: 0L,
                    onBack = { if (entry.isActive()) nav.popBackStack() },
                    onFilters = { if (entry.isActive()) nav.navigate("zoneFilters") },
                )
            }
            // Una copia de la lista (0.18.4): sus filtros y su orden, aparte de los de la sección.
            composable("listCopy/{q}", arguments = listOf(navArgument("q") { type = NavType.StringType })) { entry ->
                val initial = remember(entry) { StateCodec.decodeRoute(entry.arguments?.getString("q")) }
                ListCopyScreen(
                    vm = vm,
                    initial = initial,
                    onBack = { if (entry.isActive()) nav.popBackStack() },
                    onOpen = { id -> if (entry.isActive()) nav.navigate("detail/$id") },
                )
            }
            composable("build/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = entry.arguments?.getLong("id") ?: 0L
                BuildScreen(
                    vm = vm,
                    id = id,
                    onBack = { if (entry.isActive()) nav.popBackStack() },
                    onPickMove = { slot -> if (entry.isActive()) nav.navigate("buildMove/$id/$slot") },
                    onPickItem = { if (entry.isActive()) nav.navigate("buildItem/$id") },
                    onChangeMon = { if (entry.isActive()) nav.navigate("buildMon/$id") },
                    onOpenMon = { mon -> if (entry.isActive()) nav.navigate("detail/$mon") },
                    onPickZone = { if (entry.isActive()) nav.navigate("buildZone/$id") },
                    onShowTypes = { keys, exact, game -> if (entry.isActive()) showTypes(keys, exact, game) },
                    onOpenPlan = { plan -> if (entry.isActive()) nav.navigate("plan/$plan") },
                    // La copia (Duplicar) ocupa el sitio de la página: atrás, a la lista.
                    onOpenBuild = { copy ->
                        if (entry.isActive()) {
                            nav.navigate("build/$copy") { popUpTo(entry.destination.id) { inclusive = true } }
                        }
                    },
                )
            }
            composable(
                "buildMove/{id}/{slot}",
                arguments = listOf(navArgument("id") { type = NavType.LongType }, navArgument("slot") { type = NavType.IntType }),
            ) { entry ->
                BuildMoveScreen(
                    vm = vm,
                    id = entry.arguments?.getLong("id") ?: 0L,
                    slot = entry.arguments?.getInt("slot") ?: 0,
                    onBack = { if (entry.isActive()) nav.popBackStack() },
                )
            }
            composable("buildItem/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                BuildItemScreen(vm = vm, id = entry.arguments?.getLong("id") ?: 0L, onBack = { if (entry.isActive()) nav.popBackStack() })
            }
            composable("buildMon/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                BuildMonScreen(vm = vm, id = entry.arguments?.getLong("id") ?: 0L, onBack = { if (entry.isActive()) nav.popBackStack() })
            }
            composable("type/{key}", arguments = listOf(navArgument("key") { type = NavType.StringType })) { entry ->
                TypeScreen(
                    vm = vm,
                    key = entry.arguments?.getString("key") ?: "normal",
                    onBack = { if (entry.isActive()) nav.popBackStack() },
                    onOpenAbility = { id -> if (entry.isActive()) nav.navigate("ability/$id") },
                    onShowPokemon = { key ->
                        if (entry.isActive()) {
                            vm.updateQuery { it.copy(types = Pick.of(key), typesAll = false, typeCount = null) }
                            toList()
                        }
                    },
                    onShowMoves = { key ->
                        if (entry.isActive()) {
                            vm.updateMoveQuery { it.copy(types = Pick.of(key)) }
                            toSection(Section.MOVES)
                        }
                    },
                    onDefense = { key ->
                        if (entry.isActive()) {
                            vm.setDefense(listOf(key))
                            vm.setDefenseMode(true)
                            toSection(Section.TYPES)
                        }
                    },
                    onDefenseCombo = { keys ->
                        if (entry.isActive()) {
                            vm.setDefense(keys)
                            vm.setDefenseMode(true)
                            toSection(Section.TYPES)
                        }
                    },
                )
            }
            composable("settings") { entry ->
                SettingsScreen(
                    vm = vm,
                    onBack = { if (entry.isActive()) nav.popBackStack() },
                    onColumns = { if (entry.isActive()) nav.navigate("columns") },
                    onFormulas = { if (entry.isActive()) nav.navigate("formulas") },
                )
            }
            composable("columns") { entry ->
                ColumnsScreen(
                    vm = vm,
                    onBack = { if (entry.isActive()) nav.popBackStack() },
                    onFormula = { id -> if (entry.isActive()) nav.navigate("formula/${id ?: -1}") },
                )
            }
            composable("filters") { entry ->
                FiltersScreen(
                    vm = vm,
                    onBack = { if (entry.isActive()) nav.popBackStack() },
                    onFormula = { id -> if (entry.isActive()) nav.navigate("formula/${id ?: -1}") },
                )
            }
            // Tus fórmulas (0.19.0): la lista y una (-1: nueva).
            composable("formulas") { entry ->
                FormulasScreen(
                    vm = vm,
                    onBack = { if (entry.isActive()) nav.popBackStack() },
                    onOpen = { id -> if (entry.isActive()) nav.navigate("formula/${id ?: -1}") },
                )
            }
            composable("formula/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { entry ->
                FormulaScreen(
                    vm = vm,
                    id = entry.arguments?.getInt("id")?.takeIf { it >= 0 },
                    onBack = { if (entry.isActive()) nav.popBackStack() },
                    onOpenMon = { mon -> if (entry.isActive()) nav.navigate("detail/$mon") },
                )
            }
            composable("moveFilters") { entry ->
                MoveFiltersScreen(vm = vm, onBack = { if (entry.isActive()) nav.popBackStack() })
            }
            composable("abilityFilters") { entry ->
                AbilityFiltersScreen(vm = vm, onBack = { if (entry.isActive()) nav.popBackStack() })
            }
            composable("detail/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { entry ->
                DetailScreen(
                    vm = vm,
                    id = entry.arguments?.getInt("id") ?: 0,
                    onBack = { if (entry.isActive()) nav.popBackStack() },
                    onOpen = { id -> if (entry.isActive()) nav.navigate("detail/$id") },
                    onOpenMove = { id -> if (entry.isActive()) nav.navigate("move/$id") },
                    onOpenMoveOf = { id, mon -> if (entry.isActive()) nav.navigate("move/$id?mon=$mon") },
                    onOpenAbility = { id -> if (entry.isActive()) nav.navigate("ability/$id") },
                    onNewBuild = { mon -> if (entry.isActive()) nav.navigate("build/${vm.newBuild(mon)}") },
                    onShowZones = { mon ->
                        if (entry.isActive()) {
                            vm.showZonesOf(mon)
                            toSection(Section.GAME)
                        }
                    },
                    onShowMoves = { id ->
                        if (entry.isActive()) {
                            vm.updateMoveQuery { it.cleared().copy(search = "", learner = LearnerFilter(id)) }
                            toSection(Section.MOVES)
                        }
                    },
                )
            }
            composable(
                "move/{id}?mon={mon}",
                arguments = listOf(
                    navArgument("id") { type = NavType.IntType },
                    navArgument("mon") {
                        type = NavType.IntType
                        defaultValue = -1
                    },
                ),
            ) { entry ->
                MoveDetailScreen(
                    vm = vm,
                    id = entry.arguments?.getInt("id") ?: 0,
                    monId = entry.arguments?.getInt("mon")?.takeIf { it >= 0 },
                    onBack = { if (entry.isActive()) nav.popBackStack() },
                    onOpenMon = { id -> if (entry.isActive()) nav.navigate("detail/$id") },
                    onShowInList = { move ->
                        if (entry.isActive()) {
                            vm.updateQuery { it.copy(moves = Pick.of(move)) }
                            toList()
                        }
                    },
                    // Los enlaces de las explicaciones (0.11.0): otro movimiento o una habilidad.
                    links = HowLinks(
                        onMove = { id -> if (entry.isActive()) nav.navigate("move/$id") },
                        onAbility = { id -> if (entry.isActive()) nav.navigate("ability/$id") },
                    ),
                )
            }
            composable("ability/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { entry ->
                AbilityDetailScreen(
                    vm = vm,
                    id = entry.arguments?.getInt("id") ?: 0,
                    onBack = { if (entry.isActive()) nav.popBackStack() },
                    onOpenMon = { id -> if (entry.isActive()) nav.navigate("detail/$id") },
                    onShowInList = { ability ->
                        if (entry.isActive()) {
                            vm.updateQuery { it.copy(abilities = Pick.of(ability)) }
                            toList()
                        }
                    },
                    // Los enlaces de las explicaciones (0.15.0): un movimiento u otra habilidad.
                    links = HowLinks(
                        onMove = { id -> if (entry.isActive()) nav.navigate("move/$id") },
                        onAbility = { id -> if (entry.isActive()) nav.navigate("ability/$id") },
                    ),
                )
            }
        }
        }
    }
}

private fun NavBackStackEntry.isTop(): Boolean = destination.route in topLevel

/**
 * La pantalla es la de delante (no se está yendo): con dos toques rápidos,
 * el segundo no abre otra ficha ni cierra la lista.
 */
private fun NavBackStackEntry.isActive(): Boolean = lifecycle.currentState == Lifecycle.State.RESUMED

/**
 * La barra de las secciones, propia y más baja que la de serie (64 dp en vez
 * de 80): la pantalla es para la tabla. La elegida, con su píldora detrás.
 */
@Composable
private fun SectionBar(selected: String?, onSelect: (Section) -> Unit) {
    val fontScale = LocalDensity.current.fontScale
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(64.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Section.entries.forEach { s ->
                    val on = s.route == selected
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { if (!on) onSelect(s) }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                .padding(horizontal = 16.dp, vertical = 3.dp),
                        ) {
                            Icon(
                                s.icon,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                                tint = if (on) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        // Con la letra grande del sistema, cinco nombres no caben: aquí no crecen.
                        val label = MaterialTheme.typography.labelMedium
                        Text(
                            s.label,
                            style = label.copy(fontSize = label.fontSize / maxOf(1f, fontScale)),
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                            color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

private const val MOTION = 300
private const val FADE_DELAY = 90
