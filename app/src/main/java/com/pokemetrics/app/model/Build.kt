package com.pokemetrics.app.model

/**
 * Las naturalezas (desde la Gen 3): suben un stat un 10 % y bajan otro (las
 * cinco neutras, ninguno). En el orden de los juegos, que es una rejilla de
 * 5 × 5: fila, el que sube (Ataque, Defensa, Velocidad, At. Esp., Def. Esp.);
 * columna, el que baja (en el mismo orden). Los stats, como en [Mon.stats]
 * (0 PS, 1 Ataque, 2 Defensa, 3 At. Esp., 4 Def. Esp., 5 Velocidad).
 */
enum class Nature(val key: String, val label: String, val up: Int, val down: Int) {
    HARDY("hardy", "Fuerte", 1, 1),
    LONELY("lonely", "Huraña", 1, 2),
    BRAVE("brave", "Audaz", 1, 5),
    ADAMANT("adamant", "Firme", 1, 3),
    NAUGHTY("naughty", "Pícara", 1, 4),
    BOLD("bold", "Osada", 2, 1),
    DOCILE("docile", "Dócil", 2, 2),
    RELAXED("relaxed", "Plácida", 2, 5),
    IMPISH("impish", "Agitada", 2, 3),
    LAX("lax", "Floja", 2, 4),
    TIMID("timid", "Miedosa", 5, 1),
    HASTY("hasty", "Activa", 5, 2),
    SERIOUS("serious", "Seria", 5, 5),
    JOLLY("jolly", "Alegre", 5, 3),
    NAIVE("naive", "Ingenua", 5, 4),
    MODEST("modest", "Modesta", 3, 1),
    MILD("mild", "Afable", 3, 2),
    QUIET("quiet", "Mansa", 3, 5),
    BASHFUL("bashful", "Tímida", 3, 3),
    RASH("rash", "Alocada", 3, 4),
    CALM("calm", "Serena", 4, 1),
    GENTLE("gentle", "Amable", 4, 2),
    SASSY("sassy", "Grosera", 4, 5),
    CAREFUL("careful", "Cauta", 4, 3),
    QUIRKY("quirky", "Rara", 4, 4);

    val neutral: Boolean get() = up == down

    /** Lo que hace con el stat [i]: ×110, ×90 o ×100. */
    fun percent(i: Int): Int = when {
        neutral -> 100
        i == up -> 110
        i == down -> 90
        else -> 100
    }

    companion object {
        /** El orden de las filas y columnas de la rejilla (el de los juegos). */
        val GRID_STATS = listOf(1, 2, 5, 3, 4)

        fun of(key: String?): Nature? = entries.firstOrNull { it.key == key }
    }
}

/**
 * Un build (suyo, 0.13.0: "el build de un Pokémon. Poder seleccionar un
 * Pokémon. Sus IV y/o EV si quiero, su nivel si quiero, sus movimientos y
 * objetos"): lo que elige el usuario, tal cual se guarda. Se resuelve en el
 * contexto de cada momento ([BuildCalc]): lo que no existe en él se avisa y
 * no cuenta.
 */
