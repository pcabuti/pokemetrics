package com.pokemetrics.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpritesTest {
    private val v = "${Sprites.BASE}/versions"

    @Test
    fun eachGenerationUsesItsOwnGamesSprites() {
        assertEquals("$v/generation-i/yellow/transparent/25.png", Sprites.game(25, 1).first())
        assertEquals("$v/generation-ii/crystal/transparent/25.png", Sprites.game(25, 2).first())
        assertEquals("$v/generation-iii/ruby-sapphire/25.png", Sprites.game(25, 3).first())
        assertEquals("$v/generation-iv/diamond-pearl/25.png", Sprites.game(25, 4).first())
        assertEquals("$v/generation-v/black-white/25.png", Sprites.game(25, 5).first())
        assertEquals("$v/generation-v/black-white/animated/shiny/25.gif", Sprites.game(25, 5, shiny = true, animated = true).first())
        // En la Gen 1 no hay variocolor.
        assertEquals(Sprites.game(25, 1), Sprites.game(25, 1, shiny = true))
    }

    @Test
    fun everyListEndsInTheGenericSpriteAsLastResort() {
        for (gen in 1..MAX_GEN) {
            assertEquals("${Sprites.BASE}/10001.png", Sprites.game(10001, gen).last())
            assertEquals("${Sprites.BASE}/10001.png", Sprites.icon(10001, gen).last())
        }
        assertTrue(Sprites.icon(1, 3).first().contains("generation-iii/icons"))
        assertTrue(Sprites.artwork(1, shiny = true).first().endsWith("other/official-artwork/shiny/1.png"))
    }
}
