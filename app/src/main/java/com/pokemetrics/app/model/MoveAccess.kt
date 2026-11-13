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
 */
data class MoveRoute(
    val way: LearnWay,
    val access: Access,
    val mon: Mon,
    val level: Int? = null,
    val source: MoveSourceJson? = null,
    val father: Mon? = null,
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
 * Cuándo puedes tener cada movimiento en un juego (de momento, Pokémon Blanco):
 * con quién lo aprende ([Mon.availability]) y cómo, en ese juego:
 *
 * - subiendo de nivel (o al cambiar de forma, Rotom): cuando tienes al Pokémon;
 * - con MT/MO o tutor: cuando tienes al Pokémon Y la MT/MO o el tutor
 *   ([GameJson.moveSources]);
 * - por huevo: una hembra de su familia, un padre que lo sepa (de un grupo
 *   huevo compatible; en la Gen 5 los movimientos huevo solo los pasa el padre)
 *   y la guardería. Los padres pueden haberlo aprendido a su vez por huevo
 *   (cadenas de cría).
 *
 * Sin eventos ni Poké Transfer. Para comparar fechas se usa el orden de la
 * aventura (el mismo que el de los Pokémon).
 */
object MoveAccessCalc {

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

    /** Nidoran♂ y Volbeat nacen de hembras de otra especie (Nidoran♀, Illumise). */
    /** Forcejeo. */
    const val STRUGGLE = 165

    private val EXTRA_MOTHERS = mapOf(32 to listOf(29), 313 to listOf(314))

    fun compute(ls: Learnsets, game: GameJson, mons: List<Mon>): Map<Int, MoveAccess> {
        val version = game.vg
        val byId = mons.associateBy { it.id }
        val species = mons.filter { !it.isForm }.associateBy { it.number }
        val dayCare = game.dayCare?.let { Access(Phase.PRE, it.order) } ?: Access.NONE

        // Familias: por la especie de la que viene todo.
        fun root(n: Int): Int {
            var cur = n
            var guard = 0
            while (guard++ < 5) cur = species[cur]?.pre ?: break
            return cur
        }
        val families = species.values.groupBy { root(it.number) }
        fun family(n: Int): List<Mon> = families[root(n)].orEmpty()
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
        fun mothers(child: Mon): List<Mon> {
            val extra = EXTRA_MOTHERS[child.number].orEmpty().flatMap { family(it) }
            return (family(child.number) + extra).filter { canBeFemale(it) && breedable(it) }
        }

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
        for (move in direct.keys + eggChildren.keys) {
            val sources = game.moveSources[move].orEmpty()
            val machine = sources.firstOrNull { it.key.startsWith("MT") || it.key.startsWith("MO") }
            val tutor = sources.firstOrNull { it.key == "tutor" }
            val routes = HashMap<LearnWay, MoveRoute>()
            fun offer(r: MoveRoute) {
                val cur = routes[r.way]
                if (cur == null || ROUTE_ORDER.compare(r, cur) < 0) routes[r.way] = r
            }
            // Padres posibles, por grupo huevo: lo antes que se tiene uno que lo sepa.
            val fathers = HashMap<String, Pair<Access, Mon>>()
            fun offerFather(m: Mon, acc: Access): Boolean {
                if (!canBeMale(m) || !breedable(m) || acc.phase == Phase.NONE) return false
                var changed = false
                for (g in eggGroups(m)) {
                    val cur = fathers[g]
                    if (cur == null || acc < cur.first) {
                        fathers[g] = acc to m
                        changed = true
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
                offer(MoveRoute(d.way, acc, d.mon, level = d.level, source = source))
                offerFather(d.mon, acc)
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
                                    eggBest[child.id] = MoveRoute(LearnWay.EGG, acc, child, father = father)
                                    // La cría (y sus evoluciones) ya puede ser padre.
                                    for (d in descendants(child)) {
                                        val a = if (d.id == child.id) acc else acc and Access.of(d.availability)
                                        if (offerFather(d, a)) changed = true
                                    }
                                }
                            }
                        }
                    }
                }
                eggBest.values.forEach(::offer)
            }
            if (routes.isNotEmpty()) out[move] = MoveAccess(routes)
        }
        out[STRUGGLE] = MoveAccess(emptyMap(), always = true)
        return out
    }
}
