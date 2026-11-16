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
    /** Cómo lo aprende el Pokémon elegido en "Lo aprende un Pokémon" (solo si hay). */
    HOW("Cómo lo aprende", "Cómo"),
}

/**
 * Lo que hace falta saber, aparte del movimiento, para filtrarlo y ordenarlo:
 * el juego de referencia ([version], el de las MT y lo que se aprende), cómo
 * se aprende cada uno en él ([ways]; null mientras no se ha leído), con
 * juego, cuándo se tiene cada uno ([access]) y, para el filtro "Lo aprende",
 * cómo aprende un Pokémon (por su id) cada movimiento ([learnerWays]; null
 * mientras no se ha leído; lo que devuelve, null si ese Pokémon no está en
 * el contexto).
 */
class MoveEnv(
    val dex: Dex,
    val version: Int?,
    val ways: Map<Int, Set<LearnWay>>? = null,
    val access: Map<Int, MoveAccess>? = null,
    val learnerWays: ((Int) -> Map<Int, Set<MonLearnWay>>?)? = null,
    /** Como [learnerWays], con el detalle de cada forma y, con juego, cuándo y con quién ([MonLearn]). */
    val learnerRoutes: ((Int) -> Map<Int, List<MonRoute>>?)? = null,
) {
    fun accessOf(m: Move): MoveAccess = access?.get(m.id) ?: MoveAccess.EMPTY

    /** Cómo tiene [m] el Pokémon [mon] (vacío si no lo aprende; null si aún no se sabe). */
    fun routesOf(mon: Int, m: Move): List<MonRoute>? {
        val index = learnerRoutes ?: return null
        return index(mon)?.get(m.id).orEmpty()
    }
}

/**
 * El filtro "Lo aprende un Pokémon": [mon] (su id), si lo aprende o no
 * ([learns]: con, tachado o, null, da igual: el Pokémon queda elegido pero no
 * filtra) y, si lo aprende, de qué formas sí y de cuáles no ([ways]). Con
 * juego, [inGame] (suyo, 0.10.0: "lo aprende sin intercambios"): con, que lo
 * pueda tener con lo que hay en el juego (por alguna de las formas pedidas);
 * tachado, que solo intercambiando o trayendo algo de otro juego.
 */
data class LearnerFilter(
    val mon: Int,
    val learns: Boolean? = true,
    val ways: Pick<MonLearnWay> = Pick(),
    val inGame: Boolean? = null,
) {
    /** Hay un Pokémon elegido y lo que se mira es lo que aprende (no lo que no aprende). */
    val learning: Boolean get() = learns != false
}

/**
 * La búsqueda, el orden y los filtros de la lista de movimientos. Casi todo
 * es [Pick] (lo que se pide y lo que se excluye); los de sí o no,
 * `Boolean?` (null: da igual).
 */
