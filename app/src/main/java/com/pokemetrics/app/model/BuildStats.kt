package com.pokemetrics.app.model

import kotlin.math.floor
import kotlin.math.sqrt

/**
 * Lo estadístico de una columna de la cobertura del build (suyo, 0.16.2:
 * "debajo de la tabla... información estadística. La media, el total, la
 * desviación, etc."): de lo que quita un ataque (o el mejor de cada fila) a
 * cada fila, cada una con su peso (1 por tipo o combinación; o los Pokémon de
 * aquí que son así).
 */
data class ColumnStats(
    /** Cuántos cuentan (la suma de los pesos). */
    val n: Int,
    /** Lo de la potencia: null si el ataque no tiene una que contar. */
    val total: Double?,
    val mean: Double?,
    /** Desviación típica de la población (están todos: no es una muestra). */
    val sd: Double?,
    val min: Double?,
    /** Cuartiles y mediana, interpolando entre los dos de al lado (como la hoja de cálculo). */
    val q1: Double?,
    val median: Double?,
    val q3: Double?,
    val max: Double?,
    /** Cuántos de cada eficacia. */
    val hits: Map<Hit, Int>,
) {
    /** Coeficiente de variación: la desviación entre la media (cuanto más bajo, más parejo pega). */
    val cv: Double? get() = if (mean != null && sd != null && mean > 0.0) sd / mean else null

    /** Una casilla: la potencia final (null si no tiene), la eficacia ×100 y su peso. */
    data class Cell(val power: Double?, val times: Int, val weight: Int)

    companion object {
        fun of(cells: List<Cell>): ColumnStats {
            val w = cells.filter { it.weight > 0 }
            val n = w.sumOf { it.weight }
            val hits = Hit.entries.associateWith { h -> w.filter { Hit.of(it.times) == h }.sumOf { it.weight } }
            if (n == 0 || w.any { it.power == null }) {
                return ColumnStats(n, null, null, null, null, null, null, null, null, hits)
            }
            // Cada fila, tantas veces como su peso: así la media, la desviación y los cuartiles salen solos.
            val xs = w.flatMap { c -> List(c.weight) { c.power!! } }.sorted()
            val total = xs.sum()
            val mean = total / n
            val sd = sqrt(xs.sumOf { (it - mean) * (it - mean) } / n)
            return ColumnStats(
                n = n,
                total = total,
                mean = mean,
                sd = sd,
                min = xs.first(),
                q1 = quantile(xs, 0.25),
                median = quantile(xs, 0.5),
                q3 = quantile(xs, 0.75),
                max = xs.last(),
                hits = hits,
            )
        }

        /** El cuantil [p] de [sorted] (ordenados), con interpolación lineal (el de la hoja de cálculo). */
        fun quantile(sorted: List<Double>, p: Double): Double {
            if (sorted.size == 1) return sorted[0]
            val h = (sorted.size - 1) * p
            val lo = floor(h).toInt()
            val hi = minOf(lo + 1, sorted.size - 1)
            return sorted[lo] + (h - lo) * (sorted[hi] - sorted[lo])
        }
    }
}

/** Las columnas de estadística de la cobertura: una por ataque que cuenta y, al final, la del mejor de cada fila. */
@JvmName("coverageStatsByTypes")
fun BuildView.coverageStats(dex: Dex, rows: List<Pair<List<PokeType>, Int>>): List<ColumnStats> =
    coverageStats(dex, rows.map { (types, w) -> Target(types) to w })

/** Lo mismo contra rivales concretos (0.19.1: con sus defensas, si se cuentan). */
fun BuildView.coverageStats(dex: Dex, rows: List<Pair<Target, Int>>): List<ColumnStats> {
    val perAttack = counting.map { a ->
        ColumnStats.of(
            rows.map { (t, w) ->
                val e = a.effectiveness(dex, gen, t.types)
                ColumnStats.Cell(a.against(e, t), e, w)
            },
        )
    }
    val best = ColumnStats.of(
        rows.map { (t, w) ->
            val b = best(dex, t)
            ColumnStats.Cell(b?.second, b?.first?.effectiveness(dex, gen, t.types) ?: 100, w)
        },
    )
    return perAttack + best
}

