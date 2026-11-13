package com.pokemetrics.app.data

/** Cómo aprende un Pokémon un movimiento (en un juego). */
enum class LearnMethod(val code: Char, val label: String, val short: String) {
    LEVEL('L', "Subiendo de nivel", "Nivel"),
    MACHINE('M', "Con MT o MO", "MT/MO"),
    EGG('E', "Por huevo (cría)", "Huevo"),
    /** Pichu con Placaje Eléctrico: de un huevo puesto con la Bola Luminosa equipada. */
    LIGHT_BALL('B', "Por huevo, con la Bola Luminosa equipada", "Huevo"),
    TUTOR('T', "Con un tutor de movimientos", "Tutor"),
    /** Rotom: al volver a su forma normal, si no le queda ningún movimiento de su forma. */
    FORM('F', "Al cambiar de forma", "Forma");

    companion object {
        fun of(code: Char): LearnMethod? = entries.firstOrNull { it.code == code }
    }
}

data class LevelMove(val level: Int, val move: Int)

/** Lo que aprende un Pokémon en un juego. */
class Learnset(
    /** Subiendo de nivel, en el orden del juego (nivel 1 = los que trae al empezar). */
    val levelUp: List<LevelMove>,
    private val others: Map<LearnMethod, IntArray>,
) {
    fun moves(method: LearnMethod): IntArray = when (method) {
        LearnMethod.LEVEL -> levelUp.map { it.move }.distinct().toIntArray()
        else -> others[method] ?: EMPTY
    }

    /** Todos los movimientos que puede aprender, sea como sea. */
    val all: Set<Int> by lazy {
        val out = HashSet<Int>()
        levelUp.forEach { out += it.move }
        others.values.forEach { a -> a.forEach { out += it } }
        out
    }

    /** Cómo aprende [move] (vacío si no lo aprende). Los niveles, en [levelsOf]. */
    fun methodsOf(move: Int): List<LearnMethod> = LearnMethod.entries.filter { m ->
        if (m == LearnMethod.LEVEL) levelUp.any { it.move == move } else others[m]?.contains(move) == true
    }

    fun levelsOf(move: Int): List<Int> = levelUp.filter { it.move == move }.map { it.level }

    private companion object {
        val EMPTY = IntArray(0)
    }
}

/**
 * Qué aprende cada Pokémon en cada juego (assets/learnsets.txt, de
 * tools/build_data.py): una línea por Pokémon, juego y forma de aprender,
 * "<id del Pokémon> <juego> <forma> <movimientos>", y en las de nivel cada
 * movimiento es "nivel:movimiento".
 */
class Learnsets private constructor(private val byKey: Map<Long, Learnset>) {

    fun of(pokemon: Int, version: Int): Learnset? = byKey[key(pokemon, version)]

    /** Lo que aprende cada Pokémon en el juego [version], por id del Pokémon. */
    fun inVersion(version: Int): Map<Int, Learnset> =
        byKey.entries.filter { (it.key and 0xFFFF).toInt() == version }.associate { (it.key shr 16).toInt() to it.value }

    /** Cómo se aprende cada movimiento en el juego [version] (de cualquiera que lo aprenda). */
    fun methodsByMove(version: Int): Map<Int, Set<LearnMethod>> {
        val out = HashMap<Int, MutableSet<LearnMethod>>()
        for (l in inVersion(version).values) {
            for (method in LearnMethod.entries) {
                for (m in l.moves(method)) out.getOrPut(m) { HashSet() } += method
            }
        }
        return out
    }

    /** Los juegos en los que hay datos de [pokemon]. */
    fun versionsOf(pokemon: Int): List<Int> =
        byKey.keys.filter { (it shr 16).toInt() == pokemon }.map { (it and 0xFFFF).toInt() }.sorted()

    /** Quién aprende [move] en el juego [version], y cómo. */
    fun learners(move: Int, version: Int): List<Learner> {
        val out = ArrayList<Learner>()
        for ((k, ls) in byKey) {
            if ((k and 0xFFFF).toInt() != version) continue
            val methods = ls.methodsOf(move)
            if (methods.isNotEmpty()) out += Learner((k shr 16).toInt(), methods, ls.levelsOf(move))
        }
        return out
    }

    companion object {
        private fun key(pokemon: Int, version: Int): Long = (pokemon.toLong() shl 16) or version.toLong()

        fun parse(text: String): Learnsets {
            val level = HashMap<Long, MutableList<LevelMove>>()
            val others = HashMap<Long, MutableMap<LearnMethod, IntArray>>()
            for (line in text.lineSequence()) {
                if (line.isBlank() || line.startsWith('#')) continue
                val parts = line.trim().split(' ')
                if (parts.size < 4) continue
                val pokemon = parts[0].toIntOrNull() ?: continue
                val version = parts[1].toIntOrNull() ?: continue
                val method = parts[2].singleOrNull()?.let(LearnMethod::of) ?: continue
                val k = key(pokemon, version)
                if (method == LearnMethod.LEVEL) {
                    val list = level.getOrPut(k) { ArrayList() }
                    for (i in 3 until parts.size) {
                        val t = parts[i]
                        val c = t.indexOf(':')
                        if (c < 0) continue
                        val lv = t.substring(0, c).toIntOrNull() ?: continue
                        val mv = t.substring(c + 1).toIntOrNull() ?: continue
                        list += LevelMove(lv, mv)
                    }
                } else {
                    val ids = IntArray(parts.size - 3) { parts[it + 3].toIntOrNull() ?: 0 }.filter { it > 0 }.toIntArray()
                    others.getOrPut(k) { HashMap() }[method] = ids
                }
            }
            val keys = level.keys + others.keys
            return Learnsets(keys.associateWith { k -> Learnset(level[k].orEmpty(), others[k].orEmpty()) })
        }
    }
}

/** Un Pokémon que aprende un movimiento: cómo (y a qué niveles, si es subiendo de nivel). */
data class Learner(val pokemon: Int, val methods: List<LearnMethod>, val levels: List<Int>)
