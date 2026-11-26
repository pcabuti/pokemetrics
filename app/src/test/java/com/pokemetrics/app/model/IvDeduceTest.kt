package com.pokemetrics.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lo que dicen de los IV los stats, la característica y el juez (0.20.0), con un Ferroseed (44/50/91/24/86/10). */
class IvDeduceTest {
    private val ferroseed = listOf(44, 50, 91, 24, 86, 10)
    private val all = BooleanArray(32) { true }

    private fun ivs(a: BooleanArray) = (0..31).filter { a[it] }

    @Test
    fun theStatsAtLevelOne() {
        // Plácida (+Df, −Vel): a nivel 1, su Df es 7 con IV 18 o más y 6 con menos; sus PS, 12 con IV 12 o más.
        assertEquals(6, IvDeduce.stat(2, 91, 17, 1, Nature.RELAXED))
        assertEquals(7, IvDeduce.stat(2, 91, 18, 1, Nature.RELAXED))
        assertEquals(11, IvDeduce.stat(0, 44, 11, 1, Nature.RELAXED))
        assertEquals(12, IvDeduce.stat(0, 44, 12, 1, Nature.RELAXED))
        val low = IvDeduce.possible(ferroseed, Nature.RELAXED, ChildSeen(1, mapOf(2 to 6, 0 to 12)))
        assertEquals((0..17).toList(), ivs(low[2]))
        assertEquals((12..31).toList(), ivs(low[0]))
        assertEquals(false, IvDeduce.status(low[2], IvRange.PERFECT))
        assertNull(IvDeduce.status(low[0], IvRange.PERFECT))
        assertEquals("0-17", IvDeduce.describe(low[2]))
        // Lo que no se apunta, todo posible.
        assertEquals(32, ivs(low[4]).size)
        // Un stat imposible con esa naturaleza: no cuadra.
        assertTrue(IvDeduce.contradiction(IvDeduce.possible(ferroseed, Nature.RELAXED, ChildSeen(1, mapOf(2 to 9)))))
        // Sin naturaleza, vale con cualquiera.
        assertFalse(IvDeduce.contradiction(IvDeduce.possible(ferroseed, null, ChildSeen(1, mapOf(2 to 7)))))
    }

    @Test
    fun theCharacteristic() {
        assertEquals("Buen fajador", Characteristic(2, 1).text)
        assertEquals("Le encanta comer", Characteristic(0, 0).text)
        assertEquals("Huye rápido", Characteristic(5, 4).text)
        assertEquals(30, Characteristic.ALL.size)
        assertEquals(30, Characteristic.ALL.map { it.text }.distinct().size)
        // "Buen fajador" (Df, resto 1) y Df 7 a nivel 1 (IV 18 o más): Df 21, 26 o 31; los demás, no más que ella.
        val p = IvDeduce.possible(ferroseed, Nature.RELAXED, ChildSeen(1, mapOf(2 to 7), Characteristic(2, 1)))
        assertEquals(listOf(21, 26, 31), ivs(p[2]))
        assertEquals("21, 26 o 31", IvDeduce.describe(p[2]))
        assertEquals((0..31).toList(), ivs(p[0]))
        // "Duerme mucho" (PS, resto 2): ningún 31.
        val sleepy = IvDeduce.possible(ferroseed, Nature.RELAXED, ChildSeen(characteristic = Characteristic(0, 2)))
        for (s in 0 until 6) assertEquals(false, IvDeduce.status(sleepy[s], IvRange.PERFECT))
        assertEquals((2..27 step 5).toList(), ivs(sleepy[0]))
        assertEquals((0..27).toList(), ivs(sleepy[2]))
    }

