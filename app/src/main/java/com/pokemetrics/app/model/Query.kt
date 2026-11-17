package com.pokemetrics.app.model

import java.text.Normalizer

data class Bounds(val min: Int, val max: Int)

/** Todos en positivo (suyo, 0.8.0): lo que se pide se dice; tachado, se excluye. */
enum class EvoState(val label: String) {
    /** Ya no evoluciona (también los solitarios). */
    FINAL("Etapa final"),
    CAN_EVOLVE("Pueden evolucionar"),
    /** Ni evoluciona ni viene de otro. */
    ALONE("Solitarios"),
}

enum class AttackStyle(val label: String, val short: String) {
    PHYSICAL("Físicos (más Ataque)", "físico"),
    SPECIAL("Especiales (más At. Esp.)", "especial"),
    MIXED("Mixtos (se llevan 10 o menos)", "mixto"),
}

/**
 * Cómo tiene que tener la habilidad pedida (suyo, 0.19.0: "debo poder poner
 * si permito o no oculta o solo oculta"). Las ocultas existen desde la Gen 5:
 * antes, esto no filtra.
 */
enum class AbilityWay(val label: String, val chip: String?) {
    ANY("Normal u oculta", null),
    NORMAL("Solo normal", "Habilidad: solo como normal"),
    HIDDEN("Solo oculta", "Habilidad: solo como oculta"),
}

enum class GenderKind(val label: String) {
    BOTH("Macho y hembra"),
    MALE_ONLY("Solo macho"),
    FEMALE_ONLY("Solo hembra"),
    GENDERLESS("Sexo desconocido"),
}

enum class Category(val label: String) {
    REGULAR("Normales"),
    BABY("Bebés"),
    LEGENDARY("Legendarios"),
    MYTHICAL("Singulares"),
}

/**
 * Hasta dónde has llegado en el juego y lo que da para conseguir. El orden de
 * la aventura de cada juego (el de sus lugares, en tools/build_data.py) usa la
 * misma escala: con N medallas se llega hasta [CUTS][N]; tras la historia, 400
 * o más. Así vale igual para Blanco que para Perla.
 */
object Progress {
    /** Cada medalla (0 a 8): hasta qué punto de la aventura (orden de los lugares) se llega con ella. */
    private val CUTS = listOf(50, 80, 100, 150, 190, 230, 250, 284, 310)
    const val FINISHED = 9

    fun label(step: Int): String = when (step) {
        0 -> "Sin medallas"
        1 -> "1 medalla"
        FINISHED -> "Historia acabada"
        else -> "$step medallas"
    }

    /**
     * Las medallas que hacen falta para conseguirlo durante la aventura (0 a 8);
     * null si no se consigue antes de acabar la historia.
     */
    fun badgesFor(a: Availability): Int? = badgesFor(a.phase, a.order)

    fun badgesFor(phase: Phase, order: Int?): Int? {
        if (phase != Phase.PRE) return null
        val o = order ?: return null
        return CUTS.indexOfFirst { o <= it }.takeIf { it >= 0 } ?: 8
    }

    fun reachable(a: Availability, step: Int): Boolean = reachable(a.phase, a.order, step)

    fun reachable(phase: Phase, order: Int?, step: Int): Boolean = when {
        step >= FINISHED -> phase == Phase.PRE || phase == Phase.POST
        phase != Phase.PRE -> false
        else -> (order ?: Int.MAX_VALUE) <= CUTS[step]
    }
}

/**
 * Los filtros, en positivo (suyo, 0.8.0: "prefiero habilitar un filtro de
 * 'conseguibles en el juego' que deshabilitar un 'no conseguibles'"): "Se
 * consigue en el juego" es una opción propia (con: sin los de [Phase.NONE];
 * tachada: solo esos) y "Cuándo" elige entre las demás fases ([WHEN_PHASES]).
 * Por dentro sigue siendo un [Pick] de fases: NONE excluida = se consigue.
 */
val WHEN_PHASES = listOf(Phase.PRE, Phase.POST, Phase.TRADE)

/** Las fases de "Cuándo", como se dicen en los filtros. */
fun Phase.filterLabel(): String = when (this) {
    Phase.PRE -> "Durante la aventura"
    Phase.POST -> "Tras la historia"
    Phase.TRADE -> "Solo intercambiando"
    Phase.NONE -> "Se consigue en el juego"
}

