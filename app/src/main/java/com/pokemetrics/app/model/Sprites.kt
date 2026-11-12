package com.pokemetrics.app.model

/**
 * Las imágenes de los Pokémon: no van dentro de la app, se cargan del
 * repositorio público de sprites de PokeAPI (github.com/PokeAPI/sprites) la
 * primera vez que se ven y se quedan guardadas en el móvil.
 *
 * Cada función da una lista de direcciones por orden de preferencia: si una no
 * existe (p. ej. el icono de la Gen 3 de una forma de la 5), se prueba la
 * siguiente. Los nombres de fichero son el id de PokeAPI, que es el nuestro
 * (las formas, 10001 en adelante).
 */
object Sprites {
    const val BASE = "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon"
    private const val V = "$BASE/versions"

    /** Icono de menú (32 × 32 px): para la lista y las fichas pequeñas. */
    fun icon(id: Int, gen: Int): List<String> = buildList {
        when (gen) {
            3 -> add("$V/generation-iii/icons/$id.png")
            4 -> add("$V/generation-iv/icons/$id.png")
        }
        add("$V/generation-v/icons/$id.png")
        add("$V/generation-vii/icons/$id.png")
        add("$BASE/$id.png")
    }

    /** De qué juego es el sprite de cada generación. */
    fun gameName(gen: Int): String = when (gen) {
        1 -> "Amarillo"
        2 -> "Cristal"
        3 -> "Rubí y Zafiro"
        4 -> "Diamante y Perla"
        else -> "Negro y Blanco"
    }

    /** Hay animados (los de Negro y Blanco) en la Gen 5. */
    fun hasAnimated(gen: Int) = gen >= 5

    /** Hay variocolor desde la Gen 2. */
    fun hasShiny(gen: Int) = gen >= 2

    /**
     * El sprite de combate de la generación (de 56 a 96 px), tal como se veía
     * en sus juegos. [animated]: el animado de Negro y Blanco (solo Gen 5).
     */
    fun game(id: Int, gen: Int, shiny: Boolean = false, animated: Boolean = false): List<String> {
        val s = if (shiny && hasShiny(gen)) "shiny/" else ""
        return buildList {
            when (gen) {
                1 -> {
                    add("$V/generation-i/yellow/transparent/$id.png")
                    add("$V/generation-i/red-blue/transparent/$id.png")
                }
                2 -> {
                    add("$V/generation-ii/crystal/transparent/$s$id.png")
                    add("$V/generation-ii/gold/transparent/$s$id.png")
                }
                3 -> {
                    add("$V/generation-iii/ruby-sapphire/$s$id.png")
                    add("$V/generation-iii/firered-leafgreen/$s$id.png")
                    add("$V/generation-iii/emerald/$s$id.png")
                }
                4 -> {
                    add("$V/generation-iv/diamond-pearl/$s$id.png")
                    add("$V/generation-iv/platinum/$s$id.png")
                    add("$V/generation-iv/heartgold-soulsilver/$s$id.png")
                }
                else -> {
                    if (animated) add("$V/generation-v/black-white/animated/$s$id.gif")
                    add("$V/generation-v/black-white/$s$id.png")
                }
            }
            add("$BASE/$s$id.png")
        }
    }

    /**
     * El icono de un tipo (círculo de su color con su símbolo): la recreación
     * de los de los juegos de ahora de partywhale/pokemon-type-icons (licencia
     * MIT), en SVG. Como los sprites, se baja al verlo y se queda en el móvil.
     */
    fun typeIcon(key: String): String =
        "https://raw.githubusercontent.com/partywhale/pokemon-type-icons/main/icons/$key.svg"

    /** El arte oficial (475 × 475 px), para verlo en grande. */
    fun artwork(id: Int, shiny: Boolean = false): List<String> {
        val s = if (shiny) "shiny/" else ""
        return listOf("$BASE/other/official-artwork/$s$id.png", "$BASE/other/home/$s$id.png", "$BASE/$s$id.png")
    }
}
