package com.pokemetrics.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tus fórmulas (0.19.0): leerlas, calcularlas, los avisos, ordenar, filtrar, columnas y guardado. */
class FormulaTest {
    private val white = TestDex.white()
    private fun mon(name: String, list: List<Mon> = white) = list.first { it.displayName == name && !it.isForm }

    private fun value(text: String, name: String, list: List<Mon> = white): Double? {
        val f = Formula.ok(text)
        assertNotNull("No se lee: $text (${(Formula.compile(text) as? FormulaResult.Bad)?.error})", f)
        return f!!.value(mon(name, list))
    }

    private fun error(text: String): String {
        val r = Formula.compile(text)
        assertTrue("Debería fallar: $text", r is FormulaResult.Bad)
        return (r as FormulaResult.Bad).error.message
    }

    @Test
    fun readsAndCalculates() {
        // Garchomp: 108/130/95/80/85/102.
        assertEquals(232.0, value("At + Vel", "Garchomp")!!, 0.0)
        assertEquals(232.0, value("at+vel", "Garchomp")!!, 0.0)
        assertEquals(232.0, value("ataque + velocidad", "Garchomp")!!, 0.0)
        assertEquals(600.0, value("Total", "Garchomp")!!, 0.0)
        assertEquals(130.0, value("máx(At, AtE)", "Garchomp")!!, 0.0)
        assertEquals(130.0, value("max(At;AtE)", "Garchomp")!!, 0.0)
        assertEquals(80.0, value("mín(At, AtE, Vel)", "Garchomp")!!, 0.0)
        assertEquals(90.0, value("media(Df, DfE)", "Garchomp")!!, 0.0)
        assertEquals(312.0, value("suma(At, AtE, Vel)", "Garchomp")!!, 0.0)
        assertEquals(130.0, value("si(At > AtE, At, AtE)", "Garchomp")!!, 0.0)
        assertEquals(2.0, value("(At ≥ 100) + (Vel >= 100)", "Garchomp")!!, 0.0)
        assertEquals(50.0, value("abs(AtE − At)", "Garchomp")!!, 0.0)
        assertEquals(95.0, value("Peso", "Garchomp")!!, 0.0)
        // Dos palabras que juntas son algo: "Ataque Especial".
        assertEquals(255.0, value("Ataque Especial + Vel", "Alakazam")!!, 0.0)
        assertEquals(135.0, value("máx(At, AtE)", "Alakazam")!!, 0.0)
    }

    @Test
    fun precedence() {
        val any = "Garchomp"
        assertEquals(14.0, value("2 + 3 × 4", any)!!, 0.0)
        assertEquals(20.0, value("(2 + 3) * 4", any)!!, 0.0)
        assertEquals(-4.0, value("-2^2", any)!!, 0.0)
        assertEquals(512.0, value("2^3^2", any)!!, 0.0)
        assertEquals(3.0, value("1,5 × 2", any)!!, 0.0)
        assertEquals(3.0, value("1.5 * 2", any)!!, 0.0)
        assertEquals(2.5, value("10 ÷ 4", any)!!, 0.0)
        assertEquals(1.0, value("1 < 2", any)!!, 0.0)
        assertEquals(0.0, value("2 = 3", any)!!, 0.0)
        assertEquals(1.0, value("2 ≠ 3", any)!!, 0.0)
    }

    @Test
    fun noValue() {
        // Dividir entre 0, raíz de algo negativo, los EVs antes de la Gen 3: "—".
        assertNull(value("PS / (At − At)", "Garchomp"))
        assertNull(value("raíz(At − AtE − 100)", "Garchomp"))
        assertNull(value("EVs", "Pikachu", TestDex.gen(2)))
        assertEquals(3.0, value("EVs", "Garchomp")!!, 0.0)
        // En la Gen 1, AtE y DfE son el Especial.
        val g1 = TestDex.gen(1)
        assertEquals(value("AtE", "Alakazam", g1), value("DfE", "Alakazam", g1))
        assertEquals(135.0, value("AtE", "Alakazam", g1)!!, 0.0)
    }