/** "Se consigue en el juego": con (NONE excluida), tachado (solo NONE) o da igual. */
fun Pick<Phase>.obtainable(): Mark = when (Phase.NONE) {
    in no -> Mark.ON
    in yes -> Mark.OUT
    else -> Mark.OFF
}

/** Un toque más en "Se consigue en el juego". Tachado, lo de "Cuándo" ya no cuenta. */
fun Pick<Phase>.cycleObtainable(): Pick<Phase> = when (obtainable()) {
    Mark.OFF -> Pick(yes - Phase.NONE, no + Phase.NONE)
    Mark.ON -> Pick(setOf(Phase.NONE), emptySet())
    Mark.OUT -> Pick(yes - Phase.NONE, no - Phase.NONE)
}

/** Un toque en una fase de "Cuándo": si estaba pedido que no se consiga, eso se quita. */
fun Pick<Phase>.cyclePhase(p: Phase): Pick<Phase> =
    (if (Phase.NONE in yes) Pick(yes - Phase.NONE, no) else this).cycle(p)

/**
 * La tabla "Cuándo y de dónde" de los filtros (suyo, 0.16.5: "¿«Durante la
 * aventura» y «Tras la historia» son el mismo invertido? ¿En qué se diferencia
 * «En la Pokédex regional» de «Durante la aventura»?"): cuántas especies (sin
 * formas) hay en cada fase, de la Pokédex regional o de fuera. Cada una está en
 * una sola fase (lo antes que se tiene), y la Pokédex regional dice de dónde es,
 * no cuándo: los de la aventura son todos de la región, pero no al revés.
 */
class PhaseSplit private constructor(private val counts: Map<Pair<Phase, Boolean>, Int>) {
    fun count(phase: Phase, regional: Boolean): Int = counts[phase to regional] ?: 0

    /** Los de la Pokédex regional (o los de fuera), en todas las fases. */
    fun total(regional: Boolean): Int = Phase.entries.sumOf { count(it, regional) }

    companion object {
        /** Las fases en el orden de la tabla. */
        val ROWS = listOf(Phase.PRE, Phase.POST, Phase.TRADE, Phase.NONE)

        fun of(mons: List<Mon>): PhaseSplit = PhaseSplit(
            mons.asSequence()
                .filter { !it.isForm }
                .mapNotNull { m -> m.availability?.let { it.phase to (m.regional != null) } }
                .groupingBy { it }
                .eachCount(),
        )
    }
}

/** Cómo se llama cada fila de [PhaseSplit] (la de [Phase.NONE], en positivo no tiene sentido). */
fun Phase.rowLabel(): String = if (this == Phase.NONE) "No está en el juego" else filterLabel()

/** Lo que pide una casilla de la tabla: justo esa fase, de la región o de fuera. */
fun Query.isCell(phase: Phase, regional: Boolean): Boolean {
    if (this.regional != regional) return false
    return if (phase == Phase.NONE) phases.obtainable() == Mark.OUT else phases.yes == setOf(phase)
}

/**
 * Tocar una casilla: pide justo eso (otra vez, lo quita). Lo que no es de la
 * aventura no se consigue con medallas: entonces las medallas se quitan, si no
 * la lista saldría vacía.
 */
fun Query.toggleCell(phase: Phase, regional: Boolean): Query =
    if (isCell(phase, regional)) copy(phases = Pick(), regional = null)
    else copy(
        phases = Pick(setOf(phase), emptySet()),
        regional = regional,
        progress = if (phase == Phase.PRE) progress else null,
    )

/** Lo guardado antes de la 0.8.0 podía pedir "no se consiguen" junto con otras fases. */
fun Pick<Phase>.normalized(): Pick<Phase> = if (Phase.NONE in yes && yes.size > 1) Pick(yes - Phase.NONE, no) else this

/** En las fichas de los filtros: "Solo tras la historia"... */
fun Phase.chipYes(): String = when (this) {
    Phase.PRE -> "durante la aventura"
    Phase.POST -> "tras la historia"
    Phase.TRADE -> "intercambiando"
    Phase.NONE -> "los que no se consiguen"
}

/** ... y "Sin los de intercambio". */
fun Phase.chipNo(): String = when (this) {
    Phase.PRE -> "los de la aventura"
    Phase.POST -> "los de después de la historia"
    Phase.TRADE -> "los de intercambio"
    Phase.NONE -> "los que no se consiguen"
}

