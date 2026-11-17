package com.pokemetrics.app.model

import com.pokemetrics.app.model.TestDex.named
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Las zonas de Blanco y Perla y el buscador de zonas de entreno (0.16.0). */
class ZonesTest {
    private val dex = TestDex.dex
    private val white by lazy { TestDex.white() }
    private val pearl by lazy { TestDex.pearl() }
    private fun evsOf(mons: List<Mon>): (Int) -> List<Int>? {
        val byId = mons.associateBy { it.id }
        return { byId[it]?.evs }
    }
    private fun nameOf(mons: List<Mon>): (Int) -> String {
        val byId = mons.associateBy { it.id }
        return { byId[it]?.displayName ?: "?" }
    }

    private fun whiteViews(q: ZoneQuery, month: Int = 11, progress: Int? = null) =
        Zones.views(dex.zones("white"), true, q.moments(true, month), q.scenario(progress), evsOf(white))

    private fun pearlViews(q: ZoneQuery, progress: Int? = null) =
        Zones.views(dex.zones("pearl"), false, q.moments(false, 1), q.scenario(progress), evsOf(pearl))

    @Test
    fun everyTableSumsToOneHundred() {
        for (game in listOf("white", "pearl")) {
            val zones = dex.zones(game)
            assertTrue(game, zones.size > 60)
            assertEquals(game, zones.size, zones.map { it.title }.toSet().size)   // un nombre para cada una
            for (z in zones) for (m in z.methods) {
                assertNotNull(m.key, ZoneMethod.of(m.key))
                for (k in Zones.moments(game == "white")) for (national in listOf(false, true)) {
                    val sc = if (game == "white") ZoneScenario(season = Season.of(k)) else ZoneScenario(time = DayTime.of(k), national = national)
                    val t = ZoneTable.of(m, sc.toMap())
                    assertTrue("${z.title} ${m.key} $k: ${t.total}", t.total == 0 || t.total == 100)
                }
            }
        }
    }

    @Test
    fun route10InAutumnIsEightyAttackTwentyHp() {
        val v = whiteViews(ZoneQuery()).first { it.zone.title == "Ruta 10" && it.method == ZoneMethod.WALK }
        val names = v.table.encounters.associate { e -> white.first { it.id == e.mon }.name to e.pct }
        assertEquals(mapOf("Herdier" to 30, "Rufflet" to 30, "Bouffalant" to 20, "Throh" to 10, "Foongus" to 10), names)
        assertEquals(80, v.evs.only(1))
        assertEquals(20, v.evs.only(0))
        assertEquals(0, v.evs.mixed)
        // Herdier 2, Rufflet 1, Bouffalant 2: 0,3·2 + 0,3·1 + 0,2·2 = 1,3 de Ataque por combate.
        assertEquals(1.3, v.evs.perBattle(1), 1e-9)
        assertEquals(8, v.badges)
    }

    @Test
    fun route1DarkGrassNeedsSurf() {
        // La hierba oscura de la Ruta 1 está en la mitad oeste, por el agua (Bulbapedia).
        val v = whiteViews(ZoneQuery()).first { it.zone.title == "Ruta 1" && it.method == ZoneMethod.DARK_GRASS }
        assertEquals(6, v.badges)
        // Herdier (2 de Ataque), Watchog y Scraggy (1): un solo grupo, "100 % solo Ataque".
        assertEquals(listOf(listOf(0, 1, 0, 0, 0, 0) to 100), v.evs.profiles())
        // Scraggy, desde la Ruta 4 (3 medallas), no desde la Ruta 1.
        assertEquals(3, Progress.badgesFor(white.named("Scraggy").availability!!))
    }

    @Test
    fun watchogGivesOneAttackInWhite() {
        assertEquals(listOf(0, 1, 0, 0, 0, 0), white.named("Watchog").evs)
        assertEquals(listOf(0, 2, 0, 0, 0, 0), TestDex.gen(5).named("Watchog").evs)   // Negro 2/Blanco 2
    }

