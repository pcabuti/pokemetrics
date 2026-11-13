package com.pokemetrics.app.model

/**
 * Un filtro puesto, como se enseña en la fila de encima de la lista (tocarlo
 * lo quita) y en el resumen de su sección en la pantalla de filtros.
 */
class ActiveFilter(val label: String, val group: FilterGroup, val remove: (Query) -> Query)

val STAT_NAMES = listOf("PS", "Ataque", "Defensa", "At. Esp.", "Def. Esp.", "Velocidad")

/** Las etapas de una familia, como se dicen en los filtros. */
val STAGE_NAMES = listOf("Básicos", "1.ª evolución", "2.ª evolución")

fun Query.activeFilters(dex: Dex, gen: Int, hasGame: Boolean): List<ActiveFilter> {
    val out = ArrayList<ActiveFilter>()
    fun add(group: FilterGroup, label: String, remove: (Query) -> Query) {
        out += ActiveFilter(label, group, remove)
    }
    fun typeNames(keys: Set<String>, joiner: String) =
        dex.typesIn(MAX_GEN).filter { it.key in keys }.joinToString(joiner) { it.name }

    if (hasGame) {
        progress?.let { add(FilterGroup.GAME, "Con ${Progress.label(it).lowercase()}") { q -> q.copy(progress = null) } }
        if (hidePost) add(FilterGroup.GAME, "Sin los de después de la historia") { it.copy(hidePost = false) }
        if (hideTrade) add(FilterGroup.GAME, "Sin los de intercambio") { it.copy(hideTrade = false) }
        if (hideMissing) add(FilterGroup.GAME, "Sin los que no están") { it.copy(hideMissing = false) }
        if (onlyRegional) add(FilterGroup.GAME, "Solo Pokédex regional") { it.copy(onlyRegional = false) }
    }
    if (showForms) add(FilterGroup.ORIGIN, "Con formas") { it.copy(showForms = false) }
    if (types.isNotEmpty()) add(FilterGroup.TYPES, "Tipo " + typeNames(types, if (typesAll) " y " else " o ")) {
        it.copy(types = emptySet(), typesAll = false)
    }
    if (typesNot.isNotEmpty()) add(FilterGroup.TYPES, "Sin " + typeNames(typesNot, ", ")) { it.copy(typesNot = emptySet()) }
    typeCount?.let { add(FilterGroup.TYPES, if (it == 1) "Un solo tipo" else "Dos tipos") { q -> q.copy(typeCount = null) } }
    if (gens.isNotEmpty()) add(FilterGroup.ORIGIN, "Gen " + gens.sorted().joinToString(", ")) { it.copy(gens = emptySet()) }
    if (stages.isNotEmpty()) {
        add(FilterGroup.EVOLUTION, stages.sorted().joinToString(" o ") { STAGE_NAMES.getOrElse(it - 1) { "Etapa $it" } }) {
            it.copy(stages = emptySet())
        }
    }
    evoState?.let { add(FilterGroup.EVOLUTION, it.label) { q -> q.copy(evoState = null) } }
    if (evolvesBy.isNotEmpty()) add(FilterGroup.EVOLUTION, "Evoluciona por " + evolvesBy.sorted().joinToString(", ") { it.label.lowercase() }) {
        it.copy(evolvesBy = emptySet())
    }
    if (reachedBy.isNotEmpty()) add(FilterGroup.EVOLUTION, "Se llega por " + reachedBy.sorted().joinToString(", ") { it.label.lowercase() }) {
        it.copy(reachedBy = emptySet())
    }
    for ((metric, b) in ranges.entries.sortedBy { it.key.ordinal }) {
        val text = when (metric) {
            Metric.WEIGHT -> "Peso ${decimal(b.min)}–${decimal(b.max)} kg"
            Metric.HEIGHT -> "Altura ${decimal(b.min)}–${decimal(b.max)} m"
            else -> "${metric.shortIn(gen)} ${b.min}–${b.max}"
        }
        add(metric.filterGroup(), text) { it.copy(ranges = it.ranges - metric) }
    }
    style?.let { add(FilterGroup.STATS, it.label) { q -> q.copy(style = null) } }
    if (weakTo.isNotEmpty()) add(FilterGroup.DEFENSE, "Débil a " + typeNames(weakTo, " o ")) { it.copy(weakTo = emptySet()) }
    if (resists.isNotEmpty()) add(FilterGroup.DEFENSE, "Resiste " + typeNames(resists, " y ")) { it.copy(resists = emptySet()) }
    if (immuneTo.isNotEmpty()) add(FilterGroup.DEFENSE, "Inmune a " + typeNames(immuneTo, " y ")) { it.copy(immuneTo = emptySet()) }
    if (hasX4) add(FilterGroup.DEFENSE, "Con debilidad ×4") { it.copy(hasX4 = false) }
    if (gen >= 3 && abilities.isNotEmpty()) {
        add(FilterGroup.ABILITIES, "Habilidad " + abilities.map { dex.abilityName(it) }.sorted().joinToString(" o ")) {
            it.copy(abilities = emptySet())
        }
    }
    if (moves.isNotEmpty()) {
        add(FilterGroup.MOVES, "Aprende " + moves.map { dex.moveName(it) }.sorted().joinToString(" y ")) {
            it.copy(moves = emptySet())
        }
    }
    if (gen >= 2 && eggGroups.isNotEmpty()) {
        add(FilterGroup.BREEDING, "Huevo " + eggGroups.map { dex.eggGroupName(it) }.sorted().joinToString(" o ")) {
            it.copy(eggGroups = emptySet())
        }
    }
    if (gen >= 2 && genders.isNotEmpty()) add(FilterGroup.BREEDING, genders.sorted().joinToString(" o ") { it.label }) {
        it.copy(genders = emptySet())
    }
    if (categories.isNotEmpty()) add(FilterGroup.ORIGIN, categories.sorted().joinToString(" o ") { it.label }) {
        it.copy(categories = emptySet())
    }
    if (gen >= 3 && evStats.isNotEmpty()) add(FilterGroup.TRAINING, "Da EVs de " + evStats.sorted().joinToString(" o ") { STAT_NAMES[it] }) {
        it.copy(evStats = emptySet())
    }
    if (growth.isNotEmpty()) add(FilterGroup.TRAINING, "Crecimiento " + growth.map { dex.growthName(it).lowercase() }.joinToString(" o ")) {
        it.copy(growth = emptySet())
    }
    if (colors.isNotEmpty()) add(FilterGroup.ORIGIN, "Color " + colors.map { dex.colorName(it).lowercase() }.joinToString(" o ")) {
        it.copy(colors = emptySet())
    }
    return out
}

