package com.pokemetrics.app.model

/**
 * Un filtro puesto, como se enseña en la fila de encima de la lista (tocarlo
 * lo quita) y en el resumen de su sección en la pantalla de filtros.
 */
class ActiveFilter(val label: String, val group: FilterGroup, val remove: (Query) -> Query)

val STAT_NAMES = listOf("PS", "Ataque", "Defensa", "At. Esp.", "Def. Esp.", "Velocidad")

/** Los stats en corto (los EVs que da cada uno: "2 At"). */
val STAT_SHORT = listOf("PS", "At", "Df", "AtE", "DfE", "Vel")

/** Las etapas de una familia, como se dicen en los filtros. */
val STAGE_NAMES = listOf("Básicos", "1.ª evolución", "2.ª evolución")

/**
 * Las fichas de un [Pick]: una con lo pedido ("[yesPrefix]a o b") y otra con
 * lo excluido ("[noPrefix]a ni b"); cada una se quita por separado.
 */
internal fun <Q, T> pickChips(
    pick: Pick<T>,
    label: (T) -> String,
    yesPrefix: String,
    noPrefix: String,
    yesJoin: String = "o",
    noJoin: String = "ni",
    order: Comparator<T>? = null,
    update: (Q, (Pick<T>) -> Pick<T>) -> Q,
    noLabel: (T) -> String = label,
    add: (String, (Q) -> Q) -> Unit,
) {
    fun sorted(values: Set<T>) = if (order != null) values.sortedWith(order) else values.toList()
    fun words(values: Set<T>) = sorted(values).map(label)
    fun cap(s: String) = s.replaceFirstChar { it.uppercase() }
    if (pick.yes.isNotEmpty()) {
        add(cap(yesPrefix + joinWords(words(pick.yes), yesJoin))) { q -> update(q) { Pick(emptySet(), it.no) } }
    }
    if (pick.no.isNotEmpty()) {
        add(cap(noPrefix + joinWords(sorted(pick.no).map(noLabel), noJoin))) { q -> update(q) { Pick(it.yes, emptySet()) } }
    }
}

