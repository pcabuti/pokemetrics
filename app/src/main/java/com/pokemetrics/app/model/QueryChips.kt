package com.pokemetrics.app.model

/** Un filtro puesto, como se enseña en la fila de encima de la lista (tocarlo lo quita). */
class ActiveFilter(val label: String, val remove: (Query) -> Query)

val STAT_NAMES = listOf("PS", "Ataque", "Defensa", "At. Esp.", "Def. Esp.", "Velocidad")

fun Query.activeFilters(dex: Dex, gen: Int, hasGame: Boolean): List<ActiveFilter> {
    val out = ArrayList<ActiveFilter>()
    fun add(label: String, remove: (Query) -> Query) {
        out += ActiveFilter(label, remove)
    }
    fun typeNames(keys: Set<String>, joiner: String) =
        dex.typesIn(MAX_GEN).filter { it.key in keys }.joinToString(joiner) { it.name }

    if (hasGame) {
        progress?.let { add("Con ${Progress.label(it).lowercase()}") { q -> q.copy(progress = null) } }
        if (hidePost) add("Sin los de después de la historia") { it.copy(hidePost = false) }
        if (hideTrade) add("Sin los de intercambio") { it.copy(hideTrade = false) }
        if (hideMissing) add("Sin los que no están") { it.copy(hideMissing = false) }
        if (onlyRegional) add("Solo Pokédex regional") { it.copy(onlyRegional = false) }
    }
    if (showForms) add("Con formas") { it.copy(showForms = false) }
    if (types.isNotEmpty()) add("Tipo " + typeNames(types, if (typesAll) " y " else " o ")) {
        it.copy(types = emptySet(), typesAll = false)
    }
    if (typesNot.isNotEmpty()) add("Sin " + typeNames(typesNot, ", ")) { it.copy(typesNot = emptySet()) }
    typeCount?.let { add(if (it == 1) "Un solo tipo" else "Dos tipos") { q -> q.copy(typeCount = null) } }
    if (gens.isNotEmpty()) add("Gen " + gens.sorted().joinToString(", ")) { it.copy(gens = emptySet()) }
    if (stages.isNotEmpty()) add("Etapa " + stages.sorted().joinToString(", ")) { it.copy(stages = emptySet()) }
    evoState?.let { add(it.label) { q -> q.copy(evoState = null) } }
    if (evolvesBy.isNotEmpty()) add("Evoluciona por " + evolvesBy.sorted().joinToString(", ") { it.label.lowercase() }) {
        it.copy(evolvesBy = emptySet())
    }
    if (reachedBy.isNotEmpty()) add("Se llega por " + reachedBy.sorted().joinToString(", ") { it.label.lowercase() }) {
        it.copy(reachedBy = emptySet())
    }
    for ((metric, b) in ranges.entries.sortedBy { it.key.ordinal }) {
        val text = when (metric) {
            Metric.WEIGHT -> "Peso ${decimal(b.min)}–${decimal(b.max)} kg"
            Metric.HEIGHT -> "Altura ${decimal(b.min)}–${decimal(b.max)} m"
            else -> "${metric.shortIn(gen)} ${b.min}–${b.max}"
        }
        add(text) { it.copy(ranges = it.ranges - metric) }
    }
    style?.let { add(it.label) { q -> q.copy(style = null) } }
    if (weakTo.isNotEmpty()) add("Débil a " + typeNames(weakTo, " o ")) { it.copy(weakTo = emptySet()) }
    if (resists.isNotEmpty()) add("Resiste " + typeNames(resists, " y ")) { it.copy(resists = emptySet()) }
    if (immuneTo.isNotEmpty()) add("Inmune a " + typeNames(immuneTo, " y ")) { it.copy(immuneTo = emptySet()) }
    if (hasX4) add("Con debilidad ×4") { it.copy(hasX4 = false) }
    if (gen >= 3 && abilities.isNotEmpty()) {
        add("Habilidad " + abilities.map { dex.abilityName(it) }.sorted().joinToString(" o ")) {
            it.copy(abilities = emptySet())
        }
    }
    if (gen >= 2 && eggGroups.isNotEmpty()) {
        add("Huevo " + eggGroups.map { dex.eggGroupName(it) }.sorted().joinToString(" o ")) {
            it.copy(eggGroups = emptySet())
        }
    }
    if (gen >= 2 && genders.isNotEmpty()) add(genders.sorted().joinToString(" o ") { it.label }) {
        it.copy(genders = emptySet())
    }
    if (categories.isNotEmpty()) add(categories.sorted().joinToString(" o ") { it.label }) {
        it.copy(categories = emptySet())
    }
    if (gen >= 3 && evStats.isNotEmpty()) add("Da EVs de " + evStats.sorted().joinToString(" o ") { STAT_NAMES[it] }) {
        it.copy(evStats = emptySet())
    }
    if (growth.isNotEmpty()) add("Crecimiento " + growth.map { dex.growthName(it) }.joinToString(" o ")) {
        it.copy(growth = emptySet())
    }
    if (colors.isNotEmpty()) add("Color " + colors.map { dex.colorName(it).lowercase() }.joinToString(" o ")) {
        it.copy(colors = emptySet())
    }
    return out
}

