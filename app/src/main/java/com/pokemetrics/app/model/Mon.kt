package com.pokemetrics.app.model

import com.pokemetrics.app.data.HowJson
import com.pokemetrics.app.data.PokemonJson
import com.pokemetrics.app.data.ViaJson

/** Cuándo se consigue en el juego: antes de la Liga, después, solo intercambiando o nunca. */
enum class Phase(val label: String, val short: String) {
    PRE("Se consigue durante la aventura", "Ya"),
    POST("Solo tras acabar la historia", "Post"),
    TRADE("Solo intercambiando", "Interc."),
    NONE("No está en este juego", "No está");

    companion object {
        fun of(key: String): Phase = when (key) {
            "pre" -> PRE
            "post" -> POST
            "trade" -> TRADE
            else -> NONE
        }
    }
}

/** Cómo se evoluciona, a grandes rasgos (para filtrar). */
enum class EvoCat(val key: String, val label: String) {
    LEVEL("level", "Nivel"),
    ITEM("item", "Piedra u objeto"),
    TRADE("trade", "Intercambio"),
    FRIENDSHIP("friendship", "Amistad"),
    OTHER("other", "Otra condición");

    companion object {
        fun of(key: String): EvoCat = entries.firstOrNull { it.key == key } ?: OTHER
    }
}

data class Ability(val id: Int, val name: String, val hidden: Boolean)

data class EvoMethod(val cat: EvoCat, val text: String, val level: Int?)

data class Availability(
    val phase: Phase,
    /** El nivel más bajo al que se puede tener (sin contar la cría si hay otra vía). */
    val level: Int?,
    /** Cuándo, en el orden de la aventura (para comparar y para el progreso). */
    val order: Int?,
    val how: List<HowJson>,
    val via: List<ViaJson>,
    val note: String?,
    /** No está en este juego pero sí en su pareja (Negro, Diamante): intercambiando. */
    val fromOtherVersion: Boolean,
    /** Esa pareja ("Pokémon Negro"). */
    val pairName: String?,
    /** "starter" o "fossil" si es de los que se eligen uno entre varios. */
    val choiceKind: String?,
    /** La base de la elección (p. ej. "snivy" para toda su familia). */
    val choiceKey: String?,
    /** Se eligió otro: ya solo se consigue intercambiando. */
    val choiceLost: Boolean,
) {
    val obtainable: Boolean get() = phase == Phase.PRE || phase == Phase.POST
}

/** Un Pokémon (o forma) tal como es en el contexto elegido (juego o generación). */
class Mon(
    val entry: PokemonJson,
    /** La especie (para las formas, la entrada de la especie base). */
    val speciesEntry: PokemonJson,
    /** La generación del contexto. */
    val gen: Int,
    val types: List<PokeType>,
    /** PS, Ataque, Defensa, Ataque Especial, Defensa Especial, Velocidad (en la Gen 1, AtE = DfE = Especial). */
    val stats: List<Int>,
    val abilities: List<Ability>,
    /** EVs que da (desde la Gen 3), en el mismo orden que [stats]. */
    val evs: List<Int>?,
    /** La especie de la que evoluciona (en esta generación). */
    val pre: Int?,
    /** Las especies en las que evoluciona (en esta generación). */
    val next: List<Int>,
    val stage: Int,
    /** Cómo se llega a él evolucionando. */
    val incoming: List<EvoMethod>,
    /** Cómo evoluciona él (las categorías de sus evoluciones). */
    val outgoing: Set<EvoCat>,
    /** Cómo evoluciona él: los métodos de todas sus evoluciones (en esta generación). */
    val evolutions: List<EvoMethod>,
    /** Cuántas veces puede evolucionar todavía (por la rama más larga): 0 si ya no evoluciona. */
    val evolutionsLeft: Int,
    val weak4: List<PokeType>,
    val weak2: List<PokeType>,
    val resist2: List<PokeType>,
    val resist4: List<PokeType>,
    val immune: List<PokeType>,
    val availability: Availability?,
    /** Su número en la Pokédex regional del juego (null si no está en ella). */
    val regional: Int?,
) {
    val id: Int get() = entry.id
    val number: Int get() = entry.sp
    val name: String get() = entry.n
    val form: String? get() = entry.f
    val isForm: Boolean get() = entry.base != null
    val battleOnly: Boolean get() = entry.bo
    val genus: String get() = entry.ge
    val originGen: Int get() = entry.g

    val hp: Int get() = stats[0]
    val attack: Int get() = stats[1]
    val defense: Int get() = stats[2]
    val spAttack: Int get() = stats[3]
    val spDefense: Int get() = stats[4]
    val speed: Int get() = stats[5]
    /** Lo que pesa, en hectogramos (como en los datos: 69 = 6,9 kg). */
    val weight: Int get() = entry.w

    /** En la Gen 1 el Especial cuenta una vez. */
    val total: Int = if (gen == 1) stats[0] + stats[1] + stats[2] + stats[3] + stats[5] else stats.sum()

    val weaknessCount: Int get() = weak4.size + weak2.size
    val resistanceCount: Int get() = resist2.size + resist4.size + immune.size
    val fullyEvolved: Boolean get() = next.isEmpty()
    val hasFamily: Boolean get() = pre != null || next.isNotEmpty()
    /** Las fases de su línea evolutiva (Charmeleon: 3; con ramas, la más larga que pasa por él). */
    val lineStages: Int get() = stage + evolutionsLeft

    val legendary: Boolean get() = speciesEntry.leg
    val mythical: Boolean get() = speciesEntry.myth
    val baby: Boolean get() = speciesEntry.baby

    /** -1 sin sexo; si no, octavos de hembra (0 = solo macho, 8 = solo hembra). */
    val genderRate: Int get() = speciesEntry.gr

    val displayName: String get() = if (form != null) "$name ($form)" else name
}
