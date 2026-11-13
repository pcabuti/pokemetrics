package com.pokemetrics.app.model

import java.text.Normalizer

data class Bounds(val min: Int, val max: Int)

enum class EvoState(val label: String) {
    FINAL("Totalmente evolucionados (o sin evolución)"),
    CAN_EVOLVE("Pueden evolucionar"),
    ALONE("Sin familia evolutiva"),
}

enum class AttackStyle(val label: String) {
    PHYSICAL("Físicos (más Ataque)"),
    SPECIAL("Especiales (más At. Esp.)"),
    MIXED("Mixtos (se llevan 10 o menos)"),
}

enum class GenderKind(val label: String) {
    BOTH("Macho y hembra"),
    MALE_ONLY("Solo macho"),
    FEMALE_ONLY("Solo hembra"),
    GENDERLESS("Sin sexo"),
}

enum class Category(val label: String) {
    REGULAR("Normales"),
    BABY("Bebés"),
    LEGENDARY("Legendarios"),
    MYTHICAL("Singulares"),
}

/** Hasta dónde has llegado en Pokémon Blanco y lo que da para conseguir. */
object Progress {
    /** Cada medalla (0 a 8): hasta qué punto de la aventura (orden de los lugares) se llega con ella. */
    private val WHITE = listOf(50, 80, 100, 150, 190, 230, 250, 284, 310)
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
        return WHITE.indexOfFirst { o <= it }.takeIf { it >= 0 } ?: 8
    }

    fun reachable(a: Availability, step: Int): Boolean = reachable(a.phase, a.order, step)

    fun reachable(phase: Phase, order: Int?, step: Int): Boolean = when {
        step >= FINISHED -> phase == Phase.PRE || phase == Phase.POST
        phase != Phase.PRE -> false
        else -> (order ?: Int.MAX_VALUE) <= WHITE[step]
    }
}

/** Todo lo que se ha elegido en la lista: búsqueda, orden y filtros. */
data class Query(
    val search: String = "",
    val sort: Metric = Metric.NATIONAL,
    val descending: Boolean = false,
    val showForms: Boolean = false,
    // En el juego
    val hidePost: Boolean = false,
    val hideTrade: Boolean = false,
    val hideMissing: Boolean = false,
    val onlyRegional: Boolean = false,
    val progress: Int? = null,
    // Tipos
    val types: Set<String> = emptySet(),
    val typesAll: Boolean = false,
    val typesNot: Set<String> = emptySet(),
    val typeCount: Int? = null,
    // Origen
    val gens: Set<Int> = emptySet(),
    // Evolución
    val stages: Set<Int> = emptySet(),
    val evoState: EvoState? = null,
    val evolvesBy: Set<EvoCat> = emptySet(),
    val reachedBy: Set<EvoCat> = emptySet(),
    // Rangos (stats, físico, captura...): valores en las unidades de Metric.value
    val ranges: Map<Metric, Bounds> = emptyMap(),
    val style: AttackStyle? = null,
    // Debilidades
    val weakTo: Set<String> = emptySet(),
    val resists: Set<String> = emptySet(),
    val immuneTo: Set<String> = emptySet(),
    val hasX4: Boolean = false,
    // Habilidades
    val abilities: Set<Int> = emptySet(),
    // Movimientos: los aprende todos (en el juego, o en algún juego de la generación)
    val moves: Set<Int> = emptySet(),
    // Cría
    val eggGroups: Set<String> = emptySet(),
    val genders: Set<GenderKind> = emptySet(),
    // Categoría
    val categories: Set<Category> = emptySet(),
    // Entrenamiento
    val evStats: Set<Int> = emptySet(),
    val growth: Set<String> = emptySet(),
    val colors: Set<String> = emptySet(),
) {
    /** [learn]: lo que puede aprender cada uno (null: aún no se sabe y no se filtra por ello). */
    fun matches(m: Mon, learn: MoveIndex? = null): Boolean {
        val gen = m.gen
        if (!showForms && m.isForm) return false

        m.availability?.let { a ->
            if (hidePost && a.phase == Phase.POST) return false
            if (hideTrade && a.phase == Phase.TRADE) return false
            if (hideMissing && a.phase == Phase.NONE) return false
            if (onlyRegional && m.regional == null) return false
            progress?.let { if (!Progress.reachable(a, it)) return false }
        }

        val keys = m.types.map { it.key }
        if (types.isNotEmpty()) {
            val ok = if (typesAll) keys.containsAll(types) else keys.any { it in types }
            if (!ok) return false
        }
        if (typesNot.isNotEmpty() && keys.any { it in typesNot }) return false
        typeCount?.let { if (keys.size != it) return false }

        if (gens.isNotEmpty() && m.originGen !in gens) return false

        if (stages.isNotEmpty() && m.stage !in stages) return false
        when (evoState) {
            EvoState.FINAL -> if (!m.fullyEvolved) return false
            EvoState.CAN_EVOLVE -> if (m.fullyEvolved) return false
            EvoState.ALONE -> if (m.hasFamily) return false
            null -> {}
        }
        if (evolvesBy.isNotEmpty() && m.outgoing.none { it in evolvesBy }) return false
        if (reachedBy.isNotEmpty() && m.incoming.none { it.cat in reachedBy }) return false

        for ((metric, b) in ranges) {
            if (!metric.availableIn(gen, m.availability != null)) continue
            val v = metric.value(m) ?: return false
            if (v < b.min || v > b.max) return false
        }
        when (style) {
            AttackStyle.PHYSICAL -> if (m.attack <= m.spAttack) return false
            AttackStyle.SPECIAL -> if (m.spAttack <= m.attack) return false
            AttackStyle.MIXED -> if (kotlin.math.abs(m.attack - m.spAttack) > 10) return false
            null -> {}
        }

        val weak = (m.weak4 + m.weak2).map { it.key }
        if (weakTo.isNotEmpty() && weak.none { it in weakTo }) return false
        val resist = (m.resist2 + m.resist4 + m.immune).map { it.key }
        if (resists.isNotEmpty() && !resist.containsAll(resists)) return false
        if (immuneTo.isNotEmpty() && !m.immune.map { it.key }.containsAll(immuneTo)) return false
        if (hasX4 && m.weak4.isEmpty()) return false

        if (gen >= 3 && abilities.isNotEmpty() && m.abilities.none { it.id in abilities }) return false
        if (moves.isNotEmpty() && learn != null && !learn.movesOf(m).containsAll(moves)) return false

        if (gen >= 2) {
            if (eggGroups.isNotEmpty() && m.speciesEntry.eg.none { it in eggGroups }) return false
            if (genders.isNotEmpty() && genderKind(m.genderRate) !in genders) return false
        }

        if (categories.isNotEmpty() && category(m) !in categories) return false

        if (gen >= 3 && evStats.isNotEmpty()) {
            val evs = m.evs ?: return false
            if (evStats.none { evs[it] > 0 }) return false
        }
        if (growth.isNotEmpty() && m.speciesEntry.grw !in growth) return false
        if (colors.isNotEmpty() && m.speciesEntry.col !in colors) return false
        return true
    }

    /** Filtra, busca y ordena. */
    fun apply(mons: List<Mon>, learn: MoveIndex? = null): List<Mon> {
        val needle = TextSearch.normalize(search)
        val number = search.trim().toIntOrNull()
        val found = mons.filter { m ->
            matches(m, learn) && (needle.isEmpty() || TextSearch.matches(m, needle, number))
        }
        return found.sortedWith(comparator())
    }

    fun comparator(): Comparator<Mon> {
        val tie = compareBy<Mon>({ it.number }, { it.id })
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
