package com.pokemetrics.app.model

import com.pokemetrics.app.data.LearnMethod

/*
 * Lo que se puede pedir de un movimiento para filtrar la lista: por qué cambia
 * su potencia, qué efectos tiene, sus características, a quién va... y su
 * eficacia contra uno o dos tipos. Los datos salen de tools/build_data.py
 * (Showdown y lo curado de Bulbapedia).
 */

/** De qué depende una circunstancia que cambia la potencia: del que ataca o del que recibe, o del combate. */
enum class PowerSide(val label: String) {
    POKEMON("Según el usuario o el rival"),
    BATTLE("Según el combate"),
}

/**
 * Por qué cambia la potencia de un movimiento, agrupado. [label] va detrás de
 * "según" ("según el peso").
 */
enum class PowerCase(val key: String, val label: String, val side: PowerSide) {
    HP("hp", "los PS", PowerSide.POKEMON),
    WEIGHT("weight", "el peso", PowerSide.POKEMON),
    SPEED("speed", "la velocidad", PowerSide.POKEMON),
    BOOSTS("boosts", "los cambios de stats", PowerSide.POKEMON),
    STATUS("status", "un problema de estado", PowerSide.POKEMON),
    ITEM("item", "el objeto", PowerSide.POKEMON),
    FRIENDSHIP("friendship", "la amistad", PowerSide.POKEMON),
    IVS("ivs", "los IV", PowerSide.POKEMON),
    PP("pp", "los PP que quedan", PowerSide.POKEMON),
    WEATHER("weather", "el clima", PowerSide.BATTLE),
    POSITION("position", "dónde está el rival", PowerSide.BATTLE),
    TURN("turn", "lo que pasa en el turno", PowerSide.BATTLE),
    REPEAT("repeat", "si se repite", PowerSide.BATTLE),
    ALLY("ally", "un aliado", PowerSide.BATTLE),
    TEAM("team", "el equipo", PowerSide.BATTLE),
    RANDOM("random", "el azar", PowerSide.BATTLE);

    /** Lo que se explica debajo (cuando no basta con el nombre). */
    val hint: String?
        get() = when (this) {
            HP -> "Los del usuario o los del rival"
            WEIGHT -> "El del rival, o los dos"
            BOOSTS -> "Los suyos o los del rival"
            STATUS -> "Del usuario o del rival"
            POSITION -> "Volando, bajo tierra, buceando o tras usar Reducción"
            TURN -> "Si ha recibido un golpe, si ataca después, si el rival cambia..."
            REPEAT -> "Turno tras turno, golpe tras golpe o tras Reserva"
            ALLY -> "Si un aliado lo usa en el mismo turno (dobles)"
            else -> null
        }

    companion object {
        fun of(key: String): PowerCase? = entries.firstOrNull { it.key == key }
    }
}

/** Daño que no sale de la potencia. */
enum class FixedDamage(val key: String, val label: String) {
    FIXED("fixed", "Siempre los mismos PS"),
    LEVEL("level", "Según el nivel"),
    HP("hp", "Una parte de los PS"),
    COUNTER("counter", "Devuelve el daño recibido");

    companion object {
        fun of(key: String?): FixedDamage? = entries.firstOrNull { it.key == key }
    }
}

enum class EffectGroup(val label: String) {
    STATUS("Problemas de estado"),
    OTHER("Otros efectos"),
}

/** Un efecto de un movimiento (seguro o con probabilidad), salvo los cambios de stats ([StatChange]). */
enum class MoveEffect(val key: String, val label: String, val group: EffectGroup) {
    PARALYSIS("par", "Paraliza", EffectGroup.STATUS),
    BURN("brn", "Quema", EffectGroup.STATUS),
    POISON("psn", "Envenena", EffectGroup.STATUS),
    SLEEP("slp", "Duerme", EffectGroup.STATUS),
    FREEZE("frz", "Congela", EffectGroup.STATUS),
    CONFUSION("conf", "Confunde", EffectGroup.STATUS),
    FLINCH("flinch", "Hace retroceder", EffectGroup.STATUS),
    ATTRACT("attract", "Enamora", EffectGroup.STATUS),
    HEAL("heal", "Recupera PS", EffectGroup.OTHER),
    PROTECT("protect", "Protege", EffectGroup.OTHER),
    SWITCH("switch", "El usuario se cambia", EffectGroup.OTHER),
    FORCE("force", "Obliga al rival a cambiar", EffectGroup.OTHER),
    TRAP("trap", "No deja huir ni cambiar", EffectGroup.OTHER),
    RESTRICT("restrict", "Limita sus movimientos", EffectGroup.OTHER),
    WEATHER("weather", "Cambia el clima", EffectGroup.OTHER),
    SCREENS("screens", "Refuerza su lado del campo", EffectGroup.OTHER),
    HAZARDS("hazards", "Trampas en el lado rival", EffectGroup.OTHER),
    FIELD("field", "Cambia todo el campo", EffectGroup.OTHER);

