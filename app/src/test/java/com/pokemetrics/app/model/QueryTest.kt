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
        val q = Query(phases = Pick(no = setOf(Phase.POST, Phase.TRADE, Phase.NONE)))
        val list = q.apply(white)
        assertTrue(list.isNotEmpty())
        assertTrue(list.all { it.availability!!.phase == Phase.PRE })
        assertEquals(list, Query(phases = Pick.of(Phase.PRE)).apply(white))
        // Solo los de después de la historia.
        val post = Query(phases = Pick.of(Phase.POST)).apply(white)
        assertTrue(post.isNotEmpty() && post.all { it.availability!!.phase == Phase.POST })
        assertEquals(156, Query(regional = true).apply(white).size) // Victini (0) y los 155 de Teselia
        assertEquals(649 - 156, Query(regional = false).apply(white).size)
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
        val both = Query(types = Pick(setOf("grass", "poison")), typesAll = true).apply(gen5).map { it.name }
        assertTrue("Bulbasaur" in both)
        assertFalse("Chikorita" in both)
        val mono = Query(typeCount = 1, types = Pick.of("fire")).apply(gen5)
        assertTrue(mono.all { it.types.size == 1 && it.types[0].key == "fire" })
        val notWater = Query(types = Pick(no = setOf("water"))).apply(gen5)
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
        val alone = Query(evoStates = Pick.of(EvoState.ALONE)).apply(gen5).map { it.name }
        assertTrue("Tauros" in alone)
        assertFalse("Bulbasaur" in alone)
        val byTrade = Query(reachedBy = Pick.of(EvoCat.TRADE)).apply(gen5).map { it.name }
        assertTrue("Gengar" in byTrade && "Escavalier" in byTrade)
        val byItem = Query(evolvesBy = Pick.of(EvoCat.ITEM)).apply(gen5).map { it.name }
        assertTrue("Eevee" in byItem && "Pikachu" in byItem)
        // Sin: los que no se consiguen evolucionando por intercambio.
        val noTrade = Query(reachedBy = Pick(no = setOf(EvoCat.TRADE))).apply(gen5).map { it.name }
        assertTrue("Gengar" !in noTrade && "Haunter" in noTrade && "Bulbasaur" in noTrade)
        // Totalmente evolucionados, pero con familia.
        val finalWithFamily = Query(evoStates = Pick(setOf(EvoState.FINAL), setOf(EvoState.ALONE))).apply(gen5).map { it.name }
        assertTrue("Venusaur" in finalWithFamily && "Tauros" !in finalWithFamily && "Ivysaur" !in finalWithFamily)
    }

    @Test
    fun rangesAndDefense() {
        val strong = Query(ranges = mapOf(Metric.TOTAL to Bounds(600, 800))).apply(gen5)
        assertTrue(strong.all { it.total >= 600 })
        val x4 = Query(x4 = true).apply(gen5)
        assertTrue(x4.all { it.weak4.isNotEmpty() })
        val noX4 = Query(x4 = false).apply(gen5)
        assertEquals(649, x4.size + noX4.size)
        val immuneGround = Query(immuneTo = Pick.of("ground")).apply(gen5)
        assertTrue(immuneGround.all { m -> m.immune.any { it.key == "ground" } })
        val notWeakToGround = Query(weakTo = Pick(no = setOf("ground"))).apply(gen5).map { it.name }
        assertTrue("Gyarados" in notWeakToGround && "Pikachu" !in notWeakToGround)
        val noLegends = Query(categories = Pick(no = setOf(Category.LEGENDARY, Category.MYTHICAL))).apply(gen5).map { it.name }
        assertTrue("Mewtwo" !in noLegends && "Mew" !in noLegends && "Pikachu" in noLegends)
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
        val q = Query(
            phases = Pick(no = setOf(Phase.POST)),
            types = Pick(setOf("fire"), setOf("water", "normal")),
            ranges = mapOf(Metric.WEIGHT to Bounds(100, 500)),
        )
        val chips = q.activeFilters(TestDex.dex, 5, hasGame = true)
        assertEquals(
            listOf("Sin los de después de la historia", "Tipo Fuego", "Sin tipo Normal ni Agua", "Peso 10,0–50,0 kg"),
            chips.map { it.label },
        )
        var cleared = q
        for (c in chips) cleared = c.remove(cleared)
        assertEquals(Query(), cleared)
    }
}

