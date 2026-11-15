package com.pokemetrics.app.model

import com.pokemetrics.app.model.TestDex.named
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pokémon Perla (0.14.0): disponibilidad contrastada con la lista de altissimo1
 * (qué hay que traer de Diamante, de Platino o con la ranura GBA), Serebii y
 * Bulbapedia; el orden de la aventura, con el recorrido de Bulbapedia.
 */
class PearlTest {
    private val dex = TestDex.dex
    private val pearl = TestDex.pearl()

    private fun av(name: String, form: String? = null) = pearl.named(name, form).availability!!
    private fun phase(name: String) = av(name).phase
    private fun badges(name: String) = Progress.badgesFor(av(name))

    @Test
    fun theGameIsGenerationFour() {
        val g = dex.games.getValue(GameContext.PEARL)
        assertEquals(4, g.gen)
        assertEquals(8, g.vg) // Diamante y Perla
        assertEquals("Pokémon Diamante", g.pair)
        assertTrue(g.singleUseTms)
        assertTrue(pearl.all { it.gen == 4 && it.originGen <= 4 })
        assertEquals(493, pearl.count { !it.isForm })
        assertEquals(1, pearl.named("Turtwig").regional)
        assertEquals(null, pearl.named("Eevee").regional) // no está en la Pokédex de Sinnoh de Diamante y Perla
    }

    @Test
    fun fromDiamondPlatinumOrOtherGames() {
        // De Diamante: intercambiando.
        for (n in listOf("Seel", "Scyther", "Murkrow", "Larvitar", "Poochyena", "Aron", "Kecleon", "Cranidos", "Stunky", "Dialga")) {
            assertEquals(n, Phase.TRADE, phase(n))
            assertTrue(n, av(n).fromOtherVersion)
            assertEquals("Pokémon Diamante", av(n).pairName)
        }
        // De Platino o de otros juegos: no está.
        for (n in listOf("Tangela", "Gligar", "Magmar", "Articuno", "Tropius", "Bulbasaur", "Latias", "Regigigas", "Darkrai", "Manaphy", "Phione")) {
            assertEquals(n, Phase.NONE, phase(n))
        }
        // Con un juego de GBA en la ranura: se dice dónde, pero no cuenta.
        val elekid = av("Elekid")
        assertEquals(Phase.NONE, elekid.phase)
        assertTrue(elekid.how.isNotEmpty() && elekid.how.all { it.gba == "Rojo Fuego" })
        assertEquals(Phase.NONE, phase("Growlithe"))
        // Por intercambio, aunque sea de aquí.
        assertEquals(Phase.TRADE, phase("Gengar"))
        assertEquals(Phase.TRADE, phase("Dusknoir"))
    }

    @Test
    fun whenDuringTheStory() {
        assertEquals(0, badges("Starly"))
        assertEquals(1, badges("Shieldon")) // el Fósil Coraza, solo en Perla, con el Kit Explorador de Ciudad Vetusta
        assertEquals(Phase.PRE, phase("Bastiodon"))
        assertEquals(1, badges("Munchlax")) // árboles de miel
        assertEquals(1, badges("Drifloon")) // los viernes, en el Valle Eólico
        assertEquals(2, badges("Spiritomb")) // Torre Sagrada (Ruta 209)
        assertEquals(2, badges("Bonsly")) // Ruta 209, en Perla
        assertEquals(3, badges("Skorupi")) // Gran Pantano
        assertEquals(5, badges("Riolu")) // huevo de la Isla Hierro
        assertEquals(6, badges("Gible")) // zona secreta de la Cueva Extravío, con Fuerza
        assertEquals(6, badges("Feebas")) // sótano del Monte Corona
        assertEquals(7, badges("Palkia"))
        assertEquals(7, badges("Mesprit"))
        assertEquals(Phase.PRE, phase("Glameow")) // de Perla
        assertEquals(Phase.PRE, phase("Misdreavus")) // de Perla
    }

    @Test
    fun afterTheStory() {
        for (n in listOf("Eevee", "Leafeon", "Rotom", "Giratina", "Cresselia", "Heatran", "Togepi", "Ditto", "Mime Jr.")) {
            assertEquals(n, Phase.POST, phase(n))
        }
        // El Pokéradar, las apariciones masivas y la Supercaña llegan con la Pokédex Nacional.
        assertTrue(av("Ditto").how.any { it.how == "Pokéradar" && it.post })
        assertEquals("Cueva Retorno", av("Giratina").how.single().where)
    }

    @Test
    fun formsInPearl() {
        assertEquals(Phase.PRE, av("Wormadam", "Tronco Arena").phase)
        assertEquals(Phase.NONE, av("Rotom", "Rotom Calor").phase) // llegan en Platino
        assertEquals(Phase.NONE, av("Giratina", "Forma Origen").phase)
        assertFalse(pearl.any { it.name == "Darmanitan" })
    }

    @Test
    fun theStarterYouDidNotPick() {
        val p = TestDex.pearl(starter = "piplup")
        assertEquals(Phase.PRE, p.named("Empoleon").availability!!.phase)
        assertEquals(Phase.TRADE, p.named("Turtwig").availability!!.phase)
        assertTrue(p.named("Infernape").availability!!.choiceLost)
        // Lo elegido en Blanco no cuenta en Perla.
        val both = TestDex.game(GameContext.WHITE, starter = "tepig").copy(game = GameContext.PEARL)
        assertEquals(null, both.starter)
    }

    @Test
    fun inGameTrades() {
        val chatot = av("Chatot")
        assertTrue(chatot.how.any { it.where == "Ciudad Vetusta" && it.note == "Das un Buizel" })
    }

    @Test
    fun movesInPearl() {
        val game = dex.games.getValue(GameContext.PEARL)
        val access = MoveAccessCalc.compute(TestDex.learnsets, game, pearl)
        fun of(key: String): MoveAccess = access[dex.moves.first { it.k == key }.id] ?: MoveAccess.EMPTY
        assertEquals("MT76", of("stealth-rock").routes.getValue(LearnWay.MACHINE).source?.key)
        assertEquals(1, of("stealth-rock").routes.getValue(LearnWay.MACHINE).access.badges)
        assertEquals("MO03", of("surf").routes.getValue(LearnWay.MACHINE).source?.key)
        assertEquals(4, of("surf").routes.getValue(LearnWay.MACHINE).access.badges) // Pueblo Caelestis
        assertEquals(7, of("draco-meteor").routes.getValue(LearnWay.TUTOR).access.badges)
        assertEquals(Phase.POST, of("frenzy-plant").best.phase)
        assertEquals(Phase.POST, of("facade").routes.getValue(LearnWay.MACHINE).access.phase) // la MT42, en la Zona Sobrevivir
        assertNotNull(game.dayCare)
        assertEquals("Guardería de Pueblo Sosiego", game.dayCare!!.where)
        // Todas las MT y MO de Diamante y Perla tienen dónde.
        val tms = dex.moves.mapNotNull { m -> game.moveSources[m.id]?.firstOrNull { it.key.startsWith("M") } }
        assertEquals(100, tms.size)
    }
}
