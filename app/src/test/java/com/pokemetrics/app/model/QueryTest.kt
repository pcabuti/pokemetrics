package com.pokemetrics.app.model

import com.pokemetrics.app.model.TestDex.named
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueryTest {
    private val white = TestDex.white()
    private val gen5 = TestDex.gen(5)

    @Test
    fun defaultShowsEverySpeciesWithoutForms() {
        assertEquals(649, Query().apply(white).size)
        assertTrue(Query(showForms = true).apply(white).size > 649)
    }

    @Test
    fun hidingByAvailability() {
        val q = Query(hidePost = true, hideTrade = true, hideMissing = true)
        val list = q.apply(white)
        assertTrue(list.isNotEmpty())
        assertTrue(list.all { it.availability!!.phase == Phase.PRE })
        assertEquals(156, Query(onlyRegional = true).apply(white).size) // Victini (0) y los 155 de Teselia
    }

    @Test
    fun progressLimitsToWhatIsReachable() {
        val start = Query(progress = 0).apply(white).map { it.name }
        assertTrue("Patrat" in start)
        assertTrue("Musharna" in start) // hierba que se mueve del Solar de los Sueños
        assertFalse("Pidove" in start) // Ruta 3: después de la 1.ª medalla
        assertTrue("Pidove" in Query(progress = 1).apply(white).map { it.name })
        val finished = Query(progress = Progress.FINISHED).apply(white)
        assertTrue(finished.all { it.availability!!.obtainable })
    }

    @Test
    fun typeFilters() {
        val both = Query(types = setOf("grass", "poison"), typesAll = true).apply(gen5).map { it.name }
        assertTrue("Bulbasaur" in both)
        assertFalse("Chikorita" in both)
        val mono = Query(typeCount = 1, types = setOf("fire")).apply(gen5)
        assertTrue(mono.all { it.types.size == 1 && it.types[0].key == "fire" })
        val notWater = Query(typesNot = setOf("water")).apply(gen5)
        assertTrue(notWater.none { m -> m.types.any { it.key == "water" } })
    }

    @Test
    fun sortingByMetrics() {
        val heaviest = Query(sort = Metric.WEIGHT, descending = true).apply(gen5).first()
        assertEquals("Groudon", heaviest.name)
        val fastest = Query(sort = Metric.SPEED, descending = true).apply(gen5).first()
        assertEquals(160, fastest.speed)
        val byName = Query(sort = Metric.NAME).apply(gen5)
        assertEquals("Abomasnow", byName.first().name)
        // Los que no tienen valor (aquí, nivel de evolución) van al final en los dos sentidos.
        val byLevel = Query(sort = Metric.EVOLUTION_LEVEL, descending = true).apply(gen5)
        assertTrue(Metric.EVOLUTION_LEVEL.value(byLevel.first()) != null)
        assertTrue(Metric.EVOLUTION_LEVEL.value(byLevel.last()) == null)
    }

    @Test
    fun evolutionFilters() {
        val alone = Query(evoState = EvoState.ALONE).apply(gen5).map { it.name }
        assertTrue("Tauros" in alone)
        assertFalse("Bulbasaur" in alone)
        val byTrade = Query(reachedBy = setOf(EvoCat.TRADE)).apply(gen5).map { it.name }
        assertTrue("Gengar" in byTrade && "Escavalier" in byTrade)
        val notByLevel = Query(evolvesBy = setOf(EvoCat.ITEM)).apply(gen5).map { it.name }
        assertTrue("Eevee" in notByLevel && "Pikachu" in notByLevel)
    }

    @Test
    fun rangesAndDefense() {
        val strong = Query(ranges = mapOf(Metric.TOTAL to Bounds(600, 800))).apply(gen5)
        assertTrue(strong.all { it.total >= 600 })
        val x4 = Query(hasX4 = true).apply(gen5)
        assertTrue(x4.all { it.weak4.isNotEmpty() })
        val immuneGround = Query(immuneTo = setOf("ground")).apply(gen5)
        assertTrue(immuneGround.all { m -> m.immune.any { it.key == "ground" } })
    }

    @Test
    fun search() {
        assertEquals(listOf("Mr. Mime"), Query(search = "mr mime").apply(gen5).map { it.name })
        assertEquals(listOf("Pikachu"), Query(search = "25").apply(gen5).map { it.name })
        assertEquals(2, Query(search = "nidoran").apply(gen5).size)
        assertEquals("Snivy", Query(search = "1").apply(white).map { it.name }.last()) // y Bulbasaur, el nacional
    }

    @Test
    fun activeFiltersCanBeRemovedOneByOne() {
        val q = Query(hidePost = true, types = setOf("fire"), ranges = mapOf(Metric.WEIGHT to Bounds(100, 500)))
        val chips = q.activeFilters(TestDex.dex, 5, hasGame = true)
        assertEquals(3, chips.size)
        assertEquals("Peso 10,0–50,0 kg", chips.last().label)
        var cleared = q
        for (c in chips) cleared = c.remove(cleared)
        assertEquals(Query(), cleared)
    }
}

