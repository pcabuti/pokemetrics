package com.pokemetrics.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La tabla "Cuándo y de dónde" de los filtros (0.16.5): las fases y la Pokédex
 * regional son cosas distintas. Ni en Blanco ni en Perla sale nada de fuera de
 * la región antes de la Pokédex Nacional (tras la historia): Bulbapedia
 * ("Generation V": nada de antes hasta la Nacional) y StrategyWiki (Diamante y
 * Perla: nada de fuera de Sinnoh hasta la Nacional).
 */
class PhaseSplitTest {
    private val white = TestDex.white()
    private val pearl = TestDex.pearl()

    @Test
    fun nothingFromOutsideDuringTheStory() {
        assertEquals(0, PhaseSplit.of(white).count(Phase.PRE, false))
        assertEquals(0, PhaseSplit.of(pearl).count(Phase.PRE, false))
    }

    @Test
    fun theRegionalDexIsNotTheSameAsDuringTheStory() {
        val w = PhaseSplit.of(white)
        assertEquals(156, w.total(true))
        assertEquals(649 - 156, w.total(false))
        // De Teselia, pero no de la aventura: Kyurem (tras la historia), los de Negro e intercambio,
        // y los de evento (Victini, Zorua, Zoroark, Keldeo, Meloetta, Genesect).
        assertEquals(1, w.count(Phase.POST, true))
        assertEquals(6, w.count(Phase.NONE, true))
        assertTrue(w.count(Phase.TRADE, true) > 0)
        val p = PhaseSplit.of(pearl)
        assertEquals(151, p.total(true))
        assertEquals(493 - 151, p.total(false))
        // De Sinnoh y tras la historia: Mr. Mime y Mime Jr.; que no está: Manaphy.
        assertEquals(2, p.count(Phase.POST, true))
        assertEquals(1, p.count(Phase.NONE, true))
    }

    @Test
    fun aCellOfTheTable() {
        val q = Query(progress = 3).toggleCell(Phase.POST, true)
        assertTrue(q.isCell(Phase.POST, true))
        assertFalse(q.isCell(Phase.POST, false))
        assertNull("Tras la historia no va con medallas", q.progress)
        assertEquals(listOf("Kyurem"), white.filter { q.matches(it) }.map { it.name })
        // Otra vez: se quita.
        val off = q.toggleCell(Phase.POST, true)
        assertTrue(off.phases.isEmpty)
        assertNull(off.regional)
        // Las que no están, de fuera: lo mismo que cuenta la tabla.
        val none = Query().toggleCell(Phase.NONE, false)
        assertEquals(Mark.OUT, none.phases.obtainable())
        assertEquals(PhaseSplit.of(white).count(Phase.NONE, false), white.count { none.matches(it) })
        // Con medallas, la casilla de la aventura las deja.
        assertEquals(3, Query(progress = 3).toggleCell(Phase.PRE, true).progress)
    }
}
