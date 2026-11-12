package com.pokemetrics.app.model

/**
 * De qué se está hablando: un juego concreto (de momento, Pokémon Blanco) o
 * ningún juego, solo una generación. El juego fija la generación y activa lo
 * que depende de él (disponibilidad, Pokédex regional...).
 */
data class GameContext(
    /** Clave del juego (de [Dex.games]) o null: sin juego. */
    val game: String? = WHITE,
    /** La generación cuando no hay juego. */
    val gen: Int = MAX_GEN,
    /** El inicial que ha elegido en este juego (null: aún no / no lo dice). */
    val starter: String? = null,
    /** El fósil que ha elegido en este juego (null: aún no / no lo dice). */
    val fossil: String? = null,
) {
    fun effectiveGen(dex: Dex): Int = game?.let { dex.games[it]?.gen } ?: gen

    fun label(dex: Dex): String = game?.let { dex.games[it]?.n } ?: "Generación $gen"

    companion object {
        const val WHITE = "white"
    }
}
