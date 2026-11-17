package com.pokemetrics.app.model

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

// Tus fórmulas (suyo, 0.19.0: "combinar varios stats, y que lleguen mínimo a
// tanto, o ordenar por suma de stats, o incluso que yo pueda poner una fórmula
// matemática para ordenar"): con los stats y otros datos de cada Pokémon se
// escribe una cuenta ("At + Vel", "máx(At, AtE) + Vel", "PS × Df / 100"...).
// Cada una tiene un nombre corto (la cabecera de su columna) y sirve para
// ordenar la lista, como columna y para filtrar por lo que da.

/** Una fórmula tuya: [name], corto, es la cabecera de su columna. */
data class StatFormula(val id: Int, val name: String, val text: String) {
    companion object {
        /** El nombre si no se pone ninguno: la fórmula misma, sin espacios y corta. */
        fun defaultName(text: String): String {
            val compact = text.filterNot { it.isWhitespace() }
            return if (compact.length <= 14) compact else compact.take(13) + "…"
        }
    }
}

/** Lo que se puede usar en una fórmula: [key] es como se escribe (y sale en el teclado). */
enum class FormulaVar(
    val key: String,
    val label: String,
    /** Otras formas de escribirlo (sin mayúsculas ni acentos). */
    val aliases: List<String>,
    /** Es uno de los seis stats o el total (la primera fila del teclado). */
    val stat: Boolean,
    private val read: (Mon) -> Double?,
) {
    HP("PS", "PS", listOf("hp", "vida"), true, { it.hp.toDouble() }),
    ATTACK("At", "Ataque", listOf("ataque", "atk", "atq"), true, { it.attack.toDouble() }),
    DEFENSE("Df", "Defensa", listOf("defensa", "def"), true, { it.defense.toDouble() }),
    SP_ATTACK("AtE", "Ataque Especial (en la Gen 1, el Especial)", listOf("ataqueespecial", "atesp", "spa", "esp", "especial"), true, { it.spAttack.toDouble() }),
    SP_DEFENSE("DfE", "Defensa Especial (en la Gen 1, el Especial)", listOf("defensaespecial", "dfesp", "defesp", "spd"), true, { it.spDefense.toDouble() }),
    SPEED("Vel", "Velocidad", listOf("velocidad", "spe", "speed"), true, { it.speed.toDouble() }),
    TOTAL("Total", "Total de stats (en la Gen 1, el Especial una vez)", emptyList(), true, { it.total.toDouble() }),
    WEIGHT("Peso", "Peso en kg", listOf("kg"), false, { it.entry.w / 10.0 }),
    HEIGHT("Altura", "Altura en m", listOf("alto"), false, { it.entry.h / 10.0 }),
    CAPTURE("Captura", "Ratio de captura (3 a 255: más alto, más fácil)", listOf("ratio"), false, { it.speciesEntry.cr.toDouble() }),
    WEAKNESSES("Debilidades", "Cuántos tipos le hacen ×2 o ×4", listOf("deb", "debil"), false, { it.weaknessCount.toDouble() }),
    RESISTANCES("Resistencias", "Cuántos tipos le hacen ×½, ×¼ o ×0", listOf("res", "resist"), false, { it.resistanceCount.toDouble() }),
    EVS("EVs", "EVs que da al derrotarlo (desde la Gen 3)", emptyList(), false, { m -> m.evs?.sum()?.toDouble() }),
    STAGE("Etapa", "Etapa evolutiva (1, 2 o 3)", emptyList(), false, { it.stage.toDouble() }),
    GENERATION("Gen", "Generación en la que apareció", listOf("generacion"), false, { it.originGen.toDouble() });

    fun value(m: Mon): Double? = read(m)
}