data class Build(
    /** Para siempre (se guarda): el momento en que se creó. */
    val id: Long,
    /** El Pokémon (su id: la forma, si es una). */
    val mon: Int,
    /** Los cuatro huecos de movimientos (null: vacío). */
    val moves: List<Int?> = List(4) { null },
    /** El objeto (su clave), si lleva. */
    val item: String? = null,
    /** La habilidad elegida (null: la primera que tenga). */
    val ability: Int? = null,
    val level: Int = DEFAULT_LEVEL,
    /** null: sin naturaleza elegida (como una neutra). */
    val nature: Nature? = null,
    /** En el orden de los stats; en la Gen 1-2 no se usan (DV 15). */
    val ivs: List<Int> = List(6) { MAX_IV },
    val evs: List<Int> = List(6) { 0 },
    /** Contar lo que su habilidad hace solo a veces (Mar Llamas con pocos PS...). */
    val situational: Boolean = false,
    /** Uno de verdad de su partida (0.16.0: "Mis Pokémon"), con su contador de EVs; si no, un build. */
    val mine: Boolean = false,
    /** Su mote, si lo tiene (para distinguir dos iguales). */
    val nick: String? = null,
    /** Tiene Pokérus: dobla los EVs de cada combate. */
    val pokerus: Boolean = false,
    /** Dónde lo entrena ([ZoneRef]): sus Pokémon salen como botones del contador. */
    val trainZone: String? = null,
    /** Lo último que se le ha sumado o quitado, para deshacerlo (lo más nuevo, al final). */
    val evLog: List<EvStep> = emptyList(),
    /** Los EVs a los que va (0.16.1; null: sin objetivo): avisa al llegar y si uno se pasa. */
    val evGoal: List<Int>? = null,
    /** Su sexo, de los tuyos (0.17.0, para criar): 'M', 'F' o null (sin decir). */
    val gender: Char? = null,
    /** Sus IV son los de verdad (comprobados), no los de un build (0.17.0). */
    val ivsKnown: Boolean = false,
    /** De otro entrenador (otro ID): con él salen más huevos (0.17.0). */
    val otherOt: Boolean = false,
    /**
     * Sin sus IV de verdad, entre qué valores está cada uno (0.18.2: de una cría, lo que se marcó al nacer: "vale"
     * o "no vale" lo que pide el plan); null: nada.
     */
    val ivLow: List<Int>? = null,
    val ivHigh: List<Int>? = null,
    /**
     * Por hueco, el caso elegido de un ataque de potencia variable (0.17.2: el
     * peso del rival en Hierba Lazo, atacar segundo con Vendetta...); null: el
     * de primeras.
     */
    val cases: List<String?> = List(4) { null },
    /**
     * El clima del combate (0.18.3, [Weather]): null, el de su habilidad
     * (Llovizna...) o ninguno; [Weather.NONE], sin clima aunque la tenga.
     */
    val weather: String? = null,
    /** Lo demás del combate que se cuenta (0.18.3): las claves de [BattleCond]. */
    val battle: Set<String> = emptySet(),
    /** Sus subidas (o bajadas: Intimidación) de Ataque y de At. Esp. (0.18.3), de −6 a +6. */
    val atkStage: Int = 0,
    val spaStage: Int = 0,
    /** Sus rivales en la cobertura (0.19.1: "seleccionar un pokémon defensor"), por su número de Pokémon. */
    val foes: List<Int> = emptyList(),
) {
    val evTotal: Int get() = evs.sum()

    /**
     * Lo que se sabe de cada uno de sus IV (0.21.3): los de verdad, exactos; si no, entre qué valores (de una cría:
     * lo que se vio al nacer); null si no se sabe nada.
     */
    val ivKnowledge: List<IntRange>?
        get() = when {
            ivsKnown -> ivs.map { it..it }
            ivLow != null && ivHigh != null && ivLow.size == 6 && ivHigh.size == 6 -> (0 until 6).map { ivLow[it]..ivHigh[it] }
            else -> null
        }

    /** Otro movimiento en el hueco: su caso vuelve al de primeras. */
    fun withMove(slot: Int, move: Int?): Build = copy(
        moves = moves.toMutableList().also { it[slot] = move },
        cases = cases.toMutableList().also { it[slot] = null },
    )

    fun withCase(slot: Int, key: String?): Build = copy(cases = cases.toMutableList().also { it[slot] = key })

    fun withCond(key: String, on: Boolean): Build = copy(battle = if (on) battle + key else battle - key)

    companion object {
        /** Un IV en corto (0.21.3): "31", "≤ 17", "≥ 25", "12-30" o "?" si puede ser cualquiera. */
        fun ivText(r: IntRange): String = when {
            r.first <= 0 && r.last >= MAX_IV -> "?"
            r.first == r.last -> "${r.first}"
            r.last >= MAX_IV -> "≥ ${r.first}"
            r.first <= 0 -> "≤ ${r.last}"
            else -> "${r.first}-${r.last}"
        }

        /**
         * Lo que se guarda de una cría que te quedas (0.21.3): los IV que se saben del todo, exactos (los demás, a
         * 31 para los stats del build), y si se saben los seis, son los de verdad.
         */
        fun childIvs(ranges: Map<Int, IntRange>): Triple<List<Int>, List<Int>?, List<Int>?> {
            val exact = (0 until 6).map { s -> ranges[s]?.takeIf { it.first == it.last }?.first }
            val ivs = exact.map { it ?: MAX_IV }
            if (exact.all { it != null } || ranges.isEmpty()) return Triple(ivs, null, null)
            return Triple(ivs, (0 until 6).map { ranges[it]?.first ?: 0 }, (0 until 6).map { ranges[it]?.last ?: MAX_IV })
        }

        /** El de la Metro Batalla (y del Combate Club): de primeras, nivel 50. */
        const val DEFAULT_LEVEL = 50
        const val MAX_IV = 31
        const val MAX_EV = 255
        const val MAX_EV_TOTAL = 510
        /** Más de 252 no sirve: cada 4 EV es un punto, y 252 ya da el último. */
        const val USEFUL_EV = 252
    }
}

