package com.pokemetrics.app.model

import com.pokemetrics.app.data.GameJson
import com.pokemetrics.app.data.LearnMethod
import com.pokemetrics.app.data.Learnsets
import com.pokemetrics.app.data.MoveSourceJson

/**
 * Cuándo se consigue algo en el juego: la fase (durante la aventura, después,
 * solo intercambiando, nunca) y, dentro de ella, el orden de la aventura. Lo
 * menor es lo que antes se consigue.
 */
data class Access(val phase: Phase, val order: Int?) : Comparable<Access> {
    override fun compareTo(other: Access): Int {
        val p = phase.compareTo(other.phase)
        if (p != 0) return p
        return (order ?: Int.MAX_VALUE).compareTo(other.order ?: Int.MAX_VALUE)
    }

    /** Hace falta esto y también [other]: lo que llega más tarde. */
    infix fun and(other: Access): Access = maxOf(this, other)

    val obtainable: Boolean get() = phase == Phase.PRE || phase == Phase.POST

    /** Las medallas que hacen falta (0 a 8) si es durante la aventura. */
    val badges: Int? get() = Progress.badgesFor(phase, order)

    fun reachable(step: Int): Boolean = Progress.reachable(phase, order, step)

    /** En pocas palabras: "Con 3 medallas", "Tras la historia"... */
    val label: String
        get() = when (phase) {
            Phase.PRE -> when (val b = badges) {
                null, 0 -> "Desde el principio"
                1 -> "Con 1 medalla"
                else -> "Con $b medallas"
            }
            Phase.POST -> "Tras acabar la historia"
            Phase.TRADE -> "Solo intercambiando"
            Phase.NONE -> "No se consigue en el juego"
        }

    /** Para una columna estrecha: las medallas, "Post", "Int." o "—". */
    val short: String
        get() = when (phase) {
            Phase.PRE -> (badges ?: 0).toString()
            Phase.POST -> "Post"
            Phase.TRADE -> "Int."
            Phase.NONE -> "—"
        }

    companion object {
        val NONE = Access(Phase.NONE, null)
        fun of(a: Availability?): Access = a?.let { Access(it.phase, it.order) } ?: NONE
        fun of(s: MoveSourceJson): Access = Access(Phase.of(s.phase), s.order)
    }
}

/**
 * Una forma de tener un movimiento en el juego: cuándo ([access]) y con quién
 * ([mon]: quien lo aprende; en el huevo, la cría). [level]: a qué nivel;
 * [source]: dónde está la MT/MO o el tutor; [father]: el padre que se lo pasa.
 * [bredMale]: como padre, en el juego solo llega hembra (el Cottonee del
 * intercambio de Ciudad Esmalte): un macho, solo criándolo (0.19.2).
 */
data class MoveRoute(
    val way: LearnWay,
    val access: Access,
    val mon: Mon,
    val level: Int? = null,
    val source: MoveSourceJson? = null,
    val father: Mon? = null,
    val bredMale: Boolean = false,
)

/** Las formas de tener un movimiento en el juego (la mejor de cada una) y cuándo, como pronto. */
class MoveAccess(val routes: Map<LearnWay, MoveRoute>, always: Boolean = false) {
    /** Forcejeo: lo usa cualquiera que se quede sin PP. */
    val always: Boolean = always
    val best: Access = if (always) Access(Phase.PRE, 0) else routes.values.minOfOrNull { it.access } ?: Access.NONE

    /** Lo antes que se tiene por alguna de [ways]. */
    fun bestOf(ways: Set<LearnWay>): Access =
        if (always) best else ways.mapNotNull { routes[it]?.access }.minOrNull() ?: Access.NONE

    companion object {
        val EMPTY = MoveAccess(emptyMap())
    }
}

/**
 * Cuándo puedes tener cada movimiento en un juego (Pokémon Blanco o Perla):
 * con quién lo aprende ([Mon.availability]) y cómo, en ese juego:
 *
 * - subiendo de nivel (o al cambiar de forma, Rotom): cuando tienes al Pokémon;
 * - con MT/MO o tutor: cuando tienes al Pokémon Y la MT/MO o el tutor
 *   ([GameJson.moveSources]);
 * - por huevo: una hembra de su familia, un padre que lo sepa (de un grupo
 *   huevo compatible; en las Gen 4 y 5 los movimientos huevo solo los pasa el padre)
 *   y la guardería. Los padres pueden haberlo aprendido a su vez por huevo
 *   (cadenas de cría).
 *
 * Sin eventos ni nada traído de otro juego. Para comparar fechas se usa el orden de la
 * aventura (el mismo que el de los Pokémon).
 */
