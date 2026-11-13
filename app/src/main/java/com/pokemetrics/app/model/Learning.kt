package com.pokemetrics.app.model

import com.pokemetrics.app.data.LearnMethod
import com.pokemetrics.app.data.Learner
import com.pokemetrics.app.data.Learnsets

/** Un movimiento que aprende un Pokémon, y cómo (con nivel o MT si toca). */
data class LearnedMove(val move: Move, val method: LearnMethod, val level: Int? = null, val machine: String? = null)

/** Lo que aprende un Pokémon en un juego, agrupado por cómo. */
class MonMoves(val version: Int, val byMethod: Map<LearnMethod, List<LearnedMove>>) {
    val count: Int get() = byMethod.values.sumOf { it.size }
    fun of(method: LearnMethod): List<LearnedMove> = byMethod[method].orEmpty()
}

/** Un Pokémon del contexto que aprende un movimiento. */
data class MoveLearner(val mon: Mon, val learner: Learner)

/** Un Pokémon del contexto que tiene una habilidad. */
data class AbilityHolder(val mon: Mon, val hidden: Boolean)

/** Lo que aprende cada uno y quién aprende qué, en los juegos de un contexto. */
object Learning {

    /**
     * Lo que aprende [pokemon] en el juego [version] (null si no hay datos de
     * él en ese juego). [prevos]: sus preevoluciones (ids); sus movimientos
     * huevo cuentan también como suyos (nace de ellas con ellos).
     */
    fun movesOf(dex: Dex, ls: Learnsets, pokemon: Int, version: Int, prevos: List<Int> = emptyList()): MonMoves? {
        val gen = dex.version(version)?.gen ?: return null
        val l = ls.of(pokemon, version) ?: return null
        val inherited = prevos.flatMap { p ->
            ls.of(p, version)?.let { it.moves(LearnMethod.EGG).toList() + it.moves(LearnMethod.LIGHT_BALL).toList() }.orEmpty()
        }.toSet() - l.moves(LearnMethod.EGG).toSet() - l.moves(LearnMethod.LIGHT_BALL).toSet()
        val out = LinkedHashMap<LearnMethod, List<LearnedMove>>()
        val level = l.levelUp.mapNotNull { lm -> dex.move(lm.move, gen)?.let { LearnedMove(it, LearnMethod.LEVEL, level = lm.level) } }
        if (level.isNotEmpty()) out[LearnMethod.LEVEL] = level
        for (method in LearnMethod.entries) {
            if (method == LearnMethod.LEVEL) continue
            val ids = l.moves(method).toList() + if (method == LearnMethod.EGG) inherited.sorted() else emptyList()
            val list = ids.mapNotNull { id -> dex.move(id, gen) }.map { m ->
                LearnedMove(m, method, machine = if (method == LearnMethod.MACHINE) m.machine(version) else null)
            }
            if (list.isEmpty()) continue
            out[method] = if (method == LearnMethod.MACHINE) {
                list.sortedWith(compareBy({ Move.machineOrder(it.machine) }, { TextSearch.normalize(it.move.name) }))
            } else {
                list.sortedBy { TextSearch.normalize(it.move.name) }
            }
        }
        return MonMoves(version, out)
    }

    /**
     * Quién aprende [move] en el juego [version], entre los Pokémon [mons] del
     * contexto: las formas solo si lo aprenden distinto que su especie (Rotom
     * Calor y Sofoco, sí; Deoxys Ataque, que aprende lo mismo, no). Por cómo
     * lo aprende y, dentro, por número.
     */
    fun learners(ls: Learnsets, move: Int, version: Int, mons: List<Mon>): List<MoveLearner> {
        val byId = mons.associateBy { it.id }
        val all = ls.learners(move, version).associateBy { it.pokemon }
        return all.values.mapNotNull { l ->
            val mon = byId[l.pokemon] ?: return@mapNotNull null
            if (mon.isForm) {
                val base = all[mon.number]
                if (base != null && base.methods == l.methods && base.levels == l.levels) return@mapNotNull null
            }
            MoveLearner(mon, l)
        }.sortedWith(compareBy({ it.mon.number }, { it.mon.isForm }, { it.mon.id }))
    }