/** Los stats de verdad, a un nivel (Bulbapedia, "Stat"). */
object StatCalc {
    /**
     * Desde la Gen 3: PS = ⌊(2·base + IV + ⌊EV/4⌋)·nivel/100⌋ + nivel + 10; los
     * demás, ⌊(⌊(2·base + IV + ⌊EV/4⌋)·nivel/100⌋ + 5)·naturaleza⌋ (Shedinja,
     * siempre 1 PS).
     */
    fun stat(i: Int, base: Int, iv: Int, ev: Int, level: Int, nature: Nature?, shedinja: Boolean = false): Int {
        val core = (2 * base + iv + ev / 4) * level / 100
        if (i == 0) return if (shedinja) 1 else core + level + 10
        return (core + 5) * (nature?.percent(i) ?: 100) / 100
    }

    /**
     * Gen 1-2, con DV (0-15) y sin experiencia de stats: ⌊(base + DV)·2·nivel/100⌋
     * + 5 (los PS, + nivel + 10). La experiencia de stats aún no se elige aquí.
     */
    fun statOld(i: Int, base: Int, dv: Int, level: Int): Int {
        val core = (base + dv) * 2 * level / 100
        return if (i == 0) core + level + 10 else core + 5
    }

    /** Los seis de un build en la generación [gen] (en la Gen 1-2, con DV 15 y sin experiencia de stats). */
    fun all(mon: Mon, b: Build): List<Int> = mon.stats.mapIndexed { i, base ->
        if (mon.gen <= 2) statOld(i, base, 15, b.level)
        else stat(i, base, b.ivs[i], b.evs[i], b.level, b.nature, shedinja = mon.number == SHEDINJA)
    }

    const val SHEDINJA = 292
}

/** El tipo y la potencia de Poder Oculto (Bulbapedia, "Hidden Power"). */
object HiddenPower {
    /** El orden de sus tipos (nunca Normal). */
    val TYPES = listOf(
        "fighting", "flying", "poison", "ground", "rock", "bug", "ghost", "steel",
        "fire", "water", "grass", "electric", "psychic", "ice", "dragon", "dark",
    )

    /**
     * Desde la Gen 3, con los IV (en el orden de los stats: PS, Ataque,
     * Defensa, At. Esp., Def. Esp., Velocidad): el tipo sale del último bit de
     * cada uno y la potencia (30-70) del penúltimo, en el orden PS, Ataque,
     * Defensa, Velocidad, At. Esp., Def. Esp.
     */
    fun of(ivs: List<Int>): Pair<String, Int> {
        val order = listOf(ivs[0], ivs[1], ivs[2], ivs[5], ivs[3], ivs[4])
        var t = 0
        var p = 0
        order.forEachIndexed { k, iv ->
            t += (iv and 1) shl k
            p += ((iv shr 1) and 1) shl k
        }
        return TYPES[t * 15 / 63] to p * 40 / 63 + 30
    }

    /**
     * Gen 2, con los DV (Ataque, Defensa, Velocidad, Especial): el tipo, de los
     * dos últimos bits del Ataque y la Defensa; la potencia (31-70), del bit
     * alto de los cuatro y los dos últimos del Especial.
     */
    fun ofDv(atk: Int, def: Int, spe: Int, spc: Int): Pair<String, Int> {
        val type = TYPES[4 * (atk % 4) + def % 4]
        val high = { dv: Int -> if (dv >= 8) 1 else 0 }
        val x = high(spc) + 2 * high(spe) + 4 * high(def) + 8 * high(atk)
        return type to (5 * x + spc % 4) / 2 + 31
    }
}

/** Un paso del contador de EVs: lo que cambió de verdad (con los topes ya aplicados) y por qué. */
data class EvStep(val delta: List<Int>, val label: String)

/**
 * Dónde se entrena: un sitio y una forma de un juego, por su nombre (no por su
 * posición en la lista, que puede cambiar con los datos): "white|Ruta 10|walk".
 */
data class ZoneRef(val game: String, val title: String, val method: String) {
    fun encode(): String = "$game|$title|$method"

    companion object {
        fun decode(s: String?): ZoneRef? = s?.split('|')?.takeIf { it.size == 3 }?.let { ZoneRef(it[0], it[1], it[2]) }
    }
}

/**
 * Cómo se ganan y se quitan EVs en las Gen 3-5 (Bulbapedia, "Effort values" y
 * "Vitamin"): cada combate da los del Pokémon derrotado; el Brazal Firme los
 * dobla; un objeto recio (desde la Gen 4) suma 4 a su stat; el Pokérus dobla
 * todo (también lo del objeto). Como mucho, 255 por stat y 510 en total.
 */
