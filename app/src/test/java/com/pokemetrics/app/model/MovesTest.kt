package com.pokemetrics.app.model

import com.pokemetrics.app.data.LearnMethod
import com.pokemetrics.app.model.TestDex.named
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveDataTest {
    private val dex = TestDex.dex

    private fun move(key: String, gen: Int): Move = dex.movesIn(gen).first { it.key == key }

    @Test
    fun allMovesAndAbilitiesUpToGenerationFive() {
        assertEquals((1..559).toList(), dex.moves.map { it.id })
        assertEquals(165, dex.movesIn(1).size)
        assertEquals(251, dex.movesIn(2).size)
        assertEquals(354, dex.movesIn(3).size)
        assertEquals(467, dex.movesIn(4).size)
        assertEquals(164, dex.abilitiesIn(5).size)
        assertEquals(0, dex.abilitiesIn(2).size)
        for (m in dex.moves) {
            assertTrue("${m.n} sin descripción", m.d.isNotBlank())
            var expected = m.g
            for (v in m.variants) {
                assertEquals("${m.n}: tramos seguidos", expected, v.g[0])
                expected = v.g[1] + 1
            }
            assertEquals("${m.n}: hasta la 5", MAX_GEN + 1, expected)
        }
        for (a in dex.abilitiesIn(5)) assertTrue("${a.n} sin descripción", a.d.isNotBlank())
    }

    @Test
    fun earthquake() {
        val m = move("earthquake", 5)
        assertEquals("Terremoto", m.name)
        assertEquals("ground", m.type.key)
        assertEquals(MoveCategory.PHYSICAL, m.category)
        assertEquals(100, m.power)
        assertEquals(100, m.accuracy)
        assertEquals(10, m.pp)
        assertEquals(16, m.maxPp)
        assertEquals(MoveTarget.ADJACENT, m.target)
        assertEquals("MT26", m.machine(11))
        assertNull(move("earthquake", 2).target) // sin combates dobles
    }

    @Test
    fun categoryByTypeUntilGenerationThree() {
        assertEquals("normal", move("bite", 1).type.key)
        assertEquals(MoveCategory.PHYSICAL, move("bite", 1).category)
        assertEquals(MoveCategory.SPECIAL, move("bite", 3).category) // Siniestro: especial hasta la 3
        assertEquals(MoveCategory.PHYSICAL, move("bite", 4).category)
        assertEquals(MoveCategory.BY_TYPE, move("hidden-power", 3).category)
        assertEquals(MoveCategory.SPECIAL, move("hidden-power", 4).category)
        assertNull(move("hidden-power", 5).power) // 30-70
    }

    @Test
    fun changesBetweenGenerations() {
        assertEquals("unknown", move("curse", 4).type.key)
        assertEquals("ghost", move("curse", 5).type.key)
        assertEquals(3, move("protect", 4).priority)
        assertEquals(4, move("protect", 5).priority)
        assertEquals(1, move("extreme-speed", 4).priority)
        assertEquals(2, move("extreme-speed", 5).priority)
        assertEquals(20, move("recover", 1).pp)
        assertEquals(10, move("recover", 5).pp) // PokeAPI dice 5: es de la Gen 9
        assertEquals(40, move("mind-reader", 4).pp)
        assertEquals(5, move("mind-reader", 5).pp)
        assertNull(move("waterfall", 3).chance) // retroceso desde la 4
        assertEquals(20, move("waterfall", 4).chance)
        assertEquals(33, move("psychic", 1).chance) // en la Gen 1, 85/256
        assertEquals(MoveTarget.FOES, move("surf", 3).target)
        assertEquals(MoveTarget.ADJACENT, move("surf", 4).target)
        assertEquals(70, move("luster-purge", 5).power)
        assertEquals(31, move("chatter", 4).chance)
        assertTrue(move("chatter", 4).chanceUpTo)
    }

    @Test
    fun descriptionsAreFromGenerationFive() {
        assertEquals("Lanza seda a los rivales y reduce su Velocidad.", move("string-shot", 5).description)
        assertFalse("multiplica" in move("knock-off", 5).description)
        assertEquals("Evita que el Pokémon sea atraído.", dex.abilitiesIn(5).first { it.k == "oblivious" }.d)
        val sturdy = dex.abilitiesIn(5).first { it.k == "sturdy" }
        assertTrue(sturdy.notes.any { 4 in it } && sturdy.notes.none { 5 in it })
    }

    @Test
    fun features() {
        assertTrue("El usuario sufre un tercio del daño que hace" in move("double-edge", 5).features())
        assertTrue("Golpea de 2 a 5 veces" in move("bullet-seed", 5).features())
        assertTrue("Recupera la mitad del daño que hace" in move("giga-drain", 5).features())
        assertTrue("Hace contacto" in move("tackle", 5).features())
        assertTrue("Es un puñetazo" in move("thunder-punch", 5).features())
        assertTrue("Atraviesa Protección" in move("feint", 5).features())
        assertFalse("Atraviesa Protección" in move("tackle", 5).features())
        assertTrue("Quita tantos PS como el nivel del usuario" in move("seismic-toss", 5).features())
    }

    @Test
    fun moveQuery() {
        val all = dex.movesIn(5)
        val env = MoveEnv(dex, 11)
        val byPower = MoveQuery(sort = MoveSort.POWER, descending = true).apply(all, env)
        assertEquals("explosion", byPower.first().key)
        val machines = MoveQuery(ways = Pick.of(LearnWay.MACHINE))
        assertEquals(101, machines.apply(all, env).size) // 95 MT y 6 MO
        val tms = machines.copy(sort = MoveSort.MACHINE).apply(all, env)
        assertEquals("MT01", tms.first().machine(11))
        assertEquals("MO06", tms.last().machine(11))
        val found = MoveQuery(search = "terre").apply(all, env).map { it.key }
        assertTrue("earthquake" in found)
        val fire = MoveQuery(types = Pick.of("fire"), categories = Pick.of(MoveCategory.SPECIAL)).apply(all, env)
        assertTrue(fire.isNotEmpty() && fire.all { it.type.key == "fire" && it.category == MoveCategory.SPECIAL })
    }

    @Test
    fun referenceVersions() {
        assertEquals(11, dex.defaultVersion(GameContext()))
        assertEquals(listOf(11), dex.versionChoices(GameContext()).map { it.id })
        assertEquals(10, dex.defaultVersion(GameContext(game = null, gen = 4)))
        assertEquals(listOf(8, 9, 10), dex.versionChoices(GameContext(game = null, gen = 4)).map { it.id })
        assertEquals(7, dex.defaultVersion(GameContext(game = null, gen = 3)))
        assertEquals(2, dex.defaultVersion(GameContext(game = null, gen = 1)))
        assertEquals(14, dex.defaultVersion(GameContext(game = null, gen = 5)))
    }
}

