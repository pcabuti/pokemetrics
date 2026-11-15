package com.pokemetrics.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Las explicaciones de los movimientos, ordenadas en bloques (0.11.0). */
class HowTextTest {
    private val dex = TestDex.dex
    private val how5 = HowText(dex, 5)

    private fun move(key: String, gen: Int = 5) = dex.movesIn(gen).first { it.key == key }
    private fun blocks(key: String, gen: Int = 5): List<HowBlock> {
        val m = move(key, gen)
        return HowText(dex, gen).parse(m.how!!, m.id)
    }
    private fun HowLine.text() = joinToString("") { it.text }
    private fun table(key: String, gen: Int = 5) = blocks(key, gen).filterIsInstance<HowBlock.Table>().single()

    /** Todos los bloques, también los de dentro de los apartados. */
    private fun List<HowBlock>.deep(): List<HowBlock> = flatMap { if (it is HowBlock.Points) listOf(it) + it.items else listOf(it) }

    @Test
    fun shortTextIsOneParagraphWithBoldNumbers() {
        val b = blocks("thunderbolt")
        val lead = b.single() as HowBlock.Lead
        assertTrue(lead.line.any { it is BoldSpan && it.text == "10 %" })
        // "paralizar" es un enlace al concepto.
        assertTrue(lead.line.any { it is LinkSpan && it.target == HowLink.ConceptRef("par") })
    }

    @Test
    fun spikesInSections() {
        val b = blocks("spikes")
        assertTrue(b.first() is HowBlock.Lead)
        val t = b.filterIsInstance<HowBlock.Table>().single()
        assertEquals(listOf("1", "2", "3"), t.rows.map { it[0].text() })
        assertEquals(listOf("1/8", "1/6", "1/4"), t.rows.map { it[1].text() })
        assertEquals("Redondeando hacia abajo.", t.note?.text())
        val sections = b.filterIsInstance<HowBlock.Points>().map { it.section }
        assertTrue(HowSection.END in sections && HowSection.IMMUNE in sections)
        // Enlaces: Giro Rápido (movimiento), Levitación y Muro Mágico (habilidades), Volador (tipo).
        val links = b.flatMap { blk ->
            when (blk) {
                is HowBlock.Lead -> blk.line
                is HowBlock.Points -> blk.items.flatMap { (it as? HowBlock.Lead)?.line.orEmpty() }
                else -> emptyList()
            }
        }.filterIsInstance<LinkSpan>().map { it.text }
        assertTrue(links.containsAll(listOf("Giro Rápido", "Levitación", "Muro Mágico", "Volador")))
    }

    @Test
    fun toxicSpikesLayers() {
        val t = table("toxic-spikes")
        assertEquals(listOf("Envenenados", "Gravemente envenenados"), t.rows.map { it[1].text() })
        assertTrue(t.rows[1][1].any { it is LinkSpan && it.target == HowLink.ConceptRef("tox") })
    }

    @Test
    fun weightAndRatioTables() {
        val low = table("low-kick")
        assertEquals(listOf("Peso del objetivo", "Potencia"), low.headers)
        assertEquals(6, low.rows.size)
        assertEquals("Menos de 10 kg", low.rows[0][0].text())
        assertEquals("120", low.rows.last()[1].text())
        assertEquals("200 kg o más", low.rows.last()[0].text())
        val heavy = table("heavy-slam")
        assertEquals(listOf("5 o más", "4", "3", "2", "1 o menos"), heavy.rows.map { it[0].text() })
        val electro = table("electro-ball")
        assertEquals("150", electro.rows.first()[1].text())
        assertEquals("Menos de 1", electro.rows.last()[0].text())
        val trump = table("trump-card")
        assertEquals(listOf("0", "1", "2", "3", "4 o más"), trump.rows.map { it[0].text() })
        assertEquals("PP que le quedan", trump.headers[0])
    }

    @Test
    fun flailByHpLeft() {
        val t = table("flail")
        assertEquals(listOf("20", "40", "80", "100", "150", "200"), t.rows.map { it[2].text() })
        assertEquals("69 % o más", t.rows[0][0].text())
        assertEquals("Menos del 4 %", t.rows.last()[0].text())
        val gen4 = table("reversal", 4)
        assertTrue(gen4.note!!.text().contains("× 64"))
    }

