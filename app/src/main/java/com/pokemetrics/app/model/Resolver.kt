package com.pokemetrics.app.model

import com.pokemetrics.app.data.AvailabilityJson
import com.pokemetrics.app.data.PokemonJson

/** Convierte los datos en los Pokémon de un contexto: su generación, sus tipos, su familia... */
object Resolver {

    fun resolve(dex: Dex, ctx: GameContext): List<Mon> {
        val gen = ctx.effectiveGen(dex)
        val gameKey = ctx.game?.takeIf { dex.games.containsKey(it) }
        val game = gameKey?.let { dex.games.getValue(it) }

        // Las especies de esta generación y cómo se llega a cada una.
        val inGen = dex.species.values.filter { it.g <= gen }
        val incoming: Map<Int, List<EvoMethod>> = inGen.associate { it.sp to incomingIn(dex, it, gen) }
        val preOf: Map<Int, Int?> = inGen.associate { s ->
            s.sp to (if (incoming.getValue(s.sp).isNotEmpty()) s.pre else null)
        }
        val children = HashMap<Int, MutableList<Int>>()
        for ((sp, p) in preOf) if (p != null) children.getOrPut(p) { mutableListOf() }.add(sp)

        fun stage(sp: Int): Int {
            var s = 1
            var cur = preOf[sp]
            while (cur != null) {
                s++
                cur = preOf[cur]
            }
            return s
        }

        val left = HashMap<Int, Int>()
        fun evolutionsLeft(sp: Int): Int = left.getOrPut(sp) {
            children[sp].orEmpty().maxOfOrNull { 1 + evolutionsLeft(it) } ?: 0
        }

        val attackers = dex.typesIn(gen)
        return dex.entries.filter { it.g <= gen }.map { e ->
            val species = dex.species.getValue(e.sp)
            val variant = e.variants.first { gen in it }
            val types = variant.t.map(dex::type)

            val weak4 = ArrayList<PokeType>()
            val weak2 = ArrayList<PokeType>()
            val resist2 = ArrayList<PokeType>()
            val resist4 = ArrayList<PokeType>()
            val immune = ArrayList<PokeType>()
            for (a in attackers) {
                when (types.fold(100) { acc, d -> acc * dex.effectiveness(gen, a, d) / 100 }) {
                    400 -> weak4.add(a)
                    200 -> weak2.add(a)
                    50 -> resist2.add(a)
                    25 -> resist4.add(a)
                    0 -> immune.add(a)
                }
            }

            val next = children[e.sp].orEmpty().sorted()
            val evolutions = next.flatMap { incoming[it].orEmpty() }
            Mon(
                entry = e,
                speciesEntry = species,
                gen = gen,
                types = types,
                stats = variant.s,
                abilities = variant.a.map { (id, hidden) -> Ability(id, dex.abilityName(id), hidden == 1) },
                evs = variant.ev,
                pre = preOf[e.sp],
                next = next,
                stage = stage(e.sp),
                incoming = incoming[e.sp].orEmpty(),
                outgoing = evolutions.map { it.cat }.toSet(),
                evolutions = evolutions,
                evolutionsLeft = evolutionsLeft(e.sp),
                weak4 = weak4,
                weak2 = weak2,
                resist2 = resist2,
                resist4 = resist4,
                immune = immune,
                availability = gameKey?.let { e.av[it] }?.let { availability(it, ctx) },
                regional = game?.let { species.dx[it.dex] },
            )
        }
    }

    /** Cómo se evoluciona hasta [s] en la generación [gen] (vacío si no evoluciona de nada en ella). */
    fun incomingIn(dex: Dex, s: PokemonJson, gen: Int): List<EvoMethod> {
        val p = s.pre ?: return emptyList()
        val pre = dex.species[p] ?: return emptyList()
        if (pre.g > gen) return emptyList()
        return s.evo.firstOrNull { gen in it }?.m.orEmpty().map { EvoMethod(EvoCat.of(it.c), it.t, it.lv) }
    }

    private fun availability(a: AvailabilityJson, ctx: GameContext): Availability {
        val kind = a.choice?.substringBefore(':')
        val key = a.choice?.substringAfter(':')
        val chosen = when (kind) {
            "starter" -> ctx.starter
            "fossil" -> ctx.fossil
            else -> null
        }
        val lost = kind != null && chosen != null && chosen != key
        return Availability(
            phase = if (lost) Phase.TRADE else Phase.of(a.ph),
            level = a.lv,
            order = a.ord,
            how = a.how,
            via = a.via,
            note = a.note,
            fromOtherVersion = a.black,
            choiceKind = kind,
            choiceKey = key,
            choiceLost = lost,
        )
    }
}