data class MoveQuery(
    val search: String = "",
    val sort: MoveSort = MoveSort.NAME,
    val descending: Boolean = false,
    // En el juego (con juego)
    val progress: Int? = null,
    val phases: Pick<Phase> = Pick(),
    // Cómo se aprende (en el juego de referencia)
    val ways: Pick<LearnWay> = Pick(),
    // Lo aprende un Pokémon
    val learner: LearnerFilter? = null,
    // Tipo y categoría
    val types: Pick<String> = Pick(),
    val categories: Pick<MoveCategory> = Pick(),
    // Eficacia: contra un Pokémon de estos tipos (uno o dos), cómo le llega
    val against: List<String> = emptyList(),
    val hits: Pick<Hit> = Pick(),
    // Ataques simples (0.18.5): solo el golpe, potencia fija (tachado: de los que hacen daño, los demás)
    val onlyDamage: Boolean? = null,
    val fixedPower: Boolean? = null,
    // Números
    val ranges: Map<MoveStat, Bounds> = emptyMap(),
    val neverMisses: Boolean? = null,
    // Potencia que cambia (cualquiera de lo marcado) y tipo que cambia
    val powerCases: Pick<PowerCase> = Pick(),
    val fixedDamage: Pick<FixedDamage> = Pick(),
    val variableType: Boolean? = null,
    // Efectos (cualquiera de lo marcado)
    val effects: Pick<MoveEffect> = Pick(),
    val statDirs: Pick<StatDir> = Pick(),
    val stats: Pick<StatKey> = Pick(),
    // Características (todas), habilidades que lo potencian y a quién va (cualquiera)
    val features: Pick<MoveFeature> = Pick(),
    val boosts: Pick<AbilityBoost> = Pick(),
    val targets: Pick<TargetGroup> = Pick(),
    // Origen
    val gens: Pick<Int> = Pick(),
) {
    val gameFiltered: Boolean get() = progress != null || phases.isNotEmpty

    /**
     * Cuándo se tiene: con un Pokémon elegido en "Lo aprende", cuándo lo tiene
     * él (por las formas pedidas ahí, si hay); si no, cualquiera, por las
     * formas pedidas en "Cómo se aprende" (si hay).
     */
    fun accessIn(env: MoveEnv, m: Move): Access {
        val l = learner
        if (l != null && l.learning) {
            val routes = env.routesOf(l.mon, m)
            if (routes != null) {
                return MonLearn.admitted(routes, l.ways).mapNotNull { it.access }.minOrNull() ?: Access.NONE
            }
        }
        return env.accessOf(m).let { if (ways.yes.isEmpty()) it.best else it.bestOf(ways.yes) }
    }

    /** Con un Pokémon elegido en "Lo aprende": la mejor forma de que lo tenga (de las pedidas ahí, si hay). */
    fun bestRoute(env: MoveEnv, m: Move): MonRoute? {
        val l = learner?.takeIf { it.learning } ?: return null
        return MonLearn.admitted(env.routesOf(l.mon, m) ?: return null, l.ways).firstOrNull()
    }

    fun matches(m: Move, env: MoveEnv): Boolean {
        val gen = m.gen

        // Cómo se aprende y cuándo se tiene: con formas pedidas, cuándo se tiene por ellas.
        if (ways.isNotEmpty) {
            val known = env.ways
            if (known != null) {
                if (!ways.admitsAny(known[m.id].orEmpty())) return false
            } else {
                // Aún sin leer lo que se aprende: las MT/MO sí se saben.
                val machine = env.version?.let { m.machine(it) } != null
                if (ways.yes == setOf(LearnWay.MACHINE) && !machine) return false
                if (LearnWay.MACHINE in ways.no && machine) return false
            }
        }
        if (gameFiltered && env.access != null) {
            val a = accessIn(env, m)
            if (!phases.admits(a.phase)) return false
            progress?.let { if (!a.reachable(it)) return false }
        }
        learner?.let { l ->
            val index = env.learnerWays
            if (index != null) {
                val byMove = index(l.mon) ?: return false
                val how = byMove[m.id].orEmpty()
                when (l.learns) {
                    true -> if (how.isEmpty() || !l.ways.admitsAny(how)) return false
                    false -> if (how.isNotEmpty()) return false
                    null -> Unit
                }
            }
            // Sin intercambios: alguna de sus formas (de las pedidas) se tiene en el juego; tachado, ninguna.
            val inGame = l.inGame
            if (inGame != null && l.learns == true && env.access != null) {
                val routes = env.routesOf(l.mon, m)
                if (routes != null) {
                    val ok = MonLearn.admitted(routes, l.ways).any { it.inGame }
                    if (routes.isEmpty() || ok != inGame) return false
                }
            }
        }

        if (!types.admits(m.type.key)) return false
        if (!categories.admits(m.category)) return false

        // Tachados, los que hacen daño y no son así (los de estado no son "más que el golpe").
        when (onlyDamage) {
            true -> if (!m.onlyDamage) return false
            false -> if (!m.damaging || m.onlyDamage) return false
            null -> {}
        }
        when (fixedPower) {
            true -> if (!m.fixedPower) return false
            false -> if (!m.damaging || m.fixedPower) return false
            null -> {}
        }

        if (hits.isNotEmpty && against.isNotEmpty()) {
            val times = Effectiveness.of(env.dex, m, againstTypes(env.dex, gen)) ?: return false
            if (!hits.admits(Hit.of(times))) return false
        }

        for ((stat, b) in ranges) {
            val v = stat.value(m) ?: return false
            if (v < b.min || v > b.max) return false
        }
        when (neverMisses) {
            true -> if (!m.neverMisses) return false
            false -> if (m.accuracy == null) return false
            null -> {}
        }

        // Potencia que cambia: cualquiera de lo pedido (circunstancia o daño), nada de lo excluido.
        if (powerCases.yes.isNotEmpty() || fixedDamage.yes.isNotEmpty()) {
            val ok = m.powerCases.any { it in powerCases.yes } || (m.fixedKind != null && m.fixedKind in fixedDamage.yes)
            if (!ok) return false
        }
        if (m.powerCases.any { it in powerCases.no }) return false
        if (m.fixedKind != null && m.fixedKind in fixedDamage.no) return false
        if (!variableType.admits(m.variableType)) return false

        if (!effectsMatch(m)) return false

        if (!features.allBy { gen >= it.sinceGen && it.matches(m) }) return false
        if (!boosts.anyBy { gen >= it.sinceGen && it.matches(m) }) return false
        if (gen >= 3 && !targets.anyBy { m.target in it.targets }) return false

        if (!gens.admits(m.originGen)) return false
        return true
    }

    /**
     * Efectos: cualquiera de lo pedido (un efecto o un cambio de stats que
     * encaje con lo pedido en dirección y en stats) y nada de lo excluido (ni
     * un efecto excluido, ni un cambio en una dirección excluida de los stats
     * pedidos, ni un cambio de un stat excluido en las direcciones pedidas).
     */
    private fun effectsMatch(m: Move): Boolean {
        val changes = m.statChanges
        fun statIn(stat: String, keys: Set<StatKey>) = keys.isNotEmpty() && (stat == "any" || keys.any { it.key == stat })
        val statAsked = statDirs.yes.isNotEmpty() || stats.yes.isNotEmpty()
        if (effects.yes.isNotEmpty() || statAsked) {
            val byEffect = m.effects.any { it in effects.yes }
            val byStat = statAsked && changes.any { (dir, stat) ->
                (statDirs.yes.isEmpty() || dir in statDirs.yes) && (stats.yes.isEmpty() || statIn(stat, stats.yes))
            }
            if (!byEffect && !byStat) return false
        }
        if (m.effects.any { it in effects.no }) return false
        if (changes.any { (dir, stat) -> dir in statDirs.no && (stats.yes.isEmpty() || statIn(stat, stats.yes)) }) return false
        if (changes.any { (dir, stat) -> statIn(stat, stats.no) && (statDirs.yes.isEmpty() || dir in statDirs.yes) }) return false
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
        sort == MoveSort.HOW && learner?.learning != true -> MoveSort.NAME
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
                val a = accessIn(env, m)
                if (a.phase == Phase.NONE) null else a.phase.ordinal * 100_000 + (a.order ?: 99_999)
            }
            MoveSort.HOW -> { m -> bestRoute(env, m)?.rank }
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
    LEARNER("Lo aprende un Pokémon"),
    TYPE("Tipo y categoría"),
    SIMPLE("Ataques simples"),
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
        GAME -> q.copy(progress = null, phases = Pick())
        LEARN -> q.copy(ways = Pick())
        LEARNER -> q.copy(learner = null)
        TYPE -> q.copy(types = Pick(), categories = Pick())
        SIMPLE -> q.copy(onlyDamage = null, fixedPower = null)
        EFFECTIVENESS -> q.copy(against = emptyList(), hits = Pick())
        NUMBERS -> q.copy(ranges = emptyMap(), neverMisses = null)
        POWER -> q.copy(powerCases = Pick(), fixedDamage = Pick(), variableType = null)
        EFFECTS -> q.copy(effects = Pick(), statDirs = Pick(), stats = Pick())
        FEATURES -> q.copy(features = Pick(), boosts = Pick(), targets = Pick())
        ORIGIN -> q.copy(gens = Pick())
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

fun MoveQuery.activeFilters(dex: Dex, gen: Int, hasGame: Boolean, learnerName: String? = null): List<MoveFilterChip> {
    val out = ArrayList<MoveFilterChip>()
    fun add(group: MoveFilterGroup, label: String, remove: (MoveQuery) -> MoveQuery) {
        out += MoveFilterChip(label, group, remove)
    }
    fun <T> chips(
        group: MoveFilterGroup,
        pick: Pick<T>,
        label: (T) -> String,
        yesPrefix: String,
        noPrefix: String,
        yesJoin: String = "o",
        noJoin: String = "ni",
        order: Comparator<T>? = null,
        update: (MoveQuery, (Pick<T>) -> Pick<T>) -> MoveQuery,
    ) = pickChips(pick, label, yesPrefix, noPrefix, yesJoin, noJoin, order, update) { text, remove -> add(group, text, remove) }
    fun <E : Enum<E>> byOrdinal() = compareBy<E> { it.ordinal }
    val typeOrder = compareBy<String> { k -> dex.types.indexOfFirst { it.key == k } }
    fun typeName(k: String) = dex.types.firstOrNull { it.key == k }?.name ?: k
    // En minúscula, salvo las siglas ("MT/MO").
    fun lower(s: String) = if (s.length > 1 && s[1].isUpperCase()) s else s.replaceFirstChar { it.lowercase() }

    if (hasGame) {
        progress?.let { add(MoveFilterGroup.GAME, "Con ${Progress.label(it).lowercase()}") { q -> q.copy(progress = null) } }
        phaseChips(phases, { q: MoveQuery, f -> q.copy(phases = f(q.phases)) }) { text, remove -> add(MoveFilterGroup.GAME, text, remove) }
    }
    chips(MoveFilterGroup.LEARN, ways, { it.word }, "Por ", "No por ", order = byOrdinal()) { q, f -> q.copy(ways = f(q.ways)) }
    learner?.takeIf { it.learns != null }?.let { l ->
        val name = learnerName ?: "un Pokémon"
        val text = when {
            l.learns == false -> "No lo aprende $name"
            l.ways.isEmpty -> "Lo aprende $name"
            else -> buildString {
                append("Lo aprende ").append(name)
                if (l.ways.yes.isNotEmpty()) append(": ").append(joinWords(l.ways.yes.sorted().map { lower(it.label) }, "o"))
                if (l.ways.no.isNotEmpty()) append(if (l.ways.yes.isEmpty()) ", no " else "; no ")
                    .append(joinWords(l.ways.no.sorted().map { lower(it.label) }, "ni"))
            }
        } + when {
            !hasGame || l.learns != true -> ""
            l.inGame == true -> ", sin intercambios"
            l.inGame == false -> ", solo intercambiando"
            else -> ""
        }
        add(MoveFilterGroup.LEARNER, text) { q -> q.copy(learner = null) }
    }
    chips(MoveFilterGroup.TYPE, types, ::typeName, "Tipo ", "Sin tipo ", order = typeOrder) { q, f -> q.copy(types = f(q.types)) }
    chips(MoveFilterGroup.TYPE, categories, { it.label }, "", "Sin ", order = byOrdinal()) { q, f -> q.copy(categories = f(q.categories)) }
    if (against.isNotEmpty()) {
        val target = against.joinToString("/") { typeName(it) }
        val parts = buildList {
            if (hits.yes.isNotEmpty()) add(joinWords(hits.yes.sorted().map { hitWord(it) }, "o"))
            if (hits.no.isNotEmpty()) add("no " + joinWords(hits.no.sorted().map { hitWord(it) }, "ni"))
        }
        val what = if (parts.isEmpty()) "Eficacia" else parts.joinToString(", ").replaceFirstChar { it.uppercase() }
        add(MoveFilterGroup.EFFECTIVENESS, "$what contra $target") { it.copy(against = emptyList(), hits = Pick()) }
    }
    for ((stat, b) in ranges.entries.sortedBy { it.key.ordinal }) {
        val text = if (b.min == b.max) "${stat.label} ${stat.format(b.min)}" else "${stat.label} ${stat.format(b.min)}–${stat.format(b.max)}"
        add(MoveFilterGroup.NUMBERS, text) { it.copy(ranges = it.ranges - stat) }
    }
    onlyDamage?.let { add(MoveFilterGroup.SIMPLE, if (it) "Solo el golpe" else "Más que el golpe") { q -> q.copy(onlyDamage = null) } }
    fixedPower?.let { add(MoveFilterGroup.SIMPLE, if (it) "Potencia fija" else "Potencia que cambia") { q -> q.copy(fixedPower = null) } }
    neverMisses?.let { add(MoveFilterGroup.NUMBERS, if (it) "Aciertan siempre" else "Pueden fallar") { q -> q.copy(neverMisses = null) } }
    chips(MoveFilterGroup.POWER, powerCases, { it.label }, "Potencia según ", "Potencia no según ", order = byOrdinal()) { q, f ->
        q.copy(powerCases = f(q.powerCases))
    }
    chips(MoveFilterGroup.POWER, fixedDamage, { it.label.lowercase() }, "Daño: ", "Daño no: ", order = byOrdinal()) { q, f ->
        q.copy(fixedDamage = f(q.fixedDamage))
    }
    variableType?.let { add(MoveFilterGroup.POWER, if (it) "Su tipo cambia" else "Su tipo no cambia") { q -> q.copy(variableType = null) } }
    chips(MoveFilterGroup.EFFECTS, effects, { it.label.lowercase() }, "", "No: ", noJoin = "ni", order = byOrdinal()) { q, f ->
        q.copy(effects = f(q.effects))
    }
    if (statDirs.isNotEmpty || stats.isNotEmpty) {
        val parts = ArrayList<String>()
        if (statDirs.yes.isNotEmpty()) parts += joinWords(statDirs.yes.sorted().map { it.label.lowercase() }, "o")
        if (statDirs.no.isNotEmpty()) parts += "no " + joinWords(statDirs.no.sorted().map { it.label.lowercase() }, "ni")
        val dirs = if (parts.isEmpty()) "Cambia stats" else parts.joinToString(", ").replaceFirstChar { it.uppercase() }
        val statParts = ArrayList<String>()
        if (stats.yes.isNotEmpty()) statParts += joinWords(stats.yes.sorted().map { it.labelIn(gen) }, "o")
        if (stats.no.isNotEmpty()) statParts += "no " + joinWords(stats.no.sorted().map { it.labelIn(gen) }, "ni")
        val text = if (statParts.isEmpty()) dirs else "$dirs: " + statParts.joinToString(", ")
        add(MoveFilterGroup.EFFECTS, text) { it.copy(statDirs = Pick(), stats = Pick()) }
    }
    if (features.yes.isNotEmpty()) {
        add(MoveFilterGroup.FEATURES, features.yes.sorted().joinToString(" + ") { it.label }) { it.copy(features = Pick(emptySet(), it.features.no)) }
    }
    if (features.no.isNotEmpty()) {
        add(MoveFilterGroup.FEATURES, "No: " + joinWords(features.no.sorted().map { lower(it.label) }, "ni")) {
            it.copy(features = Pick(it.features.yes, emptySet()))
        }
    }
    chips(MoveFilterGroup.FEATURES, boosts, { it.label }, "Lo potencia ", "No lo potencia ", order = byOrdinal()) { q, f -> q.copy(boosts = f(q.boosts)) }
    if (gen >= 3) {
        chips(MoveFilterGroup.FEATURES, targets, { lower(it.label) }, "Va ", "No va ", order = byOrdinal()) { q, f -> q.copy(targets = f(q.targets)) }
    }
    chips(MoveFilterGroup.ORIGIN, gens, { it.toString() }, "Gen ", "Sin la Gen ", order = naturalOrder()) { q, f -> q.copy(gens = f(q.gens)) }
    return out.sortedBy { it.group.ordinal }
}

/** Cómo se dice cada grupo de eficacia en una frase ("superefectivo contra Agua"). */
fun hitWord(h: Hit): String = when (h) {
    Hit.SUPER -> "superefectivo"
    Hit.NEUTRAL -> "normal"
    Hit.RESISTED -> "poco eficaz"
    Hit.IMMUNE -> "sin efecto"
}