class LearnsetsTest {
    private val dex = TestDex.dex
    private val ls = TestDex.learnsets

    @Test
    fun pikachuInBlackAndWhite() {
        val mm = Learning.movesOf(dex, ls, 25, 11)!!
        val level = mm.of(LearnMethod.LEVEL).associate { it.move.key to it.level }
        assertEquals(18, level["electro-ball"])
        assertEquals(29, level["thunderbolt"])
        val tm = mm.of(LearnMethod.MACHINE).first { it.move.key == "thunderbolt" }
        assertEquals("MT24", tm.machine)
        assertTrue(mm.of(LearnMethod.MACHINE).none { it.move.key == "surf" }) // solo de evento
        assertNull(Learning.movesOf(dex, ls, 649, 8)) // Genesect no está en Diamante
    }

    @Test
    fun learners() {
        val white = TestDex.white()
        val volt = Learning.learners(ls, 344, 11, white)
        assertEquals(listOf("Pichu"), volt.map { it.mon.name })
        assertEquals(listOf(LearnMethod.LIGHT_BALL), volt.single().learner.methods)
        val overheat = Learning.learners(ls, 315, 11, white).map { it.mon.displayName }
        assertTrue("Rotom (Rotom Calor)" in overheat)
        val boost = Learning.learners(ls, 354, 11, white).map { it.mon.id }
        assertEquals(listOf(386), boost) // las formas de Deoxys, igual que él: no salen
    }

