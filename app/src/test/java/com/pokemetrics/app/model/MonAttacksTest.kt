package com.pokemetrics.app.model

import com.pokemetrics.app.model.TestDex.named
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** La cobertura con un Pokémon (0.11.0): los tipos con los que puede hacer daño, y no recomendar algunos. */
class MonAttacksTest {
    private val dex = TestDex.dex
    private val ls = TestDex.learnsets
    private val mons = TestDex.white(starter = "tepig")
    private val game = MoveAccessCalc.computeAll(ls, dex.games.getValue(GameContext.WHITE), mons)
    private val species = mons.filter { !it.isForm }.associateBy { it.number }

    private fun attacks(name: String, inGame: Boolean = false, hp: Boolean = false): Map<String, List<TypedAttack>> =
        MonAttacks.of(MonLearn.routesOf(mons.named(name), species, ls, 11, dex, game), dex, 5, inGame, hp)

    private fun move(key: String) = dex.movesIn(5).first { it.key == key }

    @Test
    fun onlyMovesWhoseDamageDependsOnTheirType() {
        assertTrue(MonAttacks.counts(move("thunderbolt")))
        assertTrue(MonAttacks.counts(move("pin-missile"))) // 14 de potencia: cuenta igual
        assertTrue(MonAttacks.counts(move("low-kick"))) // potencia variable: cuenta
        assertFalse(MonAttacks.counts(move("seismic-toss"))) // daño fijo
        assertFalse(MonAttacks.counts(move("dragon-rage")))
        assertFalse(MonAttacks.counts(move("super-fang")))
        assertFalse(MonAttacks.counts(move("counter")))
        assertFalse(MonAttacks.counts(move("fissure"))) // fulminante
        assertFalse(MonAttacks.counts(move("toxic"))) // de estado
        assertFalse(MonAttacks.counts(move("hidden-power"))) // va aparte
    }

    @Test
    fun ferrothornTypes() {
        val a = attacks("Ferrothorn")
        // Latigazo (Nv. 40) es lo más potente de Planta; Pin Misil, de Bicho; no tiene ataques de Agua ni de Fuego.
        assertEquals("power-whip", a.getValue("grass").first().move.key)
        assertTrue("bug" in a)
        assertFalse("water" in a)
        assertFalse("fire" in a)
        // Con Poder Oculto: todos los tipos menos Normal (y Normal por Explosión).
        val hp = attacks("Ferrothorn", hp = true)
        assertEquals(dex.typesIn(5).map { it.key }.toSet(), hp.keys)
    }

    @Test
    fun withoutTradesDropsWhatNeedsAFatherFromOutside() {
        // Scrafty: Puño Hielo es huevo y su padre no se consigue sin intercambios en Blanco.
        val all = attacks("Scrafty")
        val inGame = attacks("Scrafty", inGame = true)
        assertTrue(inGame.keys.all { it in all.keys })
        assertTrue(all.getValue("fire").any { it.route.way == MonLearnWay.EGG })
        for ((_, l) in inGame) assertTrue(l.all { it.route.inGame })
    }

    @Test
    fun suggestionsOnlyAmongAllowedAndNotExcluded() {
        val c = Coverage(dex, 5, setOf("grass"))
        val allowed = attacks("Ferrothorn").keys
        val s = c.suggestions(mons, allowed = allowed, excluded = setOf("electric"))
        assertTrue(s.isNotEmpty())
        assertTrue(s.all { it.type.key in allowed && it.type.key != "electric" && it.type.key != "grass" })
        // Sin restricciones, Electricidad y Agua pueden salir.
        val free = c.suggestions(mons).map { it.type.key }
        assertTrue("electric" in free && "water" in free)
    }
}

/** Los tipos dobles en la calculadora (0.12.0). */
class TypeComboTest {
    private val dex = TestDex.dex
    private val mons = TestDex.white(starter = "tepig").filter { !it.isForm }

    @Test
    fun allCombos() {
        assertEquals(153, TypeCombo.all(dex, 5).size)
        assertEquals(120, TypeCombo.all(dex, 1).size)
        val swampert = TypeCombo.of(listOf(dex.type("ground"), dex.type("water")))
        assertEquals("ground/water", swampert.key)
        assertEquals("Tierra/Agua", swampert.name)
    }

    @Test
    fun coverageAgainstCombos() {
        val c = Coverage(dex, 5, setOf("grass"))
        val waterGround = TypeCombo.of(listOf(dex.type("water"), dex.type("ground")))
        assertEquals(400, c.against(waterGround))
        val groups = c.comboGroups(TypeCombo.all(dex, 5))
        assertEquals(153, groups.values.sumOf { it.size })
        assertTrue(waterGround in groups.getValue(Hit.SUPER))
        // Contando combinaciones, Fuego tras Planta: lo mejor gana más combinaciones que tipos.
        val combos = mons.map { TypeCombo.of(it.types) }.distinctBy { it.key }
        val s = c.suggestions(mons, combos = combos)
        assertTrue(s.first().byCombos && s.first().newSuperCombos.isNotEmpty())
        assertTrue(s.zipWithNext().all { (a, b) -> a.gained >= b.gained })
    }

    @Test
    fun typePageCombos() {
        val fire = TypeFacts(dex, 5, dex.type("fire"))
        val groups = fire.comboAttack(mons)
        val x4 = groups.first { it.first == 400 }.second
        // Fuego da ×4 a Bicho/Acero (Scizor, Forretress...) y a Planta/Bicho, entre otras.
        assertTrue(x4.any { it.first.key == "bug/steel" && it.second > 0 })
        assertTrue(groups.first { it.first == 25 }.second.any { it.first.key == "water/dragon" || it.first.key == "rock/dragon" || it.first.key == "fire/dragon" || it.first.key.contains("dragon") })
    }
}