    @Test
    fun theFinderAsHeAskedForIt() {
        // "Tengo X medallas, quiero un sitio con un 80 % de solo Ataque y el 20 % de Velocidad."
        val q = ZoneQuery(
            evs = Pick(setOf(1, 5)),
            only = mapOf(1 to Bounds(80, 100), 5 to Bounds(20, 100)),
            season = null,
        )
        val all = q.apply(whiteViews(q), null, nameOf(white))
        assertTrue(all.isNotEmpty())
        for (v in all) {
            assertTrue(v.evs.only(1) >= 80 && v.evs.only(5) >= 20)
            assertFalse(v.zone.safari)
        }
        // Con 3 medallas, nada de lo que pide más que eso.
        val early = q.apply(whiteViews(q), 3, nameOf(white))
        assertTrue(early.all { (it.badges ?: 99) <= 3 })
        // Solo Ataque, de más a menos.
        val atk = ZoneQuery(evs = Pick(setOf(1)))
        val list = atk.apply(whiteViews(atk), null, nameOf(white))
        assertTrue(list.zipWithNext().all { (a, b) -> a.evs.useful(setOf(1)) >= b.evs.useful(setOf(1)) })
        // Tachar PS: nada que dé PS.
        val noHp = ZoneQuery(evs = Pick(setOf(1), setOf(0)))
        assertTrue(noHp.apply(whiteViews(noHp), null, nameOf(white)).all { it.evs.any(0) == 0 })
    }

    @Test
    fun seasonsAndTimesAreVariants() {
        // Ruta 7 de Blanco: en invierno, Cubchoo en lugar de Tranquill.
        val all = whiteViews(ZoneQuery(season = null)).filter { it.zone.title == "Ruta 7" && it.method == ZoneMethod.WALK }
        assertEquals(2, all.size)
        assertEquals("en invierno", all.first { "wi" in it.moments }.momentLabel)
        assertEquals("salvo en invierno", all.first { "sp" in it.moments }.momentLabel)
        // La de ahora (noviembre, otoño): una sola, sin etiqueta.
        val now = whiteViews(ZoneQuery()).filter { it.zone.title == "Ruta 7" && it.method == ZoneMethod.WALK }
        assertEquals(1, now.size)
        assertNull(now[0].momentLabel)
        assertEquals(Season.AUTUMN, Season.ofMonth(11))
        assertEquals(Season.SPRING, Season.ofMonth(1))
        assertEquals(Season.WINTER, Season.ofMonth(12))
        // Ruta 210 de Perla, hacia Pueblo Caelestis: de noche, Hoothoot y Noctowl.
        val r210 = pearlViews(ZoneQuery()).filter { it.zone.title == "Ruta 210 · oeste (hacia Pueblo Caelestis)" && it.method == ZoneMethod.WALK }
        val night = r210.first { "ni" in it.moments }
        assertEquals("de noche", night.momentLabel)
        assertTrue(night.table.mons.contains(pearl.named("Hoothoot").id))
        assertEquals(DayTime.NIGHT, DayTime.ofHour(23))
        assertEquals(DayTime.MORNING, DayTime.ofHour(4))
        assertEquals(DayTime.DAY, DayTime.ofHour(19))
    }

    @Test
    fun theGbaSlotOnlyAfterTheNationalDex() {
        val seviper = pearl.named("Seviper").id
        fun r210(q: ZoneQuery, progress: Int?) = pearlViews(q, progress)
            .filter { it.zone.title == "Ruta 210 · oeste (hacia Pueblo Caelestis)" && it.method == ZoneMethod.WALK }
        val withSapphire = ZoneQuery(gba = GbaGame.SAPPHIRE)
        assertTrue(r210(withSapphire, null).all { seviper in it.table.mons })
        assertTrue(r210(withSapphire, 8).none { seviper in it.table.mons })   // antes de la Nacional, no cuenta
        assertTrue(r210(ZoneQuery(), null).none { seviper in it.table.mons })
    }