    @Test
    fun learnFilter() {
        val white = TestDex.white()
        val q = Query(moves = Pick.of(57))
        val surfers = q.apply(white, Learning.index(ls, listOf(11), white)).map { it.name }
        assertTrue("Oshawott" in surfers)
        assertFalse("Pikachu" in surfers)
        val gen1 = TestDex.gen(1)
        val gen1Surf = q.apply(gen1, Learning.index(ls, listOf(1, 2), gen1)).map { it.name }
        assertTrue("Lapras" in gen1Surf)
        assertFalse("Pikachu" in gen1Surf) // solo en Stadium
        assertEquals(white.count { q.copy(moves = Pick()).matches(it) }, q.apply(white, null).size)
        // Los que no aprenden Surf.
        val dry = Query(moves = Pick(no = setOf(57))).apply(white, Learning.index(ls, listOf(11), white)).map { it.name }
        assertTrue("Pikachu" in dry && "Oshawott" !in dry)
        // Enfado: Gible lo aprende por huevo, y Garchomp también (nace con él); Rayo, Raichu, y también
        // Agilidad (solo la aprende Pikachu: antes de evolucionar).
        val index = Learning.index(ls, listOf(11), white)
        val outrage = Query(moves = Pick.of(200)).apply(white, index).map { it.name }
        assertTrue("Gible" in outrage && "Garchomp" in outrage)
        assertTrue("Raichu" in Query(moves = Pick.of(97)).apply(white, index).map { it.name })
    }

    @Test
    fun abilityHolders() {
        val mons = TestDex.gen(5)
        val levitate = Learning.holders(26, mons)
        val names = levitate.map { it.mon.displayName }
        assertTrue("Gengar" in names)
        assertTrue(levitate.any { it.mon.id == 10007 }) // Giratina Origen: su especie no la tiene
        assertTrue(levitate.none { it.mon.id == 10008 }) // Rotom Calor: igual que Rotom
        val hidden = Learning.holders(dex.abilitiesIn(5).first { it.k == "regenerator" }.id, mons)
        assertTrue(hidden.any { it.hidden && it.mon.name == "Slowpoke" })
        assertEquals(hidden.sortedBy { it.hidden }, hidden)
    }

    @Test
    fun stateCodec() {
        val q = MoveQuery(
            sort = MoveSort.POWER, descending = true, types = Pick(setOf("fire"), setOf("normal")),
            categories = Pick.of(MoveCategory.SPECIAL), ways = Pick(setOf(LearnWay.MACHINE, LearnWay.EGG), setOf(LearnWay.TUTOR)),
            learner = LearnerFilter(445, true, Pick(setOf(MonLearnWay.EGG), setOf(MonLearnWay.LEVEL))),
            progress = 3, phases = Pick(no = setOf(Phase.POST, Phase.TRADE)),
            against = listOf("water", "ground"), hits = Pick(setOf(Hit.SUPER), setOf(Hit.IMMUNE)),
            ranges = mapOf(MoveStat.POWER to Bounds(80, 120), MoveStat.PRIORITY to Bounds(1, 5)), neverMisses = false,
            powerCases = Pick(setOf(PowerCase.WEIGHT), setOf(PowerCase.HP)), fixedDamage = Pick.of(FixedDamage.LEVEL), variableType = true,
            effects = Pick(setOf(MoveEffect.PARALYSIS), setOf(MoveEffect.FLINCH)), statDirs = Pick(setOf(StatDir.UP_SELF), setOf(StatDir.DOWN_SELF)),
            stats = Pick.of(StatKey.SPEED),
            features = Pick(setOf(MoveFeature.CONTACT), setOf(MoveFeature.RECOIL)), boosts = Pick.of(AbilityBoost.TECHNICIAN),
            targets = Pick.of(TargetGroup.SPREAD), gens = Pick(setOf(4, 5), setOf(1)),
        )
        assertEquals(q, StateCodec.decodeMoveQuery(StateCodec.encode(q)))
        assertEquals(MoveQuery(), StateCodec.decodeMoveQuery("{rubbish"))
        // Lo guardado por la 0.5.0: "Solo MT/MO".
        assertEquals(Pick.of(LearnWay.MACHINE), StateCodec.decodeMoveQuery("""{"onlyMachines":true}""").ways)
        // Lo guardado por la 0.6.0.
        val old = StateCodec.decodeMoveQuery(
            """{"hidePost":true,"typesNot":["normal"],"neverMisses":true,"variableType":false,"features":["NO_CONTACT","SOUND"]}""",
        )
        assertEquals(Pick(no = setOf(Phase.POST)), old.phases)
        assertEquals(Pick(no = setOf("normal")), old.types)
        assertEquals(true, old.neverMisses)
        assertEquals(null, old.variableType)
        assertEquals(Pick(setOf(MoveFeature.SOUND), setOf(MoveFeature.CONTACT)), old.features)
        val versions = mapOf(4 to 9, 3 to 5)
        assertEquals(versions, StateCodec.decodeVersions(StateCodec.encodeVersions(versions)))
        assertEquals(Pick.of(57, 89), StateCodec.decodeQuery(StateCodec.encode(Query(moves = Pick.of(57, 89)))).moves)
    }
}