/** Las fichas de las fases: "Se consiguen en el juego" y luego las de "Cuándo". */
fun <Q> phaseChips(
    phases: Pick<Phase>,
    update: (Q, (Pick<Phase>) -> Pick<Phase>) -> Q,
    add: (String, (Q) -> Q) -> Unit,
) {
    when (phases.obtainable()) {
        Mark.ON -> add("Se consiguen en el juego") { q -> update(q) { it.without(Phase.NONE) } }
        Mark.OUT -> add("No se consiguen en el juego") { q -> update(q) { it.without(Phase.NONE) } }
        Mark.OFF -> Unit
    }
    val rest = Pick(phases.yes - Phase.NONE, phases.no - Phase.NONE)
    pickChips(
        rest, Phase::chipYes, "Solo ", "Sin ", "o", "ni", compareBy<Phase> { it.ordinal },
        { q: Q, f ->
            update(q) { p ->
                val none = p.markOf(Phase.NONE)
                val r = f(Pick(p.yes - Phase.NONE, p.no - Phase.NONE))
                when (none) {
                    Mark.ON -> Pick(r.yes + Phase.NONE, r.no)
                    Mark.OUT -> Pick(r.yes, r.no + Phase.NONE)
                    Mark.OFF -> r
                }
            }
        },
        Phase::chipNo, add,
    )
}

/**
 * Todo lo que se ha elegido en la lista: búsqueda, orden y filtros. Casi
 * todos los filtros son [Pick]: lo que se pide y lo que se excluye; los de sí
 * o no, `Boolean?` (null: da igual).
 */
