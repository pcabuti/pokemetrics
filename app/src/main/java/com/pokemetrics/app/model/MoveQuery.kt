package com.pokemetrics.app.model

/** Por qué se ordena la lista de movimientos. */
enum class MoveSort(val label: String, val header: String) {
    NAME("Nombre", "Movimiento"),
    TYPE("Tipo", "Tipo"),
    CATEGORY("Categoría", "Cat."),
    POWER("Potencia", "Pot."),
    ACCURACY("Precisión", "Prec."),
    PP("PP", "PP"),
    PRIORITY("Prioridad", "Prio."),
    MACHINE("MT/MO", "MT"),
    GEN("Generación", "Gen"),
    /** La eficacia contra los tipos elegidos (solo si hay). */
    EFFECT("Eficacia", "Efic."),
    /** Cuándo se tiene en el juego (solo con juego). */
    ACCESS("Medallas", "Med."),
}

/**
 * Lo que hace falta saber, aparte del movimiento, para filtrarlo y ordenarlo:
 * el juego de referencia ([version], el de las MT y lo que se aprende), cómo
 * se aprende cada uno en él ([ways]; null mientras no se ha leído) y, con
 * juego, cuándo se tiene cada uno ([access]).
 */
class MoveEnv(
    val dex: Dex,
    val version: Int?,
    val ways: Map<Int, Set<LearnWay>>? = null,
    val access: Map<Int, MoveAccess>? = null,
) {
    fun accessOf(m: Move): MoveAccess = access?.get(m.id) ?: MoveAccess.EMPTY
}