    @Test
    fun chancesAndWeather() {
        val present = table("present")
        assertEquals(listOf("40 %", "30 %", "10 %", "20 %"), present.rows.map { it[0].text() })
        val magnitude = table("magnitude")
        assertEquals(listOf("10", "30", "50", "70", "90", "110", "150"), magnitude.rows.map { it[0].text() })
        assertEquals("30 %", magnitude.rows[3][1].text())
        val ball = table("weather-ball")
        assertEquals(listOf("Granizo", "Lluvia", "Tormenta de arena", "Sol intenso"), ball.rows.map { it[0].text() })
        assertEquals(listOf("Hielo", "Agua", "Roca", "Fuego"), ball.rows.map { it[1].text() })
        val moon = table("moonlight")
        assertEquals(listOf("Sin clima", "Sol intenso", "Granizo, lluvia o tormenta de arena"), moon.rows.map { it[0].text() })
        assertEquals("2/3", moon.rows[1][1].text())
        val swallow = table("swallow")
        assertEquals(listOf("1", "2", "3"), swallow.rows.map { it[0].text() })
        assertEquals("La mitad", swallow.rows[1][1].text())
        val rocks = table("stealth-rock")
        assertEquals(listOf("×0,25", "×0,5", "Normal", "×2", "×4"), rocks.rows.map { it[0].text() })
        assertEquals(listOf("1/32", "1/16", "1/8", "1/4", "1/2"), rocks.rows.map { it[1].text() })
    }

    @Test
    fun presentGen2TypeNumbers() {
        val tables = blocks("present", 2).filterIsInstance<HowBlock.Table>()
        val numbers = tables.first { it.headers == listOf("Tipo", "Número") }
        assertEquals("Siniestro", numbers.rows.last()[0].text())
        assertEquals("27", numbers.rows.last()[1].text())
    }

    @Test
    fun longListsOfMovesAsNames() {
        val names = blocks("metronome").deep().filterIsInstance<HowBlock.Names>().single()
        assertEquals("Usa un movimiento al azar, que no sea:", names.lead.text())
        assertTrue(names.items.size > 30)
        assertNull(names.tail)
        val sleepTalk = blocks("sleep-talk").deep().filterIsInstance<HowBlock.Names>().single()
        assertEquals("Tampoco los movimientos de dos turnos.", sleepTalk.tail?.text())
        // Relevo: la lista mezcla otras cosas; se queda como texto (con enlaces).
        assertTrue(blocks("baton-pass").deep().none { it is HowBlock.Names })
        // Otra Vez: la lista va en "Cuándo falla", en su sitio.
        val fail = blocks("encore").filterIsInstance<HowBlock.Points>().single { it.section == HowSection.FAIL }
        assertTrue(fail.items.single() is HowBlock.Names)
    }

    @Test
    fun typesOnlyAfterTipo() {
        val line = how5.inline("Dura 8 turnos si lleva una Roca Suave, salvo los de tipo Tierra, Roca o Acero.")
        val types = line.filterIsInstance<LinkSpan>().filter { it.target is HowLink.TypeRef }.map { it.text }
        assertEquals(listOf("Tierra", "Roca", "Acero"), types)
        // Dos frases, la segunda "Falla si...": con su apartado.
        val rest = blocks("rest")
        assertTrue(rest.any { it is HowBlock.Points && it.section == HowSection.FAIL })
    }

    @Test
    fun selfIsNotALinkAndEveryTextParses() {
        val m = move("substitute")
        val line = how5.inline("Con Relevo se pasa el sustituto. Sustituto dura.", m.id)
        assertTrue(line.any { it is BoldSpan && it.text == "Sustituto" })
        assertTrue(line.any { it is LinkSpan && it.text == "Relevo" })
        // Ningún texto se pierde: lo que no es tabla ni lista conserva todas sus letras.
        for (gen in 1..5) {
            val h = HowText(dex, gen)
            for (mv in dex.movesIn(gen)) {
                val text = mv.how ?: continue
                val blocks = h.parse(text, mv.id)
                assertTrue(mv.key, blocks.isNotEmpty())
                if (blocks.deep().none { it is HowBlock.Table || it is HowBlock.Names }) {
                    val joined = blocks.joinToString(" ") { b ->
                        when (b) {
                            is HowBlock.Lead -> b.line.text()
                            is HowBlock.Points -> b.items.joinToString(" ") { (it as HowBlock.Lead).line.text() }
                            else -> ""
                        }
                    }
                    assertEquals(mv.key, HowText.sentences(text).sorted(), HowText.sentences(joined).sorted())
                }
            }
        }
        assertNotNull(blocks("toxic"))
    }

    @Test
    fun abilityTextsParseWithoutLosingAnything() {
        // Lo mismo con las habilidades (0.15.0) y lo que hacen fuera de combate.
        for (gen in 3..5) {
            val h = HowText(dex, gen)
            for (a in dex.json.abilities.values) {
                for (text in listOfNotNull(a.howIn(gen), a.fieldIn(gen))) {
                    val blocks = h.parse(text)
                    assertTrue(a.k, blocks.isNotEmpty())
                    if (blocks.deep().none { it is HowBlock.Table || it is HowBlock.Names }) {
                        val joined = blocks.joinToString(" ") { b ->
                            when (b) {
                                is HowBlock.Lead -> b.line.text()
                                is HowBlock.Points -> b.items.joinToString(" ") { (it as HowBlock.Lead).line.text() }
                                else -> ""
                            }
                        }
                        assertEquals(a.k, HowText.sentences(text).sorted(), HowText.sentences(joined).sorted())
                    }
                }
            }
        }
    }
}
