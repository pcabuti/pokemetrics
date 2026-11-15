package com.pokemetrics.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** La cría de IVs (0.17.0): casos que se calculan a mano y la simulación frente al valor exacto. */
class IvBreederTest {
    private fun problem(
        gen: Int,
        stats: IntArray,
        power: Set<Int> = emptySet(),
        natureRate: Double = 1.0,
        everstone: Boolean = false,
    ) = IvProblem(
        rules = BreedRules.of(gen),
        stats = stats,
        q = DoubleArray(stats.size) { 1 / 32.0 },
        femaleChance = 127 / 256.0,
        genderless = false,
        wantGender = null,
        natureRate = natureRate,
        everstone = everstone,
        powerStats = power,
        abilityChance = 1.0,
        eggSeconds = { 1.0 },
        checkSeconds = 0.0,
        swapSeconds = 0.0,
    )

    private val female = SlotInfo(SlotKind.FEMALE, 559, false)
    private val male = SlotInfo(SlotKind.MALE, 559, false)

    @Test
    fun theInheritanceSumsToOne() {
        for (gen in listOf(4, 5)) for (power in listOf(null, 0, 5)) {
            val sets = BreedRules.of(gen).inheritance(if (gen == 4) null else power)
            assertEquals(1.0, sets.sumOf { it.weight }, 1e-12)
        }
        // En Blanco, siempre tres stats distintos (o dos más el recio).
        assertTrue(BreedRules.of(5).inheritance().all { Integer.bitCount(it.bits) == 3 })
        // En Perla los PS se heredan menos: solo en la primera tirada (1/6).
        val hp = BreedRules.of(4).inheritance().filter { it.bits and 1 == 1 }.sumOf { it.weight }
        assertEquals(1 / 6.0, hp, 1e-12)
    }

    @Test
    fun oneStatByHand() {
        // Los dos padres con PS 31: en Blanco se heredan los PS la mitad de las veces (3 de 6).
        val w = IvSolver(problem(5, intArrayOf(0)), 559)
        val lw = w.layer(female, male)
        assertEquals(1 / (0.5 + 0.5 / 32), w.value(lw, 1, 1, 0), 1e-6)
        // En Perla, solo 1 de cada 6.
        val p = IvSolver(problem(4, intArrayOf(0)), 559)
        val lp = p.layer(female, male)
        assertEquals(1 / (1 / 6.0 + 5 / 6.0 / 32), p.value(lp, 1, 1, 0), 1e-6)
        // Con la Pesa Recia en uno de ellos: siempre.
        val r = IvSolver(problem(5, intArrayOf(0), power = setOf(0)), 559)
        assertEquals(1.0, r.value(r.layer(female, male), 1, 1, 0), 1e-9)
    }

    @Test
    fun theNatureWithAnEverstone() {
        // Sin IV que pedir: solo la naturaleza (1 de 25). Con la Piedra Eterna en un padre que la tiene, 50 % + 1/25 del resto.
        val s = IvSolver(problem(5, intArrayOf(), natureRate = 1 / 25.0, everstone = true), 559)
        val l = s.layer(female, male)
        assertEquals(1 / (0.5 + 0.5 / 25), s.value(l, 0, 0, 2), 1e-6)
        assertEquals(25.0, s.value(l, 0, 0, 0), 1e-6)
    }

    @Test
    fun theSimulationAgreesWithTheExactValue() {
        // Tres stats, padres a medias: el valor exacto frente a la media de muchas simulaciones.
        val s = IvSolver(problem(5, intArrayOf(0, 1, 5), natureRate = 1 / 25.0, everstone = true), 559)
        val l = s.layer(female, male)
        val exact = s.value(l, 0b001, 0b010, 2)
        val sim = s.simulate(female, male, { Triple(0b001, 0b010, 2) }, runs = 20_000, rnd = Random(7))
        assertEquals(exact, sim.meanSeconds, exact * 0.03)
        // Y la mejor política es mejor que no cambiar nunca a los padres.
        assertTrue(exact < 1 / (0.5 / 32 / 32 * (0.5 + 0.5 / 25)))
    }
}
