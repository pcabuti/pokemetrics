package com.pokemetrics.app.model

import com.pokemetrics.app.model.TestDex.named
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverageTest {
    private val dex = TestDex.dex
    private val gen5 = TestDex.gen(5).filter { !it.isForm }

    private fun names(types: List<PokeType>) = types.map { it.key }

    @Test
    fun groupsByTheBestMultiplier() {
        val c = Coverage(dex, 5, setOf("ground", "ice"))
        // Terremoto + Rayo Hielo: casi todo; lo que queda resistiendo, nada (Bicho le llega normal con Hielo).
        assertEquals(emptyList<String>(), names(c.groups.getValue(Hit.IMMUNE)))
        assertEquals(emptyList<String>(), names(c.groups.getValue(Hit.RESISTED)))
        assertEquals(Hit.SUPER, c.hit(dex.type("flying")))
        assertEquals(listOf("ice"), names(c.bestAttackers(dex.type("flying"))))
        assertEquals(17, Hit.entries.sumOf { c.groups.getValue(it).size })
        // Sin ataques, todo normal.
        assertTrue(Coverage(dex, 5, emptySet()).types.all { Coverage(dex, 5, emptySet()).hit(it) == Hit.NEUTRAL })
    }

    @Test
    fun generationOneHasItsOwnChart() {
        val c = Coverage(dex, 1, setOf("ghost"))
        assertEquals(15, c.types.size) // sin Siniestro ni Acero
        assertEquals(Hit.IMMUNE, c.hit(dex.type("psychic"))) // el famoso fallo de la Gen 1
        assertEquals(Hit.SUPER, Coverage(dex, 5, setOf("ghost")).hit(dex.type("psychic")))
    }

    @Test
    fun againstRealPokemonMultipliesBothTypes() {
        val charizard = gen5.named("Charizard")
        assertEquals(400, Coverage(dex, 5, setOf("rock")).against(charizard.types))
        assertEquals(400, Coverage(dex, 5, setOf("rock", "normal")).against(charizard.types))
        val counts = Coverage(dex, 5, setOf("normal")).pokemon(gen5)
        assertEquals(gen5.size, counts.values.sum())
        assertEquals(0, counts.getValue(Hit.SUPER)) // Normal no es superefectivo contra nadie
        // Los que paran Normal: primero los inmunes (Fantasma).
        val walls = Coverage(dex, 5, setOf("normal")).walls(gen5)
        assertTrue(dex.type("ghost") in walls.first().types)
        assertEquals(counts.getValue(Hit.RESISTED) + counts.getValue(Hit.IMMUNE), walls.size)
    }

    @Test
    fun suggestsTheTypeThatAddsTheMostAndTiesTogether() {
        // Sin nada: Tierra (5 superefectivos y solo 3 bloqueos) gana a Lucha (5, pero 5 bloqueos).
        val first = Coverage(dex, 5, emptySet()).suggestions(gen5)
        assertEquals(listOf("ground"), first.best().map { it.type.key })
        assertEquals(setOf("fire", "electric", "poison", "rock", "steel"), first.first().newSuper.map { it.key }.toSet())
        // Con Tierra: Hielo (Planta, Tierra, Volador, Dragón; y ya nadie le resiste).
        val second = Coverage(dex, 5, setOf("ground")).suggestions(gen5)
        assertEquals(listOf("ice"), second.best().map { it.type.key })
        assertEquals(4, second.first().newSuper.size)
        assertEquals(0, second.first().blockedAfter)
        assertEquals(setOf("grass", "bug", "flying"), second.first().unblocked.map { it.key }.toSet())
        // Empates: todos los que mejoran igual van juntos, y ninguno de fuera mejora igual.
        for (attackers in listOf(setOf("water"), setOf("ground", "ice"), setOf("electric", "ice"))) {
            val all = Coverage(dex, 5, attackers).suggestions(gen5)
            val best = all.best()
            assertTrue(best.isNotEmpty() && best.all { it.sameAs(all.first()) })
            assertTrue(all.drop(best.size).none { it.sameAs(all.first()) })
        }
        // Con todos los tipos ya puestos, no queda nada que sugerir.
        assertTrue(Coverage(dex, 5, dex.typesIn(5).map { it.key }.toSet()).suggestions(gen5).isEmpty())
    }
}