/**
 * La velocidad frente a los de aquí (de Claude, 0.16.2, del banco: "la
 * velocidad frente a otros, a quién adelanta"): la suya contra la de cada
 * Pokémon del contexto al mismo nivel, con un reparto de referencia.
 */
object SpeedTiers {
    /** Cómo se supone que van los otros. */
    enum class Bench(val label: String, val short: String) {
        NEUTRAL("Los otros sin EVs ni naturaleza (IV 31)", "sin EVs ni naturaleza"),
        MAX("Los otros a tope (IV 31, 252 EVs y naturaleza que la sube)", "a tope"),

        /** Gen 1-2: DV 15 sin experiencia de stats, como el suyo aquí. */
        OLD("Los otros como él (DV 15, sin experiencia de stats)", "DV 15"),
    }

    private val SPEED_UP = Nature.entries.first { it.percent(5) > 100 }
    private val SPEED_DOWN = Nature.entries.first { it.percent(5) < 100 }

    fun benches(gen: Int): List<Bench> = if (gen <= 2) listOf(Bench.OLD) else listOf(Bench.NEUTRAL, Bench.MAX)

    /** La velocidad de [m] a [level] según [bench]. */
    fun speed(m: Mon, level: Int, gen: Int, bench: Bench): Int = when {
        gen <= 2 || bench == Bench.OLD -> StatCalc.statOld(5, m.speed, 15, level)
        bench == Bench.MAX -> StatCalc.stat(5, m.speed, Build.MAX_IV, Build.USEFUL_EV, level, SPEED_UP)
        else -> StatCalc.stat(5, m.speed, Build.MAX_IV, 0, level, null)
    }

    /** De lo más lenta a lo más rápida que puede ser la suya (Gen 3+: IV, EVs y naturaleza). */
    fun range(m: Mon, level: Int, gen: Int): IntRange =
        if (gen <= 2) StatCalc.statOld(5, m.speed, 0, level)..StatCalc.statOld(5, m.speed, 15, level)
        else StatCalc.stat(5, m.speed, 0, 0, level, SPEED_DOWN)..StatCalc.stat(5, m.speed, Build.MAX_IV, Build.USEFUL_EV, level, SPEED_UP)

    /** Cuántos van más lentos (les adelanta), igual y más rápidos (le adelantan). */
    data class Tally(val slower: Int, val tie: Int, val faster: Int) {
        val total: Int get() = slower + tie + faster
    }

    /** Los otros: los de aquí sin su misma especie (con ella sería un espejo). */
    fun field(mon: Mon, mons: List<Mon>): List<Mon> = mons.filter { !it.isForm && it.number != mon.number }

    fun tally(mine: Int, field: List<Mon>, level: Int, gen: Int, bench: Bench): Tally {
        val s = field.map { speed(it, level, gen, bench) }
        return Tally(s.count { it < mine }, s.count { it == mine }, s.count { it > mine })
    }

    /**
     * La escalera de alrededor: los [n] más cercanos por encima (de más a menos),
     * los que empatan y los [n] más cercanos por debajo, cada uno con su velocidad.
     */
    data class Ladder(val above: List<Pair<Mon, Int>>, val ties: List<Pair<Mon, Int>>, val below: List<Pair<Mon, Int>>)

    fun ladder(mine: Int, field: List<Mon>, level: Int, gen: Int, bench: Bench, n: Int = 3): Ladder {
        val s = field.map { it to speed(it, level, gen, bench) }
        return Ladder(
            above = s.filter { it.second > mine }.sortedWith(compareBy<Pair<Mon, Int>>({ it.second }, { it.first.number })).take(n).reversed(),
            ties = s.filter { it.second == mine }.sortedBy { it.first.number },
            below = s.filter { it.second < mine }.sortedWith(compareByDescending<Pair<Mon, Int>> { it.second }.thenBy { it.first.number }).take(n),
        )
    }
}