object EvTraining {
    const val MACHO_BRACE = "macho-brace"

    /** Los objetos recios, por el stat que suben (desde la Gen 4). */
    val POWER_ITEMS = mapOf(
        "power-weight" to 0, "power-bracer" to 1, "power-belt" to 2,
        "power-lens" to 3, "power-band" to 4, "power-anklet" to 5,
    )

    /** Lo que da derrotar a uno que da [yield], con el objeto [item] y Pokérus o no. */
    fun battle(yield: List<Int>, item: String?, pokerus: Boolean, gen: Int): List<Int> {
        val power = if (gen >= 4) POWER_ITEMS[item] else null
        val brace = item == MACHO_BRACE
        return yield.mapIndexed { i, y ->
            var v = if (brace) y * 2 else y
            if (power == i) v += 4
            if (pokerus) v *= 2
            v
        }
    }

    /** Suma [gain] a [evs] con los topes (en el orden de los stats, como el juego): lo que de verdad cambia. */
    fun capped(evs: List<Int>, gain: List<Int>): List<Int> {
        var total = evs.sum()
        return gain.mapIndexed { i, g ->
            if (g <= 0) {
                maxOf(g, -evs[i])
            } else {
                val room = minOf(Build.MAX_EV - evs[i], Build.MAX_EV_TOTAL - total).coerceAtLeast(0)
                val add = minOf(g, room)
                total += add
                add
            }
        }
    }

    /** Los objetos que suben o bajan EVs a mano. */
    enum class Kind(val label: String) { VITAMIN("Vitaminas"), WING("Plumas"), BERRY("Bayas que bajan EVs") }

    /** Su nombre (PokeAPI) por stat, en el orden de los stats. */
    fun itemName(kind: Kind, stat: Int): String = when (kind) {
        Kind.VITAMIN -> listOf("Más PS", "Proteína", "Hierro", "Calcio", "Zinc", "Carburante")
        Kind.WING -> listOf("Pluma Vigor", "Pluma Músculo", "Pluma Aguante", "Pluma Intelecto", "Pluma Mente", "Pluma Ímpetu")
        Kind.BERRY -> listOf("Baya Grana", "Baya Algama", "Baya Ispero", "Baya Meluce", "Baya Uvav", "Baya Tamate")
    }[stat]

    /** Qué hace cada uno, en palabras (para la ayuda). */
    fun itemRule(kind: Kind, gen: Int): String = when (kind) {
        Kind.VITAMIN -> "+10, solo hasta 100 en ese stat."
        Kind.WING -> "+1, hasta 255 (no tienen el tope de 100)."
        Kind.BERRY -> if (gen >= 5) "−10." else "−10; si tenía más de 110, lo deja en 100."
    }

    /** Los que hay en la generación [gen] (las plumas, desde la 5; las bayas, desde Esmeralda). */
    fun kindsIn(gen: Int): List<Kind> = Kind.entries.filter { gen >= (if (it == Kind.WING) 5 else 3) }

    /** Lo que cambia usar un objeto de [kind] para el stat [stat] (vacío si no hace nada). */
    fun item(evs: List<Int>, kind: Kind, stat: Int, gen: Int): List<Int> {
        val cur = evs[stat]
        val delta = when (kind) {
            // Si ya tiene 100 o más, no hace nada; si no, sube hasta 10 sin pasar de 100.
            Kind.VITAMIN -> if (cur >= VITAMIN_CAP) 0 else minOf(10, VITAMIN_CAP - cur)
            Kind.WING -> 1
            // Gen 3-4: con más de 110, lo deja en 100; en la Gen 5, siempre 10 menos.
            Kind.BERRY -> if (gen <= 4 && cur > 110) 100 - cur else -minOf(10, cur)
        }
        return capped(evs, List(6) { if (it == stat) delta else 0 })
    }

    const val VITAMIN_CAP = 100

    /** Los EVs de [b] con [delta] aplicado y apuntado (con [label]) para poder deshacerlo. */
    fun apply(b: Build, delta: List<Int>, label: String): Build {
        if (delta.all { it == 0 }) return b
        val evs = b.evs.mapIndexed { i, v -> v + delta[i] }
        return b.copy(evs = evs, evLog = (b.evLog + EvStep(delta, label)).takeLast(LOG_SIZE))
    }

    /** Deshace el último paso. */
    fun undo(b: Build): Build {
        val last = b.evLog.lastOrNull() ?: return b
        val evs = b.evs.mapIndexed { i, v -> (v - last.delta[i]).coerceIn(0, Build.MAX_EV) }
        return b.copy(evs = evs, evLog = b.evLog.dropLast(1))
    }