data class Query(
    val search: String = "",
    val sort: Metric = Metric.NATIONAL,
    /** Ordenar por una de tus fórmulas (0.19.0): manda sobre [sort] mientras exista. */
    val sortFormula: Int? = null,
    val descending: Boolean = false,
    val showForms: Boolean = false,
    // En el juego
    val phases: Pick<Phase> = Pick(),
    /** true: solo los de la Pokédex regional; false: solo los de fuera. */
    val regional: Boolean? = null,
    val progress: Int? = null,
    // Tipos
    val types: Pick<String> = Pick(),
    val typesAll: Boolean = false,
    val typeCount: Int? = null,
    // Origen
    val gens: Pick<Int> = Pick(),
    // Evolución
    val stages: Pick<Int> = Pick(),
    val evoStates: Pick<EvoState> = Pick(),
    val evolvesBy: Pick<EvoCat> = Pick(),
    val reachedBy: Pick<EvoCat> = Pick(),
    // Rangos (stats, físico, captura...): valores en las unidades de Metric.value
    val ranges: Map<Metric, Bounds> = emptyMap(),
    /** Lo que tiene que dar cada una de tus fórmulas (0.19.0), por su número. */
    val formulaRanges: Map<Int, ValueRange> = emptyMap(),
    val styles: Pick<AttackStyle> = Pick(),
    // Debilidades: débil a alguno / a ninguno; resiste todos / ninguno; inmune a todos / a ninguno
    val weakTo: Pick<String> = Pick(),
    val resists: Pick<String> = Pick(),
    val immuneTo: Pick<String> = Pick(),
    val x4: Boolean? = null,
    // Habilidades
    val abilities: Pick<Int> = Pick(),
    /** Cómo cuentan las pedidas y las tachadas: también la oculta, solo la normal o solo la oculta (Gen 5). */
    val abilityWay: AbilityWay = AbilityWay.ANY,
    // Movimientos: aprende todos los pedidos y ninguno de los excluidos (en el juego, o en algún juego de la generación)
    val moves: Pick<Int> = Pick(),
    // Con juego: los pedidos, sin intercambios (todos se tienen con lo del juego); tachado, alguno solo intercambiando
    val movesInGame: Boolean? = null,
    // Cría
    val eggGroups: Pick<String> = Pick(),
    val genders: Pick<GenderKind> = Pick(),
    // Categoría
    val categories: Pick<Category> = Pick(),
    // Entrenamiento
    val evStats: Pick<Int> = Pick(),
    val growth: Pick<String> = Pick(),
    val colors: Pick<String> = Pick(),
) {
    /** Por qué se ordena: tu fórmula, si hay una elegida; si no, la métrica. */
    val sortKey: SortKey get() = sortFormula?.let { SortKey.ByFormula(it) } ?: SortKey.ByMetric(sort)

    /** Ordenada por [key], en el sentido [desc]. */
    fun sortedBy(key: SortKey, desc: Boolean): Query = when (key) {
        is SortKey.ByMetric -> copy(sort = key.metric, sortFormula = null, descending = desc)
        is SortKey.ByFormula -> copy(sortFormula = key.id, descending = desc)
    }

    /** Tocar la cabecera de [key]: si ya se ordenaba por ella, al revés; si no, en su sentido natural. */
    fun toggledSort(key: SortKey): Query = if (sortKey == key) copy(descending = !descending) else sortedBy(key, key.descByDefault)

    /** Sin nada de la fórmula [id] (al borrarla): ni su rango ni ordenar por ella. */
    fun withoutFormula(id: Int): Query = copy(
        formulaRanges = formulaRanges - id,
        sortFormula = sortFormula.takeIf { it != id },
        descending = if (sortFormula == id) false else descending,
        sort = if (sortFormula == id) Metric.NATIONAL else sort,
    )

    /** Solo lo del juego (0.18.4: "En el juego" de la cobertura del build): fases, Pokédex regional y medallas. */
    fun gameOnly(): Query = Query(phases = phases, regional = regional, progress = progress)

    /** Tiene algo del juego puesto. */
    val gameActive: Boolean get() = phases.isNotEmpty || regional != null || progress != null

    /**
     * [learn]: lo que puede aprender cada uno (null: aún no se sabe y no se
     * filtra por ello). [book]: tus fórmulas (las que no están no filtran).
     */
    fun matches(m: Mon, learn: MoveIndex? = null, inGame: MoveIndex? = null, book: FormulaBook = FormulaBook.EMPTY): Boolean {
        val gen = m.gen
        if (!showForms && m.isForm) return false

        m.availability?.let { a ->
            if (!phases.admits(a.phase)) return false
            if (!regional.admits(m.regional != null)) return false
            progress?.let { if (!Progress.reachable(a, it)) return false }
        }

        val keys = m.types.map { it.key }
        if (types.yes.isNotEmpty()) {
            val ok = if (typesAll) keys.containsAll(types.yes) else keys.any { it in types.yes }
            if (!ok) return false
        }
        if (keys.any { it in types.no }) return false
        typeCount?.let { if (keys.size != it) return false }

        if (!gens.admits(m.originGen)) return false

        if (!stages.admits(m.stage)) return false
        if (evoStates.isNotEmpty) {
            val ok = evoStates.anyBy {
                when (it) {
                    EvoState.FINAL -> m.fullyEvolved
                    EvoState.CAN_EVOLVE -> !m.fullyEvolved
                    EvoState.ALONE -> !m.hasFamily
                }
            }
            if (!ok) return false
        }
        if (!evolvesBy.anyBy { it in m.outgoing }) return false
        if (!reachedBy.anyBy { c -> m.incoming.any { it.cat == c } }) return false

        for ((metric, b) in ranges) {
            if (!metric.availableIn(gen, m.availability != null)) continue
            val v = metric.value(m) ?: return false
            if (v < b.min || v > b.max) return false
        }
        for ((id, r) in formulaRanges) {
            if (r.isEmpty || !book.has(id)) continue
            val v = book.value(id, m) ?: return false
            if (!r.admits(v)) return false
        }
        if (styles.isNotEmpty) {
            val ok = styles.anyBy {
                when (it) {
                    AttackStyle.PHYSICAL -> m.attack > m.spAttack
                    AttackStyle.SPECIAL -> m.spAttack > m.attack
                    AttackStyle.MIXED -> kotlin.math.abs(m.attack - m.spAttack) <= 10
                }
            }
            if (!ok) return false
        }

        val weak = (m.weak4 + m.weak2).map { it.key }
        if (!weakTo.admitsAny(weak)) return false
        val resist = (m.resist2 + m.resist4 + m.immune).map { it.key }
        if (!resists.admitsAll(resist)) return false
        if (!immuneTo.admitsAll(m.immune.map { it.key })) return false
        if (!x4.admits(m.weak4.isNotEmpty())) return false

        // Lo que no existe en la generación (habilidades hasta la 2, cría en la 1,
        // EVs de ahora hasta la 2) ni se enseña ni filtra; donde se puede poner,
        // un filtro y su contrario dan siempre el total (0.18.6).
        if (gen >= 3 && abilities.isNotEmpty) {
            // Lo pedido y lo tachado, con las mismas: así un filtro y su contrario siguen dando el total.
            val way = if (gen >= 5) abilityWay else AbilityWay.ANY
            val ids = m.abilities.filter {
                when (way) {
                    AbilityWay.ANY -> true
                    AbilityWay.NORMAL -> !it.hidden
                    AbilityWay.HIDDEN -> it.hidden
                }
            }.map { it.id }
            if (!abilities.admitsAny(ids)) return false
        }
        if (moves.isNotEmpty && learn != null && !moves.admitsAll(learn.movesOf(m))) return false
        if (movesInGame != null && moves.yes.isNotEmpty() && inGame != null) {
            if (inGame.movesOf(m).containsAll(moves.yes) != movesInGame) return false
        }

        if (gen >= 2) {
            if (!eggGroups.admitsAny(m.speciesEntry.eg)) return false
            if (!genders.admits(genderKind(m.genderRate))) return false
        }

        if (!categories.admits(category(m))) return false

        if (gen >= 3 && evStats.isNotEmpty) {
            // Sin EVs sabidos, no da ninguno (tachado, entra).
            val evs = m.evs
            if (!evStats.anyBy { evs != null && evs[it] > 0 }) return false
        }
        if (!growth.admits(m.speciesEntry.grw)) return false
        if (!colors.admits(m.speciesEntry.col)) return false
        return true
    }

    /** Filtra, busca y ordena. */
    fun apply(mons: List<Mon>, learn: MoveIndex? = null, inGame: MoveIndex? = null, book: FormulaBook = FormulaBook.EMPTY): List<Mon> {
        val needle = TextSearch.normalize(search)
        val number = search.trim().toIntOrNull()
        val found = mons.filter { m ->
            matches(m, learn, inGame, book) && (needle.isEmpty() || TextSearch.matches(m, needle, number))
        }
        return found.sortedWith(comparator(book))
    }

    fun comparator(book: FormulaBook = FormulaBook.EMPTY): Comparator<Mon> {
        val tie = compareBy<Mon>({ it.number }, { it.id })
        val formula = sortFormula?.takeIf { book.has(it) }
        if (formula != null) {
            // Lo de la fórmula se calcula una vez por Pokémon.
            val cache = HashMap<Int, Double?>()
            fun v(m: Mon) = cache.getOrPut(m.id) { book.value(formula, m) }
            return Comparator<Mon> { a, b ->
                val va = v(a)
                val vb = v(b)
                when {
                    va == null && vb == null -> 0
                    va == null -> 1
                    vb == null -> -1
                    else -> if (descending) vb.compareTo(va) else va.compareTo(vb)
                }
            }.then(tie)
        }
        if (sort == Metric.NAME) {
            val byName = compareBy<Mon> { TextSearch.normalize(it.displayName) }
            return (if (descending) byName.reversed() else byName).then(tie)
        }
        return Comparator<Mon> { a, b ->
            val va = sort.value(a)
            val vb = sort.value(b)
            when {
                va == null && vb == null -> 0
                va == null -> 1 // los que no tienen valor, siempre al final
                vb == null -> -1
                else -> if (descending) vb.compareTo(va) else va.compareTo(vb)
            }
        }.then(tie)
    }

    companion object {
        fun genderKind(rate: Int): GenderKind = when (rate) {
            -1 -> GenderKind.GENDERLESS
            0 -> GenderKind.MALE_ONLY
            8 -> GenderKind.FEMALE_ONLY
            else -> GenderKind.BOTH
        }

        fun category(m: Mon): Category = when {
            m.mythical -> Category.MYTHICAL
            m.legendary -> Category.LEGENDARY
            m.baby -> Category.BABY
            else -> Category.REGULAR
        }
    }
}

object TextSearch {
    private val marks = "\\p{M}+".toRegex()
    private val separators = "[^a-z0-9♀♂]+".toRegex()

    /** Sin mayúsculas, sin acentos y con los signos como espacios: "Mr. Mime" → "mr mime". */
    fun normalize(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(marks, "")
            .replace(separators, " ")
            .trim()

    fun matches(m: Mon, needle: String, number: Int?): Boolean {
        if (number != null && (m.number == number || m.regional == number)) return true
        val hay = normalize(m.displayName)
        return needle.split(' ').all { it in hay }
    }
}
