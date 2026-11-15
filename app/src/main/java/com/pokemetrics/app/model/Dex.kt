package com.pokemetrics.app.model

import com.pokemetrics.app.data.AbilityJson
import com.pokemetrics.app.data.DexJson
import com.pokemetrics.app.data.GameJson
import com.pokemetrics.app.data.ItemJson
import com.pokemetrics.app.data.MoveJson
import com.pokemetrics.app.data.PokemonJson
import com.pokemetrics.app.data.VersionJson

/** Todos los datos de la app, ya leídos. Inmutable: se lee una vez al arrancar. */
class Dex(val json: DexJson) {

    val types: List<PokeType> = json.types.mapIndexed { i, t -> PokeType(i, t.k, t.n) }
    private val typeByKey: Map<String, PokeType> = types.associateBy { it.key }

    val entries: List<PokemonJson> = json.pokemon
    val byId: Map<Int, PokemonJson> = entries.associateBy { it.id }

    /** La entrada de cada especie (su forma por defecto), por número nacional. */
    val species: Map<Int, PokemonJson> = entries.filter { it.base == null }.associateBy { it.sp }

    val games: Map<String, GameJson> get() = json.games

    /** Los sitios de un juego con lo que sale en cada uno (0.16.0), en el orden de la aventura. */
    fun zones(game: String?): List<com.pokemetrics.app.data.ZoneJson> = game?.let { json.zones[it] }.orEmpty()

    fun type(key: String): PokeType = typeByKey.getValue(key)

    /** Como [type], pero "???" (el tipo de Maldición en las Gen 2-4) también vale. */
    fun typeOrUnknown(key: String): PokeType = typeByKey[key] ?: UNKNOWN_TYPE

    /** Los tipos que existen en una generación (la 1 no tiene Siniestro ni Acero). */
    fun typesIn(gen: Int): List<PokeType> =
        if (gen == 1) types.filter { it.key != "dark" && it.key != "steel" } else types

    /** Multiplicador ×100 del tipo atacante [a] contra el defensor [d]. */
    fun effectiveness(gen: Int, a: PokeType, d: PokeType): Int =
        json.chart[if (gen == 1) "1" else "2"]!![a.index][d.index]

    fun abilityName(id: Int): String = json.abilities[id.toString()]?.n ?: "?"
    fun abilityGen(id: Int): Int = json.abilities[id.toString()]?.g ?: 3
    fun ability(id: Int): AbilityJson? = json.abilities[id.toString()]

    /** Las habilidades que existen en una generación (ninguna antes de la 3), por nombre. */
    fun abilitiesIn(gen: Int): List<AbilityJson> =
        json.abilities.values.filter { it.g <= gen }.sortedBy { TextSearch.normalize(it.n) }

    // ---- Movimientos

    val moves: List<MoveJson> get() = json.moves
    private val moveById: Map<Int, MoveJson> = json.moves.associateBy { it.id }
    fun moveJson(id: Int): MoveJson? = moveById[id]
    fun moveName(id: Int): String = moveById[id]?.n ?: "?"

    private val movesCache = HashMap<Int, List<Move>>()

    /** Los movimientos que existen en una generación, tal como son en ella (por número). */
    fun movesIn(gen: Int): List<Move> = synchronized(movesCache) {
        movesCache.getOrPut(gen) { json.moves.filter { it.g <= gen }.map { resolveMove(it, gen) } }
    }

    /** Un concepto ("par", "ground"...) en la generación [gen]: su nombre y lo que es; null si no existe aún. */
    fun mechanic(key: String, gen: Int): Pair<String, String>? =
        json.mechanics[key]?.let { m -> m.t.firstOrNull { gen in it }?.let { m.n to it.text } }

    fun move(id: Int, gen: Int): Move? = moveById[id]?.takeIf { it.g <= gen }?.let { resolveMove(it, gen) }

    private fun resolveMove(m: MoveJson, gen: Int): Move {
        val v = m.variants.first { gen in it }
        return Move(m, gen, v, typeOrUnknown(v.t))
    }

    // ---- Juegos (para lo que se aprende y las MT)

    val versions: List<VersionJson> get() = json.versions
    fun version(id: Int): VersionJson? = json.versions.firstOrNull { it.id == id }
    fun versionsIn(gen: Int): List<VersionJson> = json.versions.filter { it.gen == gen }

    /**
     * El juego de referencia de un contexto: el suyo si lo hay; si no, el último
     * de la generación (Amarillo, Cristal, Rojo Fuego y Verde Hoja, HeartGold y
     * SoulSilver, Negro 2 y Blanco 2).
     */
    fun defaultVersion(ctx: GameContext): Int? {
        ctx.game?.let { g -> games[g]?.vg?.takeIf { it > 0 }?.let { return it } }
        return versionsIn(ctx.effectiveGen(this)).lastOrNull()?.id
    }

    /** Los juegos entre los que se puede elegir en un contexto: con juego, solo el suyo. */
    fun versionChoices(ctx: GameContext): List<VersionJson> {
        val own = ctx.game?.let { g -> games[g]?.vg }?.takeIf { it > 0 }
        return if (own != null) listOfNotNull(version(own)) else versionsIn(ctx.effectiveGen(this))
    }
    // ---- Objetos (para el build)

    private val itemByKey: Map<String, ItemJson> = json.items.associateBy { it.k }
    fun item(key: String): ItemJson? = itemByKey[key]

    /** Los objetos que existen en una generación (ninguno en la 1), por nombre. */
    fun itemsIn(gen: Int): List<ItemJson> = json.items.filter { gen in it.gens }

    fun eggGroupName(key: String): String = json.eggGroups[key] ?: key
    fun growthName(key: String): String = json.growth[key] ?: key
    fun colorName(key: String): String = json.colors[key] ?: key

    companion object {
        fun parse(text: String): Dex = Dex(DexJson.parse(text))
    }
}

data class PokeType(val index: Int, val key: String, val name: String)

/** El tipo "???" (Maldición, de la Gen 2 a la 4): no está en la tabla de tipos. */
val UNKNOWN_TYPE = PokeType(-1, "unknown", "???")

/** Las generaciones que cubre la app (los juegos que tiene el usuario llegan a la 5). */
const val MAX_GEN = 5