    @Test
    fun errorsInWords() {
        assertTrue(error("").startsWith("Escribe una fórmula"))
        assertTrue(error("   ").startsWith("Escribe una fórmula"))
        assertTrue(error("At +"), error("At +").contains("después de «+»"))
        assertTrue(error("Ataq + Vel"), error("Ataq + Vel").contains("¿Querías decir «At»?"))
        assertTrue(error("Zorro"), error("Zorro").startsWith("No sé qué es «Zorro»"))
        assertTrue(error("2 At"), error("2 At").contains("Falta una operación"))
        assertTrue(error("(At + Vel"), error("(At + Vel").contains("Falta cerrar"))
        assertTrue(error("At + Vel)"), error("At + Vel)").contains("Sobra este paréntesis"))
        assertTrue(error("máx At"), error("máx At").contains("va con paréntesis"))
        assertTrue(error("raíz(PS, Df)"), error("raíz(PS, Df)").contains("una cosa"))
        assertTrue(error("si(At, Df)"), error("si(At, Df)").contains("tres cosas"))
        assertTrue(error("At(2)"), error("At(2)").contains("no es una función"))
        assertTrue(error("At + * Vel"), error("At + * Vel").contains("Sobra «×»"))
        assertTrue(error("At # Vel"), error("At # Vel").contains("No entiendo «#»"))
        assertTrue(error("At, Vel"), error("At, Vel").contains("coma sobra"))
        assertTrue(error("()"), error("()").contains("vacíos"))
        // Dónde está lo que falla.
        val e = (Formula.compile("At + Zorro") as FormulaResult.Bad).error
        assertEquals(5, e.start)
        assertEquals(10, e.end)
    }

    @Test
    fun formatsLikeTheApp() {
        assertEquals("232", Formula.format(232.0))
        assertEquals("12.345", Formula.format(12345.0))
        assertEquals("1,25", Formula.format(1.25))
        assertEquals("0,5", Formula.format(0.5))
        assertEquals("-0,5", Formula.format(-0.5))
        assertEquals("-1,5", Formula.format(-1.5))
        assertEquals("6.250,5", Formula.format(6250.5))
        assertEquals("0,33", Formula.format(1.0 / 3))
        assertEquals("At+Vel", StatFormula.defaultName("At + Vel"))
        assertEquals(14, StatFormula.defaultName("máx(At, AtE) + Vel + Df").length)
    }

    @Test
    fun examplesAllWork() {
        FormulaExample.entries.forEach { ex ->
            assertNotNull(ex.text, Formula.ok(ex.text))
            assertNotNull(ex.text, Formula.ok(ex.text)!!.value(mon("Garchomp")))
        }
        // "Cuántos stats llegan a 100": Garchomp, At, Vel y PS.
        assertEquals(3.0, value(FormulaExample.HUNDREDS.text, "Garchomp")!!, 0.0)
    }

    private val sweeper = StatFormula(1, "At+Vel", "At + Vel")
    private val ratio = StatFormula(2, "At/AtE", "At / AtE")

    @Test
    fun bookMeasures() {
        val book = FormulaBook.of(listOf(sweeper, ratio, StatFormula(3, "Mal", "At +")), white)
        assertTrue(book.has(1) && book.has(2))
        assertFalse(book.has(3)) // la que no se entiende no cuenta
        val info = book.info(1)!!
        assertTrue(info.integers)
        assertEquals(0, info.decimals)
        // De cuánto a cuánto, entre las especies (sin formas: Deoxys Ataque no cuenta).
        val species = white.filter { !it.isForm }
        assertEquals(species.minOf { it.attack + it.speed }.toDouble(), info.lo!!, 0.0)
        assertEquals(species.maxOf { it.attack + it.speed }.toDouble(), info.hi!!, 0.0)
        assertFalse(book.info(2)!!.integers)
        assertTrue(book.info(2)!!.decimals > 0)
        assertEquals("232", book.column(1)!!.cell(mon("Garchomp"), TestDex.dex).text)
        assertEquals("At+Vel", book.column(1)!!.headerIn(5))
    }

