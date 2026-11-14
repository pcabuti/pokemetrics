package com.pokemetrics.app.model

/*
 * Los tipos por dentro (0.9.0): el modo defensa de la calculadora (suyo: "Tienes
 * que añadir el modo defensa también en los tipos") y la página de cada tipo
 * (suyo: "si le doy a un tipo me tiene que llevar a una página del tipo. Sus
 * debilidades, fortalezas, etc."). La tabla de tipos es la de la generación
 * del contexto (la Gen 1 tiene la suya); lo demás, curado por generación y
 * comprobado en el código de Pokémon Showdown (data/typechart, mods/genN,
 * las condiciones y las habilidades).
 */

/** Un multiplicador ×100 en corto: ×0, ×¼, ×½, ×1, ×2, ×4 (o ×1,25, ×2,5... con habilidades). */
fun timesText(x: Int): String = when (x) {
    0 -> "×0"
    25 -> "×¼"
    50 -> "×½"
    else -> if (x % 100 == 0) "×${x / 100}" else "×" + (x / 100.0).toString().trimEnd('0').trimEnd('.').replace('.', ',')
}

/** Cómo le llega cada tipo de ataque a una combinación de uno o dos tipos. Sin habilidades. */
class Defense(private val dex: Dex, val gen: Int, val defenders: List<PokeType>) {
    /** Los tipos de ataque que existen en la generación. */
    val attackers: List<PokeType> = dex.typesIn(gen)

    /** El multiplicador ×100 de cada tipo de ataque (el de los dos tipos, multiplicados). */
    val times: Map<String, Int> = attackers.associate { a ->
        a.key to defenders.fold(100) { acc, d -> acc * dex.effectiveness(gen, a, d) / 100 }
    }

    /** Por multiplicador, de más a menos daño, solo los que tienen alguno. */
    val groups: List<Pair<Int, List<PokeType>>> = listOf(400, 200, 100, 50, 25, 0)
        .map { x -> x to attackers.filter { times[it.key] == x } }
        .filter { it.second.isNotEmpty() }

    val weak: List<PokeType> get() = attackers.filter { times.getValue(it.key) > 100 }
    val resisted: List<PokeType> get() = attackers.filter { times.getValue(it.key) in 1..99 }
    val immune: List<PokeType> get() = attackers.filter { times.getValue(it.key) == 0 }

    /** Los Pokémon (y las formas con sus propios tipos) que tienen justo estos tipos. */
    fun pokemon(mons: List<Mon>): List<Mon> {
        val keys = defenders.map { it.key }.toSet()
        return mons.filter { m -> m.types.size == keys.size && m.types.map { it.key }.toSet() == keys }
    }

    /**
     * Con un solo tipo: con qué segundo tipo combinarlo. Primero los que dejan
     * menos debilidades; luego los que suman más resistencias e inmunidades.
     */
    fun partners(mons: List<Mon>): List<Partner> {
        val single = defenders.singleOrNull() ?: return emptyList()
        val before = weak.map { it.key }.toSet()
        return attackers.filter { it.key != single.key }.map { t ->
            val both = Defense(dex, gen, listOf(single, t))
            val after = both.weak.map { it.key }.toSet()
            Partner(
                type = t,
                weak = both.weak.size,
                resisted = both.resisted.size,
                immune = both.immune.size,
                lost = attackers.filter { it.key in before && it.key !in after },
                gained = attackers.filter { it.key in after && it.key !in before },
                pokemon = both.pokemon(mons).size,
            )
        }.sortedWith(
            compareBy<Partner> { it.weak }
                .thenByDescending { it.resisted + it.immune }
                .thenByDescending { it.immune }
                .thenBy { it.type.index },
        )
    }
}