/** La misma búsqueda y orden, sin ningún filtro. */
fun Query.cleared(): Query = Query(search = search, sort = sort, descending = descending)

/**
 * Los filtros por secciones (las de la pantalla de filtros): cuántos hay
 * puestos en cada una (contados como las fichas de encima de la lista) y
 * quitarlos de una sección sin tocar las demás.
 */
enum class FilterGroup(val label: String) {
    GAME("Juego"),
    TYPES("Tipos"),
    STATS("Stats"),
    DEFENSE("Debilidades"),
    EVOLUTION("Evolución"),
    ABILITIES("Habilidades"),
    BODY("Físico"),
    ORIGIN("Origen"),
    BREEDING("Cría"),
    TRAINING("Entrenamiento");

    fun availableIn(gen: Int, hasGame: Boolean): Boolean = when (this) {
        GAME -> hasGame
        ABILITIES -> gen >= 3
        BREEDING -> gen >= 2
        else -> true
    }

    fun count(q: Query, gen: Int, hasGame: Boolean): Int {
        if (!availableIn(gen, hasGame)) return 0
        val ranges = q.ranges.keys.count { it.filterGroup() == this }
        return ranges + when (this) {
            GAME -> listOf(q.progress != null, q.hidePost, q.hideTrade, q.hideMissing, q.onlyRegional).count { it }
            TYPES -> listOf(q.types.isNotEmpty(), q.typesNot.isNotEmpty(), q.typeCount != null).count { it }
            STATS -> if (q.style != null) 1 else 0
            DEFENSE -> listOf(q.weakTo.isNotEmpty(), q.resists.isNotEmpty(), q.immuneTo.isNotEmpty(), q.hasX4).count { it }
            EVOLUTION -> listOf(q.stages.isNotEmpty(), q.evoState != null, q.evolvesBy.isNotEmpty(), q.reachedBy.isNotEmpty())
                .count { it }
            ABILITIES -> if (q.abilities.isNotEmpty()) 1 else 0
            BODY -> 0
            ORIGIN -> listOf(q.showForms, q.gens.isNotEmpty(), q.categories.isNotEmpty()).count { it }
            BREEDING -> listOf(q.eggGroups.isNotEmpty(), q.genders.isNotEmpty()).count { it }
            TRAINING -> listOf(gen >= 3 && q.evStats.isNotEmpty(), q.growth.isNotEmpty(), q.colors.isNotEmpty()).count { it }
        }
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
            BODY -> q.copy(ranges = ranges)
            ORIGIN -> q.copy(showForms = false, gens = emptySet(), categories = emptySet())
            BREEDING -> q.copy(eggGroups = emptySet(), genders = emptySet())
            TRAINING -> q.copy(ranges = ranges, evStats = emptySet(), growth = emptySet(), colors = emptySet())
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