    @Test
    fun sortsAndFilters() {
        val book = FormulaBook.of(listOf(sweeper), white)
        fun v(m: Mon) = (m.attack + m.speed).toDouble()
        val sorted = Query(sortFormula = 1, descending = true).apply(white, book = book)
        assertEquals(white.count { !it.isForm }, sorted.size)
        assertEquals(sorted.maxOf(::v), v(sorted.first()), 0.0)
        assertTrue(sorted.zipWithNext().all { (a, b) -> v(a) >= v(b) })
        val up = Query(sortFormula = 1).apply(white, book = book)
        assertEquals(sorted.minOf(::v), v(up.first()), 0.0)
        // Que lleguen a 250.
        val fast = Query(formulaRanges = mapOf(1 to ValueRange(min = 250.0))).apply(white, book = book)
        assertTrue(fast.isNotEmpty())
        assertTrue(fast.all { v(it) >= 250 })
        assertEquals(white.count { !it.isForm && v(it) >= 250 }, fast.size)
        // Entre 200 y 210, las dos puntas dentro.
        val band = Query(formulaRanges = mapOf(1 to ValueRange(200.0, 210.0))).apply(white, book = book)
        assertEquals(white.count { !it.isForm && v(it) in 200.0..210.0 }, band.size)
        // Una fórmula que ya no está ni filtra ni ordena.
        assertEquals(
            Query().apply(white).map { it.id },
            Query(sortFormula = 9, formulaRanges = mapOf(9 to ValueRange(min = 999.0))).apply(white, book = book).map { it.id },
        )
        // Las fichas de los filtros.
        val chips = Query(formulaRanges = mapOf(1 to ValueRange(min = 250.0))).activeFilters(TestDex.dex, 5, true, book)
        assertEquals(listOf("At+Vel ≥ 250"), chips.map { it.label })
        assertEquals(FilterGroup.STATS, chips.single().group)
        assertTrue(chips.single().remove(Query(formulaRanges = mapOf(1 to ValueRange(min = 250.0)))).formulaRanges.isEmpty())
        assertTrue(FilterGroup.STATS.clear(Query(formulaRanges = mapOf(1 to ValueRange(min = 1.0)))).formulaRanges.isEmpty())
    }

    @Test
    fun sortKeys() {
        val q = Query().sortedBy(SortKey.ByFormula(1), true)
        assertEquals(SortKey.ByFormula(1), q.sortKey)
        assertTrue(q.descending)
        val back = q.sortedBy(SortKey.ByMetric(Metric.SPEED), true)
        assertEquals(SortKey.ByMetric(Metric.SPEED), back.sortKey)
        assertNull(back.sortFormula)
        // Al borrar la fórmula, vuelve al número.
        val gone = Query(sortFormula = 1, descending = true, formulaRanges = mapOf(1 to ValueRange(1.0, null), 2 to ValueRange(null, 3.0)))
            .withoutFormula(1)
        assertEquals(SortKey.ByMetric(Metric.NATIONAL), gone.sortKey)
        assertFalse(gone.descending)
        assertEquals(setOf(2), gone.formulaRanges.keys)
    }

