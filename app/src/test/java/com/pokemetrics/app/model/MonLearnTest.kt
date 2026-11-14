package com.pokemetrics.app.model

import com.pokemetrics.app.model.TestDex.named
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cómo tiene un Pokémon concreto cada movimiento en Pokémon Blanco (0.10.0). */
class MonLearnTest {
    private val dex = TestDex.dex
    private val ls = TestDex.learnsets

    private class World(val mons: List<Mon>, val game: GameMoves) {
        val species = mons.filter { !it.isForm }.associateBy { it.number }
    }

    private fun world(starter: String? = null): World {
        val mons = TestDex.white(starter = starter)
        return World(mons, MoveAccessCalc.computeAll(ls, dex.games.getValue(GameContext.WHITE), mons))
    }

    private val snivy by lazy { world("snivy") }
    private val tepig by lazy { world("tepig") }

    private fun moveId(key: String) = dex.moves.first { it.k == key }.id

    private fun routes(w: World, name: String, move: String): List<MonRoute> {
        val mon = w.mons.named(name)
        return MonLearn.routesOf(mon, w.species, ls, 11, dex, w.game)[moveId(move)].orEmpty()
    }

    @Test
    fun musharnaBarrierNeedsAGlaceonFromOutside() {
        // Barrera: movimiento huevo de Munna; el único padre que la sabe es Glaceon (Nv. 78), que no está en Blanco.
        val r = routes(snivy, "Musharna", "barrier").single()
        assertEquals(MonLearnWay.EGG, r.way)
        assertEquals("Munna", r.via?.name)
        assertEquals("Glaceon", r.father?.name)
        assertEquals(Phase.NONE, r.access?.phase)
        assertFalse(r.inGame)
        assertEquals(LearnWay.LEVEL, r.fatherHow?.way)
        assertEquals(78, r.fatherHow?.level)
        val (title, lines) = r.explain(snivy.mons.named("Musharna"), snivy.game.breeding, "Ruta 3")
        assertEquals("Por cría", title)
        assertTrue(lines.any { "Glaceon" in it && "no está en este juego" in it })
        assertTrue(lines.any { "evolucionar en Musharna" in it })
        // En la tabla de movimientos de cualquiera, Barrera sigue sin contar para "cuándo se tiene" por huevo.
        assertNull(snivy.game.access[moveId("barrier")]?.routes?.get(LearnWay.EGG))
    }

    @Test
    fun ferrothornLeechSeedFromSnivy() {
        // Drenadoras: huevo de Ferroseed ya en Negro/Blanco; con Snivy de inicial, él es el padre (Nv. 19).
        val r = routes(snivy, "Ferrothorn", "leech-seed").single()
        assertEquals(MonLearnWay.EGG, r.way)
        assertEquals("Ferroseed", r.via?.name)
        assertTrue(r.inGame)
        assertEquals(Phase.PRE, r.access?.phase)
        assertNotNull(r.father)
        assertEquals("♂ ${r.father?.name}", r.shortDetail)
        // Sin Snivy (Tepig de inicial), sigue habiendo forma en la aventura (Cottonee, del intercambio de Ciudad Esmalte).
        val t = routes(tepig, "Ferrothorn", "leech-seed").single()
        assertTrue(t.inGame)
    }

    @Test
    fun ownWaysAndPrevos() {
        val w = snivy
        // Raichu: Rayo por nivel y MT (lo antes, primero); Agilidad, antes de evolucionar.
        val tb = routes(w, "Raichu", "thunderbolt")
        assertEquals(setOf(MonLearnWay.MACHINE, MonLearnWay.LEVEL).size, tb.map { it.way }.toSet().size)
        val agility = routes(w, "Raichu", "agility")
        assertEquals(MonLearnWay.PREVO, agility.single().way)
        assertTrue(agility.single().via?.name in setOf("Pikachu", "Pichu"))
        // Garchomp: Enfado por huevo de Gible.
        val outrage = routes(w, "Garchomp", "outrage")
        assertTrue(outrage.any { it.way == MonLearnWay.EGG && it.via?.name == "Gible" })
        // Lo mismo que Learning.waysOf.
        val mon = w.mons.named("Raichu")
        val mine = MonLearn.waysOf(MonLearn.routesOf(mon, w.species, ls, 11, dex, w.game))
        assertEquals(Learning.waysOf(mon, w.species, ls, 11), mine)
        val gar = w.mons.named("Garchomp")
        assertEquals(Learning.waysOf(gar, w.species, ls, 11), MonLearn.waysOf(MonLearn.routesOf(gar, w.species, ls, 11, dex, w.game)))
        // Sin juego: las mismas formas, sin cuándo.
        val noGame = MonLearn.routesOf(mon, w.species, ls, 11, dex)
        assertTrue(noGame.values.flatten().all { it.access == null })
        assertEquals(mine, MonLearn.waysOf(noGame))
    }

