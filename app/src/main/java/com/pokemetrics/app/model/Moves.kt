package com.pokemetrics.app.model

import com.pokemetrics.app.data.MoveJson
import com.pokemetrics.app.data.MoveVariantJson
import com.pokemetrics.app.data.NoteJson

/** Físico, especial o de estado (hasta la Gen 3, los que hacen daño, según su tipo). */
enum class MoveCategory(val key: String, val label: String, val short: String) {
    PHYSICAL("ph", "Físico", "Fís."),
    SPECIAL("sp", "Especial", "Esp."),
    STATUS("st", "Estado", "Est."),
    /** Poder Oculto (Gen 2-3) y Meteorobola (Gen 3): físico o especial según el tipo que tome. */
    BY_TYPE("var", "Según el tipo", "Var.");

    companion object {
        fun of(key: String): MoveCategory = entries.firstOrNull { it.key == key } ?: STATUS
    }
}

/** A quién afecta (desde la Gen 3, con los combates dobles; en la 5 también triples). */
enum class MoveTarget(val key: String, val label: String) {
    ONE("one", "Un Pokémon adyacente"),
    ANY("any", "Cualquier Pokémon, también uno lejano en los triples"),
    FOE("foe", "Un rival adyacente"),
    ALLY("ally", "Un aliado adyacente"),
    ALLY_OR_SELF("allyOrSelf", "El usuario o un aliado"),
    FOES("foes", "Todos los rivales adyacentes"),
    ADJACENT("adjacent", "Todos los adyacentes, aliados incluidos"),
    SELF("self", "El usuario"),
    ALLY_SIDE("allySide", "Su lado del campo"),
    FOE_SIDE("foeSide", "El lado del rival"),
    FIELD("field", "Todo el campo"),
    ALLIES("allies", "El usuario y sus aliados"),
    TEAM("team", "Todo su equipo"),
    RANDOM("random", "Un rival al azar"),
    SCRIPTED("scripted", "El último que le ha atacado");

    fun labelIn(gen: Int): String = if (this == ANY && gen < 5) ONE.label else label

    companion object {
        fun of(key: String?): MoveTarget? = entries.firstOrNull { it.key == key }
    }
}

/** Características sueltas de un movimiento, tal como se enseñan en su ficha. */
enum class MoveTrait(val key: String, val label: String) {
    CONTACT("contact", "Hace contacto"),
    SOUND("sound", "Es de sonido"),
    PUNCH("punch", "Es un puñetazo"),
    CRIT("crit", "Golpe crítico más probable"),
    ALWAYS_CRIT("alwaysCrit", "Siempre es golpe crítico"),
    OHKO("ohko", "Fulminante: debilita de un golpe"),
    CHARGE("charge", "Ataca en el segundo turno"),
    RECHARGE("recharge", "El usuario descansa el turno siguiente"),
    FAINT("faint", "El usuario se debilita"),
    DEFROST("defrost", "Descongela al usuario"),
    REFLECTABLE("reflectable", "Lo devuelve Capa Mágica"),
    SNATCH("snatch", "Lo roba Robo"),
    PROTECT("protect", "Lo para Protección");

    companion object {
        fun of(key: String): MoveTrait? = entries.firstOrNull { it.key == key }
    }
}

