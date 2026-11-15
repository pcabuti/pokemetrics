package com.pokemetrics.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cómo funciona cada habilidad, por generación (0.15.0): de Showdown, traducido a mano. */
class AbilityHowTest {
    private val dex = TestDex.dex
    private fun ability(key: String) = dex.json.abilities.values.first { it.k == key }

    @Test
    fun everyAbilityExplainedInEveryGeneration() {
        for (a in dex.json.abilities.values) {
            for (g in maxOf(3, a.g)..MAX_GEN) assertNotNull("${a.n} gen $g", a.howIn(g))
            assertNull(a.howIn(2))
        }
    }

    @Test
    fun theNumbersOfEachGeneration() {
        // Electricidad Estática: 1/3 en la Gen 3, 30 % desde la 4; hasta la 4, solo si le quitan PS.
        val static = ability("static")
        assertTrue(static.howIn(3)!!.startsWith("1/3"))
        assertTrue(static.howIn(4)!!.startsWith("30 %") && "No pasa si" in static.howIn(4)!!)
        assertTrue("No pasa si" !in static.howIn(5)!!)
        // Pararrayos: inmunidad y At. Esp. desde la 5.
        assertTrue("inmune" !in ability("lightning-rod").howIn(4)!!)
        assertTrue("Ataque Especial sube 1 nivel" in ability("lightning-rod").howIn(5)!!)
        // Sebo: en la Gen 4, la potencia; en la 3 y la 5, el stat de ataque del rival.
        assertTrue("potencia" in ability("thick-fat").howIn(4)!!)
        assertTrue("Ataque Especial" in ability("thick-fat").howIn(3)!!)
        // Lo que Showdown no explica (sin uso en combate): curado.
        assertEquals("En combate no hace nada.", ability("illuminate").howIn(4))
        assertTrue("10 %" in ability("stench").howIn(5)!!)
        assertTrue("huir" in ability("run-away").howIn(4)!!)
    }

    @Test
    fun outOfBattle() {
        assertTrue("10 %" in ability("pickup").fieldIn(4)!!)
        assertTrue("50 %" in ability("synchronize").fieldIn(4)!!)
        assertTrue("Esmeralda" in ability("synchronize").fieldIn(3)!!)
        assertTrue("Esmeralda" !in ability("synchronize").fieldIn(5)!!)
        assertNull(ability("honey-gather").fieldIn(3))
        assertNull(ability("blaze").fieldIn(5))
    }

    @Test
    fun longListsOfAbilitiesAsChips() {
        // Rompemoldes: las habilidades que no cuentan, en fichas que se tocan (no un párrafo de 50 nombres).
        val blocks = HowText.of(dex, 5).parse(ability("mold-breaker").howIn(5)!!)
        val names = blocks.filterIsInstance<HowBlock.Names>().single()
        assertTrue(names.items.size > 40 && names.items.all { it.target is HowLink.AbilityRef })
        // Se cuentan en la prueba de que nada se pierde; aquí, que lista y frase siguen juntas.
        assertTrue(blocks.size > 1)
        // Y en todas: listas de movimientos o de habilidades, nunca mezcladas.
        for (a in dex.json.abilities.values) for (n in a.how) {
            HowText.of(dex, n.to).parse(n.text).filterIsInstance<HowBlock.Names>().forEach { b ->
                assertTrue(a.n, b.items.map { it.target::class }.distinct().size == 1)
            }
        }
    }

    @Test
    fun concepts() {
        assertEquals(setOf("par"), ability("static").mechanics.keys)
        assertEquals(5, ability("stench").mechanics["flinch"]) // hace retroceder desde la 5
        assertNotNull(dex.mechanic("ground", 4))
    }
}