/** La búsqueda, el orden y los filtros de la lista de movimientos. */
data class MoveQuery(
    val search: String = "",
    val sort: MoveSort = MoveSort.NAME,
    val descending: Boolean = false,
    // En el juego (con juego)
    val progress: Int? = null,
    val hidePost: Boolean = false,
    val hideTrade: Boolean = false,
    val hideMissing: Boolean = false,
    // Cómo se aprende (en el juego de referencia)
    val ways: Set<LearnWay> = emptySet(),
    // Tipo y categoría
    val types: Set<String> = emptySet(),
    val typesNot: Set<String> = emptySet(),
    val categories: Set<MoveCategory> = emptySet(),
    // Eficacia: contra un Pokémon de estos tipos (uno o dos), cómo le llega
    val against: List<String> = emptyList(),
    val hits: Set<Hit> = emptySet(),
    // Números
    val ranges: Map<MoveStat, Bounds> = emptyMap(),
    val neverMisses: Boolean = false,
    // Potencia que cambia (cualquiera de lo marcado) y tipo que cambia
    val powerCases: Set<PowerCase> = emptySet(),
    val fixedDamage: Set<FixedDamage> = emptySet(),
    val variableType: Boolean = false,
    // Efectos (cualquiera de lo marcado)
    val effects: Set<MoveEffect> = emptySet(),
    val statDirs: Set<StatDir> = emptySet(),
    val stats: Set<StatKey> = emptySet(),
    // Características (todas), habilidades que lo potencian y a quién va (cualquiera)
    val features: Set<MoveFeature> = emptySet(),
    val boosts: Set<AbilityBoost> = emptySet(),
    val targets: Set<TargetGroup> = emptySet(),
    // Origen
    val gens: Set<Int> = emptySet(),
) {
    val gameFiltered: Boolean get() = progress != null || hidePost || hideTrade || hideMissing

    private val statFiltered: Boolean get() = statDirs.isNotEmpty() || stats.isNotEmpty()

    fun matches(m: Move, env: MoveEnv): Boolean {
        val gen = m.gen

        // Cómo se aprende y cuándo se tiene: con formas elegidas, cuándo se tiene por ellas.
        if (ways.isNotEmpty()) {
            val known = env.ways
            if (known != null) {
                if (known[m.id].orEmpty().none { it in ways }) return false
            } else if (LearnWay.MACHINE in ways && ways.size == 1) {
                if (env.version == null || m.machine(env.version) == null) return false
            }
        }
        if (gameFiltered && env.access != null) {
            val acc = env.accessOf(m)
            val a = if (ways.isEmpty()) acc.best else acc.bestOf(ways)
            if (hidePost && a.phase == Phase.POST) return false
            if (hideTrade && a.phase == Phase.TRADE) return false
            if (hideMissing && a.phase == Phase.NONE) return false
            progress?.let { if (!a.reachable(it)) return false }
        }

        if (types.isNotEmpty() && m.type.key !in types) return false
        if (typesNot.isNotEmpty() && m.type.key in typesNot) return false
        if (categories.isNotEmpty() && m.category !in categories) return false

        if (hits.isNotEmpty() && against.isNotEmpty()) {
            val times = Effectiveness.of(env.dex, m, againstTypes(env.dex, gen)) ?: return false
            if (Hit.of(times) !in hits) return false
        }

        for ((stat, b) in ranges) {
            val v = stat.value(m) ?: return false
            if (v < b.min || v > b.max) return false
        }
        if (neverMisses && !m.neverMisses) return false

        if (powerCases.isNotEmpty() || fixedDamage.isNotEmpty()) {
            val ok = m.powerCases.any { it in powerCases } || (m.fixedKind != null && m.fixedKind in fixedDamage)
            if (!ok) return false
        }
        if (variableType && !m.variableType) return false

        if (effects.isNotEmpty() || statFiltered) {
            val byEffect = m.effects.any { it in effects }
            val byStat = statFiltered && m.statChanges.any { (dir, stat) ->
                (statDirs.isEmpty() || dir in statDirs) && (stats.isEmpty() || stat == "any" || stats.any { it.key == stat })
            }
            if (!byEffect && !byStat) return false
        }

        if (features.isNotEmpty() && !features.all { gen >= it.sinceGen && it.matches(m) }) return false
        if (boosts.isNotEmpty() && boosts.none { gen >= it.sinceGen && it.matches(m) }) return false
        if (gen >= 3 && targets.isNotEmpty() && targets.none { m.target in it.targets }) return false

        if (gens.isNotEmpty() && m.originGen !in gens) return false
        return true
    }

    /** Los tipos elegidos en la eficacia que existen en [gen]. */
    fun againstTypes(dex: Dex, gen: Int): List<PokeType> {
        val inGen = dex.typesIn(gen).associateBy { it.key }
        return against.mapNotNull { inGen[it] }
    }

    /** Filtra, busca (por el nombre, sin acentos) y ordena. */
    fun apply(moves: List<Move>, env: MoveEnv): List<Move> {
        val needle = TextSearch.normalize(search)
        val found = moves.filter { m ->
            matches(m, env) && (needle.isEmpty() || needle.split(' ').all { it in TextSearch.normalize(m.name) })
        }
        return found.sortedWith(comparator(env))
    }

    /** El orden que vale de verdad: por eficacia sin tipos elegidos, o por medallas sin juego, va por nombre. */
    fun effectiveSort(env: MoveEnv): MoveSort = when {
        sort == MoveSort.EFFECT && against.isEmpty() -> MoveSort.NAME
        sort == MoveSort.ACCESS && env.access == null -> MoveSort.NAME
        else -> sort
    }

    fun comparator(env: MoveEnv): Comparator<Move> {
        val byName = compareBy<Move> { TextSearch.normalize(it.name) }
        val sort = effectiveSort(env)
        if (sort == MoveSort.NAME) return if (descending && this.sort == MoveSort.NAME) byName.reversed() else byName
        val version = env.version
        val value: (Move) -> Int? = when (sort) {
            MoveSort.TYPE -> { m -> m.type.index }
            MoveSort.CATEGORY -> { m -> m.category.ordinal }
            MoveSort.POWER -> { m -> m.power }
            MoveSort.ACCURACY -> { m -> m.accuracy ?: if (m.damaging) 101 else null }
            MoveSort.PP -> { m -> m.pp }
            MoveSort.PRIORITY -> { m -> m.priority }
            MoveSort.MACHINE -> { m -> version?.let { v -> m.machine(v) }?.let { Move.machineOrder(it) } }
            MoveSort.GEN -> { m -> m.originGen }
            MoveSort.EFFECT -> { m ->
                // A igual eficacia, primero los más potentes.
                Effectiveness.of(env.dex, m, againstTypes(env.dex, m.gen))?.let { it * 1000 + (m.power ?: 0) }
            }
            MoveSort.ACCESS -> { m ->
                val a = env.accessOf(m).let { if (ways.isEmpty()) it.best else it.bestOf(ways) }
                if (a.phase == Phase.NONE) null else a.phase.ordinal * 100_000 + (a.order ?: 99_999)
            }
            MoveSort.NAME -> { _ -> 0 }
        }
        return Comparator<Move> { a, b ->
            val va = value(a)
            val vb = value(b)
            when {
                va == null && vb == null -> 0
                va == null -> 1 // los que no tienen valor, siempre al final
                vb == null -> -1
                else -> if (descending) vb.compareTo(va) else va.compareTo(vb)
            }
        }.then(byName)
    }

    /** La misma búsqueda y orden, sin ningún filtro. */
    fun cleared(): MoveQuery = MoveQuery(search = search, sort = sort, descending = descending)

    companion object {
        /** El sentido con el que se empieza al ordenar por algo: lo grande primero en los números. */
        fun startsDescending(sort: MoveSort): Boolean =
            sort in setOf(MoveSort.POWER, MoveSort.ACCURACY, MoveSort.PP, MoveSort.PRIORITY, MoveSort.EFFECT)
    }
}

