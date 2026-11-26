package com.pokemetrics.app.model

/**
 * Lo que dice de sus IV lo que se ve de una cría (0.20.0, suyo: "darme los stats a nivel 1 que me puedan descartar o
 * no, que deba subirlo de nivel para comprobar sus stats, o si mandarla al juez"; y "poder simplemente poner los
 * stats, naturaleza y sexo y la app ya me diga si debo investigar más o qué debo hacer").
 *
 * - Sus stats a un nivel, sin EVs (recién nacida, o subida con Caramelos Raros o en la guardería, que no dan EVs):
 *   cada stat sale de su IV con la fórmula de [StatCalc] (Gen 3+); los IV que dan ese stat son los posibles.
 * - Su característica (Gen 4-5, en la ficha): el stat con el IV más alto (si empatan, uno de ellos, según el PID) y
 *   ese IV mod 5 (Bulbapedia, "Characteristic"). Así, si el resto no es 1, ningún IV es 31.
 * - Lo que dice el juez de la Estación Engranaje (Blanco, tras los créditos): el stat o stats con el IV más alto
 *   (todos los que empatan), en qué tramo está ese IV (0-15, 16-25, 26-30, 31) y el tramo de la suma de los seis
 *   (Bulbapedia "Stats judge"; Smogon, "B/W Tips and Tricks"; las palabras, WikiDex, "Ciudad Mayólica").
 */
data class Characteristic(val stat: Int, val mod: Int) {
    val text: String get() = TEXTS[stat][mod]

    /** Los IV que puede tener su stat (el más alto): "1, 6, 11, 16, 21, 26 o 31". */
    val values: List<Int> get() = (mod..31 step 5).toList()

    companion object {
        /** Por stat de la app (PS, At, Df, AtE, DfE, Vel) y por resto: los textos de Diamante/Perla y Negro/Blanco. */
        val TEXTS: List<List<String>> = listOf(
            listOf("Le encanta comer", "A menudo se duerme", "Duerme mucho", "Suele desordenar cosas", "Le gusta relajarse"),
            listOf("Orgulloso de su fuerza", "Le gusta revolverse", "A veces se enfada", "Le gusta luchar", "Tiene mal genio"),
            listOf("Cuerpo resistente", "Buen fajador", "Muy persistente", "Muy resistente", "Muy perseverante"),
            listOf("Extremadamente curioso", "Travieso", "Muy astuto", "A menudo está en Babia", "Muy melindroso"),
            listOf("Voluntarioso", "Algo orgulloso", "Muy insolente", "Odia perder", "Un poco cabezota"),
            listOf("Le gusta correr", "Oído siempre alerta", "Impetuoso y bobo", "Es un poco payaso", "Huye rápido"),
        )

        val ALL: List<Characteristic> = (0 until 6).flatMap { s -> (0 until 5).map { Characteristic(s, it) } }

        /** Las que pueden ir con un 31 (resto 1). */
        val WITH_31: List<Characteristic> = (0 until 6).map { Characteristic(it, 1) }
    }
}

/** Lo que dice el juez: los stats que nombra (los del IV más alto), el tramo de ese IV y el de la suma (null: no lo apuntas). */
data class JudgeSaid(val best: Set<Int> = emptySet(), val tier: Int? = null, val total: Int? = null) {
    val empty: Boolean get() = best.isEmpty() && total == null

    companion object {
        val TIERS = listOf(0..15, 16..25, 26..30, 31..31)
        /** "Es ~ en ese aspecto", de menos a más. */
        val TIER_WORDS = listOf("bueno", "bastante bueno", "fantástico", "inmejorable")
        val TOTALS = listOf(0..90, 91..120, 121..150, 151..186)
        /** "Este Pokémon tiene un potencial ~", de menos a más. */
        val TOTAL_WORDS = listOf("no está nada mal", "superior a la media", "excelente", "extraordinario")
    }
}

/** Lo que ves de una cría: su nivel, sus stats (los que apuntes), su característica y lo que dice el juez. */
data class ChildSeen(
    val level: Int = 1,
    val stats: Map<Int, Int> = emptyMap(),
    val characteristic: Characteristic? = null,
    val judge: JudgeSaid? = null,
) {
    val empty: Boolean get() = stats.isEmpty() && characteristic == null && (judge == null || judge.empty)
}

/** A qué nivel su stat dice si vale: el nivel y los valores del stat que quieren decir que vale. */
data class LevelCheck(val level: Int, val goodStats: List<Int>, val badStats: List<Int>)