/** Un segundo tipo posible y lo que cambia. [pokemon]: cuántos hay así en el contexto. */
data class Partner(
    val type: PokeType,
    val weak: Int,
    val resisted: Int,
    val immune: Int,
    val lost: List<PokeType>,
    val gained: List<PokeType>,
    val pokemon: Int,
) {
    fun sameAs(o: Partner): Boolean = weak == o.weak && resisted + immune == o.resisted + o.immune && immune == o.immune
}

/** Lo que cambia entre la tabla de tipos de una generación y la de otra. */
data class ChartDiff(val other: PokeType, val here: Int, val there: Int)

/** Un tipo en una generación: a qué le da, qué le da y lo que lo hace distinto. */
class TypeFacts(private val dex: Dex, val gen: Int, val type: PokeType) {
    /** Si existe en la generación (Acero y Siniestro, desde la 2). */
    val exists: Boolean = dex.typesIn(gen).any { it.key == type.key }

    /** Al atacar: por multiplicador (×2, ×1, ×½, ×0) contra cada tipo solo. */
    val attack: List<Pair<Int, List<PokeType>>> = listOf(200, 100, 50, 0)
        .map { x -> x to dex.typesIn(gen).filter { dex.effectiveness(gen, type, it) == x } }
        .filter { it.second.isNotEmpty() }

    /** Al defender, siendo de este tipo solo. */
    val defense: Defense = Defense(dex, gen, listOf(type))

    /**
     * Al atacar a dos tipos (0.12.0): las combinaciones de los Pokémon de [mons]
     * que reciben ×4 y ×¼ (lo que con un tipo solo no pasa), con cuántos
     * Pokémon tienen cada una; las más comunes primero.
     */
    fun comboAttack(mons: List<Mon>): List<Pair<Int, List<Pair<TypeCombo, Int>>>> {
        if (!exists) return emptyList()
        val counts = TypeCombo.counts(mons)
        val combos = mons.map { TypeCombo.of(it.types) }.distinctBy { it.key }.filter { it.types.size == 2 }
        return listOf(400, 25).map { x ->
            x to combos.filter { c -> c.types.fold(100) { acc, d -> acc * dex.effectiveness(gen, type, d) / 100 } == x }
                .map { it to (counts[it.key] ?: 0) }
                .sortedWith(compareByDescending<Pair<TypeCombo, Int>> { it.second }.thenBy { it.first.types[0].index }.thenBy { it.first.types[1].index })
        }.filter { it.second.isNotEmpty() }
    }

    /** La otra tabla de tipos: la de la Gen 2-5 si se mira la 1, y la de la 1 si no. */
    val otherGen: Int = if (gen == 1) 2 else 1

    /** Si el tipo existe también en la otra tabla. */
    val inOther: Boolean = dex.typesIn(otherGen).any { it.key == type.key }

    /** Sus ataques, distintos en la otra tabla (solo contra tipos de las dos). */
    val attackDiffs: List<ChartDiff> =
        if (!exists || !inOther) emptyList() else common().mapNotNull { d ->
            val here = dex.effectiveness(gen, type, d)
            val there = dex.effectiveness(otherGen, type, d)
            if (here != there) ChartDiff(d, here, there) else null
        }

    /** Lo que le hacen, distinto en la otra tabla. */
    val defenseDiffs: List<ChartDiff> =
        if (!exists || !inOther) emptyList() else common().mapNotNull { a ->
            val here = dex.effectiveness(gen, a, type)
            val there = dex.effectiveness(otherGen, a, type)
            if (here != there) ChartDiff(a, here, there) else null
        }

    private fun common(): List<PokeType> {
        val there = dex.typesIn(otherGen).map { it.key }.toSet()
        return dex.typesIn(gen).filter { it.key in there }
    }

    /** Lo curado de este tipo en esta generación. */
    val notes: List<String> = TypeLore.notes(type.key, gen)

    /** Habilidades que tienen que ver con este tipo en esta generación. */
    val abilities: List<TypeAbility> = TypeLore.abilities(type.key, gen)
}

