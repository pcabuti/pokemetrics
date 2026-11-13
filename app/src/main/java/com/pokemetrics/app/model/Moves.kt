package com.pokemetrics.app.model

import com.pokemetrics.app.data.MoveJson
import com.pokemetrics.app.data.MoveVariantJson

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
    private val hitsOthers: Boolean
        get() = target == null || target in setOf(
            MoveTarget.ONE, MoveTarget.ANY, MoveTarget.FOE, MoveTarget.FOES, MoveTarget.ADJACENT, MoveTarget.RANDOM,
        )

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
        if (gen >= 2 && damaging && hitsOthers && MoveTrait.PROTECT !in traits) out += "No lo para Protección"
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
}

/** La búsqueda, el orden y los filtros de la lista de movimientos. */
data class MoveQuery(
    val search: String = "",
    val sort: MoveSort = MoveSort.NAME,
    val descending: Boolean = false,
    val types: Set<String> = emptySet(),
    val categories: Set<MoveCategory> = emptySet(),
    /** Solo los que son MT o MO en el juego de referencia. */
    val onlyMachines: Boolean = false,
) {
    val filtered: Boolean get() = types.isNotEmpty() || categories.isNotEmpty() || onlyMachines

    fun matches(m: Move, version: Int?): Boolean {
        if (types.isNotEmpty() && m.type.key !in types) return false
        if (categories.isNotEmpty() && m.category !in categories) return false
        if (onlyMachines && (version == null || m.machine(version) == null)) return false
        return true
    }

    /** Filtra, busca (por el nombre, sin acentos) y ordena. */
    fun apply(moves: List<Move>, version: Int?): List<Move> {
        val needle = TextSearch.normalize(search)
        val found = moves.filter { m ->
            matches(m, version) && (needle.isEmpty() || needle.split(' ').all { it in TextSearch.normalize(m.name) })
        }
        return found.sortedWith(comparator(version))
    }

    fun comparator(version: Int?): Comparator<Move> {
        val byName = compareBy<Move> { TextSearch.normalize(it.name) }
        if (sort == MoveSort.NAME) return if (descending) byName.reversed() else byName
        val value: (Move) -> Int? = when (sort) {
            MoveSort.TYPE -> { m -> m.type.index }
            MoveSort.CATEGORY -> { m -> m.category.ordinal }
            MoveSort.POWER -> { m -> m.power }
            MoveSort.ACCURACY -> { m -> m.accuracy ?: if (m.damaging) 101 else null }
            MoveSort.PP -> { m -> m.pp }
            MoveSort.PRIORITY -> { m -> m.priority }
            MoveSort.MACHINE -> { m -> version?.let { v -> m.machine(v) }?.let { Move.machineOrder(it) } }
            MoveSort.GEN -> { m -> m.originGen }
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

    companion object {
        /** El sentido con el que se empieza al ordenar por algo: lo grande primero en los números. */
        fun startsDescending(sort: MoveSort): Boolean =
            sort in setOf(MoveSort.POWER, MoveSort.ACCURACY, MoveSort.PP, MoveSort.PRIORITY)
    }
}