    /**
     * Quién tiene la habilidad [ability] en el contexto: primero los que la
     * tienen normal y luego como oculta; las formas solo si la tienen distinto
     * que su especie.
     */
    fun holders(ability: Int, mons: List<Mon>): List<AbilityHolder> {
        val species = mons.filter { !it.isForm }.associateBy { it.number }
        return mons.mapNotNull { m ->
            val a = m.abilities.firstOrNull { it.id == ability } ?: return@mapNotNull null
            if (m.isForm) {
                val same = species[m.number]?.abilities?.any { it.id == ability && it.hidden == a.hidden } == true
                if (same) return@mapNotNull null
            }
            AbilityHolder(m, a.hidden)
        }.sortedWith(compareBy({ it.hidden }, { it.mon.number }, { it.mon.isForm }, { it.mon.id }))
    }

    /** Las preevoluciones de [mon] (sus ids), de la más cercana a la primera. */
    fun prevos(mon: Mon, species: Map<Int, Mon>): List<Int> {
        val out = ArrayList<Int>()
        var pre = mon.pre?.let { species[it] }
        while (pre != null && out.size < 4) {
            out += pre.id
            pre = pre.pre?.let { species[it] }
        }
        return out
    }

    /**
     * Cómo puede tener [mon] cada movimiento en el juego [version] (por id
     * del movimiento): lo suyo (nivel, MT/MO, huevo, tutor; el cambio de forma
     * de Rotom, como nivel), los movimientos huevo de la especie de la que
     * nace (Garchomp: los de Gible) y, como [MonLearnWay.PREVO], lo que solo
     * aprende alguna preevolución. [species]: los Pokémon del contexto por número.
     */
    fun waysOf(mon: Mon, species: Map<Int, Mon>, ls: Learnsets, version: Int): Map<Int, Set<MonLearnWay>> {
        val out = HashMap<Int, MutableSet<MonLearnWay>>()
        fun add(move: Int, way: MonLearnWay) {
            out.getOrPut(move) { HashSet() } += way
        }
        ls.of(mon.id, version)?.let { l ->
            for (method in LearnMethod.entries) for (move in l.moves(method)) add(move, MonLearnWay.of(method.way))
        }
        val own = out.keys.toSet()
        var pre = mon.pre?.let { species[it] }
        var guard = 0
        while (pre != null && guard++ < 4) {
            ls.of(pre.id, version)?.let { l ->
                for (method in LearnMethod.entries) {
                    val egg = method == LearnMethod.EGG || method == LearnMethod.LIGHT_BALL
                    for (move in l.moves(method)) {
                        if (egg) add(move, MonLearnWay.EGG) else if (move !in own) add(move, MonLearnWay.PREVO)
                    }
                }
            }
            pre = pre.pre?.let { species[it] }
        }
        return out
    }

    /**
     * Lo que puede llegar a saber cada Pokémon en los juegos [versions] (con
     * juego, el suyo; sin juego, cualquiera de la generación), con los
     * movimientos huevo de su especie base y lo que aprenden sus
     * preevoluciones: para el filtro "Aprende" de la lista.
     */
    fun index(ls: Learnsets, versions: List<Int>, mons: List<Mon>): MoveIndex {
        val species = mons.filter { !it.isForm }.associateBy { it.number }
        val cache = HashMap<Int, Set<Int>>()
        return MoveIndex { m ->
            synchronized(cache) {
                cache.getOrPut(m.id) {
                    val out = HashSet<Int>()
                    for (v in versions) out += waysOf(m, species, ls, v).keys
                    out
                }
            }
        }
    }
}

/** Lo que puede aprender cada Pokémon (en el contexto de la lista). */
fun interface MoveIndex {
    fun movesOf(m: Mon): Set<Int>
}