/** Las funciones: van con paréntesis, con sus cosas separadas por comas. */
enum class FormulaFn(
    val key: String,
    val aliases: List<String>,
    val arity: IntRange,
    /** Lo que hace, con un ejemplo. */
    val help: String,
) {
    MAX("máx", listOf("max", "maximo", "mayor"), 1..32, "el mayor: máx(At, AtE)"),
    MIN("mín", listOf("min", "minimo", "menor"), 1..32, "el menor: mín(Df, DfE)"),
    SUM("suma", listOf("sum", "sumar"), 1..32, "la suma: suma(At, AtE, Vel)"),
    AVG("media", listOf("promedio", "avg", "mean"), 1..32, "la media: media(Df, DfE)"),
    SQRT("raíz", listOf("raiz", "sqrt"), 1..1, "la raíz cuadrada: raíz(PS × Df)"),
    ABS("abs", listOf("absoluto"), 1..1, "sin signo: abs(At − AtE)"),
    ROUND("redondear", listOf("round", "redondea"), 1..1, "al entero más cercano: redondear(Peso)"),
    IF("si", listOf("if"), 3..3, "si(condición, si se cumple, si no): si(At > AtE, At, AtE)"),
}

/** Algo que no se entiende, con dónde está en el texto ([start] a [end], sin incluir). */
data class FormulaError(val message: String, val start: Int, val end: Int)

private class FormulaException(val error: FormulaError) : Exception(error.message)

/** Una fórmula ya leída: se calcula para cada Pokémon. */
class CompiledFormula internal constructor(val text: String, private val expr: Expr) {
    /** Lo que usa (para avisar de lo que no hay en una generación). */
    val vars: Set<FormulaVar> = expr.vars()

    /** Lo que da para [m] (null: no se puede, como dividir entre 0 o los EVs en la Gen 1). */
    fun value(m: Mon): Double? = expr.eval(m)?.takeIf { it.isFinite() }
}

/** Lo que sale de leer una fórmula: o se puede calcular, o dice qué falla. */
sealed interface FormulaResult {
    data class Ok(val formula: CompiledFormula) : FormulaResult
    data class Bad(val error: FormulaError) : FormulaResult
}

object Formula {
    /** Lee [text]: el resultado o lo que falla (en palabras, y dónde). */
    fun compile(text: String): FormulaResult = try {
        val tokens = Lexer(text).tokens()
        if (tokens.size == 1) throw FormulaException(FormulaError("Escribe una fórmula: por ejemplo, At + Vel.", 0, text.length))
        FormulaResult.Ok(CompiledFormula(text, Parser(tokens, text).parse()))
    } catch (e: FormulaException) {
        FormulaResult.Bad(e.error)
    }

    fun ok(text: String): CompiledFormula? = (compile(text) as? FormulaResult.Ok)?.formula

    /** Sin mayúsculas, sin acentos y sin puntos ni rayas: "Máx" → "max", "At.E" → "ate". */
    internal fun normalize(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(marks, "")
            .filter { it.isLetterOrDigit() }

    private val marks = Regex("\\p{M}+")

    private val varNames: Map<String, FormulaVar> = buildMap {
        FormulaVar.entries.forEach { v -> (listOf(v.key) + v.aliases).forEach { put(normalize(it), v) } }
    }
    private val fnNames: Map<String, FormulaFn> = buildMap {
        FormulaFn.entries.forEach { f -> (listOf(f.key) + f.aliases).forEach { put(normalize(it), f) } }
    }

    internal fun variable(name: String): FormulaVar? = varNames[normalize(name)]
    internal fun function(name: String): FormulaFn? = fnNames[normalize(name)]
    internal fun known(name: String): Boolean = normalize(name).let { it in varNames || it in fnNames }

    /** Lo que más se parece a [name] (para "¿querías decir...?"): una o dos letras de diferencia. */
    internal fun suggest(name: String): String? {
        val n = normalize(name)
        if (n.isEmpty()) return null
        val all = varNames.mapValues { it.value.key } + fnNames.mapValues { it.value.key }
        val best = all.entries.minByOrNull { distance(n, it.key) } ?: return null
        val limit = if (n.length <= 3) 1 else 2
        return best.value.takeIf { distance(n, best.key) <= limit }
    }

    private fun distance(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]
            d[0] = i
            for (j in 1..b.length) {
                val keep = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = keep
            }
        }
        return d[b.length]
    }

    /**
     * Cómo se escribe un valor: enteros con puntos de miles ("12.345"),
     * decimales con coma y sin ceros de más ("1,25"; con 100 o más, uno).
     */
    fun format(v: Double): String {
        val rounded = Math.round(v)
        if (abs(v - rounded) < 1e-9) return formatInt(rounded)
        val decimals = if (abs(v) >= 100) 1 else 2
        val scale = 10.0.pow(decimals)
        val r = Math.round(v * scale) / scale
        if (abs(r - Math.round(r)) < 1e-9) return formatInt(Math.round(r))
        val whole = if (r < 0) -floor(-r) else floor(r)
        val frac = Math.round(abs(r - whole) * scale).toString().padStart(decimals, '0').trimEnd('0')
        val sign = if (r < 0 && whole == 0.0) "-" else ""
        return sign + formatInt(whole.toLong()) + "," + frac
    }
}