    @Test
    fun dailySlotsAndSafari() {
        val garden = dex.zones("pearl").first { it.title == "Jardín Trofeo" }
        val walk = garden.methods.first { it.key == "walk" }
        val plain = ZoneTable.of(walk, ZoneScenario(time = DayTime.DAY, national = true).toMap())
        assertEquals(100, plain.total)
        assertTrue(plain.daily.isEmpty())
        val withDaily = ZoneTable.of(walk, ZoneScenario(time = DayTime.DAY, national = true, daily = true).toMap())
        assertEquals(100, withDaily.total)
        assertEquals(10, withDaily.daily.sumOf { it.pct })
        assertTrue(withDaily.daily.first().alts.size >= 10)
        // El Gran Pantano: Zona Safari, fuera con "Se puede entrenar" (lo pone pedir EVs desde la pantalla).
        val marsh = pearlViews(ZoneQuery()).filter { it.zone.safari }
        assertTrue(marsh.isNotEmpty())
        val q = ZoneQuery(evs = Pick(setOf(0))).forTraining()
        assertEquals(true, q.trainable)
        assertTrue(q.apply(pearlViews(q), null, nameOf(pearl)).none { it.zone.safari })
        val untrainable = ZoneQuery(trainable = false)
        assertTrue(untrainable.apply(pearlViews(untrainable), null, nameOf(pearl)).any { it.zone.safari })
    }

    @Test
    fun accessFollowsTheAdventure() {
        val z = dex.zones("white")
        assertEquals("Desde el principio", Zones.accessLabel(z.first { it.title == "Ruta 1" }.methods.first { it.key == "walk" }.order))
        // El Surf, en el Monte Tuerca; la Supercaña, tras la historia.
        val r1 = z.first { it.title == "Ruta 1" }
        assertEquals(240, r1.methods.first { it.key == "surf" }.order)
        assertNull(Zones.badges(r1.methods.first { it.key == "super-rod" }.order))
        // El Castillo Ancestral por debajo del sótano 1, tras la Torre Duodraco (7 medallas).
        assertEquals(7, Zones.badges(z.first { it.title == "Castillo Ancestral · sótanos 2 a 5" }.order))
        assertTrue(Zones.reachable(20, 0))
        assertFalse(Zones.reachable(290, 7))
        assertTrue(Zones.reachable(290, 8))
        assertFalse(Zones.reachable(400, 8))
        assertTrue(Zones.reachable(400, Progress.FINISHED))
    }

    @Test
    fun evTraining() {
        val atk2 = listOf(0, 2, 0, 0, 0, 0)
        assertEquals(atk2, EvTraining.battle(atk2, null, false, 5))
        assertEquals(listOf(0, 4, 0, 0, 0, 0), EvTraining.battle(atk2, EvTraining.MACHO_BRACE, false, 5))
        assertEquals(listOf(0, 8, 0, 0, 0, 0), EvTraining.battle(atk2, EvTraining.MACHO_BRACE, true, 5))
        // Brazal Recio + Pokérus: (2 + 4) × 2.
        assertEquals(listOf(0, 12, 0, 0, 0, 0), EvTraining.battle(atk2, "power-bracer", true, 5))
        // Pesa Recia (PS) con un Ataque: 4 de PS y 2 de Ataque; en la Gen 3 no existe.
        assertEquals(listOf(4, 2, 0, 0, 0, 0), EvTraining.battle(atk2, "power-weight", false, 4))
        assertEquals(atk2, EvTraining.battle(atk2, "power-weight", false, 3))
        // Topes: 255 por stat, 510 en total.
        assertEquals(listOf(0, 3, 0, 0, 0, 0), EvTraining.capped(listOf(0, 252, 0, 0, 0, 0), listOf(0, 10, 0, 0, 0, 0)))
        assertEquals(listOf(0, 2, 0, 0, 0, 0), EvTraining.capped(listOf(255, 253, 0, 0, 0, 0), listOf(0, 12, 0, 0, 0, 0)))
        // Vitaminas: hasta 100; plumas: de una en una; bayas: -10 (Gen 3-4: con más de 110, a 100).
        val v95 = listOf(0, 95, 0, 0, 0, 0)
        assertEquals(listOf(0, 5, 0, 0, 0, 0), EvTraining.item(v95, EvTraining.Kind.VITAMIN, 1, 5))
        assertEquals(List(6) { 0 }, EvTraining.item(listOf(0, 100, 0, 0, 0, 0), EvTraining.Kind.VITAMIN, 1, 5))
        assertEquals(listOf(0, 1, 0, 0, 0, 0), EvTraining.item(listOf(0, 120, 0, 0, 0, 0), EvTraining.Kind.WING, 1, 5))
        assertEquals(listOf(0, -10, 0, 0, 0, 0), EvTraining.item(listOf(0, 200, 0, 0, 0, 0), EvTraining.Kind.BERRY, 1, 5))
        assertEquals(listOf(0, -100, 0, 0, 0, 0), EvTraining.item(listOf(0, 200, 0, 0, 0, 0), EvTraining.Kind.BERRY, 1, 4))
        assertEquals(listOf(0, -4, 0, 0, 0, 0), EvTraining.item(listOf(0, 4, 0, 0, 0, 0), EvTraining.Kind.BERRY, 1, 5))
        // Apuntar y deshacer.
        val b = Build(id = 1, mon = 1, mine = true)
        val after = EvTraining.apply(b, listOf(0, 12, 0, 0, 0, 0), "Sandile")
        assertEquals(12, after.evs[1])
        assertEquals(1, after.evLog.size)
        assertEquals(b.evs, EvTraining.undo(after).evs)
        assertTrue(EvTraining.undo(after).evLog.isEmpty())
    }