/** Una habilidad que cambia algo de un tipo: [text] lo que hace; [factor], lo que le hace a quien la tiene (0 = inmune). */
data class TypeAbility(
    val ability: String,
    val type: String,
    val from: Int,
    val to: Int,
    val text: String,
    val factor: Double? = null,
)

/**
 * Lo que la tabla de tipos no dice, curado y por generación (comprobado en el
 * código de Showdown: inmunidades a estados y al clima de data/typechart y
 * mods/genN; en la Gen 1, un efecto secundario no afecta a los del tipo del
 * ataque, y en la 2 solo la quemadura y la congelación, mods/gen1|gen2/scripts;
 * Drenadoras falla contra los de tipo Planta en todas; las habilidades, en
 * data/abilities).
 */
object TypeLore {
    private class Note(val type: String, val from: Int, val to: Int, val text: String)

    private val PHYSICAL = setOf("normal", "fighting", "flying", "poison", "ground", "rock", "bug", "ghost", "steel")

    private val NOTES = listOf(
        // Clima (desde la Gen 2; el granizo, desde la 3).
        Note("fire", 2, 5, "Con sol intenso, sus ataques hacen ×1,5; con lluvia, ×0,5."),
        Note("water", 2, 5, "Con lluvia, sus ataques hacen ×1,5; con sol intenso, ×0,5."),
        Note("rock", 2, 3, "No le daña la tormenta de arena."),
        Note("rock", 4, 5, "No le daña la tormenta de arena, y con ella su Defensa Especial cuenta ×1,5."),
        Note("ground", 2, 5, "No le daña la tormenta de arena."),
        Note("steel", 2, 5, "No le daña la tormenta de arena."),
        Note("ice", 3, 5, "No le daña el granizo."),
        // Problemas de estado.
        Note("fire", 1, 2, "Los ataques de tipo Fuego no lo queman."),
        Note("fire", 3, 5, "No se puede quemar."),
        Note("fire", 1, 1, "Recibir un ataque de tipo Fuego que pueda quemar descongela al objetivo."),
        Note("fire", 2, 2, "Recibir un ataque que pueda quemar (de tipo Fuego, o Triataque) descongela al objetivo."),
        Note("fire", 3, 5, "Recibir un ataque de tipo Fuego descongela al objetivo."),
        Note("ice", 1, 2, "Los ataques de tipo Hielo no lo congelan."),
        Note("ice", 3, 5, "No se puede congelar."),
        Note("poison", 1, 5, "No se puede envenenar (ni gravemente)."),
        Note("poison", 4, 5, "Si toca el suelo, al entrar en combate quita las Púas Tóxicas de su lado."),
        Note("steel", 2, 2, "No le dan los movimientos de tipo Veneno, pero Doble Ataque (de tipo Bicho) sí puede envenenarlo."),
        Note("steel", 3, 5, "No se puede envenenar (ni gravemente)."),
        Note("electric", 1, 1, "Los ataques de tipo Eléctrico que pueden paralizar no lo paralizan."),
        Note("electric", 2, 5, "Sí se puede paralizar (no es inmune hasta la Gen 6)."),
        Note("normal", 1, 1, "Golpe Cuerpo no lo paraliza: en la Gen 1, un efecto secundario no afecta a los del tipo del ataque."),
        Note("grass", 1, 5, "No le afectan las Drenadoras."),
        // Tocar el suelo.
        Note("flying", 2, 2, "No le afectan las Púas."),
        Note("flying", 3, 3, "No toca el suelo: no le afectan los ataques de tipo Tierra, las Púas ni la habilidad Trampa Arena."),
        Note(
            "flying", 4, 4,
            "No toca el suelo: no le afectan los ataques de tipo Tierra, las Púas, las Púas Tóxicas ni la habilidad " +
                "Trampa Arena, salvo con Gravedad, con una Bola Férrea o tras usar Arraigo. Al usar Respiro deja de " +
                "ser de tipo Volador hasta el final del turno.",
        ),
        Note(
            "flying", 5, 5,
            "No toca el suelo: no le afectan los ataques de tipo Tierra, las Púas, las Púas Tóxicas ni la habilidad " +
                "Trampa Arena, salvo con Gravedad, con una Bola Férrea, tras usar Arraigo o tras recibir Antiaéreo. Al " +
                "usar Respiro deja de ser de tipo Volador hasta el final del turno.",
        ),
        // Fantasma, Normal y Lucha.
        Note("ghost", 1, 1, "Sus ataques no afectan a los de tipo Psíquico: un error de la Gen 1 (desde la 2, son superefectivos)."),
        Note("psychic", 1, 1, "Los ataques de tipo Fantasma no le afectan: un error de la Gen 1 (desde la 2, son superefectivos)."),
        Note("ghost", 2, 5, "Maldición funciona distinto si el usuario es de tipo Fantasma."),
        Note("ghost", 2, 2, "Tras Profecía, los ataques de tipo Normal y Lucha le dan."),
        Note("ghost", 3, 3, "Tras Profecía o Rastreo, los ataques de tipo Normal y Lucha le dan."),
        Note("ghost", 4, 5, "Tras Profecía o Rastreo, o contra la habilidad Intrépido, los ataques de tipo Normal y Lucha le dan."),
        Note("normal", 2, 2, "Sus ataques no afectan a los de tipo Fantasma, salvo tras Profecía."),
        Note("normal", 3, 3, "Sus ataques no afectan a los de tipo Fantasma, salvo tras Profecía o Rastreo."),
        Note("normal", 4, 5, "Sus ataques no afectan a los de tipo Fantasma, salvo tras Profecía o Rastreo, o con la habilidad Intrépido."),
        Note("fighting", 2, 2, "Sus ataques no afectan a los de tipo Fantasma, salvo tras Profecía."),
        Note("fighting", 3, 3, "Sus ataques no afectan a los de tipo Fantasma, salvo tras Profecía o Rastreo."),
        Note("fighting", 4, 5, "Sus ataques no afectan a los de tipo Fantasma, salvo tras Profecía o Rastreo, o con la habilidad Intrépido."),
        Note("dragon", 1, 1, "Su único ataque es Furia Dragón, que siempre quita 40 PS."),
    )