// ---- Por dentro: las piezas del texto, la lectura y el cálculo.

private enum class Kind { NUM, ID, OP, OPEN, CLOSE, SEP, END }

private class Token(val kind: Kind, val text: String, val start: Int, val end: Int, val num: Double = 0.0)

private class Lexer(private val s: String) {
    private var i = 0

    fun tokens(): List<Token> {
        val out = mutableListOf<Token>()
        while (true) {
            while (i < s.length && s[i].isWhitespace()) i++
            if (i >= s.length) break
            val c = s[i]
            val start = i
            when {
                c.isDigit() || (c == '.' && i + 1 < s.length && s[i + 1].isDigit()) -> out += number()
                c.isLetter() -> out += identifier(out)
                c == '(' || c == '[' -> { i++; out += Token(Kind.OPEN, "(", start, i) }
                c == ')' || c == ']' -> { i++; out += Token(Kind.CLOSE, ")", start, i) }
                c == ',' || c == ';' -> { i++; out += Token(Kind.SEP, ",", start, i) }
                else -> out += operator()
            }
        }
        out += Token(Kind.END, "", s.length, s.length)
        return out
    }

    /** "12", "1.5", "1,5" (la coma entre dos cifras es decimal; si no, separa). */
    private fun number(): Token {
        val start = i
        while (i < s.length && s[i].isDigit()) i++
        if (i + 1 < s.length && (s[i] == '.' || s[i] == ',') && s[i + 1].isDigit()) {
            i++
            while (i < s.length && s[i].isDigit()) i++
        }
        val text = s.substring(start, i)
        return Token(Kind.NUM, text, start, i, text.replace(',', '.').toDouble())
    }

    /**
     * Una palabra ("At", "máx"). Dos seguidas que juntas son algo conocido
     * ("Ataque Especial") cuentan como una.
     */
    private fun identifier(before: List<Token>): Token {
        val start = i
        while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '_' || s[i] == '.' && i + 1 < s.length && s[i + 1].isLetter())) i++
        var end = i
        var j = i
        while (j < s.length && s[j] == ' ') j++
        if (j < s.length && s[j].isLetter() && j > i) {
            var k = j
            while (k < s.length && s[k].isLetterOrDigit()) k++
            if (Formula.known(s.substring(start, end) + s.substring(j, k))) {
                i = k
                end = k
            }
        }
        return Token(Kind.ID, s.substring(start, end), start, end)
    }

    private fun operator(): Token {
        val start = i
        val c = s[i]
        val next = s.getOrNull(i + 1)
        fun op(text: String, len: Int): Token {
            i += len
            return Token(Kind.OP, text, start, i)
        }
        return when (c) {
            '+' -> op("+", 1)
            '-', '−', '–' -> op("-", 1)
            '*', '×', '·', '⋅' -> op("*", 1)
            '/', '÷', ':' -> op("/", 1)
            '^' -> op("^", 1)
            '≤' -> op("<=", 1)
            '≥' -> op(">=", 1)
            '≠' -> op("!=", 1)
            '<' -> when (next) {
                '=' -> op("<=", 2)
                '>' -> op("!=", 2)
                else -> op("<", 1)
            }
            '>' -> if (next == '=') op(">=", 2) else op(">", 1)
            '=' -> if (next == '=') op("=", 2) else op("=", 1)
            '!' -> if (next == '=') op("!=", 2) else throw FormulaException(FormulaError("No entiendo «!»: «distinto de» es !=.", start, start + 1))
            else -> throw FormulaException(FormulaError("No entiendo «$c».", start, start + 1))
        }
    }
}

private val COMPARISONS = setOf("<", ">", "<=", ">=", "=", "!=")

/** Cómo se dice cada operación en los avisos. */
private fun shown(op: String): String = when (op) {
    "*" -> "×"
    "/" -> "÷"
    "-" -> "−"
    "<=" -> "≤"
    ">=" -> "≥"
    "!=" -> "≠"
    else -> op
}