/** Un movimiento tal como es en una generación. */
class Move(
    val json: MoveJson,
    val gen: Int,
    private val v: MoveVariantJson,
    val type: PokeType,
) {
    val id: Int get() = json.id
    val key: String get() = json.k
    val name: String get() = json.n
    val originGen: Int get() = json.g
    /** La descripción de los juegos (la de la Gen 5). */
    val description: String get() = json.d

    /** Cómo funciona en esta generación, con todo detalle. */
    val how: String? get() = json.how.firstOrNull { gen in it }?.text

    /** Cómo funciona en las demás generaciones en que existe, si es distinto (por tramos). */
    val howElsewhere: List<NoteJson> get() = json.how.filter { gen !in it }

    /** Los conceptos que se explican en su ficha ("par", "tox", "ground"...), en orden. */
    val mechanicKeys: List<String> get() = v.nb

    val category: MoveCategory = MoveCategory.of(v.c)
    /** null: sin potencia fija (daño fijo, variable o de estado). */
    val power: Int? get() = v.p
    /** null: no falla nunca (o no tiene sentido). */
    val accuracy: Int? get() = v.a
    val pp: Int? get() = v.pp
    /** Con tres Más PP: los PP base y tres quintos más. */
    val maxPp: Int? get() = v.pp?.let { it + it / 5 * 3 }
    val priority: Int get() = v.pr
    /** Probabilidad (%) del efecto secundario, si no es seguro. */
    val chance: Int? get() = v.ch
    /** La probabilidad es la más alta posible (Cháchara: depende de lo grabado). */
    val chanceUpTo: Boolean get() = v.chx
    val target: MoveTarget? = MoveTarget.of(v.tg)
    val traits: Set<MoveTrait> = v.fx.mapNotNull(MoveTrait::of).toSet()
    /** Golpes por turno: mínimo y máximo (null: uno). */
    val hits: IntRange? = v.h?.let { it[0]..it[1] }
    /** Lo que recupera del daño que hace (numerador, denominador). */
    val drain: Pair<Int, Int>? = v.dr?.let { it[0] to it[1] }
    /** El daño que se hace a sí mismo del que causa. */
    val recoil: Pair<Int, Int>? = v.rc?.let { it[0] to it[1] }
    /** Daño fijo: "level" (el nivel del usuario) o los PS que quita. */
    val fixedDamage: String? get() = v.dmg

    val damaging: Boolean get() = category != MoveCategory.STATUS

    /** Va contra otro Pokémon (lo que Protección puede parar). */
    val hitsOthers: Boolean
        get() = target == null || target in setOf(
            MoveTarget.ONE, MoveTarget.ANY, MoveTarget.FOE, MoveTarget.FOES, MoveTarget.ADJACENT, MoveTarget.RANDOM,
        )

    /** Hace daño a otro y Protección no lo para (Amago, Golpe Umbrío...). */
    val bypassesProtect: Boolean get() = gen >= 2 && damaging && hitsOthers && MoveTrait.PROTECT !in traits

    /** Sus efectos ("par", "conf", "up:atk"...), como vienen en los datos. */
    val effectKeys: Set<String> = v.ef.toSet()
    val effects: Set<MoveEffect> = v.ef.mapNotNull(MoveEffect::of).toSet()

    /** Los cambios de stats que hace: hacia dónde, de quién y cuál ("any": uno al azar, Acupresión). */
    val statChanges: List<Pair<StatDir, String>> = v.ef.mapNotNull { k ->
        val c = k.indexOf(':')
        if (c < 0) return@mapNotNull null
        val dir = StatDir.entries.firstOrNull { it.prefix == k.substring(0, c) } ?: return@mapNotNull null
        dir to k.substring(c + 1)
    }

    /** Por qué puede cambiar su potencia. */
    val powerCases: Set<PowerCase> = v.vp.mapNotNull(PowerCase::of).toSet()
    /** Su daño no sale de la potencia (Sísmico, Superdiente, Contraataque...). */
    val fixedKind: FixedDamage? = FixedDamage.of(v.fd)
    /** Su tipo cambia (Poder Oculto, Meteorobola, Don Natural, Sentencia, Tecno Shock). */
    val variableType: Boolean get() = v.vt
    val ignoresImmunity: Boolean get() = v.ii
    /** Daño sin tipo (×1 contra todo). */
    val typeless: Boolean get() = v.nt
    /** Tiene efecto secundario (Gen 5): lo que potencia Potencia Bruta. */
    val secondary: Boolean get() = v.sf

    /**
     * La probabilidad de su efecto: la de los datos si no es seguro; 100 si lo
     * es (en los que hacen daño y tienen efecto); null si no tiene.
     */
    val effectChance: Int?
        get() = chance ?: if (damaging && v.ef.isNotEmpty()) 100 else null

    /**
     * Solo el golpe (0.18.5, suyo: "ataques simples, es decir, ataques sin
     * efectos secundarios"): hace daño y nada más. Ni efecto (estados,
     * retroceder, cambios de stats, clima, trampas, cambiar...), ni absorbe ni
     * retrocede, ni carga, descansa o se debilita, ni lo que Showdown hace aparte
     * ([SIDE_EFFECTS]: robar o quitar objetos, romper pantallas, bloquearse
     * varios turnos, fallar si...). La prioridad, los críticos, varios golpes,
     * no fallar o la potencia que cambia sí valen.
     */
    val onlyDamage: Boolean
        get() = damaging && v.ef.isEmpty() && recoil == null && drain == null &&
            traits.none { it in NOT_ONLY_DAMAGE } && key !in SIDE_EFFECTS

    /**
     * Potencia fija (0.18.5, suyo: "y/o de potencia fija"): la misma siempre.
     * Ni según nada ([powerCases]; contra quien está bajo tierra o bajo el agua,
     * el doble, sí vale: Terremoto y Surf son de potencia fija), ni de 2 a 5
     * golpes, ni daño fijo ni fulminantes.
     */
    val fixedPower: Boolean
        get() = damaging && power != null && fixedKind == null && MoveTrait.OHKO !in traits &&
            powerCases.all { it == PowerCase.POSITION } && (hits == null || hits.first == hits.last)

    /** Nunca falla contra otro (Rapidez, Golpe Aéreo, Esfera Aural...). */
    val neverMisses: Boolean get() = accuracy == null && hitsOthers && (damaging || target != null)

    /** Su MT o MO en el juego [version] (null si no la hay). */
    fun machine(version: Int): String? = json.mt[version]

    /**
     * Lo que se dice de él aparte de los números, en frases cortas: golpes,
     * absorción, retroceso, daño fijo y sus características.
     */
    fun features(): List<String> {
        val out = ArrayList<String>()
        hits?.let { out += if (it.first == it.last) "Golpea ${it.first} veces" else "Golpea de ${it.first} a ${it.last} veces" }
        drain?.let { out += "Recupera ${fraction(it)} del daño que hace" }
        recoil?.let { out += "El usuario sufre ${fraction(it)} del daño que hace" }
        fixedDamage?.let { out += if (it == "level") "Quita tantos PS como el nivel del usuario" else "Quita siempre $it PS" }
        for (t in MoveTrait.entries) {
            if (t == MoveTrait.PROTECT) continue
            if (t in traits) out += t.label
        }
        // Protección para casi todo lo que va contra otro: se dice solo lo raro.
        if (bypassesProtect) out += "Atraviesa Protección"
        return out
    }

    companion object {
        fun fraction(f: Pair<Int, Int>): String = when (f) {
            1 to 2 -> "la mitad"
            1 to 3 -> "un tercio"
            1 to 4 -> "un cuarto"
            3 to 4 -> "tres cuartos"
            else -> "${f.first}/${f.second}"
        }

        /** El orden de una MT/MO: primero las MT y luego las MO, por número. */
        fun machineOrder(label: String?): Int {
            if (label == null) return Int.MAX_VALUE
            val n = label.drop(2).toIntOrNull() ?: 0
            return if (label.startsWith("MO")) 1000 + n else n
        }
    }
}