object MoveAccessCalc {

    /** Solo cuándo se tiene cada movimiento (lo de [computeAll] sin las crías ni los padres). */
    fun compute(ls: Learnsets, game: GameJson, mons: List<Mon>): Map<Int, MoveAccess> = computeAll(ls, game, mons).access

    /**
     * Entre dos formas igual de buenas, la del Pokémon que antes se tiene (con
     * una MT, el primero que puede aprenderla), al nivel más bajo, el de menor número.
     */
    private val ROUTE_ORDER = compareBy<MoveRoute>(
        { it.access },
        { Access.of(it.mon.availability) },
        { it.level ?: 0 },
        { it.mon.number },
        { it.mon.id },
    )

    /** Forcejeo. */
    const val STRUGGLE = 165

    /**
     * Todo lo del juego: cuándo se tiene cada movimiento ([GameMoves.access]),
     * la mejor forma de que nazca cada cría con él y cómo lo sabe cada padre
     * (para explicar cómo lo tiene un Pokémon concreto: [MonLearn]).
     */
    fun computeAll(ls: Learnsets, game: GameJson, mons: List<Mon>): GameMoves {
        val version = game.vg
        val byId = mons.associateBy { it.id }
        val breeding = Breeding(mons, version)
        val dayCare = game.dayCare?.let { Access(Phase.PRE, it.order) } ?: Access.NONE
        // Para criar un macho de los que solo llegan hembra (0.19.2): lo antes que se tiene un macho de cada
        // grupo huevo (o un Ditto) para dejarlo con ella.
        val ditto = mons.firstOrNull { it.number == 132 && !it.isForm }?.let { Access.of(it.availability) } ?: Access.NONE
        val firstMale = HashMap<String, Access>()
        for (m in mons) {
            if (m.isForm || !breeding.breedable(m) || !breeding.canBeMale(m) || breeding.onlySex(m) == 'F') continue
            val a = Access.of(m.availability)
            if (!a.obtainable) continue
            for (g in breeding.eggGroups(m)) if (firstMale[g]?.let { a < it } != false) firstMale[g] = a
        }
        /** Lo antes que se tiene un macho de [m] (si solo llega hembra, criándolo). */
        fun maleAccess(m: Mon): Access? {
            if (breeding.onlySex(m) != 'F') return null
            val partner = (breeding.eggGroups(m).mapNotNull { firstMale[it] } + ditto).minOrNull() ?: Access.NONE
            return dayCare and partner
        }
        fun descendants(m: Mon) = breeding.descendants(m)
        fun breedable(m: Mon) = breeding.breedable(m)
        fun canBeMale(m: Mon) = breeding.canBeMale(m)
        fun eggGroups(m: Mon) = breeding.eggGroups(m)
        fun mothers(child: Mon) = breeding.mothers(child)

        // Quién aprende qué en el juego, y cómo.
        class Direct(val mon: Mon, val way: LearnWay, val level: Int?)
        val direct = HashMap<Int, MutableList<Direct>>()
        val eggChildren = HashMap<Int, MutableList<Pair<Mon, Boolean>>>() // (cría, necesita padre)
        for ((pid, l) in ls.inVersion(version)) {
            val mon = byId[pid] ?: continue
            for (lm in l.levelUp) direct.getOrPut(lm.move) { ArrayList() } += Direct(mon, LearnWay.LEVEL, lm.level)
            for (method in LearnMethod.entries) {
                val way = when (method) {
                    LearnMethod.LEVEL -> continue
                    LearnMethod.MACHINE -> LearnWay.MACHINE
                    LearnMethod.TUTOR -> LearnWay.TUTOR
                    LearnMethod.FORM -> LearnWay.LEVEL
                    LearnMethod.EGG, LearnMethod.LIGHT_BALL -> {
                        for (m in l.moves(method)) {
                            eggChildren.getOrPut(m) { ArrayList() } += mon to (method == LearnMethod.EGG)
                        }
                        continue
                    }
                }
                for (m in l.moves(method)) direct.getOrPut(m) { ArrayList() } += Direct(mon, way, null)
            }
        }

        val out = HashMap<Int, MoveAccess>()
        val eggOut = HashMap<Int, Map<Int, MoveRoute>>()
        val fatherOut = HashMap<Int, Map<Int, MoveRoute>>()
        for (move in direct.keys + eggChildren.keys) {
            val sources = game.moveSources[move].orEmpty()
            val machine = sources.firstOrNull { it.key.startsWith("MT") || it.key.startsWith("MO") }
            val tutor = sources.firstOrNull { it.key == "tutor" }
            val routes = HashMap<LearnWay, MoveRoute>()
            fun offer(r: MoveRoute) {
                val cur = routes[r.way]
                if (cur == null || ROUTE_ORDER.compare(r, cur) < 0) routes[r.way] = r
            }
            // Padres posibles, por grupo huevo: lo antes que se tiene uno que lo sepa. También
            // los que no están en el juego (para decir con quién se podría, trayéndolo de otro).
            val fathers = HashMap<String, Pair<Access, Mon>>()
            // Cómo lo sabe cada padre (lo mejor de cada uno).
            val fatherHow = HashMap<Int, MoveRoute>()
            fun offerFather(m: Mon, acc0: Access, how0: MoveRoute): Boolean {
                if (!canBeMale(m) || !breedable(m)) return false
                // Si en el juego solo llega hembra, el macho hay que criarlo (salvo que ya sea una cría).
                val bred = if (how0.way == LearnWay.EGG) null else maleAccess(m)
                val acc = if (bred != null) acc0 and bred else acc0
                val how = if (bred != null) how0.copy(bredMale = true) else how0
                val known = fatherHow[m.id]
                if (known == null || acc < known.access) fatherHow[m.id] = how.copy(access = acc)
                var changed = false
                for (g in eggGroups(m)) {
                    val cur = fathers[g]
                    if (cur == null || acc < cur.first) {
                        fathers[g] = acc to m
                        changed = true
                    } else if (acc.compareTo(cur.first) == 0 && m.number < cur.second.number) {
                        // A la par, el de menor número (Cottonee antes que Whimsicott): no cambia nada más.
                        fathers[g] = acc to m
                    }
                }
                return changed
            }

            for (d in direct[move].orEmpty()) {
                val acc = when (d.way) {
                    LearnWay.MACHINE -> Access.of(d.mon.availability) and (machine?.let(Access::of) ?: Access.NONE)
                    LearnWay.TUTOR -> Access.of(d.mon.availability) and (tutor?.let(Access::of) ?: Access.NONE)
                    else -> Access.of(d.mon.availability)
                }
                val source = when (d.way) {
                    LearnWay.MACHINE -> machine
                    LearnWay.TUTOR -> tutor
                    else -> null
                }
                val route = MoveRoute(d.way, acc, d.mon, level = d.level, source = source)
                offer(route)
                offerFather(d.mon, acc, route)
            }

            val children = eggChildren[move].orEmpty()
            if (children.isNotEmpty()) {
                val eggBest = HashMap<Int, MoveRoute>()
                var round = 0
                var changed = true
                while (changed && round++ < 8) {
                    changed = false
                    for ((child, needsFather) in children) {
                        for (mother in mothers(child)) {
                            val base = dayCare and Access.of(mother.availability)
                            val candidates: List<Pair<Access, Mon?>> = if (needsFather) {
                                eggGroups(mother).mapNotNull { g -> fathers[g]?.let { (a, f) -> (base and a) to f } }
                            } else {
                                listOf(base to null)
                            }
                            for ((acc, father) in candidates) {
                                val cur = eggBest[child.id]
                                if (cur == null || acc < cur.access) {
                                    val route = MoveRoute(LearnWay.EGG, acc, child, father = father)
                                    eggBest[child.id] = route
                                    // La cría (y sus evoluciones) ya puede ser padre.
                                    for (d in descendants(child)) {
                                        val a = if (d.id == child.id) acc else acc and Access.of(d.availability)
                                        if (offerFather(d, a, route)) changed = true
                                    }
                                }
                            }
                        }
                    }
                }
                // Lo que no se consigue en el juego no cuenta para cuándo se tiene (sí para explicarlo).
                eggBest.values.filter { it.access.phase != Phase.NONE }.forEach(::offer)
                eggOut[move] = eggBest
            }
            if (fatherHow.isNotEmpty()) fatherOut[move] = fatherHow
            if (routes.isNotEmpty()) out[move] = MoveAccess(routes)
        }
        out[STRUGGLE] = MoveAccess(emptyMap(), always = true)
        return GameMoves(game, out, eggOut, fatherOut, breeding)
    }
}

