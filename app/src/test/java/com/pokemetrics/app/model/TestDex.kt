package com.pokemetrics.app.model

import com.pokemetrics.app.data.Learnsets
import java.io.File

/** El fichero de datos de la app, el mismo que va en el APK. */
object TestDex {
    val dex: Dex by lazy {
        val paths = listOfNotNull(
            System.getProperty("pokedex.json"),
            "src/main/assets/pokedex.json",
            "app/src/main/assets/pokedex.json",
        )
        Dex.parse(paths.map(::File).first { it.isFile }.readText())
    }

    /** learnsets.txt, junto al pokedex.json. */
    val learnsets: Learnsets by lazy {
        val paths = listOfNotNull(
            System.getProperty("pokedex.json")?.let { File(it).resolveSibling("learnsets.txt").path },
            "src/main/assets/learnsets.txt",
            "app/src/main/assets/learnsets.txt",
        )
        Learnsets.parse(paths.map(::File).first { it.isFile }.readText())
    }

    fun mons(ctx: GameContext): List<Mon> = Resolver.resolve(dex, ctx)

    fun white(starter: String? = null, fossil: String? = null) =
        mons(GameContext(game = GameContext.WHITE, starter = starter, fossil = fossil))

    fun gen(gen: Int) = mons(GameContext(game = null, gen = gen))

    fun List<Mon>.named(name: String, form: String? = null): Mon =
        first { it.name == name && it.form == form }
}
