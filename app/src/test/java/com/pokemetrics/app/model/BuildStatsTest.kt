package com.pokemetrics.app.model

import com.pokemetrics.app.model.TestDex.named
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La estadística de la cobertura del build y la velocidad frente a los de aquí (0.16.2). */
class BuildStatsTest {
    private val dex = TestDex.dex
    private val white = TestDex.white(starter = "tepig")

    private fun cells(vararg p: Pair<Double?, Int>) = p.map { (x, w) -> ColumnStats.Cell(x, 100, w) }

    @Test
    fun theNumbers() {
        val s = ColumnStats.of(cells(0.0 to 1, 50.0 to 1, 100.0 to 1, 200.0 to 1))
        assertEquals(4, s.n)
        assertEquals(350.0, s.total!!, 1e-9)
        assertEquals(87.5, s.mean!!, 1e-9)
        // De la población: √(21875 / 4).
        assertEquals(73.951, s.sd!!, 1e-3)
        assertEquals(0.0, s.min!!, 1e-9)
        assertEquals(37.5, s.q1!!, 1e-9)    // como CUARTIL.INC de la hoja de cálculo
        assertEquals(75.0, s.median!!, 1e-9)
        assertEquals(125.0, s.q3!!, 1e-9)
        assertEquals(200.0, s.max!!, 1e-9)
        assertEquals(73.951 / 87.5, s.cv!!, 1e-4)
        // Con peso: 3 Pokémon a 100 y 1 a 200 es como cuatro filas.
        val w = ColumnStats.of(cells(100.0 to 3, 200.0 to 1))
        assertEquals(4, w.n)
        assertEquals(125.0, w.mean!!, 1e-9)
        assertEquals(100.0, w.median!!, 1e-9)
        // Sin potencia que contar: solo lo de la eficacia.
        val none = ColumnStats.of(listOf(ColumnStats.Cell(null, 200, 1), ColumnStats.Cell(null, 0, 2)))
        assertNull(none.mean)
        assertEquals(1, none.hits[Hit.SUPER])
        assertEquals(2, none.hits[Hit.IMMUNE])
    }

    @Test
    fun garchompAgainstEachType() {
        val mon = white.named("Garchomp")
        val b = Build(id = 1, mon = mon.id, moves = listOf("earthquake", "outrage").map { k -> dex.moves.first { it.k == k }.id } + listOf(null, null))
        val view = BuildCalc.of(b, mon, dex, false)
        val rows = dex.typesIn(5).map { listOf(it) to 1 }
        val stats = view.coverageStats(dex, rows)
        assertEquals(3, stats.size)   // dos ataques y el mejor
        val (eq, outrage, best) = stats
        assertEquals(17, eq.n)
        // Terremoto: no le afecta a Volador; superefectivo contra Veneno, Roca, Acero, Fuego y Eléctrico.
        assertEquals(1, eq.hits[Hit.IMMUNE])
        assertEquals(5, eq.hits[Hit.SUPER])
        assertEquals(0.0, eq.min!!, 1e-9)
        // Enfado: solo Acero lo resiste; Dragón, superefectivo.
        assertEquals(1, outrage.hits[Hit.RESISTED])
        assertEquals(1, outrage.hits[Hit.SUPER])
        // El mejor de cada fila nunca baja de ninguno de los dos.
        assertTrue(best.min!! >= maxOf(eq.min!!, outrage.min!!) - 1e-9)
        assertTrue(best.mean!! >= maxOf(eq.mean!!, outrage.mean!!) - 1e-9)
        // Por Pokémon: cada uno de aquí cuenta una vez.
        val species = white.filter { !it.isForm }
        val byMon = species.groupBy { TypeCombo.of(it.types).key }.values.map { g -> g.first().types to g.size }
        assertEquals(species.size, view.coverageStats(dex, byMon).last().n)
    }

    @Test
    fun aCombinationInTheList() {
        // Tocar "Bicho/Eléctrico" en la cobertura del build: en la lista, justo los de esos dos tipos
        // (los mismos que cuenta la tabla), y "Bicho" solo, los de tipo Bicho puro.
        val species = white.filter { !it.isForm }
        val counts = TypeCombo.counts(species)
        val bugElectric = TypeCombo.of(listOf(white.named("Joltik").types).flatten())
        val exact = Query(types = Pick(bugElectric.types.map { it.key }.toSet()), typesAll = true, typeCount = 2)
        val shown = white.filter { exact.matches(it) }
        assertEquals(counts[bugElectric.key], shown.size)
        assertTrue(shown.map { it.name }.containsAll(listOf("Joltik", "Galvantula")))
        val bug = TypeCombo.of(listOf(dex.types.first { it.key == "bug" }))
        val pure = Query(types = Pick(setOf("bug")), typesAll = true, typeCount = 1)
        assertEquals(counts[bug.key], white.count { pure.matches(it) })
        // Con un tipo solo (modo "Tipos solos"): todos los que lo tienen.
        val any = Query(types = Pick(setOf("bug")), typesAll = true)
        assertEquals(species.count { m -> m.types.any { it.key == "bug" } }, white.count { any.matches(it) })
    }

    @Test
    fun speedAgainstTheOthers() {
        val scraggy = white.named("Scraggy")
        val field = SpeedTiers.field(scraggy, white)
        assertTrue(field.none { it.number == scraggy.number })
        // Velocidad base 48 a nivel 50, IV 31, sin EVs ni naturaleza: 68.
        val mine = SpeedTiers.speed(scraggy, 50, 5, SpeedTiers.Bench.NEUTRAL)
        assertEquals(68, mine)
        val neutral = SpeedTiers.tally(mine, field, 50, 5, SpeedTiers.Bench.NEUTRAL)
        val max = SpeedTiers.tally(mine, field, 50, 5, SpeedTiers.Bench.MAX)
        assertEquals(field.size, neutral.total)
        // Si los otros van a tope, le adelantan más.
        assertTrue(max.faster > neutral.faster)
        // La escalera: los de encima, más rápidos; los de debajo, más lentos; los del medio, iguales.
        val l = SpeedTiers.ladder(mine, field, 50, 5, SpeedTiers.Bench.NEUTRAL)
        assertTrue(l.above.all { it.second > mine } && l.below.all { it.second < mine } && l.ties.all { it.second == mine })
        assertEquals(l.above.map { it.second }.sortedDescending(), l.above.map { it.second })
        assertEquals(neutral.tie, l.ties.size)
        // De lo más lento (IV 0, sin EVs, naturaleza que la baja) a lo más rápido (a tope): 47 a 110.
        assertEquals(47..110, SpeedTiers.range(scraggy, 50, 5))
        // Gen 1-2: DV 15, como el suyo.
        assertEquals(listOf(SpeedTiers.Bench.OLD), SpeedTiers.benches(2))
    }
}