class StateCodecTest {
    @Test
    fun queryAndContextSurviveSaving() {
        val q = Query(
            sort = Metric.WEIGHT, descending = true, phases = Pick(setOf(Phase.PRE), setOf(Phase.POST)), progress = 3,
            regional = false, types = Pick(setOf("fire", "water"), setOf("ice")), typesAll = true, typeCount = 2,
            gens = Pick(setOf(1, 5), setOf(3)), stages = Pick(no = setOf(3)),
            evoStates = Pick(setOf(EvoState.CAN_EVOLVE)), evolvesBy = Pick(no = setOf(EvoCat.TRADE)),
            ranges = mapOf(Metric.TOTAL to Bounds(300, 500), Metric.WEIGHT to Bounds(10, 2000)),
            styles = Pick.of(AttackStyle.SPECIAL), weakTo = Pick(setOf("rock"), setOf("ground")), x4 = false,
            abilities = Pick(setOf(65, 34), setOf(26)), moves = Pick(setOf(57), setOf(89)),
            genders = Pick.of(GenderKind.GENDERLESS), categories = Pick(no = setOf(Category.BABY)), evStats = Pick.of(5),
        )
        assertEquals(q, StateCodec.decodeQuery(StateCodec.encode(q)))
        val ctx = GameContext(game = null, gen = 3)
        assertEquals(ctx, StateCodec.decodeContext(StateCodec.encode(ctx)))
        val white = TestDex.game(GameContext.WHITE, "tepig", "archen")
        assertEquals(white, StateCodec.decodeContext(StateCodec.encode(white)))
        // Cada juego recuerda lo suyo.
        val both = white.copy(game = GameContext.PEARL).withPick(GameContext.STARTER, "piplup")
        assertEquals("piplup", both.starter)
        assertEquals("tepig", both.copy(game = GameContext.WHITE).starter)
        assertEquals(both, StateCodec.decodeContext(StateCodec.encode(both)))
        // Lo guardado antes de la 0.14.0 (inicial y fósil sueltos) era de Blanco.
        assertEquals(white, StateCodec.decodeContext("""{"game":"white","gen":5,"starter":"tepig","fossil":"archen"}"""))
    }

    @Test
    fun brokenOrOldStateFallsBackToDefaults() {
        assertEquals(Query(), StateCodec.decodeQuery("no es json"))
        assertEquals(Query(), StateCodec.decodeQuery(null))
        assertEquals(Query(sort = Metric.HP), StateCodec.decodeQuery("""{"sort":"HP","ranges":{"NOPE":[1,2]},"genders":["X"]}"""))
        assertEquals(GameContext(), StateCodec.decodeContext("{}"))
    }

    @Test
    fun filtersSavedBeforeWithAndWithoutAreKept() {
        // Lo guardado por la 0.6.0: interruptores y opciones sueltas.
        val old = StateCodec.decodeQuery(
            """{"hidePost":true,"hideMissing":true,"onlyRegional":true,"types":["fire"],"typesNot":["water"],""" +
                """"evoState":"FINAL","style":"MIXED","hasX4":true,"abilities":[65],"moves":[57]}""",
        )
        assertEquals(Pick(no = setOf(Phase.POST, Phase.NONE)), old.phases)
        assertEquals(true, old.regional)
        assertEquals(Pick(setOf("fire"), setOf("water")), old.types)
        assertEquals(Pick.of(EvoState.FINAL), old.evoStates)
        assertEquals(Pick.of(AttackStyle.MIXED), old.styles)
        assertEquals(true, old.x4)
        assertEquals(Pick.of(65), old.abilities)
        assertEquals(Pick.of(57), old.moves)
    }
}

class FilterGroupTest {
    private val dex = TestDex.dex

