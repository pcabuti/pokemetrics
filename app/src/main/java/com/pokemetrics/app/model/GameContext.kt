package com.pokemetrics.app.model

/**
 * De qué se está hablando: un juego concreto (Pokémon Blanco, Pokémon Perla) o
 * ningún juego, solo una generación. El juego fija la generación y activa lo
 * que depende de él (disponibilidad, Pokédex regional...).
 */
data class GameContext(
    /** Clave del juego (de [Dex.games]) o null: sin juego. */
    val game: String? = WHITE,
    /** La generación cuando no hay juego. */
    val gen: Int = MAX_GEN,
    /**
     * Lo que has elegido en cada partida, por juego: "white" → ("starter" → "snivy",
     * "fossil" → "archen"). Así, al cambiar de juego, cada uno recuerda lo suyo.
     */
    val picks: Map<String, Map<String, String>> = emptyMap(),
) {
    fun effectiveGen(dex: Dex): Int = game?.let { dex.games[it]?.gen } ?: gen

    fun label(dex: Dex): String = game?.let { dex.games[it]?.n } ?: "Generación $gen"

    /** El inicial que has elegido en el juego del contexto (null: aún no / no lo dice). */
    val starter: String? get() = pick(STARTER)

    /** El fósil que has elegido en el juego del contexto (null: aún no / no lo dice). */
    val fossil: String? get() = pick(FOSSIL)

    fun pick(kind: String): String? = game?.let { picks[it]?.get(kind) }

    /** Lo mismo, con [kind] elegido (o sin elegir, con null) en el juego del contexto. */
    fun withPick(kind: String, value: String?): GameContext {
        val g = game ?: return this
        val mine = picks[g].orEmpty().let { if (value == null) it - kind else it + (kind to value) }
        return copy(picks = if (mine.isEmpty()) picks - g else picks + (g to mine))
    }

    companion object {
        const val WHITE = "white"
        const val PEARL = "pearl"
        const val STARTER = "starter"
        const val FOSSIL = "fossil"
    }
}