private class Parser(private val t: List<Token>, private val text: String) {
    private var p = 0
    private val here: Token get() = t[p]

    fun parse(): Expr {
        val e = comparison()
        if (here.kind != Kind.END) unexpected()
        return e
    }

    private fun fail(message: String, from: Token, to: Token = from): Nothing =
        throw FormulaException(FormulaError(message, from.start, maxOf(to.end, from.start + 1).coerceAtMost(maxOf(text.length, from.start + 1))))

    /** Algo que no va donde está. */
    private fun unexpected(): Nothing {
        val tok = here
        val prev = t.getOrNull(p - 1)
        when (tok.kind) {
            Kind.CLOSE -> fail("Sobra este paréntesis.", tok)
            Kind.SEP -> fail("Esta coma sobra: solo va entre las cosas de una función, como máx(At, Vel).", tok)
            Kind.NUM, Kind.ID, Kind.OPEN ->
                if (prev != null && (prev.kind == Kind.NUM || prev.kind == Kind.ID || prev.kind == Kind.CLOSE)) {
                    val what = if (tok.kind == Kind.OPEN) "«(»" else "«${tok.text}»"
                    fail("Falta una operación (+, −, ×, ÷) entre «${prev.text}» y $what.", prev, tok)
                } else {
                    fail("No esperaba «${tok.text}» aquí.", tok)
                }
            else -> fail("No esperaba «${tok.text}» aquí.", tok)
        }
    }

    private fun comparison(): Expr {
        var left = additive()
        while (here.kind == Kind.OP && here.text in COMPARISONS) {
            val op = here.text
            p++
            left = Bin(op, left, additive())
        }
        return left
    }

    private fun additive(): Expr {
        var left = multiplicative()
        while (here.kind == Kind.OP && (here.text == "+" || here.text == "-")) {
            val op = here.text
            p++
            left = Bin(op, left, multiplicative())
        }
        return left
    }

    private fun multiplicative(): Expr {
        var left = unary()
        while (here.kind == Kind.OP && (here.text == "*" || here.text == "/")) {
            val op = here.text
            p++
            left = Bin(op, left, unary())
        }
        return left
    }

    private fun unary(): Expr {
        if (here.kind == Kind.OP && (here.text == "-" || here.text == "+")) {
            val minus = here.text == "-"
            p++
            val e = unary()
            return if (minus) Neg(e) else e
        }
        return power()
    }

    private fun power(): Expr {
        val base = primary()
        if (here.kind == Kind.OP && here.text == "^") {
            p++
            return Bin("^", base, unary())
        }
        return base
    }

    private fun primary(): Expr {
        val tok = here
        return when (tok.kind) {
            Kind.NUM -> { p++; Num(tok.num) }
            Kind.OPEN -> {
                p++
                val e = comparison()
                if (here.kind != Kind.CLOSE) {
                    if (here.kind == Kind.END) fail("Falta cerrar este paréntesis.", tok)
                    unexpected()
                }
                p++
                e
            }
            Kind.ID -> identifier(tok)
            Kind.END -> {
                val prev = t.getOrNull(p - 1)
                if (prev != null) fail("Falta algo después de «${shown(prev.text)}».", prev)
                fail("Escribe una fórmula: por ejemplo, At + Vel.", tok)
            }
            Kind.OP -> {
                val prev = t.getOrNull(p - 1)
                if (prev != null && prev.kind == Kind.OP) fail("Sobra «${shown(tok.text)}» después de «${shown(prev.text)}».", tok)
                fail("Falta un número o un stat antes de «${shown(tok.text)}».", tok)
            }
            Kind.CLOSE -> {
                val prev = t.getOrNull(p - 1)
                if (prev != null && prev.kind == Kind.OPEN) fail("Los paréntesis están vacíos.", prev, tok)
                fail("Falta algo antes de este paréntesis.", tok)
            }
            Kind.SEP -> fail("Falta algo antes de esta coma.", tok)
        }
    }