    /** Una consulta con todos los filtros puestos. */
    private val full = Query(
        search = "a", sort = Metric.SPEED, descending = true, showForms = true,
        phases = Pick(setOf(Phase.PRE), setOf(Phase.POST, Phase.TRADE)), regional = true, progress = 4,
        types = Pick(setOf("fire"), setOf("water")), typeCount = 2, gens = Pick(setOf(5), setOf(1)), stages = Pick.of(1),
        evoStates = Pick.of(EvoState.FINAL), evolvesBy = Pick.of(EvoCat.ITEM), reachedBy = Pick(setOf(EvoCat.LEVEL), setOf(EvoCat.TRADE)),
        ranges = mapOf(
            Metric.TOTAL to Bounds(300, 500), Metric.SPEED to Bounds(50, 90), Metric.WEAKNESSES to Bounds(1, 3),
            Metric.WEIGHT to Bounds(10, 900), Metric.CAPTURE_RATE to Bounds(3, 45),
        ),
        styles = Pick.of(AttackStyle.MIXED), weakTo = Pick(setOf("rock"), setOf("ice")), resists = Pick.of("grass"),
        immuneTo = Pick.of("ground"), x4 = true, abilities = Pick(setOf(65), setOf(26)), moves = Pick(setOf(57), setOf(89)),
        eggGroups = Pick.of("monster"), genders = Pick.of(GenderKind.BOTH),
        categories = Pick(no = setOf(Category.LEGENDARY)), evStats = Pick.of(5), growth = Pick.of("slow"), colors = Pick.of("red"),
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
        assertEquals(4, chips.count { it.group == FilterGroup.GAME }) // medallas, solo..., sin..., regional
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


/** "Se consigue en el juego" (0.8.0, los filtros en positivo). */
class ObtainableTest {
    @Test
    fun cycle() {
        var p = Pick<Phase>()
        assertEquals(Mark.OFF, p.obtainable())
        p = p.cycleObtainable()
        assertEquals(Mark.ON, p.obtainable())
        assertEquals(Pick(no = setOf(Phase.NONE)), p)
        p = p.cyclePhase(Phase.PRE)
        assertEquals(Pick(setOf(Phase.PRE), setOf(Phase.NONE)), p)
        // Tachado: solo los que no se consiguen; lo de "Cuándo" ya no cuenta.
        p = p.cycleObtainable()
        assertEquals(Mark.OUT, p.obtainable())
        assertEquals(Pick(setOf(Phase.NONE)), p)
        // Tocar una fase de "Cuándo" quita lo de que no se consiga.
        assertEquals(Pick(setOf(Phase.POST)), p.cyclePhase(Phase.POST))
        assertEquals(Pick<Phase>(), p.cycleObtainable())
        // Lo guardado antes: "no se consiguen" pedido junto con otras.
        assertEquals(Pick(setOf(Phase.PRE)), Pick(setOf(Phase.PRE, Phase.NONE)).normalized())
    }

    @Test
    fun aCopyOfTheListTravelsInItsRoute() {
        // 0.18.4: la copia de la lista que se abre desde la cobertura del build lleva su Query en la ruta.
        val q = Query(
            sort = Metric.SPEED,
            descending = true,
            types = Pick(setOf("ground", "water")),
            typesAll = true,
            typeCount = 2,
            phases = Pick(no = setOf(Phase.NONE)),
            progress = 5,
            regional = true,
        )
        val route = StateCodec.encodeRoute(q)
        assertTrue(route.all { it.isLetterOrDigit() || it == '-' || it == '_' })
        assertEquals(q, StateCodec.decodeRoute(route))
        assertEquals(Query(), StateCodec.decodeRoute("basura!!"))
        // Solo lo del juego; Tierra/Agua que se consiguen en Blanco con 5 medallas, todos de Teselia.
        val game = q.gameOnly()
        assertEquals(Query(phases = q.phases, progress = 5, regional = true), game)
        assertTrue(game.gameActive)
        assertFalse(Query().gameActive)
        val list = q.apply(TestDex.white())
        assertTrue(list.isNotEmpty())
        assertTrue(list.all { m -> m.types.map { it.key }.toSet() == setOf("ground", "water") && m.regional != null })
        assertTrue(list.any { it.name == "Palpitoad" })
    }
}
