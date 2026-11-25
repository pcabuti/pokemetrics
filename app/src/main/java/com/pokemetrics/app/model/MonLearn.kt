package com.pokemetrics.app.model

import com.pokemetrics.app.data.LearnMethod
import com.pokemetrics.app.data.Learnsets
import com.pokemetrics.app.data.MoveSourceJson

/**
 * Una forma de que un Pokémon concreto tenga un movimiento (suyo, 0.10.0: "que
 * quede claro, cuando pongo como filtro un Pokémon que lo aprende, cómo lo
 * aprende"). [way]: cómo; [level]: a qué nivel (el suyo o, antes de
 * evolucionar, el de la preevolución; null al cambiar de forma); [machine]: la
 * MT/MO ("MT26") del juego de referencia; [via]: antes de evolucionar, la
 * preevolución que lo aprende ([viaWay]: cómo), y en el huevo, la especie que
 * nace si no es él (Munna para Musharna); [lightBall]: el huevo de Pichu con
 * la Bola Luminosa.
 *
 * Con juego: [access], cuándo se tiene (lo antes posible); [source], dónde
 * están la MT/MO o el tutor; [father], el padre que se lo pasa, y
 * [fatherHow], cómo lo sabe él (nivel, MT, o por cría a su vez).
 */
data class MonRoute(
    val way: MonLearnWay,
    val level: Int? = null,
    val machine: String? = null,
    val via: Mon? = null,
    val viaWay: LearnWay? = null,
    val lightBall: Boolean = false,
    val access: Access? = null,
    val source: MoveSourceJson? = null,
    val father: Mon? = null,
    val fatherHow: MoveRoute? = null,
    /**
     * En el huevo, los demás padres posibles del juego (los que se pueden conseguir, de un grupo huevo que sirve),
     * de lo antes que se tienen a lo después; cada uno, cómo lo sabe (0.19.2: "la app me dice Cottonee y la cría,
     * Sunkern").
     */
    val fathers: List<Pair<Mon, MoveRoute>> = emptyList(),
) {
    /** Se tiene con lo que hay en el juego, sin intercambios ni nada de otro juego. */
    val inGame: Boolean get() = access?.obtainable == true

    /** En una celda: "Nv. 19", "MT26", "Tutor", "Huevo" o, antes de evolucionar, "Preev.". */
    val short: String
        get() = when (way) {
            MonLearnWay.LEVEL -> level?.let { "Nv. $it" } ?: "Forma"
            MonLearnWay.MACHINE -> machine ?: "MT/MO"
            MonLearnWay.TUTOR -> "Tutor"
            MonLearnWay.EGG -> "Huevo"
            MonLearnWay.PREVO -> "Preev."
        }

    /**
     * Lo que va debajo en la celda: con quién (el padre en el huevo, la
     * preevolución y cómo lo aprende ella).
     */
    val shortDetail: String?
        get() = when (way) {
            MonLearnWay.EGG -> father?.let { "♂ ${it.name}" } ?: when {
                lightBall -> "Bola Luminosa"
                access != null -> "sin padre"
                else -> null
            }
            MonLearnWay.PREVO -> via?.let { v ->
                val how = when (viaWay) {
                    LearnWay.LEVEL -> level?.let { "Nv. $it" }
                    LearnWay.MACHINE -> machine
                    LearnWay.TUTOR -> "tutor"
                    else -> null
                }
                listOfNotNull(v.name, how).joinToString(" ")
            }
            else -> null
        }

    /** Para ordenar: primero lo más sencillo (nivel, por nivel; MT, por número...). */
    val rank: Int
        get() = when (way) {
            MonLearnWay.LEVEL -> level ?: 0
            MonLearnWay.MACHINE -> 1_000 + (Move.machineOrder(machine).takeIf { it < Int.MAX_VALUE } ?: 999)
            MonLearnWay.TUTOR -> 3_000
            MonLearnWay.PREVO -> 4_000 + (level ?: 0)
            MonLearnWay.EGG -> 5_000
        }

    /**
     * Cómo se tiene, explicado: un título ("Subiendo de nivel", "Por cría"...) y
     * las frases. [mon]: quién lo aprende; [breeding] y [dayCare], para la cría.
     */
    fun explain(mon: Mon, breeding: Breeding?, dayCare: String?): Pair<String, List<String>> {
        val lines = ArrayList<String>()
        val title = when (way) {
            MonLearnWay.LEVEL -> {
                lines += when (level) {
                    null -> "${mon.displayName} lo aprende al cambiar de forma."
                    in 0..1 -> "${mon.displayName} lo aprende desde el nivel 1."
                    else -> "${mon.displayName} lo aprende al subir al nivel $level."
                }
                "Subiendo de nivel"
            }
            MonLearnWay.MACHINE -> {
                lines += "Con la ${machine ?: "MT/MO"}" + (source?.let { " (${it.where})." } ?: ".")
                machine ?: "MT/MO"
            }
            MonLearnWay.TUTOR -> {
                lines += source?.let { "Se lo enseña el tutor (${it.where})." } ?: "Se lo enseña un tutor."
                "Tutor"
            }
            MonLearnWay.PREVO -> {
                val v = via
                if (v != null) {
                    lines += when (viaWay) {
                        LearnWay.LEVEL -> when (level) {
                            null -> "${v.displayName} lo aprende al cambiar de forma"
                            in 0..1 -> "${v.displayName} lo aprende desde el nivel 1"
                            else -> "${v.displayName} lo aprende al subir al nivel $level"
                        }
                        LearnWay.MACHINE -> "${v.displayName} lo aprende con la ${machine ?: "MT/MO"}" +
                            (source?.let { " (${it.where})" } ?: "")
                        LearnWay.TUTOR -> "${v.displayName} lo aprende con el tutor" + (source?.let { " (${it.where})" } ?: "")
                        else -> "${v.displayName} lo aprende"
                    } + ", y lo conserva al evolucionar en ${mon.displayName}."
                    lines += "${mon.displayName} ya no lo puede aprender así: hay que enseñárselo antes."
                }
                "Antes de evolucionar"
            }
            MonLearnWay.EGG -> {
                val child = via ?: mon
                val mothers = breeding?.mothers(child).orEmpty().map { it.name }.distinct()
                val mother = when (mothers.size) {
                    0 -> "una hembra de su familia"
                    1 -> "una ${mothers[0]} hembra"
                    else -> "una hembra de ${joinWords(mothers, "o")}"
                }
                val where = dayCare?.let { " en la " + it.replaceFirstChar { c -> c.lowercase() } } ?: " en la guardería"
                if (lightBall) {
                    lines += "Nace ${child.name} con él si la madre ($mother) lleva la Bola Luminosa."
                } else {
                    val f = father
                    if (f != null) {
                        lines += "Deja $mother y un ${f.name} macho que lo sepa$where: nace ${child.name} con él."
                        fatherHow?.let { lines += fatherLine(f, it) }
                        if (fatherHow?.bredMale == true) {
                            val from = breeding?.onlySexWhere(f)?.let { " $it" } ?: ""
                            lines += "El ${f.name}$from es hembra: un macho, solo criándolo (con ella y un macho de su grupo huevo o un Ditto)."
                        }
                        if (fathers.isNotEmpty()) {
                            lines += "Es el que antes se tiene. El plan de cría (Partida → Criar) elige el que menos tarda con tus medallas: puede ser otro de los que lo saben."
                        }
                    } else {
                        lines += "Nace ${child.name} con él si el padre lo sabe (deja $mother con un macho que lo sepa$where)."
                        if (access != null) {
                            lines += "En este juego no lo sabe ningún padre posible: haría falta uno traído de otro juego que lo aprendiera allí."
                        }
                    }
                }
                if (child.id != mon.id) lines += "Lo conserva al evolucionar en ${mon.displayName}."
                "Por cría"
            }
        }
        return title to lines
    }

    /** Cómo lo sabe el padre y, si no está en el juego, qué hace falta. */
    private fun fatherLine(f: Mon, how: MoveRoute): String {
        val knows = when (how.way) {
            LearnWay.LEVEL -> when (val lv = how.level) {
                null -> "${f.name} lo aprende al cambiar de forma"
                in 0..1 -> "${f.name} lo aprende desde el nivel 1"
                else -> "${f.name} lo aprende al nivel $lv"
            }
            LearnWay.MACHINE -> "${f.name} lo aprende con la ${how.source?.key ?: "MT/MO"}"
            LearnWay.TUTOR -> "${f.name} lo aprende con el tutor"
            LearnWay.EGG -> if (how.mon.id == f.id) {
                "${f.name} lo hereda a su vez por cría" + (how.father?.let { " (de un ${it.name})" } ?: "")
            } else {
                "${f.name} lo hereda de ${how.mon.name} por cría" + (how.father?.let { " (de un ${it.name})" } ?: "")
            }
        }
        val avail = when (how.access.phase) {
            Phase.PRE, Phase.POST -> ""
            Phase.TRADE -> "; en este juego, solo intercambiando"
            Phase.NONE -> "; no está en este juego: solo trayéndolo de otro juego"
        }
        return "$knows$avail."
    }
}