/** Las secciones de la pantalla de filtros de movimientos, en su orden. */
enum class MoveFilterGroup(val label: String) {
    GAME("En el juego"),
    LEARN("Cómo se aprende"),
    TYPE("Tipo y categoría"),
    EFFECTIVENESS("Eficacia contra un tipo"),
    NUMBERS("Potencia, precisión y PP"),
    POWER("Potencia que cambia"),
    EFFECTS("Efectos"),
    FEATURES("Características"),
    ORIGIN("Generación");

    fun availableIn(gen: Int, hasGame: Boolean): Boolean = when (this) {
        GAME -> hasGame
        ORIGIN -> gen > 1
        else -> true
    }

    fun clear(q: MoveQuery): MoveQuery = when (this) {
        GAME -> q.copy(progress = null, hidePost = false, hideTrade = false, hideMissing = false)
        LEARN -> q.copy(ways = emptySet())
        TYPE -> q.copy(types = emptySet(), typesNot = emptySet(), categories = emptySet())
        EFFECTIVENESS -> q.copy(against = emptyList(), hits = emptySet())
        NUMBERS -> q.copy(ranges = emptyMap(), neverMisses = false)
        POWER -> q.copy(powerCases = emptySet(), fixedDamage = emptySet(), variableType = false)
        EFFECTS -> q.copy(effects = emptySet(), statDirs = emptySet(), stats = emptySet())
        FEATURES -> q.copy(features = emptySet(), boosts = emptySet(), targets = emptySet())
        ORIGIN -> q.copy(gens = emptySet())
    }
}

/** Un filtro de movimientos puesto (tocarlo lo quita). */
class MoveFilterChip(val label: String, val group: MoveFilterGroup, val remove: (MoveQuery) -> MoveQuery)

/** "a, b o c" (o "y"). */
internal fun joinWords(words: List<String>, last: String): String = when (words.size) {
    0 -> ""
    1 -> words[0]
    else -> words.dropLast(1).joinToString(", ") + " $last " + words.last()
}