    @Test
    fun columns() {
        val book = FormulaBook.of(listOf(sweeper, ratio), white)
        val layout = ListLayout(columns = listOf(ListColumn.HP, FormulaRef(1), FormulaRef(7)))
        // La que no está (7) no sale.
        val shown = layout.shown(5, true, SortKey.ByMetric(Metric.NATIONAL), book)
        assertEquals(listOf(ListColumn.HP, book.column(1)), shown.map { it.column })
        // Ordenar por una fórmula que no está puesta: su columna al final, de paso.
        val byRatio = layout.shown(5, true, SortKey.ByFormula(2), book)
        assertEquals(book.column(2), byRatio.last().column)
        assertTrue(byRatio.last().extra)
        // Ordenar por una que ya está: no se repite.
        assertEquals(2, layout.shown(5, true, SortKey.ByFormula(1), book).size)
        assertEquals(listOf(ListColumn.HP, FormulaRef(7)), layout.withoutFormula(1).columns)
        // Una fórmula se pone delante, tras los tipos (a la vista); sin tipos, la primera.
        assertEquals(
            listOf(ListColumn.TYPES, FormulaRef(2), ListColumn.HP),
            ListLayout(columns = listOf(ListColumn.TYPES, ListColumn.HP)).toggle(FormulaRef(2)).columns,
        )
        assertEquals(listOf(FormulaRef(2), ListColumn.HP), ListLayout(columns = listOf(ListColumn.HP)).toggle(FormulaRef(2)).columns)
        assertEquals(listOf(ListColumn.HP, ListColumn.SPEED), ListLayout(columns = listOf(ListColumn.HP)).toggle(ListColumn.SPEED).columns)
        // Un juego de un toque deja tus fórmulas detrás.
        val preset = layout.withPreset(ColumnPreset.TRAINING.columns)
        assertEquals(ColumnPreset.TRAINING.columns, preset.fixed)
        assertEquals(listOf(FormulaRef(1), FormulaRef(7)), preset.columns.filterIsInstance<FormulaRef>())
    }

    @Test
    fun saved() {
        val list = listOf(sweeper, StatFormula(5, "Muro", "PS + Df + DfE"))
        assertEquals(list, StateCodec.decodeFormulas(StateCodec.encodeFormulas(list)))
        assertEquals(emptyList<StatFormula>(), StateCodec.decodeFormulas("basura"))
        assertEquals(emptyList<StatFormula>(), StateCodec.decodeFormulas(null))
        // Sin nombre, el de la fórmula.
        assertEquals("PS+Df", StateCodec.decodeFormulas("""[{"id":3,"text":"PS + Df"}]""").single().name)
        val q = Query(sortFormula = 5, descending = true, formulaRanges = mapOf(5 to ValueRange(200.0, null), 1 to ValueRange(null, 1.5)))
        val back = StateCodec.decodeQuery(StateCodec.encode(q))
        assertEquals(q.sortFormula, back.sortFormula)
        assertEquals(q.formulaRanges, back.formulaRanges)
        assertEquals(q.formulaRanges, StateCodec.decodeRoute(StateCodec.encodeRoute(q)).formulaRanges)
        val l = ListLayout(columns = listOf(ListColumn.TYPES, FormulaRef(5), ListColumn.SPEED))
        assertEquals(l, StateCodec.decodeLayout(StateCodec.encode(l)))
        // Lo de antes de la 0.19.0 se lee igual.
        assertNull(StateCodec.decodeQuery("""{"sort":"SPEED"}""").sortFormula)
    }
}

class FormulaStatsTest {
    private val white = TestDex.white().filter { !it.isForm }

