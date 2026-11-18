package com.pokemetrics.app.model

import com.pokemetrics.app.model.TestDex.named
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La cobertura contra rivales concretos (0.19.1, suyo: "seleccionar un pokémon
 * defensor... un factor de def vs special def del defensor").
 */
class FoeTest {
    private val dex = TestDex.dex
    private val white = TestDex.white(starter = "tepig")
    private val field = white.filter { !it.isForm }

    private fun view(name: String, moves: List<String>, change: (Build) -> Build = { it }): BuildView {
        val mon = white.named(name)
        val b = Build(id = 1, mon = mon.id, moves = moves.map { k -> dex.moves.first { it.k == k }.id } + List(4 - moves.size) { null })
        return BuildCalc.of(change(b), mon, dex, false, field)
    }

    @Test
    fun foeStatsAtTheBuildLevel() {
        // Ferrothorn (Df 131, DfE 116) a nivel 50, IV 31, sin EVs ni naturaleza: 151 y 136.
        val f = Foe.of(white.named("Ferrothorn"), 50, 5)
        assertEquals(151, f.defense)
        assertEquals(136, f.spDefense)
        // Gen 1-2: DV 15 (Alakazam, Df 45 y Especial 135 a nivel 50: 65 y 155).
        val g1 = Foe.of(TestDex.gen(1).named("Alakazam"), 50, 1)
        assertEquals(65, g1.defense)
        assertEquals(155, g1.spDefense)
    }

    @Test
    fun defenseFactor() {
        val v = view("Seismitoad", listOf("surf", "earthquake", "psyshock"))
        val surf = v.attacks[0]!!
        val quake = v.attacks[1]!!
        val psyshock = v.attacks[2]!!
        val ferro = Foe.of(white.named("Ferrothorn"), 50, 5)
        // La más baja (Def. Esp. 136): lo especial ×1; lo físico, × 136/151.
        assertEquals(1.0, surf.foeFactor(ferro).times, 0.0)
        assertEquals(136.0 / 151, quake.foeFactor(ferro).times, 1e-9)
        assertEquals("Su Defensa 151 / Def. Esp. 136", quake.foeFactor(ferro).label)
        assertEquals("Su Def. Esp. 136, la más baja", surf.foeFactor(ferro).label)
        // Psicocarga es especial pero va contra la Defensa.
        assertEquals(136.0 / 151, psyshock.foeFactor(ferro).times, 1e-9)
        // En la potencia final, con sus defensas o sin ellas.
        val target = Target.of(ferro, stats = true)
        assertEquals(quake.against(100)!! * 136 / 151, quake.against(100, target)!!, 1e-9)
        assertEquals(quake.against(100)!!, quake.against(100, Target.of(ferro, stats = false))!!, 1e-9)
        // Y en el mejor de la fila y la estadística.
        val rows = listOf(target to 1)
        val stats = v.coverageStats(dex, rows)
        assertEquals(quake.against(quake.effectiveness(dex, 5, ferro.mon.types), target)!!, stats[1].total!!, 1e-9)
        assertTrue(v.best(dex, target) != null)
    }

    @Test
    fun sandRaisesRockSpecialDefense() {
        // Tyranitar (Df 110, DfE 100) a nivel 50: 130 y 120; con arena, la Def. Esp. ×1,5 = 180.
        val ttar = Foe.of(white.named("Tyranitar"), 50, 5)
        val psychic = view("Reuniclus", listOf("psychic")) { it.copy(weather = "sand") }.attacks[0]!!
        assertEquals(130.0 / 180, psychic.foeFactor(ttar).times, 1e-9)
        assertTrue(psychic.foeFactor(ttar).label.contains("×1,5 arena"))
        // Sin contar las defensas, la arena por el tipo, como siempre (×⅔).
        assertEquals(psychic.against(100)!! * 2 / 3, psychic.against(100, Target.of(ttar, stats = false))!!, 1e-9)
        // Sin arena, la más baja es su Def. Esp.: ×1.
        assertEquals(1.0, view("Reuniclus", listOf("psychic")).attacks[0]!!.foeFactor(ttar).times, 0.0)
        // Con arena, lo físico también lo ve: su Defensa (130) pasa a ser la más baja, ×1.
        val quake = view("Seismitoad", listOf("earthquake")) { it.copy(weather = "sand") }.attacks[0]!!
        assertEquals(1.0, quake.foeFactor(ttar).times, 0.0)
        assertEquals(120.0 / 130, view("Seismitoad", listOf("earthquake")).attacks[0]!!.foeFactor(ttar).times, 1e-9)
        assertEquals(1.0 to 130.0 / 180, ttar.sides(true))
    }

    @Test
    fun gen1SaysEspecial() {
        val g1 = TestDex.gen(1)
        val mon = g1.named("Golem")
        val b = Build(id = 1, mon = mon.id, moves = listOf(dex.moves.first { it.k == "earthquake" }.id, null, null, null))
        val quake = BuildCalc.of(b, mon, dex, false, g1).attacks[0]!!
        val zam = Foe.of(g1.named("Alakazam"), 50, 1)
        assertEquals("Su Defensa 65, la más baja", quake.foeFactor(zam).label)
    }

    @Test
    fun savedWithTheBuild() {
        val b = Build(id = 3, mon = 537, foes = listOf(598, 248))
        assertEquals(listOf(598, 248), StateCodec.decodeBuilds(StateCodec.encodeBuilds(listOf(b))).single().foes)
    }
}