    /** Ejemplos, para que se entienda de qué se habla. */
    val hint: String?
        get() = when (this) {
            FLINCH -> null
            RESTRICT -> "Mofa, Otra Vez, Tormento..."
            SCREENS -> "Reflejo, Pantalla de Luz, Viento Afín..."
            HAZARDS -> "Púas, Púas Tóxicas, Trampa Rocas"
            FIELD -> "Espacio Raro, Gravedad..."
            else -> null
        }

    companion object {
        fun of(key: String): MoveEffect? = entries.firstOrNull { it.key == key }
    }
}

/** Hacia dónde cambian los stats y de quién. [prefix]: como va en los datos ("up:atk"). */
enum class StatDir(val prefix: String, val label: String) {
    UP_SELF("up", "Sube los suyos"),
    DOWN_FOE("down", "Baja los del rival"),
    DOWN_SELF("sdown", "Baja los suyos"),
    UP_FOE("fup", "Sube los del rival"),
}

/** Los stats que puede cambiar un movimiento (en la Gen 1, el Especial va como "spa"). */
enum class StatKey(val key: String, val label: String, val short: String) {
    ATTACK("atk", "Ataque", "At"),
    DEFENSE("def", "Defensa", "Df"),
    SP_ATTACK("spa", "At. Esp.", "AtE"),
    SP_DEFENSE("spd", "Def. Esp.", "DfE"),
    SPEED("spe", "Velocidad", "Vel"),
    ACCURACY("accuracy", "Precisión", "Prec"),
    EVASION("evasion", "Evasión", "Eva");

    fun labelIn(gen: Int): String = if (gen == 1 && this == SP_ATTACK) "Especial" else label
    fun shortIn(gen: Int): String = if (gen == 1 && this == SP_ATTACK) "Esp" else short

    companion object {
        fun inGen(gen: Int): List<StatKey> = if (gen == 1) entries.filter { it != SP_DEFENSE } else entries
    }
}

/** Características de un movimiento para filtrar (todas las marcadas a la vez). */
enum class MoveFeature(val label: String, val sinceGen: Int = 1) {
    CONTACT("Hace contacto", 3),
    SOUND("De sonido", 3),
    PUNCH("Puñetazo", 4),
    MULTI_HIT("Golpea varias veces"),
    RECOIL("Daña al usuario (retroceso)"),
    HIGH_CRIT("Crítico más probable"),
    ALWAYS_CRIT("Siempre crítico", 5),
    OHKO("Fulminante"),
    CHARGE("Carga un turno antes"),
    RECHARGE("Descansa un turno después"),
    FAINT("Debilita al usuario"),
    BYPASS_PROTECT("No lo para Protección", 2),
    REFLECTABLE("Lo devuelve Capa Mágica", 3),
    SNATCH("Lo roba Robo", 3),
    DEFROST("Descongela al usuario", 2);

    fun matches(m: Move): Boolean = when (this) {
        CONTACT -> MoveTrait.CONTACT in m.traits
        SOUND -> MoveTrait.SOUND in m.traits
        PUNCH -> MoveTrait.PUNCH in m.traits
        MULTI_HIT -> m.hits != null
        RECOIL -> m.recoil != null || m.key in CRASH
        HIGH_CRIT -> MoveTrait.CRIT in m.traits
        ALWAYS_CRIT -> MoveTrait.ALWAYS_CRIT in m.traits
        OHKO -> MoveTrait.OHKO in m.traits
        CHARGE -> MoveTrait.CHARGE in m.traits
        RECHARGE -> MoveTrait.RECHARGE in m.traits
        FAINT -> MoveTrait.FAINT in m.traits
        BYPASS_PROTECT -> m.bypassesProtect
        REFLECTABLE -> MoveTrait.REFLECTABLE in m.traits
        SNATCH -> MoveTrait.SNATCH in m.traits
        DEFROST -> MoveTrait.DEFROST in m.traits
    }

    companion object {
        /** Los que se hacen daño si fallan (Patada Salto y Patada Salto Alta): cuentan como retroceso para Audaz. */
        val CRASH = setOf("jump-kick", "high-jump-kick")
    }
}

/** Movimientos que potencia una habilidad del usuario (Bulbapedia). */
enum class AbilityBoost(val label: String, val hint: String, val sinceGen: Int) {
    TECHNICIAN("Técnico", "Potencia 60 o menos: ×1,5", 4),
    IRON_FIST("Puño Férreo", "Puñetazos: ×1,2", 4),
    RECKLESS("Audaz", "Con retroceso o daño al fallar: ×1,2", 4),
    SKILL_LINK("Encadenado", "De 2 a 5 golpes: siempre 5", 4),
    SERENE_GRACE("Dicha", "Efecto con probabilidad: el doble", 3);

    fun matches(m: Move): Boolean = when (this) {
        TECHNICIAN -> m.damaging && m.key != "struggle" && (m.power ?: Int.MAX_VALUE) <= 60
        IRON_FIST -> MoveTrait.PUNCH in m.traits
        RECKLESS -> m.recoil != null || m.key in MoveFeature.CRASH
        SKILL_LINK -> m.hits?.let { it.first < it.last } == true
        SERENE_GRACE -> m.chance != null
    }
}