    @Test
    fun preview() {
        val stats = FormulaStats.of(Formula.ok("At + Vel")!!, white)
        assertEquals(white.size, stats.ranked.size)
        assertEquals(0, stats.missing)
        assertEquals(white.maxOf { it.attack + it.speed }.toDouble(), stats.hi!!, 0.0)
        assertEquals(white.minOf { it.attack + it.speed }.toDouble(), stats.lo!!, 0.0)
        assertTrue(stats.ranked.zipWithNext().all { (a, b) -> a.second >= b.second })
        val sorted = white.map { (it.attack + it.speed).toDouble() }.sorted()
        assertEquals((sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2, stats.median!!, 0.0)
        // El histograma cuenta a todos.
        val bins = stats.bins(24)
        assertEquals(24, bins.size)
        assertEquals(white.size, bins.sumOf { it.count })
        assertEquals(white.count { it.attack + it.speed >= 200 }, stats.count(ValueRange(min = 200.0)))
        // Con pocos enteros, una barra por valor.
        val hundreds = FormulaStats.of(Formula.ok(FormulaExample.HUNDREDS.text)!!, white)
        val hb = hundreds.bins(24)
        assertEquals((hundreds.hi!! - hundreds.lo!! + 1).toInt(), hb.size)
        assertEquals(white.size, hb.sumOf { it.count })
        // Los que no dan nada.
        val evs = FormulaStats.of(Formula.ok("EVs")!!, TestDex.gen(2))
        assertEquals(TestDex.gen(2).size, evs.missing)
        assertTrue(evs.bins().isEmpty())
        // Decimales para acotar: con At / AtE, sí.
        assertTrue(FormulaStats.of(Formula.ok("At / AtE")!!, white).decimals > 0)
        assertEquals(0, stats.decimals)
    }
}

class FormulaRankTest {
    @Test
    fun rankAmongSpecies() {
        val white = TestDex.white()
        val book = FormulaBook.of(listOf(StatFormula(1, "Vel", "Vel")), white)
        val info = book.info(1)!!
        val species = white.filter { !it.isForm }
        val fastest = species.maxOf { it.speed }.toDouble()
        assertEquals(1 to species.size, info.rank(fastest))
        // Garchomp (102): uno más que los que son más rápidos que él.
        val g = species.first { it.name == "Garchomp" }
        assertEquals(species.count { it.speed > 102 } + 1, info.rank(g.speed.toDouble()).first)
        // El más lento, el último (o empatado con los que dan lo mismo).
        val slowest = species.minOf { it.speed }.toDouble()
        assertEquals(species.count { it.speed > slowest } + 1, info.rank(slowest).first)
    }
}

/** La habilidad pedida en los filtros: también la oculta, solo la normal o solo la oculta (0.19.0). */
class AbilityWayTest {
    @Test
    fun hiddenOrNot() {
        val white = TestDex.white()
        val roughSkin = TestDex.dex.abilitiesIn(5).first { it.n == "Piel Tosca" }.id
        fun names(way: AbilityWay, no: Boolean = false) = Query(
            abilities = if (no) Pick(no = setOf(roughSkin)) else Pick(setOf(roughSkin)),
            abilityWay = way,
        ).apply(white).map { it.name }.toSet()
        // Garchomp la tiene oculta; Sharpedo, normal.
        assertTrue(setOf("Garchomp", "Sharpedo").all { it in names(AbilityWay.ANY) })
        assertTrue("Sharpedo" in names(AbilityWay.NORMAL) && "Garchomp" !in names(AbilityWay.NORMAL))
        assertTrue("Garchomp" in names(AbilityWay.HIDDEN) && "Sharpedo" !in names(AbilityWay.HIDDEN))
        // Tachada "solo como oculta": Sharpedo entra (no la tiene oculta), Garchomp no.
        assertTrue("Sharpedo" in names(AbilityWay.HIDDEN, no = true) && "Garchomp" !in names(AbilityWay.HIDDEN, no = true))
        // En la Gen 4 no hay ocultas: no filtra.
        val g4 = TestDex.gen(4)
        assertEquals(
            Query(abilities = Pick(setOf(roughSkin))).apply(g4).map { it.id },
            Query(abilities = Pick(setOf(roughSkin)), abilityWay = AbilityWay.HIDDEN).apply(g4).map { it.id },
        )
        // La ficha y su guardado.
        val q = Query(abilities = Pick(setOf(roughSkin)), abilityWay = AbilityWay.HIDDEN)
        assertTrue("Habilidad: solo como oculta" in q.activeFilters(TestDex.dex, 5, true).map { it.label })
        assertTrue(q.activeFilters(TestDex.dex, 4, true).none { it.label.startsWith("Habilidad:") })
        assertEquals(AbilityWay.HIDDEN, StateCodec.decodeQuery(StateCodec.encode(q)).abilityWay)
        assertEquals(AbilityWay.ANY, FilterGroup.ABILITIES.clear(q).abilityWay)
    }
}
