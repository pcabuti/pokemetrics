package com.pokemetrics.app.model

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Un filtro y su contrario dan SIEMPRE el total (suyo, 0.18.6: "Un filtro y
 * su inverso SIEMPRE debe dar el total. De no ser así, es que el filtro está
 * mal pensado, o que en verdad son varios filtros"). Para cada opción con y
 * sin de cada lista (Pokémon, movimientos, habilidades, zonas), en cada juego
 * y generación: los que salen con ella + los que salen tachada = los que
 * salen sin ella. Lo que no existe en una generación no lo tiene nadie: con,
 * ninguno; tachado, todos.
 */
class FilterComplementTest {
    private val dex = TestDex.dex

    /** Una opción: su nombre y la consulta con ella pedida (true) o tachada (false). */
    private class Option<Q>(val name: String, val set: (Q, Boolean) -> Q)

    private fun <T, Q> pick(name: String, values: Iterable<T>, label: (T) -> String, set: (Q, Pick<T>) -> Q): List<Option<Q>> =
        values.map { v -> Option<Q>("$name ${label(v)}") { q, on -> set(q, if (on) Pick(yes = setOf(v)) else Pick(no = setOf(v))) } }

    private fun <Q> flag(name: String, set: (Q, Boolean?) -> Q) = listOf(Option<Q>(name) { q, on -> set(q, on) })

    /** Comprueba todas; dice todas las que fallan a la vez. */
    private fun <Q> check(where: String, base: Q, options: List<Option<Q>>, count: (Q) -> Int) {
        val total = count(base)
        val wrong = options.mapNotNull { o ->
            val on = count(o.set(base, true))
            val off = count(o.set(base, false))
            if (on + off == total) null else "${o.name}: $on + $off ≠ $total"
        }
        assertTrue("$where:\n" + wrong.joinToString("\n"), wrong.isEmpty())
    }

    private val contexts: List<Pair<String, () -> List<Mon>>> = listOf(
        "Blanco" to { TestDex.white() },
        "Perla" to { TestDex.pearl() },
        "Gen 1" to { TestDex.gen(1) },
        "Gen 2" to { TestDex.gen(2) },
        "Gen 3" to { TestDex.gen(3) },
        "Gen 4" to { TestDex.gen(4) },
        "Gen 5" to { TestDex.gen(5) },
    )

    @Test
    fun pokemonFilters() {
        val typeKeys = dex.types.map { it.key }
        for ((where, load) in contexts) {
            val mons = load()
            fun <T> present(f: (Mon) -> T) = mons.map(f).distinct()
            val gen = when (where) { "Blanco" -> 5; "Perla" -> 4; else -> where.removePrefix("Gen ").toInt() }
            val options = buildList<Option<Query>> {
                // Sin juego, lo del juego no existe (ni se enseña ni filtra).
                if (where == "Blanco" || where == "Perla") {
                    addAll(pick("fase", Phase.entries, { it.name }) { q, p -> q.copy(phases = p) })
                    addAll(flag("Pokédex regional") { q, b -> q.copy(regional = b) })
                }
                addAll(pick("tipo", typeKeys, { it }) { q, p -> q.copy(types = p) })
                addAll(pick("generación", 1..5, { "$it" }) { q, p -> q.copy(gens = p) })
                addAll(pick("etapa", present { it.stage }, { "$it" }) { q, p -> q.copy(stages = p) })
                addAll(pick("evolución", EvoState.entries, { it.name }) { q, p -> q.copy(evoStates = p) })
                addAll(pick("evoluciona por", EvoCat.entries, { it.key }) { q, p -> q.copy(evolvesBy = p) })
                addAll(pick("se llega por", EvoCat.entries, { it.key }) { q, p -> q.copy(reachedBy = p) })
                addAll(pick("estilo", AttackStyle.entries, { it.name }) { q, p -> q.copy(styles = p) })
                addAll(pick("débil a", typeKeys, { it }) { q, p -> q.copy(weakTo = p) })
                addAll(pick("resiste", typeKeys, { it }) { q, p -> q.copy(resists = p) })
                addAll(pick("inmune a", typeKeys, { it }) { q, p -> q.copy(immuneTo = p) })
                addAll(flag("×4") { q, b -> q.copy(x4 = b) })
                // Las secciones que no salen en la generación (FilterGroup.availableIn) no filtran.
                if (gen >= 3) addAll(pick("habilidad", dex.abilitiesIn(5).map { it.id }.take(40), { "$it" }) { q, p -> q.copy(abilities = p) })
                if (gen >= 2) {
                    addAll(pick("grupo huevo", dex.species.values.flatMap { it.eg }.distinct(), { it }) { q, p -> q.copy(eggGroups = p) })
                    addAll(pick("sexo", GenderKind.entries, { it.name }) { q, p -> q.copy(genders = p) })
                }
                addAll(pick("categoría", Category.entries, { it.name }) { q, p -> q.copy(categories = p) })
                if (gen >= 3) addAll(pick("EVs", 0..5, { "$it" }) { q, p -> q.copy(evStats = p) })
                addAll(pick("crecimiento", dex.species.values.map { it.grw }.distinct(), { it }) { q, p -> q.copy(growth = p) })
                addAll(pick("color", dex.species.values.map { it.col }.distinct(), { it }) { q, p -> q.copy(colors = p) })
            }
            check("Pokémon, $where", Query(), options) { q -> mons.count { q.matches(it) } }
            // Con la oculta, sin ella o solo ella (0.19.0): lo pedido y lo tachado, con las mismas.
            if (gen >= 5) {
                for (way in AbilityWay.entries) {
                    check(
                        "Pokémon, $where, habilidad ${way.name}",
                        Query(abilityWay = way),
                        pick("habilidad", dex.abilitiesIn(5).map { it.id }.take(60), { "$it" }) { q, p -> q.copy(abilities = p) },
                    ) { q -> mons.count { q.matches(it) } }
                }
            }
            check("Pokémon con formas, $where", Query(showForms = true), options) { q -> mons.count { q.matches(it) } }
        }
    }

    @Test
    fun moveFilters() {
        val typeKeys = dex.types.map { it.key }
        fun options(withGame: Boolean, gen: Int) = buildList<Option<MoveQuery>> {
            addAll(pick("tipo", typeKeys, { it }) { q, p -> q.copy(types = p) })
            addAll(pick("categoría", MoveCategory.entries, { it.name }) { q, p -> q.copy(categories = p) })
            addAll(flag("solo el golpe") { q, b -> q.copy(onlyDamage = b) })
            addAll(flag("potencia fija") { q, b -> q.copy(fixedPower = b) })
            addAll(flag("acierta siempre") { q, b -> q.copy(neverMisses = b) })
            addAll(flag("tipo que cambia") { q, b -> q.copy(variableType = b) })
            addAll(pick("potencia que cambia", PowerCase.entries, { it.name }) { q, p -> q.copy(powerCases = p) })
            addAll(pick("daño fijo", FixedDamage.entries, { it.name }) { q, p -> q.copy(fixedDamage = p) })
            addAll(pick("efecto", MoveEffect.entries, { it.name }) { q, p -> q.copy(effects = p) })
            addAll(pick("hacia", StatDir.entries, { it.name }) { q, p -> q.copy(statDirs = p) })
            addAll(pick("stat", StatKey.entries, { it.name }) { q, p -> q.copy(stats = p) })
            addAll(pick("característica", MoveFeature.entries, { it.name }) { q, p -> q.copy(features = p) })
            addAll(pick("habilidad que lo potencia", AbilityBoost.entries, { it.name }) { q, p -> q.copy(boosts = p) })
            if (gen >= 3) addAll(pick("a quién", TargetGroup.entries, { it.name }) { q, p -> q.copy(targets = p) })
            addAll(pick("generación", 1..5, { "$it" }) { q, p -> q.copy(gens = p) })
            addAll(pick("eficacia contra Agua", Hit.entries, { it.name }) { q, p -> q.copy(against = listOf("water"), hits = p) })
            if (withGame) {
                addAll(pick("fase", Phase.entries, { it.name }) { q, p -> q.copy(phases = p) })
                addAll(pick("cómo se aprende", LearnWay.entries, { it.name }) { q, p -> q.copy(ways = p) })
            }
        }
        // Sin juego, en cada generación.
        for (gen in 1..5) {
            val moves = dex.movesIn(gen)
            val env = MoveEnv(dex, null)
            check("Movimientos, Gen $gen", MoveQuery(), options(false, gen)) { q -> moves.count { q.matches(it, env) } }
        }
        // En Blanco, con lo del juego (cuándo se tiene, cómo se aprende, lo aprende un Pokémon).
        val white = TestDex.white()
        val game = MoveAccessCalc.computeAll(TestDex.learnsets, dex.games.getValue(GameContext.WHITE), white)
        val ways = TestDex.learnsets.methodsByMove(11).mapValues { (_, ms) -> ms.map { it.way }.toSet() }
        val species = white.filter { !it.isForm }.associateBy { it.number }
        val byId = white.associateBy { it.id }
        val cache = HashMap<Int, Map<Int, List<MonRoute>>>()
        val routesOf: (Int) -> Map<Int, List<MonRoute>>? = { id ->
            byId[id]?.let { m -> cache.getOrPut(id) { MonLearn.routesOf(m, species, TestDex.learnsets, 11, dex, game) } }
        }
        val env = MoveEnv(dex, 11, ways, game.access, { id -> routesOf(id)?.let(MonLearn::waysOf) }, routesOf)
        val moves = dex.movesIn(5)
        val count = { q: MoveQuery -> moves.count { q.matches(it, env) } }
        check("Movimientos, Blanco", MoveQuery(), options(true, 5), count)
        // Lo aprende un Pokémon: lo aprende o no; y, de los que aprende, cada forma y "sin intercambios".
        for (name in listOf("Seismitoad", "Musharna", "Ferrothorn", "Garchomp")) {
            val mon = white.first { it.displayName == name && !it.isForm }.id
            check("Lo aprende $name", MoveQuery(learner = LearnerFilter(mon, learns = null)), flag("lo aprende") { q, b ->
                q.copy(learner = q.learner!!.copy(learns = b))
            }, count)
            val learns = MoveQuery(learner = LearnerFilter(mon, learns = true))
            val sub = pick<MonLearnWay, MoveQuery>("forma", MonLearnWay.entries, { it.name }) { q, p ->
                q.copy(learner = q.learner!!.copy(ways = p))
            } + flag("sin intercambios") { q, b -> q.copy(learner = q.learner!!.copy(inGame = b)) }
            check("Cómo lo aprende $name", learns, sub, count)
        }
    }

    @Test
    fun abilityFilters() {
        val typeKeys = dex.types.map { it.key }
        for ((where, load) in contexts) {
            val mons = load()
            val gen = mons.first().gen
            if (gen < 3) continue
            val hasGame = where == "Blanco" || where == "Perla"
            val index = AbilityIndex.build(dex, gen, mons, hasGame)
            val all = dex.abilitiesIn(gen)
            val options = buildList<Option<AbilityQuery>> {
                if (hasGame) addAll(pick("fase", Phase.entries, { it.name }) { q, p -> q.copy(phases = p) })
                addAll(pick("como", AbilitySlot.entries, { it.name }) { q, p -> q.copy(slots = p) })
                addAll(pick("tipo", typeKeys, { it }) { q, p -> q.copy(types = p) })
                addAll(flag("una familia") { q, b -> q.copy(oneFamily = b) })
                addAll(pick("qué hace", AbilityEffect.entries, { it.name }) { q, p -> q.copy(effects = p) })
                addAll(pick("generación", 3..5, { "$it" }) { q, p -> q.copy(gens = p) })
            }
            check("Habilidades, $where", AbilityQuery(), options) { q -> q.apply(all, index).size }
        }
    }

    @Test
    fun zoneFilters() {
        for (gameKey in listOf("white", "pearl")) {
            val mons = if (gameKey == "white") TestDex.white() else TestDex.pearl()
            val byId = mons.associateBy { it.id }
            val isWhite = gameKey == "white"
            val base = ZoneQuery(season = null)
            val views = Zones.views(dex.zones(gameKey), isWhite, base.moments(isWhite, 11), base.scenario(null)) { byId[it]?.evs }
            val nameOf: (Int) -> String = { byId[it]?.displayName ?: "?" }
            val someMon = views.flatMap { it.table.mons }.first()
            val options = buildList<Option<ZoneQuery>> {
                addAll(pick("forma", ZoneMethod.entries, { it.name }) { q, p -> q.copy(methods = p) })
                addAll(pick("EVs", 0..5, { "$it" }) { q, p -> q.copy(evs = p) })
                addAll(flag("se puede entrenar") { q, b -> q.copy(trainable = b) })
                add(Option("sale un Pokémon") { q, on -> q.copy(mon = someMon, monIn = on) })
            }
            check("Zonas, $gameKey", base, options) { q -> q.apply(views, null, nameOf).size }
            // Y con "Se puede entrenar" puesto (lo que se pone solo al pedir EVs).
            check("Zonas para entrenar, $gameKey", base.copy(trainable = true), options.filter { !it.name.startsWith("se puede") }) { q ->
                q.apply(views, null, nameOf).size
            }
        }
    }
}