    private fun identifier(tok: Token): Expr {
        p++
        val fn = Formula.function(tok.text)
        val v = Formula.variable(tok.text)
        if (here.kind == Kind.OPEN) {
            if (fn == null) {
                if (v != null) fail("«${v.key}» no es una función: después, una operación (+, −, ×, ÷).", tok, here)
                unknown(tok)
            }
            val open = here
            p++
            val args = mutableListOf<Expr>()
            if (here.kind == Kind.CLOSE) fail("«${fn.key}» va con algo dentro: ${fn.help}.", tok, here)
            while (true) {
                args += comparison()
                when (here.kind) {
                    Kind.SEP -> p++
                    Kind.CLOSE -> break
                    Kind.END -> fail("Falta cerrar este paréntesis.", open)
                    else -> unexpected()
                }
            }
            val close = here
            p++
            if (args.size !in fn.arity) {
                val how = when (fn.arity.first) {
                    1 -> if (fn.arity.last == 1) "una cosa" else "al menos una cosa"
                    3 -> "tres cosas"
                    else -> "${fn.arity.first} cosas"
                }
                fail("«${fn.key}» va con $how: ${fn.help}.", tok, close)
            }
            return Call(fn, args)
        }
        if (v != null) return Var(v)
        if (fn != null) fail("«${fn.key}» va con paréntesis: ${fn.help}.", tok)
        unknown(tok)
    }

    private fun unknown(tok: Token): Nothing {
        val hint = Formula.suggest(tok.text)?.let { " ¿Querías decir «$it»?" } ?: " Toca los de abajo para ver lo que hay."
        fail("No sé qué es «${tok.text}».$hint", tok)
    }
}

internal sealed interface Expr {
    fun eval(m: Mon): Double?
    fun vars(): Set<FormulaVar>
}

private class Num(val v: Double) : Expr {
    override fun eval(m: Mon) = v
    override fun vars() = emptySet<FormulaVar>()
}

private class Var(val v: FormulaVar) : Expr {
    override fun eval(m: Mon) = v.value(m)
    override fun vars() = setOf(v)
}

private class Neg(val e: Expr) : Expr {
    override fun eval(m: Mon) = e.eval(m)?.let { -it }
    override fun vars() = e.vars()
}

private const val EPS = 1e-9

private class Bin(val op: String, val a: Expr, val b: Expr) : Expr {
    override fun eval(m: Mon): Double? {
        val x = a.eval(m) ?: return null
        val y = b.eval(m) ?: return null
        fun yes(c: Boolean) = if (c) 1.0 else 0.0
        return when (op) {
            "+" -> x + y
            "-" -> x - y
            "*" -> x * y
            "/" -> if (abs(y) < EPS) null else x / y
            "^" -> x.pow(y).takeIf { it.isFinite() }
            "<" -> yes(x < y - EPS)
            ">" -> yes(x > y + EPS)
            "<=" -> yes(x <= y + EPS)
            ">=" -> yes(x >= y - EPS)
            "=" -> yes(abs(x - y) < EPS)
            "!=" -> yes(abs(x - y) >= EPS)
            else -> null
        }
    }

    override fun vars() = a.vars() + b.vars()
}

private class Call(val fn: FormulaFn, val args: List<Expr>) : Expr {
    override fun eval(m: Mon): Double? {
        if (fn == FormulaFn.IF) {
            val c = args[0].eval(m) ?: return null
            return if (abs(c) >= EPS) args[1].eval(m) else args[2].eval(m)
        }
        val xs = args.map { it.eval(m) ?: return null }
        return when (fn) {
            FormulaFn.MAX -> xs.maxOrNull()
            FormulaFn.MIN -> xs.minOrNull()
            FormulaFn.SUM -> xs.sum()
            FormulaFn.AVG -> xs.sum() / xs.size
            FormulaFn.SQRT -> if (xs[0] < 0) null else sqrt(xs[0])
            FormulaFn.ABS -> abs(xs[0])
            FormulaFn.ROUND -> Math.round(xs[0]).toDouble()
            FormulaFn.IF -> null
        }
    }

    override fun vars() = args.flatMap { it.vars() }.toSet()
}

