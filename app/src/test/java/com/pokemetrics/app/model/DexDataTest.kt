package com.pokemetrics.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DexDataTest {
    private val dex = TestDex.dex

    @Test
    fun allSpeciesOfGenerationsOneToFive() {
        assertEquals((1..649).toList(), dex.species.keys.sorted())
        assertEquals(17, dex.types.size)
        assertEquals(15, dex.typesIn(1).size)
    }

    @Test
    fun everyEntryCoversEveryGenerationFromItsOrigin() {
        for (e in dex.entries) {
            var expected = e.g
            for (v in e.variants) {
                assertEquals("${e.n}: tramos seguidos", expected, v.g[0])
                expected = v.g[1] + 1
            }
            assertEquals("${e.n}: hasta la 5", MAX_GEN + 1, expected)
        }
    }

    @Test
    fun everySpeciesHasWhiteAvailability() {
        for (e in dex.entries) {
            assertTrue("${e.n} sin disponibilidad en Blanco", e.av["white"] != null)
        }
    }
}