object IvDeduce {
    private const val MAX_SUM = 186

    /** Su stat a un nivel sin EVs; sin naturaleza (null), neutra. */
    fun stat(i: Int, base: Int, iv: Int, level: Int, nature: Nature?): Int =
        StatCalc.stat(i, base, iv, 0, level, nature)

    /** Si un IV da ese stat; sin saber la naturaleza, con cualquiera (×0,9, ×1, ×1,1). */
    fun matches(i: Int, base: Int, iv: Int, level: Int, nature: Nature?, value: Int): Boolean {
        if (i == 0 || nature != null) return stat(i, base, iv, level, nature) == value
        val core = (2 * base + iv) * level / 100 + 5
        return listOf(90, 100, 110).any { core * it / 100 == value }
    }

    /**
     * Los IV posibles de cada stat (6 × 32) con lo que se ve. Si algún stat se queda sin ninguno, algo está mal
     * apuntado ([contradiction]).
     */
    fun possible(base: List<Int>, nature: Nature?, seen: ChildSeen): Array<BooleanArray> {
        val cand = Array(6) { i ->
            BooleanArray(32) { iv ->
                val v = seen.stats[i]
                v == null || matches(i, base[i], iv, seen.level, nature, v)
            }
        }
        val ch = seen.characteristic
        val judge = seen.judge?.takeIf { !it.empty }
        val best = judge?.best.orEmpty()
        val total = judge?.total?.let { JudgeSaid.TOTALS[it] }
        // Sin nada que junte los stats, cada uno por su lado.
        if (ch == null && best.isEmpty() && total == null) return cand
        val out = Array(6) { BooleanArray(32) }
        // El IV más alto ([top]): la característica y el juez lo fijan; sin ellos (solo la suma), sin tope.
        val tops: List<Int> = if (ch == null && best.isEmpty()) listOf(-1) else (0..31).toList()
        for (top in tops) {
            if (top >= 0) {
                if (ch != null && top % 5 != ch.mod) continue
                val tier = judge?.tier
                if (best.isNotEmpty() && tier != null && top !in JudgeSaid.TIERS[tier]) continue
            }
            val allowed = Array(6) { i ->
                BooleanArray(32) { iv ->
                    if (!cand[i][iv]) return@BooleanArray false
                    if (top < 0) return@BooleanArray true
                    var ok = iv <= top
                    if (ch != null && i == ch.stat) ok = ok && iv == top
                    if (best.isNotEmpty()) ok = ok && (if (i in best) iv == top else iv < top)
                    ok
                }
            }
            if (allowed.any { a -> a.none { it } }) continue
            if (total == null) {
                for (i in 0 until 6) for (iv in 0..31) if (allowed[i][iv]) out[i][iv] = true
                continue
            }
            // La suma: lo que pueden sumar los otros cinco, y si con este IV cabe en el tramo.
            for (i in 0 until 6) {
                var others = BooleanArray(MAX_SUM + 1).also { it[0] = true }
                for (k in 0 until 6) {
                    if (k == i) continue
                    val next = BooleanArray(MAX_SUM + 1)
                    for (s in 0..MAX_SUM) {
                        if (!others[s]) continue
                        for (iv in 0..31) if (allowed[k][iv] && s + iv <= MAX_SUM) next[s + iv] = true
                    }
                    others = next
                }
                for (iv in 0..31) {
                    if (!allowed[i][iv]) continue
                    if (total.any { t -> t - iv in 0..MAX_SUM && others[t - iv] }) out[i][iv] = true
                }
            }
        }
        return out
    }

    /** Algún stat sin ningún IV posible: lo apuntado no cuadra. */
    fun contradiction(possible: Array<BooleanArray>): Boolean = possible.any { a -> a.none { it } }

    /** Si vale: todos los posibles dentro del rango (true), ninguno (false) o depende (null). */
    fun status(possible: BooleanArray, range: IvRange): Boolean? {
        val ivs = (0..31).filter { possible[it] }
        if (ivs.isEmpty()) return null
        return when {
            ivs.all { range.accepts(it) } -> true
            ivs.none { range.accepts(it) } -> false
            else -> null
        }
    }

    /** Los IV posibles en corto: "18-31", "21, 26 o 31", "31". */
    fun describe(possible: BooleanArray): String {
        val runs = ArrayList<IntRange>()
        var start = -1
        for (iv in 0..32) {
            val on = iv <= 31 && possible[iv]
            if (on && start < 0) start = iv
            if (!on && start >= 0) {
                runs += start..(iv - 1)
                start = -1
            }
        }
        val parts = runs.flatMap { r ->
            when {
                r.first == r.last -> listOf("${r.first}")
                r.last - r.first == 1 -> listOf("${r.first}", "${r.last}")
                else -> listOf("${r.first}-${r.last}")
            }
        }
        return joinOr(parts)
    }