/** Lo que se sabe de una fórmula con los Pokémon del contexto: su columna, de cuánto a cuánto da... */
class FormulaInfo internal constructor(
    val formula: StatFormula,
    val compiled: CompiledFormula,
    /** Lo menos y lo más que da (null: no da nada con ninguno). */
    val lo: Double?,
    val hi: Double?,
    /** Todo lo que da son enteros (si no, los rangos van con decimales). */
    val integers: Boolean,
    /** Cuántas letras ocupa lo más largo que da. */
    val chars: Int,
    /** Lo que da cada especie (sin formas), de más a menos: para el puesto de cada uno. */
    private val ranking: DoubleArray,
) {
    /**
     * El puesto de [v] entre las especies de aquí (1: el que más; los empates,
     * el mismo) y de cuántas.
     */
    fun rank(v: Double): Pair<Int, Int> {
        // Cuántos dan más que v (la lista va de más a menos).
        var lo = 0
        var hi = ranking.size
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (ranking[mid] > v + 1e-9) lo = mid + 1 else hi = mid
        }
        return (lo + 1) to ranking.size
    }

    val column: FormulaColumn = FormulaColumn(this)

    /** Con cuántos decimales se acota en los filtros. */
    val decimals: Int get() = decimalsFor(lo, hi, integers)
}

/** Con cuántos decimales se acota algo que va de [lo] a [hi]: con enteros, ninguno; si no, según lo que abarque. */
fun decimalsFor(lo: Double?, hi: Double?, integers: Boolean): Int {
    if (integers || lo == null || hi == null) return 0
    val span = hi - lo
    return when {
        span >= 100 -> 0
        span >= 10 -> 1
        else -> 2
    }
}

/** Una barra del histograma: de [from] a [to], cuántos caen ahí. */
data class FormulaBin(val from: Double, val to: Double, val count: Int) {
    val middle: Double get() = (from + to) / 2
}

/**
 * Lo que da una fórmula con unos Pokémon (la vista previa del editor): de
 * más a menos, cuántos no dan nada, la mediana y el histograma.
 */
class FormulaStats private constructor(
    /** De más a menos (los empates, por número). */
    val ranked: List<Pair<Mon, Double>>,
    /** Cuántos no dan nada (dividir entre 0, datos que no hay en la generación...). */
    val missing: Int,
) {
    val lo: Double? get() = ranked.lastOrNull()?.second
    val hi: Double? get() = ranked.firstOrNull()?.second
    val integers: Boolean = ranked.all { abs(it.second - Math.round(it.second)) < 1e-9 }
    val median: Double? = if (ranked.isEmpty()) null else {
        val n = ranked.size
        (ranked[(n - 1) / 2].second + ranked[n / 2].second) / 2
    }
    val decimals: Int get() = decimalsFor(lo, hi, integers)

    /** Cuántos dan algo dentro de [range]. */
    fun count(range: ValueRange): Int = ranked.count { range.admits(it.second) }

    /**
     * El histograma, en [max] barras como mucho. Con enteros que caben, una
     * barra por valor (los "cuántos stats llegan a 100": 0, 1, 2...).
     */
    fun bins(max: Int = 24): List<FormulaBin> {
        val l = lo ?: return emptyList()
        val h = hi ?: return emptyList()
        if (integers && h - l + 1 <= max) {
            val counts = ranked.groupingBy { Math.round(it.second) }.eachCount()
            return (Math.round(l)..Math.round(h)).map { v -> FormulaBin(v - 0.5, v + 0.5, counts[v] ?: 0) }
        }
        if (h - l < 1e-9) return listOf(FormulaBin(l, h, ranked.size))
        val width = (h - l) / max
        val counts = IntArray(max)
        ranked.forEach { (_, v) -> counts[((v - l) / width).toInt().coerceIn(0, max - 1)]++ }
        return (0 until max).map { i -> FormulaBin(l + i * width, l + (i + 1) * width, counts[i]) }
    }

    companion object {
        fun of(formula: CompiledFormula, mons: List<Mon>): FormulaStats {
            val values = mons.map { it to formula.value(it) }
            val ranked = values.mapNotNull { (m, v) -> v?.let { m to it } }
                .sortedWith(compareByDescending<Pair<Mon, Double>> { it.second }.thenBy { it.first.number }.thenBy { it.first.id })
            return FormulaStats(ranked, values.size - ranked.size)
        }
    }
}

/**
 * Tus fórmulas, leídas y medidas con los Pokémon del contexto. Las que no se
 * entienden (no debería haber: no se guardan) no cuentan.
 */