    @Test
    fun filterWithoutTrades() {
        val w = tepig
        val byId = w.mons.associateBy { it.id }
        val cache = HashMap<Int, Map<Int, List<MonRoute>>>()
        val routesOf: (Int) -> Map<Int, List<MonRoute>>? = { id ->
            byId[id]?.let { m -> cache.getOrPut(id) { MonLearn.routesOf(m, w.species, ls, 11, dex, w.game) } }
        }
        val env = MoveEnv(
            dex, 11, access = w.game.access,
            learnerWays = { id -> routesOf(id)?.let(MonLearn::waysOf) },
            learnerRoutes = routesOf,
        )
        val moves = dex.movesIn(5)
        fun keys(q: MoveQuery) = q.apply(moves, env).map { it.key }.toSet()
        val musharna = w.mons.named("Musharna").id
        val all = keys(MoveQuery(learner = LearnerFilter(musharna)))
        val inGame = keys(MoveQuery(learner = LearnerFilter(musharna, inGame = true)))
        val outside = keys(MoveQuery(learner = LearnerFilter(musharna, inGame = false)))
        assertTrue("barrier" in all && "barrier" !in inGame && "barrier" in outside)
        assertTrue("psychic" in inGame && "psychic" !in outside)
        assertEquals(all, inGame + outside)
        // "Med." y el orden por medallas, con un Pokémon elegido, son los de él.
        val q = MoveQuery(learner = LearnerFilter(musharna))
        assertEquals(Phase.NONE, q.accessIn(env, dex.move(moveId("barrier"), 5)!!).phase)
        // Ordenar por "Cómo": primero lo de nivel, por nivel.
        val byHow = MoveQuery(learner = LearnerFilter(musharna), sort = MoveSort.HOW).apply(moves, env)
        assertEquals(MonLearnWay.LEVEL, q.bestRoute(env, byHow.first())?.way)
        assertEquals(MoveSort.NAME, MoveQuery(sort = MoveSort.HOW).effectiveSort(env))
        // La ficha: "Lo aprende Musharna, sin intercambios".
        val chip = MoveQuery(learner = LearnerFilter(musharna, inGame = true)).activeFilters(dex, 5, true, "Musharna").single()
        assertEquals("Lo aprende Musharna, sin intercambios", chip.label)
    }

    @Test
    fun eggWithoutAnyFather() {
        // Daño Secreto de Munna: en Negro/Blanco no lo sabe ningún padre posible (era MT en la Gen 3-4).
        val r = routes(tepig, "Musharna", "secret-power").single()
        assertNull(r.father)
        assertEquals("sin padre", r.shortDetail)
        assertEquals(Phase.NONE, r.access?.phase)
        val (_, lines) = r.explain(tepig.mons.named("Musharna"), tepig.game.breeding, null)
        assertTrue(lines.any { "ningún padre posible" in it })
    }

    @Test
    fun sameWaysAsLearningForEveryone() {
        val w = tepig
        for (mon in w.mons) {
            val mine = MonLearn.waysOf(MonLearn.routesOf(mon, w.species, ls, 11, dex, w.game))
            assertEquals(mon.displayName, Learning.waysOf(mon, w.species, ls, 11), mine)
        }
    }

    @Test
    fun pokemonListWithoutTrades() {
        val w = tepig
        val learn = Learning.index(ls, listOf(11), w.mons)
        val inGame = MoveIndex { m ->
            MonLearn.routesOf(m, w.species, ls, 11, dex, w.game).filterValues { l -> l.any { it.inGame } }.keys
        }
        val barrier = moveId("barrier")
        fun names(q: Query) = q.apply(w.mons, learn, inGame).map { it.name }.toSet()
        assertTrue("Musharna" in names(Query(moves = Pick.of(barrier))))
        assertTrue("Musharna" !in names(Query(moves = Pick.of(barrier), movesInGame = true)))
        assertTrue("Musharna" in names(Query(moves = Pick.of(barrier), movesInGame = false)))
        val leech = moveId("leech-seed")
        assertTrue("Ferrothorn" in names(Query(moves = Pick.of(leech), movesInGame = true)))
        val q = Query(moves = Pick.of(barrier), movesInGame = true)
        assertEquals(q, StateCodec.decodeQuery(StateCodec.encode(q)))
        assertTrue(q.activeFilters(dex, 5, true).any { it.label == "Sin intercambios" })
    }

    @Test
    fun savedAndRead() {
        val q = MoveQuery(learner = LearnerFilter(518, ways = Pick.of(MonLearnWay.EGG), inGame = false), sort = MoveSort.HOW)
        assertEquals(q, StateCodec.decodeMoveQuery(StateCodec.encode(q)))
        // Lo guardado antes de la 0.10.0 (sin "inGame") se lee igual.
        val old = MoveQuery(learner = LearnerFilter(518))
        assertNull(StateCodec.decodeMoveQuery(StateCodec.encode(old)).learner?.inGame)
    }
}