    const val LOG_SIZE = 40

    // ---- El objetivo (0.16.1): los EVs a los que va uno de los tuyos.

    /** Un objetivo que se puede tener: cada stat de 0 a 255, 510 como mucho en total, y algo puesto. */
    fun goalValid(goal: List<Int>): Boolean =
        goal.size == 6 && goal.all { it in 0..Build.MAX_EV } && goal.sum() in 1..Build.MAX_EV_TOTAL

    /** Lo que le falta a cada stat para su objetivo. */
    fun missing(evs: List<Int>, goal: List<Int>): List<Int> = evs.indices.map { maxOf(0, goal[it] - evs[it]) }

    /** Lo que le sobra a cada stat sobre su objetivo (en uno que no quieres, todo). */
    fun extra(evs: List<Int>, goal: List<Int>): List<Int> = evs.indices.map { maxOf(0, evs[it] - goal[it]) }

    fun done(evs: List<Int>, goal: List<Int>): Boolean = evs == goal

    /** Si un combate (o un objeto) le va bien según el objetivo. */
    enum class Fit {
        /** Todo lo que suma va a stats que lo quieren, sin pasarse. */
        GOOD,
        /** Suma a uno que ya está o se pasa de su objetivo. */
        OVER,
        /** Suma a un stat que no quieres (objetivo 0). */
        UNWANTED,
        /** No suma nada (ya está todo al tope). */
        NOTHING,

        /** Una baya que le quitaría EVs que quiere (no le sobran en ese stat). */
        LOSES,
    }

    /** Cómo le va sumar [gain] a [evs] (con los topes) según [goal]. */
    fun fit(evs: List<Int>, gain: List<Int>, goal: List<Int>): Fit {
        val real = capped(evs, gain)
        val up = real.indices.filter { real[it] > 0 }
        return when {
            up.isEmpty() -> Fit.NOTHING
            up.any { goal[it] == 0 } -> Fit.UNWANTED
            up.any { evs[it] + real[it] > goal[it] } -> Fit.OVER
            else -> Fit.GOOD
        }
    }

    /**
     * Cómo le va un objeto (vitamina, pluma o baya; [delta], de [item]): sin
     * efecto, NOTHING; sin objetivo, null; una baya, GOOD si solo quita de lo que
     * sobra y LOSES si quita de lo que quiere; lo demás, como un combate.
     */
    fun itemFit(evs: List<Int>, delta: List<Int>, goal: List<Int>?): Fit? {
        if (delta.all { it == 0 }) return Fit.NOTHING
        if (goal == null) return null
        val down = delta.indices.filter { delta[it] < 0 }
        if (down.isNotEmpty()) return if (down.all { evs[it] > goal[it] }) Fit.GOOD else Fit.LOSES
        return fit(evs, delta, goal)
    }

    /** Para ordenar los botones: primero los que le van bien, al final los que no suman. */
    fun fitRank(f: Fit?): Int = when (f) {
        Fit.GOOD -> 0
        null -> 1
        Fit.OVER -> 2
        Fit.LOSES, Fit.UNWANTED -> 3
        Fit.NOTHING -> 4
    }

    /** Los stats que acaban de llegar a su objetivo al pasar de [before] a [after]. */
    fun reached(before: List<Int>, after: List<Int>, goal: List<Int>): List<Int> =
        goal.indices.filter { goal[it] > 0 && before[it] < goal[it] && after[it] >= goal[it] }

    /**
     * Los builds que pueden ser su objetivo ("el build al que va"): los que no
     * son tuyos, de su familia (un Scraggy va a un build de Scrafty) y con EVs
     * puestos; los de la misma especie, primero.
     */
    fun goalSources(b: Build, builds: List<Build>, mons: List<Mon>): List<Build> {
        val byId = mons.associateBy { it.id }
        val byNumber = mons.filter { !it.isForm }.associateBy { it.number }
        fun root(m: Mon): Int {
            var n = m.number
            var guard = 0
            while (guard++ < 5) n = byNumber[n]?.pre ?: break
            return n
        }
        val me = byId[b.mon] ?: return emptyList()
        val family = root(me)
        return builds
            .filter { o -> !o.mine && o.id != b.id && o.evTotal > 0 && o.evTotal <= Build.MAX_EV_TOTAL }
            .filter { o -> byId[o.mon]?.let(::root) == family }
            .sortedBy { o -> if (byId[o.mon]?.number == me.number) 0 else 1 }
    }
}