/** La misma búsqueda y orden, sin ningún filtro. */
fun Query.cleared(): Query = Query(search = search, sort = sort, descending = descending)

/**
 * Las secciones de la pantalla de filtros, en su orden: lo que hay puesto en
 * cada una son las fichas de [activeFilters] con su [ActiveFilter.group], y
 * [clear] quita las de una sin tocar las demás.
 */
enum class FilterGroup(val label: String) {
    GAME("En el juego"),
    TYPES("Tipos"),
    STATS("Stats base"),
    DEFENSE("Debilidades y resistencias"),
    EVOLUTION("Evolución"),
    ABILITIES("Habilidades"),
    MOVES("Movimientos"),
    TRAINING("Entrenamiento"),
    BREEDING("Cría"),
    ORIGIN("Categoría y origen"),
    BODY("Físico");

    fun availableIn(gen: Int, hasGame: Boolean): Boolean = when (this) {
        GAME -> hasGame
        ABILITIES -> gen >= 3
        BREEDING -> gen >= 2
        else -> true
    }

    fun clear(q: Query): Query {
        val ranges = q.ranges.filterKeys { it.filterGroup() != this }
        return when (this) {
            GAME -> q.copy(progress = null, hidePost = false, hideTrade = false, hideMissing = false, onlyRegional = false)
            TYPES -> q.copy(types = emptySet(), typesAll = false, typesNot = emptySet(), typeCount = null)
            STATS -> q.copy(ranges = ranges, style = null)
            DEFENSE -> q.copy(ranges = ranges, weakTo = emptySet(), resists = emptySet(), immuneTo = emptySet(), hasX4 = false)
            EVOLUTION -> q.copy(stages = emptySet(), evoState = null, evolvesBy = emptySet(), reachedBy = emptySet())
            ABILITIES -> q.copy(abilities = emptySet())
            MOVES -> q.copy(moves = emptySet())
            BODY -> q.copy(ranges = ranges)
            ORIGIN -> q.copy(showForms = false, gens = emptySet(), categories = emptySet(), colors = emptySet())
            BREEDING -> q.copy(eggGroups = emptySet(), genders = emptySet())
            TRAINING -> q.copy(ranges = ranges, evStats = emptySet(), growth = emptySet())
        }
    }
}

/** En qué sección de filtros está el rango de cada métrica. */
fun Metric.filterGroup(): FilterGroup = when (this) {
    Metric.WEAKNESSES, Metric.RESISTANCES -> FilterGroup.DEFENSE
    Metric.WEIGHT, Metric.HEIGHT -> FilterGroup.BODY
    Metric.CAPTURE_RATE -> FilterGroup.TRAINING
    else -> FilterGroup.STATS
}
