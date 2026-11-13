package com.pokemetrics.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveFiltersTest {
    private val dex = TestDex.dex

    private fun move(key: String, gen: Int = 5): Move = dex.movesIn(gen).first { it.key == key }
    private fun type(key: String) = dex.type(key)
    private fun times(key: String, gen: Int, vararg against: String) =
        Effectiveness.of(dex, move(key, gen), against.map(::type))

    private fun keys(q: MoveQuery, gen: Int = 5, env: MoveEnv = MoveEnv(dex, 11)) =
        q.apply(dex.movesIn(gen), env).map { it.key }.toSet()

    @Test
    fun effectsInTheData() {
        assertTrue(MoveEffect.PARALYSIS in move("thunderbolt").effects)
        assertEquals(10, move("thunderbolt").chance)
        assertTrue(StatDir.DOWN_FOE to "spa" in move("psychic", 1).statChanges) // el Especial
        assertTrue(StatDir.DOWN_SELF to "def" in move("close-combat").statChanges)
        assertTrue(StatDir.DOWN_SELF to "spd" in move("close-combat").statChanges)
        assertTrue(MoveEffect.CONFUSION in move("swagger").effects)
        assertTrue(StatDir.UP_FOE to "atk" in move("swagger").statChanges)
        assertEquals(100, move("close-combat").effectChance)
        assertNull(move("swords-dance").effectChance)
    }

    @Test
    fun powerThatChanges() {
        assertEquals(setOf(PowerCase.WEIGHT), move("low-kick", 3).powerCases)
        assertTrue(move("low-kick", 2).powerCases.isEmpty())
        assertTrue(PowerCase.POSITION in move("stomp", 2).powerCases)
        assertTrue(PowerCase.STATUS in move("facade", 3).powerCases)
        assertEquals(setOf("low-kick", "grass-knot", "heavy-slam", "heat-crash"), keys(MoveQuery(powerCases = setOf(PowerCase.WEIGHT))))
        assertEquals(FixedDamage.LEVEL, move("seismic-toss").fixedKind)
        assertEquals(FixedDamage.HP, move("super-fang").fixedKind)
        assertEquals(FixedDamage.COUNTER, move("counter").fixedKind)
        assertEquals(FixedDamage.FIXED, move("dragon-rage").fixedKind)
        assertEquals(setOf("seismic-toss", "night-shade", "psywave"), keys(MoveQuery(fixedDamage = setOf(FixedDamage.LEVEL))))
        assertTrue(move("hidden-power", 2).variableType)
        assertTrue(move("weather-ball", 3).variableType)
        assertFalse(move("tackle").variableType)
    }

    @Test
    fun effectiveness() {
        assertEquals(0, times("earthquake", 5, "flying"))
        assertEquals(400, times("earthquake", 5, "electric", "steel"))
        assertEquals(50, times("earthquake", 5, "grass"))
        assertEquals(0, times("earthquake", 5, "electric", "flying"))
        assertEquals(200, times("dragon-pulse", 5, "dragon"))
        // Daño fijo: igual contra todos, salvo los inmunes (en la Gen 1, ni eso).
        assertEquals(100, times("seismic-toss", 1, "ghost"))
        assertEquals(0, times("seismic-toss", 5, "ghost"))
        assertEquals(100, times("seismic-toss", 5, "rock"))
        assertEquals(100, times("night-shade", 1, "normal"))
        assertEquals(0, times("night-shade", 5, "normal"))
        assertEquals(0, times("fissure", 5, "flying"))
        assertEquals(100, times("fissure", 5, "grass"))
        // Premonición: sin tipo hasta la 4; psíquico de verdad en la 5.
        assertEquals(100, times("future-sight", 4, "dark"))
        assertEquals(0, times("future-sight", 5, "dark"))
        // La tabla de la Gen 1: Fantasma no afecta a Psíquico.
        assertEquals(0, times("lick", 1, "psychic"))
        assertNull(times("swords-dance", 5, "dragon"))
        assertNull(times("hidden-power", 5, "dragon"))
    }

    @Test
    fun filtersByEffectiveness() {
        val found = keys(MoveQuery(against = listOf("dragon"), hits = setOf(Hit.SUPER)))
        assertTrue(listOf("dragon-pulse", "ice-beam", "outrage").all { it in found })
        assertTrue(listOf("thunderbolt", "swords-dance", "hidden-power", "seismic-toss").none { it in found })
        val immune = keys(MoveQuery(against = listOf("ghost", "normal"), hits = setOf(Hit.IMMUNE)))
        assertTrue("tackle" in immune && "close-combat" in immune && "shadow-ball" in immune)
        // Sin tipos elegidos, la eficacia no filtra.
        assertEquals(keys(MoveQuery()), keys(MoveQuery(hits = setOf(Hit.SUPER))))
        val sorted = MoveQuery(against = listOf("dragon"), sort = MoveSort.EFFECT, descending = true)
            .apply(dex.movesIn(5), MoveEnv(dex, 11))
        assertEquals("roar-of-time", sorted.first().key) // ×2 y la más potente (150)
    }

    @Test
    fun numbersAndFeatures() {
        val priority = keys(MoveQuery(ranges = mapOf(MoveStat.PRIORITY to Bounds(1, 5))))
        assertTrue("quick-attack" in priority && "extreme-speed" in priority && "tackle" !in priority)
        val sure = keys(MoveQuery(neverMisses = true))
        assertTrue("aerial-ace" in sure && "swift" in sure && "aura-sphere" in sure)
        assertTrue("tackle" !in sure && "swords-dance" !in sure)
        assertTrue("swift" in keys(MoveQuery(neverMisses = true), 1))
        assertTrue("swords-dance" !in keys(MoveQuery(neverMisses = true), 1))
        val punches = keys(MoveQuery(features = setOf(MoveFeature.CONTACT, MoveFeature.PUNCH)))
        assertTrue("thunder-punch" in punches && "surf" !in punches && "tackle" !in punches)
        val noContact = keys(MoveQuery(features = setOf(MoveFeature.NO_CONTACT)))
        assertTrue("surf" in noContact && "tackle" !in noContact && "swords-dance" !in noContact)
        val technician = keys(MoveQuery(boosts = setOf(AbilityBoost.TECHNICIAN)))
        assertTrue("bullet-seed" in technician && "earthquake" !in technician && "struggle" !in technician)
        assertTrue(keys(MoveQuery(boosts = setOf(AbilityBoost.TECHNICIAN)), 3).isEmpty()) // Técnico es de la Gen 4
        val skillLink = keys(MoveQuery(boosts = setOf(AbilityBoost.SKILL_LINK)))
        assertTrue("bullet-seed" in skillLink && "double-kick" !in skillLink)
        val spread = keys(MoveQuery(targets = setOf(TargetGroup.SPREAD)))
        assertTrue("earthquake" in spread && "surf" in spread && "tackle" !in spread)
        assertEquals(keys(MoveQuery(), 2), keys(MoveQuery(targets = setOf(TargetGroup.SPREAD)), 2))
    }

    @Test
    fun effectsFilter() {
        val par = keys(MoveQuery(effects = setOf(MoveEffect.PARALYSIS)))
        assertTrue("thunder-wave" in par && "thunderbolt" in par && "body-slam" in par && "flamethrower" !in par)
        val speedUp = keys(MoveQuery(statDirs = setOf(StatDir.UP_SELF), stats = setOf(StatKey.SPEED)))
        assertTrue("dragon-dance" in speedUp && "agility" in speedUp && "acupressure" in speedUp)
        assertTrue("swords-dance" !in speedUp)
        assertTrue("growl" in keys(MoveQuery(statDirs = setOf(StatDir.DOWN_FOE))))
        // Lo de una misma sección suma: paraliza o sube la Velocidad.
        val either = keys(MoveQuery(effects = setOf(MoveEffect.PARALYSIS), statDirs = setOf(StatDir.UP_SELF), stats = setOf(StatKey.SPEED)))
        assertEquals(par + speedUp, either)
    }

    @Test
    fun chips() {
        val labels = MoveQuery(
            against = listOf("dragon"), hits = setOf(Hit.SUPER),
            powerCases = setOf(PowerCase.WEIGHT, PowerCase.HP),
            statDirs = setOf(StatDir.UP_SELF), stats = setOf(StatKey.SPEED),
            ranges = mapOf(MoveStat.PRIORITY to Bounds(1, 5)),
            ways = setOf(LearnWay.MACHINE),
        ).activeFilters(dex, 5, hasGame = true).map { it.label }
        assertEquals(
            listOf(
                "Por MT/MO", "Superefectivo contra Dragón", "Prioridad +1–+5",
                "Potencia según los PS o el peso", "Sube los suyos: Velocidad",
            ),
            labels,
        )
        val q = MoveQuery(types = setOf("fire"), against = listOf("water"))
        val chip = q.activeFilters(dex, 5, false).first { it.group == MoveFilterGroup.EFFECTIVENESS }
        assertEquals(MoveQuery(types = setOf("fire")), chip.remove(q))
        assertEquals(MoveQuery(types = setOf("fire")), MoveFilterGroup.EFFECTIVENESS.clear(q))
    }
}

