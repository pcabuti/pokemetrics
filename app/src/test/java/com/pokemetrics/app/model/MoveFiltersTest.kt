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
        assertEquals(setOf("low-kick", "grass-knot", "heavy-slam", "heat-crash"), keys(MoveQuery(powerCases = Pick.of(PowerCase.WEIGHT))))
        assertEquals(FixedDamage.LEVEL, move("seismic-toss").fixedKind)
        assertEquals(FixedDamage.HP, move("super-fang").fixedKind)
        assertEquals(FixedDamage.COUNTER, move("counter").fixedKind)
        assertEquals(FixedDamage.FIXED, move("dragon-rage").fixedKind)
        assertEquals(setOf("seismic-toss", "night-shade", "psywave"), keys(MoveQuery(fixedDamage = Pick.of(FixedDamage.LEVEL))))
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
        val found = keys(MoveQuery(against = listOf("dragon"), hits = Pick.of(Hit.SUPER)))
        assertTrue(listOf("dragon-pulse", "ice-beam", "outrage").all { it in found })
        assertTrue(listOf("thunderbolt", "swords-dance", "hidden-power", "seismic-toss").none { it in found })
        val immune = keys(MoveQuery(against = listOf("ghost", "normal"), hits = Pick.of(Hit.IMMUNE)))
        assertTrue("tackle" in immune && "close-combat" in immune && "shadow-ball" in immune)
        // Sin tipos elegidos, la eficacia no filtra.
        assertEquals(keys(MoveQuery()), keys(MoveQuery(hits = Pick.of(Hit.SUPER))))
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
        val punches = keys(MoveQuery(features = Pick.of(MoveFeature.CONTACT, MoveFeature.PUNCH)))
        assertTrue("thunder-punch" in punches && "surf" !in punches && "tackle" !in punches)
        val noContact = keys(MoveQuery(features = Pick(no = setOf(MoveFeature.CONTACT))))
        assertTrue("surf" in noContact && "tackle" !in noContact)
        val technician = keys(MoveQuery(boosts = Pick.of(AbilityBoost.TECHNICIAN)))
        assertTrue("bullet-seed" in technician && "earthquake" !in technician && "struggle" !in technician)
        assertTrue(keys(MoveQuery(boosts = Pick.of(AbilityBoost.TECHNICIAN)), 3).isEmpty()) // Experto es de la Gen 4
        val skillLink = keys(MoveQuery(boosts = Pick.of(AbilityBoost.SKILL_LINK)))
        assertTrue("bullet-seed" in skillLink && "double-kick" !in skillLink)
        val spread = keys(MoveQuery(targets = Pick.of(TargetGroup.SPREAD)))
        assertTrue("earthquake" in spread && "surf" in spread && "tackle" !in spread)
        // Hasta la Gen 3 no hay objetivos: ni se enseña ni filtra.
        assertEquals(keys(MoveQuery(), 2), keys(MoveQuery(targets = Pick.of(TargetGroup.SPREAD)), 2))
    }

    @Test
    fun effectsFilter() {
        val par = keys(MoveQuery(effects = Pick.of(MoveEffect.PARALYSIS)))
        assertTrue("thunder-wave" in par && "thunderbolt" in par && "body-slam" in par && "flamethrower" !in par)
        val speedUp = keys(MoveQuery(statDirs = Pick.of(StatDir.UP_SELF), stats = Pick.of(StatKey.SPEED)))
        assertTrue("dragon-dance" in speedUp && "agility" in speedUp && "acupressure" in speedUp)
        assertTrue("swords-dance" !in speedUp)
        assertTrue("growl" in keys(MoveQuery(statDirs = Pick.of(StatDir.DOWN_FOE))))
        // Lo de una misma sección suma: paraliza o sube la Velocidad.
        val either = keys(MoveQuery(effects = Pick.of(MoveEffect.PARALYSIS), statDirs = Pick.of(StatDir.UP_SELF), stats = Pick.of(StatKey.SPEED)))
        assertEquals(par + speedUp, either)
        // Sin bajar los suyos: Enfado sí, A Bocajarro no.
        val noDrop = keys(MoveQuery(statDirs = Pick(no = setOf(StatDir.DOWN_SELF))))
        assertTrue("outrage" in noDrop && "close-combat" !in noDrop && "overheat" !in noDrop)
        // Que no hagan retroceder, de los que paralizan.
        val parNoFlinch = keys(MoveQuery(effects = Pick(setOf(MoveEffect.PARALYSIS), setOf(MoveEffect.FLINCH))))
        assertTrue("thunderbolt" in parNoFlinch && "thunder-fang" !in parNoFlinch)
            }

    @Test
    fun learnerFilter() {
        val white = TestDex.white()
        val byId = white.associateBy { it.id }
        val species = white.filter { !it.isForm }.associateBy { it.number }
        val env = MoveEnv(dex, 11, learnerWays = { id -> byId[id]?.let { Learning.waysOf(it, species, TestDex.learnsets, 11) } })
        fun learned(f: LearnerFilter) = keys(MoveQuery(learner = f), env = env)
        // Raichu (26): Rayo por nivel y MT; Deseo y Placaje Eléctrico, por huevo (de Pichu);
        // Agilidad, Bola Voltio y Maquinación, solo antes de evolucionar (Pikachu y Pichu).
        val all = learned(LearnerFilter(26))
        assertTrue(listOf("thunderbolt", "wish", "volt-tackle", "agility").all { it in all })
        val egg = learned(LearnerFilter(26, ways = Pick.of(MonLearnWay.EGG)))
        assertTrue("wish" in egg && "volt-tackle" in egg && "agility" !in egg)
        val prevo = learned(LearnerFilter(26, ways = Pick.of(MonLearnWay.PREVO)))
        assertTrue(listOf("agility", "electro-ball", "nasty-plot").all { it in prevo } && "thunderbolt" !in prevo)
        // Sin los de MT/MO: fuera también Rayo (se aprende de las dos formas).
        val noTm = learned(LearnerFilter(26, ways = Pick(no = setOf(MonLearnWay.MACHINE))))
        assertTrue("agility" in noTm && "thunderbolt" !in noTm && "thunder" !in noTm)
        // Los que no aprende.
        val not = learned(LearnerFilter(26, learns = false))
        assertTrue("thunderbolt" !in not && "surf" in not && "fly" in not)
        assertEquals(keys(MoveQuery()).size, (all + not).size)
        // Garchomp: Enfado solo por huevo (de Gible).
        assertTrue("outrage" in learned(LearnerFilter(445, ways = Pick.of(MonLearnWay.EGG))))
        // Si ese Pokémon no está en el contexto, no sale nada.
        assertTrue(learned(LearnerFilter(99999)).isEmpty())
    }

    @Test
    fun chips() {
        val labels = MoveQuery(
            against = listOf("dragon"), hits = Pick.of(Hit.SUPER),
            powerCases = Pick.of(PowerCase.WEIGHT, PowerCase.HP),
            statDirs = Pick.of(StatDir.UP_SELF), stats = Pick.of(StatKey.SPEED),
            ranges = mapOf(MoveStat.PRIORITY to Bounds(1, 5)),
            ways = Pick.of(LearnWay.MACHINE),
            learner = LearnerFilter(445, ways = Pick(setOf(MonLearnWay.EGG), setOf(MonLearnWay.LEVEL))),
        ).activeFilters(dex, 5, hasGame = true, learnerName = "Garchomp").map { it.label }
        assertEquals(
            listOf(
                "Por MT/MO", "Lo aprende Garchomp: huevo; no nivel", "Superefectivo contra Dragón", "Prioridad +1–+5",
                "Potencia según los PS o el peso", "Sube los suyos: Velocidad",
            ),
            labels,
        )
        val raichu = MoveQuery(learner = LearnerFilter(26, ways = Pick(setOf(MonLearnWay.EGG), setOf(MonLearnWay.MACHINE))))
        assertEquals("Lo aprende Raichu: huevo; no MT/MO", raichu.activeFilters(dex, 5, false, "Raichu").single().label)
        val phases = MoveQuery(phases = Pick(setOf(Phase.POST), setOf(Phase.TRADE, Phase.NONE))).activeFilters(dex, 5, true)
        assertEquals(listOf("Se consiguen en el juego", "Solo tras la historia", "Sin los de intercambio"), phases.map { it.label })
        // Quitar la ficha de "Cuándo" no toca "Se consigue en el juego", y al revés.
        val withPhases = MoveQuery(phases = Pick(setOf(Phase.POST), setOf(Phase.TRADE, Phase.NONE)))
        val chips = withPhases.activeFilters(dex, 5, true)
        assertEquals(Pick(setOf(Phase.POST), setOf(Phase.TRADE)), chips[0].remove(withPhases).phases)
        assertEquals(Pick(emptySet(), setOf(Phase.TRADE, Phase.NONE)), chips[1].remove(withPhases).phases)
        // "Lo aprende" sin marcar: el Pokémon queda elegido, pero no filtra ni sale ficha.
        assertTrue(MoveQuery(learner = LearnerFilter(445, learns = null)).activeFilters(dex, 5, false).isEmpty())
        val q = MoveQuery(types = Pick.of("fire"), against = listOf("water"))
        val chip = q.activeFilters(dex, 5, false).first { it.group == MoveFilterGroup.EFFECTIVENESS }
        assertEquals(MoveQuery(types = Pick.of("fire")), chip.remove(q))
        assertEquals(MoveQuery(types = Pick.of("fire")), MoveFilterGroup.EFFECTIVENESS.clear(q))
        val both = MoveQuery(effects = Pick(setOf(MoveEffect.PARALYSIS), setOf(MoveEffect.FLINCH, MoveEffect.BURN)))
        val labels2 = both.activeFilters(dex, 5, false)
        assertEquals(listOf("Paraliza", "No: quema ni hace retroceder"), labels2.map { it.label })
        assertEquals(MoveQuery(effects = Pick(no = setOf(MoveEffect.FLINCH, MoveEffect.BURN))), labels2[0].remove(both))
    }

    @Test
    fun simpleAttacks() {
        // 0.18.5, suyo: "ataques simples, es decir, ataques sin efectos secundarios, y/o de potencia fija".
        fun only(k: String) = move(k).onlyDamage
        fun fixed(k: String) = move(k).fixedPower
        listOf("tackle", "earthquake", "surf", "quick-attack", "double-kick", "bullet-seed", "return", "facade",
            "seismic-toss", "slash", "aerial-ace", "psyshock").forEach { assertTrue(it, only(it)) }
        // Efecto, estado, stats, cambiar, cargar o descansar, absorber, retroceso; y lo que Showdown hace aparte.
        listOf("close-combat", "scald", "thunderbolt", "u-turn", "hyper-beam", "solar-beam", "giga-drain", "brave-bird",
            "explosion", "knock-off", "thief", "outrage", "brick-break", "sucker-punch", "rapid-spin", "struggle",
            "false-swipe", "fake-out", "high-jump-kick").forEach { assertFalse(it, only(it)) }
        // Potencia fija: Terremoto y Surf sí (lo de bajo tierra no cuenta); de 2 a 5 golpes, según algo o daño fijo, no.
        listOf("tackle", "earthquake", "surf", "close-combat", "double-kick", "knock-off").forEach { assertTrue(it, fixed(it)) }
        listOf("bullet-seed", "return", "facade", "seismic-toss", "low-kick", "weather-ball", "hidden-power", "fissure",
            "magnitude").forEach { assertFalse(it, fixed(it)) }
        assertFalse(move("swords-dance").onlyDamage)
        assertFalse(move("swords-dance").fixedPower)
        // Los dos: Placaje sí; tachado "Solo el golpe", todos los demás (también los de estado: con + sin = el total).
        val simple = keys(MoveQuery(onlyDamage = true, fixedPower = true))
        assertTrue("tackle" in simple && "earthquake" in simple && "dragon-claw" in simple)
        assertFalse("bullet-seed" in simple || "close-combat" in simple)
        val more = keys(MoveQuery(onlyDamage = false))
        assertTrue("close-combat" in more && "swords-dance" in more && "tackle" !in more)
        assertEquals(keys(MoveQuery()).size, keys(MoveQuery(onlyDamage = true)).size + more.size)
        // Se guarda.
        val q = MoveQuery(onlyDamage = true, fixedPower = false)
        assertEquals(q.onlyDamage, StateCodec.decodeMoveQuery(StateCodec.encode(q)).onlyDamage)
        assertEquals(q.fixedPower, StateCodec.decodeMoveQuery(StateCodec.encode(q)).fixedPower)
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
        assertTrue("earthquake" in keys(MoveQuery(phases = Pick(no = setOf(Phase.POST)))))
        assertTrue("earthquake" !in keys(MoveQuery(phases = Pick(no = setOf(Phase.POST)), ways = Pick.of(LearnWay.MACHINE))))
        assertTrue("volt-tackle" !in keys(MoveQuery(phases = Pick(no = setOf(Phase.NONE)))))
        val byBadges = MoveQuery(sort = MoveSort.ACCESS).apply(moves, env)
        assertEquals(0, env.accessOf(byBadges.first()).best.badges)
        assertEquals(Phase.NONE, env.accessOf(byBadges.last()).best.phase)
    }
}