    @Test
    fun evGoal() {
        // Su Scrafty: 252 PS y 252 Ataque (y 4 de Defensa).
        val goal = listOf(252, 252, 4, 0, 0, 0)
        assertTrue(EvTraining.goalValid(goal))
        assertFalse(EvTraining.goalValid(listOf(255, 255, 4, 0, 0, 0)))   // 514: más de 510
        assertFalse(EvTraining.goalValid(List(6) { 0 }))                    // nada puesto
        val evs = listOf(8, 137, 0, 0, 0, 20)
        assertEquals(listOf(244, 115, 4, 0, 0, 0), EvTraining.missing(evs, goal))
        assertEquals(listOf(0, 0, 0, 0, 0, 20), EvTraining.extra(evs, goal))   // la Velocidad no la quiere
        // Sandile con Brazal Recio (+5 At): bien; Purrloin (Velocidad): no lo quiere.
        assertEquals(EvTraining.Fit.GOOD, EvTraining.fit(evs, listOf(0, 5, 0, 0, 0, 0), goal))
        assertEquals(EvTraining.Fit.UNWANTED, EvTraining.fit(evs, listOf(0, 4, 0, 0, 0, 1), goal))
        // A 250 de Ataque, +5 se pasa; a 252, ya está (se pasa también); a 255, ya no suma.
        val near = listOf(0, 250, 0, 0, 0, 0)
        assertEquals(EvTraining.Fit.OVER, EvTraining.fit(near, listOf(0, 5, 0, 0, 0, 0), goal))
        assertEquals(EvTraining.Fit.GOOD, EvTraining.fit(near, listOf(0, 2, 0, 0, 0, 0), goal))
        assertEquals(EvTraining.Fit.NOTHING, EvTraining.fit(listOf(0, 255, 0, 0, 0, 0), listOf(0, 5, 0, 0, 0, 0), goal))
        assertEquals(listOf(1), EvTraining.reached(near, listOf(0, 252, 0, 0, 0, 0), goal))
        assertTrue(EvTraining.reached(listOf(0, 252, 0, 0, 0, 0), listOf(0, 255, 0, 0, 0, 0), goal).isEmpty())
        assertTrue(EvTraining.done(goal, goal))
        // Vitaminas y bayas con el objetivo: Más PS (le faltan PS), bien; Proteína, nada (ya tiene más de 100 de Ataque);
        // Carburante (Velocidad, que no quiere), no; la baya de Velocidad le quita lo que sobra (bien); la de Ataque,
        // lo que quiere (mal); la de Defensa, nada (está a 0).
        val hpUp = EvTraining.item(evs, EvTraining.Kind.VITAMIN, 0, 5)
        assertEquals(EvTraining.Fit.GOOD, EvTraining.itemFit(evs, hpUp, goal))
        assertEquals(EvTraining.Fit.NOTHING, EvTraining.itemFit(evs, EvTraining.item(evs, EvTraining.Kind.VITAMIN, 1, 5), goal))
        assertEquals(EvTraining.Fit.UNWANTED, EvTraining.itemFit(evs, EvTraining.item(evs, EvTraining.Kind.VITAMIN, 5, 5), goal))
        assertEquals(EvTraining.Fit.GOOD, EvTraining.itemFit(evs, EvTraining.item(evs, EvTraining.Kind.BERRY, 5, 5), goal))
        assertEquals(EvTraining.Fit.LOSES, EvTraining.itemFit(evs, EvTraining.item(evs, EvTraining.Kind.BERRY, 1, 5), goal))
        assertEquals(EvTraining.Fit.NOTHING, EvTraining.itemFit(evs, EvTraining.item(evs, EvTraining.Kind.BERRY, 3, 5), goal))
        assertNull(EvTraining.itemFit(evs, hpUp, null))
        // Los botones: primero los que le van bien, al final los que no suman.
        assertEquals(
            listOf(EvTraining.Fit.GOOD, null, EvTraining.Fit.OVER, EvTraining.Fit.UNWANTED, EvTraining.Fit.NOTHING),
            listOf(EvTraining.Fit.NOTHING, EvTraining.Fit.UNWANTED, null, EvTraining.Fit.GOOD, EvTraining.Fit.OVER).sortedBy(EvTraining::fitRank),
        )
        // El build al que va: el de Scrafty sirve para un Scraggy (su familia); el de Garchomp, no; los tuyos, tampoco.
        val scraggy = Build(id = 1, mon = 559, mine = true)
        val scrafty = Build(id = 2, mon = 560, evs = goal)
        val garchomp = Build(id = 3, mon = 445, evs = listOf(0, 252, 0, 0, 4, 252))
        val other = Build(id = 4, mon = 560, mine = true, evs = goal)
        assertEquals(listOf(scrafty), EvTraining.goalSources(scraggy, listOf(scraggy, scrafty, garchomp, other), white))
        // Se guarda; uno que no vale se lee sin objetivo.
        val b = scraggy.copy(evGoal = goal)
        assertEquals(listOf(b), StateCodec.decodeBuilds(StateCodec.encodeBuilds(listOf(b))))
        assertNull(StateCodec.decodeBuilds("""[{"id":3,"mon":25,"evGoal":[255,255,255,0,0,0]}]""").single().evGoal)
    }