    @Test
    fun theJudge() {
        // Nombra su Defensa, «inmejorable»: Df 31 y los demás menos.
        val df = IvDeduce.possible(ferroseed, Nature.RELAXED, ChildSeen(judge = JudgeSaid(setOf(2), 3)))
        assertEquals(listOf(31), ivs(df[2]))
        assertEquals((0..30).toList(), ivs(df[4]))
        // Nombra su Def. Esp. (no la Defensa): la Defensa no es 31.
        val spd = IvDeduce.possible(ferroseed, Nature.RELAXED, ChildSeen(judge = JudgeSaid(setOf(4), 3)))
        assertEquals(false, IvDeduce.status(spd[2], IvRange.PERFECT))
        // Dos a la vez (empatan): los dos 31.
        val two = IvDeduce.possible(ferroseed, Nature.RELAXED, ChildSeen(judge = JudgeSaid(setOf(2, 4), 3)))
        assertEquals(true, IvDeduce.status(two[2], IvRange.PERFECT))
        assertEquals(true, IvDeduce.status(two[4], IvRange.PERFECT))
        // «Fantástico» (26-30) en la Defensa: no es 31, pero es ≥ 26.
        val fan = IvDeduce.possible(ferroseed, Nature.RELAXED, ChildSeen(judge = JudgeSaid(setOf(2), 2)))
        assertEquals((26..30).toList(), ivs(fan[2]))
        assertEquals(true, IvDeduce.status(fan[2], IvRange(25, 31)))
        // La suma «no está nada mal» (0-90) con la Defensa en 31: los otros cinco suman 59 o menos.
        val sum = IvDeduce.possible(ferroseed, Nature.RELAXED, ChildSeen(judge = JudgeSaid(setOf(2), 3, 0)))
        assertEquals((0..30).toList(), ivs(sum[0]))
        // Con la característica, que tiene que ser del más alto.
        val clash = IvDeduce.possible(ferroseed, Nature.RELAXED, ChildSeen(characteristic = Characteristic(0, 1), judge = JudgeSaid(setOf(2), 3)))
        assertTrue(IvDeduce.contradiction(clash))
        // El juez lo dice seguro de un 31, no de un ≥ 30.
        assertEquals(listOf(3), IvDeduce.judgeTells(all, IvRange.PERFECT))
        assertNull(IvDeduce.judgeTells(all, IvRange(30, 31)))
        // Lo que dice sin saber nada más: si nombra su PS, del tramo; sin nombrarlo, menos que el más alto (así que
        // los PS no son 0: con todos a 0, nombraría los seis).
        val any = IvDeduce.possible(ferroseed, null, ChildSeen(judge = JudgeSaid(setOf(0), 0)))
        assertEquals((1..15).toList(), ivs(any[0]))
        assertEquals((0..14).toList(), ivs(any[3]))
    }

    @Test
    fun theLevelToTell() {
        // Df 31 de un Ferroseed Plácida: a nivel 8 se ve (24 frente a 23 o menos); los PS, a nivel 11; la DfE, a 34.
        val df = IvDeduce.levelToTell(2, 91, Nature.RELAXED, all, IvRange.PERFECT, 1)!!
        assertEquals(8, df.level)
        assertEquals(listOf(24), df.goodStats)
        assertEquals(11, IvDeduce.levelToTell(0, 44, Nature.RELAXED, all, IvRange.PERFECT, 1)!!.level)
        assertEquals(34, IvDeduce.levelToTell(4, 86, Nature.RELAXED, all, IvRange.PERFECT, 1)!!.level)
        // Por debajo, no se ve: lo de 31 y lo de 30 da lo mismo.
        for (l in 2 until 8) assertNull(IvDeduce.tellsAt(2, 91, Nature.RELAXED, all, IvRange.PERFECT, l))
        // Sin naturaleza, de los que no son PS no se puede.
        assertNull(IvDeduce.levelToTell(2, 91, null, all, IvRange.PERFECT, 1))
        // Ya sabido: nada que mirar.
        assertNull(IvDeduce.levelToTell(2, 91, Nature.RELAXED, BooleanArray(32) { it < 18 }, IvRange.PERFECT, 1))
        // A nivel 1, los que descartan.
        val (good, bad) = IvDeduce.split(2, 91, Nature.RELAXED, all, IvRange.PERFECT, 1)!!
        assertEquals(setOf(6), bad)
        assertTrue(good.isEmpty())
    }

    @Test
    fun experience() {
        // Bulbapedia, "Experience": a nivel 10.
        assertEquals(1000, IvDeduce.experience("medium", 10))
        assertEquals(800, IvDeduce.experience("fast", 10))
        assertEquals(1250, IvDeduce.experience("slow", 10))
        assertEquals(9, IvDeduce.experience("medium-slow", 2))
        assertEquals(1800, IvDeduce.experience("slow-then-very-fast", 10))
        assertEquals(540, IvDeduce.experience("fast-then-very-slow", 10))
        assertEquals(0, IvDeduce.experience("medium", 1))
        // A nivel 100, lo de cada ritmo.
        for (g in listOf("fast", "medium", "medium-slow", "slow", "slow-then-very-fast", "fast-then-very-slow")) {
            assertEquals(g, growthExperience(g), IvDeduce.experience(g, 100))
        }
    }

    @Test
    fun describe() {
        assertEquals("1, 6, 11, 16, 21, 26 o 31", IvDeduce.describe(BooleanArray(32) { it % 5 == 1 }))
        assertEquals("18-31", IvDeduce.describe(BooleanArray(32) { it >= 18 }))
        assertEquals("30 o 31", IvDeduce.describe(BooleanArray(32) { it >= 30 }))
        assertEquals("0-3, 30 o 31", IvDeduce.describe(BooleanArray(32) { it >= 30 || it <= 3 }))
    }
}