/**
 * Lo calculado de un juego: cuándo se tiene cada movimiento ([access]), por
 * movimiento la mejor forma de que nazca cada cría con él ([egg], por id de la
 * cría; también si el padre no está en el juego, con fase NONE) y cómo lo sabe
 * cada padre posible ([fatherHow], por id del padre).
 */
class GameMoves(
    val game: GameJson,
    val access: Map<Int, MoveAccess>,
    val egg: Map<Int, Map<Int, MoveRoute>>,
    val fatherHow: Map<Int, Map<Int, MoveRoute>>,
    val breeding: Breeding,
) {
    /** La MT/MO o el tutor de [move] en el juego (dónde y cuándo). */
    fun machineOf(move: Int): MoveSourceJson? =
        game.moveSources[move].orEmpty().firstOrNull { it.key.startsWith("MT") || it.key.startsWith("MO") }

    fun tutorOf(move: Int): MoveSourceJson? = game.moveSources[move].orEmpty().firstOrNull { it.key == "tutor" }
}

/**
 * Familias y cría: quién puede ser madre de quién y quién puede ser padre. [vg]: el juego (su version group),
 * para lo que en él solo llega de un sexo ([onlySex]).
 */
class Breeding(mons: List<Mon>, vg: Int = 0) {
    private val species = mons.filter { !it.isForm }.associateBy { it.number }