    private val ABILITIES = listOf(
        TypeAbility("levitate", "ground", 3, 5, "No le afectan sus ataques.", 0.0),
        TypeAbility("water-absorb", "water", 3, 5, "No le afectan sus ataques: recupera 1/4 de sus PS.", 0.0),
        TypeAbility("storm-drain", "water", 4, 4, "Atrae sus ataques en los combates dobles."),
        TypeAbility("storm-drain", "water", 5, 5, "No le afectan sus ataques: le sube 1 nivel el Ataque Especial. Además, los atrae.", 0.0),
        TypeAbility("dry-skin", "water", 4, 5, "No le afectan sus ataques: recupera 1/4 de sus PS.", 0.0),
        TypeAbility("torrent", "water", 3, 5, "Con 1/3 de los PS o menos, sus ataques de tipo Agua hacen ×1,5."),
        TypeAbility("volt-absorb", "electric", 3, 5, "No le afectan sus ataques: recupera 1/4 de sus PS.", 0.0),
        TypeAbility("lightning-rod", "electric", 3, 4, "Atrae sus ataques en los combates dobles."),
        TypeAbility("lightning-rod", "electric", 5, 5, "No le afectan sus ataques: le sube 1 nivel el Ataque Especial. Además, los atrae.", 0.0),
        TypeAbility("motor-drive", "electric", 4, 5, "No le afectan sus ataques: le sube 1 nivel la Velocidad.", 0.0),
        TypeAbility("flash-fire", "fire", 3, 5, "No le afectan sus ataques; tras recibir uno, los suyos de tipo Fuego hacen ×1,5.", 0.0),
        TypeAbility("thick-fat", "fire", 3, 5, "Recibe la mitad de daño de sus ataques (y de los de Hielo).", 0.5),
        TypeAbility("heatproof", "fire", 4, 5, "Recibe la mitad de daño de sus ataques (y de la quemadura).", 0.5),
        TypeAbility("dry-skin", "fire", 4, 5, "Recibe ×1,25 de daño de sus ataques.", 1.25),
        TypeAbility("blaze", "fire", 3, 5, "Con 1/3 de los PS o menos, sus ataques de tipo Fuego hacen ×1,5."),
        TypeAbility("thick-fat", "ice", 3, 5, "Recibe la mitad de daño de sus ataques (y de los de Fuego).", 0.5),
        TypeAbility("sap-sipper", "grass", 5, 5, "No le afectan sus ataques: le sube 1 nivel el Ataque.", 0.0),
        TypeAbility("overgrow", "grass", 3, 5, "Con 1/3 de los PS o menos, sus ataques de tipo Planta hacen ×1,5."),
        TypeAbility("swarm", "bug", 3, 5, "Con 1/3 de los PS o menos, sus ataques de tipo Bicho hacen ×1,5."),
        TypeAbility("scrappy", "normal", 4, 5, "Sus ataques de tipo Normal y Lucha dan a los de tipo Fantasma."),
        TypeAbility("scrappy", "fighting", 4, 5, "Sus ataques de tipo Normal y Lucha dan a los de tipo Fantasma."),
        TypeAbility("scrappy", "ghost", 4, 5, "Sus ataques de tipo Normal y Lucha dan a los de tipo Fantasma."),
        TypeAbility("normalize", "normal", 4, 5, "Todos sus ataques pasan a ser de tipo Normal."),
        TypeAbility("sand-force", "rock", 5, 5, "Con tormenta de arena, sus ataques de tipo Roca, Tierra y Acero hacen ×1,3."),
        TypeAbility("sand-force", "ground", 5, 5, "Con tormenta de arena, sus ataques de tipo Roca, Tierra y Acero hacen ×1,3."),
        TypeAbility("sand-force", "steel", 5, 5, "Con tormenta de arena, sus ataques de tipo Roca, Tierra y Acero hacen ×1,3."),
    )

