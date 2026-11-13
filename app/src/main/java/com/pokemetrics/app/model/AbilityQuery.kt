package com.pokemetrics.app.model

import com.pokemetrics.app.data.AbilityJson

/*
 * Los filtros de las habilidades (suyo, 0.8.0: "Añade filtro también como con
 * los movimientos, para las habilidades"): como los de los movimientos, en
 * secciones, todo con y sin (Pick) y en positivo. Qué hace cada una es un dato
 * curado (ABILITY_EFFECTS en tools/build_data.py), por generación.
 */

/** Los grupos de "Qué hace". */
enum class AbilityEffectGroup(val label: String) {
    WHAT("Qué hace"),
    WEATHER("Clima"),
    WHEN("Cuándo actúa"),
}

/** Lo que hace una habilidad, para filtrar. [hint]: ejemplos, para que se entienda. */
enum class AbilityEffect(val key: String, val label: String, val group: AbilityEffectGroup) {
    OFFENSE("offense", "Mejora sus ataques", AbilityEffectGroup.WHAT),
    DEFENSE("defense", "Le quita daño", AbilityEffectGroup.WHAT),
    IMMUNE("immune", "Inmune a un tipo", AbilityEffectGroup.WHAT),
    STATUS_GUARD("status_guard", "Le protege de estados alterados", AbilityEffectGroup.WHAT),
    STATUS_CAUSE("status_cause", "Causa estados alterados", AbilityEffectGroup.WHAT),
    STATUS_USE("status_use", "Saca partido de un problema de estado", AbilityEffectGroup.WHAT),
    STATS("stats", "Sube o baja stats", AbilityEffectGroup.WHAT),
    STAT_GUARD("stat_guard", "Impide que le bajen stats", AbilityEffectGroup.WHAT),
    ACCURACY("accuracy", "Precisión o evasión", AbilityEffectGroup.WHAT),
    SPEED("speed", "Velocidad y orden de los turnos", AbilityEffectGroup.WHAT),
    HEAL("heal", "Recupera PS", AbilityEffectGroup.WHAT),
    DAMAGE("damage", "Daña al rival", AbilityEffectGroup.WHAT),
    CRIT("crit", "Golpes críticos", AbilityEffectGroup.WHAT),
    BYPASS("bypass", "Se salta defensas del rival", AbilityEffectGroup.WHAT),
    BLOCK("block", "Le protege de ciertos movimientos", AbilityEffectGroup.WHAT),
    TRAP("trap", "Atrapa al rival", AbilityEffectGroup.WHAT),
    ITEMS("items", "Objetos", AbilityEffectGroup.WHAT),
    INFO("info", "Descubre algo del rival", AbilityEffectGroup.WHAT),
    FORM("form", "Cambia su forma, tipo o habilidad", AbilityEffectGroup.WHAT),
    DRAWBACK("drawback", "Le perjudica", AbilityEffectGroup.WHAT),
    WEATHER_SET("weather_set", "Pone un clima", AbilityEffectGroup.WEATHER),
    WEATHER_USE("weather_use", "Depende del clima", AbilityEffectGroup.WEATHER),
    WEATHER_BLOCK("weather_block", "Anula el clima o su daño", AbilityEffectGroup.WEATHER),
    ON_ENTRY("on_entry", "Al entrar en combate", AbilityEffectGroup.WHEN),
    ON_CONTACT("on_contact", "Con el contacto", AbilityEffectGroup.WHEN),
    ON_HIT("on_hit", "Al recibir un ataque", AbilityEffectGroup.WHEN),
    END_TURN("end_turn", "Al final de cada turno", AbilityEffectGroup.WHEN),
    ON_SWITCH("on_switch", "Al salir del combate", AbilityEffectGroup.WHEN),
    LOW_HP("low_hp", "Con pocos PS", AbilityEffectGroup.WHEN),
    DOUBLES("doubles", "En combates dobles y triples", AbilityEffectGroup.WHEN);

    /** Los triples llegan en la Gen 5. */
    fun labelIn(gen: Int): String = if (this == DOUBLES && gen < 5) "En combates dobles" else label

    companion object {
        fun of(key: String): AbilityEffect? = entries.firstOrNull { it.key == key }
    }
}