/** A quién va, a grandes rasgos (desde la Gen 3, con los combates dobles). */
enum class TargetGroup(val label: String, val targets: Set<MoveTarget>) {
    SINGLE(
        "A uno",
        setOf(
            MoveTarget.ONE, MoveTarget.ANY, MoveTarget.FOE, MoveTarget.ALLY, MoveTarget.ALLY_OR_SELF,
            MoveTarget.RANDOM, MoveTarget.SCRIPTED,
        ),
    ),
    SPREAD("A varios a la vez", setOf(MoveTarget.FOES, MoveTarget.ADJACENT)),
    OWN("A sí mismo o a su lado", setOf(MoveTarget.SELF, MoveTarget.ALLY_SIDE, MoveTarget.ALLIES, MoveTarget.TEAM)),
    FIELD("Al lado rival o a todo el campo", setOf(MoveTarget.FOE_SIDE, MoveTarget.FIELD)),
}

/** Los números de un movimiento que se pueden acotar. */
enum class MoveStat(val label: String) {
    POWER("Potencia"),
    ACCURACY("Precisión"),
    PP("PP"),
    PRIORITY("Prioridad"),
    CHANCE("Probabilidad del efecto");

    fun value(m: Move): Int? = when (this) {
        POWER -> m.power
        ACCURACY -> m.accuracy
        PP -> m.pp
        PRIORITY -> m.priority
        CHANCE -> m.effectChance
    }

    fun format(v: Int): String = when (this) {
        ACCURACY, CHANCE -> "$v %"
        PRIORITY -> if (v > 0) "+$v" else v.toString()
        else -> v.toString()
    }
}

/** Cómo se aprende, para filtrar (la Bola Luminosa de Pichu cuenta como huevo; el cambio de forma de Rotom, como nivel). */
enum class LearnWay(val label: String, val short: String, val word: String) {
    LEVEL("Subiendo de nivel", "Nivel", "nivel"),
    MACHINE("Con MT o MO", "MT/MO", "MT/MO"),
    EGG("Por huevo (cría)", "Huevo", "huevo"),
    TUTOR("Con un tutor", "Tutor", "tutor"),
}

/**
 * Cómo aprende un Pokémon concreto un movimiento, para el filtro "Lo aprende":
 * como [LearnWay] y, además, [PREVO]: lo aprende alguna de sus preevoluciones
 * y él no (hay que enseñárselo antes de evolucionar). Los movimientos huevo
 * de la especie de la que nace cuentan también para sus evoluciones.
 */
enum class MonLearnWay(val label: String) {
    LEVEL("Nivel"),
    MACHINE("MT/MO"),
    EGG("Huevo"),
    TUTOR("Tutor"),
    PREVO("Antes de evolucionar");

    companion object {
        fun of(w: LearnWay): MonLearnWay = when (w) {
            LearnWay.LEVEL -> LEVEL
            LearnWay.MACHINE -> MACHINE
            LearnWay.EGG -> EGG
            LearnWay.TUTOR -> TUTOR
        }
    }
}

/** Cómo se aprende, para filtrar. */
val LearnMethod.way: LearnWay
    get() = when (this) {
        LearnMethod.LEVEL, LearnMethod.FORM -> LearnWay.LEVEL
        LearnMethod.MACHINE -> LearnWay.MACHINE
        LearnMethod.EGG, LearnMethod.LIGHT_BALL -> LearnWay.EGG
        LearnMethod.TUTOR -> LearnWay.TUTOR
    }

/** La eficacia de los movimientos contra unos tipos. */
object Effectiveness {
    /**
     * El multiplicador (×100: 0, 25, 50, 100, 200 o 400) de [m] contra un
     * Pokémon con los tipos [against], en la generación del movimiento; null si
     * no tiene sentido: los de estado y los que cambian de tipo (Poder Oculto,
     * Meteorobola...). El daño fijo (Sísmico, Superdiente, los fulminantes) da
     * igual contra todos salvo los inmunes; el daño sin tipo y lo que ignora
     * las inmunidades (Sísmico en la Gen 1), como corresponde.
     */
    fun of(dex: Dex, m: Move, against: List<PokeType>): Int? {
        if (!m.damaging || m.variableType || m.type.index < 0 || against.isEmpty()) return null
        if (m.typeless) return 100
        var times = 100
        var immune = false
        for (d in against) {
            val e = dex.effectiveness(m.gen, m.type, d)
            if (e == 0) immune = true else times = times * e / 100
        }
        if (immune && !m.ignoresImmunity) return 0
        return if (m.fixedKind != null || MoveTrait.OHKO in m.traits) 100 else times
    }

    /** Cómo se dice un multiplicador: "×2", "×½", "×0"... */
    fun label(times: Int): String = when (times) {
        0 -> "×0"
        25 -> "×¼"
        50 -> "×½"
        100 -> "×1"
        200 -> "×2"
        400 -> "×4"
        else -> "×${times / 100.0}"
    }
}