    @Test
    fun savedAndRestored() {
        val q = ZoneQuery(
            text = "ruta", methods = Pick(setOf(ZoneMethod.WALK), setOf(ZoneMethod.SURF)), season = null, time = "ni",
            gba = GbaGame.SAPPHIRE, radar = true, evs = Pick(setOf(1, 5), setOf(0)),
            only = mapOf(1 to Bounds(80, 100)), useful = Bounds(50, 100), levels = Bounds(10, 30), mon = 25, monIn = true,
            sort = ZoneSort.PER_BATTLE, desc = true,
        )
        assertEquals(q, StateCodec.decodeZoneQuery(StateCodec.encode(q)))
        assertEquals(ZoneQuery(), StateCodec.decodeZoneQuery(StateCodec.encode(ZoneQuery())))
        assertEquals(ZoneQuery(), StateCodec.decodeZoneQuery("{basura"))
        val b = Build(
            id = 7, mon = 559, mine = true, nick = "Cría 1", pokerus = true, trainZone = "white|Ruta 10|walk",
            evLog = listOf(EvStep(listOf(0, 2, 0, 0, 0, 0), "Herdier")),
        )
        assertEquals(listOf(b), StateCodec.decodeBuilds(StateCodec.encodeBuilds(listOf(b))))
        // Los de antes (sin lo nuevo) se leen igual: builds, no suyos.
        val old = """[{"id":3,"mon":25,"evs":[0,0,0,0,0,0]}]"""
        assertFalse(StateCodec.decodeBuilds(old).single().mine)
        assertEquals(ZoneRef("white", "Ruta 10", "walk"), ZoneRef.decode("white|Ruta 10|walk"))
    }
}