class StateCodecTest {
    @Test
    fun queryAndContextSurviveSaving() {
        val q = Query(
            sort = Metric.WEIGHT, descending = true, hidePost = true, progress = 3,
            types = setOf("fire", "water"), typesAll = true, typeCount = 2, gens = setOf(1, 5),
            evoState = EvoState.CAN_EVOLVE, evolvesBy = setOf(EvoCat.TRADE),
            ranges = mapOf(Metric.TOTAL to Bounds(300, 500), Metric.WEIGHT to Bounds(10, 2000)),
            style = AttackStyle.SPECIAL, weakTo = setOf("rock"), abilities = setOf(65, 34),
            genders = setOf(GenderKind.GENDERLESS), categories = setOf(Category.BABY), evStats = setOf(5),
        )
        assertEquals(q, StateCodec.decodeQuery(StateCodec.encode(q)))
        val ctx = GameContext(game = null, gen = 3)
        assertEquals(ctx, StateCodec.decodeContext(StateCodec.encode(ctx)))
        val white = GameContext(starter = "tepig", fossil = "archen")
        assertEquals(white, StateCodec.decodeContext(StateCodec.encode(white)))
    }

    @Test
    fun brokenOrOldStateFallsBackToDefaults() {
        assertEquals(Query(), StateCodec.decodeQuery("no es json"))
        assertEquals(Query(), StateCodec.decodeQuery(null))
        assertEquals(Query(sort = Metric.HP), StateCodec.decodeQuery("""{"sort":"HP","ranges":{"NOPE":[1,2]},"genders":["X"]}"""))
        assertEquals(GameContext(), StateCodec.decodeContext("{}"))
    }
}

class FilterGroupTest {
    private val dex = TestDex.dex

    /** Una consulta con todos los filtros puestos. */
    private val full = Query(
        search = "a", sort = Metric.SPEED, descending = true, showForms = true,
        hidePost = true, hideTrade = true, hideMissing = true, onlyRegional = true, progress = 4,
        types = setOf("fire"), typesNot = setOf("water"), typeCount = 2, gens = setOf(5), stages = setOf(1),
        evoState = EvoState.FINAL, evolvesBy = setOf(EvoCat.ITEM), reachedBy = setOf(EvoCat.LEVEL),
        ranges = mapOf(
            Metric.TOTAL to Bounds(300, 500), Metric.SPEED to Bounds(50, 90), Metric.WEAKNESSES to Bounds(1, 3),
            Metric.WEIGHT to Bounds(10, 900), Metric.CAPTURE_RATE to Bounds(3, 45),
        ),
        style = AttackStyle.MIXED, weakTo = setOf("rock"), resists = setOf("grass"), immuneTo = setOf("ground"),
        hasX4 = true, abilities = setOf(65), eggGroups = setOf("monster"), genders = setOf(GenderKind.BOTH),
        categories = setOf(Category.LEGENDARY), evStats = setOf(5), growth = setOf("slow"), colors = setOf("red"),
    )

    @Test
    fun everyChipBelongsToTheGroupThatClearsIt() {
        val chips = full.activeFilters(dex, 5, true)
        for (g in FilterGroup.entries) {
            val mine = chips.filter { it.group == g }.map { it.label }
            val after = g.clear(full).activeFilters(dex, 5, true).map { it.label }
            // Quitar una sección quita justo sus fichas: ni una más ni una menos.
            assertTrue("${g.name}: quedan $mine", mine.none { it in after })
            assertEquals(g.name, chips.map { it.label } - mine.toSet(), after)
        }
        assertEquals(3, chips.count { it.group == FilterGroup.STATS }) // Total, Velocidad y el estilo
        assertEquals(5, chips.count { it.group == FilterGroup.GAME })
        assertTrue(full.activeFilters(dex, 5, false).none { it.group == FilterGroup.GAME }) // sin juego, nada de juego
    }

    @Test
    fun clearingEveryGroupLeavesSearchAndSort() {
        val cleared = FilterGroup.entries.fold(full) { q, g -> g.clear(q) }
        assertEquals(full.cleared(), cleared)
        // Quitar una sección no toca las otras.
        assertEquals(setOf(Metric.WEAKNESSES, Metric.WEIGHT, Metric.CAPTURE_RATE), FilterGroup.STATS.clear(full).ranges.keys)
    }
}

