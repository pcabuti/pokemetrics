package com.pokemetrics.app.model

import com.pokemetrics.app.model.TestDex.named
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResolverTest {

    @Test
    fun generationOneHasNoBabiesAndTheSpecialStat() {
        val g1 = TestDex.gen(1)
        assertEquals(151, g1.size)
        val pikachu = g1.named("Pikachu")
        assertNull(pikachu.pre) // Pichu llega en la 2
        assertEquals(1, pikachu.stage)
        val mewtwo = g1.named("Mewtwo")
        assertEquals(154, mewtwo.spAttack)
        assertEquals(154, mewtwo.spDefense)
        assertEquals(106 + 110 + 90 + 154 + 130, mewtwo.total)
        assertEquals(680, TestDex.gen(2).named("Mewtwo").total)
    }

    @Test
    fun pichuIsPikachusPreEvolutionFromGenerationTwo() {
        val pikachu = TestDex.gen(2).named("Pikachu")
        assertEquals(172, pikachu.pre)
        assertEquals(2, pikachu.stage)
        assertEquals(EvoCat.FRIENDSHIP, pikachu.incoming.single().cat)
    }

    @Test
    fun typesChangeBetweenGenerations() {
        assertEquals(listOf("electric"), TestDex.gen(1).named("Magnemite").types.map { it.key })
        assertEquals(listOf("electric", "steel"), TestDex.gen(2).named("Magnemite").types.map { it.key })
        assertEquals(listOf("normal"), TestDex.gen(5).named("Clefairy").types.map { it.key })
    }

    @Test
    fun weaknessesFollowTheTypeChartOfEachGeneration() {
        // Gen 1: Bicho hace ×2 a Veneno, así que a Planta/Veneno, ×4.
        val g1 = TestDex.gen(1).named("Bulbasaur")
        assertEquals(listOf("bug"), g1.weak4.map { it.key })
        assertEquals(setOf("flying", "fire", "psychic", "ice"), g1.weak2.map { it.key }.toSet())
        val g5 = TestDex.gen(5).named("Bulbasaur")
        assertTrue(g5.weak4.isEmpty())
        assertEquals(setOf("flying", "fire", "psychic", "ice"), g5.weak2.map { it.key }.toSet())
        // Hasta la Gen 5, Acero resiste Fantasma y Siniestro.
        val steelix = TestDex.gen(5).named("Steelix")
        assertTrue(steelix.resist2.any { it.key == "ghost" })
        assertTrue(TestDex.gen(5).named("Gengar").immune.map { it.key }.containsAll(listOf("normal", "fighting")))
    }

    @Test
    fun evolutionMethodsDependOnTheGeneration() {
        assertEquals(
            "Subir de nivel en el campo magnético de Monte Corona",
            TestDex.gen(4).named("Magnezone").incoming.single().text,
        )
        assertEquals(
            "Subir de nivel en el campo magnético de Cueva Electrorroca",
            TestDex.gen(5).named("Magnezone").incoming.single().text,
        )
        assertEquals(EvoCat.OTHER, TestDex.gen(4).named("Milotic").incoming.single().cat) // belleza
        assertEquals(EvoCat.TRADE, TestDex.gen(5).named("Milotic").incoming.single().cat) // Escama Bella
    }

    @Test
    fun abilitiesExistFromGenerationThreeAndHiddenOnesFromFive() {
        assertTrue(TestDex.gen(2).named("Gengar").abilities.isEmpty())
        assertFalse(TestDex.gen(4).named("Pikachu").abilities.any { it.hidden })
        assertTrue(TestDex.gen(5).named("Pikachu").abilities.any { it.hidden })
    }

    @Test
    fun whiteAvailability() {
        val w = TestDex.white()
        fun phase(name: String) = w.named(name).availability!!.phase
        assertEquals(Phase.PRE, phase("Snivy"))
        assertEquals(Phase.PRE, phase("Zekrom"))
        assertEquals(Phase.TRADE, phase("Reshiram"))
        assertEquals(Phase.NONE, phase("Pikachu"))
        assertEquals(Phase.TRADE, phase("Gengar")) // Haunter evoluciona intercambiándolo
        assertEquals(Phase.POST, phase("Venomoth"))
        assertEquals(Phase.PRE, phase("Cottonee")) // intercambio en Ciudad Esmalte
        assertEquals(Phase.TRADE, phase("Gothita")) // de Negro
        assertTrue(w.named("Gothita").availability!!.fromOtherVersion)
        assertEquals(Phase.TRADE, phase("Landorus"))
        assertEquals(Phase.NONE, phase("Victini"))
        assertEquals(0, w.named("Victini").regional)
        assertEquals(1, w.named("Snivy").regional)
        assertNull(w.named("Pikachu").regional)
    }

    @Test
    fun theStarterAndFossilYouDidNotPickAreOnlyByTrade() {
        val w = TestDex.white(starter = "tepig", fossil = "archen")
        assertEquals(Phase.TRADE, w.named("Snivy").availability!!.phase)
        assertTrue(w.named("Serperior").availability!!.choiceLost)
        assertEquals(Phase.PRE, w.named("Emboar").availability!!.phase)
        assertEquals(Phase.TRADE, w.named("Carracosta").availability!!.phase)
        assertEquals(Phase.PRE, w.named("Archeops").availability!!.phase)
    }
}