    fun joinOr(parts: List<String>): String = when (parts.size) {
        0 -> ""
        1 -> parts[0]
        else -> parts.dropLast(1).joinToString(", ") + " o " + parts.last()
    }

    /**
     * Lo que su stat a un nivel dice de si vale: los valores que quieren decir que vale y los que no (los que salen
     * con los dos no deciden). Sin naturaleza, de los stats que no son PS no se puede decir.
     */
    fun split(i: Int, base: Int, nature: Nature?, possible: BooleanArray, range: IvRange, level: Int): Pair<Set<Int>, Set<Int>>? {
        if (i != 0 && nature == null) return null
        val good = HashSet<Int>()
        val bad = HashSet<Int>()
        for (iv in 0..31) {
            if (!possible[iv]) continue
            val s = stat(i, base, iv, level, nature)
            if (range.accepts(iv)) good += s else bad += s
        }
        return (good - bad) to (bad - good)
    }

    /** Si a ese nivel su stat dice del todo si vale (entre los IV posibles que valen y los que no): con qué valores. */
    fun tellsAt(i: Int, base: Int, nature: Nature?, possible: BooleanArray, range: IvRange, level: Int): LevelCheck? {
        if (i != 0 && nature == null) return null
        val good = HashSet<Int>()
        val bad = HashSet<Int>()
        for (iv in 0..31) {
            if (!possible[iv]) continue
            val s = stat(i, base, iv, level, nature)
            if (range.accepts(iv)) good += s else bad += s
        }
        if (good.isEmpty() || bad.isEmpty()) return null
        return if (good.none { it in bad }) LevelCheck(level, good.sorted(), bad.sorted()) else null
    }

    /** El nivel más bajo (después de [from]) al que su stat dice del todo si vale; null si ya se sabe o si ni a 100. */
    fun levelToTell(i: Int, base: Int, nature: Nature?, possible: BooleanArray, range: IvRange, from: Int): LevelCheck? {
        if (i != 0 && nature == null) return null
        for (level in (from + 1)..100) tellsAt(i, base, nature, possible, range, level)?.let { return it }
        return null
    }

    /**
     * Si el juez lo diría seguro: con cada cosa que puede decir (si nombra este stat, en qué tramo; si no lo nombra,
     * que es menos que el más alto), los IV posibles valen todos o ninguno. Devuelve los tramos que, nombrándolo,
     * quieren decir que vale (y fuera de ellos, o sin nombrarlo, no vale); null si no lo diría seguro.
     */
    fun judgeTells(possible: BooleanArray, range: IvRange): List<Int>? {
        val goodTiers = ArrayList<Int>()
        for ((t, tier) in JudgeSaid.TIERS.withIndex()) {
            val named = tier.filter { possible[it] }
            if (named.isNotEmpty()) {
                val good = named.count { range.accepts(it) }
                if (good != 0 && good != named.size) return null
                if (good > 0) goodTiers += t
            }
            // Sin nombrarlo: menos que lo más alto de ese tramo.
            val below = (0 until tier.last).filter { possible[it] }
            if (below.any { range.accepts(it) }) return null
        }
        return goodTiers.takeIf { it.isNotEmpty() }
    }

    /** La experiencia al empezar un nivel, por ritmo de crecimiento (Bulbapedia, "Experience"); el nivel 1, 0. */
    fun experience(growth: String, n: Int): Int {
        if (n <= 1) return 0
        val c = n.toLong() * n * n
        val v: Long = when (growth) {
            "fast" -> 4 * c / 5
            "medium" -> c
            "medium-slow" -> 6 * c / 5 - 15L * n * n + 100L * n - 140
            "slow" -> 5 * c / 4
            "slow-then-very-fast" -> when {
                n < 50 -> c * (100 - n) / 50
                n < 68 -> c * (150 - n) / 100
                n < 98 -> c * ((1911 - 10 * n) / 3) / 500
                else -> c * (160 - n) / 100
            }
            "fast-then-very-slow" -> when {
                n < 15 -> c * ((n + 1) / 3 + 24) / 50
                n < 36 -> c * (n + 14) / 50
                else -> c * (n / 2 + 32) / 50
            }
            else -> c
        }
        return v.coerceAtLeast(0).toInt()
    }
}
