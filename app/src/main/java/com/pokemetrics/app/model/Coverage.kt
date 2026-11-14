package com.pokemetrics.app.model

/** Cómo le llegan tus ataques a un tipo (o a un Pokémon): lo mejor que tienes contra él. */
enum class Hit(val label: String) {
    SUPER("Superefectivo"),
    NEUTRAL("Normal"),
    RESISTED("Poco eficaz"),
    IMMUNE("Inmune");

    companion object {
        /** De un multiplicador ×100 a su grupo. */
        fun of(times: Int): Hit = when {
            times == 0 -> IMMUNE
            times < 100 -> RESISTED
            times == 100 -> NEUTRAL
            else -> SUPER
        }
    }
}

/**
 * La cobertura ofensiva de unos tipos de ataque ([attackers], claves de tipo)
 * en una generación: contra cada tipo, lo mejor que le hacen (el mayor
 * multiplicador de todos); y contra los Pokémon de verdad (con sus dos
 * tipos), cuántos reciben superefectivo, normal, poco eficaz o nada. Sin
 * contar habilidades (Levitación, Absorbe Agua...).
 */
class Coverage(private val dex: Dex, val gen: Int, val attackers: Set<String>) {
    /** Los tipos que existen en la generación (los defensores posibles). */
    val types: List<PokeType> = dex.typesIn(gen)

    private val attacking: List<PokeType> = types.filter { it.key in attackers }

    /** El mejor multiplicador (×100) contra cada tipo solo; sin ataques, 100 (como si nada). */
    val best: Map<String, Int> = types.associate { d ->
        d.key to (attacking.maxOfOrNull { a -> dex.effectiveness(gen, a, d) } ?: 100)
    }

    fun hit(defender: PokeType): Hit = Hit.of(best.getValue(defender.key))

    /** Los tipos de cada grupo, en el orden de siempre. */
    val groups: Map<Hit, List<PokeType>> = Hit.entries.associateWith { h -> types.filter { hit(it) == h } }

    /** Con qué tipos tuyos le das lo mejor a un tipo (p. ej., los que le dan superefectivo). */
    fun bestAttackers(defender: PokeType): List<PokeType> {
        val top = best.getValue(defender.key)
        return attacking.filter { dex.effectiveness(gen, it, defender) == top }
    }

    /** Lo mejor (×100) que le hacen tus tipos a un Pokémon con estos tipos (los dos multiplicados). */
    fun against(defender: List<PokeType>): Int =
        attacking.maxOfOrNull { a -> defender.fold(100) { acc, d -> acc * dex.effectiveness(gen, a, d) / 100 } } ?: 100

    /** Cuántos Pokémon de [mons] caen en cada grupo. */
    fun pokemon(mons: List<Mon>): Map<Hit, Int> {
        val counts = mons.groupingBy { Hit.of(against(it.types)) }.eachCount()
        return Hit.entries.associateWith { counts[it] ?: 0 }
    }

    /**
     * Los que te paran: los Pokémon a los que no llegas ni a normal. Primero los
     * inmunes, luego los que resisten más; dentro, los más fuertes (más total).
     */
    fun walls(mons: List<Mon>): List<Mon> =
        mons.map { it to against(it.types) }
            .filter { it.second < 100 }
            .sortedWith(compareBy<Pair<Mon, Int>> { it.second }.thenByDescending { it.first.total }.thenBy { it.first.number })
            .map { it.first }

    /** Cuántos tipos te resisten o son inmunes (cuantos menos, mejor). */
    val blocked: Int get() = types.count { best.getValue(it.key) < 100 }

    /** Cuántos tipos reciben superefectivo. */
    val superCount: Int get() = types.count { best.getValue(it.key) > 100 }

    fun with(type: String): Coverage = Coverage(dex, gen, attackers + type)