class MoveAccessTest {
    private val dex = TestDex.dex
    private val white = TestDex.white()
    private val access = MoveAccessCalc.compute(TestDex.learnsets, dex.games.getValue(GameContext.WHITE), white)

    private fun of(key: String): MoveAccess = access[dex.moves.first { it.k == key }.id] ?: MoveAccess.EMPTY

    @Test
    fun whenYouCanHaveAMove() {
        assertEquals(0, of("tackle").best.badges)
        // Terremoto: la MT26, tras la Liga; pero Drilbur lo aprende subiendo de nivel.
        val eq = of("earthquake")
        assertEquals(Phase.POST, eq.routes.getValue(LearnWay.MACHINE).access.phase)
        assertEquals("MT26", eq.routes.getValue(LearnWay.MACHINE).source?.key)
        assertEquals(Phase.PRE, eq.best.phase)
        assertEquals(33, eq.routes.getValue(LearnWay.LEVEL).level)
        assertEquals("MO03", of("surf").routes.getValue(LearnWay.MACHINE).source?.key)
        assertEquals(6, of("surf").best.badges)
        assertEquals(8, of("draco-meteor").routes.getValue(LearnWay.TUTOR).access.badges)
        assertEquals(Phase.POST, of("frenzy-plant").best.phase)
        assertEquals(Phase.NONE, of("volt-tackle").best.phase) // Pikachu no está en Blanco
        assertEquals(Phase.NONE, of("secret-sword").best.phase) // Keldeo, de evento
        assertTrue(of("struggle").always)
        assertNotNull(of("dragon-dance").routes.getValue(LearnWay.EGG).father)
    }

    @Test
    fun filtersInTheGame() {
        val env = MoveEnv(dex, 11, access = access)
        val moves = dex.movesIn(5)
        fun keys(q: MoveQuery) = q.apply(moves, env).map { it.key }.toSet()
        val start = keys(MoveQuery(progress = 0))
        assertTrue("tackle" in start && "surf" !in start && "struggle" in start)
        // Sin los de después: Terremoto sí (Drilbur), pero no por MT/MO (la MT26 es de después).
        assertTrue("earthquake" in keys(MoveQuery(hidePost = true)))
        assertTrue("earthquake" !in keys(MoveQuery(hidePost = true, ways = setOf(LearnWay.MACHINE))))
        assertTrue("volt-tackle" !in keys(MoveQuery(hideMissing = true)))
        val byBadges = MoveQuery(sort = MoveSort.ACCESS).apply(moves, env)
        assertEquals(0, env.accessOf(byBadges.first()).best.badges)
        assertEquals(Phase.NONE, env.accessOf(byBadges.last()).best.phase)
    }
}
