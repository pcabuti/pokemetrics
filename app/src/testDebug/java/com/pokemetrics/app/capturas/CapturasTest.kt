package com.pokemetrics.app.capturas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pokemetrics.app.data.LearnMethod
import com.pokemetrics.app.ui.detail.MovesCard
import com.pokemetrics.app.ui.detail.MovesInput
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import com.pokemetrics.app.model.AbilityBoost
import com.pokemetrics.app.model.AbilityEffect
import com.pokemetrics.app.model.AbilitySlot
import com.pokemetrics.app.model.AttackStyle
import com.pokemetrics.app.model.Category
import com.pokemetrics.app.model.EvoCat
import com.pokemetrics.app.model.EvoState
import com.pokemetrics.app.model.GenderKind
import com.pokemetrics.app.model.CoverageScope
import com.pokemetrics.app.model.BuildScope
import com.pokemetrics.app.model.LearnerFilter
import com.pokemetrics.app.model.MonLearnWay
import com.pokemetrics.app.model.MoveEffect
import com.pokemetrics.app.model.Phase
import com.pokemetrics.app.model.toggleCell
import com.pokemetrics.app.model.Pick
import com.pokemetrics.app.model.Query
import com.pokemetrics.app.model.Bounds
import com.pokemetrics.app.model.Build
import com.pokemetrics.app.model.Nature
import com.pokemetrics.app.model.IvRange
import com.pokemetrics.app.model.FixedDamage
import com.pokemetrics.app.model.GameContext
import com.pokemetrics.app.model.Hit
import com.pokemetrics.app.model.LearnWay
import com.pokemetrics.app.model.Metric
import com.pokemetrics.app.model.ListColumn
import com.pokemetrics.app.model.AbilityWay
import com.pokemetrics.app.model.FormulaExample
import com.pokemetrics.app.model.FormulaRef
import com.pokemetrics.app.model.SortKey
import com.pokemetrics.app.model.ValueRange
import com.pokemetrics.app.model.MoveCategory
import com.pokemetrics.app.model.MoveFeature
import com.pokemetrics.app.model.MoveSort
import com.pokemetrics.app.model.MoveStat
import com.pokemetrics.app.model.PowerCase
import com.pokemetrics.app.model.StatDir
import com.pokemetrics.app.model.StatKey
import com.pokemetrics.app.model.ZoneQuery
import com.pokemetrics.app.model.ZoneRef
import com.pokemetrics.app.ui.AppNavHost
import com.pokemetrics.app.model.EvTraining
import com.pokemetrics.app.ui.game.AddMine
import com.pokemetrics.app.ui.game.AddMineForm
import com.pokemetrics.app.ui.game.NewChildForm
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.ui.game.EvGoalForm
import com.pokemetrics.app.ui.game.PlanScreen
import com.pokemetrics.app.ui.game.GameScreen
import com.pokemetrics.app.ui.game.GameTab
import com.pokemetrics.app.ui.game.ZoneFiltersScreen
import com.pokemetrics.app.ui.game.ZoneScreen
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.abilities.AbilitiesScreen
import com.pokemetrics.app.ui.builds.BuildItemScreen
import com.pokemetrics.app.ui.builds.BuildMoveScreen
import com.pokemetrics.app.ui.builds.BuildScreen
import com.pokemetrics.app.ui.builds.NatureGrid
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
import com.pokemetrics.app.ui.moves.MoveDetailScreen
import com.pokemetrics.app.ui.moves.MoveFiltersScreen
import com.pokemetrics.app.ui.moves.MovesScreen
import com.pokemetrics.app.ui.theme.PokemetricsTheme
import com.pokemetrics.app.ui.types.TypeScreen
import com.pokemetrics.app.ui.types.TypesScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Las pantallas de la app, dibujadas de verdad (Robolectric) y guardadas como
 * imágenes en build/capturas: el robot de GitHub las sube a la rama
 * "capturas" para que Claude pueda VER el diseño antes de entregarlo. No
 * comprueban nada: solo dibujan.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class CapturasTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val out = File("build/capturas").apply { mkdirs() }

    /** El ViewModel de la app, con los datos ya cargados. */
    private fun vm(): DexViewModel {
        val vm = DexViewModel(compose.activity.application)
        val end = System.currentTimeMillis() + 60_000
        while (vm.results.value.isEmpty() || vm.learnsets.value == null || vm.moveResults.value.isEmpty()) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
            check(System.currentTimeMillis() < end) { "Los datos no se han cargado" }
        }
        return vm
    }

    // El modo oscuro y el tamaño de letra van en el @Config de cada prueba:
    // la actividad ya está abierta cuando empieza.
    private fun screen(content: @Composable () -> Unit) {
        compose.setContent { PokemetricsTheme { content() } }
    }

    /**
     * Espera a que se asiente (y a que lleguen las imágenes, si llegan) y
     * guarda la captura: la ventana entera copiada con PixelCopy (la captura
     * de Compose se queda esperando un fotograma que aquí no llega solo).
     */
    private fun shot(name: String) {
        repeat(20) {
            Thread.sleep(100)
            compose.waitForIdle()
        }
        val window = compose.activity.window
        val view = window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        var result: Int? = null
        PixelCopy.request(window, Rect(0, 0, view.width, view.height), bitmap, { result = it }, Handler(Looper.getMainLooper()))
        val end = System.currentTimeMillis() + 10_000
        while (result == null && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        if (result != PixelCopy.SUCCESS) view.draw(Canvas(bitmap)) // por si acaso: dibujado a mano
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun lista() {
        val vm = vm()
        screen { ListScreen(vm, {}, {}, {}, {}) }
        shot("01-lista-claro")
    }

    @Test
    @Config(qualifiers = DARK)
    fun listaOscuro() {
        val vm = vm()
        screen { ListScreen(vm, {}, {}, {}, {}) }
        shot("02-lista-oscuro")
    }

    @Test
    @Config(qualifiers = DARK, fontScale = 1.3f)
    fun listaLetraGrande() {
        val vm = vm()
        screen { ListScreen(vm, {}, {}, {}, {}) }
        shot("03-lista-letra-grande")
    }

    @Test
    @Config(qualifiers = DARK)
    fun listaConFiltros() {
        val vm = vm()
        withFilters(vm)
        screen { ListScreen(vm, {}, {}, {}, {}) }
        shot("04-lista-con-filtros")
    }

    @Test
    @Config(qualifiers = DARK_TALL, fontScale = 1.3f)
    fun filtrosLetraGrande() {
        val vm = vm()
        withFilters(vm)
        screen { FiltersScreen(vm) {} }
        listOf("En Pokémon Blanco", "Tipos", "Entrenamiento").forEach { compose.onNodeWithText(it).performClick() }
        shot("13-filtros-letra-grande")
    }

    @Test
    @Config(qualifiers = TALL)
    fun fichaMagnemite() {
        val vm = vm()
        screen { DetailScreen(vm, 81, {}, {}) }
        shot("22-ficha-magnemite")
    }

    @Test
    @Config(qualifiers = DARK)
    fun filtros() {
        val vm = vm()
        screen { FiltersScreen(vm) {} }
        shot("10-filtros")
    }

    /** Unos filtros puestos, para ver los resúmenes y los controles marcados. */
    private fun withFilters(vm: DexViewModel) {
        vm.updateQuery {
            it.copy(
                types = Pick(setOf("fire"), setOf("flying")), typeCount = 2,
                ranges = mapOf(Metric.TOTAL to Bounds(400, 720)), weakTo = Pick(setOf("rock", "water"), setOf("ground")),
                stages = Pick.of(3), growth = Pick.of("medium-slow"), colors = Pick(no = setOf("red")),
                phases = Pick(no = setOf(Phase.POST, Phase.NONE)), styles = Pick(no = setOf(AttackStyle.MIXED)),
                categories = Pick(no = setOf(Category.LEGENDARY, Category.MYTHICAL)),
                reachedBy = Pick(no = setOf(EvoCat.TRADE)), evStats = Pick(setOf(1), setOf(0)),
                evoStates = Pick(setOf(EvoState.FINAL), setOf(EvoState.ALONE)), genders = Pick(no = setOf(GenderKind.GENDERLESS)),
            )
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun filtrosAbiertos() {
        val vm = vm()
        withFilters(vm)
        screen { FiltersScreen(vm) {} }
        listOf("Tipos", "Stats base", "Debilidades y resistencias").forEach { compose.onNodeWithText(it).performClick() }
        compose.onNodeWithText("Total de stats").performClick()
        shot("11-filtros-abiertos")
    }

    @Test
    @Config(qualifiers = TALL)
    fun filtrosClaro() {
        val vm = vm()
        withFilters(vm)
        screen { FiltersScreen(vm) {} }
        listOf("Evolución", "Entrenamiento", "Cría", "Categoría y origen", "En Pokémon Blanco").forEach {
            compose.onNodeWithText(it).performClick()
        }
        shot("12-filtros-claro")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun filtrosCuandoYDeDondeBlanco() {
        // Suyo, 0.16.5: "¿«Durante la aventura» y «Tras la historia» son el mismo invertido? ¿Y la Pokédex
        // regional?". La tabla de fases y Pokédex, con "Tras la historia" de Teselia tocado (Kyurem).
        val vm = vm()
        vm.updateQuery { it.toggleCell(Phase.POST, true) }
        shadowOf(Looper.getMainLooper()).idle()
        screen { FiltersScreen(vm) {} }
        compose.onNodeWithText("En Pokémon Blanco").performClick()
        shot("146-filtros-cuando-y-de-donde-blanco")
    }

    @Test
    @Config(qualifiers = TALL, fontScale = 1.3f)
    fun filtrosCuandoYDeDondePerla() {
        val vm = vm()
        vm.setContext(GameContext(game = GameContext.PEARL))
        val end = System.currentTimeMillis() + 30_000
        while (vm.mons.value.size >= 600) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
            check(System.currentTimeMillis() < end) { "Perla no se ha cargado" }
        }
        screen { FiltersScreen(vm) {} }
        compose.onNodeWithText("En Pokémon Perla").performClick()
        shot("147-filtros-cuando-y-de-donde-perla")
    }

    @Test
    @Config(qualifiers = DARK)
    fun ficha() {
        val vm = vm()
        screen { DetailScreen(vm, 6, {}, {}) }
        shot("20-ficha-charizard")
    }

    @Test
    @Config(qualifiers = TALL)
    fun fichaLarga() {
        val vm = vm()
        screen { DetailScreen(vm, 644, {}, {}) }
        shot("21-ficha-zekrom-larga")
    }

    @Test
    @Config(qualifiers = DARK)
    fun columnas() {
        val vm = vm()
        screen { ColumnsScreen(vm) {} }
        shot("30-columnas")
    }

    @Test
    @Config(qualifiers = DARK)
    fun appEntera() {
        screen { AppNavHost() }
        shot("05-app-con-barra")
    }

    @Test
    fun tiposVacio() {
        val vm = vm()
        vm.setCoverage(emptySet())
        screen { TypesScreen(vm, {}, {}) }
        shot("40-tipos-vacio")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun tiposTierra() {
        val vm = vm()
        vm.setCoverage(setOf("ground"))
        screen { TypesScreen(vm, {}, {}) }
        shot("41-tipos-tierra")
    }

    @Test
    @Config(qualifiers = TALL)
    fun tiposElectricoHielo() {
        val vm = vm()
        vm.setCoverage(setOf("electric", "ice"))
        screen { TypesScreen(vm, {}, {}) }
        shot("42-tipos-electrico-hielo")
    }

    @Test
    @Config(qualifiers = DARK, fontScale = 1.3f)
    fun tiposLetraGrande() {
        val vm = vm()
        vm.setCoverage(setOf("ground", "ice"))
        screen { TypesScreen(vm, {}, {}) }
        shot("43-tipos-letra-grande")
    }

    // ---- Movimientos y habilidades (0.5.0)

    @Test
    @Config(qualifiers = DARK)
    fun movimientos() {
        val vm = vm()
        screen { MovesScreen(vm, {}, {}, {}) }
        shot("50-movimientos")
    }

    @Test
    @Config(fontScale = 1.3f)
    fun movimientosLetraGrande() {
        val vm = vm()
        screen { MovesScreen(vm, {}, {}, {}) }
        shot("51-movimientos-letra-grande")
    }

    @Test
    fun movimientosFiltrados() {
        val vm = vm()
        vm.updateMoveQuery {
            it.copy(types = Pick.of("fire", "water"), categories = Pick.of(MoveCategory.SPECIAL), sort = MoveSort.POWER, descending = true)
        }
        shadowOf(Looper.getMainLooper()).idle()
        screen { MovesScreen(vm, {}, {}, {}) }
        shot("52-movimientos-filtrados")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun fichaTerremoto() {
        val vm = vm()
        waitAccess(vm)
        screen { MoveDetailScreen(vm, 89, {}, {}, {}) }
        shot("53-ficha-terremoto")
    }

    @Test
    @Config(qualifiers = TALL)
    fun fichaMordiscoGen4() {
        val vm = vm()
        vm.setContext(GameContext(game = null, gen = 4))
        shadowOf(Looper.getMainLooper()).idle()
        screen { MoveDetailScreen(vm, 44, {}, {}, {}) }
        shot("54-ficha-mordisco-gen4")
    }

    @Test
    @Config(qualifiers = DARK)
    fun fichaPlacajeElectrico() {
        val vm = vm()
        screen { MoveDetailScreen(vm, 344, {}, {}, {}) }
        shot("55-ficha-placaje-electrico")
    }

    @Test
    @Config(qualifiers = DARK)
    fun habilidades() {
        val vm = vm()
        screen { AbilitiesScreen(vm, {}, {}, {}) }
        shot("60-habilidades")
    }

    @Test
    @Config(qualifiers = TALL)
    fun fichaLevitacion() {
        val vm = vm()
        screen { AbilityDetailScreen(vm, 26, {}, {}, {}) }
        shot("61-ficha-levitacion")
    }

    @Test
    @Config(qualifiers = DARK)
    fun fichaRobustezGen4() {
        val vm = vm()
        vm.setContext(GameContext(game = null, gen = 4))
        shadowOf(Looper.getMainLooper()).idle()
        screen { AbilityDetailScreen(vm, 5, {}, {}, {}) }
        shot("62-ficha-robustez-gen4")
    }

    @Test
    fun habilidadesGen2() {
        val vm = vm()
        vm.setContext(GameContext(game = null, gen = 2))
        shadowOf(Looper.getMainLooper()).idle()
        screen { AbilitiesScreen(vm, {}, {}, {}) }
        shot("63-habilidades-gen2")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun fichaPikachuMovimientos() {
        val vm = vm()
        screen { DetailScreen(vm, 25, {}, {}, onShowMoves = {}) }
        shot("23-ficha-pikachu")
    }

    @Test
    @Config(qualifiers = TALL)
    fun fichaLaprasGen3() {
        val vm = vm()
        vm.setContext(GameContext(game = null, gen = 3))
        vm.updateQuery { it.copy(search = "lapras") } // una sola página (si no, la de al lado también tiene "MT/MO")
        val end = System.currentTimeMillis() + 30_000
        while (vm.results.value.map { it.id } != listOf(131) && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
        }
        screen { DetailScreen(vm, 131, {}, {}) }
        compose.onNodeWithText("MT/MO", substring = true).performClick()
        shot("24-ficha-lapras-gen3-mt")
    }

    @Test
    @Config(qualifiers = DARK)
    fun filtrosMovimientos() {
        val vm = vm()
        vm.updateQuery { it.copy(moves = Pick(setOf(57), setOf(89))) }
        shadowOf(Looper.getMainLooper()).idle()
        screen { FiltersScreen(vm) {} }
        compose.onNodeWithText("Movimientos").performClick()
        shot("14-filtros-movimientos")
    }

    @Test
    @Config(qualifiers = DARK)
    fun appMovimientos() {
        screen { AppNavHost() }
        compose.waitForIdle()
        compose.onNodeWithText("Movimientos").performClick()
        shot("06-app-movimientos")
    }

    // ---- Filtros de movimientos (0.6.0)

    /** Espera a que se sepa cuándo se tiene cada movimiento en el juego. */
    private fun waitAccess(vm: DexViewModel) {
        val end = System.currentTimeMillis() + 60_000
        while (vm.moveAccess.value == null && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun withMoveFilters(vm: DexViewModel) {
        vm.updateMoveQuery {
            it.copy(
                progress = 4,
                against = listOf("dragon"),
                hits = Pick.of(Hit.SUPER),
                powerCases = Pick(setOf(PowerCase.WEIGHT), setOf(PowerCase.HP)),
                statDirs = Pick(setOf(StatDir.UP_SELF), setOf(StatDir.DOWN_SELF)),
                stats = Pick.of(StatKey.SPEED),
                effects = Pick(no = setOf(MoveEffect.FLINCH)),
                phases = Pick(no = setOf(Phase.POST, Phase.NONE)),
            )
        }
        waitAccess(vm)
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun filtrosDeMovimientos() {
        val vm = vm()
        withMoveFilters(vm)
        screen { MoveFiltersScreen(vm) {} }
        listOf("En Pokémon Blanco", "Eficacia contra un tipo", "Efectos").forEach {
            compose.onNodeWithText(it).performClick()
        }
        shot("56-filtros-movimientos")
    }

    @Test
    @Config(qualifiers = TALL)
    fun filtrosDeMovimientosPokemon() {
        val vm = vm()
        withMoveFilters(vm)
        vm.updateMoveQuery {
            it.copy(learner = LearnerFilter(26, ways = Pick(setOf(MonLearnWay.EGG, MonLearnWay.PREVO), setOf(MonLearnWay.MACHINE))))
        }
        shadowOf(Looper.getMainLooper()).idle()
        screen { MoveFiltersScreen(vm) {} }
        listOf("Lo aprende un Pokémon", "Potencia que cambia").forEach { compose.onNodeWithText(it).performClick() }
        shot("56b-filtros-movimientos-pokemon")
    }

    // ---- 0.18.5: ataques simples (solo el golpe, potencia fija)

    @Test
    @Config(qualifiers = TALL)
    fun filtrosAtaquesSimples() {
        val vm = vm()
        vm.updateMoveQuery { it.copy(onlyDamage = true, fixedPower = true) }
        shadowOf(Looper.getMainLooper()).idle()
        screen { MoveFiltersScreen(vm) {} }
        compose.onNodeWithText("Ataques simples").performClick()
        shot("171-filtros-ataques-simples")
    }

    @Test
    @Config(qualifiers = TALL)
    fun buildElegirAtaqueSimple() {
        val vm = vm()
        waitRoutes(vm, 537)
        val id = build(vm, 537, listOf("surf", "mud-bomb"), "mystic-water", "Nado Rápido")
        screen { BuildMoveScreen(vm, id, 2) {} }
        compose.onNodeWithText("Solo el golpe").performClick()
        compose.onNodeWithText("Potencia fija").performClick()
        compose.waitForIdle()
        shot("172-build-elegir-ataque-simple")
    }

    @Test
    @Config(qualifiers = DARK)
    fun filtrosDeMovimientosBuscarPokemon() {
        val vm = vm()
        screen { MoveFiltersScreen(vm) {} }
        compose.onNodeWithText("Lo aprende un Pokémon").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("ga")
        shot("56c-filtros-movimientos-buscar")
    }

    @Test
    @Config(qualifiers = DARK)
    fun movimientosDeUnPokemon() {
        val vm = vm()
        vm.updateMoveQuery { it.copy(learner = LearnerFilter(445, ways = Pick(setOf(MonLearnWay.EGG), setOf(MonLearnWay.LEVEL)))) }
        shadowOf(Looper.getMainLooper()).idle()
        screen { MovesScreen(vm, {}, {}, {}) }
        shot("58b-movimientos-de-garchomp")
    }

    @Test
    @Config(qualifiers = TALL)
    fun filtrosDeMovimientosResto() {
        val vm = vm()
        vm.updateMoveQuery {
            it.copy(
                ways = Pick(setOf(LearnWay.MACHINE), setOf(LearnWay.EGG)),
                categories = Pick.of(MoveCategory.PHYSICAL),
                types = Pick(no = setOf("normal")),
                ranges = mapOf(MoveStat.POWER to Bounds(60, 120)),
                neverMisses = false,
                features = Pick(setOf(MoveFeature.CONTACT), setOf(MoveFeature.RECOIL)),
                boosts = Pick.of(AbilityBoost.TECHNICIAN),
                fixedDamage = Pick.of(FixedDamage.LEVEL),
                gens = Pick(no = setOf(1)),
            )
        }
        waitAccess(vm)
        screen { MoveFiltersScreen(vm) {} }
        listOf("Cómo se aprende", "Tipo y categoría", "Potencia, precisión y PP", "Características", "Generación").forEach {
            compose.onNodeWithText(it).performClick()
        }
        shot("57-filtros-movimientos-resto")
    }

    @Test
    @Config(qualifiers = DARK)
    fun movimientosEficacia() {
        val vm = vm()
        withMoveFilters(vm)
        vm.updateMoveQuery { it.copy(powerCases = Pick(), statDirs = Pick(), stats = Pick(), effects = Pick(), sort = MoveSort.EFFECT, descending = true) }
        shadowOf(Looper.getMainLooper()).idle()
        screen { MovesScreen(vm, {}, {}, {}) }
        shot("58-movimientos-eficacia")
    }

    @Test
    @Config(fontScale = 1.3f)
    fun movimientosEficaciaLetraGrande() {
        val vm = vm()
        withMoveFilters(vm)
        vm.updateMoveQuery { it.copy(powerCases = Pick(), statDirs = Pick(), stats = Pick(), effects = Pick(), sort = MoveSort.ACCESS) }
        shadowOf(Looper.getMainLooper()).idle()
        screen { MovesScreen(vm, {}, {}, {}) }
        shot("59-movimientos-eficacia-letra-grande")
    }

    @Test
    @Config(qualifiers = TALL)
    fun fichaDanzaDragon() {
        val vm = vm()
        waitAccess(vm)
        screen { MoveDetailScreen(vm, 349, {}, {}, {}) }
        shot("55b-ficha-danza-dragon")
    }

    @Test
    @Config(qualifiers = TALL)
    fun fichaPuas() {
        val vm = vm()
        waitAccess(vm)
        screen { MoveDetailScreen(vm, 191, {}, {}, {}) }
        shot("60-ficha-puas")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun fichaPuasToxicas() {
        val vm = vm()
        waitAccess(vm)
        screen { MoveDetailScreen(vm, 390, {}, {}, {}) }
        shot("61-ficha-puas-toxicas")
    }

    @Test
    @Config(qualifiers = TALL, fontScale = 1.3f)
    fun fichaSustitutoLetraGrande() {
        val vm = vm()
        waitAccess(vm)
        screen { MoveDetailScreen(vm, 164, {}, {}, {}) }
        shot("62-ficha-sustituto-letra-grande")
    }

    @Test
    @Config(qualifiers = TALL)
    fun fichaTrueno1Gen() {
        val vm = vm()
        vm.setContext(GameContext(game = null, gen = 1))
        shadowOf(Looper.getMainLooper()).idle()
        screen { MoveDetailScreen(vm, 87, {}, {}, {}) }
        shot("63-ficha-trueno-gen1")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun filtrosDeMovimientosNoLoAprende() {
        val vm = vm()
        vm.updateMoveQuery { it.copy(learner = LearnerFilter(445, learns = null), phases = Pick(setOf(Phase.NONE))) }
        waitAccess(vm)
        screen { MoveFiltersScreen(vm) {} }
        listOf("En Pokémon Blanco", "Lo aprende un Pokémon").forEach { compose.onNodeWithText(it).performClick() }
        shot("64-filtros-movimientos-sin-marcar")
    }

    private fun withAbilityFilters(vm: DexViewModel) {
        vm.updateAbilityQuery {
            it.copy(
                phases = Pick(no = setOf(Phase.NONE)),
                slots = Pick(no = setOf(AbilitySlot.HIDDEN)),
                types = Pick(no = setOf("normal")),
                effects = Pick(setOf(AbilityEffect.IMMUNE, AbilityEffect.WEATHER_USE), setOf(AbilityEffect.DRAWBACK)),
            )
        }
        val end = System.currentTimeMillis() + 30_000
        while (vm.abilityIndex.value.isEmpty() && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    @Config(qualifiers = TALL)
    fun filtrosDeHabilidades() {
        val vm = vm()
        withAbilityFilters(vm)
        screen { AbilityFiltersScreen(vm) {} }
        listOf("En Pokémon Blanco", "Quién la tiene", "Qué hace").forEach { compose.onNodeWithText(it).performClick() }
        shot("65-filtros-habilidades")
    }

    @Test
    @Config(qualifiers = DARK)
    fun habilidadesFiltradas() {
        val vm = vm()
        withAbilityFilters(vm)
        screen { AbilitiesScreen(vm, {}, {}, {}) }
        shot("66-habilidades-filtradas")
    }

    @Test
    @Config(qualifiers = DARK_TALL, fontScale = 1.3f)
    fun filtrosDeHabilidadesLetraGrande() {
        val vm = vm()
        vm.setContext(GameContext(game = null, gen = 4))
        shadowOf(Looper.getMainLooper()).idle()
        vm.updateAbilityQuery { it.copy(effects = Pick.of(AbilityEffect.ON_ENTRY), gens = Pick.of(4)) }
        shadowOf(Looper.getMainLooper()).idle()
        screen { AbilityFiltersScreen(vm) {} }
        listOf("Qué hace", "Generación").forEach { compose.onNodeWithText(it).performClick() }
        shot("67-filtros-habilidades-gen4-letra-grande")
    }

    @Test
    @Config(qualifiers = TALL)
    fun tiposDefensaUno() {
        val vm = vm()
        vm.setDefenseMode(true)
        vm.setDefense(listOf("normal"))
        screen { TypesScreen(vm, {}, {}) }
        shot("68-tipos-defensa-normal")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun tiposDefensaDos() {
        val vm = vm()
        vm.setDefenseMode(true)
        vm.setDefense(listOf("ghost", "poison"))
        screen { TypesScreen(vm, {}, {}) }
        shot("69-tipos-defensa-fantasma-veneno")
    }

    @Test
    fun tiposDefensaVacio() {
        val vm = vm()
        vm.setDefenseMode(true)
        vm.setDefense(emptyList())
        screen { TypesScreen(vm, {}, {}) }
        shot("70-tipos-defensa-vacio")
    }

    @Test
    @Config(qualifiers = TALL)
    fun paginaTipoFuego() {
        val vm = vm()
        screen { TypeScreen(vm, "fire", {}, {}, {}, {}, {}) }
        shot("71-tipo-fuego")
    }

    @Test
    @Config(qualifiers = DARK_TALL, fontScale = 1.3f)
    fun paginaTipoFantasmaGen1() {
        val vm = vm()
        vm.setContext(GameContext(game = null, gen = 1))
        shadowOf(Looper.getMainLooper()).idle()
        screen { TypeScreen(vm, "ghost", {}, {}, {}, {}, {}) }
        shot("72-tipo-fantasma-gen1-letra-grande")
    }

    /** Espera a que se sepa cómo tiene cada movimiento [mon] en el juego (con quién y cuándo). */
    private fun waitRoutes(vm: DexViewModel, mon: Int) {
        waitAccess(vm)
        val end = System.currentTimeMillis() + 60_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            val ok = vm.learnerRoutes.value?.invoke(mon)?.values?.any { l -> l.any { it.access != null } } == true
            if (ok) break
            Thread.sleep(25)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    @Config(qualifiers = DARK)
    fun movimientosHuevoDeMusharna() {
        val vm = vm()
        vm.updateMoveQuery { it.copy(learner = LearnerFilter(518, ways = Pick.of(MonLearnWay.EGG))) }
        waitRoutes(vm, 518)
        screen { MovesScreen(vm, {}, {}, {}) }
        shot("73-movimientos-huevo-musharna")
    }

    @Test
    @Config(fontScale = 1.3f)
    fun movimientosDeFerrothornLetraGrande() {
        val vm = vm()
        vm.updateMoveQuery { it.copy(learner = LearnerFilter(598), sort = MoveSort.HOW) }
        waitRoutes(vm, 598)
        screen { MovesScreen(vm, {}, {}, {}) }
        shot("74-movimientos-ferrothorn-letra-grande")
    }

    @Test
    @Config(qualifiers = TALL)
    fun fichaBarreraDeMusharna() {
        val vm = vm()
        waitRoutes(vm, 518)
        screen { MoveDetailScreen(vm, 112, {}, {}, {}, monId = 518) }
        shot("75-ficha-barrera-musharna")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun fichaDrenadorasDeFerrothorn() {
        val vm = vm()
        // Su partida (0.19.2): sin Snivy, el padre que antes se tiene es Cottonee, que solo llega hembra.
        vm.setContext(GameContext(game = GameContext.WHITE).withPick(GameContext.STARTER, "tepig"))
        waitRoutes(vm, 598)
        screen { MoveDetailScreen(vm, 73, {}, {}, {}, monId = 598) }
        shot("76-ficha-drenadoras-ferrothorn")
    }

    @Test
    @Config(qualifiers = TALL)
    fun filtrosLoAprendeSinIntercambios() {
        val vm = vm()
        vm.updateMoveQuery { it.copy(learner = LearnerFilter(518, inGame = true)) }
        waitRoutes(vm, 518)
        screen { MoveFiltersScreen(vm) {} }
        compose.onNodeWithText("Lo aprende un Pokémon").performClick()
        shot("77-filtros-lo-aprende-sin-intercambios")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun fichaFerrothornHuevo() {
        val vm = vm()
        waitRoutes(vm, 598)
        screen { DetailScreen(vm, 598, {}, {}) }
        runCatching { compose.onAllNodesWithText("Huevo 8").onFirst().performClick() }
            .onFailure { runCatching { compose.onAllNodesWithText("Huevo 8", useUnmergedTree = true).onFirst().performClick() } }
        shot("78-ficha-ferrothorn-huevo")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun movimientosHuevoEnLaFichaDeFerrothorn() {
        val vm = vm()
        waitRoutes(vm, 598)
        val mons = vm.mons.value
        val m = mons.first { it.id == 598 }
        val species = mons.filter { !it.isForm }.associateBy { it.number }
        val input = MovesInput(vm.learnsets.value, vm.version.value, species, routes = vm.learnerRoutes.value) {}
        screen {
            Surface(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                ) {
                    MovesCard(m, vm.dex.value!!, vm.context.value, input, {}, initial = LearnMethod.EGG)
                }
            }
        }
        shot("78b-ficha-ferrothorn-movimientos-huevo")
    }

    @Test
    @Config(qualifiers = TALL)
    fun listaAprendeSinIntercambios() {
        val vm = vm()
        vm.updateQuery { it.copy(moves = Pick.of(112), movesInGame = false) }
        waitRoutes(vm, 518)
        screen { FiltersScreen(vm) {} }
        runCatching { compose.onNodeWithText("Movimientos").performClick() }
        shot("79-filtros-lista-aprende-sin-intercambios")
    }

    /** Espera a que se sepa con qué tipos puede hacer daño el Pokémon de la cobertura. */
    private fun waitAttacks(vm: DexViewModel) {
        val end = System.currentTimeMillis() + 60_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            if (vm.coverageAttacks.value != null) break
            Thread.sleep(25)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    @Config(qualifiers = TALL)
    fun coberturaConFerrothorn() {
        val vm = vm()
        waitRoutes(vm, 598)
        vm.setDefenseMode(false)
        vm.clearCoverage()
        vm.setCoverageMon(598)
        vm.cycleCoverage("grass")
        vm.cycleCoverage("electric")
        vm.cycleCoverage("electric") // tachado: que no lo recomiende
        waitAttacks(vm)
        screen { TypesScreen(vm, {}, {}) }
        shot("80-cobertura-con-ferrothorn")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun coberturaConScraftySinIntercambios() {
        val vm = vm()
        waitRoutes(vm, 560)
        vm.setDefenseMode(false)
        vm.clearCoverage()
        vm.setCoverageMon(560)
        vm.setCoverageInGame(true)
        vm.cycleCoverage("fighting")
        vm.cycleCoverage("dark")
        waitAttacks(vm)
        screen { TypesScreen(vm, {}, {}) }
        shot("81-cobertura-scrafty-sin-intercambios")
    }

    @Test
    @Config(qualifiers = TALL)
    fun fichaPuasExplicada() {
        val vm = vm()
        screen { MoveDetailScreen(vm, 191, {}, {}, {}) }
        shot("82-ficha-puas-explicada")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun fichaPatadaBajaExplicada() {
        val vm = vm()
        screen { MoveDetailScreen(vm, 67, {}, {}, {}) }
        shot("83-ficha-patada-baja-explicada")
    }

    @Test
    @Config(qualifiers = TALL)
    fun fichaMetronomoExplicada() {
        val vm = vm()
        screen { MoveDetailScreen(vm, 118, {}, {}, {}) }
        shot("84-ficha-metronomo-explicada")
    }

    @Test
    @Config(qualifiers = TALL, fontScale = 1.3f)
    fun fichaAzoteLetraGrande() {
        val vm = vm()
        screen { MoveDetailScreen(vm, 175, {}, {}, {}) }
        shot("85-ficha-azote-letra-grande")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun fichaSustitutoExplicada() {
        val vm = vm()
        screen { MoveDetailScreen(vm, 164, {}, {}, {}) }
        shot("86-ficha-sustituto-explicada")
    }

    @Test
    @Config(qualifiers = TALL)
    fun coberturaCombinaciones() {
        val vm = vm()
        vm.setDefenseMode(false)
        vm.clearCoverage()
        vm.setCoverageScope(CoverageScope.COMBOS)
        vm.setCoverageAllCombos(false)
        vm.cycleCoverage("grass")
        vm.cycleCoverage("fire")
        screen { TypesScreen(vm, {}, {}) }
        shot("87-cobertura-combinaciones")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun coberturaTodasLasCombinaciones() {
        val vm = vm()
        vm.setDefenseMode(false)
        vm.clearCoverage()
        vm.setCoverageScope(CoverageScope.COMBOS)
        vm.setCoverageAllCombos(true)
        vm.cycleCoverage("water")
        vm.cycleCoverage("ice")
        screen { TypesScreen(vm, {}, {}) }
        shot("88-cobertura-todas-las-combinaciones")
    }

    @Test
    fun coberturaParaEmpezarCombinaciones() {
        val vm = vm()
        vm.setDefenseMode(false)
        vm.clearCoverage()
        vm.setCoverageScope(CoverageScope.COMBOS)
        screen { TypesScreen(vm, {}, {}) }
        shot("89-cobertura-para-empezar-combinaciones")
    }

    @Test
    @Config(qualifiers = TALL)
    fun tipoFuegoContraDosTipos() {
        val vm = vm()
        screen { TypeScreen(vm, "fire", {}, {}, {}, {}, {}) }
        shot("90-tipo-fuego-contra-dos-tipos")
    }

    // ---- Builds (0.13.0)

    /** Un build guardado: Pokémon, movimientos (por clave), objeto, habilidad (por nombre) y lo demás. */
    private fun build(
        vm: DexViewModel,
        mon: Int,
        moves: List<String>,
        item: String? = null,
        ability: String? = null,
        change: (Build) -> Build = { it },
    ): Long {
        val dex = vm.dex.value!!
        val id = vm.newBuild(mon)
        val m = vm.mons.value.first { it.id == mon }
        vm.updateBuild(id) { b ->
            change(
                b.copy(
                    moves = moves.map { k -> dex.moves.first { it.k == k }.id } + List(4 - moves.size) { null },
                    item = item,
                    ability = ability?.let { n -> m.abilities.first { it.name == n }.id },
                ),
            )
        }
        return id
    }

    @Test
    fun buildsLista() {
        val vm = vm()
        build(vm, 212, listOf("bullet-punch", "u-turn", "superpower", "pursuit"), "choice-band", "Experto") { it.copy(nature = Nature.ADAMANT) }
        build(vm, 445, listOf("earthquake", "outrage", "fire-blast", "swords-dance"), "life-orb") { it.copy(nature = Nature.JOLLY) }
        build(vm, 609, listOf("shadow-ball", "flamethrower"), "choice-specs", "Absorbe Fuego")
        vm.setGameTab(GameTab.MINE)
        screen { GameScreen(vm, {}, {}, {}) }
        shot("91-builds-lista")
    }

    @Test
    @Config(qualifiers = TALL)
    fun buildGarchomp() {
        val vm = vm()
        waitRoutes(vm, 445)
        val id = build(vm, 445, listOf("earthquake", "outrage", "fire-blast", "stone-edge"), "life-orb") {
            it.copy(nature = Nature.JOLLY, evs = listOf(4, 252, 0, 0, 0, 252))
        }
        vm.setBuildStatFactor(true)
        vm.setBuildScope(BuildScope.TYPES)
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        shot("92-build-garchomp")
    }

    /** Baja la página hasta que su tarjeta número [index] quede arriba del todo. */
    private fun scrollToItem(index: Int) {
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(index)
        compose.waitForIdle()
    }

    /** Las tarjetas de la página de un build (que no es tuyo): cabecera, ataques, stats, velocidad, cobertura... */
    private val BUILD_COVERAGE = 4

    @Test
    @Config(qualifiers = TALL)
    fun buildEstadistica() {
        val vm = vm()
        waitRoutes(vm, 445)
        val id = build(vm, 445, listOf("earthquake", "outrage", "fire-blast", "stone-edge"), "life-orb") {
            it.copy(nature = Nature.JOLLY, evs = listOf(4, 252, 0, 0, 0, 252))
        }
        vm.setBuildStatFactor(true)
        vm.setBuildScope(BuildScope.TYPES)
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        scrollToItem(BUILD_COVERAGE)
        compose.onNodeWithText("Más daño").performClick()
        shot("140-build-estadistica-tipos")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun buildEstadisticaPorPokemon() {
        val vm = vm()
        waitRoutes(vm, 212)
        val id = build(vm, 212, listOf("bullet-punch", "u-turn", "superpower", "pursuit"), "choice-band", "Experto") {
            it.copy(nature = Nature.ADAMANT, level = 100)
        }
        vm.setBuildScope(BuildScope.COMBOS)
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        scrollToItem(BUILD_COVERAGE)
        compose.onNodeWithText("Por Pokémon").performClick()
        shot("141-build-estadistica-por-pokemon")
    }

    @Test
    @Config(qualifiers = TALL)
    fun buildFiltrarCombinaciones() {
        val vm = vm()
        waitRoutes(vm, 212)
        val id = build(vm, 212, listOf("bullet-punch", "u-turn", "superpower", "pursuit"), "choice-band", "Experto") {
            it.copy(nature = Nature.ADAMANT, level = 100)
        }
        vm.setBuildScope(BuildScope.COMBOS)
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        scrollToItem(BUILD_COVERAGE)
        // La primera bola abierta, con los tipos para elegir.
        compose.onNodeWithText("Tipo 1").performClick()
        shot("155-build-bolas-abiertas")
        // Agua en la primera: las combinaciones con Agua.
        compose.onAllNodesWithText("Agua").onFirst().performClick()
        shot("156-build-filtrar-agua")
        // Y Tierra en la segunda: justo Agua/Tierra.
        compose.onNodeWithText("Tipo 2").performClick()
        compose.onAllNodesWithText("Tierra").onFirst().performClick()
        shot("157-build-filtrar-agua-tierra")
    }

    @Test
    fun listaBuscando() {
        // Suyo, 0.18.0: la lupa cambia la barra por el buscador, "siempre limpio"; "tanto si buscas como
        // si sales, se quita la barra buscador y vuelve la barra normal".
        val vm = vm()
        vm.updateQuery { it.copy(search = "char") }
        screen { ListScreen(vm, {}, {}, {}, {}) }
        compose.onNodeWithContentDescription("Buscar").performClick()
        compose.waitForIdle()
        check(vm.query.value.search == "") { "Al abrir el buscador, lo de antes se quita: '${vm.query.value.search}'" }
        compose.onNode(hasSetTextAction()).performTextInput("pika")
        compose.waitForIdle()
        check(vm.query.value.search == "pika") { "Escribir filtra al momento: '${vm.query.value.search}'" }
        shot("144-lista-buscador-abierto")
        // Buscar (la lupa del teclado): vuelve la barra; lo buscado se queda, en una ficha que lo quita.
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.waitForIdle()
        check(vm.query.value.search == "pika") { "Lo buscado se queda: '${vm.query.value.search}'" }
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithText("«pika»").assertExists()
        shot("145-lista-buscado")
        // Otra vez la lupa: limpio. Y la flecha sale sin nada buscado.
        compose.onNodeWithContentDescription("Buscar").performClick()
        compose.waitForIdle()
        check(vm.query.value.search == "") { "Otra vez la lupa: limpio: '${vm.query.value.search}'" }
        compose.onNode(hasSetTextAction()).performTextInput("bulba")
        compose.onNodeWithContentDescription("Salir sin buscar").performClick()
        compose.waitForIdle()
        check(vm.query.value.search == "") { "Salir no busca: '${vm.query.value.search}'" }
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithContentDescription("Ajustes").assertExists()
    }

    @Test
    @Config(qualifiers = TALL)
    fun ajustesBlanco() {
        // Suyo, 0.18.0: el juego y el inicial, "algo que hago una vez cada mucho", en Ajustes.
        val vm = vm()
        vm.setBadges("white", 3)
        screen { SettingsScreen(vm, {}, {}) }
        shot("158-ajustes-blanco")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun ajustesSinJuego() {
        val vm = vm()
        vm.setContext(GameContext(game = null, gen = 3))
        screen { SettingsScreen(vm, {}, {}) }
        shot("159-ajustes-sin-juego-gen-3")
    }

    @Test
    @Config(qualifiers = TALL)
    fun zonasBuscadasYMedallas() {
        // Las medallas de las zonas, en una línea que se abre; lo buscado, en una ficha.
        val vm = vm()
        vm.setBadges("white", 5)
        vm.setGameTab(GameTab.ZONES)
        vm.updateZoneQuery { it.copy(text = "Ruta") }
        waitZones(vm)
        screen { GameScreen(vm, {}, {}, {}) }
        compose.onNodeWithText("«Ruta»").assertExists()
        compose.onNodeWithText("Tus medallas", substring = true).performClick()
        shot("160-zonas-buscadas-medallas-abiertas")
    }

    @Test
    fun listaDeUnaCombinacion() {
        // Lo que sale al tocar "Bicho/Eléctrico" en la cobertura del build (lo mismo que hace AppNavHost.showTypes).
        val vm = vm()
        vm.updateQuery { q -> Query(sort = q.sort, descending = q.descending, types = Pick(setOf("bug", "electric")), typesAll = true, typeCount = 2) }
        screen { ListScreen(vm, {}, {}, {}, {}) }
        shot("143-lista-bicho-electrico")
    }

    @Test
    @Config(qualifiers = TALL)
    fun buildVelocidadEspacioRaro() {
        val vm = vm()
        waitRoutes(vm, 579)
        // Su proyecto: un Reuniclus de Espacio Raro, Mansa y con la Velocidad lo más baja posible.
        val id = build(vm, 579, listOf("trick-room", "psychic", "focus-blast", "recover"), "leftovers", "Muro Mágico") {
            it.copy(nature = Nature.QUIET, ivs = listOf(31, 31, 31, 31, 31, 0), evs = listOf(252, 0, 4, 252, 0, 0))
        }
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        scrollToItem(BUILD_COVERAGE - 2)
        shot("142-build-velocidad-espacio-raro")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun buildScizorCombinaciones() {
        val vm = vm()
        waitRoutes(vm, 212)
        val id = build(vm, 212, listOf("bullet-punch", "u-turn", "superpower", "pursuit"), "choice-band", "Experto") {
            it.copy(nature = Nature.ADAMANT, level = 100)
        }
        vm.setBuildStatFactor(false)
        vm.setBuildScope(BuildScope.COMBOS)
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        shot("93-build-scizor-combinaciones")
    }

    @Test
    @Config(qualifiers = TALL)
    fun buildElegirMovimiento() {
        val vm = vm()
        waitRoutes(vm, 445)
        val id = build(vm, 445, listOf("earthquake", "outrage"), "choice-band")
        screen { BuildMoveScreen(vm, id, 2) {} }
        shot("94-build-elegir-movimiento")
    }

    @Test
    @Config(qualifiers = TALL)
    fun buildElegirObjeto() {
        val vm = vm()
        val id = build(vm, 445, listOf("earthquake", "fling"), "life-orb")
        screen { BuildItemScreen(vm, id) {} }
        shot("95-build-elegir-objeto")
    }

    @Test
    @Config(qualifiers = DARK_TALL, fontScale = 1.3f)
    fun buildLetraGrande() {
        val vm = vm()
        waitRoutes(vm, 637)
        val id = build(vm, 637, listOf("bug-buzz", "fiery-dance", "quiver-dance", "hidden-power"), "bug-gem") {
            it.copy(nature = Nature.TIMID, ivs = listOf(31, 30, 31, 30, 31, 30))
        }
        vm.setBuildStatFactor(false)
        vm.setBuildScope(BuildScope.TYPES)
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        shot("96-build-volcarona-letra-grande")
    }

    @Test
    fun buildNaturalezas() {
        screen {
            Surface {
                Column(Modifier.padding(16.dp)) { NatureGrid(Nature.ADAMANT) {} }
            }
        }
        shot("97-build-naturalezas")
    }

    @Test
    @Config(qualifiers = TALL)
    fun buildPotenciasVariables() {
        val vm = vm()
        waitRoutes(vm, 76)
        val id = build(vm, 76, listOf("rollout", "magnitude", "heavy-slam", "gyro-ball"))
        vm.setBuildStatFactor(false)
        vm.setBuildScope(BuildScope.TYPES)
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        shot("100-build-golem-potencias-variables")
    }

    @Test
    @Config(qualifiers = TALL)
    fun buildCasosElegidos() {
        val vm = vm()
        waitRoutes(vm, 497)
        // Hierba Lazo contra uno de 200 kg o más, Vendetta atacando segundo, Meteorobola con sol y Azote sin elegir.
        val id = build(vm, 497, listOf("grass-knot", "payback", "weather-ball", "flail")) {
            it.copy(cases = listOf("120", "x2", null, null), weather = "sun")
        }
        vm.setBuildStatFactor(false)
        vm.setBuildScope(BuildScope.TYPES)
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        shot("154-build-casos-elegidos")
    }

    // ---- En combate (0.18.3): el clima, Gravedad, las pantallas y las subidas

    @Test
    @Config(qualifiers = TALL)
    fun buildLluvia() {
        val vm = vm()
        waitRoutes(vm, 537)
        // Su Seismitoad: Mansa, Nado Rápido, especial; con lluvia, Agua ×1,5 y el doble de Velocidad.
        val id = build(vm, 537, listOf("surf", "mud-bomb", "sludge-wave", "hyper-voice"), "mystic-water", "Nado Rápido") {
            it.copy(nature = Nature.QUIET, evs = listOf(252, 0, 4, 252, 0, 0), weather = "rain")
        }
        vm.setBuildStatFactor(false)
        vm.setBuildScope(BuildScope.TYPES)
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        shot("165-build-lluvia-ataques")
        scrollToItem(BUILD_COVERAGE)
        shot("166-build-lluvia-cobertura")
        scrollToItem(BUILD_COVERAGE - 1)
        shot("168-build-lluvia-velocidad")
    }

    // ---- 0.18.4: "En el juego" en la cobertura por combinaciones y la copia de la lista

    @Test
    @Config(qualifiers = TALL)
    fun buildCombinacionesEnElJuego() {
        val vm = vm()
        waitRoutes(vm, 537)
        val id = build(vm, 537, listOf("surf", "mud-bomb", "sludge-wave", "hyper-voice"), "mystic-water", "Nado Rápido") {
            it.copy(nature = Nature.QUIET, evs = listOf(252, 0, 4, 252, 0, 0))
        }
        vm.setBuildStatFactor(false)
        vm.setBuildScope(BuildScope.COMBOS)
        vm.setBuildGame(Query(phases = Pick(no = setOf(Phase.NONE)), progress = 5))
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        scrollToItem(BUILD_COVERAGE)
        compose.onNodeWithText("En Pokémon Blanco").performClick()
        compose.waitForIdle()
        shot("169-build-combinaciones-en-el-juego")
    }

    @Test
    fun listaCopia() {
        val vm = vm()
        // Lo de la sección no cambia: la copia lleva lo suyo (Agua/Tierra que se consiguen con 5 medallas).
        val copy = Query(
            types = Pick(setOf("water", "ground")),
            typesAll = true,
            typeCount = 2,
            phases = Pick(no = setOf(Phase.NONE)),
            progress = 5,
        )
        screen { ListCopyScreen(vm, copy, {}, {}) }
        shot("170-lista-copia")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun buildGravedadYSubidas() {
        val vm = vm()
        waitRoutes(vm, 445)
        val id = build(vm, 445, listOf("earthquake", "brick-break", "draco-meteor", "fly"), "life-orb") {
            it.copy(nature = Nature.NAIVE, atkStage = 2, battle = setOf("gravity", "reflect"))
        }
        vm.setBuildStatFactor(false)
        vm.setBuildScope(BuildScope.TYPES)
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        shot("167-build-gravedad-subidas")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun buildHierbaLazoYMeteorobola() {
        val vm = vm()
        waitRoutes(vm, 497)
        val id = build(vm, 497, listOf("grass-knot", "weather-ball", "leaf-storm", "facade"), "miracle-seed")
        vm.setBuildStatFactor(true)
        vm.setBuildScope(BuildScope.TYPES)
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        shot("101-build-serperior-hierba-lazo")
    }

    @Test
    fun fichaConBuild() {
        val vm = vm()
        screen { DetailScreen(vm, 445, {}, {}, onNewBuild = {}) }
        shot("99-ficha-con-boton-de-build")
    }

    @Test
    @Config(qualifiers = DARK, fontScale = 1.3f)
    fun buildsBarraLetraGrande() {
        screen { AppNavHost() }
        shot("98-barra-con-builds-letra-grande")
    }

    // ---- Pokémon Perla (0.14.0)

    /** Pasa el contexto a Pokémon Perla (con el inicial elegido) y espera a que todo se recalcule. */
    private fun pearl(vm: DexViewModel, starter: String? = null) {
        vm.setContext(GameContext(game = GameContext.PEARL).withPick(GameContext.STARTER, starter))
        val end = System.currentTimeMillis() + 60_000
        while (System.currentTimeMillis() < end &&
            (vm.results.value.firstOrNull()?.gen != 4 || vm.gameMoves.value?.game?.gen != 4)
        ) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun perlaLista() {
        val vm = vm()
        pearl(vm)
        screen { ListScreen(vm, {}, {}, {}, {}) }
        shot("110-perla-lista")
    }

    @Test
    @Config(qualifiers = TALL)
    fun perlaFichaElekid() {
        val vm = vm()
        pearl(vm)
        screen { DetailScreen(vm, 239, {}, {}) }
        shot("111-perla-ficha-elekid-ranura-gba")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun perlaFichaGible() {
        val vm = vm()
        pearl(vm)
        screen { DetailScreen(vm, 443, {}, {}) }
        shot("112-perla-ficha-gible")
    }

    @Test
    @Config(qualifiers = DARK)
    fun perlaFichaDialga() {
        val vm = vm()
        pearl(vm)
        screen { DetailScreen(vm, 483, {}, {}) }
        shot("113-perla-ficha-dialga")
    }

    @Test
    @Config(qualifiers = TALL)
    fun perlaFichaTerremoto() {
        val vm = vm()
        pearl(vm)
        screen { MoveDetailScreen(vm, 89, {}, {}, {}) }
        shot("114-perla-ficha-terremoto")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun perlaFiltros() {
        val vm = vm()
        pearl(vm)
        vm.updateQuery { it.copy(progress = 3) }
        screen { FiltersScreen(vm) {} }
        compose.onNodeWithText("En Pokémon Perla").performClick()
        shot("115-perla-filtros")
    }

    @Test
    @Config(qualifiers = TALL)
    fun perlaFichaTurtwigConPiplup() {
        val vm = vm()
        pearl(vm, starter = "piplup")
        screen { DetailScreen(vm, 387, {}, {}) }
        shot("116-perla-ficha-turtwig-otro-inicial")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun perlaFichaSpiritomb() {
        val vm = vm()
        pearl(vm)
        screen { DetailScreen(vm, 442, {}, {}) }
        shot("117-perla-ficha-spiritomb")
    }

    // ---- Habilidades con todo detalle (0.15.0)

    @Test
    @Config(qualifiers = TALL)
    fun habilidadPararrayos() {
        val vm = vm()
        screen { AbilityDetailScreen(vm, 31, {}, {}, {}) }
        shot("120-habilidad-pararrayos")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun habilidadSincroniaEnPerla() {
        val vm = vm()
        pearl(vm)
        screen { AbilityDetailScreen(vm, 28, {}, {}, {}) }
        shot("121-habilidad-sincronia-perla")
    }

    @Test
    @Config(qualifiers = TALL)
    fun habilidadRompemoldes() {
        val vm = vm()
        screen { AbilityDetailScreen(vm, 104, {}, {}, {}) }
        shot("122-habilidad-rompemoldes")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun habilidadRecogidaGen3() {
        val vm = vm()
        vm.setContext(GameContext(game = null, gen = 3))
        shadowOf(Looper.getMainLooper()).idle()
        screen { AbilityDetailScreen(vm, 53, {}, {}, {}) }
        shot("123-habilidad-recogida-gen3")
    }

    @Test
    @Config(qualifiers = DARK, fontScale = 1.3f)
    fun habilidadElectricidadEstaticaLetraGrande() {
        val vm = vm()
        screen { AbilityDetailScreen(vm, 9, {}, {}, {}) }
        shot("124-habilidad-electricidad-estatica-letra-grande")
    }

    @Test
    @Config(qualifiers = TALL)
    fun fichaConHabilidadesExplicadas() {
        val vm = vm()
        screen { DetailScreen(vm, 26, {}, {}) }
        shot("125-ficha-raichu-habilidades")
    }

    // ---- Partida: Mis Pokémon con sus EVs y las zonas (0.16.0)

    /** Espera a que estén las zonas del juego del contexto. */
    private fun waitZones(vm: DexViewModel) {
        val end = System.currentTimeMillis() + 60_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            val z = vm.zones.value
            if (z != null && z.game == vm.context.value.game) break
            Thread.sleep(25)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Un Scraggy tuyo a medio entrenar en la Ruta 4 (todo Ataque), con Brazal Recio. */
    private fun myScraggy(vm: DexViewModel): Long {
        val id = vm.newMine(559)
        vm.updateBuild(id) {
            it.copy(
                nick = "Cría 1", level = 31, nature = Nature.ADAMANT, item = "power-bracer",
                evs = listOf(8, 132, 0, 0, 0, 20), trainZone = ZoneRef("white", "Ruta 4", "walk").encode(),
            )
        }
        vm.trainBattle(id, vm.mons.value.first { it.name == "Sandile" })
        return id
    }

    @Test
    @Config(qualifiers = TALL)
    fun partidaMisPokemon() {
        val vm = vm()
        myScraggy(vm)
        val t = vm.newMine(602)
        vm.updateBuild(t) {
            it.copy(level = 25, nature = Nature.RASH, evs = listOf(0, 0, 0, 64, 0, 0), evGoal = listOf(4, 0, 0, 252, 0, 252))
        }
        build(vm, 560, listOf("high-jump-kick", "crunch", "drain-punch", "bulk-up"), "leftovers", "Autoestima") {
            it.copy(nature = Nature.ADAMANT, evs = listOf(252, 252, 0, 0, 4, 0))
        }
        // Unos cuantos más (suyo, 0.18.2: "con 5 Pokémon ya me ocupa dos pantallas").
        vm.addMine(536, 'F', Nature.CAREFUL, null, listOf(10, 10, 10, 31, 10, 10), emptyList(), false)
        vm.addMine(536, 'F', Nature.QUIRKY, null, null, emptyList(), false)
        vm.addMine(618, 'M', null, null, null, emptyList(), false)
        vm.addMine(607, null, null, null, null, emptyList(), false)
        // Una cría de «Cría nueva» (0.21.3): su naturaleza y sus IV, de un vistazo.
        vm.addChild(597, 'F', Nature.SASSY, null, mapOf(0 to 12..30, 1 to 31..31, 2 to 0..17, 3 to 0..30, 4 to 31..31, 5 to 5..30), emptyList(), null)
        vm.setGameTab(GameTab.MINE)
        screen { GameScreen(vm, {}, {}, {}) }
        shot("130-partida-mis-pokemon")
    }

    @Test
    @Config(qualifiers = TALL)
    fun criaEnTusPokemon() {
        // Suyo, 0.21.3: "las crías que pongo en «Cría nueva»... no se les pasa bien toda la info, los IV, márgenes".
        // Su página: en Stats, lo que se sabe (no un 31 que no es); en Para criar, los seis de un vistazo.
        val vm = vm()
        val id = vm.addChild(597, 'F', Nature.SASSY, null,
            mapOf(0 to 12..30, 1 to 31..31, 2 to 0..17, 3 to 0..30, 4 to 31..31, 5 to 5..30), emptyList(), null)
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        shot("203-cria-en-tus-pokemon")
        scrollToItem(4)
        shot("204-cria-stats")
    }

    @Test
    @Config(qualifiers = TALL)
    fun partidaZonasBlanco() {
        val vm = vm()
        vm.setBadges("white", 3)
        vm.setGameTab(GameTab.ZONES)
        waitZones(vm)
        screen { GameScreen(vm, {}, {}, {}) }
        shot("131-zonas-blanco-3-medallas")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun partidaZonasAtaqueVelocidad() {
        val vm = vm()
        // Su ejemplo: un 80 % de solo Ataque y un 20 % de Velocidad.
        vm.updateZoneQuery {
            ZoneQuery(
                evs = Pick(setOf(1, 5)),
                only = mapOf(1 to Bounds(80, 100), 5 to Bounds(20, 100)),
                season = null,
            )
        }
        vm.setGameTab(GameTab.ZONES)
        waitZones(vm)
        screen { GameScreen(vm, {}, {}, {}) }
        shot("132-zonas-ataque-velocidad")
    }

    @Test
    @Config(qualifiers = TALL)
    fun zonasFiltros() {
        val vm = vm()
        vm.updateZoneQuery { ZoneQuery(evs = Pick(setOf(1), setOf(0)), only = mapOf(1 to Bounds(80, 100))) }
        waitZones(vm)
        screen { ZoneFiltersScreen(vm) {} }
        listOf("Afinar los EVs", "Cuándo juegas", "Dónde y cómo").forEach { compose.onNodeWithText(it).performClick() }
        shot("133-zonas-filtros")
    }

    @Test
    @Config(qualifiers = TALL)
    fun zonasFiltrosPerla() {
        // 0.18.6: en Perla, "Se puede entrenar" (sin la Zona Safari ni los árboles de miel), aparte de los EVs.
        val vm = vm()
        vm.setContext(GameContext(game = GameContext.PEARL))
        vm.updateZoneQuery { ZoneQuery(evs = Pick(setOf(5))).forTraining() }
        waitZones(vm)
        screen { ZoneFiltersScreen(vm) {} }
        compose.onNodeWithText("Dónde y cómo").performClick()
        shot("133b-zonas-filtros-perla")
    }

    @Test
    @Config(qualifiers = TALL)
    fun zonaRuta2() {
        val vm = vm()
        waitZones(vm)
        val i = vm.dex.value!!.zones("white").indexOfFirst { it.title == "Ruta 2" }
        screen { ZoneScreen(vm, i, {}, {}, {}) }
        shot("134-zona-ruta-2")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun zonaPerlaRuta210() {
        val vm = vm()
        pearl(vm)
        vm.updateZoneQuery { it.copy(time = "ni") }
        waitZones(vm)
        val i = vm.dex.value!!.zones("pearl").indexOfFirst { it.title == "Ruta 210 · oeste (hacia Pueblo Caelestis)" }
        screen { ZoneScreen(vm, i, {}, {}, {}) }
        shot("135-zona-perla-ruta-210-noche")
    }

    @Test
    @Config(qualifiers = TALL)
    fun buildMioConEvs() {
        val vm = vm()
        val id = myScraggy(vm)
        waitRoutes(vm, 559)
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        shot("136-mio-contador-evs")
    }

    // ---- El ayudante de cría (0.17.0)

    /** Su plan: un Scraggy Firme con PS y Ataque 31 y Velocidad de 25 para arriba (y, si acaso, Puño Drenaje). */
    private fun scraggyPlan(vm: DexViewModel, drainPunch: Boolean = false): Long {
        val id = vm.newPlan(559)
        val drain = vm.dex.value!!.moves.first { it.k == "drain-punch" }.id
        vm.updatePlan(id) {
            it.copy(
                natures = setOf(Nature.ADAMANT),
                ivs = List(6) { IvRange.ANY }.toMutableList().also { l ->
                    l[0] = IvRange.PERFECT
                    l[1] = IvRange.PERFECT
                    l[5] = IvRange(25, 31)
                },
                moves = if (drainPunch) listOf(drain) else emptyList(),
            )
        }
        return id
    }

    /** Espera a que el plan esté calculado (en segundo plano). */
    private fun waitPlan(vm: DexViewModel, id: Long) {
        val end = System.currentTimeMillis() + 180_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            if (vm.planResult.value?.first == id && !vm.planBusy.value) break
            Thread.sleep(50)
        }
        repeat(5) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
        }
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun planScraggy() {
        val vm = vm()
        waitRoutes(vm, 559)
        val id = scraggyPlan(vm)
        screen { PlanScreen(vm, id, {}, {}, {}) }
        waitPlan(vm, id)
        shot("148-plan-scraggy")
        scrollToItem(5)
        shot("149-plan-scraggy-abajo")
    }

    @Test
    @Config(qualifiers = TALL)
    fun planFerrothornDrenadoras() {
        // Suyo, 0.19.2: el Ferrothorn con Drenadoras ("la app me dice Cottonee y la cría, Sunkern") y qué buscar al
        // atrapar los padres ("como mínimo el primer Ferroseed debería tener alguno de los IV que quiero").
        val vm = vm()
        vm.setContext(GameContext(game = GameContext.WHITE).withPick(GameContext.STARTER, "tepig"))
        waitRoutes(vm, 598)
        val seed = vm.dex.value!!.moves.first { it.k == "leech-seed" }.id
        val id = vm.newPlan(598)
        vm.updatePlan(id) {
            it.copy(ivs = List(6) { IvRange.ANY }.toMutableList().also { l -> l[2] = IvRange.PERFECT }, moves = listOf(seed))
        }
        screen { PlanScreen(vm, id, {}, {}, {}) }
        waitPlan(vm, id)
        scrollToItem(2)
        shot("185-plan-ferrothorn-que-buscar")
        // Con naturaleza y tres IV: escoger no compensa, y lo dice.
        val before = vm.planResult.value
        vm.updatePlan(id) {
            it.copy(natures = setOf(Nature.RELAXED), ivs = List(6) { IvRange.ANY }.toMutableList().also { l ->
                l[0] = IvRange.PERFECT
                l[2] = IvRange.PERFECT
                l[4] = IvRange.PERFECT
            })
        }
        val end = System.currentTimeMillis() + 180_000
        while (System.currentTimeMillis() < end && (vm.planResult.value === before || vm.planBusy.value)) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
        }
        waitPlan(vm, id)
        scrollToItem(2)
        shot("186-plan-ferrothorn-vale-cualquiera")
        // Mientras recalcula (0.21.6, suyo: "a veces sale primero un número de horas, pero sigue calculando, y luego
        // reactualiza"): lo de antes, en gris, y lo que lleva. Con lo que pedía él (tres stats "29-31": cinco planes),
        // que tarda lo bastante para verlo.
        vm.updatePlan(id) {
            it.copy(natures = setOf(Nature.RELAXED, Nature.SASSY), ivs = listOf(IvRange.PERFECT, IvRange(29, 31), IvRange(29, 31),
                IvRange.ANY, IvRange(29, 31), IvRange(0, 2)))
        }
        val busyBy = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < busyBy && !vm.planBusy.value) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        scrollToItem(2)
        shot("209-plan-recalculando")
        // Al salir, el cálculo se para (si no, seguiría gastando en las pruebas de después).
        vm.openPlan(null)
    }

    @Test
    @Config(qualifiers = TALL)
    fun planVolcarona() {
        // Suyo, 0.21.7: "la app me dice que no encuentra cómo conseguir los padres... ¿no puedo criar con el Volcarona
        // que te dan a nivel alto, y su larva en un huevo? ¿O con un Ditto?".
        val vm = vm()
        vm.setContext(GameContext(game = GameContext.WHITE).withPick(GameContext.STARTER, "tepig"))
        waitRoutes(vm, 637)
        val id = vm.newPlan(637)
        vm.updatePlan(id) {
            it.copy(natures = setOf(Nature.TIMID), ivs = List(6) { IvRange.ANY }.toMutableList().also { l ->
                l[3] = IvRange.PERFECT
                l[5] = IvRange.PERFECT
            })
        }
        screen { PlanScreen(vm, id, {}, {}, {}) }
        waitPlan(vm, id)
        scrollToItem(2)
        shot("210-plan-volcarona")
        scrollToItem(6)
        shot("211-plan-volcarona-otras")
        vm.openPlan(null)
    }

    @Test
    @Config(qualifiers = TALL)
    fun planFerrothornConTuFerroseed() {
        // Suyo, 0.19.3: "le tengo puesto que tengo un Ferroseed con Drenadoras, y me sigue diciendo que capture un
        // Sunkern". Hembra: el paso del padre dice por qué, arriba. Sin sexo: la pregunta, en el mismo paso.
        val vm = vm()
        vm.setContext(GameContext(game = GameContext.WHITE).withPick(GameContext.STARTER, "tepig"))
        waitRoutes(vm, 598)
        val seed = vm.dex.value!!.moves.first { it.k == "leech-seed" }.id
        val ferroseed = vm.addMine(597, 'F', null, null, null, listOf(seed), false)
        val id = vm.newPlan(598)
        vm.updatePlan(id) {
            it.copy(ivs = List(6) { IvRange.ANY }.toMutableList().also { l -> l[2] = IvRange.PERFECT }, moves = listOf(seed))
        }
        screen { PlanScreen(vm, id, {}, {}, {}) }
        waitPlan(vm, id)
        scrollToItem(3)
        shot("187-plan-ferrothorn-tu-ferroseed-hembra")
        val before = vm.planResult.value
        vm.updateBuild(ferroseed) { it.copy(gender = null) }
        val end = System.currentTimeMillis() + 180_000
        while (System.currentTimeMillis() < end && (vm.planResult.value === before || vm.planBusy.value)) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
        }
        waitPlan(vm, id)
        scrollToItem(4)
        shot("188-plan-ferrothorn-tu-ferroseed-sin-sexo")
    }

    @Test
    @Config(qualifiers = TALL)
    fun planSeismitoadConLoTuyo() {
        // Suyo, 0.18.1: "si le marco que tengo un Pokémon ya con el movimiento huevo, que no me haga pillar al otro";
        // "que no me diga de pillar un Tympole si ya le digo que tengo un Seismitoad".
        val vm = vm()
        waitRoutes(vm, 537)
        val d = vm.dex.value!!
        val mud = d.moves.first { it.k == "mud-bomb" }.id
        val swift = vm.mons.value.first { it.id == 535 }.abilities.first { it.name == "Nado Rápido" }.id
        // Un Seismitoad que sabe Bomba Fango (sin decir el sexo), un Litwick (sin decir la habilidad), dos
        // Palpitoad hembra con sus IV y un Stunfisk macho que aún no sabe Bomba Fango.
        vm.addMine(537, null, Nature.QUIET, swift, null, listOf(mud), false)
        vm.addMine(607, null, null, null, null, emptyList(), false)
        vm.addMine(536, 'F', Nature.CAREFUL, swift, listOf(10, 10, 10, 31, 10, 10), emptyList(), false)
        vm.addMine(536, 'F', Nature.QUIRKY, swift, listOf(30, 10, 10, 10, 10, 10), emptyList(), false)
        vm.addMine(618, 'M', null, null, null, emptyList(), false)
        vm.toggleBreedItem("white", "everstone")
        vm.toggleBreedItem("white", "power-lens")
        val id = vm.newPlan(537)
        vm.updatePlan(id) {
            it.copy(
                natures = setOf(Nature.QUIET),
                ability = swift,
                ivs = List(6) { IvRange.ANY }.toMutableList().also { l ->
                    l[0] = IvRange(30, 31)
                    l[2] = IvRange.PERFECT
                    l[3] = IvRange.PERFECT
                },
                moves = listOf(mud),
            )
        }
        screen { PlanScreen(vm, id, {}, {}, {}) }
        waitPlan(vm, id)
        scrollToItem(2)
        shot("161-plan-preguntas")
        // Es macho: el plan se rehace con él de padre.
        val before = vm.planResult.value
        // La de la tarjeta de preguntas (la de "Lo que quieres" va antes, si aún está).
        compose.onAllNodesWithText("Macho").onLast().performClick()
        val end = System.currentTimeMillis() + 180_000
        while (System.currentTimeMillis() < end && (vm.planResult.value === before || vm.planBusy.value)) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
        }
        check(vm.planResult.value?.second?.best?.steps?.none { it.kind == com.pokemetrics.app.model.StepKind.FATHER } == true) {
            "Con su Seismitoad macho que sabe Bomba Fango, no hace falta otro padre"
        }
        scrollToItem(2)
        shot("162-plan-con-su-seismitoad")
    }

    @Test
    @Config(qualifiers = TALL, fontScale = 1.3f)
    fun planConTusPadres() {
        val vm = vm()
        waitRoutes(vm, 559)
        val drain = vm.dex.value!!.moves.first { it.k == "drain-punch" }.id
        // Una Scraggy Firme y un Mienfoo que ya sabe Puño Drenaje, con sus IV; y la Piedra Eterna.
        vm.addMine(559, 'F', Nature.ADAMANT, null, listOf(31, 20, 5, 5, 5, 28), emptyList(), false)
        vm.addMine(619, 'M', Nature.HARDY, null, listOf(3, 31, 5, 5, 5, 10), listOf(drain), false)
        // Y un Litwick con Cuerpo Llama: sale con su ✓, como la Piedra Eterna.
        val flameBody = vm.mons.value.first { it.id == 607 }.abilities.first { it.name == "Cuerpo Llama" }.id
        vm.addMine(607, null, null, flameBody, null, emptyList(), false)
        vm.toggleBreedItem("white", "everstone")
        val id = scraggyPlan(vm, drainPunch = true)
        screen { PlanScreen(vm, id, {}, {}, {}) }
        waitPlan(vm, id)
        scrollToItem(2)
        shot("150-plan-con-tus-padres")
    }

    @Test
    @Config(qualifiers = TALL)
    fun criaNueva() {
        // Suyo, 0.18.2: "botón de cría nueva y que me diga si descartarla o no".
        val vm = vm()
        waitRoutes(vm, 537)
        val d = vm.dex.value!!
        val mud = d.moves.first { it.k == "mud-bomb" }.id
        val tympole = vm.mons.value.first { it.id == 535 }
        val swift = tympole.abilities.first { it.name == "Nado Rápido" }.id
        vm.addMine(536, 'F', Nature.QUIET, swift, listOf(10, 10, 10, 31, 10, 10), emptyList(), false)
        vm.addMine(535, 'M', Nature.HARDY, swift, listOf(30, 0, 31, 0, 0, 0), listOf(mud), false)
        vm.toggleBreedItem("white", "everstone")
        val id = vm.newPlan(537)
        vm.updatePlan(id) {
            it.copy(
                natures = setOf(Nature.QUIET),
                ability = swift,
                ivs = List(6) { IvRange.ANY }.toMutableList().also { l ->
                    l[0] = IvRange(30, 31)
                    l[2] = IvRange.PERFECT
                    l[3] = IvRange.PERFECT
                },
                moves = listOf(mud),
            )
        }
        val target = vm.plans.value.first { it.id == id }.target
        val child = androidx.compose.runtime.mutableStateOf(com.pokemetrics.app.model.NewChild('F', Nature.QUIET, swift, emptyMap()))
        val judge = androidx.compose.runtime.mutableStateOf<com.pokemetrics.app.model.ChildJudge?>(null)
        screen {
            val res = vm.planResult.collectAsStateWithLifecycle().value
            androidx.compose.runtime.LaunchedEffect(res) { if (judge.value == null) res?.second?.judge?.let { judge.value = it } }
            val j = judge.value
            if (j == null) {
                PlanScreen(vm, id, {}, {}, {})
            } else {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
                        NewChildForm(child.value, tympole, target, j.verdict(child.value), false, { child.value = it }, {})
                    }
                }
            }
        }
        waitPlan(vm, id)
        // El plan con todo puesto (el primero puede ser el de antes de poner lo que quieres) tarda en llegar.
        val end = System.currentTimeMillis() + 240_000
        while (judge.value == null && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.planResult.value?.second?.judge?.let { judge.value = it }
            Thread.sleep(50)
        }
        check(judge.value != null) { "El plan tendría que poder juzgar las crías" }
        // Sin saber sus IV: qué mirar y qué hacer en cada caso.
        shot("163-cria-nueva-depende")
        // Con PS y Df buenos (sin AtE): mejor que la madre.
        child.value = com.pokemetrics.app.model.NewChild('F', Nature.QUIET, swift, mapOf(0 to true, 2 to true, 3 to false))
        compose.waitForIdle()
        shot("164-cria-nueva-quedatela")
    }

    @Test
    @Config(qualifiers = TALL)
    fun criaNuevaFerroseed() {
        // Suyo, 0.20.0: "no sé qué es lo que espera la app... darme los stats a nivel 1 que me puedan descartar o no,
        // que deba subirlo de nivel para comprobar sus stats, o si mandarla al juez"; y "poder simplemente poner los
        // stats, naturaleza y sexo y la app ya me diga si debo investigar más". Su Ferrothorn Plácida con PS, Df y
        // DfE 31 y Drenadoras, con una Ferroseed Plácida con Df 31 de madre.
        val vm = vm()
        vm.setContext(GameContext(game = GameContext.WHITE).withPick(GameContext.STARTER, "tepig"))
        waitRoutes(vm, 598)
        val seed = vm.dex.value!!.moves.first { it.k == "leech-seed" }.id
        vm.addMine(597, 'F', Nature.RELAXED, null, listOf(10, 10, 31, 10, 10, 10), emptyList(), false)
        vm.toggleBreedItem("white", "everstone")
        val id = vm.newPlan(598)
        vm.updatePlan(id) {
            it.copy(
                natures = setOf(Nature.RELAXED),
                ivs = List(6) { IvRange.ANY }.toMutableList().also { l ->
                    l[0] = IvRange.PERFECT
                    l[2] = IvRange.PERFECT
                    l[4] = IvRange.PERFECT
                },
                moves = listOf(seed),
            )
        }
        val target = vm.plans.value.first { it.id == id }.target
        val ferroseed = vm.mons.value.first { it.id == 597 }
        val child = androidx.compose.runtime.mutableStateOf(com.pokemetrics.app.model.NewChild('F', Nature.RELAXED, null, emptyMap()))
        // El juez y lo que sirve, guardados al llegar el plan (al quitar la página, el plan abierto se cierra).
        val judge = androidx.compose.runtime.mutableStateOf<com.pokemetrics.app.model.ChildJudge?>(null)
        val useful = androidx.compose.runtime.mutableStateOf<List<com.pokemetrics.app.model.UsefulChild>>(emptyList())
        screen {
            val j = judge.value
            if (j == null) {
                PlanScreen(vm, id, {}, {}, {})
            } else {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
                        NewChildForm(child.value, ferroseed, target, j.verdict(child.value), false, { child.value = it }, {},
                            useful.value, hasJudge = true, candies = child.value.candies,
                            onCandies = { n -> child.value = child.value.copy(candies = n) })
                    }
                }
            }
        }
        // El plan con todo puesto (el primero puede ser el de antes de poner lo que quieres).
        val end = System.currentTimeMillis() + 240_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            val r = vm.planResult.value?.second
            if (r?.target == target && r.judge != null && !vm.planBusy.value) break
            Thread.sleep(50)
        }
        val plan = vm.planResult.value!!.second
        check(plan.best?.breed?.useful?.isNotEmpty() == true) { "El paso de la cría tendría que decir qué crías sirven" }
        // El paso de la cría: qué crías te sirven y qué mirar al nacer.
        val breed = plan.best!!.steps.indexOfFirst { it.kind == com.pokemetrics.app.model.StepKind.BREED }
        scrollToItem(3 + (if (plan.asks.isNotEmpty()) 1 else 0) + breed)
        shot("189-plan-que-crias-sirven")
        // Cría nueva: sexo y naturaleza, nada más; qué mirar y cómo saberlo.
        useful.value = plan.best!!.breed!!.useful
        judge.value = plan.judge
        compose.waitForIdle()
        shot("190-cria-nueva-que-mirar")
        // Sus stats a nivel 1 (PS 12, Df 7, DfE 6) y su característica: la DfE no vale; lo demás, a mirar.
        child.value = child.value.copy(seen = com.pokemetrics.app.model.ChildSeen(1, mapOf(0 to 12, 2 to 7, 4 to 6), com.pokemetrics.app.model.Characteristic(2, 1)))
        compose.waitForIdle()
        shot("191-cria-nueva-sus-stats")
        // Lo que dice el juez: nombra PS y Defensa, «inmejorable».
        child.value = child.value.copy(seen = com.pokemetrics.app.model.ChildSeen(1, mapOf(0 to 12, 2 to 7, 4 to 7),
            judge = com.pokemetrics.app.model.JudgeSaid(setOf(0, 2), 3)))
        compose.waitForIdle()
        shot("192-cria-nueva-el-juez")
        // Suyo: "que contemple cuántos caramelos raros tengo, para poder hacer soft reset". Con 10: la Df y los PS
        // se ven; la DfE, a nivel 34.
        child.value = com.pokemetrics.app.model.NewChild('F', Nature.RELAXED, null, emptyMap(), com.pokemetrics.app.model.ChildSeen(1, mapOf(0 to 12, 2 to 7)), candies = 10)
        compose.waitForIdle()
        shot("193-cria-nueva-con-tus-caramelos")
    }

    @Test
    @Config(qualifiers = TALL)
    fun recetaFerrothornVel0() {
        // Suyo, 0.21.0: "si le pongo un IV a 0 entre varios IV, que sea capaz de concluir que es el último IV que se
        // debe añadir... Quiero que esté todo contemplado, y sea más claro en cómo se hará". Ferrothorn para Espacio
        // Raro: Plácida, PS 31, Df 31 y Vel 0, con la Piedra Eterna, la Franja Recia y 40 Caramelos Raros.
        val vm = vm()
        vm.setContext(GameContext(game = GameContext.WHITE).withPick(GameContext.STARTER, "tepig"))
        waitRoutes(vm, 598)
        vm.toggleBreedItem("white", "everstone")
        vm.toggleBreedItem("white", "power-anklet")
        vm.setRareCandies("white", 40)
        val id = vm.newPlan(598)
        vm.updatePlan(id) {
            it.copy(
                natures = setOf(Nature.RELAXED),
                ivs = List(6) { IvRange.ANY }.toMutableList().also { l ->
                    l[0] = IvRange.PERFECT
                    l[2] = IvRange.PERFECT
                    l[5] = IvRange(0, 0)
                },
            )
        }
        val target = vm.plans.value.first { it.id == id }.target
        screen { PlanScreen(vm, id, {}, {}, {}) }
        val end = System.currentTimeMillis() + 240_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            val r = vm.planResult.value?.second
            if (r?.target == target && !vm.planBusy.value && r.best != null) break
            Thread.sleep(50)
        }
        val plan = vm.planResult.value!!.second
        check(plan.best?.breed?.recipe?.isNotEmpty() == true) { "La cría tendría que llevar su receta" }
        scrollToItem(3 + (if (plan.asks.isNotEmpty()) 1 else 0) + plan.best!!.steps.size)
        shot("194-receta-fase-a-fase")
        // La primera fase cerrada y la segunda abierta.
        compose.onAllNodesWithText("Qué crías sirven y cómo mirarlas").onFirst().performClick()
        compose.waitForIdle()
        shot("195-receta-otra-fase-abierta")
    }

    @Test
    @Config(qualifiers = TALL)
    fun criaConLosDeLaGuarderia() {
        // Suyo, 0.21.0: dos Ferroseed con DfE 31 en la guardería (el macho con Drenadoras), ninguno Plácido; una cría
        // con At 31 y DfE 31 "me dice que la tire". Con los de la guardería dichos, se queda en lugar de la madre.
        val vm = vm()
        vm.setContext(GameContext(game = GameContext.WHITE).withPick(GameContext.STARTER, "tepig"))
        waitRoutes(vm, 598)
        val seed = vm.dex.value!!.moves.first { it.k == "leech-seed" }.id
        val mom = vm.addMine(597, 'F', Nature.HARDY, null, listOf(10, 10, 10, 10, 31, 10), emptyList(), false)
        val dad = vm.addMine(597, 'M', Nature.HARDY, null, listOf(10, 10, 10, 10, 31, 10), listOf(seed), false)
        vm.toggleBreedItem("white", "everstone")
        val id = vm.newPlan(598)
        vm.updatePlan(id) {
            it.copy(
                natures = setOf(Nature.RELAXED),
                ivs = List(6) { IvRange.ANY }.toMutableList().also { l ->
                    l[1] = IvRange.PERFECT
                    l[4] = IvRange.PERFECT
                    l[5] = IvRange(0, 0)
                },
                moves = listOf(seed),
                daycare = listOf(mom, dad),
            )
        }
        val target = vm.plans.value.first { it.id == id }.target
        val ferroseed = vm.mons.value.first { it.id == 597 }
        val judge = androidx.compose.runtime.mutableStateOf<com.pokemetrics.app.model.ChildJudge?>(null)
        val useful = androidx.compose.runtime.mutableStateOf<List<com.pokemetrics.app.model.UsefulChild>>(emptyList())
        val child = com.pokemetrics.app.model.NewChild('F', Nature.HARDY, null, mapOf(1 to true, 4 to true))
        screen {
            val j = judge.value
            if (j == null) {
                PlanScreen(vm, id, {}, {}, {})
            } else {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
                        NewChildForm(child, ferroseed, target, j.verdict(child), false, {}, {}, useful.value, hasJudge = true)
                    }
                }
            }
        }
        val end = System.currentTimeMillis() + 240_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            val r = vm.planResult.value?.second
            if (r?.target == target && r.judge != null && !vm.planBusy.value) break
            Thread.sleep(50)
        }
        val plan = vm.planResult.value!!.second
        check(plan.judge != null) { "El plan tendría que poder juzgar las crías" }
        scrollToItem(1)
        shot("196-lo-que-tienes-guarderia")
        useful.value = plan.best!!.breed!!.useful
        judge.value = plan.judge
        compose.waitForIdle()
        shot("197-cria-con-los-de-la-guarderia")
    }

    @Test
    @Config(qualifiers = TALL)
    fun queCriasTeSirven() {
        // Suyo, 0.21.1: "¿por qué no me contempla un padre Grosero con DfE 31 y At 31? ¿O uno con PS y Df?... algo
        // más visual: se asume (el stat) porque la madre lleva el recio; con naturaleza favorable, las combinaciones
        // que sirven, y luego sin naturaleza". Su guardería: una Huraña con At y DfE 31 (con el Brazal Recio) y un
        // Grosero con DfE 31 y Drenadoras (con la Piedra Eterna); busca Plácida o Grosera, PS/At/Df/DfE 31 y Vel 0-4.
        val vm = vm()
        vm.setContext(GameContext(game = GameContext.WHITE).withPick(GameContext.STARTER, "tepig"))
        waitRoutes(vm, 598)
        val seed = vm.dex.value!!.moves.first { it.k == "leech-seed" }.id
        val mom = vm.addChild(597, 'F', Nature.LONELY, null, mapOf(0 to 12..30, 1 to 31..31, 2 to 0..17, 4 to 31..31, 5 to 0..30), emptyList(), null)
        val dad = vm.addChild(597, 'M', Nature.SASSY, null, mapOf(0 to 12..30, 1 to 0..30, 2 to 0..17, 4 to 31..31, 5 to 0..30), listOf(seed), null)
        vm.toggleBreedItem("white", "everstone")
        vm.toggleBreedItem("white", "power-bracer")
        val id = vm.newPlan(598)
        vm.updatePlan(id) {
            it.copy(
                natures = setOf(Nature.RELAXED, Nature.SASSY),
                ivs = List(6) { IvRange.ANY }.toMutableList().also { l ->
                    l[0] = IvRange.PERFECT
                    l[1] = IvRange.PERFECT
                    l[2] = IvRange.PERFECT
                    l[4] = IvRange.PERFECT
                    l[5] = IvRange(0, 4)
                },
                moves = listOf(seed),
                daycare = listOf(mom, dad),
            )
        }
        val target = vm.plans.value.first { it.id == id }.target
        val ferroseed = vm.mons.value.first { it.id == 597 }
        val judge = androidx.compose.runtime.mutableStateOf<com.pokemetrics.app.model.ChildJudge?>(null)
        val useful = androidx.compose.runtime.mutableStateOf<List<com.pokemetrics.app.model.UsefulChild>>(emptyList())
        val sure = androidx.compose.runtime.mutableStateOf<com.pokemetrics.app.model.SureIv?>(null)
        // El suyo: Grosero con At y DfE 31, sin PS, Df ni Vel; y otro del que solo sabe la DfE (el At, seguro).
        val child = androidx.compose.runtime.mutableStateOf(
            com.pokemetrics.app.model.NewChild('M', Nature.SASSY, null, mapOf(0 to false, 1 to true, 2 to false, 4 to true, 5 to false)),
        )
        screen {
            val j = judge.value
            if (j == null) {
                PlanScreen(vm, id, {}, {}, {})
            } else {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
                        NewChildForm(child.value, ferroseed, target, j.verdict(child.value), false, {}, {}, useful.value, hasJudge = true, sure = sure.value)
                    }
                }
            }
        }
        val end = System.currentTimeMillis() + 240_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            val r = vm.planResult.value?.second
            if (r?.target == target && r.judge != null && !vm.planBusy.value) break
            Thread.sleep(50)
        }
        val plan = vm.planResult.value!!.second
        check(plan.best?.breed?.usefulSure != null) { "Con el Brazal Recio en la madre, el At tendría que ser seguro" }
        val breedAt = plan.best!!.steps.indexOfFirst { it.kind == com.pokemetrics.app.model.StepKind.BREED }
        scrollToItem(3 + (if (plan.asks.isNotEmpty()) 1 else 0) + breedAt)
        compose.onAllNodesWithText("Qué crías te sirven").onFirst().performScrollTo()
        compose.waitForIdle()
        shot("198-que-crias-te-sirven")
        useful.value = plan.best!!.breed!!.useful
        sure.value = plan.best!!.breed!!.usefulSure
        judge.value = plan.judge
        compose.waitForIdle()
        shot("199-cria-grosero-at-dfe")
        child.value = com.pokemetrics.app.model.NewChild('M', Nature.SASSY, null, mapOf(4 to true))
        compose.waitForIdle()
        shot("200-cria-at-seguro")
    }

    @Test
    @Config(qualifiers = TALL)
    fun criaQueSoloReparte() {
        // Suyo, 0.21.1: "¿por qué me dice que es buena una hembra con DfE y Df? ¿No sería lo mismo que lo que tengo
        // ahora, pero intercambiando ataque por defensa?". Su guardería después: la Huraña con At y DfE (con la Banda
        // Recia) y un Grosero nuevo con At y Df (con la Piedra Eterna); tiene también el Brazal Recio.
        val vm = vm()
        vm.setContext(GameContext(game = GameContext.WHITE).withPick(GameContext.STARTER, "tepig"))
        waitRoutes(vm, 598)
        val seed = vm.dex.value!!.moves.first { it.k == "leech-seed" }.id
        val mom = vm.addChild(597, 'F', Nature.LONELY, null, mapOf(0 to 12..30, 1 to 31..31, 2 to 0..17, 4 to 31..31, 5 to 0..30), emptyList(), null)
        val dad = vm.addChild(597, 'M', Nature.SASSY, null, mapOf(0 to 12..30, 1 to 31..31, 2 to 31..31, 4 to 0..27, 5 to 0..30), listOf(seed), null)
        vm.toggleBreedItem("white", "everstone")
        vm.toggleBreedItem("white", "power-bracer")
        vm.toggleBreedItem("white", "power-band")
        val id = vm.newPlan(598)
        vm.updatePlan(id) {
            it.copy(
                natures = setOf(Nature.RELAXED, Nature.SASSY),
                ivs = List(6) { IvRange.ANY }.toMutableList().also { l ->
                    l[0] = IvRange.PERFECT
                    l[1] = IvRange.PERFECT
                    l[2] = IvRange.PERFECT
                    l[4] = IvRange.PERFECT
                    l[5] = IvRange(0, 4)
                },
                moves = listOf(seed),
                daycare = listOf(mom, dad),
            )
        }
        val target = vm.plans.value.first { it.id == id }.target
        val ferroseed = vm.mons.value.first { it.id == 597 }
        val judge = androidx.compose.runtime.mutableStateOf<com.pokemetrics.app.model.ChildJudge?>(null)
        val useful = androidx.compose.runtime.mutableStateOf<List<com.pokemetrics.app.model.UsefulChild>>(emptyList())
        val sure = androidx.compose.runtime.mutableStateOf<com.pokemetrics.app.model.SureIv?>(null)
        val child = com.pokemetrics.app.model.NewChild('F', Nature.HARDY, null, mapOf(0 to false, 1 to false, 2 to true, 4 to true, 5 to false))
        screen {
            val j = judge.value
            if (j == null) {
                PlanScreen(vm, id, {}, {}, {})
            } else {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
                        NewChildForm(child, ferroseed, target, j.verdict(child), false, {}, {}, useful.value, hasJudge = true, sure = sure.value)
                    }
                }
            }
        }
        val end = System.currentTimeMillis() + 240_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            val r = vm.planResult.value?.second
            if (r?.target == target && r.judge != null && !vm.planBusy.value) break
            Thread.sleep(50)
        }
        val plan = vm.planResult.value!!.second
        check(plan.judge != null) { "El plan tendría que poder juzgar las crías" }
        val breedAt = plan.best!!.steps.indexOfFirst { it.kind == com.pokemetrics.app.model.StepKind.BREED }
        scrollToItem(3 + (if (plan.asks.isNotEmpty()) 1 else 0) + breedAt)
        compose.onAllNodesWithText("Qué crías te sirven").onFirst().performScrollTo()
        compose.waitForIdle()
        shot("201-que-crias-te-sirven-2")
        useful.value = plan.best!!.breed!!.useful
        sure.value = plan.best!!.breed!!.usefulSure
        judge.value = plan.judge
        compose.waitForIdle()
        shot("202-cria-que-solo-reparte")
    }

    @Test
    @Config(qualifiers = TALL)
    fun elSunkernDeVelCero() {
        // Suyo, 0.21.4: "me sale que para mejorar el macho (el Sunkern) me pide unas barbaridades", "si le bajo los
        // requisitos de 31 de defensa especial a 30-31, me dice que tardo como 3 veces más" y "puedo ver los stats de un
        // Pokémon a nivel 50 usando el metro batalla". Su guardería: una Grosera con At, Df y DfE 31 y un Sunkern con
        // Vel 0 y Drenadoras; pide DfE 30-31.
        val vm = vm()
        vm.setContext(GameContext(game = GameContext.WHITE).withPick(GameContext.STARTER, "tepig"))
        waitRoutes(vm, 598)
        val seed = vm.dex.value!!.moves.first { it.k == "leech-seed" }.id
        val mom = vm.addChild(597, 'F', Nature.SASSY, null, mapOf(0 to 12..30, 1 to 31..31, 2 to 31..31, 4 to 31..31, 5 to 31..31), listOf(seed), null)
        val sunkern = vm.addChild(191, 'M', Nature.HARDY, null, mapOf(5 to 0..0), listOf(seed), null)
        listOf("everstone", "power-bracer", "power-band", "power-anklet").forEach { vm.toggleBreedItem("white", it) }
        val id = vm.newPlan(598)
        vm.updatePlan(id) {
            it.copy(
                natures = setOf(Nature.RELAXED, Nature.SASSY),
                ivs = List(6) { IvRange.ANY }.toMutableList().also { l ->
                    l[0] = IvRange.PERFECT
                    l[1] = IvRange.PERFECT
                    l[2] = IvRange.PERFECT
                    l[4] = IvRange(30, 31)
                    l[5] = IvRange(0, 0)
                },
                moves = listOf(seed),
                daycare = listOf(mom, sunkern),
            )
        }
        val target = vm.plans.value.first { it.id == id }.target
        val ferroseed = vm.mons.value.first { it.id == 597 }
        val judge = androidx.compose.runtime.mutableStateOf<com.pokemetrics.app.model.ChildJudge?>(null)
        val useful = androidx.compose.runtime.mutableStateOf<List<com.pokemetrics.app.model.UsefulChild>>(emptyList())
        val sure = androidx.compose.runtime.mutableStateOf<com.pokemetrics.app.model.SureIv?>(null)
        // Un macho Grosero con Df 31 (y la Vel 0 de la Franja Recia): en lugar del Sunkern.
        val child = androidx.compose.runtime.mutableStateOf(
            com.pokemetrics.app.model.NewChild('M', Nature.SASSY, null, mapOf(0 to false, 1 to false, 2 to true, 4 to false)),
        )
        screen {
            val j = judge.value
            if (j == null) {
                PlanScreen(vm, id, {}, {}, {})
            } else {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
                        NewChildForm(child.value, ferroseed, target, j.verdict(child.value), false, {}, {}, useful.value, hasJudge = true, sure = sure.value)
                    }
                }
            }
        }
        val end = System.currentTimeMillis() + 300_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            val r = vm.planResult.value?.second
            if (r?.target == target && r.judge != null && !vm.planBusy.value) break
            Thread.sleep(50)
        }
        val plan = vm.planResult.value!!.second
        val breedAt = plan.best!!.steps.indexOfFirst { it.kind == com.pokemetrics.app.model.StepKind.BREED }
        scrollToItem(3 + (if (plan.asks.isNotEmpty()) 1 else 0) + breedAt)
        compose.waitForIdle()
        shot("205-el-paso-de-la-cria")
        compose.onAllNodesWithText("Qué crías te sirven").onFirst().performScrollTo()
        compose.waitForIdle()
        shot("206-el-sunkern-se-cambia")
        useful.value = plan.best!!.breed!!.useful
        sure.value = plan.best!!.breed!!.usefulSure
        judge.value = plan.judge
        compose.waitForIdle()
        shot("207-macho-en-lugar-del-sunkern")
        // Una hembra de la que no se sabe nada: el juez para los 31, y la DfE (≥ 30) en el Metro Batalla, a nivel 50.
        child.value = com.pokemetrics.app.model.NewChild('F', Nature.SASSY, null, emptyMap())
        compose.waitForIdle()
        shot("208-mirarla-en-el-metro-batalla")
    }

    @Test
    @Config(qualifiers = TALL)
    fun apuntarUnoTuyo() {
        val vm = vm()
        val mons = vm.mons.value
        val litwick = mons.first { it.id == 607 }
        val drain = vm.dex.value!!.moves.first { it.k == "drain-punch" }
        screen {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.padding(24.dp)) {
                    // Desde "Ya lo tengo" del Litwick: con Cuerpo Llama ya puesto.
                    AddMineForm(
                        AddMine(607, null, litwick.abilities.first { it.name == "Cuerpo Llama" }.id, null, null, emptyList(), false),
                        mons, emptyList(),
                    ) {}
                    Spacer(Modifier.height(32.dp))
                    // "Apuntar uno que tengo": un Mienfoo macho que ya sabe Puño Drenaje.
                    AddMineForm(AddMine(619, 'M', null, null, listOf(null, 31, null, null, null, 28), listOf(drain.id), false), mons, listOf(drain.id to drain.n)) {}
                }
            }
        }
        shot("153-apuntar-uno-tuyo")
    }

    @Test
    @Config(qualifiers = DARK)
    fun partidaCriar() {
        val vm = vm()
        scraggyPlan(vm, drainPunch = true)
        val r = vm.newPlan(579)
        vm.updatePlan(r) { it.copy(natures = setOf(Nature.QUIET), ivs = List(5) { IvRange.PERFECT } + IvRange.ZERO) }
        vm.setGameTab(GameTab.PLANS)
        screen { GameScreen(vm, {}, {}, {}) }
        shot("151-partida-criar")
    }

    @Test
    @Config(qualifiers = TALL)
    fun buildMioParaCriar() {
        val vm = vm()
        val id = myScraggy(vm)
        vm.updateBuild(id) { it.copy(gender = 'F', ivsKnown = true, ivs = listOf(31, 31, 12, 4, 20, 27)) }
        waitRoutes(vm, 559)
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        shot("152-mio-para-criar")
    }

    @Test
    @Config(qualifiers = TALL)
    fun buildMioConObjetivo() {
        val vm = vm()
        val id = myScraggy(vm)
        // A 5 de su objetivo de Ataque: el Sandile de ahora lo deja justo (y ya todos le sobran).
        vm.updateBuild(id) { it.copy(evs = listOf(8, 247, 0, 0, 0, 20), evLog = emptyList()) }
        vm.setEvGoal(id, listOf(252, 252, 4, 0, 0, 0))
        vm.trainBattle(id, vm.mons.value.first { it.name == "Sandile" })
        waitRoutes(vm, 559)
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        shot("138-mio-objetivo-evs")
    }

    @Test
    fun objetivoDeEvs() {
        val vm = vm()
        val id = myScraggy(vm)
        build(vm, 560, listOf("high-jump-kick", "crunch", "drain-punch", "bulk-up"), "leftovers", "Autoestima") {
            it.copy(nature = Nature.ADAMANT, evs = listOf(252, 252, 4, 0, 0, 0))
        }
        val me = vm.builds.value.first { it.id == id }
        val sources = EvTraining.goalSources(me, vm.builds.value, vm.mons.value)
        check(sources.isNotEmpty()) { "El build de Scrafty tendría que servir de objetivo" }
        screen {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.padding(24.dp)) {
                    EvGoalForm(listOf(252, 252, 4, 0, 0, 0), {}, sources) { o -> vm.mons.value.first { it.id == o.mon }.displayName }
                }
            }
        }
        shot("139-objetivo-de-evs")
    }

    @Test
    @Config(qualifiers = DARK, fontScale = 1.3f)
    fun partidaZonasPerlaLetraGrande() {
        val vm = vm()
        pearl(vm)
        vm.setBadges("pearl", 5)
        vm.updateZoneQuery { ZoneQuery(evs = Pick(setOf(5))) }
        vm.setGameTab(GameTab.ZONES)
        waitZones(vm)
        screen { GameScreen(vm, {}, {}, {}) }
        shot("137-zonas-perla-velocidad-letra-grande")
    }

    // ---- Tus fórmulas (0.19.0)

    /** Tres fórmulas guardadas, como las haría él; devuelve la de At + Vel. */
    private fun withFormulas(vm: DexViewModel): Int {
        val sweeper = vm.saveFormula(null, "At+Vel", "At + Vel")
        vm.saveFormula(null, "Muro", "PS + Df + DfE")
        vm.saveFormula(null, "≥100", FormulaExample.HUNDREDS.text)
        waitBook(vm, 3)
        return sweeper
    }

    /** Espera a que las fórmulas estén medidas con los Pokémon de aquí. */
    private fun waitBook(vm: DexViewModel, count: Int) {
        val end = System.currentTimeMillis() + 20_000
        while (vm.formulaBook.value.formulas.size < count && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
        }
    }

    @Test
    fun listaPorFormula() {
        val vm = vm()
        val id = withFormulas(vm)
        vm.updateLayout { it.toggle(FormulaRef(id)) }
        vm.updateQuery { it.sortedBy(SortKey.ByFormula(id), true).copy(formulaRanges = mapOf(id to ValueRange(min = 250.0))) }
        screen { ListScreen(vm, {}, {}, {}, {}) }
        shot("173-lista-ordenada-por-formula")
    }

    @Test
    @Config(qualifiers = TALL)
    fun formulaEditor() {
        val vm = vm()
        val id = withFormulas(vm)
        vm.updateQuery { it.copy(formulaRanges = mapOf(id to ValueRange(min = 200.0))) }
        screen { FormulaScreen(vm, id, {}, {}) }
        shot("174-formula-editor")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun formulaNuevaConFallo() {
        val vm = vm()
        screen { FormulaScreen(vm, null, {}, {}) }
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("máx(At, AtE) + Velo")
        compose.onNodeWithText("Qué es cada cosa").performClick()
        shot("175-formula-nueva-con-fallo")
    }

    @Test
    @Config(qualifiers = TALL)
    fun filtrosConFormula() {
        val vm = vm()
        val id = withFormulas(vm)
        vm.updateQuery { it.copy(formulaRanges = mapOf(id to ValueRange(min = 250.0))) }
        screen { FiltersScreen(vm) {} }
        compose.onNodeWithText("Stats base").performClick()
        compose.onNodeWithText("At+Vel").performClick()
        shot("176-filtros-formula")
    }

    @Test
    @Config(qualifiers = DARK)
    fun tusFormulas() {
        val vm = vm()
        val id = withFormulas(vm)
        vm.updateLayout { it.toggle(FormulaRef(id)) }
        vm.updateQuery { it.sortedBy(SortKey.ByFormula(id), true).copy(formulaRanges = mapOf(id to ValueRange(min = 250.0))) }
        screen { FormulasScreen(vm, {}, {}) }
        shot("177-tus-formulas")
    }

    @Test
    @Config(qualifiers = TALL)
    fun columnasConFormulas() {
        val vm = vm()
        val id = withFormulas(vm)
        vm.updateLayout { it.toggle(FormulaRef(id)) }
        screen { ColumnsScreen(vm) {} }
        shot("178-columnas-con-formulas")
    }

    @Test
    @Config(qualifiers = TALL)
    fun fichaConFormulas() {
        val vm = vm()
        withFormulas(vm)
        screen { DetailScreen(vm, 445, {}, {}) }
        shot("180-ficha-garchomp-con-formulas")
    }

    @Test
    @Config(qualifiers = DARK, fontScale = 1.3f)
    fun listaFormulaDecimalesLetraGrande() {
        val vm = vm()
        val ratio = vm.saveFormula(null, "At/AtE", "At / AtE")
        waitBook(vm, 1)
        vm.updateLayout { it.copy(columns = listOf(ListColumn.TYPES, ListColumn.ATTACK, ListColumn.SP_ATTACK, FormulaRef(ratio))) }
        vm.updateQuery { it.sortedBy(SortKey.ByFormula(ratio), true) }
        screen { ListScreen(vm, {}, {}, {}, {}) }
        shot("179-lista-formula-decimales-letra-grande")
    }

    @Test
    @Config(qualifiers = TALL)
    fun filtrosHabilidadOculta() {
        val vm = vm()
        val roughSkin = vm.dex.value!!.abilitiesIn(5).first { it.n == "Piel Tosca" }.id
        vm.updateQuery { it.copy(abilities = Pick(setOf(roughSkin)), abilityWay = AbilityWay.HIDDEN) }
        screen { FiltersScreen(vm) {} }
        compose.onNodeWithText("Habilidades").performClick()
        shot("181-filtros-habilidad-oculta")
    }

    // ---- La cobertura contra tus rivales (0.19.1)

    /** Su Seismitoad especial (Mansa) con un ataque físico, contra unos rivales. */
    private fun seismitoad(vm: DexViewModel): Long {
        waitRoutes(vm, 537)
        return build(vm, 537, listOf("surf", "mud-bomb", "sludge-wave", "earthquake"), null, "Nado Rápido") {
            it.copy(nature = Nature.QUIET, evs = listOf(252, 0, 0, 252, 4, 0), foes = listOf(598, 248, 350, 523, 534))
        }
    }

    @Test
    @Config(qualifiers = TALL)
    fun buildCoberturaRivales() {
        val vm = vm()
        val id = seismitoad(vm)
        vm.setBuildStatFactor(true)
        vm.setBuildScope(BuildScope.FOES)
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        scrollToItem(BUILD_COVERAGE)
        shot("182-build-cobertura-rivales")
    }

    @Test
    @Config(qualifiers = DARK_TALL)
    fun buildCoberturaRivalesArena() {
        val vm = vm()
        val id = seismitoad(vm)
        vm.updateBuild(id) { it.copy(weather = "sand") }
        vm.setBuildScope(BuildScope.FOES)
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        scrollToItem(BUILD_COVERAGE)
        compose.onNodeWithText("Más daño").performClick()
        shot("183-build-cobertura-rivales-arena")
    }

    @Test
    @Config(qualifiers = TALL)
    fun buildCoberturaSinRivales() {
        val vm = vm()
        waitRoutes(vm, 537)
        val id = build(vm, 537, listOf("surf", "mud-bomb"), null, "Nado Rápido")
        vm.setBuildScope(BuildScope.FOES)
        screen { BuildScreen(vm, id, {}, {}, {}, {}, {}, {}) }
        scrollToItem(BUILD_COVERAGE)
        shot("184-build-cobertura-sin-rivales")
    }

    private companion object {
        // El orden de Android: tamaño, modo noche, densidad.
        const val DARK = "w411dp-h891dp-night-xxhdpi"
        const val TALL = "w411dp-h2400dp-xxhdpi"
        const val DARK_TALL = "w411dp-h2400dp-night-xxhdpi"
    }
}