/** Cómo funciona cada movimiento en cada generación y los conceptos de su ficha (0.8.0). */
class MoveHowTest {
    private val dex = TestDex.dex
    private fun move(key: String, gen: Int) = dex.movesIn(gen).first { it.key == key }

    @Test
    fun everyMoveHasItsTextInEveryGeneration() {
        for (m in dex.json.moves) {
            for (g in m.g..5) {
                val how = dex.move(m.id, g)!!.how
                assertTrue("${m.k} gen $g", !how.isNullOrBlank())
                // En castellano: sin las palabras de Showdown en inglés.
                assertFalse("${m.k} gen $g: $how", Regex("\\b(the|user|target|Pokemon|turn)\\b").containsMatchIn(how!!))
            }
            // Los tramos, seguidos y sin huecos desde que existe.
            assertEquals(m.g, m.how.first().from)
            assertEquals(5, m.how.last().to)
            m.how.zipWithNext().forEach { (a, b) -> assertEquals(m.k, a.to + 1, b.from) }
        }
    }

    @Test
    fun spikesByGeneration() {
        val g5 = move("spikes", 5)
        assertTrue(g5.how!!.contains("1/8") && g5.how!!.contains("1/6") && g5.how!!.contains("1/4"))
        assertTrue(g5.how!!.contains("Despejar") && g5.how!!.contains("Muro Mágico"))
        assertFalse(move("spikes", 3).how!!.contains("Despejar")) // Despejar es de la Gen 4
        assertTrue(move("spikes", 2).how!!.contains("Volador") && !move("spikes", 2).how!!.contains("Levitación"))
        // En la Gen 5, las demás generaciones aparte: la 2 y la 3 (la 4 es igual que la 5).
        assertEquals(listOf("Gen 2", "Gen 3"), g5.howElsewhere.map { it.gens })
        assertEquals(listOf("ground"), g5.mechanicKeys)
        val ground = dex.mechanic("ground", 5)!!
        assertEquals("Tocar el suelo", ground.first)
        assertTrue(ground.second.contains("Globo Helio") && ground.second.contains("Antiaéreo"))
        assertFalse(dex.mechanic("ground", 4)!!.second.contains("Globo Helio"))
        assertEquals(null, dex.mechanic("ground", 2)) // antes de la Gen 3, nada que explicar
    }

    @Test
    fun conceptsOfEachMove() {
        assertEquals(listOf("par"), move("thunderbolt", 5).mechanicKeys)
        assertEquals(listOf("tox"), move("toxic", 5).mechanicKeys)
        assertEquals(listOf("tox"), move("poison-fang", 5).mechanicKeys)
        assertEquals(listOf("psn"), move("poison-sting", 5).mechanicKeys)
        assertEquals(setOf("par", "brn", "frz"), move("tri-attack", 5).mechanicKeys.toSet())
        assertEquals(listOf("psn", "tox", "ground"), move("toxic-spikes", 5).mechanicKeys)
        assertEquals(listOf("ground"), move("earthquake", 5).mechanicKeys)
        assertTrue(move("earthquake", 2).mechanicKeys.isEmpty())
        assertEquals(listOf("slp"), move("dream-eater", 5).mechanicKeys)
        assertTrue(move("tackle", 5).mechanicKeys.isEmpty())
        // Lo de cada generación: el sueño de la Gen 5 se reinicia al cambiar; la quemadura de la Gen 1, 1/16.
        assertTrue(dex.mechanic("slp", 5)!!.second.contains("1 a 3 turnos"))
        assertTrue(dex.mechanic("slp", 4)!!.second.contains("1 a 4 turnos"))
        assertTrue(dex.mechanic("brn", 1)!!.second.contains("1/16"))
        assertTrue(dex.mechanic("brn", 5)!!.second.contains("1/8"))
        assertTrue(dex.mechanic("psn", 5)!!.second.contains("Fuera de combate no pierde PS"))
    }

    @Test
    fun curatedTexts() {
        assertEquals("No hace nada.", move("splash", 5).how)
        assertTrue(move("roar", 1).how!!.contains("Pokémon salvaje"))
        assertTrue(move("hidden-power", 2).how!!.contains("31 a 70"))
        assertTrue(move("hidden-power", 5).how!!.contains("30 a 70"))
    }
}
