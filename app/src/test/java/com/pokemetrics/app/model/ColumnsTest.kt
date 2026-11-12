package com.pokemetrics.app.model

import com.pokemetrics.app.model.TestDex.named
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ColumnsTest {
    private val dex = TestDex.dex
    private val white = TestDex.white()
    private val gen5 = TestDex.gen(5)
    private val gen1 = TestDex.gen(1)

    private fun ListColumn.text(m: Mon) = cell(m, dex).text

    @Test
    fun evolutionColumns() {
        val charmeleon = gen5.named("Charmeleon")
        assertEquals("2/3", ListColumn.STAGE.text(charmeleon))
        assertEquals("1", ListColumn.EVOLUTIONS_LEFT.text(charmeleon))
        assertEquals("Nv. 16", ListColumn.EVOLVED_FROM.text(charmeleon))
        assertEquals("Nv. 36", ListColumn.EVOLVES.text(charmeleon))
        assertEquals("2", ListColumn.EVOLUTIONS_LEFT.text(gen5.named("Charmander")))
        assertEquals("—", ListColumn.EVOLVES.text(gen5.named("Charizard")))
        assertEquals("—", ListColumn.STAGE.text(gen5.named("Tauros"))) // sin familia

        // Gloom: dos ramas (Vileplume y, desde la Gen 2, Bellossom).
        assertEquals("Piedra Hoja", ListColumn.EVOLVES.text(gen1.named("Gloom")))
        assertEquals("Piedra Hoja / Piedra Solar", ListColumn.EVOLVES.text(gen5.named("Gloom")))
        // Eevee: de 3 evoluciones en la Gen 1 a 7 en la 4 y la 5.
        assertEquals("3 evoluciones", ListColumn.EVOLVES.text(gen1.named("Eevee")))
        assertEquals("7 evoluciones", ListColumn.EVOLVES.text(gen5.named("Eevee")))
        assertEquals("2/2", ListColumn.STAGE.text(gen5.named("Umbreon")))
        // Onix no evoluciona en la Gen 1; desde la 2, por intercambio.
        assertEquals("—", ListColumn.EVOLVES.text(gen1.named("Onix")))
        assertEquals("Interc. + Revest. Metálico", ListColumn.EVOLVES.text(gen5.named("Onix")))
        assertEquals("Nv. 20 / Nv. 20 de Nincada", ListColumn.EVOLVES.text(gen5.named("Nincada")))
        assertEquals("Amistad de noche", ListColumn.EVOLVED_FROM.text(gen5.named("Umbreon")))
        assertEquals("—", ListColumn.WEAK_TYPES.text(gen5.named("Sableye"))) // sin debilidades
        assertEquals("Sabiendo Poder Pasado", ListColumn.EVOLVED_FROM.text(gen5.named("Mamoswine")))
        assertEquals("Interc. por Shelmet", ListColumn.EVOLVED_FROM.text(gen5.named("Escavalier")))
    }

    @Test
    fun trainingAndBreedingColumns() {
        assertEquals("1 At", ListColumn.EVS.text(gen5.named("Pidove")))
        assertEquals("—", ListColumn.EVS.text(TestDex.gen(2).named("Pidgey"))) // antes de la Gen 3 no hay EVs así
        assertEquals("Parabólico", ListColumn.GROWTH.text(gen5.named("Bulbasaur")))
        assertEquals("87,5", ListColumn.MALE_RATE.text(gen5.named("Bulbasaur")))
        assertEquals("0", ListColumn.MALE_RATE.text(gen5.named("Chansey")))
        assertEquals("—", ListColumn.MALE_RATE.text(gen5.named("Magnemite")))
        val abilities = ListColumn.ABILITIES.cell(gen5.named("Bulbasaur"), dex)
        assertEquals(Cell("Espesura", "Clorofila"), abilities)
        assertEquals(Cell("Monstruo", "Planta"), ListColumn.EGG_GROUPS.cell(gen5.named("Bulbasaur"), dex))
        assertEquals("Legendario", ListColumn.CATEGORY.text(gen5.named("Zekrom")))
        assertEquals("", ListColumn.CATEGORY.text(gen5.named("Pidove")))
    }

    @Test
    fun gameColumns() {
        assertEquals("0", ListColumn.BADGES.text(white.named("Snivy")))
        assertEquals("1", ListColumn.BADGES.text(white.named("Pidove"))) // Ruta 3, tras la 1.ª medalla
        assertEquals("8", ListColumn.BADGES.text(white.named("Zekrom")))
        assertEquals("Post", ListColumn.BADGES.text(white.named("Venomoth")))
        assertEquals("—", ListColumn.BADGES.text(white.named("Gothita")))
        assertEquals("Aventura", ListColumn.PHASE.text(white.named("Snivy")))
        assertEquals("Interc.", ListColumn.PHASE.text(white.named("Gothita")))
        assertEquals(Cell("Palacio de N", "Encuentro único · Nv. 50"), ListColumn.WHERE.cell(white.named("Zekrom"), dex))
        assertEquals("De Pokémon Negro", ListColumn.WHERE.text(white.named("Gothita")))
        assertEquals("Evolucionando a Darumaka", ListColumn.WHERE.text(white.named("Darmanitan")))
        assertEquals("50", ListColumn.OBTAIN_LEVEL.text(white.named("Zekrom")))
        assertEquals("—", ListColumn.OBTAIN_LEVEL.text(white.named("Gothita")))
    }

    @Test
    fun everyColumnFillsEveryCellInEveryContext() {
        val contexts = (1..MAX_GEN).map { TestDex.gen(it) } + listOf(white)
        for (mons in contexts) {
            val gen = mons.first().gen
            val hasGame = mons.first().availability != null
            for (c in ListColumn.entries.filter { it.availableIn(gen, hasGame) }) {
                for (m in mons) {
                    val cell = c.cell(m, dex)
                    if (c != ListColumn.CATEGORY) assertTrue("${c.name} vacía en ${m.displayName}", cell.text.isNotBlank())
                    if (c.kind == CellKind.STAT) assertTrue(c.stat(m) != null)
                }
            }
        }
    }

    @Test
    fun weaknessTagsFitInTwoRows() {
        // La celda de "Débil a" tiene sitio para 4 por fila y 2 filas.
        val most = (1..MAX_GEN).maxOf { g -> TestDex.gen(g).maxOf { it.weaknessCount } }
        assertTrue("$most debilidades", most <= 8)
    }

    @Test
    fun typeAbbreviationsAreUnique() {
        val abbr = dex.types.map { it.abbr }
        assertEquals(abbr.size, abbr.toSet().size)
        assertEquals("ELÉ", dex.type("electric").abbr)
    }

    @Test
    fun formsWithoutRepeatingTheSpecies() {
        val forms = TestDex.white().filter { it.isForm }
        assertEquals("Calor", forms.named("Rotom", "Rotom Calor").formShort())
        assertEquals("Ataque", forms.named("Deoxys", "Forma Ataque").formShort())
        assertEquals("Modo Daruma", forms.named("Darmanitan", "Modo Daruma").formShort())
        assertEquals(null, white.named("Snivy").formShort())
    }

    @Test
    fun shownColumnsFollowContextAndSort() {
        val l = ListLayout()
        assertEquals(ListColumn.DEFAULT, l.shown(5, false, Metric.NATIONAL).map { it.column })
        // En la Gen 1 no hay Defensa Especial.
        assertFalse(ListColumn.SP_DEFENSE in l.shown(1, false, Metric.NATIONAL).map { it.column })
        // Ordenar por algo que no se ve lo pone al final, de paso.
        val byWeight = l.shown(5, false, Metric.WEIGHT)
        assertEquals(ShownColumn(ListColumn.WEIGHT, true), byWeight.last())
        assertEquals(ListColumn.DEFAULT.size + 1, byWeight.size)
        assertEquals(ListColumn.DEFAULT.size, l.shown(5, false, Metric.ATTACK).size)
        // Las de partida, solo con juego.
        val game = ListLayout(listOf(ListColumn.PHASE, ListColumn.HP))
        assertEquals(listOf(ListColumn.HP), game.shown(5, false, Metric.NATIONAL).map { it.column })
        assertEquals(listOf(ListColumn.PHASE, ListColumn.HP), game.shown(5, true, Metric.AVAILABILITY).map { it.column })
        // Mover y quitar.
        assertEquals(listOf(ListColumn.HP, ListColumn.PHASE), game.move(0, 1).columns)
        assertEquals(listOf(ListColumn.HP), game.toggle(ListColumn.PHASE).columns)
        assertEquals(listOf(ListColumn.PHASE, ListColumn.HP, ListColumn.SPEED), game.toggle(ListColumn.SPEED).columns)
    }

    @Test
    fun everyMetricHasItsColumnOrIsOnTheLeft() {
        for (m in Metric.entries) {
            if (m in setOf(Metric.NATIONAL, Metric.REGIONAL, Metric.NAME)) continue
            val c = ListColumn.forMetric(m)
            assertTrue("${m.name} sin columna", c != null && c.sort == m)
        }
    }

    @Test
    fun layoutSurvivesSaving() {
        val l = ListLayout(listOf(ListColumn.SPEED, ListColumn.EVS, ListColumn.TYPES), bars = false)
        assertEquals(l, StateCodec.decodeLayout(StateCodec.encode(l)))
        assertEquals(ListLayout(), StateCodec.decodeLayout(null))
        assertEquals(ListLayout(), StateCodec.decodeLayout("roto"))
        assertEquals(
            ListLayout(listOf(ListColumn.HP, ListColumn.SPEED)),
            StateCodec.decodeLayout("""{"columns":["HP","YA_NO_EXISTE","SPEED","HP"]}"""),
        )
        assertEquals(ListLayout(emptyList()), StateCodec.decodeLayout("""{"columns":[]}"""))
    }
}