class FormulaBook private constructor(
    val formulas: List<StatFormula>,
    private val infos: Map<Int, FormulaInfo>,
) {
    fun info(id: Int): FormulaInfo? = infos[id]
    fun has(id: Int): Boolean = id in infos
    fun value(id: Int, m: Mon): Double? = infos[id]?.compiled?.value(m)
    fun column(id: Int): FormulaColumn? = infos[id]?.column
    fun name(id: Int): String? = infos[id]?.formula?.name

    companion object {
        val EMPTY = FormulaBook(emptyList(), emptyMap())

        fun of(formulas: List<StatFormula>, mons: List<Mon>): FormulaBook {
            val infos = formulas.mapNotNull { f ->
                val c = Formula.ok(f.text) ?: return@mapNotNull null
                val values = mons.mapNotNull { c.value(it) }
                // De cuánto a cuánto, entre las especies (como en el editor y en los puestos);
                // lo que dé una forma por fuera cabe igual: la punta de la barra es "sin límite".
                val species = mons.filter { !it.isForm }.mapNotNull { c.value(it) }.sortedDescending()
                f.id to FormulaInfo(
                    formula = f,
                    compiled = c,
                    lo = species.lastOrNull(),
                    hi = species.firstOrNull(),
                    integers = values.all { abs(it - Math.round(it)) < 1e-9 },
                    chars = values.maxOfOrNull { Formula.format(it).length } ?: 1,
                    ranking = species.toDoubleArray(),
                )
            }.toMap()
            return FormulaBook(formulas, infos)
        }
    }
}

/** Una fórmula como columna de la lista: su nombre de cabecera, la cifra a la derecha. */
class FormulaColumn internal constructor(val info: FormulaInfo) : TableCol {
    val id: Int get() = info.formula.id
    override val width: Int = maxOf(info.chars * 6.5 + 10, info.formula.name.length * 5.6 + 10).roundToInt().coerceIn(32, 84)
    override val kind: CellKind get() = CellKind.NUMBER
    override val sortKey: SortKey = SortKey.ByFormula(info.formula.id)
    override fun headerIn(gen: Int): String = info.formula.name
    override fun cell(m: Mon, dex: Dex): Cell = Cell(info.compiled.value(m)?.let(Formula::format) ?: ListColumn.NONE)
    override fun stat(m: Mon): Int? = null
    override fun dots(m: Mon): List<TypeDot> = emptyList()
    override fun phase(m: Mon): Phase? = null
}

/** De cuánto a cuánto tiene que dar una fórmula (null: sin límite por ese lado). */
data class ValueRange(val min: Double? = null, val max: Double? = null) {
    val isEmpty: Boolean get() = min == null && max == null

    fun admits(v: Double): Boolean = (min == null || v >= min - EPS) && (max == null || v <= max + EPS)

    /** "≥ 200", "≤ 80", "150–200". */
    fun text(): String = when {
        min != null && max != null -> "${Formula.format(min)}–${Formula.format(max)}"
        min != null -> "≥ ${Formula.format(min)}"
        max != null -> "≤ ${Formula.format(max)}"
        else -> "Cualquiera"
    }
}

/** Ejemplos para empezar (de un toque ponen el nombre y la fórmula). */
enum class FormulaExample(val title: String, val formulaName: String, val text: String) {
    PHYSICAL_SWEEPER("Barredor físico", "At+Vel", "At + Vel"),
    SPECIAL_SWEEPER("Barredor especial", "AtE+Vel", "AtE + Vel"),
    BEST_SWEEPER("Su mejor ataque y Vel", "Mejor+Vel", "máx(At, AtE) + Vel"),
    WALL("Aguante (PS y defensas)", "Muro", "PS + Df + DfE"),
    BULK("Aguante medio", "Aguante", "PS × (Df + DfE) / 2"),
    MIXED("Mixto", "At+AtE", "At + AtE"),
    WITHOUT_WORST("Total sin su peor stat", "Sin peor", "Total − mín(PS, At, Df, AtE, DfE, Vel)"),
    HUNDREDS("Cuántos stats llegan a 100", "≥100", "(PS ≥ 100) + (At ≥ 100) + (Df ≥ 100) + (AtE ≥ 100) + (DfE ≥ 100) + (Vel ≥ 100)"),
    LEANING("Físico (+) o especial (−)", "At−AtE", "At − AtE"),
}