fun Query.activeFilters(dex: Dex, gen: Int, hasGame: Boolean, book: FormulaBook = FormulaBook.EMPTY): List<ActiveFilter> {
    val out = ArrayList<ActiveFilter>()
    fun add(group: FilterGroup, label: String, remove: (Query) -> Query) {
        out += ActiveFilter(label, group, remove)
    }
    fun <T> chips(
        group: FilterGroup,
        pick: Pick<T>,
        label: (T) -> String,
        yesPrefix: String,
        noPrefix: String,
        yesJoin: String = "o",
        order: Comparator<T>? = null,
        update: (Query, (Pick<T>) -> Pick<T>) -> Query,
    ) = pickChips(pick, label, yesPrefix, noPrefix, yesJoin, "ni", order, update) { text, remove -> add(group, text, remove) }
    val typeOrder = compareBy<String> { k -> dex.types.indexOfFirst { it.key == k } }
    fun typeName(k: String) = dex.types.firstOrNull { it.key == k }?.name ?: k
    fun <E : Enum<E>> byOrdinal() = compareBy<E> { it.ordinal }

    if (hasGame) {
        progress?.let { add(FilterGroup.GAME, "Con ${Progress.label(it).lowercase()}") { q -> q.copy(progress = null) } }
        phaseChips(phases, { q: Query, f -> q.copy(phases = f(q.phases)) }) { text, remove -> add(FilterGroup.GAME, text, remove) }
        regional?.let {
            add(FilterGroup.GAME, if (it) "Solo Pokédex regional" else "Fuera de la Pokédex regional") { q -> q.copy(regional = null) }
        }
    }
    if (showForms) add(FilterGroup.ORIGIN, "Con formas") { it.copy(showForms = false) }
    chips(FilterGroup.TYPES, types, ::typeName, "Tipo ", "Sin tipo ", if (typesAll) "y" else "o", typeOrder) { q, f ->
        val p = f(q.types)
        q.copy(types = p, typesAll = if (p.yes.isEmpty()) false else q.typesAll)
    }
    typeCount?.let { add(FilterGroup.TYPES, if (it == 1) "Un solo tipo" else "Dos tipos") { q -> q.copy(typeCount = null) } }
    chips(FilterGroup.ORIGIN, gens, { it.toString() }, "Gen ", "Sin la Gen ", order = naturalOrder()) { q, f -> q.copy(gens = f(q.gens)) }
    chips(FilterGroup.EVOLUTION, stages, { STAGE_NAMES.getOrElse(it - 1) { "Etapa $it" } }, "", "Sin ", order = naturalOrder()) { q, f ->
        q.copy(stages = f(q.stages))
    }
    pickChips(
        evoStates, { it.label.lowercase() }, "", "Sin los ", "o", "ni", byOrdinal(), { q: Query, f -> q.copy(evoStates = f(q.evoStates)) },
        noLabel = { s ->
            when (s) {
                EvoState.FINAL -> "de etapa final"
                EvoState.CAN_EVOLVE -> "que pueden evolucionar"
                EvoState.ALONE -> "solitarios"
            }
        },
    ) { text, remove -> add(FilterGroup.EVOLUTION, text, remove) }
    chips(FilterGroup.EVOLUTION, evolvesBy, { it.label.lowercase() }, "Evoluciona por ", "No evoluciona por ", order = byOrdinal()) { q, f ->
        q.copy(evolvesBy = f(q.evolvesBy))
    }
    chips(FilterGroup.EVOLUTION, reachedBy, { it.label.lowercase() }, "Se llega por ", "No se llega por ", order = byOrdinal()) { q, f ->
        q.copy(reachedBy = f(q.reachedBy))
    }
    for ((metric, b) in ranges.entries.sortedBy { it.key.ordinal }) {
        val text = when (metric) {
            Metric.WEIGHT -> "Peso ${decimal(b.min)}–${decimal(b.max)} kg"
            Metric.HEIGHT -> "Altura ${decimal(b.min)}–${decimal(b.max)} m"
            else -> "${metric.shortIn(gen)} ${b.min}–${b.max}"
        }
        add(metric.filterGroup(), text) { it.copy(ranges = it.ranges - metric) }
    }
    // Tus fórmulas (las que ya no están no filtran ni salen).
    for ((id, r) in formulaRanges.entries.sortedBy { it.key }) {
        val name = book.name(id) ?: continue
        if (r.isEmpty) continue
        add(FilterGroup.STATS, "$name ${r.text()}") { it.copy(formulaRanges = it.formulaRanges - id) }
    }
    chips(FilterGroup.STATS, styles, { it.short }, "Ataque ", "Ataque no ", order = byOrdinal()) { q, f -> q.copy(styles = f(q.styles)) }
    chips(FilterGroup.DEFENSE, weakTo, ::typeName, "Débil a ", "No débil a ", order = typeOrder) { q, f -> q.copy(weakTo = f(q.weakTo)) }
    chips(FilterGroup.DEFENSE, resists, ::typeName, "Resiste ", "No resiste ", "y", typeOrder) { q, f -> q.copy(resists = f(q.resists)) }
    chips(FilterGroup.DEFENSE, immuneTo, ::typeName, "Inmune a ", "No inmune a ", "y", typeOrder) { q, f -> q.copy(immuneTo = f(q.immuneTo)) }
    x4?.let { add(FilterGroup.DEFENSE, if (it) "Con debilidad ×4" else "Sin debilidad ×4") { q -> q.copy(x4 = null) } }
    if (gen >= 3) {
        chips(FilterGroup.ABILITIES, abilities, { dex.abilityName(it) }, "Habilidad ", "Sin ", order = compareBy { dex.abilityName(it) }) { q, f ->
            q.copy(abilities = f(q.abilities))
        }
        // Solo si filtra algo: con habilidades elegidas y en la Gen 5 (antes no hay ocultas).
        if (gen >= 5 && abilities.isNotEmpty) {
            abilityWay.chip?.let { add(FilterGroup.ABILITIES, it) { q -> q.copy(abilityWay = AbilityWay.ANY) } }
        }
    }
    chips(FilterGroup.MOVES, moves, { dex.moveName(it) }, "Aprende ", "No aprende ", "y", compareBy { dex.moveName(it) }) { q, f ->
        q.copy(moves = f(q.moves))
    }
    if (hasGame && moves.yes.isNotEmpty()) {
        movesInGame?.let {
            add(FilterGroup.MOVES, if (it) "Sin intercambios" else "Alguno, solo intercambiando") { q -> q.copy(movesInGame = null) }
        }
    }
    if (gen >= 2) {
        chips(FilterGroup.BREEDING, eggGroups, { dex.eggGroupName(it) }, "Huevo ", "Sin huevo ", order = compareBy { dex.eggGroupName(it) }) { q, f ->
            q.copy(eggGroups = f(q.eggGroups))
        }
        chips(FilterGroup.BREEDING, genders, { it.label.lowercase() }, "", "No: ", order = byOrdinal()) { q, f -> q.copy(genders = f(q.genders)) }
    }
    chips(FilterGroup.ORIGIN, categories, { it.label.lowercase() }, "", "Sin ", order = byOrdinal()) { q, f -> q.copy(categories = f(q.categories)) }
    if (gen >= 3) {
        chips(FilterGroup.TRAINING, evStats, { STAT_NAMES[it] }, "Da EVs de ", "No da EVs de ", order = naturalOrder()) { q, f ->
            q.copy(evStats = f(q.evStats))
        }
    }
    chips(FilterGroup.TRAINING, growth, { dex.growthName(it).lowercase() }, "Crecimiento ", "Sin crecimiento ") { q, f -> q.copy(growth = f(q.growth)) }
    chips(FilterGroup.ORIGIN, colors, { dex.colorName(it).lowercase() }, "Color ", "Sin color ", order = compareBy { dex.colorName(it) }) { q, f ->
        q.copy(colors = f(q.colors))
    }
    // Las de cada sección, juntas y en el orden de las secciones.
    return out.sortedBy { it.group.ordinal }
}

/** La misma búsqueda y orden, sin ningún filtro. */
fun Query.cleared(): Query = Query(search = search, sort = sort, sortFormula = sortFormula, descending = descending)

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
            GAME -> q.copy(progress = null, phases = Pick(), regional = null)
            TYPES -> q.copy(types = Pick(), typesAll = false, typeCount = null)
            STATS -> q.copy(ranges = ranges, styles = Pick(), formulaRanges = emptyMap())
            DEFENSE -> q.copy(ranges = ranges, weakTo = Pick(), resists = Pick(), immuneTo = Pick(), x4 = null)
            EVOLUTION -> q.copy(stages = Pick(), evoStates = Pick(), evolvesBy = Pick(), reachedBy = Pick())
            ABILITIES -> q.copy(abilities = Pick(), abilityWay = AbilityWay.ANY)
            MOVES -> q.copy(moves = Pick(), movesInGame = null)
            BODY -> q.copy(ranges = ranges)
            ORIGIN -> q.copy(showForms = false, gens = Pick(), categories = Pick(), colors = Pick())
            BREEDING -> q.copy(eggGroups = Pick(), genders = Pick())
            TRAINING -> q.copy(ranges = ranges, evStats = Pick(), growth = Pick())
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