    /** Las de todos los tipos: cambian lo que le hacen a quien la tiene sin mirar el tipo. */
    private val GENERIC = listOf(
        TypeAbility("wonder-guard", "", 3, 5, "Solo le afectan los ataques superefectivos."),
        TypeAbility("filter", "", 4, 5, "Los ataques superefectivos le hacen ×0,75."),
        TypeAbility("solid-rock", "", 4, 5, "Los ataques superefectivos le hacen ×0,75."),
    )

    fun notes(type: String, gen: Int): List<String> {
        val category = when {
            gen == 1 && type in PHYSICAL -> "Sus ataques son físicos (usan el Ataque y la Defensa): hasta la Gen 3, la categoría va por el tipo."
            gen == 1 -> "Sus ataques son especiales (usan el Especial de los dos): hasta la Gen 3, la categoría va por el tipo."
            gen <= 3 && type in PHYSICAL -> "Sus ataques son físicos (usan el Ataque y la Defensa): hasta la Gen 3, la categoría va por el tipo."
            gen <= 3 -> "Sus ataques son especiales (usan el Ataque Especial y la Defensa Especial): hasta la Gen 3, la categoría va por el tipo."
            else -> null
        }
        return listOfNotNull(category) + NOTES.filter { it.type == type && gen in it.from..it.to }.map { it.text }
    }

    fun abilities(type: String, gen: Int): List<TypeAbility> = ABILITIES.filter { it.type == type && gen in it.from..it.to }

    /** Lo que cambia una habilidad ([key]) de lo que le hacen los ataques a quien la tiene, en [gen]. */
    fun defensive(key: String, gen: Int): List<TypeAbility> =
        (ABILITIES.filter { it.factor != null } + GENERIC).filter { it.ability == key && gen in it.from..it.to }
}