/**
 * Cómo puede tener un Pokémon concreto cada movimiento: lo de [Learning.waysOf],
 * con el detalle de cada forma y, con juego, cuándo y con quién.
 */
object MonLearn {

    /** Primero lo que antes se tiene; a la par, lo más sencillo. */
    private val ORDER = compareBy<MonRoute>({ it.access ?: Access(Phase.PRE, 0) }, { it.rank })

    /**
     * Por id del movimiento, las formas de que [mon] lo tenga en el juego
     * [version] (la mejor primero; una por forma y preevolución). [species]:
     * los Pokémon del contexto por número; [game]: con juego, lo calculado de
     * él (si no, sin [MonRoute.access]).
     */
    fun routesOf(
        mon: Mon,
        species: Map<Int, Mon>,
        ls: Learnsets,
        version: Int,
        dex: Dex,
        game: GameMoves? = null,
    ): Map<Int, List<MonRoute>> {
        val out = HashMap<Int, MutableList<MonRoute>>()
        fun add(move: Int, r: MonRoute) {
            out.getOrPut(move) { ArrayList() } += r
        }
        fun machineOf(move: Int) = dex.moveJson(move)?.mt?.get(version)
        val monAccess = Access.of(mon.availability)
        val byId = species.values.associateBy { it.id }

        fun withAccess(r: MonRoute, move: Int, holder: Mon, way: LearnWay, evolves: Boolean): MonRoute {
            if (game == null) return r
            val own = Access.of(holder.availability)
            val (acc, source) = when (way) {
                LearnWay.MACHINE -> game.machineOf(move).let { s -> (own and (s?.let(Access::of) ?: Access.NONE)) to s }
                LearnWay.TUTOR -> game.tutorOf(move).let { s -> (own and (s?.let(Access::of) ?: Access.NONE)) to s }
                else -> own to null
            }
            return r.copy(access = if (evolves) acc and monAccess else acc, source = source)
        }

        fun eggRoute(move: Int, child: Mon, lightBall: Boolean): MonRoute {
            val base = MonRoute(MonLearnWay.EGG, via = child.takeIf { it.id != mon.id }, lightBall = lightBall)
            if (game == null) return base
            val r = game.egg[move]?.get(child.id)
                ?: return base.copy(access = Access.NONE)
            val acc = if (child.id != mon.id) r.access and monAccess else r.access
            // Los demás padres que sirven: de un grupo huevo de sus madres, que se consiguen en el juego.
            val groups = game.breeding.mothers(child).flatMap { game.breeding.eggGroups(it) }.toSet()
            val others = game.fatherHow[move].orEmpty().entries
                .filter { (id, how) ->
                    id != r.father?.id && how.access.obtainable &&
                        (r.father == null || byId[id]?.let { game.breeding.root(it.number) } != game.breeding.root(r.father.number)) &&
                        // Los de su propia familia (un macho que ya lo heredó) no son otra forma de empezar.
                        byId[id]?.let { game.breeding.root(it.number) } != game.breeding.root(child.number) &&
                        byId[id]?.let { f -> game.breeding.eggGroups(f).any { it in groups } } == true
                }
                .map { (id, how) -> byId.getValue(id) to how }
                // De cada familia, el primero (Cottonee antes que Whimsicott si van a la par).
                .sortedWith(compareBy({ it.second.access }, { it.first.number }))
                .distinctBy { game.breeding.root(it.first.number) }
                .take(8)
            return base.copy(
                access = acc,
                father = r.father,
                fatherHow = r.father?.let { game.fatherHow[move]?.get(it.id) },
                fathers = others,
            )
        }

        // Lo suyo.
        val own = ls.of(mon.id, version)
        val ownMoves = HashSet<Int>()
        if (own != null) {
            for (lm in own.levelUp.groupBy { it.move }.mapValues { (_, l) -> l.minOf { it.level } }) {
                add(lm.key, withAccess(MonRoute(MonLearnWay.LEVEL, level = lm.value), lm.key, mon, LearnWay.LEVEL, false))
                ownMoves += lm.key
            }
            for (move in own.moves(LearnMethod.FORM)) {
                add(move, withAccess(MonRoute(MonLearnWay.LEVEL), move, mon, LearnWay.LEVEL, false))
                ownMoves += move
            }
            for (move in own.moves(LearnMethod.MACHINE)) {
                add(move, withAccess(MonRoute(MonLearnWay.MACHINE, machine = machineOf(move)), move, mon, LearnWay.MACHINE, false))
                ownMoves += move
            }
            for (move in own.moves(LearnMethod.TUTOR)) {
                add(move, withAccess(MonRoute(MonLearnWay.TUTOR), move, mon, LearnWay.TUTOR, false))
                ownMoves += move
            }
            val eggs = own.moves(LearnMethod.EGG).toSet()
            val light = own.moves(LearnMethod.LIGHT_BALL).toSet()
            for (move in eggs + light) {
                add(move, eggRoute(move, mon, lightBall = move in light && move !in eggs))
                ownMoves += move
            }
        }

        // Lo de sus preevoluciones: sus movimientos huevo (nace de ellas con ellos) y lo que solo aprenden ellas.
        var pre = mon.pre?.let { species[it] }
        var guard = 0
        val prevoBest = HashMap<Int, MonRoute>()
        val eggDone = HashSet<Int>()
        while (pre != null && guard++ < 4) {
            val p = pre
            ls.of(p.id, version)?.let { l ->
                val eggs = l.moves(LearnMethod.EGG).toSet()
                val light = l.moves(LearnMethod.LIGHT_BALL).toSet()
                for (move in eggs + light) {
                    if (move in ownMoves && out[move].orEmpty().any { it.way == MonLearnWay.EGG }) continue
                    if (!eggDone.add(move)) continue
                    add(move, eggRoute(move, p, lightBall = move in light && move !in eggs))
                }
                fun offerPrevo(move: Int, r: MonRoute) {
                    if (move in ownMoves) return
                    val cur = prevoBest[move]
                    if (cur == null || ORDER.compare(r, cur) < 0) prevoBest[move] = r
                }
                for (lm in l.levelUp.groupBy { it.move }.mapValues { (_, v) -> v.minOf { it.level } }) {
                    offerPrevo(lm.key, withAccess(MonRoute(MonLearnWay.PREVO, level = lm.value, via = p, viaWay = LearnWay.LEVEL), lm.key, p, LearnWay.LEVEL, true))
                }
                for (move in l.moves(LearnMethod.FORM)) {
                    offerPrevo(move, withAccess(MonRoute(MonLearnWay.PREVO, via = p, viaWay = LearnWay.LEVEL), move, p, LearnWay.LEVEL, true))
                }
                for (move in l.moves(LearnMethod.MACHINE)) {
                    offerPrevo(move, withAccess(MonRoute(MonLearnWay.PREVO, machine = machineOf(move), via = p, viaWay = LearnWay.MACHINE), move, p, LearnWay.MACHINE, true))
                }
                for (move in l.moves(LearnMethod.TUTOR)) {
                    offerPrevo(move, withAccess(MonRoute(MonLearnWay.PREVO, via = p, viaWay = LearnWay.TUTOR), move, p, LearnWay.TUTOR, true))
                }
            }
            pre = p.pre?.let { species[it] }
        }
        for ((move, r) in prevoBest) add(move, r)
        return out.mapValues { (_, l) -> l.sortedWith(ORDER) }
    }

    /** Las formas, como en [Learning.waysOf]. */
    fun waysOf(routes: Map<Int, List<MonRoute>>): Map<Int, Set<MonLearnWay>> =
        routes.mapValues { (_, l) -> l.map { it.way }.toSet() }

    /** De estas formas ([l]), las que admite el filtro de formas [ways] (las pedidas, si hay). */
    fun admitted(l: List<MonRoute>, ways: Pick<MonLearnWay>): List<MonRoute> =
        if (ways.yes.isEmpty()) l else l.filter { it.way in ways.yes }
}