/** Lo que hace que un ataque no sea solo el golpe: cargar, descansar, debilitarse. */
private val NOT_ONLY_DAMAGE = setOf(MoveTrait.CHARGE, MoveTrait.RECHARGE, MoveTrait.FAINT)

/**
 * Los ataques que hacen algo más que el golpe y no se ve en sus efectos (de las
 * Gen 1-5, sacado del código de Pokémon Showdown: lo que tiene "self", "onHit",
 * "onAfterHit", "onTry", "breaksProtect", "crash"... y no sale en los datos):
 * contraataques y daño guardado, fallar si no se cumple algo, robar o quitar
 * objetos, romper pantallas o Protección, dejar con 1 PS, bloquearse varios
 * turnos, quitar trampas, curar estados, monedas, el daño de Forcejeo...
 */
private val SIDE_EFFECTS = setOf(
    "bide", "counter", "mirror-coat", "metal-burst", "endeavor", "focus-punch", "sucker-punch", "last-resort",
    "synchronoise", "future-sight", "doom-desire", "spit-up", "feint", "brick-break", "bug-bite", "pluck",
    "incinerate", "clear-smog", "covet", "thief", "knock-off", "false-swipe", "flame-burst", "high-jump-kick",
    "jump-kick", "outrage", "petal-dance", "thrash", "rage", "rapid-spin", "smack-down", "smelling-salts",
    "wake-up-slap", "uproar", "pay-day", "struggle", "secret-power", "fire-pledge", "grass-pledge", "water-pledge",
    "fling", "natural-gift", "present", "rollout", "ice-ball", "pursuit",
)