fun MoveQuery.activeFilters(dex: Dex, gen: Int, hasGame: Boolean): List<MoveFilterChip> {
    val out = ArrayList<MoveFilterChip>()
    fun add(group: MoveFilterGroup, label: String, remove: (MoveQuery) -> MoveQuery) {
        out += MoveFilterChip(label, group, remove)
    }
    fun typeNames(keys: Collection<String>) = dex.types.filter { it.key in keys }.map { it.name }

    if (hasGame) {
        progress?.let { add(MoveFilterGroup.GAME, "Con ${Progress.label(it).lowercase()}") { q -> q.copy(progress = null) } }
        if (hidePost) add(MoveFilterGroup.GAME, "Sin los de después de la historia") { it.copy(hidePost = false) }
        if (hideTrade) add(MoveFilterGroup.GAME, "Sin los de intercambio") { it.copy(hideTrade = false) }
        if (hideMissing) add(MoveFilterGroup.GAME, "Sin los que no se consiguen") { it.copy(hideMissing = false) }
    }
    if (ways.isNotEmpty()) {
        add(MoveFilterGroup.LEARN, "Por " + joinWords(ways.sorted().map { it.word }, "o")) {
            it.copy(ways = emptySet())
        }
    }
    if (types.isNotEmpty()) add(MoveFilterGroup.TYPE, "Tipo " + joinWords(typeNames(types), "o")) { it.copy(types = emptySet()) }
    if (typesNot.isNotEmpty()) add(MoveFilterGroup.TYPE, "Sin " + joinWords(typeNames(typesNot), "ni")) { it.copy(typesNot = emptySet()) }
    if (categories.isNotEmpty()) {
        add(MoveFilterGroup.TYPE, joinWords(categories.sorted().map { it.label }, "o")) { it.copy(categories = emptySet()) }
    }
    if (against.isNotEmpty()) {
        val target = dex.types.filter { it.key in against }.sortedBy { against.indexOf(it.key) }.joinToString("/") { it.name }
        val what = if (hits.isEmpty()) "Eficacia" else joinWords(hits.sorted().map { hitWord(it) }, "o").replaceFirstChar { it.uppercase() }
        add(MoveFilterGroup.EFFECTIVENESS, "$what contra $target") { it.copy(against = emptyList(), hits = emptySet()) }
    }
    for ((stat, b) in ranges.entries.sortedBy { it.key.ordinal }) {
        val text = if (b.min == b.max) "${stat.label} ${stat.format(b.min)}" else "${stat.label} ${stat.format(b.min)}–${stat.format(b.max)}"
        add(MoveFilterGroup.NUMBERS, text) { it.copy(ranges = it.ranges - stat) }
    }
    if (neverMisses) add(MoveFilterGroup.NUMBERS, "No fallan nunca") { it.copy(neverMisses = false) }
    if (powerCases.isNotEmpty()) {
        add(MoveFilterGroup.POWER, "Potencia según " + joinWords(powerCases.sorted().map { it.label }, "o")) { it.copy(powerCases = emptySet()) }
    }
    if (fixedDamage.isNotEmpty()) {
        add(MoveFilterGroup.POWER, "Daño: " + joinWords(fixedDamage.sorted().map { it.label.lowercase() }, "o")) { it.copy(fixedDamage = emptySet()) }
    }
    if (variableType) add(MoveFilterGroup.POWER, "Su tipo cambia") { it.copy(variableType = false) }
    if (effects.isNotEmpty()) {
        add(MoveFilterGroup.EFFECTS, joinWords(effects.sorted().map { it.label }, "o").lowercase().replaceFirstChar { it.uppercase() }) {
            it.copy(effects = emptySet())
        }
    }
    if (statDirs.isNotEmpty() || stats.isNotEmpty()) {
        val dirs = if (statDirs.isEmpty()) "Cambia stats" else joinWords(statDirs.sorted().map { it.label.lowercase() }, "o").replaceFirstChar { it.uppercase() }
        val text = if (stats.isEmpty()) dirs else "$dirs: " + joinWords(stats.sorted().map { it.labelIn(gen) }, "o")
        add(MoveFilterGroup.EFFECTS, text) { it.copy(statDirs = emptySet(), stats = emptySet()) }
    }
    if (features.isNotEmpty()) {
        add(MoveFilterGroup.FEATURES, features.sorted().joinToString(" + ") { it.label }) {
            it.copy(features = emptySet())
        }
    }
    if (boosts.isNotEmpty()) {
        add(MoveFilterGroup.FEATURES, "Lo potencia " + joinWords(boosts.sorted().map { it.label }, "o")) { it.copy(boosts = emptySet()) }
    }
    if (gen >= 3 && targets.isNotEmpty()) {
        add(MoveFilterGroup.FEATURES, joinWords(targets.sorted().map { it.label }, "o").lowercase().replaceFirstChar { it.uppercase() }) {
            it.copy(targets = emptySet())
        }
    }
    if (gens.isNotEmpty()) add(MoveFilterGroup.ORIGIN, "Gen " + gens.sorted().joinToString(", ")) { it.copy(gens = emptySet()) }
    return out
}

/** Cómo se dice cada grupo de eficacia en una frase ("superefectivo contra Agua"). */
fun hitWord(h: Hit): String = when (h) {
    Hit.SUPER -> "superefectivo"
    Hit.NEUTRAL -> "normal"
    Hit.RESISTED -> "poco eficaz"
    Hit.IMMUNE -> "sin efecto"
}