    /**
     * Qué tipo añadir, del mejor al peor: el que más tipos nuevos pone en
     * superefectivo; si empatan, el que deja menos tipos resistiendo; si
     * siguen empatados, el que da superefectivo a más Pokémon de [mons]. Solo
     * entre [allowed] (si hay: los que tiene el Pokémon elegido) y nunca los
     * de [excluded] (los que no quiere que se le recomienden).
     */
    fun suggestions(mons: List<Mon>, allowed: Set<String>? = null, excluded: Set<String> = emptySet()): List<Suggestion> =
        types.filter { it.key !in attackers && it.key !in excluded && (allowed == null || it.key in allowed) }
            .map { t ->
                val next = with(t.key)
                Suggestion(
                    type = t,
                    newSuper = types.filter { best.getValue(it.key) <= 100 && next.best.getValue(it.key) > 100 },
                    unblocked = types.filter { best.getValue(it.key) < 100 && next.best.getValue(it.key) >= 100 },
                    superAfter = next.superCount,
                    blockedAfter = next.blocked,
                    pokemonSuper = next.pokemon(mons).getValue(Hit.SUPER),
                )
            }
            .sortedWith(
                compareByDescending<Suggestion> { it.newSuper.size }
                    .thenBy { it.blockedAfter }
                    .thenByDescending { it.pokemonSuper }
                    .thenBy { it.type.index },
            )
}

/**
 * Lo que mejoraría la cobertura añadir [type]: los tipos que pasan a
 * superefectivo, los que dejan de resistir, y cómo queda.
 */
data class Suggestion(
    val type: PokeType,
    val newSuper: List<PokeType>,
    val unblocked: List<PokeType>,
    val superAfter: Int,
    val blockedAfter: Int,
    val pokemonSuper: Int,
) {
    /** Mejoran igual (en tipos, como se mide la cobertura): mismos superefectivos nuevos y mismos bloqueos. */
    fun sameAs(other: Suggestion): Boolean =
        newSuper.size == other.newSuper.size && blockedAfter == other.blockedAfter
}

/** Los mejores de una lista ordenada de [Coverage.suggestions]: el primero y los que mejoran igual. */
fun List<Suggestion>.best(): List<Suggestion> {
    val first = firstOrNull() ?: return emptyList()
    return takeWhile { it.sameAs(first) }
}

/** Un movimiento de daño de un tipo que tiene un Pokémon, y cómo lo tiene ([route], la mejor forma). */
data class TypedAttack(val move: Move, val route: MonRoute)

/**
 * Con qué tipos puede hacer daño un Pokémon (suyo, 0.11.0: "que solo se me
 * habiliten los tipos en los que el Pokémon tiene un ataque que de alguna
 * forma haga daño. Me da igual si el ataque quita 1 PS").
 */
object MonAttacks {
    const val HIDDEN_POWER = "hidden-power"

    /**
     * Cuenta para la cobertura: hace daño y el daño depende de su tipo. No
     * cuentan los de daño fijo (Sísmico, Furia Dragón, Superdiente,
     * Contraataque...), los fulminantes ni los que no tienen tipo (Forcejeo):
     * a esos el tipo no les cambia el daño. Poder Oculto va aparte (su tipo
     * sale de los IV: [of] con hiddenPower).
     */
    fun counts(m: Move): Boolean =
        m.damaging && m.fixedKind == null && MoveTrait.OHKO !in m.traits && !m.typeless && m.key != HIDDEN_POWER

    /**
     * Por clave de tipo, sus ataques de ese tipo (el más potente primero) según
     * [routes] (las de [MonLearn.routesOf]); con [inGameOnly], solo lo que se
     * tiene con lo del juego; con [hiddenPower], Poder Oculto vale para todos
     * los tipos que puede tomar (todos menos Normal).
     */
    fun of(
        routes: Map<Int, List<MonRoute>>,
        dex: Dex,
        gen: Int,
        inGameOnly: Boolean = false,
        hiddenPower: Boolean = false,
    ): Map<String, List<TypedAttack>> {
        val out = HashMap<String, MutableList<TypedAttack>>()
        val typeKeys = dex.typesIn(gen).map { it.key }.toSet()
        for ((id, list) in routes) {
            val route = list.firstOrNull { !inGameOnly || it.inGame } ?: continue
            val move = dex.move(id, gen) ?: continue
            when {
                move.key == HIDDEN_POWER -> if (hiddenPower) {
                    typeKeys.filter { it != "normal" }.forEach { k -> out.getOrPut(k) { ArrayList() } += TypedAttack(move, route) }
                }
                counts(move) && move.type.key in typeKeys -> out.getOrPut(move.type.key) { ArrayList() } += TypedAttack(move, route)
            }
        }
        return out.mapValues { (_, l) -> l.sortedWith(compareByDescending<TypedAttack> { it.move.power ?: 0 }.thenBy { it.move.name }) }
    }
}
