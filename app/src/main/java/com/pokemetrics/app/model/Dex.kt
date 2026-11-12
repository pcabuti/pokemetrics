package com.pokemetrics.app.model

import com.pokemetrics.app.data.DexJson
import com.pokemetrics.app.data.GameJson
import com.pokemetrics.app.data.PokemonJson

/** Todos los datos de la app, ya leídos. Inmutable: se lee una vez al arrancar. */
class Dex(val json: DexJson) {

    val types: List<PokeType> = json.types.mapIndexed { i, t -> PokeType(i, t.k, t.n) }
    private val typeByKey: Map<String, PokeType> = types.associateBy { it.key }

    val entries: List<PokemonJson> = json.pokemon
    val byId: Map<Int, PokemonJson> = entries.associateBy { it.id }

    /** La entrada de cada especie (su forma por defecto), por número nacional. */
    val species: Map<Int, PokemonJson> = entries.filter { it.base == null }.associateBy { it.sp }

    val games: Map<String, GameJson> get() = json.games

    fun type(key: String): PokeType = typeByKey.getValue(key)

    /** Los tipos que existen en una generación (la 1 no tiene Siniestro ni Acero). */
    fun typesIn(gen: Int): List<PokeType> =
        if (gen == 1) types.filter { it.key != "dark" && it.key != "steel" } else types

    /** Multiplicador ×100 del tipo atacante [a] contra el defensor [d]. */
    fun effectiveness(gen: Int, a: PokeType, d: PokeType): Int =
        json.chart[if (gen == 1) "1" else "2"]!![a.index][d.index]

    fun abilityName(id: Int): String = json.abilities[id.toString()]?.n ?: "?"
    fun abilityGen(id: Int): Int = json.abilities[id.toString()]?.g ?: 3
    fun eggGroupName(key: String): String = json.eggGroups[key] ?: key
    fun growthName(key: String): String = json.growth[key] ?: key
    fun colorName(key: String): String = json.colors[key] ?: key

    companion object {
        fun parse(text: String): Dex = Dex(DexJson.parse(text))
    }
}

data class PokeType(val index: Int, val key: String, val name: String)

/** Las generaciones que cubre la app (los juegos que tiene el usuario llegan a la 5). */
const val MAX_GEN = 5
