package com.pokemetrics.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** El modo defensa y la página de cada tipo (0.9.0). */
class TypeFactsTest {
    private val dex = TestDex.dex
    private fun t(k: String) = dex.type(k)
    private fun keys(types: List<PokeType>) = types.map { it.key }.toSet()

    @Test
    fun timesText() {
        assertEquals("×0", timesText(0))
        assertEquals("×¼", timesText(25))
        assertEquals("×½", timesText(50))
        assertEquals("×4", timesText(400))
        assertEquals("×1,25", timesText(125))
        assertEquals("×2,5", timesText(250))
        assertEquals("×0,75", timesText(75))
    }

    @Test
    fun defense() {
        val steel = Defense(dex, 5, listOf(t("steel")))
        assertEquals(setOf("poison"), keys(steel.immune))
        assertEquals(11, steel.resisted.size) // hasta la Gen 5, también Fantasma y Siniestro
        assertEquals(setOf("fire", "fighting", "ground"), keys(steel.weak))
        // Agua/Tierra (Swampert): solo Planta, ×4.
        val swampert = Defense(dex, 5, listOf(t("water"), t("ground")))
        assertEquals(setOf("grass"), keys(swampert.weak))
        assertEquals(400, swampert.times["grass"])
        assertEquals(400 to listOf(t("grass")), swampert.groups.first())
        val mons = TestDex.gen(5)
        assertTrue(swampert.pokemon(mons).any { it.number == 260 })
        assertTrue(swampert.pokemon(mons).none { it.number == 258 }) // Mudkip es solo Agua
        // La Gen 1: Acero no existe, y Fantasma no le hace nada a Psíquico.
        assertEquals(0, Defense(dex, 1, listOf(t("psychic"))).times["ghost"])
        assertFalse(Defense(dex, 1, listOf(t("normal"))).times.containsKey("steel"))
    }

    @Test
    fun partners() {
        val mons = TestDex.gen(5)
        val normal = Defense(dex, 5, listOf(t("normal"))).partners(mons)
        assertEquals(16, normal.size)
        // Ordenados de menos a más debilidades.
        assertTrue(normal.zipWithNext().all { (a, b) -> a.weak <= b.weak })
        val ghost = normal.first { it.type.key == "ghost" }
        assertEquals(setOf("fighting"), keys(ghost.lost))
        assertEquals(3, ghost.immune) // Normal, Lucha y Fantasma
        assertTrue(ghost.pokemon == 0) // ningún Normal/Fantasma hasta la Gen 5
        assertTrue(Defense(dex, 5, listOf(t("water"), t("ground"))).partners(mons).isEmpty())
    }

    @Test
    fun typePage() {
        val ghost5 = TypeFacts(dex, 5, t("ghost"))
        assertEquals(1, ghost5.otherGen)
        assertTrue(ghost5.attackDiffs.any { it.other.key == "psychic" && it.here == 200 && it.there == 0 })
        val ice1 = TypeFacts(dex, 1, t("ice"))
        assertTrue(ice1.attackDiffs.any { it.other.key == "fire" && it.here == 100 && it.there == 50 })
        val bug1 = TypeFacts(dex, 1, t("bug"))
        assertTrue(bug1.attackDiffs.any { it.other.key == "poison" && it.here == 200 && it.there == 50 })
        assertTrue(bug1.defenseDiffs.any { it.other.key == "poison" && it.here == 200 && it.there == 100 })
        val steel5 = TypeFacts(dex, 5, t("steel"))
        assertFalse(steel5.inOther)
        assertFalse(TypeFacts(dex, 1, t("steel")).exists)
        // Al atacar: Lucha ×2 contra Normal, Roca, Acero, Hielo y Siniestro; ×0 contra Fantasma.
        val fighting = TypeFacts(dex, 5, t("fighting")).attack.toMap()
        assertEquals(setOf("normal", "rock", "steel", "ice", "dark"), keys(fighting.getValue(200)))
        assertEquals(setOf("ghost"), keys(fighting.getValue(0)))
    }

    @Test
    fun lore() {
        assertTrue("No se puede quemar." in TypeLore.notes("fire", 5))
        assertTrue(TypeLore.notes("fire", 3).first().startsWith("Sus ataques son especiales"))
        assertTrue(TypeLore.notes("ghost", 2).first().startsWith("Sus ataques son físicos"))
        assertTrue(TypeLore.notes("fire", 5).none { it.startsWith("Sus ataques son") })
        assertTrue(TypeLore.notes("flying", 5).any { "Antiaéreo" in it })
        assertTrue(TypeLore.notes("flying", 4).none { "Antiaéreo" in it })
        assertTrue(TypeLore.notes("electric", 1).any { "no lo paralizan" in it })
        assertEquals(0.0, TypeLore.defensive("levitate", 5).single().factor)
        assertTrue(TypeLore.defensive("storm-drain", 4).isEmpty()) // en la Gen 4 solo atrae
        assertEquals(0.0, TypeLore.defensive("storm-drain", 5).single().factor)
        assertEquals(setOf("fire", "ice"), TypeLore.defensive("thick-fat", 5).map { it.type }.toSet())
        assertTrue(TypeLore.defensive("filter", 3).isEmpty())
        // Todas las habilidades curadas existen y en su generación.
        for (type in dex.types) for (g in 3..5) for (a in TypeLore.abilities(type.key, g)) {
            val ab = dex.abilitiesIn(g).firstOrNull { it.k == a.ability }
            assertTrue("${a.ability} gen $g", ab != null)
        }
    }
}