/** Cómo la tiene un Pokémon (las ocultas, desde la Gen 5). */
enum class AbilitySlot(val label: String, val short: String) {
    NORMAL("Como habilidad normal", "como normal"),
    HIDDEN("Como habilidad oculta", "como oculta"),
}

/** Una habilidad en un contexto: quién la tiene y, con juego, cuándo se consigue alguno. */
class AbilityInfo(
    val ability: AbilityJson,
    /** Los Pokémon (y formas) que la tienen, con si es su habilidad oculta. */
    val holders: List<Pair<Mon, Boolean>>,
    /** Cuántas especies la tienen (las formas cuentan si su especie no la tiene). */
    val count: Int,
    /** Los tipos de los que la tienen. */
    val types: Set<String>,
    val slots: Set<AbilitySlot>,
    /** De cuántas familias evolutivas son los que la tienen. */
    val families: Int,
    /** Con juego: lo antes que se consigue un Pokémon que la tenga como habilidad normal (null sin juego). */
    val access: Access?,
    /** Lo que hace en esta generación. */
    val effects: Set<AbilityEffect>,
)

object AbilityIndex {
    /**
     * Las habilidades de la generación [gen], con quién las tiene entre [mons].
     * Con juego, cuándo se tienen: lo antes que se consigue alguien que la tenga
     * como habilidad normal; las ocultas no cuentan (en Blanco solo llegaban
     * del Dream World, ya cerrado, o de eventos; las de Modo Daruma, de las
     * estatuas, van en su forma).
     */
    fun build(dex: Dex, gen: Int, mons: List<Mon>, hasGame: Boolean): Map<Int, AbilityInfo> {
        val species = mons.filter { !it.isForm }.associateBy { it.number }
        fun root(n: Int): Int {
            var cur = n
            var guard = 0
            while (guard++ < 10) cur = species[cur]?.pre ?: return cur
            return cur
        }
        val byAbility = HashMap<Int, MutableList<Pair<Mon, Boolean>>>()
        for (m in mons) for (a in m.abilities) byAbility.getOrPut(a.id) { ArrayList() } += m to a.hidden
        return dex.abilitiesIn(gen).associate { a ->
            val holders = byAbility[a.id].orEmpty()
            val counted = holders.filter { (m, _) ->
                !m.isForm || species[m.number]?.abilities?.none { it.id == a.id } != false
            }
            val access = if (!hasGame) {
                null
            } else {
                holders.filter { !it.second }.mapNotNull { (m, _) -> m.availability?.let { Access(it.phase, it.order) } }
                    .minOrNull() ?: Access.NONE
            }
            a.id to AbilityInfo(
                ability = a,
                holders = holders,
                count = counted.map { it.first.number to it.first.form }.distinct().size,
                types = holders.flatMap { (m, _) -> m.types.map { it.key } }.toSet(),
                slots = holders.map { if (it.second) AbilitySlot.HIDDEN else AbilitySlot.NORMAL }.toSet(),
                families = holders.map { root(it.first.number) }.distinct().size,
                access = access,
                effects = a.effects.filter { it.value <= gen }.keys.mapNotNull(AbilityEffect::of).toSet(),
            )
        }
    }
}

/** La búsqueda y los filtros de la lista de habilidades. */
data class AbilityQuery(
    // En el juego (con juego)
    val progress: Int? = null,
    val phases: Pick<Phase> = Pick(),
    // Quién la tiene
    val slots: Pick<AbilitySlot> = Pick(),
    val types: Pick<String> = Pick(),
    val count: Bounds? = null,
    val oneFamily: Boolean? = null,
    // Qué hace
    val effects: Pick<AbilityEffect> = Pick(),
    // Generación
    val gens: Pick<Int> = Pick(),
) {
    fun matches(info: AbilityInfo): Boolean {
        info.access?.let { a ->
            if (!phases.admits(a.phase)) return false
            progress?.let { if (!a.reachable(it)) return false }
        }
        if (!slots.admitsAny(info.slots)) return false
        if (!types.admitsAny(info.types)) return false
        count?.let { if (info.count < it.min || info.count > it.max) return false }
        oneFamily?.let { if ((info.families == 1) != it) return false }
        if (!effects.admitsAny(info.effects)) return false
        if (!gens.admits(info.ability.g)) return false
        return true
    }

    fun apply(abilities: List<AbilityJson>, index: Map<Int, AbilityInfo>): List<AbilityJson> =
        if (this == AbilityQuery()) abilities else abilities.filter { a -> index[a.id]?.let(::matches) ?: false }

    fun cleared(): AbilityQuery = AbilityQuery()
}