    /**
     * Lo que en el juego solo llega de un sexo, por número: el Pokémon de un intercambio del juego que no sale de
     * otra forma, y lo que evoluciona de él (0.19.2: el Cottonee de Ciudad Esmalte es hembra; Serebii, "In-Game
     * Trades"). El otro sexo, solo criándolo.
     */
    private val fixedSex: Map<Int, Char> = buildMap {
        for ((n, sex) in TRADE_SEX[vg].orEmpty()) {
            val s = species[n] ?: continue
            val av = s.availability ?: continue
            if (!av.how.all { it.how.startsWith("Intercambio en el juego") }) continue
            val queue = ArrayDeque(listOf(n))
            while (queue.isNotEmpty()) {
                val cur = species[queue.removeFirst()] ?: continue
                // Lo que evoluciona de él cuenta solo si no sale por su cuenta.
                if (cur.number != n && cur.availability?.how?.isNotEmpty() == true) continue
                put(cur.number, sex)
                queue.addAll(cur.next)
            }
        }
    }

    /** El único sexo con el que [m] llega en el juego (null: cualquiera). */
    fun onlySex(m: Mon): Char? = fixedSex[m.number]

    /** De dónde llega así ("del intercambio de Ciudad Esmalte"), para decirlo. */
    fun onlySexWhere(m: Mon): String? {
        if (onlySex(m) == null) return null
        var cur: Mon? = m
        var guard = 0
        while (cur != null && guard++ < 4) {
            cur.availability?.how?.firstOrNull { it.how.startsWith("Intercambio en el juego") }?.let { return "del intercambio de ${it.where}" }
            cur = cur.pre?.let { species[it] }
        }
        return null
    }

    /** La especie de la que viene toda la familia. */
    fun root(n: Int): Int {
        var cur = n
        var guard = 0
        while (guard++ < 5) cur = species[cur]?.pre ?: break
        return cur
    }

    private val families = species.values.groupBy { root(it.number) }

    fun family(n: Int): List<Mon> = families[root(n)].orEmpty()

    /** Él y todo lo que viene de él. */
    fun descendants(m: Mon): List<Mon> {
        val out = ArrayList<Mon>()
        val queue = ArrayDeque(listOf(m.number))
        while (queue.isNotEmpty()) {
            val n = queue.removeFirst()
            val s = species[n] ?: continue
            out += s
            queue.addAll(s.next)
        }
        return out
    }

    fun breedable(m: Mon) = "no-eggs" !in m.speciesEntry.eg
    fun canBeMale(m: Mon) = m.genderRate in 0..7
    fun canBeFemale(m: Mon) = m.genderRate in 1..8
    fun eggGroups(m: Mon) = m.speciesEntry.eg.filter { it != "no-eggs" && it != "ditto" }

    /** Las hembras de las que nace [child] (las de su familia; Nidoran♂ y Volbeat, de Nidoran♀ e Illumise). */
    fun mothers(child: Mon): List<Mon> {
        val extra = EXTRA_MOTHERS[child.number].orEmpty().flatMap { family(it) }
        return (family(child.number) + extra).filter { canBeFemale(it) && breedable(it) }
    }

    private companion object {
        /** Nidoran♂ y Volbeat nacen de hembras de otra especie (Nidoran♀, Illumise). */
        val EXTRA_MOTHERS = mapOf(32 to listOf(29), 313 to listOf(314))

        /**
         * Los intercambios del juego de sexo fijo, por juego (version group): número → sexo. Negro/Blanco (11):
         * Cottonee "Fluffee" ♀ (Ciudad Esmalte, en Blanco) y Munchlax "Gorge" ♂ (Pueblo Arenisca); Serebii.
         */
        val TRADE_SEX = mapOf(11 to mapOf(546 to 'F', 446 to 'M'))
    }
}
