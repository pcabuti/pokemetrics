package com.pokemetrics.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Los filtros de las habilidades (0.8.0). */
class AbilityQueryTest {
    private val dex = TestDex.dex
    private val white by lazy { AbilityIndex.build(dex, 5, TestDex.white(), hasGame = true) }
    private val gen4 by lazy { AbilityIndex.build(dex, 4, TestDex.gen(4), hasGame = false) }

    private fun keys(q: AbilityQuery, index: Map<Int, AbilityInfo>, gen: Int = 5): Set<String> =
        q.apply(dex.abilitiesIn(gen), index).map { it.k }.toSet()

    private fun info(index: Map<Int, AbilityInfo>, key: String) = index.values.first { it.ability.k == key }

    @Test
    fun everyAbilityIsDescribed() {
        // Todas las que hacen algo en combate tienen al menos un "qué hace" en la Gen 5.
        val none = white.values.filter { it.effects.isEmpty() }.map { it.ability.k }.toSet()
        assertEquals(setOf("illuminate", "run-away", "heavy-metal", "light-metal"), none)
    }

    @Test
    fun effectsByGeneration() {
        assertEquals(setOf("drizzle", "drought", "sand-stream", "snow-warning"), keys(AbilityQuery(effects = Pick.of(AbilityEffect.WEATHER_SET)), white))
        // Pararrayos: inmunidad desde la Gen 5; antes solo atraía los ataques en los dobles.
        assertTrue(AbilityEffect.IMMUNE in info(white, "lightning-rod").effects)
        assertFalse(AbilityEffect.IMMUNE in info(gen4, "lightning-rod").effects)
        assertTrue(AbilityEffect.DOUBLES in info(gen4, "lightning-rod").effects)
        // Hedor: hace retroceder desde la Gen 5.
        assertTrue(info(gen4, "stench").effects.isEmpty())
        // Lo marcado suma; lo tachado quita.
        val q = AbilityQuery(effects = Pick(setOf(AbilityEffect.IMMUNE), setOf(AbilityEffect.HEAL)))
        val found = keys(q, white)
        assertTrue("levitate" in found && "flash-fire" in found)
        assertFalse("water-absorb" in found) // recupera PS
    }

    @Test
    fun holders() {
        val levitate = info(white, "levitate")
        assertTrue(levitate.count > 20)
        assertTrue("ghost" in levitate.types)
        assertEquals(setOf(AbilitySlot.NORMAL), levitate.slots)
        // Solo como oculta: Cálculo Final (Magnemite, Staryu, Porygon, Elgyem...).
        val hiddenOnly = keys(AbilityQuery(slots = Pick(setOf(AbilitySlot.HIDDEN), setOf(AbilitySlot.NORMAL))), white)
        assertTrue("analytic" in hiddenOnly)
        assertFalse("levitate" in hiddenOnly)
        // De una sola familia: Multitipo (Arceus).
        assertTrue("multitype" in keys(AbilityQuery(oneFamily = true), white))
        assertFalse("levitate" in keys(AbilityQuery(oneFamily = true), white))
        // Que no la tenga ningún Fantasma.
        assertFalse("levitate" in keys(AbilityQuery(types = Pick(no = setOf("ghost"))), white))
        assertTrue("drizzle" in keys(AbilityQuery(count = Bounds(1, 3)), white))
    }

    @Test
    fun inWhite() {
        // Multitipo: solo Arceus, de evento. Espesura: Snivy, desde el principio.
        assertEquals(Phase.NONE, info(white, "multitype").access!!.phase)
        assertEquals(Phase.PRE, info(white, "overgrow").access!!.phase)
        val obtainable = keys(AbilityQuery(phases = Pick(no = setOf(Phase.NONE))), white)
        assertTrue("overgrow" in obtainable)
        assertFalse("multitype" in obtainable)
        // Modo Daruma: los de las estatuas, en su forma (como habilidad normal).
        assertTrue("zen-mode" in obtainable)
        assertTrue(keys(AbilityQuery(progress = 0), white).isNotEmpty())
        assertFalse("multitype" in keys(AbilityQuery(progress = Progress.FINISHED), white))
        // Sin juego no hay acceso.
        assertEquals(null, info(gen4, "overgrow").access)
    }

    @Test
    fun chipsAndSaving() {
        val q = AbilityQuery(
            progress = 3,
            phases = Pick(no = setOf(Phase.NONE)),
            slots = Pick(no = setOf(AbilitySlot.HIDDEN)),
            types = Pick(setOf("fire")),
            count = Bounds(2, 9),
            oneFamily = false,
            effects = Pick(setOf(AbilityEffect.WEATHER_SET, AbilityEffect.ON_ENTRY), setOf(AbilityEffect.DRAWBACK)),
            gens = Pick(no = setOf(3)),
        )
        val labels = q.activeFilters(dex, 5, hasGame = true).map { it.label }
        assertEquals(
            listOf(
                "Con 3 medallas", "Se consiguen en el juego", "Nunca como oculta", "La tiene uno de tipo Fuego",
                "La tienen 2–9", "De varias familias", "Pone un clima o al entrar en combate", "No: le perjudica",
                "Sin la Gen 3",
            ),
            labels,
        )
        assertEquals(q, StateCodec.decodeAbilityQuery(StateCodec.encode(q)))
        assertEquals(AbilityQuery(), StateCodec.decodeAbilityQuery("basura"))
    }
}