/** Las secciones de los filtros de las habilidades. */
enum class AbilityFilterGroup(val label: String) {
    GAME("En el juego"),
    HOLDERS("Quién la tiene"),
    EFFECTS("Qué hace"),
    ORIGIN("Generación");

    fun availableIn(gen: Int, hasGame: Boolean): Boolean = when (this) {
        GAME -> hasGame
        ORIGIN -> gen > 3
        else -> true
    }

    fun clear(q: AbilityQuery): AbilityQuery = when (this) {
        GAME -> q.copy(progress = null, phases = Pick())
        HOLDERS -> q.copy(slots = Pick(), types = Pick(), count = null, oneFamily = null)
        EFFECTS -> q.copy(effects = Pick())
        ORIGIN -> q.copy(gens = Pick())
    }
}

class AbilityFilterChip(val label: String, val group: AbilityFilterGroup, val remove: (AbilityQuery) -> AbilityQuery)

/** Los filtros puestos, como fichas que se quitan, en el orden de las secciones. */
fun AbilityQuery.activeFilters(dex: Dex, gen: Int, hasGame: Boolean): List<AbilityFilterChip> {
    val out = ArrayList<AbilityFilterChip>()
    fun add(group: AbilityFilterGroup, label: String, remove: (AbilityQuery) -> AbilityQuery) {
        out += AbilityFilterChip(label, group, remove)
    }
    fun <E : Enum<E>> byOrdinal() = compareBy<E> { it.ordinal }
    fun typeName(k: String) = dex.types.firstOrNull { it.key == k }?.name ?: k
    val typeOrder = compareBy<String> { k -> dex.types.indexOfFirst { it.key == k } }

    if (hasGame) {
        progress?.let { add(AbilityFilterGroup.GAME, "Con ${Progress.label(it).lowercase()}") { q -> q.copy(progress = null) } }
        phaseChips(phases, { q: AbilityQuery, f -> q.copy(phases = f(q.phases)) }) { text, remove -> add(AbilityFilterGroup.GAME, text, remove) }
    }
    if (gen >= 5) {
        pickChips(
            slots, { it.label }, "", "Nunca ", "o", "ni", byOrdinal(), { q: AbilityQuery, f -> q.copy(slots = f(q.slots)) },
            noLabel = { it.short },
        ) { text, remove -> add(AbilityFilterGroup.HOLDERS, text, remove) }
    }
    pickChips(types, ::typeName, "La tiene uno de tipo ", "Ninguno de tipo ", "o", "ni", typeOrder, { q: AbilityQuery, f -> q.copy(types = f(q.types)) }) { text, remove ->
        add(AbilityFilterGroup.HOLDERS, text, remove)
    }
    count?.let { b ->
        add(AbilityFilterGroup.HOLDERS, if (b.min == b.max) "La tienen ${b.min}" else "La tienen ${b.min}–${b.max}") { q -> q.copy(count = null) }
    }
    oneFamily?.let { add(AbilityFilterGroup.HOLDERS, if (it) "De una sola familia" else "De varias familias") { q -> q.copy(oneFamily = null) } }
    pickChips(
        effects, { it.labelIn(gen).lowercase() }, "", "No: ", "o", "ni", byOrdinal(), { q: AbilityQuery, f -> q.copy(effects = f(q.effects)) },
    ) { text, remove -> add(AbilityFilterGroup.EFFECTS, text, remove) }
    pickChips(gens, { it.toString() }, "Gen ", "Sin la Gen ", "o", "ni", naturalOrder(), { q: AbilityQuery, f -> q.copy(gens = f(q.gens)) }) { text, remove ->
        add(AbilityFilterGroup.ORIGIN, text, remove)
    }
    return out.sortedBy { it.group.ordinal }
}
