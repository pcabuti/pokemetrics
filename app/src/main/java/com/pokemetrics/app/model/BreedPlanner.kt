package com.pokemetrics.app.model

import com.pokemetrics.app.data.GameJson
import com.pokemetrics.app.data.HowJson as GameHow
import com.pokemetrics.app.data.Learnsets
import kotlin.math.ln
import kotlin.random.Random

/** Todo lo que necesita el plan. */
class PlanInput(
    val dex: Dex,
    val gameKey: String,
    val game: GameJson,
    /** Los Pokémon del juego (resueltos en su contexto). */
    val mons: List<Mon>,
    val learnsets: Learnsets?,
    val gameMoves: GameMoves?,
    val target: BreedTarget,
    val owned: List<OwnedMon>,
    /** Los objetos que tienes ([BreedItems]). */
    val items: Set<String>,
    /** Tus medallas (0-8, 9: historia acabada; null: no lo has dicho). */
    val badges: Int?,
    val times: BreedTimes,
    /** El mes (para la estación de Blanco). */
    val month: Int,
    /** Sin simulación ni "lo que cuesta cada cosa" (para pruebas rápidas). */
    val quick: Boolean = false,
    /** Los Caramelos Raros que tienes (null: no lo has dicho; se cuenta con los que hagan falta). */
    val candies: Int? = null,
    /** Si ya no hace falta (has vuelto a cambiar algo): el cálculo se para (0.21.6). */
    val cancelled: () -> Boolean = { false },
) {
    /** Lo mismo, con una forma de saber si ya no hace falta ([cancelled]). */
    fun copyWith(cancelled: () -> Boolean): PlanInput =
        PlanInput(dex, gameKey, game, mons, learnsets, gameMoves, target, owned, items, badges, times, month, quick, candies, cancelled)
}

/**
 * El plan más rápido para conseguir un Pokémon exacto (0.17.0). Junta:
 *
 * - de dónde sale cada padre: tuyo, o atrapado (la zona del juego con más
 *   probabilidad de que salga, con Gran Encanto para el sexo o Sincronía para
 *   la naturaleza si tienes un Pokémon así; las bolas que hacen falta, por su
 *   ratio de captura), o un padre de otra especie que sepa los movimientos
 *   huevo (y lo que tarda en aprenderlos);
 * - la Piedra Eterna (tuya o atrapando a quien la lleva) y Cuerpo Llama;
 * - la cría de IVs resuelta con [IvSolver] para cada pareja posible, con o
 *   sin Piedra Eterna, y tus objetos recios;
 * - y lo de después: evolucionarlo y enseñarle lo que no viene en el huevo.
 *
 * Elige lo que menos tarda de lo que ya puedes hacer (con tus medallas) y
 * enseña las demás formas y lo que te cuesta cada condición.
 */
object BreedPlanner {

    /** Quién lleva Piedra Eterna en el campo, por juego (Bulbapedia, "Everstone"). */
    private val WILD_EVERSTONE = mapOf(
        GameContext.WHITE to mapOf(524 to 0.5, 525 to 0.5, 75 to 0.05),
        GameContext.PEARL to mapOf(74 to 0.05, 75 to 0.05),
    )

    /** Los bebés que solo salen del huevo con un incienso (si no, sale la especie de después). */
    private val INCENSE = mapOf(
        298 to "Incienso Marino", 360 to "Incienso Suave", 406 to "Incienso Floral", 433 to "Incienso Puro",
        438 to "Incienso Roca", 439 to "Incienso Raro", 440 to "Incienso Duplo", 446 to "Incienso Lento",
        458 to "Incienso Acua",
    )

    private const val DITTO = 132
    private const val SYNCHRONIZE = 28
    private const val CUTE_CHARM = 56
    private val HATCH_HELPERS = setOf(49, 40) // Cuerpo Llama, Escudo Magma
    /** En el Metro Batalla todos están a nivel 50; se llega con Ciudad Mayólica (orden 135 en Blanco: 3 medallas). */
    private const val SUBWAY_LEVEL = 50
    private val SUBWAY_BADGES = Progress.badgesFor(Phase.PRE, 135) ?: 3

    private const val HALF_STEPS = "Con él en el equipo, los huevos nacen en la mitad de pasos."
    /** Ir a por algo que se consigue una vez (un regalo, un huevo, un intercambio, el encuentro único): supuesto. */
    private const val WHITE_FOREST = "Bosque Blanco"
    private const val ONE_OFF_TRIP = 180.0
    /** Reiniciar sin guardar y volver a hablarle al encuentro único (para que salga del sexo que hace falta). */
    private const val RESET_SECONDS = 60.0

    /**
     * Lo que solo se consigue una vez (0.21.7, suyo: "quiero criar a Volcarona y la app me dice que no encuentra cómo
     * conseguir los padres... ¿no te dan un Volcarona a nivel alto, y su larva en un huevo? ¿No puedo criar con eso? ¿O
     * con un Ditto?"): las zonas no lo tienen (no se repite), así que antes ningún padre salía de ahí.
     */
    private enum class OneOffWay { EGG, GIFT, STATIC, TRADE, FOSSIL }

    private fun oneOffWay(h: GameHow): OneOffWay? = when {
        h.gba != null -> null
        h.how.startsWith("Huevo de regalo") -> OneOffWay.EGG
        h.how.startsWith("Regalo") -> OneOffWay.GIFT
        h.how.startsWith("Encuentro único") -> OneOffWay.STATIC
        h.how.startsWith("Intercambio en el juego") -> OneOffWay.TRADE
        h.how.startsWith("Revivir fósil") -> OneOffWay.FOSSIL
        else -> null
    }

    private val STAT_NAMES = listOf("PS", "At", "Df", "AtE", "DfE", "Vel")

    /** Como los nombra el juez ("su potencial radica en..."). */
    private val LONG_STATS = listOf("PS", "Ataque", "Defensa", "Ataque Especial", "Defensa Especial", "Velocidad")

    private fun joinAnd(parts: List<String>): String = joinWords(parts, "y")

    /**
     * El plan (0.17.0). Pedir menos nunca puede hacerlo tardar más (0.21.4, suyo: "si le bajo los requisitos de 31 de
     * defensa especial a 30-31, me dice que tardo como 3 veces más... como muchísimo puedo quedarme igual"): en Blanco,
     * tras los créditos, el juez dice los 31 de una vez y un 30 solo se ve subiendo la cría. Así que, para cada stat que
     * pides con el 31 y algo más ("30-31"), se prueba también a ir solo a por el 31 (que es otra forma de hacerlo, y te
     * vale), y se queda la que menos tarda; si es esa, se dice arriba, con lo que tardarías contando el resto.
     */
    fun plan(input: PlanInput): BreedPlan {
        val narrow = narrowable(input)
        if (narrow.isEmpty()) return Planner(input).run()
        // Todos a la vez y, si son varios, cada uno solo.
        val variants = buildList {
            add(narrow)
            if (narrow.size >= 2) narrow.forEach { add(listOf(it)) }
        }
        // La base y las variantes, cada una en su hilo (0.21.6): no comparten nada que cambie, y así un plan con tres
        // stats "29-31" (cinco cálculos) tarda lo que el más largo y no lo que todos seguidos.
        val basePlanner = Planner(input)
        val varPlanners = variants.map { Planner(input.with(narrowed(input.target, it), quick = true)) }
        val results = runAll(listOf<() -> BreedPlan>({ basePlanner.run() }) + varPlanners.map { pl -> { pl.run() } })
        val base = results[0]
        val baseS = base.best?.takeIf { it.now }?.seconds ?: Double.MAX_VALUE
        var win = -1
        var winS = baseS
        for (k in variants.indices) {
            val sec = results[k + 1].best?.takeIf { it.now }?.seconds ?: continue
            if (sec < winS) {
                winS = sec
                win = k
            }
        }
        val chosen = variants.getOrNull(win)
        if (chosen == null || baseS == Double.MAX_VALUE || baseS - winS < maxOf(IvSolver.MIN_GAIN_SECONDS, IvSolver.MIN_GAIN_SHARE * baseS)) {
            return base
        }
        // La que gana, entera (con la simulación y lo que cuesta cada cosa), con lo que ya tiene calculado.
        val planner = Planner(input.with(narrowed(input.target, chosen), quick = input.quick), varPlanners[win].solvers)
        val out = planner.run()
        val best = out.best ?: return out
        val names = chosen.map { STAT_NAMES[it] }
        val asked = chosen.map { "${STAT_NAMES[it]} ${input.target.ivs[it].label}" }
        // Lo que no es el 31: "el 30", "del 25 al 30".
        val rest = chosen.map { s ->
            val r = input.target.ivs[s]
            val v = if (r.min >= 30) "el 30" else "del ${r.min} al 30"
            if (chosen.size == 1) v else "$v en ${STAT_NAMES[s]}"
        }
        val levels = chosen.mapNotNull { s -> planner.levelFor(s, input.target.ivs[s])?.let { "a nivel $it" + if (chosen.size == 1) "" else " para ${STAT_NAMES[s]}" } }
        // En el Metro Batalla (a nivel 50) se ve, si se puede ir; y es lo que se aconseja si es lo que menos cuesta.
        val seen = if (chosen.all { planner.subwayTells(it, range = input.target.ivs[it]) != null }) "subiendo cada cría de nivel o en el Metro Batalla (allí está a nivel 50)"
        else "subiendo cada cría de nivel"
        val subway = chosen.all { basePlanner.levelRead(it).subway }
        val note = "El plan va solo a por ${joinAnd(names.map { "$it 31" })} (pides ${joinAnd(asked)}): los 31 te los dice el juez de una vez, " +
            "y ${joinAnd(rest)} solo se ve $seen. Así acabas ≈ ${fmtSeconds(baseS - best.seconds)} antes " +
            "(≈ ${hours(best.seconds)}; contando ${joinAnd(rest)}, ≈ ${hours(baseS)}). " +
            "Si una sale con todo lo demás y el juez no nombra su ${joinAnd(names)}, " +
            (if (subway) "llévala al Metro Batalla" else "súbela${if (levels.isEmpty()) "" else " " + joinAnd(levels)}") +
            " antes de soltarla: ${if (chosen.size == 1) "con ${rest.single().removePrefix("el ")}" else "así"} también te vale."
        // Arriba del paso de la cría, resaltado (donde se mira); si no hay ese paso, en las notas.
        val breedAt = best.steps.indexOfFirst { it.kind == StepKind.BREED && it.alert == null }
        if (breedAt < 0) return out.copy(target = input.target, notes = listOf(note) + out.notes)
        val steps = best.steps.toMutableList().also { it[breedAt] = it[breedAt].copy(alert = note) }
        return out.copy(target = input.target, best = best.copy(steps = steps))
    }

    /**
     * Hace [tasks] a la vez, en hilos aparte (0.21.6), y devuelve lo de cada una en orden; si una falla (o se para porque
     * ya no hace falta), lo mismo aquí. Con un solo núcleo, una tras otra.
     */
    private fun <T> runAll(tasks: List<() -> T>): List<T> {
        val threads = minOf(tasks.size, maxOf(1, Runtime.getRuntime().availableProcessors() - 1))
        if (threads <= 1) return tasks.map { it() }
        val pool = java.util.concurrent.Executors.newFixedThreadPool(threads) { r ->
            Thread(r, "plan-de-cria").apply { isDaemon = true }
        }
        try {
            val futures = tasks.map { t -> pool.submit(java.util.concurrent.Callable { t() }) }
            return futures.map { f ->
                try {
                    f.get()
                } catch (e: java.util.concurrent.ExecutionException) {
                    throw e.cause ?: e
                }
            }
        } finally {
            pool.shutdownNow()
        }
    }

    /** Para comparar dos tiempos largos: en horas ("136 h"), no en días (que redondean los dos a lo mismo). */
    private fun hours(s: Double): String = if (s < 48 * 3600) fmtSeconds(s) else "${(s / 3600).toInt()} h"

    /** Los stats que pides con el 31 y algo más, que el juez no dice (en Blanco, tras los créditos). */
    private fun narrowable(input: PlanInput): List<Int> {
        if (input.gameKey != GameContext.WHITE || !(input.badges == null || input.badges >= Progress.FINISHED)) return emptyList()
        return input.target.ivs.indices.filter { s ->
            val r = input.target.ivs[s]
            !r.any && r.max >= 31 && r.min < 31 && IvDeduce.judgeTells(BooleanArray(32) { true }, r) == null
        }
    }

    private fun narrowed(t: BreedTarget, stats: List<Int>): BreedTarget =
        t.copy(ivs = t.ivs.mapIndexed { s, r -> if (s in stats) IvRange.PERFECT else r })

    private fun PlanInput.with(target: BreedTarget, quick: Boolean): PlanInput =
        PlanInput(dex, gameKey, game, mons, learnsets, gameMoves, target, owned, items, badges, times, month, quick, candies, cancelled)

    /**
     * [solvers]: los cálculos de la cría (por Piedra Eterna y Cuerpo Llama). Otro Planner con lo mismo que pides puede
     * pasarle los suyos (0.21.6: la variante que gana se rehace entera sin volver a calcularlos).
     */
    private class Planner(val input: PlanInput, val solvers: HashMap<Pair<Boolean, Boolean>, IvSolver> = HashMap()) {
        val dex = input.dex
        val t = input.times
        val target = input.target
        val byId = input.mons.associateBy { it.id }
        val species = input.mons.filter { !it.isForm }.associateBy { it.number }
        val breeding = input.gameMoves?.breeding ?: Breeding(input.mons, input.game.vg)
        val rules = BreedRules.of(input.game.gen)
        val isWhite = input.gameKey == GameContext.WHITE
        val problems = ArrayList<String>()
        val notes = ArrayList<String>()
        /** Lo que falta saber de lo tuyo (0.18.1). */
        val asks = ArrayList<PlanAsk>()
        /** Lo tuyo que el plan no usa, y por qué (0.18.1). */
        val unused = ArrayList<String>()
        /** Lo tuyo que ya no puede aprender algo que pides (solo lo aprende una etapa anterior). */
        val tooLate = ArrayList<String>()
        val natureRate = if (target.natures.isEmpty()) 1.0 else target.natures.size / 25.0
        val statIdx = (0 until 6).filter { !target.ivs[it].any }.toIntArray()
        val q = DoubleArray(statIdx.size) { target.ivs[statIdx[it]].chance }

        val views: List<ZoneView> = run {
            val moments = if (isWhite) listOf(Season.ofMonth(input.month).key) else Zones.moments(false)
            val national = input.badges == null || input.badges >= Progress.FINISHED
            val plain = Zones.views(dex.zones(input.gameKey), isWhite, moments, ZoneScenario(national = national)) { byId[it]?.evs }
            // En Perla, con el Pokéradar (tras la Nacional) salen otros (Ditto, por ejemplo: sin él no hay ninguno). Solo
            // las tablas que cambian, y desde que se tiene (0.21.7).
            val radar = if (isWhite) emptyList() else {
                val seen = plain.map { Triple(it.index, it.method, it.table) }.toHashSet()
                Zones.views(dex.zones(input.gameKey), false, moments, ZoneScenario(national = true, radar = true)) { byId[it]?.evs }
                    .filter { Triple(it.index, it.method, it.table) !in seen }
                    .map { it.copy(radar = true, order = maxOf(it.order, Zones.POST)) }
            }
            (plain + radar).filter { it.method != ZoneMethod.HONEY_TREE && !it.zone.safari }
        }

        fun reachable(order: Int): Boolean = Zones.reachable(order, input.badges)

        // Ayudantes de tu equipo.
        val syncLead: OwnedMon? = input.owned.firstOrNull { it.ability == SYNCHRONIZE && it.nature != null && it.nature in target.natures }
        fun cuteCharmLead(want: Char): OwnedMon? =
            input.owned.firstOrNull { it.ability == CUTE_CHARM && it.gender != null && it.gender != want && it.gender != 'N' }
        val hatchHelper: OwnedMon? = input.owned.firstOrNull { it.ability in HATCH_HELPERS }

        // ---------- Captura ----------

        /** Una forma de atrapar algo: dónde, con qué probabilidad y cuánto tarda (esperado). */
        inner class Catch(
            val view: ZoneView,
            val mon: Mon,
            val visible: Double,
            val after: Double,
            val level: Int,
            val lead: String?,
            /** El nivel más alto al que sale (el más bajo es [level]). */
            val levelHi: Int = level,
        ) {
            /** Las capturas esperadas hasta la buena. */
            val catches: Double get() = 1 / after
            val encounters: Double get() = catches / visible
            val balls: Double get() = 1 / rules.catchChance(mon.speciesEntry.cr)
            val seconds: Double get() = encounters * t.encounterSeconds + catches * (t.catchSeconds + balls * t.ballSeconds)
            val now: Boolean get() = reachable(view.order)
            val where: String
                get() = buildString {
                    append(view.zone.title)
                    if (view.method != ZoneMethod.WALK) append(" (").append(view.method.label.lowercase()).append(")")
                    if (view.radar) append(", con el Pokéradar")
                    view.momentLabel?.let { append(", ").append(it) }
                }
        }

        /**
         * Lo mejor para atrapar uno de [ids] con [visible] (lo que se ve en el combate: el sexo) y [after]
         * (lo que se ve al atraparlo: naturaleza, habilidad, objeto). Primero lo que ya se puede; si no, lo de
         * después. [leveled]: Pokémon que, atrapados, aún hay que subir de nivel (segundos de más por nivel).
         */
        fun bestCatch(
            ids: Set<Int>,
            visible: (Mon) -> Double,
            after: (Mon) -> Double,
            lead: String? = null,
            extra: (Mon, Int) -> Double = { _, _ -> 0.0 },
        ): Catch? {
            var best: Catch? = null
            var bestScore = Double.MAX_VALUE
            for (v in views) {
                // Por zona: la suma de lo que vale, y el que más pesa.
                var pv = 0.0
                var pa = 0.0
                var top: Mon? = null
                var topW = 0.0
                var lvl = 0
                var lvlHi = 0
                for (e in v.table.encounters) {
                    if (e.mon !in ids) continue
                    val m = byId[e.mon] ?: continue
                    val vis = visible(m) * e.pct / 100.0
                    if (vis <= 0) continue
                    val w = vis * after(m)
                    pv += vis
                    pa += w
                    if (w > topW) {
                        topW = w
                        top = m
                        lvl = e.lo
                        lvlHi = e.hi
                    }
                }
                val mon = top ?: continue
                if (pa <= 0) continue
                val c = Catch(v, mon, pv, pa / pv, lvl, lead, maxOf(lvl, lvlHi))
                val secs = c.seconds + extra(mon, lvl)
                // Lo que se puede ya va antes que lo de después.
                val score = secs + if (c.now) 0.0 else 1e12
                if (score < bestScore) {
                    bestScore = score
                    best = c
                }
            }
            return best
        }

        // ---------- Lo que quieres ----------

        val targetMon: Mon? = byId[target.mon]
        val eggMon: Mon? = targetMon?.let { eggSpeciesOf(it) }

        fun eggSpeciesOf(m: Mon): Mon? {
            val root = species[breeding.root(m.number)] ?: return null
            if (root.number in INCENSE && m.number != root.number) {
                return root.next.firstOrNull()?.let { species[it] }
            }
            return root
        }

        val family: List<Mon> = eggMon?.let { breeding.family(it.number) }.orEmpty()
        val mothers: List<Mon> = eggMon?.let { breeding.mothers(it) }.orEmpty()
        val genderless: Boolean = eggMon?.genderRate == -1
        val femaleChance: Double = eggMon?.let { rules.femaleChance(it.genderRate) } ?: 0.0

        fun abilityChance(): Double {
            val m = targetMon ?: return 1.0
            val want = target.ability ?: return 1.0
            val std = m.abilities.filter { !it.hidden }.map { it.id }.distinct()
            return when {
                want !in std -> 0.0
                std.size <= 1 -> 1.0
                else -> 0.5
            }
        }

        // ---------- Movimientos ----------

        /** Los movimientos que tienen que venir en el huevo (el padre los sabe). */
        val eggMoves = ArrayList<Int>()
        val later = ArrayList<PlanStep>()
        /** Cómo puede tener cada movimiento que pides (las de [sortMoves]). */
        var targetRoutes: Map<Int, List<MonRoute>> = emptyMap()

        fun sortMoves() {
            val m = targetMon ?: return
            val ls = input.learnsets ?: return
            val gm = input.gameMoves ?: return
            if (target.moves.isEmpty()) return
            val routes = MonLearn.routesOf(m, species, ls, input.game.vg, dex, gm)
            targetRoutes = routes
            for (move in target.moves) {
                val r = routes[move].orEmpty().firstOrNull { it.inGame }
                val name = dex.moveName(move)
                if (r == null) {
                    problems += "$name: ${m.name} no lo puede tener en ${input.game.n} (sin intercambios ni eventos)."
                    continue
                }
                when (r.way) {
                    MonLearnWay.EGG -> eggMoves += move
                    else -> later += teachStep(move, name, r)
                }
            }
        }

        fun teachStep(move: Int, name: String, r: MonRoute): PlanStep {
            val how = when (r.way) {
                MonLearnWay.LEVEL -> r.level?.let { "Lo aprende al nivel $it." } ?: "Lo aprende al cambiar de forma."
                MonLearnWay.MACHINE -> listOfNotNull(r.machine, r.source?.where).joinToString(": ").ifEmpty { "Con su MT/MO" } + "."
                MonLearnWay.TUTOR -> "Con el tutor" + (r.source?.where?.let { " ($it)" } ?: "") + "."
                MonLearnWay.PREVO -> "Antes de evolucionar: " + (r.via?.name ?: "su preevolución") + " lo aprende " +
                    when (r.viaWay) {
                        LearnWay.LEVEL -> r.level?.let { "al nivel $it" } ?: "al cambiar de forma"
                        LearnWay.MACHINE -> "con la ${r.machine ?: "MT"}"
                        LearnWay.TUTOR -> "con el tutor"
                        else -> "por cría"
                    } + "."
                MonLearnWay.EGG -> "Por huevo."
            }
            val lines = listOfNotNull(how, if (input.game.gen <= 4 && r.way == MonLearnWay.MACHINE) "En Perla la MT se gasta al usarla." else null)
            return PlanStep(StepKind.TEACH, "Enséñale $name", lines, mon = target.mon, access = r.access?.takeIf { !it.reachable(input.badges ?: Progress.FINISHED) }?.label)
        }

        fun evolveSteps(from: Mon? = eggMon): List<PlanStep> {
            val m = targetMon ?: return emptyList()
            val egg = from ?: return emptyList()
            if (m.number == egg.number) return emptyList()
            val chain = ArrayList<Mon>()
            var cur: Mon? = m
            var guard = 0
            while (cur != null && cur.number != egg.number && guard++ < 4) {
                chain.add(0, cur)
                cur = cur.pre?.let { species[it] }
            }
            return chain.map { s ->
                val how = s.incoming.joinToString(" o ") { it.text }
                PlanStep(StepKind.EVOLVE, "Evoluciónalo a ${s.name}", listOfNotNull(how.ifEmpty { null }), mon = s.id)
            }
        }

        // ---------- Los padres ----------

        /** Un padre posible: tuyo o por conseguir, con lo que cuesta. */
        inner class Parent(
            val label: String,
            val slot: SlotInfo,
            val steps: List<PlanStep>,
            val seconds: Double,
            /** Desde cuándo (orden de la aventura). */
            val order: Int,
            /** Sus stats buenos (bits de [statIdx]) si se saben; null: al azar. */
            val mask: Int?,
            /** Probabilidad de que su naturaleza valga. */
            val natOk: Double,
            /** Hay que mirarle los IV. */
            val needsCheck: Boolean,
            val owned: OwnedMon?,
            /** Sabe los movimientos huevo. */
            val mover: Boolean,
            /** Sin [mask], lo que se sabe: por stat que pides, la probabilidad de que valga (null: al azar). */
            val probs: DoubleArray? = null,
            /**
             * 0.19.2: lo que se sabe, por estado (máscara × 2 + naturaleza buena): el de un salvaje ya escogido con una
             * regla ([picky]). Manda sobre [mask], [probs] y [natOk]. Va con los stats de [statIdx].
             */
            val dist: DoubleArray? = null,
            /** 0.19.2: un salvaje que se puede escoger al atraparlo (lo que cuesta cada uno). */
            val wild: Wild? = null,
            /** Se escoge al atraparlo (no vale el primero). */
            val picky: Boolean = false,
            /**
             * 0.21.7: uno que se consigue una vez y sale macho o hembra al azar (el huevo de regalo): con un Ditto vale lo
             * que salga ([anySex]); con otra pareja, solo si sale de [onlyIf] (y el plan lo dice).
             */
            val anySex: Boolean = false,
            val onlyIf: Char? = null,
            /** De dónde sale, si solo hay uno (no puede ser a la vez madre y padre). */
            val source: String? = null,
        ) {
            fun copy(
                label: String = this.label,
                steps: List<PlanStep> = this.steps,
                seconds: Double = this.seconds,
                natOk: Double = this.natOk,
                needsCheck: Boolean = this.needsCheck,
                mask: Int? = this.mask,
                probs: DoubleArray? = this.probs,
                dist: DoubleArray? = this.dist,
                picky: Boolean = this.picky,
            ) = Parent(label, slot, steps, seconds, order, mask, natOk, needsCheck, owned, mover, probs, dist, wild, picky, anySex, onlyIf, source)
        }

        /**
         * Un salvaje por atrapar (0.19.2): [c], dónde y lo que cuesta cada uno que se atrapa con el sexo que hace
         * falta; [fixed], lo que no depende de cuántos (subirlo de nivel, el Recordador); [natPrior], la probabilidad
         * de que su naturaleza valga; su paso ([step], tal cual con el primero que salga) con las frases de antes y
         * después de las capturas.
         */
        inner class Wild(
            val c: Catch,
            val fixed: Double,
            val natPrior: Double,
            val fem: Boolean,
            val before: List<String>,
            val after: List<String>,
            val step: PlanStep,
        ) {
            val perCandidate: Double get() = c.seconds
        }

        /** Lo que se sabe de sus IV, por stat: los exactos o entre qué valores (0.18.2). */
        fun rangesOf(o: OwnedMon): List<IntRange>? = o.ivs?.map { it..it } ?: o.ivRanges

        /** Por stat que pides, la probabilidad de que el suyo valga (1 o 0 si se sabe); null: no se sabe nada. */
        fun goodProbs(o: OwnedMon): DoubleArray? {
            val r = rangesOf(o) ?: return null
            if (statIdx.all { r[it].first <= 0 && r[it].last >= 31 }) return null
            return DoubleArray(statIdx.size) { j ->
                val s = statIdx[j]
                val acc = target.ivs[s]
                val known = r[s]
                val n = (minOf(known.last, acc.max) - maxOf(known.first, acc.min) + 1).coerceAtLeast(0)
                n.toDouble() / (known.last - known.first + 1)
            }
        }

        /** Los stats que valen, si se sabe de todos. */
        fun maskOfProbs(probs: DoubleArray?): Int? {
            if (probs == null || probs.any { it > 0.0 && it < 1.0 }) return null
            var mask = 0
            for (j in probs.indices) if (probs[j] >= 1.0) mask = mask or (1 shl j)
            return mask
        }

        fun ownedParent(o: OwnedMon, kind: SlotKind, mover: Boolean): Parent {
            val natOk = when {
                target.natures.isEmpty() -> 1.0
                o.nature == null -> natureRate
                o.nature in target.natures -> 1.0
                else -> 0.0
            }
            val sex = when (kind) {
                SlotKind.FEMALE -> " ♀"
                SlotKind.MALE -> " ♂"
                else -> ""
            }
            val label = "tu ${o.label}$sex" + (o.nature?.let { " (${it.label})" } ?: "")
            val probs = goodProbs(o)
            val mask = maskOfProbs(probs)
            val lines = buildList {
                if (mask == null && statIdx.isNotEmpty()) add("No sé sus IV: cuando los sepas, ponlos en Tus Pokémon.")
                if (o.otherOt) add("De otro entrenador: hay más huevos.")
            }
            return Parent(
                label = label,
                slot = SlotInfo(kind, if (kind == SlotKind.DITTO) DITTO else o.mon.number, o.otherOt),
                steps = listOf(PlanStep(StepKind.HAVE, "Ya tienes ${label.removePrefix("tu ")}", lines, mon = o.mon.id)),
                seconds = if (mask == null && statIdx.isNotEmpty()) t.checkSeconds.toDouble() else 0.0,
                order = 0,
                mask = mask,
                natOk = natOk,
                needsCheck = mask == null && statIdx.isNotEmpty(),
                owned = o,
                mover = mover,
                probs = probs,
            )
        }

        /**
         * Atrapar uno: hembra/macho de la familia o Ditto. Qué buscarle (IV, naturaleza) lo decide luego [select] con
         * la pareja (0.19.2); [sync]: con tu Pokémon con Sincronía delante (la mitad salen con su naturaleza).
         */
        fun wildParent(ids: Set<Int>, kind: SlotKind, sync: Boolean): Parent? {
            val syncMon = if (sync) syncLead?.takeIf { target.natures.isNotEmpty() } ?: return null else null
            val sexOf: (Mon) -> Double = { m ->
                val pf = rules.femaleChance(m.genderRate)
                when (kind) {
                    SlotKind.FEMALE -> pf
                    SlotKind.MALE -> if (m.genderRate == -1) 0.0 else 1 - pf
                    else -> 1.0
                }
            }
            val plain = bestCatch(ids, sexOf, { 1.0 }, syncMon?.let { "Con tu ${it.label} (Sincronía) delante: la mitad salen ${it.nature!!.label}." })
            // Con Gran Encanto delante (no a la vez que Sincronía).
            val want = when (kind) {
                SlotKind.FEMALE -> 'F'
                SlotKind.MALE -> 'M'
                else -> null
            }
            val charm = if (syncMon == null) want?.let(::cuteCharmLead) else null
            val charmed = if (charm != null) {
                val vis: (Mon) -> Double = { m ->
                    val base = sexOf(m)
                    if (m.genderRate in 1..7) 2 / 3.0 + base / 3 else base
                }
                bestCatch(ids, vis, { 1.0 }, "Con tu ${charm.label} (Gran Encanto) delante.")
            } else null
            val c = listOfNotNull(plain, charmed).minByOrNull { it.seconds + if (it.now) 0.0 else 1e12 } ?: return null
            val sex = when (kind) {
                SlotKind.FEMALE -> " ♀"
                SlotKind.MALE -> " ♂"
                else -> ""
            }
            val what = "un ${c.mon.name}$sex"
            val slotPct = c.view.table.encounters.filter { it.mon in ids }.sumOf { it.pct }
            val before = buildList {
                add("${c.where}: sale el ${pctText(slotPct.toDouble())} de las veces.")
                if (kind == SlotKind.FEMALE || kind == SlotKind.MALE) {
                    add("${if (kind == SlotKind.FEMALE) "Hembra" else "Macho"}, el ${pctText(c.visible / (slotPct / 100.0) * 100)}.")
                }
                c.lead?.let { add(it) }
            }
            val step = PlanStep(StepKind.CATCH, "Atrapa $what", before + catchLine(c), c.seconds, mon = c.mon.id, zone = c.view.index,
                access = if (c.now) null else Zones.accessLabel(c.view.order))
            val natPrior = when {
                target.natures.isEmpty() -> 1.0
                syncMon != null -> 0.5 + 0.5 * natureRate
                else -> natureRate
            }
            return Parent(
                label = what + if (syncMon != null) " (con Sincronía)" else "",
                slot = SlotInfo(kind, if (kind == SlotKind.DITTO) DITTO else c.mon.number, false),
                steps = listOf(step),
                seconds = c.seconds + if (statIdx.isNotEmpty()) t.checkSeconds else 0,
                order = c.view.order,
                mask = null,
                natOk = natPrior,
                needsCheck = statIdx.isNotEmpty(),
                owned = null,
                mover = false,
                wild = Wild(c, 0.0, natPrior, kind == SlotKind.FEMALE, before, emptyList(), step),
            )
        }

        /** "Unos 6 combates y 1 captura (con una Ultra Ball)." */
        fun catchLine(c: Catch): String {
            val caps = about(c.catches, "captura", "capturas", true)
            val balls = if (c.catches < 1.5) ballsText(c.balls) else ballsText(c.balls).removePrefix("con ") + " cada una"
            return "${about(c.encounters, "combate", "combates", false).cap()} y $caps ($balls)."
        }

        /** Las naturalezas que pides, para una ficha: "Plácida", "Plácida o Mansa", "Naturaleza buena". */
        fun shortNatures(): String {
            val n = target.natures.sortedBy { it.ordinal }.map { it.label }
            return if (n.size <= 2) n.joinToString(" o ") else "Naturaleza buena"
        }

        fun joinNatures(): String {
            val n = target.natures.sortedBy { it.ordinal }.map { it.label }
            return if (n.size <= 3) n.joinToString(" o ") else n.take(2).joinToString(", ") + " u otra que vale"
        }

        // ---------- El padre de los movimientos huevo ----------

        val eggMoveNames: String get() = eggMoves.joinToString(" y ") { dex.moveName(it) }

        /** Una línea de cómo aprende un padre un movimiento (nivel, MT o tutor). */
        fun learnLine(move: Int, r: MoveRoute): String {
            val mv = dex.moveName(move)
            return when (r.way) {
                LearnWay.LEVEL -> "$mv: lo aprende al nivel ${r.level}."
                LearnWay.MACHINE -> "$mv: con la ${r.source?.key ?: "MT"}" + (r.source?.where?.let { " ($it)" } ?: "") + "."
                LearnWay.TUTOR -> "$mv: con el tutor" + (r.source?.where?.let { " ($it)" } ?: "") + "."
                LearnWay.EGG -> "$mv: por cría."
            }
        }

        /**
         * Un macho tuyo que aún no sabe todos los movimientos huevo pero los puede aprender (nivel, MT o tutor):
         * se le enseñan y es el padre, en vez de buscar otro (0.18.1).
         */
        fun teachOwnedFather(o: OwnedMon): Parent? {
            val gm = input.gameMoves ?: return null
            val missing = eggMoves.filter { it !in o.moves }
            val routes = missing.map { mv -> gm.fatherHow[mv]?.get(o.mon.id) ?: return null }
            if (routes.any { it.way == LearnWay.EGG }) return null
            // Ya es tuyo: cuenta solo cuándo se tiene la MT o el tutor, no cuándo sale su especie.
            val access = routes.map { r -> if (r.way == LearnWay.LEVEL) Access(Phase.PRE, 0) else r.source?.let(Access::of) ?: Access.NONE }
            if (access.any { !it.obtainable }) return null
            val base = ownedParent(o, SlotKind.MALE, mover = true)
            val needLevel = routes.mapNotNull { if (it.way == LearnWay.LEVEL) it.level else null }.maxOrNull()
            val lines = buildList {
                missing.forEachIndexed { i, mv -> add(learnLine(mv, routes[i])) }
                if (needLevel != null) add("Si ya pasó de ese nivel sin aprenderlo, el Recordador de Movimientos se lo enseña.")
            }
            val order = access.maxOf { it.order ?: 0 }
            val names = missing.joinToString(" y ") { dex.moveName(it) }
            val teach = PlanStep(StepKind.TEACH, "Enséñale $names a tu ${o.label}", lines, mon = o.mon.id,
                access = if (reachable(order)) null else Zones.accessLabel(order), buildId = o.buildId, moves = missing)
            return Parent(base.label, base.slot, base.steps + teach, base.seconds, order, base.mask, base.natOk, base.needsCheck, o, mover = true, probs = base.probs)
        }

        /**
         * Los de la familia que solo se consiguen una vez (0.21.7): el huevo de regalo (Larvesta, en la Ruta 18), el
         * regalo, el encuentro único (el Volcarona del Castillo Ancestral), el intercambio del juego o el fósil.
         * Del encuentro único se escoge el sexo (se guarda delante y, si no, se reinicia); de lo demás, el sexo sale al
         * azar: con un Ditto vale cualquiera ([Parent.anySex]) y, con otra pareja, solo si sale del que hace falta
         * ([Parent.onlyIf]). Lo que ya tienes de esa especie no se vuelve a pedir (no se repite).
         */
        fun oneOffParents(ids: Set<Int>, motherIds: Set<Int>, maleIds: Set<Int>, needMoves: Boolean): Pair<List<Parent>, List<Parent>> {
            val fs = ArrayList<Parent>()
            val ms = ArrayList<Parent>()
            val natPrior = if (target.natures.isEmpty()) 1.0 else natureRate
            val check = if (statIdx.isNotEmpty()) t.checkSeconds.toDouble() else 0.0
            for (id in ids) {
                val m = byId[id] ?: continue
                if (!breeding.breedable(m)) continue
                val av = m.availability ?: continue
                if (!av.obtainable) continue
                if (input.owned.any { it.mon.number == m.number }) continue
                val (h, way) = av.how.firstNotNullOfOrNull { h -> oneOffWay(h)?.let { h to it } } ?: continue
                val order = if (h.post) maxOf(av.order ?: 0, Zones.POST) else av.order ?: 0
                val access = if (reachable(order)) null else Zones.accessLabel(order)
                val source = "${m.number}:${h.where}"
                val fixed = breeding.onlySex(m) ?: when (m.genderRate) {
                    -1 -> 'N'
                    0 -> 'M'
                    8 -> 'F'
                    else -> null
                }
                val pf = rules.femaleChance(m.genderRate)
                val hatch = if (way == OneOffWay.EGG) rules.hatchSteps(m.speciesEntry.hc, hatchHelper != null) / t.bikeStepsPerSecond else 0.0
                val balls = 1 / rules.catchChance(m.speciesEntry.cr)
                val catchCost = if (way == OneOffWay.STATIC) t.catchSeconds + balls * t.ballSeconds else 0.0
                val have = "Si ya lo tienes, apúntalo en Tus Pokémon con su sexo («Ya lo tengo»): el plan cuenta con él."

                fun parent(kind: SlotKind, sex: Char?, any: Boolean, onlyIf: Char?, resets: Double): Parent {
                    val symbol = when (sex) {
                        'F' -> " ♀"
                        'M' -> " ♂"
                        else -> ""
                    }
                    val place = dePlace(h.where)
                    val what = when (way) {
                        OneOffWay.EGG -> "el ${m.name}$symbol del huevo $place"
                        OneOffWay.GIFT -> "el ${m.name}$symbol de regalo $place"
                        OneOffWay.STATIC -> "el ${m.name}$symbol $place"
                        OneOffWay.TRADE -> "el ${m.name}$symbol del intercambio $place"
                        OneOffWay.FOSSIL -> "un ${m.name}$symbol de fósil"
                    }
                    val title = when (way) {
                        OneOffWay.EGG -> "Consigue el huevo de ${m.name}"
                        OneOffWay.GIFT -> "Consigue el ${m.name} de regalo"
                        OneOffWay.STATIC -> "Atrapa el ${m.name}$symbol $place"
                        OneOffWay.TRADE -> "Consigue el ${m.name}$symbol del intercambio"
                        OneOffWay.FOSSIL -> "Revive un fósil de ${m.name}"
                    }
                    val sexText = if (sex == 'F') "hembra" else "macho"
                    val lines = buildList {
                        add(
                            when (way) {
                                OneOffWay.EGG -> "${h.where}: te lo regalan (solo hay uno; con un hueco libre en el equipo)."
                                OneOffWay.GIFT -> "${h.where}: te lo regalan (solo hay uno)."
                                OneOffWay.STATIC -> "${h.where}, ${h.lv}: solo hay uno. Guarda antes de hablarle."
                                OneOffWay.TRADE -> "${h.where}: te lo dan a cambio de otro (solo una vez)."
                                OneOffWay.FOSSIL -> "${h.where}."
                            },
                        )
                        h.note?.let { add(it.trimEnd('.') + ".") }
                        if (way == OneOffWay.EGG) add("Nace tras ${rules.hatchSteps(m.speciesEntry.hc, hatchHelper != null)} pasos (≈ ${fmtSeconds(hatch)} en bici).")
                        if (way == OneOffWay.STATIC && resets > 0) {
                            add("Si no sale $sexText (lo ves al empezar el combate), reinicia sin guardar y vuelve a hablarle: unas ${String.format(java.util.Locale("es", "ES"), "%.0f", resets + 1)} veces.")
                        }
                        if (way == OneOffWay.STATIC) add("Atrápalo ${ballsText(balls)}" + (if (balls > 1.5) " (de media)" else "") + ".")
                        if (any) {
                            val likely = if (kind == SlotKind.MALE) "macho" else "hembra"
                            val other = if (kind == SlotKind.MALE) "hembra" else "macho"
                            add(
                                "Macho o hembra, da igual: con un Ditto vale lo que salga. El plan cuenta con que es $likely" +
                                    (if (kotlin.math.abs(pf - 0.5) < 0.05) "" else " (lo más probable)") + "; si sale $other, apúntalo con su sexo y el plan se ajusta.",
                            )
                        }
                        if (sex != null && way == OneOffWay.TRADE && fixed == sex) add("Siempre es $sexText.")
                        add(have)
                    }
                    val stepSecs = ONE_OFF_TRIP + hatch + catchCost + resets * RESET_SECONDS
                    val alert = if (onlyIf != null) {
                        "Solo si sale $sexText (${pctText((if (onlyIf == 'F') pf else 1 - pf) * 100)} de las veces). Si sale " +
                            (if (onlyIf == 'F') "macho" else "hembra") + ", apúntalo en Tus Pokémon con su sexo: el plan buscará otra pareja (un Ditto, por ejemplo)."
                    } else null
                    val step = PlanStep(StepKind.CATCH, title, lines, stepSecs, mon = m.id, access = access, alert = alert)
                    return Parent(
                        label = what + if (onlyIf != null) ", si sale $sexText" else "",
                        slot = SlotInfo(kind, m.number, false),
                        steps = listOf(step),
                        seconds = stepSecs + check,
                        order = order,
                        mask = null,
                        natOk = natPrior,
                        needsCheck = statIdx.isNotEmpty(),
                        owned = null,
                        mover = false,
                        anySex = any,
                        onlyIf = onlyIf,
                        source = source,
                    )
                }

                /** El de cualquier sexo (con Ditto), en el sitio del sexo más probable: (¿del lado de la madre?, él). */
                fun anyParent(): Pair<Boolean, Parent>? = when {
                    pf >= 0.5 && id in motherIds -> true to parent(SlotKind.FEMALE, null, true, null, 0.0)
                    id in maleIds -> false to parent(SlotKind.MALE, null, true, null, 0.0)
                    id in motherIds -> true to parent(SlotKind.FEMALE, null, true, null, 0.0)
                    else -> null
                }

                when {
                    fixed == 'N' -> fs += parent(SlotKind.GENDERLESS, null, false, null, 0.0)
                    fixed == 'F' -> if (id in motherIds) fs += parent(SlotKind.FEMALE, 'F', false, null, 0.0)
                    fixed == 'M' -> if (id in maleIds && !needMoves) ms += parent(SlotKind.MALE, 'M', false, null, 0.0)
                    // Del encuentro único se escoge el sexo, reiniciando (con un Ditto, da igual: vale el primero).
                    way == OneOffWay.STATIC -> {
                        if (!needMoves) anyParent()?.let { (k, par) -> if (k) fs += par else ms += par }
                        if (id in motherIds && pf > 0) fs += parent(SlotKind.FEMALE, 'F', false, null, 1 / pf - 1)
                        if (id in maleIds && !needMoves && pf < 1) ms += parent(SlotKind.MALE, 'M', false, null, 1 / (1 - pf) - 1)
                    }
                    else -> {
                        if (!needMoves) anyParent()?.let { (k, par) -> if (k) fs += par else ms += par }
                        if (id in motherIds) fs += parent(SlotKind.FEMALE, 'F', false, 'F', 0.0)
                        if (id in maleIds && !needMoves) ms += parent(SlotKind.MALE, 'M', false, 'M', 0.0)
                    }
                }
            }
            return fs to ms
        }

        /** El padre de otra especie (o de la familia) que sabe todos los movimientos huevo. */
        fun moverParents(): List<Parent> {
            if (eggMoves.isEmpty()) return emptyList()
            val egg = eggMon ?: return emptyList()
            val groups = mothers.flatMap { breeding.eggGroups(it) }.toSet()
            val out = ArrayList<Parent>()
            // Tuyos: machos compatibles que ya los saben.
            for (o in input.owned) {
                val g = o.gender ?: if (o.mon.genderRate == 0) 'M' else null
                if (g != 'M') continue
                if (!breeding.breedable(o.mon) || breeding.eggGroups(o.mon).none { it in groups }) continue
                if (o.moves.containsAll(eggMoves)) out += ownedParent(o, SlotKind.MALE, mover = true)
                else teachOwnedFather(o)?.let { out += it }
            }
            val gm = input.gameMoves ?: return out
            // Los que se pueden conseguir y saben todos (sin cadenas de varias crías).
            val sets = eggMoves.map { gm.fatherHow[it].orEmpty() }
            val common = sets.map { it.keys }.reduce { a, b -> a intersect b }
            val found = ArrayList<Parent>()
            for (fid in common) {
                val f = byId[fid] ?: continue
                if (!breeding.breedable(f) || !breeding.canBeMale(f) || breeding.eggGroups(f).none { it in groups }) continue
                val routes = eggMoves.map { gm.fatherHow[it]!![fid]!! }
                if (routes.any { !it.access.obtainable }) continue
                val chained = routes.filter { it.way == LearnWay.EGG }
                if (chained.size > 1 || (chained.isNotEmpty() && eggMoves.size > 1)) continue
                val p = if (chained.isEmpty()) directFather(f, routes) else chainFather(f, routes.single(), egg)
                if (p != null) found += p
            }
            val ranked = found.sortedBy(::score).distinctBy { breeding.root(it.slot.species) }
            ranked.firstOrNull()?.let { out += whyFather(it, ranked.drop(1), groups, gm, egg) }
            return out
        }

        /**
         * Por qué este padre y no otro (0.19.2: "la app me dice que lo aprende con un Cottonee, pero la sección de
         * crianza me dice que con Sunkern"): el que menos tarda ahora de los que pueden pasarlo; los siguientes, con
         * lo que tardarías de más; y el de la ficha (el que antes se tiene), si es otro, por qué no.
         */
        fun whyFather(best: Parent, others: List<Parent>, groups: Set<String>, gm: GameMoves, egg: Mon): Parent {
            fun nameOf(p: Parent) = species[p.slot.species]?.name ?: p.label
            val name = nameOf(best)
            val groupText = groups.map { dex.eggGroupName(it) }.sorted().joinToString(" o ")
            val fiche = if (eggMoves.size == 1) gm.egg[eggMoves[0]]?.get(egg.id)?.father else null
            val ficheNote = " (el de la ficha)"
            val lines = ArrayList<String>()
            lines += "Por qué $name: de los que pueden pasarlo a ${egg.name} (grupo huevo $groupText), el que menos tarda " +
                (if (reachable(best.order)) "ahora." else "en cuanto llegues.")
            val shown = others.take(3)
            if (shown.isNotEmpty()) {
                lines += "Otros: " + shown.joinToString(", ") { p ->
                    val tag = if (fiche != null && breeding.root(fiche.number) == breeding.root(p.slot.species)) ficheNote else ""
                    val diff = p.seconds - best.seconds
                    "${nameOf(p)}$tag (" + when {
                        !reachable(p.order) -> Zones.accessLabel(p.order).replaceFirstChar { it.lowercase() }
                        diff < 60 -> "casi igual"
                        else -> "≈ ${fmtSeconds(diff)} más"
                    } + ")"
                } + "."
            }
            if (fiche != null && breeding.root(fiche.number) != breeding.root(best.slot.species) &&
                shown.none { breeding.root(it.slot.species) == breeding.root(fiche.number) }
            ) {
                val how = gm.fatherHow[eggMoves[0]]?.get(fiche.id)
                val evaluated = others.firstOrNull { breeding.root(it.slot.species) == breeding.root(fiche.number) }
                lines += when {
                    how?.bredMale == true -> "${fiche.name}$ficheNote es el que antes se tiene, pero solo llega hembra" +
                        (breeding.onlySexWhere(fiche)?.let { " ($it)" } ?: "") + ": un macho habría que criarlo antes."
                    evaluated != null -> "${fiche.name}$ficheNote: ≈ ${fmtSeconds(maxOf(60.0, evaluated.seconds - best.seconds))} más."
                    else -> "${fiche.name}$ficheNote es el que antes se tiene, pero no sale para atraparlo" +
                        (fiche.availability?.how?.firstOrNull()?.let { " (llega: ${it.how.lowercase()}, ${it.where})" } ?: "") + "."
                }
            }
            val last = best.steps.last()
            return best.copy(steps = best.steps.dropLast(1) + last.copy(lines = last.lines + lines))
        }

        fun score(p: Parent): Double = p.seconds + if (reachable(p.order)) 0.0 else 1e12

        /** Lo que cuesta el Recordador de Movimientos: ir con una Escama Corazón (o conseguirla antes). */
        val reminderSeconds: Double get() = if (BreedItems.HEART_SCALE in input.items) 120.0 else 1200.0

        fun reminderLine(names: String): String {
            val where = if (isWhite) "Ciudad Loza" else "Ciudad Pradera"
            val scale = when {
                BreedItems.HEART_SCALE in input.items -> " (tienes)"
                isWhite -> " (una al día de una mujer de Ciudad Fayenza; los Luvdisc salvajes llevan una el 50 %)"
                else -> " (se sacan en el Subsuelo)"
            }
            return "A ese nivel ya no sabe $names: se lo enseña el Recordador de Movimientos de $where por una Escama Corazón$scale."
        }

        /**
         * Lo que le falta a [m], atrapado a nivel [lvl] (sale hasta el [hi]), para saber los movimientos huevo como [f]
         * (al que llega al [evolveAt]): niveles que subirlo, los que hay que pedir al Recordador y, si ya los sabe, hasta
         * qué nivel (0.19.2: un salvaje sabe los cuatro últimos de su nivel).
         */
        inner class Teach(val levels: Int, val reminder: List<Int>, val knowsUntil: Int?, val anyLevel: Boolean)

        fun teachFor(m: Mon, lvl: Int, hi: Int, f: Mon, evolveAt: Int, routes: List<MoveRoute>): Teach {
            val ls = input.learnsets
            var levels = maxOf(0, evolveAt - lvl)
            val reminder = ArrayList<Int>()
            var until: Int? = hi
            var anyLevel = false
            for ((i, r) in routes.withIndex()) {
                if (r.way != LearnWay.LEVEL) continue
                anyLevel = true
                val mv = eggMoves[i]
                val learn = r.level ?: 0
                // Lo sabe ya al atraparlo (él o, si es una preevolución, ella: lo conserva al evolucionar).
                val own = ls?.of(m.id, input.game.vg)?.levelUp
                val knows = own?.let { WildMoves.knowsUntil(it, mv, lvl, hi) }
                val isF = m.id == f.id
                when {
                    knows != null -> until = minOf(until ?: knows, knows)
                    // Lo aprende subiendo (él, o ya evolucionado si lo aprende después de evolucionar).
                    (isF && lvl < learn) || (!isF && learn > evolveAt) -> {
                        levels = maxOf(levels, learn - lvl)
                        until = null
                    }
                    else -> {
                        reminder += mv
                        until = null
                    }
                }
            }
            return Teach(levels, reminder, if (anyLevel && levels == 0 && reminder.isEmpty()) until else null, anyLevel)
        }

        /** Atrapar un macho de [f] (o de una preevolución que evolucione subiendo de nivel) y enseñarle los movimientos. */
        fun directFather(f: Mon, routes: List<MoveRoute>): Parent? {
            // f y sus preevoluciones que llegan a él subiendo de nivel.
            val candidates = HashMap<Int, Int>() // id → nivel al que es f
            candidates[f.id] = 0
            var cur = f
            var guard = 0
            while (guard++ < 3) {
                val pre = cur.pre?.let { species[it] } ?: break
                val lvl = cur.incoming.firstOrNull { it.level != null }?.level ?: break
                candidates[pre.id] = maxOf(lvl, candidates[cur.id] ?: 0)
                cur = pre
            }
            fun cost(tc: Teach) = tc.levels * t.levelSeconds.toDouble() + tc.reminder.size * reminderSeconds
            val c = bestCatch(
                candidates.keys,
                visible = { m -> if (m.genderRate == -1) 0.0 else 1 - rules.femaleChance(m.genderRate) },
                after = { 1.0 },
                extra = { m, lvl -> cost(teachFor(m, lvl, lvl, f, candidates[m.id] ?: 0, routes)) },
            ) ?: return null
            val tc = teachFor(c.mon, c.level, c.levelHi, f, candidates[c.mon.id] ?: 0, routes)
            val moveOrder = routes.maxOf { it.access.order ?: 0 }
            val names = eggMoves.joinToString(" y ") { dex.moveName(it) }
            val before = listOf("${c.where}: sale el ${pctText(c.view.table.encounters.filter { it.mon in candidates.keys }.sumOf { it.pct }.toDouble())} de las veces.")
            val after = buildList {
                if (c.mon.id != f.id) add("Evoluciónalo a ${f.name}.")
                for ((i, r) in routes.withIndex()) add(learnLine(eggMoves[i], r))
                if (tc.levels > 0) add("Súbelo ${tc.levels} niveles (desde el ${c.level}).")
                if (tc.reminder.isNotEmpty()) add(reminderLine(tc.reminder.joinToString(" ni ") { dex.moveName(it) }))
                tc.knowsUntil?.let { k ->
                    add(
                        if (k < c.levelHi) "Atrápalo de nivel $k o menos: así ya lo sabe (un salvaje sabe los cuatro últimos movimientos de su nivel)."
                        else "Al atraparlo ya lo sabe (un salvaje sabe los cuatro últimos movimientos de su nivel).",
                    )
                }
            }
            val fixed = cost(tc)
            val secs = c.seconds + fixed
            val access = if (reachable(maxOf(c.view.order, moveOrder))) null else Zones.accessLabel(maxOf(c.view.order, moveOrder))
            val step = PlanStep(StepKind.FATHER, "Consigue un ${f.name} ♂ que sepa $names", before + catchLine(c) + after, secs, mon = f.id, zone = c.view.index, access = access)
            val natPrior = if (target.natures.isEmpty()) 1.0 else natureRate
            return Parent(
                label = "un ${f.name} ♂ que sepa $names",
                slot = SlotInfo(SlotKind.MALE, f.number, false),
                steps = listOf(step),
                seconds = secs + if (statIdx.isNotEmpty()) t.checkSeconds else 0,
                order = maxOf(c.view.order, moveOrder),
                mask = null,
                natOk = natPrior,
                needsCheck = statIdx.isNotEmpty(),
                owned = null,
                mover = true,
                wild = Wild(c, fixed, natPrior, false, before, after, step),
            )
        }

        /** Un padre que lo sabe por cría a su vez: su madre, su padre (que lo sabe directo) y criar un macho. */
        fun chainFather(f: Mon, route: MoveRoute, egg: Mon): Parent? {
            val gm = input.gameMoves ?: return null
            val grand = route.father ?: return null
            val move = eggMoves.single()
            val grandRoute = gm.fatherHow[move]?.get(grand.id) ?: return null
            if (grandRoute.way == LearnWay.EGG) return null
            val grandParent = directFather(grand, listOf(grandRoute)) ?: return null
            val fEgg = eggSpeciesOf(f) ?: return null
            val fMothers = breeding.mothers(fEgg)
            val mom = bestCatch(fMothers.map { it.id }.toSet(), { m -> rules.femaleChance(m.genderRate) }, { 1.0 }) ?: return null
            val pMale = 1 - rules.femaleChance(fEgg.genderRate)
            if (pMale <= 0) return null
            val eggs = 1 / pMale
            val perEgg = eggSeconds(rules.eggChance(sameSpecies = false, differentOt = false), fEgg, hatchHelper != null)
            val hatch = rules.hatchSteps(fEgg.speciesEntry.hc, hatchHelper != null) / t.bikeStepsPerSecond
            val secs = grandParent.seconds - (if (statIdx.isNotEmpty()) t.checkSeconds else 0) + mom.seconds + eggs * perEgg + hatch
            val name = dex.moveName(move)
            val order = maxOf(grandParent.order, mom.view.order, input.game.dayCare?.order ?: 0)
            return Parent(
                label = "un ${fEgg.name} ♂ que sepa $name (por cría)",
                slot = SlotInfo(SlotKind.MALE, fEgg.number, false),
                steps = grandParent.steps + listOf(
                    PlanStep(StepKind.CATCH, "Atrapa un ${mom.mon.name} ♀", listOf("${mom.where}.", catchLine(mom)), mom.seconds, mon = mom.mon.id, zone = mom.view.index),
                    PlanStep(StepKind.FATHER, "Cría un ${fEgg.name} ♂ que sepa $name",
                        listOf("Con el ${grand.name} de padre: los machos que nazcan lo saben.", "${about(eggs, "huevo", "huevos", false).cap()} hasta el macho."),
                        eggs * perEgg + hatch, mon = fEgg.id),
                ),
                seconds = secs + if (statIdx.isNotEmpty()) t.checkSeconds else 0,
                order = order,
                mask = null,
                natOk = natureRate,
                needsCheck = statIdx.isNotEmpty(),
                owned = null,
                mover = true,
            )
        }

        // ---------- Tiempos de la cría ----------

        fun eggSeconds(eggChance: Double, egg: Mon, flameBody: Boolean): Double {
            val produce = rules.stepsPerEggCheck / eggChance
            val hatch = rules.hatchSteps(egg.speciesEntry.hc, flameBody) / 5.0
            return maxOf(produce, hatch) / t.bikeStepsPerSecond + t.eggSeconds
        }

        fun problem(everstone: Boolean, flameBody: Boolean, stats: IntArray = statIdx, qs: DoubleArray = q,
                    natRate: Double = natureRate, wantGender: Char? = target.gender, ab: Double = abilityChance()): IvProblem {
            val egg = eggMon!!
            val power = if (rules.powerItems) input.items.mapNotNull { BreedItems.powerStat(it) }.toSet() else emptySet()
            return IvProblem(
                rules = rules,
                stats = stats,
                q = qs,
                femaleChance = femaleChance,
                genderless = genderless,
                wantGender = wantGender,
                natureRate = natRate,
                everstone = everstone,
                powerStats = power,
                abilityChance = ab,
                eggSeconds = { pe -> eggSeconds(pe, egg, flameBody) },
                checkSeconds = t.checkSeconds.toDouble(),
                swapSeconds = t.swapSeconds.toDouble(),
                judgeMask = stats.indices.filter { judgeReads(stats[it]) }.fold(0) { m, j -> m or (1 shl j) },
                levelSeconds = DoubleArray(stats.size) { levelRead(stats[it]).seconds },
            )
        }

        // ---------- Mirar las crías (0.21.0) ----------

        /** El juez de la Estación Engranaje: en Blanco, tras los créditos. */
        val judgeNow: Boolean get() = isWhite && (input.badges == null || input.badges >= Progress.FINISHED)

        /**
         * El Metro Batalla (0.21.4, suyo: "puedo ver los stats de un Pokémon a nivel 50 usando el metro batalla de
         * truco"): en Blanco, desde que se llega a Ciudad Mayólica, y allí todos están a nivel 50 (Bulbapedia, "Battle
         * Subway": también los de menos). Un 30 y un 31 dan ahí el mismo stat, y un 0 y un 1 también.
         */
        val subwayNow: Boolean get() = isWhite && (input.badges == null || input.badges >= SUBWAY_BADGES)

        /** Si a nivel 50 (en el Metro Batalla) se ve si el stat [s] vale; con [possible] y [nature], los de la cría. */
        fun subwayTells(s: Int, possible: BooleanArray = BooleanArray(32) { true }, nature: Nature? = readNature, range: IvRange = target.ivs[s]): LevelCheck? =
            if (!subwayNow) null else IvDeduce.tellsAt(s, eggMon!!.stats[s], nature, possible, range, SUBWAY_LEVEL)

        /** Si el juez dice seguro si un stat vale (los de 31). */
        fun judgeReads(s: Int): Boolean = judgeNow && IvDeduce.judgeTells(BooleanArray(32) { true }, target.ivs[s]) != null

        /** Cómo se ve un stat subiendo la cría: a qué nivel, con cuántos caramelos o pasos de guardería, y lo que tarda. */
        inner class LevelRead(val level: Int, val candies: Int, val withCandies: Boolean, val steps: Int, val seconds: Double, val subway: Boolean = false)

        private val levelReads = HashMap<Int, LevelRead>()

        /** La naturaleza con la que se leen los stats: la que pides, si es una; si no, una neutra. */
        val readNature: Nature get() = target.natures.singleOrNull() ?: Nature.HARDY

        /** A qué nivel se ve si el stat [s] está en [range] (para decirlo en una nota). */
        fun levelFor(s: Int, range: IvRange): Int? {
            val egg = eggMon ?: return null
            return IvDeduce.levelToTell(s, egg.stats[s], readNature, BooleanArray(32) { true }, range, 1)?.level
        }

        fun levelRead(s: Int): LevelRead = levelReads.getOrPut(s) {
            val egg = eggMon!!
            val level = IvDeduce.levelToTell(s, egg.stats[s], readNature, BooleanArray(32) { true }, target.ivs[s], 1)?.level ?: 100
            val need = level - 1
            val have = input.candies
            val steps = IvDeduce.experience(egg.speciesEntry.grw, level)
            val up = if (have == null || have >= need) {
                LevelRead(level, need, true, steps, t.checkSeconds + need * t.candySeconds.toDouble())
            } else {
                // Sin caramelos bastantes: en la guardería (sacar un padre, dejarla, andar y volver a ponerlo).
                LevelRead(level, need, false, steps, t.checkSeconds + steps / t.bikeStepsPerSecond + 2.0 * t.swapSeconds)
            }
            // O en el Metro Batalla, a nivel 50, si ahí se ve y cuesta menos.
            if (subwayTells(s) != null && t.subwaySeconds < up.seconds) LevelRead(SUBWAY_LEVEL, 0, false, 0, t.subwaySeconds.toDouble(), subway = true)
            else up
        }

        /** Lo que se sabe de los stats que valen de un padre: la probabilidad de cada máscara. */
        fun maskDist(par: Parent, p: IvProblem): DoubleArray {
            val out = DoubleArray(p.masks)
            if (par.mask != null) {
                out[par.mask] = 1.0
                return out
            }
            val qs = par.probs ?: p.q
            for (mask in 0 until p.masks) {
                var pr = 1.0
                for (j in 0 until p.k) pr *= if ((mask shr j) and 1 == 1) qs[j] else 1 - qs[j]
                out[mask] = pr
            }
            return out
        }

        // ---------- Los estados de un padre y qué buscar al atraparlo (0.19.2) ----------

        /** El estado de la pareja para el cálculo: la naturaleza de los dos (bit de F, bit de M). */
        fun natIdx(a: Int, b: Int) = ((a and 1) shl 1) or (b and 1)

        /**
         * Lo que se sabe de un padre, por estado (máscara × 2 + naturaleza buena). Si la naturaleza no cuenta en el
         * cálculo (sin Piedra Eterna), todo va al bit 0.
         */
        fun states(par: Parent, p: IvProblem): DoubleArray {
            val out = DoubleArray(p.masks * 2)
            val d = par.dist
            if (d != null) {
                for (s in d.indices) out[if (p.trackNature) s else s and 1.inv()] += d[s]
                return out
            }
            val md = maskDist(par, p)
            for (mask in 0 until p.masks) {
                if (p.trackNature) {
                    out[mask * 2 + 1] = md[mask] * par.natOk
                    out[mask * 2] = md[mask] * (1 - par.natOk)
                } else out[mask * 2] = md[mask]
            }
            return out
        }

        /** Un salvaje antes de escogerlo: sus IV al azar y su naturaleza con [Wild.natPrior]. */
        fun prior(par: Parent, p: IvProblem): DoubleArray {
            val w = par.wild ?: return states(par, p)
            return states(par.copy(dist = null, mask = null, probs = null, natOk = w.natPrior), p)
        }

        /** Lo que sale de escoger un salvaje con una regla. */
        inner class Rule(
            /** Por estado, si se queda. */
            val accept: BooleanArray,
            /** Lo que se sabe de él, ya escogido. */
            val dist: DoubleArray,
            /** Cuántos de los que se atrapan cumplen. */
            val pAccept: Double,
            /** Atrapar y mirar hasta el bueno (segundos, de media). */
            val cost: Double,
            /** Todo (atraparlo y lo de después, de media) con esta regla y quedándose el primero que salga. */
            val total: Double,
            val plainTotal: Double,
            /** Si vale el primero: la regla que mejor iba (y no compensa), con lo que se queda y lo que cumplen. */
            val declined: BooleanArray? = null,
            val declinedSaving: Double = 0.0,
            val declinedP: Double = 0.0,
        ) {
            /** Vale el primero que salga. */
            val any: Boolean get() = pAccept >= 1 - 1e-9
        }

        /**
         * La mejor regla para quedarse un salvaje (parada óptima): con [w], lo que tarda lo de después desde cada
         * estado, se queda con los que menos dejan, tantos como compense: cada uno más que se suelta cuesta atrapar
         * otro (y mirarle los IV si su naturaleza no lo decide ya). Si la mejor ahorra muy poco, vale el primero.
         */
        fun stop(prior: DoubleArray, w: DoubleArray, wild: Wild): Rule? {
            val check = if (statIdx.isEmpty()) 0.0 else t.checkSeconds.toDouble()
            val live = prior.indices.filter { prior[it] > 0 && w[it] < 1e15 }.sortedBy { w[it] }
            if (live.isEmpty()) return null
            fun eval(accept: BooleanArray): Pair<Double, Double> {
                var pA = 0.0
                var ev = 0.0
                val acc = DoubleArray(2)
                val rej = DoubleArray(2)
                for (s in prior.indices) {
                    if (prior[s] <= 0) continue
                    if (accept[s]) {
                        pA += prior[s]
                        ev += prior[s] * w[s]
                        acc[s and 1] += prior[s]
                    } else rej[s and 1] += prior[s]
                }
                if (pA <= 0) return Double.MAX_VALUE to 0.0
                // Mirar los IV: a todos los de una naturaleza que unas veces vale y otras no; y al que se queda.
                var mixed = 0.0
                var pure = 0.0
                for (c in 0..1) {
                    if (acc[c] > 0 && rej[c] > 0) mixed += acc[c] + rej[c] else pure += acc[c]
                }
                val cost = wild.perCandidate / pA + check * (mixed + pure) / pA
                return (cost + ev / pA) to pA
            }
            val all = BooleanArray(prior.size) { it in live }
            val (plain, _) = eval(all)
            var best = all
            var bestTotal = plain
            val accept = BooleanArray(prior.size)
            var i = 0
            while (i < live.size) {
                // Los de igual valor, juntos.
                val v = w[live[i]]
                while (i < live.size && w[live[i]] <= v * (1 + 1e-9) + 1e-9) accept[live[i++]] = true
                if (i >= live.size) break
                val (tot, _) = eval(accept)
                if (tot < bestTotal - 1e-9) {
                    bestTotal = tot
                    best = accept.copyOf()
                }
            }
            // Ahorrar poco (menos de 5 minutos o del 3 %) no compensa el lío de escoger: vale el primero, y se dice
            // lo que ahorraría escoger.
            var declined: BooleanArray? = null
            var declinedSaving = 0.0
            if (best !== all && plain - bestTotal < maxOf(300.0, 0.03 * plain)) {
                declined = best
                declinedSaving = plain - bestTotal
                best = all
                bestTotal = plain
            }
            fun mass(a: BooleanArray) = prior.indices.sumOf { if (a[it]) prior[it] else 0.0 }
            val pA = mass(best).let { if (it > 1 - 1e-9) 1.0 else it }
            val dist = DoubleArray(prior.size) { if (best[it]) prior[it] / pA else 0.0 }
            val evA = prior.indices.sumOf { if (best[it]) prior[it] * w[it] else 0.0 } / pA
            return Rule(best, dist, pA, bestTotal - evA, bestTotal, plain, declined, declinedSaving, declined?.let(::mass) ?: 0.0)
        }

        inner class Selected(val f: Parent, val m: Parent, val breed: Double)

        /**
         * Qué buscar en cada padre salvaje de una pareja ([select]): la regla de cada uno, contando con lo que se
         * sabe del otro (el otro ya escogido; se repite hasta que no cambia). Devuelve los padres ya escogidos (con
         * su regla en el paso de atraparlos) y lo que tarda la cría de media.
         */
        fun select(solver: IvSolver, f0: Parent, m0: Parent): Selected? {
            val p = solver.p
            val l = solver.layer(f0.slot, m0.slot)
            val n = p.masks * 2
            val v = Array(n) { a -> DoubleArray(n) { b -> solver.value(l, a shr 1, b shr 1, natIdx(a, b)) } }
            val pf = prior(f0, p)
            val pm = prior(m0, p)
            var df = pf
            var dm = pm
            var rf: Rule? = null
            var rm: Rule? = null
            fun avg(dOther: DoubleArray, forF: Boolean) = DoubleArray(n) { x ->
                var sum = 0.0
                for (y in 0 until n) {
                    val pr = dOther[y]
                    if (pr <= 0) continue
                    val value = if (forF) v[x][y] else v[y][x]
                    if (value >= Double.MAX_VALUE / 2) return@DoubleArray Double.MAX_VALUE
                    sum += pr * value
                }
                sum
            }
            val selectable = statIdx.isNotEmpty() || p.trackNature
            if (selectable) repeat(3) {
                if (m0.wild != null) {
                    rm = stop(pm, avg(df, forF = false), m0.wild) ?: return null
                    dm = rm!!.dist
                }
                if (f0.wild != null) {
                    rf = stop(pf, avg(dm, forF = true), f0.wild) ?: return null
                    df = rf!!.dist
                }
            }
            var breed = 0.0
            for (a in 0 until n) {
                if (df[a] <= 0) continue
                for (b in 0 until n) {
                    if (dm[b] <= 0) continue
                    if (v[a][b] >= Double.MAX_VALUE / 2) return null
                    breed += df[a] * dm[b] * v[a][b]
                }
            }
            val f = rf?.let { applyRule(f0, it, pf, p, otherWild = null) } ?: f0
            val m = rm?.let { applyRule(m0, it, pm, p, otherWild = f0.takeIf { f0.wild != null }) } ?: m0
            return Selected(f, m, breed)
        }

        /** El padre ya escogido con su regla: su paso dice qué buscar, cuántos cumplen y lo que se gana. */
        fun applyRule(par: Parent, rule: Rule, prior: DoubleArray, p: IvProblem, otherWild: Parent?): Parent {
            val w = par.wild!!
            val conds = conditions(rule.accept, prior, p)
            val pronoun = if (w.fem) "la" else "lo"
            val keep = if (w.fem) "Quédatela" else "Quédatelo"
            val first = if (w.fem) "la primera" else "el primero"
            val one = if (w.fem) "una" else "uno"
            val c = w.c
            fun odds(pA: Double) = if (pA >= 0.2) "cumplen ≈ ${Math.round(pA * 10).coerceAtLeast(1)} de cada 10" else "cumple ≈ 1 de cada ${round(1 / pA)}"
            val mult = 1 / rule.pAccept
            val balls = if (c.catches * mult < 1.5) ballsText(c.balls) else ballsText(c.balls).removePrefix("con ") + " cada una"
            val effort = "${about(c.encounters * mult, "combate", "combates", false)} y ${about(c.catches * mult, "captura", "capturas", true)} ($balls)"
            val look = if (conds.isEmpty()) {
                if (statIdx.isEmpty() && !p.trackNature) null
                else StepLook(
                    "Vale $first que salga",
                    emptyList(),
                    buildList {
                        val declined = rule.declined?.let { conditions(it, prior, p) }.orEmpty()
                        if (declined.isNotEmpty() && rule.declinedSaving >= 60) {
                            add("Quedarte solo $one ${condPhrase(declined, p)} ahorraría ≈ ${fmtSeconds(rule.declinedSaving)} (${odds(rule.declinedP)}): no compensa atrapar tantos.")
                        } else {
                            add(when {
                                statIdx.isNotEmpty() && p.trackNature -> "Buscarle IV buenos o la naturaleza"
                                statIdx.isNotEmpty() -> "Buscarle IV buenos"
                                else -> "Buscarle la naturaleza"
                            } + " tarda más de lo que ahorra en la cría.")
                        }
                        add(effort.cap() + ".")
                    },
                )
            } else {
                val notes = buildList {
                    add(odds(rule.pAccept).cap() + ": $effort.")
                    add("Así acabas ≈ ${fmtSeconds(rule.plainTotal - rule.total)} antes que quedándote $first que salga.")
                    add("Si no cumple, suélta$pronoun y atrapa otr${if (w.fem) "a" else "o"}.")
                    otherWild?.let { add("Cuando apuntes ${it.label.removePrefix("un ")} en Tus Pokémon, esto se ajusta a lo que tenga.") }
                }
                StepLook(if (conds.size == 1) "$keep solo si:" else "$keep si cumple una:", condLines(conds, p), notes)
            }
            val cur = par.steps.first()
            val extra = cur.lines.drop(w.step.lines.size)
            val catchText = if (look == null) listOf(catchLine(c)) else emptyList()
            val step = cur.copy(
                lines = w.before + catchText + w.after + extra,
                seconds = w.fixed + rule.cost,
                look = look,
            )
            val natOk = if (p.trackNature) (0 until rule.dist.size).sumOf { if (it and 1 == 1) rule.dist[it] else 0.0 } else par.natOk
            val needsNature = conds.isNotEmpty() && conds.all { it.nature }
            return par.copy(
                label = if (needsNature) "${par.label} ${joinNatures()}" else par.label,
                steps = listOf(step) + par.steps.drop(1),
                seconds = w.fixed + rule.cost,
                natOk = natOk,
                needsCheck = false,
                dist = rule.dist,
                picky = conds.isNotEmpty(),
            )
        }

        /** Una condición de la regla: la naturaleza buena (o cualquiera) y estos stats buenos (bits de [statIdx]). */
        data class Cond(val nature: Boolean, val mask: Int)

        /**
         * La regla, en condiciones mínimas: primero las que valen con cualquier naturaleza; luego las que necesitan la
         * buena. Vacío si vale cualquiera.
         */
        fun conditions(accept: BooleanArray, prior: DoubleArray, p: IvProblem): List<Cond> {
            val live = prior.indices.filter { prior[it] > 0 }
            if (live.all { accept[it] }) return emptyList()
            fun minimal(masks: List<Int>) = masks.distinct().filter { a -> masks.none { b -> b != a && (b and a) == b } }
                .sortedWith(compareBy({ Integer.bitCount(it) }, { it }))
            val anyMin = minimal(live.filter { it and 1 == 0 && accept[it] }.map { it shr 1 })
            val natMin = if (!p.trackNature) emptyList()
            else minimal(live.filter { it and 1 == 1 && accept[it] }.map { it shr 1 }.filter { m -> anyMin.none { a -> (a and m) == a } })
            return natMin.map { Cond(true, it) } + anyMin.map { Cond(false, it) }
        }

        /** "PS 31", "PS 31 y Df 31". */
        fun ivText(mask: Int, p: IvProblem): String =
            joinWords((0 until p.k).filter { (mask shr it) and 1 == 1 }.map { "${STAT_NAMES[statIdx[it]]} ${target.ivs[statIdx[it]].label}" }, "y")

        /** Cada condición en una línea: "Naturaleza Plácida", "PS 31", "Naturaleza Plácida y DfE 31". */
        fun condLines(conds: List<Cond>, p: IvProblem): List<String> = conds.take(6).map { c ->
            when {
                c.nature && c.mask == 0 -> "Naturaleza ${joinNatures()}"
                c.nature -> "Naturaleza ${joinNatures()} y ${ivText(c.mask, p)}"
                c.mask == 0 -> "Cualquiera"
                else -> ivText(c.mask, p)
            }
        }

        /** Todas en una frase: "con PS 31, Df 31 o DfE 31", "de naturaleza Plácida, o con PS 31". */
        fun condPhrase(conds: List<Cond>, p: IvProblem): String {
            val parts = ArrayList<String>()
            for (c in conds) if (c.nature) parts += if (c.mask == 0) "de naturaleza ${joinNatures()}" else "de naturaleza ${joinNatures()} con ${ivText(c.mask, p)}"
            val singles = conds.filter { !it.nature && Integer.bitCount(it.mask) == 1 }
            if (singles.isNotEmpty()) parts += "con " + joinWords(singles.map { ivText(it.mask, p) }, "o")
            for (c in conds) if (!c.nature && Integer.bitCount(c.mask) > 1) parts += "con ${ivText(c.mask, p)}"
            return if (parts.size <= 1) parts.joinToString() else parts.dropLast(1).joinToString(", ") + ", o " + parts.last()
        }

        /**
         * El juez de las crías (0.18.2: "botón de cría nueva y que me diga si descartarla o no"): con los padres de la
         * mejor forma, lo que se sabe de ellos y la cría (sexo, naturaleza, habilidad y qué stats valen), qué hacer.
         * Lo que no se sabe de los padres se promedia; lo que no se sabe de la cría, se dice: "si vale su PS...".
         */
        inner class Judge(val c: Combo, val solver: IvSolver) : ChildJudge {
            private val p = solver.p
            private val l = solver.layer(c.f.slot, c.m.slot)
            private val egg = eggMon!!
            private val sf = states(c.f, p)
            private val sm = states(c.m, p)

            // Los estados posibles de la pareja, con su peso (lo que no se sabe de los padres).
            private val pairs: List<Triple<Int, Int, Double>> = buildList {
                for (a in sf.indices) {
                    if (sf[a] <= 0) continue
                    for (b in sm.indices) if (sm[b] > 0) add(Triple(a, b, sf[a] * sm[b]))
                }
            }

            // Lo que tienen todas las crías (0.21.1): el stat del recio del plan, si quien lo lleva lo tiene bueno seguro.
            private val planItems: IvSolver.Items? = choices[c]?.let { ch ->
                if (ch.powerStat >= 0 && ch.powerSlot >= 0) IvSolver.Items(ch.everSlot, ch.powerStat, ch.powerSlot) else null
            }
            private val sureMask: Int = planItems?.let { items ->
                if (pairs.isEmpty()) 0 else pairs.fold(p.full) { acc, t -> acc and solver.certainMask(items, t.first shr 1, t.second shr 1) }
            } ?: 0

            /** Lo que tienen todas las crías con los objetos del plan (el stat del recio), para "Qué crías te sirven". */
            fun usefulSure(): SureIv? = planItems?.let { sureIv(sureMask, it.powerStat, ofWho(it.powerSlot)) }

            /** "At 31: lo tienen todas las crías, lo asegura el Brazal Recio de la madre (tu Ferroseed)". */
            private fun sureIv(mask: Int, powerStat: Int, ofHolder: String): SureIv? {
                if (mask == 0 || powerStat < 0) return null
                val j = (0 until p.k).firstOrNull { (mask shr it) and 1 == 1 } ?: return null
                val item = BreedItems.name(BreedItems.POWER[powerStat])
                val article = if (item.endsWith("Recia")) "la" else "el"
                return SureIv(statChip(j), "Lo tienen todas las crías: lo asegura $article $item $ofHolder. Por eso no sale abajo ni cuenta como mejora.")
            }

            /** "de la madre", "del padre", "del Ditto" (de [slotIn]). */
            private fun deSlot(s: String): String = if (s.startsWith("el ")) "del " + s.removePrefix("el ") else "de $s"

            /**
             * Lo mejor con una cría: -1 dejarla, 0 en lugar de F, 1 en lugar de M; y lo que queda antes y después. Con
             * [strict], lo que hace la política ([IvSolver.decide]); sin él, el mejor cambio aunque sea de poco.
             */
            fun best(g: Int, cm: Int, cn: Int, strict: Boolean = true): Triple<Int, Double, Double> {
                // Lo de verdad (para decirlo) y, con [strict], lo que hace la política en cada estado posible de los
                // padres (0.21.5: [IvSolver.decide]), lo que más pesa.
                var stay = 0.0
                var f = 0.0
                var m = 0.0
                var fOk = true
                var mOk = true
                val votes = DoubleArray(3)
                for ((a, b, w) in pairs) {
                    val mf = a shr 1
                    val mm = b shr 1
                    val nat = natIdx(a, b)
                    stay += w * minOf(solver.actionValue(l, mf, mm, nat, g, cm, cn, 0), 1e15)
                    if (fOk) {
                        val v = solver.actionValue(l, mf, mm, nat, g, cm, cn, 1)
                        if (v >= Double.MAX_VALUE / 2) fOk = false else f += w * v
                    }
                    if (mOk) {
                        val v = solver.actionValue(l, mf, mm, nat, g, cm, cn, 2)
                        if (v >= Double.MAX_VALUE / 2) mOk = false else m += w * v
                    }
                    if (strict) votes[solver.decide(l, mf, mm, nat, g, cm, cn) + 1] += w
                }
                if (strict) {
                    val slot = when {
                        votes[1] > votes[0] && votes[1] >= votes[2] && fOk -> 0
                        votes[2] > votes[0] && mOk -> 1
                        else -> -1
                    }
                    if (slot < 0) return Triple(-1, stay, stay)
                    return Triple(slot, stay, if (slot == 0) f else m)
                }
                return when {
                    fOk && f < stay - 1e-6 && (!mOk || f <= m) -> Triple(0, stay, f)
                    mOk && m < stay - 1e-6 -> Triple(1, stay, m)
                    else -> Triple(-1, stay, stay)
                }
            }

            /** "de la madre (tu Palpitoad)", "del padre (tu Ferroseed)", "del Ditto". */
            private fun ofWho(slot: Int): String {
                val w = who(slot)
                return if (w.startsWith("el ")) "del " + w.removePrefix("el ") else "de $w"
            }

            private fun who(slot: Int): String {
                val par = if (slot == 0) c.f else c.m
                val role = slotName(slot, c)
                return par.owned?.let { "$role (tu ${it.label})" } ?: role
            }

            /**
             * Por qué no se queda: si en el sitio que podría ocupar está el único que da un stat que ella no tiene,
             * se dice ("tu Palpitoad es la única con AtE: sin ella, se perdería").
             */
            private fun discardWhy(g: Int, cm: Int, cn: Int, allKnown: Boolean, nature: Nature? = null): String {
                // Casi da igual (0.21.1): mejora, pero de tan poco que no compensa el cambio.
                if (allKnown) {
                    val raw = best(g, cm, cn, strict = false)
                    if (raw.first >= 0) return nearlyWhy(raw.first, cm, cn, nature, raw.second, raw.third)
                }
                val slot = when (g) {
                    0 -> 0
                    1 -> 1
                    else -> 0
                }
                val par = if (slot == 0) c.f else c.m
                val other = if (slot == 0) c.m else c.f
                val pm = par.mask
                val om = other.mask
                if (allKnown && pm != null && om != null) {
                    val lost = pm and cm.inv() and om.inv() and p.full
                    if (lost != 0) {
                        val names = (0 until p.k).filter { (lost shr it) and 1 == 1 }.map { STAT_NAMES[statIdx[it]] }
                        val who = par.owned?.let { "tu ${it.label}" } ?: slotName(slot, c)
                        val una = if (slot == 0) "la única" else "el único"
                        return "${who.replaceFirstChar { it.uppercase() }} es $una con ${names.joinToString(" y ")} bueno: si ${if (g == 0) "la" else "lo"} cambias por esta cría, se pierde."
                    }
                }
                // Lo mismo que quien está en su sitio (0.21.1, suyo: "¿por qué no me contempla un padre Grosero con DfE 31
                // y At 31?"): lo que tiene ya lo tiene él, y lo del recio lo tienen todas.
                if (allKnown) {
                    val ps = if (slot == 0) sf else sm
                    var parGood = p.full
                    var parNat = true
                    for (i in ps.indices) if (ps[i] > 0) {
                        parGood = parGood and (i shr 1)
                        if (i and 1 == 0) parNat = false
                    }
                    val natureMatters = target.natures.isNotEmpty() && p.trackNature
                    val extra = cm and sureMask.inv() and parGood.inv() and p.full
                    if (extra == 0 && !(natureMatters && cn == 1 && !parNat)) {
                        val has = buildList {
                            if (natureMatters && cn == 1) add(nature?.label ?: shortNatures())
                            for (j in 0 until p.k) if ((cm shr j) and 1 == 1 && (sureMask shr j) and 1 == 0) add(statChip(j))
                        }
                        val w = who(slot)
                        // Y si él tiene la naturaleza y ella no, se dice.
                        val worse = if (natureMatters && cn == 0 && parNat) ", que además es ${par.owned?.nature?.label ?: shortNatures()}" else ""
                        val first = if (has.isEmpty()) "No tiene nada que no tenga ya $w$worse." else "Lo que tiene (${joinAnd(has)}) ya lo tiene $w$worse."
                        val sure = cm and sureMask
                        val sureText = planItems?.takeIf { sure != 0 }?.let { items ->
                            val chip = (0 until p.k).filter { (sure shr it) and 1 == 1 }.joinToString(" y ") { statChip(it) }
                            val item = BreedItems.name(BreedItems.POWER[items.powerStat])
                            " Su $chip no cuenta: lo tienen todas las crías, por ${if (item.endsWith("Recia")) "la" else "el"} $item ${ofWho(items.powerSlot)}."
                        } ?: ""
                        return first + sureText
                    }
                }
                if (allKnown) swapText(slot, cm, cn, nature)?.let { return "$it Con ell${if (g == 0) "a" else "o"} no acabarías antes." }
                return "No mejora a ninguno de los dos padres: con ell${if (g == 0) "a" else "o"} no acabarías antes."
            }

            /** Los stats que un padre tiene buenos seguro (en todo lo que puede ser) y si tiene seguro la naturaleza. */
            private fun sureGood(st: DoubleArray): Int {
                var m = p.full
                for (i in st.indices) if (st[i] > 0) m = m and (i shr 1)
                return m
            }

            private fun sureNature(st: DoubleArray): Boolean = st.indices.all { st[it] <= 0 || it and 1 == 1 }

            /**
             * Por qué no compensa una cría que mejora de poco (0.21.1, suyo: "¿no sería lo mismo que lo que tengo ahora,
             * pero intercambiando ataque por defensa?"): lo que cambia en el padre de su sitio y lo poco que se gana.
             */
            /** "al padre (tu Sunkern)", "a la madre (tu Ferroseed)". */
            private fun toWho(slot: Int): String = who(slot).let { if (it.startsWith("el ")) "al " + it.removePrefix("el ") else "a $it" }

            /**
             * Si con una cría en ese sitio los huevos salen más a menudo (0.21.4, suyo: "me pide unas barbaridades para
             * mejorar el macho (el Sunkern)"): dos de la misma especie dan huevo al 50 % en lugar del 20 %.
             */
            fun eggRateNote(slot: Int): String? {
                val to = (if (slot == 0) l.afterF else l.afterM) ?: return null
                if (to.eggChance <= l.eggChance + 1e-9) return null
                val pct = { x: Double -> "${(x * 100).toInt()}\u00A0%" }
                return "Con dos ${egg.name} los huevos salen al ${pct(to.eggChance)} (ahora, al ${pct(l.eggChance)}): por eso basta con poco."
            }

            private fun nearlyWhy(slot: Int, cm: Int, cn: Int, nature: Nature?, stay: Double, after: Double): String =
                (swapText(slot, cm, cn, nature) ?: "Mejora ${toWho(slot)}, pero de muy poco.") +
                    " Casi da igual: acabarías ≈ ${fmtSaving(stay - after)} antes, de ≈ ${fmtHours(stay)}. Para tan poco, no compensa el cambio."

            /**
             * Lo que cambiaría en el padre de su sitio si se queda la cría, cuando entre los dos seguirían teniendo lo
             * mismo: "En la madre cambiarías At 31 por Df 31: entre los dos padres seguiríais teniendo lo mismo...".
             */
            private fun swapText(slot: Int, cm: Int, cn: Int, nature: Nature?): String? {
                val ps = if (slot == 0) sf else sm
                val os = if (slot == 0) sm else sf
                val pg = sureGood(ps)
                val og = sureGood(os)
                val lost = pg and cm.inv() and p.full
                val gained = cm and pg.inv() and p.full
                val natureMatters = target.natures.isNotEmpty() && p.trackNature
                val natGain = natureMatters && cn == 1 && !sureNature(ps)
                fun chips(mask: Int) = joinAnd((0 until p.k).filter { (mask shr it) and 1 == 1 }.map { statChip(it) })
                val w = who(slot)
                val nat = if (natGain) " (y tendría la naturaleza ${nature?.label ?: shortNatures()})" else ""
                val sameUnion = (pg or og) == (cm or og)
                return when {
                    sameUnion && lost != 0 && gained != 0 ->
                        "En ${w} cambiarías ${chips(lost)} por ${chips(gained)}$nat: entre los dos padres seguiríais teniendo lo mismo (${chips(pg or og)}), solo repartido de otra forma."
                    sameUnion && gained != 0 -> "Le sumaría ${toWho(slot)} ${chips(gained)}$nat, pero ${who(1 - slot)} ya lo tiene."
                    gained == 0 && natGain -> "Solo le daría ${toWho(slot)} la naturaleza ${nature?.label ?: shortNatures()}, que así casi no cuenta."
                    else -> null
                }
            }

            /**
             * Qué crías sirven (0.20.0): cada cría posible (sexo, naturaleza buena o no, qué stats valen) con su
             * probabilidad por huevo (de media sobre lo que no se sabe de los padres, con los objetos del plan) y qué
             * hacer con ella; juntas por lo que se hace, con lo mínimo que tienen que tener.
             */
            fun useful(choice: ItemsChoice?): List<UsefulChild> {
                val K = p.masks
                val power = if (choice != null && choice.powerStat >= 0 && choice.powerSlot >= 0) choice.powerStat * 2 + choice.powerSlot else -1
                val ever = choice?.everSlot ?: -1
                val ec = rules.everstoneChance
                val pr = Array(3) { Array(2) { DoubleArray(K) } }
                for ((a, b, w) in pairs) {
                    val mf = a shr 1
                    val mm = b shr 1
                    val holderGood = when (ever) {
                        0 -> a and 1 == 1
                        1 -> b and 1 == 1
                        else -> false
                    }
                    val pn = when {
                        p.natureRate >= 1.0 -> 1.0
                        ever >= 0 -> if (holderGood) ec + (1 - ec) * p.natureRate else (1 - ec) * p.natureRate
                        else -> p.natureRate
                    }
                    for (g in 0..2) {
                        val pg = solver.genderChance(g)
                        if (pg <= 0) continue
                        for (cn in 0..1) {
                            val pnat = if (cn == 1) pn else 1 - pn
                            if (pnat <= 0) continue
                            val base = w * pg * pnat
                            for (cm in 0 until K) pr[g][cn][cm] += base * solver.maskChance(power, mf, mm, cm)
                        }
                    }
                }
                val ab = abilityChance()
                var pFinal = 0.0
                var pDiscard = 0.0
                var pNearly = 0.0
                var stayAll = 0.0
                val keepP = DoubleArray(2)
                val keepPn = Array(2) { DoubleArray(2) }
                val keepSets = Array(2) { HashSet<Int>() }
                val keepG = IntArray(2) { -1 }
                for (g in 0..2) for (cn in 0..1) for (cm in 0 until K) {
                    var prob = pr[g][cn][cm]
                    if (prob <= 1e-15) continue
                    val genderOk = when (target.gender) {
                        'F' -> g == 0
                        'M' -> g == 1
                        else -> true
                    }
                    if (cm == p.full && cn == 1 && genderOk) {
                        pFinal += prob * ab
                        prob *= 1 - ab
                        if (prob <= 1e-15) continue
                    }
                    val raw = best(g, cm, cn, strict = false)
                    stayAll = raw.second
                    val a = best(g, cm, cn).first
                    if (raw.first >= 0 && a < 0) pNearly += prob
                    if (a < 0) pDiscard += prob
                    else {
                        keepP[a] += prob
                        keepPn[a][cn] += prob
                        keepSets[a] += cn * K + cm
                        keepG[a] = g
                    }
                }
                val titles = (0..1).map { slot ->
                    val par = if (slot == 0) c.f else c.m
                    "En lugar " + ofSlot(slot, c) + (par.owned?.let { " (tu ${it.label})" } ?: "")
                }
                // Las que casi no cambian nada, dichas (0.21.1): no salen arriba, pero que se sepa que se han mirado.
                val nearly = if (pNearly < 1e-4) null else {
                    val min = maxOf(IvSolver.MIN_GAIN_SECONDS, IvSolver.MIN_GAIN_SHARE * stayAll)
                    "Incluye las que casi no cambian nada (${pctText(pNearly * 100)} de los huevos): te ahorrarían menos de ≈ ${fmtSaving(min)} " +
                        "de ≈ ${fmtHours(stayAll)}, y no compensa el cambio."
                }
                // El porqué de cada fila, con lo más probable de los padres.
                val (a0, b0, _) = pairs.maxBy { it.third }
                val why = { slot: Int, g: Int, cm: Int, cn: Int -> rowWhy(l, a0 shr 1, b0 shr 1, natIdx(a0, b0), slot, g, cm, cn) }
                return groups(pFinal, keepP, keepPn, keepSets, keepG, pDiscard, titles, sureMask, nearly, why)
            }

            /**
             * Por qué una cría mejora la pareja (0.21.5, suyo: "me dice que tan solo con ataque y PS bastaría para ser mejor
             * con cualquier naturaleza??? ¿No tendría 1 IV perfecto menos?"): lo que cuenta es lo que tienen los dos
             * juntos. Lo que trae que no tiene ninguno, lo que pasa a estar en los dos, la naturaleza, lo que se pierde
             * del todo y, si pierde algo que el otro tiene, que lo sigue teniendo; y lo que se ahorra.
             */
            private fun rowWhy(layer: IvSolver.Layer, mf: Int, mm: Int, nat: Int, slot: Int, g: Int, cm: Int, cn: Int): String? {
                val mine = if (slot == 0) mf else mm
                val other = if (slot == 0) mm else mf
                val gained = cm and (mf or mm).inv()
                val shared = cm and other and mine.inv()
                val lost = mine and cm.inv()
                val lostAll = lost and other.inv()
                val lostKept = lost and other
                fun chips(mask: Int) = joinAnd((0 until p.k).filter { (mask shr it) and 1 == 1 }.map { statChip(it) })
                fun lo(mask: Int) = if (Integer.bitCount(mask) == 1) "lo" else "los"
                val kind = if (slot == 0) layer.f.kind else layer.m.kind
                val otherKind = if (slot == 0) layer.m.kind else layer.f.kind
                fun word(k: SlotKind, s: Int) = when (k) {
                    SlotKind.DITTO -> "el Ditto"
                    SlotKind.GENDERLESS -> if (s == 0) "uno" else "el otro"
                    else -> if (s == 0) "la madre" else "el padre"
                }
                val parts = ArrayList<String>()
                if (gained != 0) parts += "trae ${chips(gained)}, que no tiene ninguno"
                if (shared != 0) parts += "${chips(shared)} en los dos"
                if (target.natures.isNotEmpty() && p.trackNature) {
                    val had = if (slot == 0) (nat shr 1) and 1 else nat and 1
                    if (had == 0 && cn == 1) parts += "gana la naturaleza"
                    if (had == 1 && cn == 0) parts += "pierde la naturaleza"
                }
                if (lostAll != 0) parts += "pierde ${chips(lostAll)} (solo ${lo(lostAll)} tenía ${word(kind, slot)})"
                if (lostKept != 0 && (gained != 0 || lostAll != 0)) parts += "${chips(lostKept)}, ${lo(lostKept)} sigue teniendo ${word(otherKind, 1 - slot)}"
                val stay = solver.actionValue(layer, mf, mm, nat, g, cm, cn, 0)
                val after = solver.actionValue(layer, mf, mm, nat, g, cm, cn, slot + 1)
                if (after < stay && stay < Double.MAX_VALUE / 2) parts += "≈ ${fmtSaving(stay - after)} menos"
                return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")?.replaceFirstChar { it.uppercase() }
            }

            /**
             * La receta (0.21.0): desde lo más probable de cada padre (lo que se sabe de él; de un salvaje, lo que
             * suele salir), cada fase con los objetos que mejor van, las crías que hacen avanzar y la que lo más
             * probable es que salga antes; se sigue esa hasta la buena.
             */
            fun recipe(): List<RecipeStage> {
                val K = p.masks
                val ab = abilityChance()
                val ec = rules.everstoneChance
                var layer = l
                var a = sf.indices.maxByOrNull { sf[it] } ?: return emptyList()
                var b = sm.indices.maxByOrNull { sm[it] } ?: return emptyList()
                var fWho = c.f.owned?.let { "tu ${it.label}" } ?: "${c.f.label} (por conseguir)"
                var mWho = c.m.owned?.let { "tu ${it.label}" } ?: "${c.m.label} (por conseguir)"
                val out = ArrayList<RecipeStage>()
                for (stage in 0 until 10) {
                    val mf = a shr 1
                    val mm = b shr 1
                    val nat = natIdx(a, b)
                    val items = solver.bestItems(layer, mf, mm, nat)
                    val holderGood = when (items.everstone) {
                        0 -> a and 1 == 1 || !p.trackNature
                        1 -> b and 1 == 1 || !p.trackNature
                        else -> false
                    }
                    val pn = when {
                        p.natureRate >= 1.0 -> 1.0
                        items.everstone >= 0 -> if (holderGood) ec + (1 - ec) * p.natureRate else (1 - ec) * p.natureRate
                        else -> p.natureRate
                    }
                    var pFinal = 0.0
                    var pDiscard = 0.0
                    var checkPerEgg = 0.0
                    val keepP = DoubleArray(2)
                    val keepPn = Array(2) { DoubleArray(2) }
                    val keepSets = Array(2) { HashSet<Int>() }
                    val keepG = IntArray(2) { -1 }
                    // Cada cambio posible (sitio, máscara, naturaleza) y lo que sale.
                    val moves = HashMap<Int, Double>()
                    for (g in 0..2) {
                        val pg = solver.genderChance(g)
                        if (pg <= 0) continue
                        for (cn in 0..1) {
                            val pnat = if (cn == 1) pn else 1 - pn
                            if (pnat <= 0) continue
                            for (cm in 0 until K) {
                                var prob = pg * pnat * solver.maskChance(items.power, mf, mm, cm)
                                if (prob <= 1e-15) continue
                                checkPerEgg += prob * solver.checkCost(layer, mf, mm, nat, items, g, cm, cn)
                                val genderOk = when (target.gender) {
                                    'F' -> g == 0
                                    'M' -> g == 1
                                    else -> true
                                }
                                if (cm == p.full && cn == 1 && genderOk) {
                                    pFinal += prob * ab
                                    prob *= 1 - ab
                                    if (prob <= 1e-15) continue
                                }
                                val d = solver.decide(layer, mf, mm, nat, g, cm, cn)
                                if (d < 0) pDiscard += prob
                                else {
                                    keepP[d] += prob
                                    keepPn[d][cn] += prob
                                    keepSets[d] += cn * K + cm
                                    keepG[d] = g
                                    val key = (d * 2 + (if (p.trackNature) cn else 0)) * K + cm
                                    moves[key] = (moves[key] ?: 0.0) + prob
                                }
                            }
                        }
                    }
                    val pChange = pFinal + keepP.sum()
                    if (pChange <= 1e-12) break
                    val eggs = 1 / pChange
                    val seconds = eggs * (p.eggSeconds(layer.eggChance) + checkPerEgg)
                    val titles = listOf("En lugar de la madre", "En lugar del padre").mapIndexed { slot, t ->
                        when ((if (slot == 0) layer.f else layer.m).kind) {
                            SlotKind.DITTO -> "En lugar del Ditto"
                            SlotKind.GENDERLESS -> "En lugar de uno de los dos"
                            else -> t
                        }
                    }
                    val sure = solver.certainMask(items, mf, mm)
                    val why = { slot: Int, g: Int, cm: Int, cn: Int -> rowWhy(layer, mf, mm, nat, slot, g, cm, cn) }
                    val wants = groups(pFinal, keepP, keepPn, keepSets, keepG, pDiscard, titles, sure, null, why).filter { it.kind != VerdictKind.DISCARD }
                    val top = moves.maxByOrNull { it.value }
                    val final = top == null || pFinal >= top.value
                    val mother = RecipeParent(roleOf(layer.f.kind, true), fWho, parentChips(a))
                    val father = RecipeParent(roleOf(layer.m.kind, false), mWho, parentChips(b))
                    val likely = if (final) null else {
                        val key = top!!.key
                        val cm = key % K
                        val slot = (key / K) / 2
                        val cn = (key / K) % 2
                        val sex = when (keepG[slot]) {
                            0 -> "Una hembra"
                            1 -> "Un macho"
                            else -> "Una cría"
                        }
                        val nature = when {
                            cn != 1 || target.natures.isEmpty() || !p.trackNature -> ""
                            target.natures.size <= 2 -> " " + shortNatures()
                            else -> " de naturaleza buena"
                        }
                        val stats = (0 until p.k).filter { (cm shr it) and 1 == 1 }.map { statChip(it) }
                        val with = if (stats.isEmpty()) "" else " con " + stats.joinToString(" · ")
                        val becomes = if (slot == 0) {
                            if (layer.f.kind == SlotKind.GENDERLESS) "en lugar de uno" else "nueva madre"
                        } else "nuevo padre"
                        "$sex$nature$with → $becomes (${pctOfChange(top.value / pChange)} de las veces)"
                    }
                    out += RecipeStage(mother, father, itemsText(items, layer), eggs, seconds, wants, likely, checksText(items, mf, mm), final,
                        sureIv(sure, items.powerStat, deSlot(slotIn(layer, maxOf(items.powerSlot, 0)))))
                    if (final) break
                    val key = top!!.key
                    val cm = key % K
                    val slot = (key / K) / 2
                    val cn = (key / K) % 2
                    if (slot == 0) {
                        layer = layer.afterF ?: break
                        a = cm * 2 + cn
                        fWho = "una cría"
                    } else {
                        layer = layer.afterM ?: break
                        b = cm * 2 + cn
                        mWho = "una cría"
                    }
                }
                return out
            }

            private fun pctOfChange(x: Double): String = pctText(x * 100)

            private fun roleOf(kind: SlotKind, first: Boolean): String = when (kind) {
                SlotKind.FEMALE -> "Madre"
                SlotKind.MALE -> "Padre"
                SlotKind.DITTO -> "Ditto"
                SlotKind.GENDERLESS -> if (first) "Uno" else "Otro"
            }

            /** Lo que tiene un padre en un estado: su naturaleza (si cuenta) y sus stats buenos. */
            private fun parentChips(state: Int): List<String> = buildList {
                if (p.trackNature && target.natures.isNotEmpty()) add(if (state and 1 == 1) shortNatures() else "Otra naturaleza")
                val good = (0 until p.k).filter { ((state shr 1) shr it) and 1 == 1 }.map { statChip(it) }
                if (good.isEmpty()) add("Ningún IV") else addAll(good)
            }

            /** "la madre", "el padre", "el Ditto": quien está ahora en ese sitio. */
            private fun slotIn(layer: IvSolver.Layer, slot: Int): String = when ((if (slot == 0) layer.f else layer.m).kind) {
                SlotKind.FEMALE -> "la madre"
                SlotKind.MALE -> "el padre"
                SlotKind.DITTO -> "el Ditto"
                SlotKind.GENDERLESS -> if (slot == 0) "uno" else "el otro"
            }

            private fun itemsText(items: IvSolver.Items, layer: IvSolver.Layer): String? {
                val parts = ArrayList<String>()
                if (items.everstone >= 0) parts += "Piedra Eterna en ${slotIn(layer, items.everstone)}"
                if (items.powerStat >= 0) parts += BreedItems.name(BreedItems.POWER[items.powerStat]) + " en " + slotIn(layer, items.powerSlot)
                return parts.joinToString(" · ").ifEmpty { null }
            }

            /** Cómo mirar las crías con estos objetos: lo que pasa seguro, el juez y subirlas de nivel. */
            private fun checksText(items: IvSolver.Items, mf: Int, mm: Int): List<String> {
                val out = ArrayList<String>()
                val sure = solver.certainMask(items, mf, mm)
                val check = solver.toCheck(items, mf, mm)
                fun names(mask: Int) = joinAnd((0 until p.k).filter { (mask shr it) and 1 == 1 }.map { STAT_NAMES[statIdx[it]] })
                if (sure != 0) out += "${names(sure)}: pasa seguro con el recio, no hay que mirarlo."
                if (check[0] != 0) out += "${names(check[0])}: con el juez, de una vez."
                if (check[1] != 0) {
                    val js = (0 until p.k).filter { (check[1] shr it) and 1 == 1 }
                    val onlyIf = if (check[0] != 0) "; solo si, con lo que diga el juez, aún te puede servir." else "."
                    // En el Metro Batalla (a nivel 50) los que se ven ahí; los demás, subiéndola.
                    val subway = js.filter { levelRead(statIdx[it]).subway }
                    val up = js.filter { !levelRead(statIdx[it]).subway }
                    val mask = { l: List<Int> -> l.fold(0) { m, j -> m or (1 shl j) } }
                    if (subway.isNotEmpty()) out += "${names(mask(subway))}: llevándola al Metro Batalla, donde está a nivel 50$onlyIf"
                    if (up.isNotEmpty()) {
                        val reads = up.map { levelRead(statIdx[it]) }
                        val lv = reads.maxOf { it.level }
                        val worst = reads.maxBy { it.level }
                        val how = if (worst.withCandies) "${worst.candies} Caramelos Raros, guardando antes y reiniciando"
                        else "≈ ${fmtCount(worst.steps)} pasos en la guardería (no tienes caramelos bastantes)"
                        out += "${names(mask(up))}: subiéndola a nivel $lv ($how)$onlyIf"
                    }
                }
                return out
            }

            /** Lo que se busca de un stat: "PS 31", "Vel 0". */
            fun statChip(j: Int): String = "${STAT_NAMES[statIdx[j]]} ${target.ivs[statIdx[j]].label}"

            /**
             * Las crías que sirven, juntas por lo que se hace: la buena, en lugar de cada padre y las demás. En lugar de
             * un padre (0.21.1), por naturaleza: con la buena, con otra (o con cualquiera, si da lo mismo), cada una con
             * sus filas de lo mínimo (con más, también vale), sin lo que tienen todas ([sure]).
             */
            private fun groups(
                pFinal: Double, keepP: DoubleArray, keepPn: Array<DoubleArray>, keepSets: Array<HashSet<Int>>, keepG: IntArray,
                pDiscard: Double, titles: List<String>, sure: Int, nearly: String? = null,
                why: ((slot: Int, g: Int, cm: Int, cn: Int) -> String?)? = null,
            ): List<UsefulChild> {
                val K = p.masks
                val ab = abilityChance()
                val natureMatters = target.natures.isNotEmpty() && p.trackNature
                // Todas las columnas, también la del recio (0.21.5): sale en cada fila como segura.
                val cols = (0 until p.k).toList()
                val columns = cols.map { UsefulColumn(STAT_NAMES[statIdx[it]], target.ivs[statIdx[it]].label, sure = (sure shr it) and 1 == 1) }
                val out = ArrayList<UsefulChild>()
                if (pFinal > 0) {
                    val final = buildList {
                        when (target.gender) {
                            'F' -> add("Hembra")
                            'M' -> add("Macho")
                        }
                        if (target.natures.isNotEmpty()) add(shortNatures())
                        for (s in statIdx) add("${STAT_NAMES[s]} ${target.ivs[s].label}")
                        if (target.ability != null && ab < 1) add(dex.abilityName(target.ability))
                        if (isEmpty()) add("Cualquiera")
                    }
                    out += UsefulChild(VerdictKind.FINAL, "¡La buena!", null, pFinal, chips = final)
                }
                // Las filas de lo mínimo con una naturaleza (-1: cualquiera): las que no tienen otra con menos.
                fun rows(set: Set<Int>, cn: Int): List<List<Int>> {
                    val masks = set.filter { cn < 0 || it / K == cn }.map { (it % K) and sure.inv() }.toSet()
                    val minimal = masks.filter { m -> masks.none { o -> o != m && (o and m) == o } }
                    return minimal.map { m -> cols.indices.filter { (m shr cols[it]) and 1 == 1 } }
                        .sortedWith { a, b -> if (a.size != b.size) a.size - b.size else compareRows(a, b) }
                }
                for (slot in 0..1) {
                    if (keepP[slot] <= 0) continue
                    val set = keepSets[slot]
                    val lead = when (keepG[slot]) {
                        0 -> "Hembra"
                        1 -> "Macho"
                        else -> null
                    }
                    // El porqué de cada fila, con lo mínimo de ella (y lo seguro); "cualquier naturaleza", sin la buena.
                    fun whys(rows: List<List<Int>>, cn: Int) = if (why == null) emptyList() else rows.map { r ->
                        why(slot, maxOf(keepG[slot], 0), r.fold(sure) { m, j -> m or (1 shl cols[j]) }, cn)
                    }
                    val blocks = if (!natureMatters) rows(set, -1).let { listOf(UsefulBlock(null, false, keepP[slot], it, whys(it, 0))) } else {
                        val good = rows(set, 1)
                        val other = rows(set, 0)
                        when {
                            // Si con otra naturaleza sirven las mismas, da igual la naturaleza.
                            other.isNotEmpty() && other.toSet() == good.toSet() ->
                                listOf(UsefulBlock("Cualquier naturaleza", false, keepP[slot], other, whys(other, 0)))
                            else -> buildList {
                                if (good.isNotEmpty()) add(UsefulBlock(shortNatures(), true, keepPn[slot][1], good, whys(good, 1)))
                                if (other.isNotEmpty()) add(UsefulBlock("Otra naturaleza", false, keepPn[slot][0], other, whys(other, 0)))
                            }
                        }
                    }
                    out += UsefulChild(VerdictKind.KEEP, titles[slot], lead, keepP[slot], blocks = blocks, columns = columns, note = eggRateNote(slot))
                }
                out += UsefulChild(VerdictKind.DISCARD, "Las demás: descártalas", null, pDiscard, note = nearly)
                return out
            }

            private fun compareRows(a: List<Int>, b: List<Int>): Int {
                for (i in a.indices) if (a[i] != b[i]) return a[i] - b[i]
                return 0
            }

            // ---------- Lo que se ve de la cría (0.20.0) ----------

            private val base: List<Int> = egg.stats

            /** Lo que se sabe de cada stat que pides con lo que apuntas; null si lo apuntado no cuadra. */
            fun read(child: NewChild): Map<Int, StatRead>? {
                val seen = child.seen
                val poss = if (seen.empty) null else IvDeduce.possible(base, child.nature, seen)
                if (poss != null && IvDeduce.contradiction(poss)) return null
                return statIdx.associate { s ->
                    val range = target.ivs[s]
                    val ded = poss?.let { IvDeduce.status(it[s], range) }
                    // El del recio (0.21.1): si no se ve ni se marca, vale seguro.
                    val sure = (sureMask shr statIdx.indexOf(s)) and 1 == 1
                    val assumed = ded == null && child.good[s] == null && sure
                    val good = ded ?: child.good[s] ?: (if (assumed) true else null)
                    val possible = if (assumed) sureWith() else poss?.get(s)?.takeIf { a -> a.any { !it } }?.let { "IV " + IvDeduce.describe(it) }
                    val hint = if (good != null) null else lookHint(s, child, poss?.get(s) ?: BooleanArray(32) { true })
                    val ivs = poss?.get(s)?.let { a -> (0..31).filter { a[it] } }?.takeIf { it.size < 32 }
                    s to StatRead(good, ded != null || assumed, possible, hint, ivs?.minOrNull(), ivs?.maxOrNull())
                }
            }

            /** "Seguro con el Brazal Recio de la madre (tu Ferroseed)". */
            private fun sureWith(): String? = planItems?.let { items ->
                val item = BreedItems.name(BreedItems.POWER[items.powerStat])
                "Seguro con ${if (item.endsWith("Recia")) "la" else "el"} $item ${ofWho(items.powerSlot)}"
            }

            /** Qué mirar de un stat que aún no se sabe: su valor al nivel que tiene ("con Df 6, no vale"). */
            private fun lookHint(s: Int, child: NewChild, poss: BooleanArray): String? {
                val seen = child.seen
                val name = STAT_NAMES[s]
                if (s != 0 && child.nature == null) return "Con su naturaleza, su $name dice si vale."
                if (seen.stats[s] != null) return null
                val (good, bad) = IvDeduce.split(s, base[s], child.nature, poss, target.ivs[s], seen.level) ?: return null
                val parts = buildList {
                    if (bad.isNotEmpty()) add("con ${IvDeduce.joinOr(bad.sorted().map { "$it" })}, no vale")
                    if (good.isNotEmpty()) add("con ${IvDeduce.joinOr(good.sorted().map { "$it" })}, vale")
                }
                if (parts.isEmpty()) return null
                return "Su $name a nivel ${seen.level}: " + parts.joinToString("; ") + "."
            }

            /**
             * Cómo saber lo que falta de los stats que aún no se saben: la característica (si buscas un 31), subirla de
             * nivel sin combatir (a qué nivel y con qué stat vale) y el juez (Blanco).
             */
            fun checks(child: NewChild, unknown: List<Int>): List<String> {
                if (unknown.isEmpty()) return emptyList()
                val seen = child.seen
                val poss = IvDeduce.possible(base, child.nature, seen)
                val out = ArrayList<String>()
                val want31 = unknown.filter { target.ivs[it].min >= 31 }
                if (seen.characteristic == null && want31.isNotEmpty()) {
                    out += "Mira su característica (en su ficha, con la naturaleza): si no es una de estas, no tiene ningún 31: " +
                        IvDeduce.joinOr(Characteristic.WITH_31.map { "«${it.text}»" }) + "."
                }
                // El juez (Blanco): lo que diría seguro. Si ya está (tras los créditos), antes que subirla de nivel.
                var judgeLine: String? = null
                var judged: List<Int> = emptyList()
                val judgeNow = input.badges == null || input.badges >= Progress.FINISHED
                if (isWhite) {
                    val tells = unknown.associateWith { IvDeduce.judgeTells(poss[it], target.ivs[it]) }
                    val yes = unknown.filter { tells[it] != null }
                    judged = yes
                    if (yes.isNotEmpty()) {
                        val later = if (judgeNow) " (tras los créditos)" else " (cuando acabes la historia)"
                        val words = yes.flatMap { tells[it].orEmpty() }.distinct().sorted().map { "«${JudgeSaid.TIER_WORDS[it]}»" }
                        val names = yes.map { LONG_STATS[it] }
                        judgeLine = "Llévala al juez de la Estación Engranaje$later: " +
                            (if (yes.size == 1) "si nombra su ${names[0]} y dice que es ${IvDeduce.joinOr(words)}, vale; si no, no."
                            else "vale cada uno de ${joinAnd(names)} que nombre diciendo ${IvDeduce.joinOr(words)} (nombra todos los que empatan); los que no nombre, no.")
                    }
                }
                // Subirla de nivel: a qué nivel se lee cada uno. Con caramelos de sobra (guardando y reiniciando), antes
                // que nada; si no, el juez primero si ya está.
                val (levels, covered) = levelCheck(child, unknown, poss)
                val judgeFirst = judgeLine != null && judgeNow && !covered
                // El Metro Batalla (0.21.4): a nivel 50, sin caramelos ni pasos. Delante si ve todo lo que falta; con el
                // juez si cada uno mira lo suyo (el juez, los 31; el Metro Batalla, el "≥ 30").
                val sub = subwayCheck(child, unknown, poss, if (judgeLine != null) judged else emptyList())
                val together = sub != null && sub.third
                val judgeB = judgeLine?.let { if (together) listOf(it, sub!!.first) else listOf(it) }
                val subB = sub?.takeIf { !together }?.first?.let { listOf(it) }
                val levB = levels.takeIf { it.isNotEmpty() }
                val order = when {
                    judgeFirst -> listOf(judgeB, subB, levB)
                    covered -> listOf(levB, subB, judgeB)
                    sub?.second == true -> listOf(subB, levB, judgeB)
                    else -> listOf(levB, subB, judgeB)
                }
                order.filterNotNull().forEachIndexed { i, b ->
                    out += if (i == 0) b else listOf("O " + b[0].replaceFirstChar { it.lowercase() }) + b.drop(1)
                }
                return out
            }

            /**
             * En el Metro Batalla (0.21.4, suyo: "puedo ver los stats de un Pokémon a nivel 50 usando el metro batalla de
             * truco"): lo que se ve ahí de lo que falta, con qué valores vale; y si se ve todo.
             */
            private fun subwayCheck(child: NewChild, unknown: List<Int>, poss: Array<BooleanArray>, judged: List<Int>): Triple<String, Boolean, Boolean>? {
                val parts = unknown.mapNotNull { s -> subwayTells(s, poss[s], child.nature)?.let { s to it } }
                if (parts.isEmpty()) return null
                // Con el juez: cada uno lo suyo (no son dos formas de lo mismo).
                val together = judged.isNotEmpty() && parts.none { it.first in judged }
                val missing = unknown.filter { s -> parts.none { it.first == s } && (!together || s !in judged) }
                val what = if (parts.size == 1) "con ${if (together) "" else STAT_NAMES[parts[0].first] + " "}${valuesText(parts[0].second)}, vale; si no, no."
                else "vale cada uno con " + joinAnd(parts.map { (s, lc) -> "${STAT_NAMES[s]} ${valuesText(lc)}" }) + "."
                val rest = when {
                    missing.isEmpty() -> ""
                    missing.size == 1 -> " Su ${STAT_NAMES[missing[0]]} no se ve ahí del todo."
                    else -> " Sus ${joinAnd(missing.map { STAT_NAMES[it] })} no se ven ahí del todo."
                }
                val text = if (together) {
                    val names = joinAnd(parts.map { STAT_NAMES[it.first] })
                    "${if (parts.size == 1) "Su" else "Sus"} $names, en el Metro Batalla (Ciudad Mayólica), donde está a nivel 50: $what$rest"
                } else "Llévala al Metro Batalla (Ciudad Mayólica), donde está a nivel 50, y mira sus stats: $what$rest"
                return Triple(text, missing.isEmpty(), together)
            }

            /**
             * Subirla de nivel sin combatir: a qué nivel se lee cada stat que falta (de menos a más; al primero que no
             * valga, ya sabes), con cuántos Caramelos Raros o pasos de guardería. Con los caramelos que tienes (suyo,
             * 0.20.0: "para poder hacer soft reset usando caramelos"): guardar, subirla, mirar y reiniciar sin guardar,
             * y los caramelos vuelven; a qué nivel llegas y qué se ve ahí. Devuelve también si con tus caramelos se ve
             * todo lo que falta.
             */
            private fun levelCheck(child: NewChild, unknown: List<Int>, poss: Array<BooleanArray>): Pair<List<String>, Boolean> {
                val nature = child.nature
                val from = child.seen.level
                val readable = unknown.filter { it == 0 || nature != null }
                val reads = readable.mapNotNull { s ->
                    IvDeduce.levelToTell(s, base[s], nature, poss[s], target.ivs[s], from)?.let { s to it }
                }.sortedBy { it.second.level }
                if (reads.isEmpty()) return emptyList<String>() to false
                val grw = egg.speciesEntry.grw
                fun steps(a: Int, b: Int) = IvDeduce.experience(grw, b) - IvDeduce.experience(grw, a)
                fun candiesText(n: Int) = "$n Caramelo${if (n == 1) "" else "s"} Raro${if (n == 1) "" else "s"}"
                val out = ArrayList<String>()
                val candies = child.candies
                if (candies != null && candies > 0) {
                    val reach = minOf(100, from + candies)
                    val shown = reads.map { it.first }.toSet()
                    // Un nivel al que se vea todo lo que falta, a tu alcance: una sola vez.
                    val all = ((from + 1)..reach).firstNotNullOfOrNull { level ->
                        val parts = reads.map { (s, _) -> IvDeduce.tellsAt(s, base[s], nature, poss[s], target.ivs[s], level)?.let { "${STAT_NAMES[s]} ${valuesText(it)}" } }
                        if (parts.all { it != null } && shown.size == unknown.size) level to parts.filterNotNull() else null
                    }
                    val reset = "reinicia sin guardar (L + R + Start + Select): los caramelos vuelven"
                    if (all != null) {
                        val (level, parts) = all
                        out += "Con tus caramelos: guarda, dale ${candiesText(level - from)} (hasta nivel $level), mira y $reset. Vale con ${joinAnd(parts)}."
                        return out to true
                    }
                    val near = reads.filter { it.second.level <= reach }
                    val far = reads.filter { it.second.level > reach }
                    if (near.isNotEmpty()) {
                        out += "Con tus ${candiesText(candies)} llegas a nivel $reach. Guarda, súbela de uno en uno mirando sus stats y $reset."
                        near.forEachIndexed { i, (s, lc) ->
                            val n = lc.level - from
                            val count = if (i == 0) candiesText(n) else "$n en total"
                            out += "A nivel ${lc.level} ($count): con ${STAT_NAMES[s]} ${valuesText(lc)}, vale; si no, no."
                        }
                    }
                    for ((s, lc) in far) {
                        // Lo que ya se ve a tu alcance, aunque no del todo.
                        val part = IvDeduce.split(s, base[s], nature, poss[s], target.ivs[s], reach)?.second?.takeIf { it.isNotEmpty() }
                        out += "Su ${STAT_NAMES[s]} se ve del todo a nivel ${lc.level}: te faltan ${candiesText(lc.level - reach)} (o ≈ ${fmtCount(steps(from, lc.level))} pasos en la guardería)." +
                            (part?.let { " A nivel $reach, con ${STAT_NAMES[s]} ${IvDeduce.joinOr(it.sorted().map { v -> "$v" })}, ya no vale." } ?: "")
                    }
                    return out to (far.isEmpty() && reads.size == unknown.size)
                }
                out += "Súbela de nivel sin combatir (con Caramelos Raros o en la guardería: no dan EVs) y mira sus stats" +
                    (if (eggMoves.isNotEmpty()) " (en la guardería, si ya sabe cuatro movimientos, al aprender uno olvida el primero)" else "") + ":"
                var prev = from
                for ((s, lc) in reads) {
                    val n = lc.level - prev
                    val how = if (lc.level == prev) "ahí mismo" else {
                        val more = if (prev == from) "" else " más"
                        "${candiesText(n)}$more o ≈ ${fmtCount(steps(prev, lc.level))} pasos$more"
                    }
                    out += "A nivel ${lc.level} ($how): con ${STAT_NAMES[s]} ${valuesText(lc)}, vale; si no, no."
                    prev = lc.level
                }
                if (candies == null) out += "Si guardas antes y reinicias después sin guardar, los caramelos no se gastan: di cuántos tienes y te digo hasta dónde llegas."
                return out to false
            }

            /** Los valores del stat que dicen que vale: "82 o más", "40 o menos", "57 o 58". */
            private fun valuesText(lc: LevelCheck): String {
                val g = lc.goodStats
                val b = lc.badStats
                return when {
                    g.min() > b.max() -> "${g.min()} o más"
                    g.max() < b.min() -> "${g.max()} o menos"
                    else -> IvDeduce.joinOr(g.map { "$it" })
                }
            }

            override fun verdict(child: NewChild): ChildVerdict {
                val reads = read(child) ?: return ChildVerdict(
                    VerdictKind.NEED_INFO, "Algo no cuadra",
                    listOf(
                        "Con lo que has puesto, algún stat no puede salir con ningún IV. Revisa el nivel, los stats y la naturaleza" +
                            " (y que no haya combatido: los EVs cambian los stats).",
                    ),
                )
                val merged = HashMap<Int, Boolean>()
                for ((s, r) in reads) r.good?.let { merged[s] = it }
                val v = decide(child.copy(good = merged))
                val unknown = statIdx.filter { merged[it] == null }
                val checks = if (v.kind == VerdictKind.DEPENDS) checks(child, unknown) else emptyList()
                return v.copy(reads = reads, checks = checks, against = against(), ivRanges = ivRanges(child, merged))
            }

            /**
             * Lo que se sabe de sus seis IV (0.21.3), para guardarlo al quedársela: de los que pides, lo que vale o
             * no ([merged]: lo que se ve, lo marcado y el del recio); de todos, lo que dicen sus stats, su
             * característica y el juez. Solo los que no son 0-31.
             */
            private fun ivRanges(child: NewChild, merged: Map<Int, Boolean>): Map<Int, IntRange> {
                val poss = if (child.seen.empty) null else IvDeduce.possible(base, child.nature, child.seen)
                val out = HashMap<Int, IntRange>()
                for (s in 0 until 6) {
                    val allowed = BooleanArray(32) { poss?.get(s)?.get(it) ?: true }
                    val r = target.ivs[s]
                    if (!r.any) when (merged[s]) {
                        true -> for (iv in 0..31) if (!r.accepts(iv)) allowed[iv] = false
                        false -> for (iv in 0..31) if (r.accepts(iv)) allowed[iv] = false
                        null -> {}
                    }
                    val first = allowed.indexOfFirst { it }
                    val last = allowed.indexOfLast { it }
                    if (first < 0) continue
                    if (first > 0 || last < 31) out[s] = first..last
                }
                return out
            }

            /** Contra qué pareja se juzga: la de la guardería (si la has dicho) o la del plan. */
            private fun against(): String {
                val fromDaycare = target.daycare.size == 2 && target.daycare.toSet() == setOf(c.f.owned?.buildId, c.m.owned?.buildId)
                return (if (fromDaycare) "Con los de la guardería: " else "Con la pareja del plan: ") + "${who(0)} y ${who(1)}." +
                    (if (fromDaycare) "" else " Si tienes otros en la guardería, dilo en «Lo que tienes».")
            }

            private fun decide(child: NewChild): ChildVerdict {
                val g = when {
                    genderless -> 2
                    egg.genderRate == 0 -> 1
                    egg.genderRate == 8 -> 0
                    child.gender == 'F' -> 0
                    child.gender == 'M' -> 1
                    else -> return ChildVerdict(VerdictKind.NEED_INFO, "¿Es macho o hembra?",
                        listOf("Según el sexo, puede ocupar el sitio de la madre o el del padre."))
                }
                if (target.natures.isNotEmpty() && child.nature == null) {
                    return ChildVerdict(VerdictKind.NEED_INFO, "¿Qué naturaleza tiene?", listOf("Cuenta: buscas ${joinNatures()}."))
                }
                if (target.ability != null && child.ability == null && abilityChance() < 1) {
                    return ChildVerdict(VerdictKind.NEED_INFO, "¿Qué habilidad tiene?", listOf("Buscas ${dex.abilityName(target.ability)}."))
                }
                val natGood = target.natures.isEmpty() || (child.nature != null && child.nature in target.natures)
                val cn = if (natGood) 1 else 0
                val genderOk = when (target.gender) {
                    'F' -> g == 0
                    'M' -> g == 1
                    else -> true
                }
                val abilityOk = target.ability == null || abilityChance() >= 1 || child.ability == target.ability
                var good = 0
                val unknown = ArrayList<Int>()
                statIdx.forEachIndexed { j, s ->
                    when (child.good[s]) {
                        true -> good = good or (1 shl j)
                        false -> {}
                        null -> unknown += j
                    }
                }
                // Cada caso de lo que no se sabe (máscara de los no sabidos que valen) → qué hacer: 2 es la buena.
                val cases = HashMap<Int, Triple<Int, Double, Double>>()
                for (sub in 0 until (1 shl unknown.size)) {
                    var cm = good
                    unknown.forEachIndexed { i, j -> if ((sub shr i) and 1 == 1) cm = cm or (1 shl j) }
                    cases[sub] = if (cm == p.full && natGood && genderOk && abilityOk) Triple(2, 0.0, 0.0) else best(g, cm, cn)
                }
                val la = if (g == 0) "la" else "lo"
                fun actionText(a: Int): String = when (a) {
                    2 -> "¡es la buena!"
                    0 -> "quédate$la en lugar ${ofWho(0)}"
                    1 -> "quédate$la en lugar ${ofWho(1)}"
                    else -> "descárta$la"
                }
                fun replaced(a: Int): Pair<Long?, String?> = when (a) {
                    0 -> c.f.owned?.buildId to c.f.owned?.let { "tu ${it.label}" }
                    1 -> c.m.owned?.buildId to c.m.owned?.let { "tu ${it.label}" }
                    else -> null to null
                }
                val distinct = cases.values.map { it.first }.distinct()
                if (distinct.size == 1) {
                    val (a, before, after) = cases.values.first()
                    val (id, name) = replaced(a)
                    return when (a) {
                        2 -> ChildVerdict(VerdictKind.FINAL, "¡Es la buena!", listOf("Cumple todo lo que pides: apúnta$la y el plan acaba aquí."))
                        -1 -> ChildVerdict(VerdictKind.DISCARD, "Descárta$la", listOf(discardWhy(g, good, cn, unknown.isEmpty(), child.nature)))
                        else -> ChildVerdict(VerdictKind.KEEP, actionText(a).replaceFirstChar { it.uppercase() },
                            listOfNotNull("Lo que queda, de ≈ ${fmtHours(before)} a ≈ ${fmtHours(after)} (≈ ${fmtSaving(before - after)} menos).",
                                eggRateNote(a)), replaces = id, replacedName = name)
                    }
                }
                // Depende de lo que no se sabe: qué mirar y qué hacer en cada caso.
                val names = unknown.map { STAT_NAMES[statIdx[it]] }
                val lines = ArrayList<String>()
                for (a in listOf(2, 0, 1)) {
                    val subs = cases.filter { it.value.first == a }.keys
                    if (subs.isEmpty()) continue
                    val minimal = subs.filter { x -> subs.none { y -> y != x && (y and x) == y } }.sortedBy { Integer.bitCount(it) }
                    val conds = minimal.take(3).joinToString(", o ") { sub ->
                        val good = unknown.indices.filter { (sub shr it) and 1 == 1 }.map { names[it] }
                        when (good.size) {
                            0 -> "aunque no valga ninguno"
                            1 -> "si vale ${good[0]}"
                            else -> "si valen " + good.dropLast(1).joinToString(", ") + " y " + good.last()
                        }
                    }
                    lines += conds.replaceFirstChar { it.uppercase() } + ": " + actionText(a) + (if (a == 2) "" else ".")
                }
                if (-1 in distinct) lines += "Si no: descárta$la."
                val keeps = distinct.filter { it == 0 || it == 1 }
                val (id, name) = if (keeps.size == 1) replaced(keeps[0]) else null to null
                val each = unknown.map { "${STAT_NAMES[statIdx[it]]} ${target.ivs[statIdx[it]].label}" }
                val what = if (each.size == 1) "Mira su ${each[0]}" else "Mira sus IV: " + each.dropLast(1).joinToString(", ") + " y " + each.last()
                return ChildVerdict(VerdictKind.DEPENDS, what, lines, replaces = id, replacedName = name)
            }
        }

        /**
         * Para leer la receta (0.21.0): cómo se heredan los IV en el juego, y por qué lo que cuesta mirar va fijo con un
         * recio o al final.
         */
        fun recipeIntro(p: IvProblem): List<String> {
            if (statIdx.isEmpty()) return emptyList()
            val out = ArrayList<String>()
            out += if (rules.powerItems) {
                "Cada cría hereda 3 stats distintos, cada uno de la madre o del padre al azar; los otros 3 salen al azar (1 de cada 32 es 31, o 0). " +
                    "Con un objeto recio, ese stat es uno de los 3 y viene seguro de quien lo lleva. Por eso los IV que buscas se van juntando en los dos padres: " +
                    "cada vez que nace una cría mejor que uno de ellos, ocupa su sitio."
            } else {
                "En Perla cada cría hereda 3 stats de los padres (el 1.º de cualquiera de los 6, el 2.º de todos menos los PS, el 3.º sin PS ni Defensa; pueden repetirse), " +
                    "cada uno de la madre o del padre al azar; los demás salen al azar. Los objetos recios no pasan IV en Perla. " +
                    "Los IV que buscas se van juntando en los dos padres: cada cría mejor que uno de ellos ocupa su sitio."
            }
            if (p.k > 3 && rules.powerItems) out += "Con más de 3 IV, los que no se heredan tienen que salir al azar: por eso conviene que los dos padres los tengan todos."
            val hard = statIdx.filter { !judgeReads(it) }
            if (hard.isNotEmpty() && statIdx.size > 1) {
                fun chips(l: List<Int>) = joinAnd(l.map { "${STAT_NAMES[it]} ${target.ivs[it].label}" })
                fun ve(l: List<Int>) = if (l.size == 1) "se ve" else "se ven"
                val atSubway = hard.filter { subwayTells(it) != null }
                val onlyUp = hard - atSubway.toSet()
                val where = listOfNotNull(
                    atSubway.takeIf { it.isNotEmpty() }?.let { "${chips(it)} ${ve(it)} en el Metro Batalla (allí está a nivel 50) o subiendo la cría de nivel" },
                    onlyUp.takeIf { it.isNotEmpty() }?.let { "${chips(it)} solo ${ve(it)} subiendo la cría de nivel" },
                ).joinToString("; ")
                out += if (judgeNow) "Los 31 los dice el juez de una vez; $where. Por eso, si se puede, va fijo con su recio, " +
                    "y si no, solo se miran las crías que ya tienen lo demás."
                else "Sin el juez (${if (isWhite) "llega tras los créditos" else "en Perla no hay"}), cada IV se ve subiendo la cría de nivel" +
                    (if (atSubway.isNotEmpty()) " (${chips(atSubway)}, también en el Metro Batalla, donde está a nivel 50)" else "") +
                    ": lo que pasa seguro con un recio no hay que mirarlo."
            }
            return out
        }

        /** Si lo de qué crías sirven es de media: lo que falta saber de los padres (los IV, la naturaleza con piedra). */
        fun usefulNote(c: Combo): String? {
            if (statIdx.isEmpty()) return null
            val missing = listOf(c.f, c.m).mapIndexedNotNull { slot, par ->
                if (par.mask != null) null
                else par.owned?.let { "de tu ${it.label}" } ?: (ofSlot(slot, c) + " (por conseguir)")
            }
            if (missing.isEmpty()) return null
            val who = if (missing.size == 2 && c.f.owned == null && c.m.owned == null) "de los dos padres (por conseguir)" else joinAnd(missing)
            return "Es de media: aún no sé los IV $who. Cuando los apuntes en Tus Pokémon, se afina."
        }

        /**
         * Lo que se puede mirar al nacer (0.20.0): si buscas un 31, la característica; y los stats a nivel 1 que
         * descartan (con la naturaleza que pides, si es una; si no, solo los PS, que no dependen de ella).
         */
        fun atBirth(): List<String> {
            val egg = eggMon ?: return emptyList()
            if (statIdx.isEmpty()) return emptyList()
            val out = ArrayList<String>()
            if (statIdx.any { target.ivs[it].min >= 31 }) {
                out += "La característica (en su ficha): solo pueden tener un 31 las de " +
                    IvDeduce.joinOr(Characteristic.WITH_31.map { "«${it.text}»" }) + "."
            }
            val nature = target.natures.singleOrNull()
            val all = BooleanArray(32) { true }
            val parts = ArrayList<String>()
            for (s in statIdx) {
                if (s != 0 && nature == null) continue
                val (good, bad) = IvDeduce.split(s, egg.stats[s], nature, all, target.ivs[s], 1) ?: continue
                if (bad.isEmpty()) continue
                parts += "${STAT_NAMES[s]} ${IvDeduce.joinOr(bad.sorted().map { "$it" })}" + if (good.isNotEmpty()) " (con ${IvDeduce.joinOr(good.sorted().map { "$it" })}, vale)" else ""
            }
            if (parts.isNotEmpty()) {
                out += "A nivel 1" + (nature?.let { ", ${it.label}" } ?: "") + ", no vale con " + joinAnd(parts) + "."
            }
            if (statIdx.any { it != 0 } && nature == null && target.natures.size != 1) {
                out += "Sus stats a nivel 1 dicen más según su naturaleza: apúntalos en «Cría nueva»."
            }
            return out
        }

        /** El tiempo esperado de la cría desde estos padres (de media sobre sus IV si no se saben). */
        fun expected(solver: IvSolver, f: Parent, m: Parent): Double {
            val l = solver.layer(f.slot, m.slot)
            val sf = states(f, solver.p)
            val sm = states(m, solver.p)
            var sum = 0.0
            for (a in sf.indices) {
                if (sf[a] <= 0) continue
                for (b in sm.indices) {
                    if (sm[b] <= 0) continue
                    val v = solver.value(l, a shr 1, b shr 1, natIdx(a, b))
                    if (v == Double.MAX_VALUE) return Double.MAX_VALUE
                    sum += sf[a] * sm[b] * v
                }
            }
            return sum
        }

        // ---------- El plan ----------

        fun run(): BreedPlan {
            val m = targetMon
            if (m == null) {
                problems += "Ese Pokémon no está en ${input.game.n}."
                return BreedPlan(target, null, emptyList(), emptyList(), emptyList(), problems, notes)
            }
            for ((s, r) in target.ivs.withIndex()) if (r.count == 0) problems += "${STAT_NAMES[s]}: ningún IV cabe en ${r.label}."
            if (target.ability != null && abilityChance() == 0.0) {
                problems += "${dex.abilityName(target.ability)}: es su habilidad oculta; en ${input.game.n} solo vendría de una hembra que la tenga (del Dream World)."
            }
            sortMoves()
            val egg = eggMon
            // Sin hembras (sin sexo o siempre macho), con Ditto.
            val breedable = egg != null && (mothers.isNotEmpty() || ((genderless || egg.genderRate == 0) && family.any { breeding.breedable(it) }))
            when (target.gender) {
                'F' -> if (genderless || m.genderRate == 0) problems += "${m.name} no puede ser hembra."
                'M' -> if (genderless || m.genderRate == 8) problems += "${m.name} no puede ser macho."
            }
            INCENSE[breeding.root(m.number)]?.let { inc ->
                if (egg != null && egg.number != breeding.root(m.number)) notes += "Si quieres que nazca ${species[breeding.root(m.number)]?.name}, la madre tiene que llevar el $inc."
            }
            if (problems.isNotEmpty()) return BreedPlan(target, null, emptyList(), emptyList(), later + evolveSteps(), problems, notes)
            alreadyHave(m)?.let { return it }
            tooLateNote(m)
            askMissing()

            val options = ArrayList<PlanOption>()
            if (breedable) options += breedOptions(egg!!)
            catchDirectly()?.let { options += it }
            val sorted = options.filter { it.seconds < Double.MAX_VALUE / 2 }.sortedWith(compareBy({ !it.now }, { it.seconds }))
            if (sorted.isEmpty()) {
                if (!breedable) problems += "${m.name} no se puede criar y no sale para atraparlo así en ${input.game.n}."
                else problems += noParentsWhy(m)
            }
            // Lo que ya se puede, salvo que esperar (medallas, historia) lo deje en menos de la mitad.
            val bestNow = sorted.filter { it.now }.minByOrNull { it.seconds }
            val bestLater = sorted.filter { !it.now }.minByOrNull { it.seconds }
            val best = when {
                bestNow == null -> bestLater
                bestLater != null && bestLater.seconds < bestNow.seconds * 0.5 -> bestLater
                else -> bestNow
            }
            val costs = if (best != null && !input.quick) costsOf(best) else emptyList()
            judgeNote()
            val c = bestCombo
            val sv = bestSolver
            val judge = if (best?.breed != null && best.label == bestLabel && c != null && sv != null) Judge(c, sv) else null
            // Qué crías sirven (0.20.0), en el paso de la cría de la mejor forma.
            val shown = if (judge != null && best?.breed != null && c != null) best.copy(
                breed = best.breed.copy(
                    useful = judge.useful(choices[c]), usefulSure = judge.usefulSure(), usefulNote = usefulNote(c), atBirth = atBirth(),
                    recipe = judge.recipe(), recipeIntro = recipeIntro(sv!!.p),
                ),
            ) else best
            return BreedPlan(target, shown, sorted.filter { it !== best }.take(6), costs, evolveSteps() + later, problems, notes, eggMoves.toList(),
                asks.toList(), tooLate + if (best?.breed != null) unused else emptyList(), judge)
        }

        /**
         * Lo que falta saber de lo tuyo y cambia el plan (0.18.1): el sexo de los de su familia y de los que saben
         * los movimientos huevo (un macho es el padre; una hembra, la madre), y la habilidad de uno que puede tener
         * Cuerpo Llama o Sincronía. Sin saberlo, el plan no cuenta con ellos; con un toque, sí.
         */
        fun askMissing() {
            val famIds = family.map { it.id }.toSet()
            val groups = mothers.flatMap { breeding.eggGroups(it) }.toSet()
            for (o in input.owned) {
                if (o.gender != null || o.mon.genderRate !in 1..7 || !breeding.breedable(o.mon)) continue
                val knows = eggMoves.isNotEmpty() && o.moves.containsAll(eggMoves)
                val inFamily = o.mon.id in famIds
                if (!inFamily && !(knows && breeding.eggGroups(o.mon).any { it in groups })) continue
                val why = when {
                    knows -> "Si es macho, es el padre: sus crías nacen con $eggMoveNames y no hace falta buscar otro."
                    eggMoves.isNotEmpty() -> "Si es hembra, puede ser la madre (no sabe $eggMoveNames: de padre no sirve)."
                    else -> "Puede ser el padre o la madre."
                }
                asks += PlanAsk(o.buildId, o.mon.id, "¿Tu ${o.label} es macho o hembra?", why,
                    listOf(AskAnswer("Macho", gender = 'M'), AskAnswer("Hembra", gender = 'F')))
            }
            fun abilityAsk(o: OwnedMon, why: String) {
                val std = o.mon.abilities.filter { !it.hidden }.distinctBy { it.id }
                asks += PlanAsk(o.buildId, o.mon.id, "¿Qué habilidad tiene tu ${o.label}?", why, std.map { AskAnswer(it.name, ability = it.id) })
            }
            if (hatchHelper == null) {
                input.owned.firstOrNull { o -> o.ability == null && o.mon.abilities.any { !it.hidden && it.id in HATCH_HELPERS } }?.let { o ->
                    val helper = o.mon.abilities.first { !it.hidden && it.id in HATCH_HELPERS }
                    abilityAsk(o, "Con ${helper.name} en el equipo, los huevos se abren con la mitad de pasos.")
                }
            }
            if (target.natures.isNotEmpty() && syncLead == null) {
                input.owned.firstOrNull { o ->
                    o.ability == null && o.nature != null && o.nature in target.natures && o.mon.abilities.any { !it.hidden && it.id == SYNCHRONIZE }
                }?.let { o ->
                    abilityAsk(o, "Con Sincronía, delante, la mitad de los salvajes salen ${o.nature!!.label}.")
                }
            }
        }

        /** La etapa de un Pokémon en su familia (0: el que nace del huevo). */
        fun stageOf(m: Mon): Int {
            var cur: Mon? = m
            var n = -1
            while (cur != null && n < 5) {
                n++
                cur = cur.pre?.let { species[it] }
            }
            return n
        }

        /**
         * Cómo le enseñas a uno tuyo de la etapa [have] un movimiento que pides y no sabe; null si ya no puede
         * (lo aprende solo una etapa anterior a la suya, o solo por huevo: hay que criar uno nuevo). 0.18.1.
         */
        fun stillLearnable(move: Int, have: Mon): MonRoute? = targetRoutes[move].orEmpty().firstOrNull { r ->
            r.inGame && when (r.way) {
                MonLearnWay.LEVEL, MonLearnWay.MACHINE, MonLearnWay.TUTOR -> true
                MonLearnWay.PREVO -> r.via?.let { stageOf(it) >= stageOf(have) } ?: false
                MonLearnWay.EGG -> false
            }
        }

        /** Si ya tienes uno que cumple todo (o su preevolución, que luego evoluciona): el plan es lo que falta. */
        fun alreadyHave(m: Mon): BreedPlan? {
            val line = HashMap<Int, Mon>()
            var cur: Mon? = m
            var guard = 0
            while (cur != null && guard++ < 4) {
                line[cur.id] = cur
                cur = cur.pre?.let { species[it] }
            }
            val slot = target.ability?.let { a -> m.abilities.filter { !it.hidden }.indexOfFirst { it.id == a } }
            val hit = input.owned.firstOrNull { o ->
                o.mon.id in line &&
                    (target.gender == null || o.gender == target.gender) &&
                    (target.natures.isEmpty() || o.nature in target.natures) &&
                    // Una habilidad que no sabemos no cumple la que pides.
                    (slot == null || (o.ability != null && o.mon.abilities.filter { !it.hidden }.indexOfFirst { it.id == o.ability } == slot)) &&
                    (statIdx.isEmpty() || goodProbs(o)?.all { it >= 1.0 } == true) &&
                    o.moves.containsAll(eggMoves) &&
                    // Lo demás que pides: lo sabe o aún se lo puedes enseñar (si solo lo aprende Tympole, un
                    // Seismitoad ya no: hay que criar).
                    target.moves.all { mv -> mv in o.moves || mv in eggMoves || stillLearnable(mv, o.mon) != null }
            } ?: return null
            val evolve = evolveSteps(hit.mon)
            val teach = target.moves.filter { it !in hit.moves && it !in eggMoves }.mapNotNull { mv ->
                stillLearnable(mv, hit.mon)?.let { r -> teachStep(mv, dex.moveName(mv), r) }
            }
            val have = PlanStep(StepKind.HAVE, "Ya lo tienes: tu ${hit.label}", listOf("Cumple todo lo que pides."), mon = hit.mon.id)
            val option = PlanOption("Ya lo tienes", listOf(have), 0.0, true, null, null)
            return BreedPlan(target, option, emptyList(), emptyList(), evolve + teach, problems, notes, eggMoves.toList())
        }

        /** Uno tuyo que cumple todo salvo algo que ya no puede aprender: por qué hay que criar (0.18.1). */
        fun tooLateNote(m: Mon) {
            val line = HashSet<Int>()
            var cur: Mon? = m
            var guard = 0
            while (cur != null && guard++ < 4) {
                line += cur.id
                cur = cur.pre?.let { species[it] }
            }
            for (o in input.owned) {
                if (o.mon.id !in line) continue
                val lost = target.moves.filter { mv -> mv !in o.moves && mv !in eggMoves && stillLearnable(mv, o.mon) == null }
                if (lost.isEmpty()) continue
                val r = targetRoutes[lost.first()].orEmpty().firstOrNull { it.inGame && it.way == MonLearnWay.PREVO }
                val who = r?.via?.name ?: "su preevolución"
                tooLate += "Tu ${o.label} ya no puede aprender ${lost.joinToString(" y ") { dex.moveName(it) }}: solo lo aprende $who, antes de evolucionar. Por eso hay que criar uno nuevo."
            }
        }

        fun judgeNote() {
            if (statIdx.isEmpty()) return
            notes += if (isWhite) {
                "Para saber los IV de una cría: en «Cría nueva», apunta sus stats (y, si quieres, su característica o lo que dice el juez de la Estación Engranaje, tras los créditos) y te digo lo que se sabe y cómo saber el resto."
            } else {
                "En Perla no hay juez de IV (llega en Platino): los IV se sacan de sus stats y su característica. En «Cría nueva», apúntalos y te digo lo que se sabe y a qué nivel mirar el resto."
            }
        }

        /** Los objetos de cada pareja, como los dice su paso (para qué crías sirven: 0.20.0). */
        val choices = HashMap<Combo, ItemsChoice>()

        /** Las parejas posibles y su tiempo, con y sin Piedra Eterna. */
        var bestCombo: Combo? = null
        /** El cálculo de la mejor forma de criar y su etiqueta (para juzgar las crías: 0.18.2). */
        var bestSolver: IvSolver? = null
        var bestLabel: String? = null

        /** Una pareja: los padres ya escogidos ([f], [m]) y como eran antes de escogerlos ([f0], [m0]). */
        inner class Combo(
            val f: Parent, val m: Parent, val everstone: Boolean, val everSteps: List<PlanStep>, val everSecs: Double, val everOrder: Int,
            val f0: Parent = f, val m0: Parent = m,
        ) {
            /** Vale solo si lo que se consigue una vez sale del sexo que hace falta (0.21.7): va detrás. */
            val conditional: Boolean get() = f0.onlyIf != null || m0.onlyIf != null
        }

        /**
         * Por qué no hay padres (0.21.7): antes siempre "No encuentro cómo conseguir los padres", también cuando la
         * familia no está en el juego o solo sale en el Bosque Blanco (que depende de quién viva allí).
         */
        fun noParentsWhy(m: Mon): String {
            val g = input.game.n
            val have = "Si tienes uno de su familia, apúntalo en Tus Pokémon con su sexo y el plan cuenta con él."
            val got = family.filter { it.availability?.obtainable == true }
            if (got.isEmpty()) return "Ni ${m.name} ni su familia se consiguen en $g: solo trayéndolos de otro juego. $have"
            // Uno que solo se consigue una vez y aún no cría (un bebé: Riolu del huevo de la Isla Hierro).
            if (got.filter { breeding.breedable(it) }.all { it.availability!!.how.isEmpty() }) {
                val baby = got.firstNotNullOfOrNull { b -> b.availability!!.how.firstOrNull { oneOffWay(it) != null }?.let { b to it } }
                if (baby != null) {
                    val (b, h) = baby
                    return "${b.name} (${h.where}: ${h.how.replaceFirstChar { it.lowercase() }}) no puede criar hasta que evolucione: " +
                        "cuando lo tengas evolucionado, apúntalo en Tus Pokémon con su sexo y el plan cuenta con él."
                }
            }
            // Lo que el plan aún no sabe usar, dicho (si es todo lo que hay).
            val safari = dex.zones(input.gameKey).filter { it.safari }.map { it.name }.toSet()
            val kinds = LinkedHashSet<String>()
            var other = false
            val seasonal = HashSet<String>()
            for (f in got) for (h in f.availability!!.how) {
                val k = when {
                    h.where == WHITE_FOREST -> "en el $WHITE_FOREST (depende de quién viva allí)"
                    h.gba != null -> "con un juego de GBA en la ranura"
                    h.how.startsWith("Aparición masiva") -> "en apariciones masivas (cada día una, al azar)"
                    h.how.startsWith("Árbol de miel") -> "en los árboles de miel"
                    h.where in safari -> "en la Zona Safari (${h.where})"
                    h.how.startsWith("Pescando") -> "pescando en unas pocas casillas que cambian cada día (${h.where})"
                    h.how.startsWith("Errante") -> "errante"
                    h.note?.startsWith("Uno distinto cada día") == true -> "en el ${h.where} (uno distinto cada día)"
                    else -> outOfSeason(h)
                }
                if (k == null) other = true else kinds += k
                if (k != null && outOfSeason(h) == k) seasonal += k
            }
            if (kinds.isNotEmpty() && !other) {
                val list = kinds.toList()
                val text = if (list.size == 1) list[0] else list.dropLast(1).joinToString(", ") + " o " + list.last()
                if (seasonal.size == kinds.size) {
                    return "En $g, su familia solo sale $text, y este mes es ${Season.ofMonth(input.month).label.lowercase()}: " +
                        "el plan cuenta con lo que sale en la estación de este mes. $have"
                }
                return "En $g, su familia solo sale $text, y el plan aún no cuenta con eso. $have"
            }
            return "No encuentro cómo conseguir los padres en $g. $have"
        }

        /** "del Castillo Ancestral", "de la Ruta 18", "de Ciudad Esmalte", "de las Columnas Lanza". */
        fun dePlace(where: String): String {
            val first = where.substringBefore(' ')
            return when (first) {
                "Ciudad", "Pueblo" -> "de $where"
                "Columnas" -> "de las $where"
                "Ruta", "Cueva", "Caverna", "Isla", "Montaña", "Calle", "Vieja", "Torre", "Zona", "Forja", "Bahía", "Senda" -> "de la $where"
                else -> "del $where"
            }
        }

        /** En Blanco, lo que solo sale en otras estaciones: "en invierno (abril, agosto y diciembre; este mes, otoño)". */
        fun outOfSeason(h: GameHow): String? {
            if (!isWhite) return null
            val inside = Regex("\\(([^)]*)\\)").findAll(h.how).joinToString(" ") { it.groupValues[1] }
            val seasons = Season.entries.filter { it.label.lowercase() in inside }
            val now = Season.ofMonth(input.month)
            if (seasons.isEmpty() || now in seasons) return null
            val names = seasons.joinToString(" o ") { it.label.lowercase() }
            val months = seasons.joinToString("; ") { it.months }
            return "en $names ($months)"
        }

        fun breedOptions(egg: Mon): List<PlanOption> {
            val famIds = family.map { it.id }.toSet()
            val motherIds = mothers.map { it.id }.toSet()
            val maleIds = family.filter { breeding.canBeMale(it) && breeding.breedable(it) }.map { it.id }.toSet()
            val needMoves = eggMoves.isNotEmpty()
            val femaleOnly = egg.genderRate == 8
            val maleOnly = egg.genderRate == 0

            fun ownedGender(o: OwnedMon): Char? = o.gender ?: when (o.mon.genderRate) {
                -1 -> 'N'
                0 -> 'M'
                8 -> 'F'
                else -> null
            }

            // Las madres (o el lado de Ditto / sin sexo).
            val fSides = ArrayList<Parent>()
            val mSides = ArrayList<Parent>()
            val wants = target.natures.isNotEmpty()
            for (o in input.owned) {
                val g = ownedGender(o)
                when {
                    o.mon.number == DITTO -> {
                        fSides += ownedParent(o, SlotKind.DITTO, false)
                        if (!needMoves) mSides += ownedParent(o, SlotKind.DITTO, false)
                    }
                    genderless && o.mon.id in famIds && breeding.breedable(o.mon) -> fSides += ownedParent(o, SlotKind.GENDERLESS, false)
                    g == 'F' && o.mon.id in motherIds -> fSides += ownedParent(o, SlotKind.FEMALE, false)
                    g == 'M' && o.mon.id in maleIds && (!needMoves || o.moves.containsAll(eggMoves)) ->
                        mSides += ownedParent(o, SlotKind.MALE, needMoves)
                }
            }
            // Sin y con Sincronía delante (si tienes uno con la naturaleza buena).
            for (sync in if (wants) listOf(false, true) else listOf(false)) {
                if (genderless) wildParent(famIds, SlotKind.GENDERLESS, sync)?.let { fSides += it }
                else if (!maleOnly) wildParent(motherIds, SlotKind.FEMALE, sync)?.let { fSides += it }
                wildParent(setOf(DITTO), SlotKind.DITTO, sync)?.let {
                    fSides += it
                    if (!needMoves) mSides += it
                }
                if (!needMoves && !genderless && !femaleOnly) wildParent(maleIds, SlotKind.MALE, sync)?.let { mSides += it }
            }
            // Si de la familia no sale ninguno para atraparlo: lo que se consigue una vez (0.21.7).
            val familyCatchable = fSides.any { it.wild != null && it.slot.kind != SlotKind.DITTO } ||
                mSides.any { it.wild != null && it.slot.kind == SlotKind.MALE }
            if (!familyCatchable) {
                val (fs, ms) = oneOffParents(famIds, motherIds, maleIds, needMoves)
                fSides += fs
                mSides += ms
            }
            mSides += moverParents()

            // La Piedra Eterna.
            val haveEverstone = BreedItems.EVERSTONE in input.items
            val everCatch = if (!wants || haveEverstone) null else {
                val chances = WILD_EVERSTONE[input.gameKey].orEmpty()
                bestCatch(chances.keys.flatMap { n -> input.mons.filter { it.number == n }.map { it.id } }.toSet(), { 1.0 }, { m -> chances[m.number] ?: 0.0 })
            }
            val everVariants = buildList {
                add(false)
                if (wants && (haveEverstone || everCatch != null)) add(true)
            }

            // Cuerpo Llama: ¿lo tienes? Si no, se mira al final si compensa atraparlo.
            val fbOwned = hatchHelper != null
            fun solver(ever: Boolean, fb: Boolean) = solvers.getOrPut(ever to fb) { IvSolver(problem(ever, fb), egg.number, input.cancelled) }

            val anySources = (fSides + mSides).filter { it.anySex }.mapNotNull { it.source }.toSet()
            val combos = ArrayList<Pair<Combo, Double>>()
            for (f in fSides) for (mm in mSides) {
                if (f.slot.kind == SlotKind.DITTO && mm.slot.kind == SlotKind.DITTO) continue
                if (f.owned != null && f.owned == mm.owned) continue
                if (f.slot.kind == SlotKind.GENDERLESS && mm.slot.kind != SlotKind.DITTO) continue
                if (genderless && f.slot.kind != SlotKind.GENDERLESS) continue
                if (needMoves && !mm.mover) continue
                if (maleOnly && f.slot.kind != SlotKind.DITTO) continue
                if (femaleOnly && mm.slot.kind == SlotKind.MALE && mm.slot.species == egg.number) continue
                // Con Ditto, el huevo es de la especie del otro: el macho tiene que ser de la familia (0.19.2: salía
                // "un Ditto + un Sunkern" para criar un Ferroseed).
                if (f.slot.kind == SlotKind.DITTO && mm.slot.kind == SlotKind.MALE && family.none { it.number == mm.slot.species }) continue
                // Lo que sale de cualquier sexo, con Ditto; lo que vale solo si sale de uno, con otra pareja (0.21.7).
                if (f.anySex && mm.slot.kind != SlotKind.DITTO) continue
                if (mm.anySex && f.slot.kind != SlotKind.DITTO) continue
                if (f.onlyIf != null && mm.slot.kind == SlotKind.DITTO) continue
                if (mm.onlyIf != null && f.slot.kind == SlotKind.DITTO) continue
                if (f.source != null && f.source == mm.source) continue
                // Con un Ditto, el de sexo escogido sobra si el mismo vale de cualquier sexo (sin reiniciar).
                if (mm.slot.kind == SlotKind.DITTO && f.source != null && !f.anySex && anySources.contains(f.source)) continue
                if (f.slot.kind == SlotKind.DITTO && mm.source != null && !mm.anySex && anySources.contains(mm.source)) continue
                for (ever in everVariants) {
                    // Sincronía solo sirve si la naturaleza cuenta (con la piedra).
                    if (!ever && (f.label.endsWith("(con Sincronía)") || mm.label.endsWith("(con Sincronía)"))) continue
                    val everSteps = if (ever && !haveEverstone && everCatch != null) listOf(everstoneStep(everCatch)) else emptyList()
                    val everSecs = if (ever && !haveEverstone && everCatch != null) everCatch.seconds else 0.0
                    val everOrder = if (ever && !haveEverstone && everCatch != null) everCatch.view.order else 0
                    // Qué buscar en los salvajes (0.19.2), y lo que tarda todo con eso.
                    val sel = select(solver(ever, fbOwned), f, mm) ?: continue
                    val combo = Combo(sel.f, sel.m, ever, everSteps, everSecs, everOrder, f, mm)
                    combos += combo to (sel.f.seconds + sel.m.seconds + everSecs + sel.breed)
                }
            }
            if (combos.isEmpty()) return emptyList()
            val dayOrder = input.game.dayCare?.order ?: 0
            fun orderOf(c: Combo) = maxOf(c.f.order, c.m.order, c.everOrder, dayOrder)
            val sorted = combos.sortedWith(compareBy({ !reachable(orderOf(it.first)) }, { it.first.conditional }, { it.second }))
            // Lo que ya tienes, si cuesta casi lo mismo (menos de 5 minutos o del 3 % más): no compensa atrapar otro
            // para ganar un par de minutos (0.19.2).
            val top = sorted.first()
            fun ownedCount(c: Combo) = listOf(c.f, c.m).count { it.owned != null }
            // Los dos que tienes en la guardería (0.21.0): se cría con ellos; si otra pareja es más rápida, se dice.
            val inDaycare = daycarePair(sorted)
            val keep = inDaycare ?: sorted.filter { (c, secs) ->
                reachable(orderOf(c)) == reachable(orderOf(top.first)) && c.conditional == top.first.conditional &&
                    secs <= top.second + maxOf(300.0, 0.03 * top.second)
            }.maxWithOrNull(compareBy<Pair<Combo, Double>>({ ownedCount(it.first) }, { -it.second })) ?: top
            if (inDaycare != null && top !== inDaycare && top.second < inDaycare.second - maxOf(300.0, 0.03 * inDaycare.second) &&
                reachable(orderOf(top.first))
            ) {
                notes += "Con ${comboLabel(top.first)} tardarías ≈ ${fmtSeconds(inDaycare.second - top.second)} menos que con los de la guardería (en «Otras formas»)."
            }
            val ranked = listOf(keep) + sorted.filter { it !== keep }

            // Las mejores formas distintas (por su etiqueta), con su detalle.
            val out = ArrayList<PlanOption>()
            val seen = HashSet<String>()
            for ((combo, _) in ranked) {
                val label = comboLabel(combo)
                if (!seen.add(label)) continue
                // La simulación (cuánto tarda la mitad de las veces), solo para la primera: es la que se enseña entera.
                out += option(combo, solver(combo.everstone, fbOwned), fbOwned, label, egg, simulate = out.isEmpty())
                if (out.size >= 6) break
            }
            // ¿Compensa atrapar uno con Cuerpo Llama?
            val first = ranked.first().first
            bestCombo = first
            explainUnused(ranked, first, famIds, motherIds, ::ownedGender)
            bestSolver = solver(first.everstone, fbOwned)
            if (!fbOwned) {
                val fbCatch = hatchCatch()
                if (fbCatch != null) {
                    // Con huevos más baratos, compensa escoger distinto: se vuelve a mirar qué buscar en cada padre.
                    val fbSolver = solver(first.everstone, true)
                    val firstFb = select(fbSolver, first.f0, first.m0)?.let {
                        Combo(it.f, it.m, first.everstone, first.everSteps, first.everSecs, first.everOrder, first.f0, first.m0)
                    } ?: first
                    val withFb = option(firstFb, fbSolver, true, comboLabel(firstFb), egg, fbCatch)
                    if (withFb.seconds < out.first().seconds && withFb.now == out.first().now) {
                        // Las demás, sin él: que se vea en qué se diferencian de la buena.
                        for (i in out.indices) out[i] = out[i].copy(label = out[i].label + ", sin Cuerpo Llama")
                        out.add(0, withFb)
                        bestSolver = fbSolver
                        bestCombo = firstFb
                    }
                }
            }
            bestLabel = out.first().label
            return out
        }

        /**
         * La pareja de la guardería entre las posibles (con o sin Piedra Eterna, la más rápida); si los dos que dices
         * no pueden criarlo, null y se dice por qué.
         */
        fun daycarePair(combos: List<Pair<Combo, Double>>): Pair<Combo, Double>? {
            val ids = target.daycare
            if (ids.size < 2) return null
            val owned = ids.mapNotNull { id -> input.owned.firstOrNull { it.buildId == id } }
            if (owned.size < 2) return null
            val hit = combos.filter { (c, _) ->
                val pair = setOf(c.f.owned?.buildId, c.m.owned?.buildId)
                pair == ids.toSet()
            }.minByOrNull { it.second }
            if (hit == null) {
                val names = owned.joinToString(" y ") { "tu ${it.label}" }
                notes += "Los de la guardería ($names) no pueden criarlo así" + when {
                    eggMoves.isNotEmpty() && owned.none { it.gender == 'M' && it.moves.containsAll(eggMoves) } ->
                        ": ninguno es un macho que sepa $eggMoveNames (solo los pasa el padre)."
                    owned.none { it.gender == 'F' || it.mon.number == DITTO || it.gender == 'N' } -> ": hace falta una hembra (o un Ditto)."
                    owned.any { it.gender == null } -> ": dime el sexo de cada uno en Tus Pokémon."
                    else -> ": no son de la misma familia o de grupos huevo compatibles."
                } + " El plan cuenta con otra pareja."
            }
            return hit
        }

        fun everstoneStep(c: Catch): PlanStep {
            val chance = WILD_EVERSTONE[input.gameKey]?.get(c.mon.number) ?: 0.0
            return PlanStep(
                StepKind.ITEM,
                "Consigue una Piedra Eterna",
                listOf(
                    "Atrapa ${c.mon.name}: ${pctText(chance * 100)} la llevan.",
                    "${c.where}.",
                    catchLine(c),
                ) + if (isWhite) listOf("También: un hombre de negro en el Centro Pokémon de Ciudad Porcelana, si tienes Pokémon de 10 entrenadores distintos (sin contarte a ti); y en las nubes de polvo.") else listOf("También: el Subsuelo (excavando).") ,
                c.seconds,
                mon = c.mon.id,
                zone = c.view.index,
                access = if (c.now) null else Zones.accessLabel(c.view.order),
            )
        }

        fun hatchCatch(): Catch? {
            val ids = input.mons.filter { m -> !m.isForm && m.abilities.any { !it.hidden && it.id in HATCH_HELPERS } }.map { it.id }.toSet()
            if (ids.isEmpty()) return null
            return bestCatch(ids, { 1.0 }, { m ->
                val std = m.abilities.filter { !it.hidden }.map { it.id }.distinct()
                std.count { it in HATCH_HELPERS }.toDouble() / std.size
            })
        }

        fun comboLabel(c: Combo): String {
            val who = listOf(c.f.label, c.m.label).joinToString(" + ")
            return if (c.everstone) "$who, con Piedra Eterna" else who
        }

        /** El detalle de una forma: sus pasos, la cría y su tiempo (con simulación). */
        fun option(c: Combo, solver: IvSolver, fb: Boolean, label: String, egg: Mon, fbCatch: Catch? = null, simulate: Boolean = true): PlanOption {
            val steps = ArrayList<PlanStep>()
            // Lo que ya tienes y el plan usa, con su ✓: el de Cuerpo Llama y la Piedra Eterna.
            if (fb && fbCatch == null) hatchHelper?.let { h ->
                steps += PlanStep(StepKind.HAVE, "Ya tienes ${h.label} con ${dex.abilityName(h.ability!!)}", listOf(HALF_STEPS), mon = h.mon.id)
            }
            if (c.everstone && c.everSteps.isEmpty() && BreedItems.EVERSTONE in input.items) {
                steps += PlanStep(StepKind.HAVE, "Ya tienes una Piedra Eterna", listOf("En la cría, abajo, dónde ponerla."))
            }
            steps += c.everSteps
            if (fbCatch != null) {
                steps += PlanStep(
                    StepKind.CATCH, "Atrapa un ${fbCatch.mon.name} con ${fbCatch.mon.abilities.first { it.id in HATCH_HELPERS }.name}",
                    listOf(HALF_STEPS, "${fbCatch.where}.", catchLine(fbCatch)),
                    fbCatch.seconds, mon = fbCatch.mon.id, zone = fbCatch.view.index,
                    access = if (fbCatch.now) null else Zones.accessLabel(fbCatch.view.order),
                    ability = fbCatch.mon.abilities.first { it.id in HATCH_HELPERS }.id,
                )
            }
            steps += stepsOf(c.f, c.m)
            steps += stepsOf(c.m, c.f)
            val breed = breedStep(c, solver, fb, egg, simulate)
            steps += breed.first
            val order = maxOf(c.f.order, c.m.order, c.everOrder, input.game.dayCare?.order ?: 0, fbCatch?.view?.order ?: 0)
            val total = steps.sumOf { it.seconds } +
                (if (c.f.needsCheck) t.checkSeconds else 0) + (if (c.m.needsCheck) t.checkSeconds else 0)
            val now = reachable(order)
            return PlanOption(
                label = when {
                    fbCatch == null -> label
                    label.endsWith(", con Piedra Eterna") -> "$label y Cuerpo Llama"
                    else -> "$label, con Cuerpo Llama"
                },
                steps = steps,
                seconds = total,
                now = now,
                access = if (now) null else Zones.accessLabel(order),
                breed = breed.second,
            )
        }

        /** Tus hembras que saben los movimientos huevo: en la Gen 4 y 5 no los pasan (solo el padre). */
        val femaleKnowers: List<OwnedMon> by lazy {
            if (eggMoves.isEmpty()) emptyList()
            else input.owned.filter { it.gender == 'F' && it.moves.containsAll(eggMoves) && breeding.breedable(it.mon) }
        }

        /**
         * Los pasos de un padre por conseguir, con su papel si el otro es tuyo ("Es la madre: tu Seismitoad es
         * macho") y, si es el de los movimientos huevo, por qué no vale una hembra tuya que ya los sabe (0.18.1).
         */
        fun stepsOf(p: Parent, other: Parent): List<PlanStep> {
            if (p.owned != null || p.steps.isEmpty()) return p.steps
            val extra = ArrayList<String>()
            other.owned?.let { o ->
                when {
                    other.slot.kind == SlotKind.DITTO -> extra += "Su pareja: tu ${o.label}."
                    p.slot.kind == SlotKind.FEMALE -> extra += "Es la madre: tu ${o.label} es macho."
                    p.slot.kind == SlotKind.DITTO -> extra += "Es la pareja de tu ${o.label}: con Ditto no hace falta otra."
                    p.slot.kind == SlotKind.MALE -> extra += "Es el padre: tu ${o.label} es la madre."
                    else -> {}
                }
            }
            // Uno tuyo que sabe los movimientos huevo y no hace de padre: por qué, arriba del paso (0.19.3).
            var alert: String? = null
            var ask: PlanAsk? = null
            if (p.mover) {
                val knowers = input.owned.filter { eggMoves.isNotEmpty() && it.moves.containsAll(eggMoves) && breeding.breedable(it.mon) }
                val unknown = knowers.firstNotNullOfOrNull { k -> asks.firstOrNull { it.buildId == k.buildId && it.answers.any { a -> a.gender != null } }?.let { k to it } }
                val female = femaleKnowers.firstOrNull()
                when {
                    unknown != null -> {
                        alert = "¿Tu ${unknown.first.label} es macho? Sabe $eggMoveNames: si es macho, es el padre y este paso sobra. " +
                            "Si es hembra, no vale: en ${input.game.n} los movimientos huevo solo los pasa el padre."
                        ask = unknown.second
                    }
                    female != null -> {
                        val it = if (eggMoves.size == 1) "lo" else "los"
                        alert = "Tu ${female.label} ♀ sabe $eggMoveNames, pero no $it pasa: en ${input.game.n} los movimientos huevo " +
                            "solo los pasa el padre (la madre, desde la sexta generación). Por eso hace falta este macho. " +
                            "Los machos que nazcan ya $it sabrán: apunta uno y la próxima vez será tu padre."
                    }
                }
            }
            if (extra.isEmpty() && alert == null) return p.steps
            val last = p.steps.last()
            return p.steps.dropLast(1) + last.copy(lines = last.lines + extra, alert = alert ?: last.alert, ask = ask ?: last.ask)
        }

        /**
         * Lo tuyo (de su familia, Ditto o un padre que sabe los movimientos huevo) que la mejor forma no usa: con
         * cuánto tardarías con él, y por qué no vale si no hay forma (0.18.1).
         */
        fun explainUnused(ranked: List<Pair<Combo, Double>>, best: Combo, famIds: Set<Int>, motherIds: Set<Int>, genderOf: (OwnedMon) -> Char?) {
            val bestTotal = ranked.first().second
            val used = setOfNotNull(best.f.owned, best.m.owned)
            val groups = mothers.flatMap { breeding.eggGroups(it) }.toSet()
            for (o in input.owned) {
                if (o in used) continue
                val g = genderOf(o) ?: continue // Sin sexo sabido: ya se pregunta.
                val knows = eggMoves.isNotEmpty() && o.moves.containsAll(eggMoves)
                val relevant = o.mon.id in famIds || o.mon.number == DITTO ||
                    (knows && g == 'M' && breeding.eggGroups(o.mon).any { it in groups })
                if (!relevant) continue
                val sex = when (g) {
                    'F' -> " ♀"
                    'M' -> " ♂"
                    else -> ""
                }
                val name = "Tu ${o.label}$sex" + (o.nature?.let { " (${it.label})" } ?: "")
                val alt = ranked.firstOrNull { it.first.f.owned == o || it.first.m.owned == o }
                if (alt != null) {
                    val probs = goodProbs(o)
                    // Lo que le falta frente al que se busca (0.19.2: "si le registro un Ferroseed malo...").
                    val none = probs != null && statIdx.isNotEmpty() && probs.all { it <= 0.0 }
                    val picky = listOf(best.f, best.m).firstOrNull { it.picky && it.slot.kind == (if (g == 'F') SlotKind.FEMALE else if (g == 'M') SlotKind.MALE else it.slot.kind) }
                    val why = listOfNotNull(
                        if (target.natures.isNotEmpty() && o.nature != null && o.nature !in target.natures) "no es ${joinNatures()}" else null,
                        if (none) "no tiene ninguno de los IV que pides (" + statIdx.joinToString(", ") { "${STAT_NAMES[it]} ${target.ivs[it].label}" } + ")" else null,
                        if (maskOfProbs(probs) == null && statIdx.isNotEmpty() && !none) {
                            if (picky != null) "no sé sus IV: si cumple lo del paso de atrapar, apúntalos y cuento con ${if (g == 'F') "ella" else "él"}"
                            else "no sé sus IV"
                        } else null,
                    )
                    val diff = alt.second - bestTotal
                    val with = if (g == 'F') "ella" else "él"
                    unused += "$name: con $with, " +
                        (if (diff >= 60) "≈ ${fmtSeconds(diff)} más" else "casi lo mismo") +
                        (if (why.isNotEmpty()) "; ${why.joinToString(" y ")}." else ".")
                    continue
                }
                unused += when {
                    g == 'M' && eggMoves.isNotEmpty() && !knows ->
                        "$name: no sabe $eggMoveNames y no lo puede aprender; el padre tiene que saberlo para pasarlo."
                    g == 'F' && knows && o.mon.id !in motherIds -> "$name: sabe $eggMoveNames, pero solo el padre los pasa."
                    else -> continue
                }
            }
        }

        fun breedStep(c: Combo, solver: IvSolver, fb: Boolean, egg: Mon, simulate: Boolean): Pair<PlanStep, BreedDetail> {
            val p = solver.p
            val l = solver.layer(c.f.slot, c.m.slot)
            val mean = expected(solver, c.f, c.m)
            val known = c.f.mask != null && c.m.mask != null
            val nat0 = if (!p.trackNature) 0 else (if (c.f.natOk >= 1) 2 else 0) or (if (c.m.natOk >= 1) 1 else 0)
            val natKnown = !p.trackNature || ((c.f.natOk == 0.0 || c.f.natOk == 1.0) && (c.m.natOk == 0.0 || c.m.natOk == 1.0))
            val perEgg = p.eggSeconds(l.eggChance) + p.checkSeconds
            // Simulación: cuánto tarda la mitad de las veces y 9 de cada 10.
            var p50: Double? = null
            var p90: Double? = null
            var eggs = mean / perEgg
            if (!input.quick && simulate) {
                val estEggs = mean / perEgg
                val runs = (2_000_000 / estEggs.coerceAtLeast(1.0)).toInt().coerceIn(0, 400)
                if (runs >= 40) {
                    val rnd = Random(17)
                    val sf = states(c.f, p)
                    val sm = states(c.m, p)
                    val sim = solver.simulate(c.f.slot, c.m.slot, {
                        val a = sample(sf, rnd)
                        val b = sample(sm, rnd)
                        Triple(a shr 1, b shr 1, natIdx(a, b))
                    }, runs, rnd)
                    p50 = sim.secondsAt(0.5)
                    p90 = sim.secondsAt(0.9)
                    eggs = sim.meanEggs
                } else {
                    // Tantos huevos que el final manda: casi como esperar algo raro (exponencial).
                    p50 = mean * ln(2.0)
                    p90 = mean * ln(10.0)
                }
            }
            val choice = chooseItems(c, p, solver, l, known && natKnown, nat0)
            choices[c] = choice
            val itemsText = itemsString(choice, c)
            val rules = if (known && natKnown) keepRules(solver, l, c, c.f.mask!!, c.m.mask!!, nat0) else emptyList()
            val where = input.game.dayCare?.where ?: "guardería"
            val hatchSteps = rules0().hatchSteps(egg.speciesEntry.hc, fb)
            // Lo que no va en las fichas de los padres.
            val notes = buildList {
                addAll(choice.notes)
                // Sin ningún objeto recio de lo que pides: dónde se consiguen (0.18.1).
                if (rules0().powerItems && statIdx.isNotEmpty() && statIdx.none { it in p.powerStats }) {
                    val names = statIdx.joinToString(", ") { BreedItems.name(BreedItems.POWER[it]) }
                    add("Con un objeto recio ($names) en el padre que tenga bueno ese stat, ese IV pasa seguro. Se cambian por 16 PB en el Metro Batalla; si tienes alguno, márcalo en «Lo que tienes».")
                }
            }
            val lines = buildList {
                add("${c.f.label.replaceFirstChar { it.uppercase() }} y ${c.m.label}, en la $where.")
                add("Huevo: ${pctText(l.eggChance * 100)} cada 256 pasos" + (if (l.sameSpecies) " (misma especie)" else "") + (if (l.differentOt) " (otro entrenador)" else "") + ".")
                add("Nace en $hatchSteps pasos" + (if (fb) " (con Cuerpo Llama)" else "") + "; con 5 a la vez, ${fmtSeconds(perEgg)} por huevo, mirándolo.")
                itemsText?.let { add(it) }
                addAll(notes.filter { it !in choice.notes })
            }
            val parents = listOf(parentCard(c.f, 0, c, choice, p), parentCard(c.m, 1, c, choice, p))
            val detail = BreedDetail(eggs, p50, p90, perEgg, l.eggChance, itemsText, rules, parents, where, hatchSteps, fb, egg.name, notes)
            val step = PlanStep(StepKind.BREED, "Cría hasta el bueno", lines, mean, mon = egg.id, access = null)
            return step to detail
        }

        /** La ficha de uno de los dos: su papel, lo que es, sus IV de lo que pides, lo que lleva y lo que aporta. */
        fun parentCard(par: Parent, slot: Int, c: Combo, choice: ItemsChoice, p: IvProblem): BreedParent {
            val o = par.owned
            val role = when (par.slot.kind) {
                SlotKind.FEMALE -> "Madre"
                SlotKind.MALE -> "Padre"
                SlotKind.DITTO -> "Ditto"
                SlotKind.GENDERLESS -> "Pareja"
            }
            val monId = o?.mon?.id ?: par.steps.lastOrNull { it.mon != null }?.mon ?: species[par.slot.species]?.id
            val name = if (o != null) "Tu ${o.label}" else "Un " + (monId?.let { byId[it]?.name } ?: par.label.removePrefix("un "))
            // La naturaleza: la suya; o la que se busca al atraparlo; si no, al azar.
            val (nature, natureGood) = when {
                target.natures.isEmpty() -> (o?.nature?.label) to null
                o != null -> (o.nature?.label ?: "Naturaleza: no la sé") to o.nature?.let { it in target.natures }
                par.natOk >= 1 -> joinNatures() to true
                else -> "Naturaleza: al azar" to null
            }
            val ranges = o?.let(::rangesOf)
            // Uno escogido al atraparlo (0.19.2): lo que seguro tiene, por la regla de su paso.
            val probs = o?.let(::goodProbs) ?: par.dist?.let { d ->
                DoubleArray(statIdx.size) { j -> d.indices.sumOf { st -> if (((st shr 1) shr j) and 1 == 1) d[st] else 0.0 } }
            }
            val ivs = statIdx.mapIndexed { j, s ->
                val r = ranges?.get(s)
                val sure = o == null && (probs?.get(j) ?: 0.0) >= 1 - 1e-9
                val text = when {
                    sure -> target.ivs[s].label
                    r == null || (r.first <= 0 && r.last >= 31) -> "?"
                    r.first == r.last -> "${r.first}"
                    r.last >= 31 -> "≥${r.first}"
                    r.first <= 0 -> "≤${r.last}"
                    else -> "${r.first}-${r.last}"
                }
                val pj = probs?.get(j)
                BreedIv(STAT_NAMES[s], text, when {
                    pj == null -> null
                    pj >= 1 - 1e-9 -> true
                    pj <= 1e-9 -> false
                    else -> null
                })
            }
            val (item, why) = when (slot) {
                choice.everSlot -> "Piedra Eterna" to "Su naturaleza pasa a la cría (el ${pctText(rules0().everstoneChance * 100)})."
                choice.powerSlot -> BreedItems.name(BreedItems.POWER[choice.powerStat]) to "Su ${STAT_NAMES[choice.powerStat]} pasa seguro."
                else -> null to null
            }
            val brings = buildList {
                if (par.mover && eggMoves.isNotEmpty()) add("Pasa $eggMoveNames a todas las crías.")
                if (o != null && par.mask == null && statIdx.isNotEmpty()) add("No sé sus IV: ponlos en Tus Pokémon.")
                if (o == null && statIdx.isNotEmpty()) add(if (par.picky) "Escogido al atraparlo: lo que pide su paso." else "Sus IV, al azar: míralos al conseguirlo.")
                if (o?.otherOt == true) add("De otro entrenador: más huevos.")
            }
            return BreedParent(role, name, monId, o != null, nature, natureGood, ivs, item, why, brings)
        }

        fun rules0() = rules

        /** Un estado al azar con su probabilidad. */
        fun sample(d: DoubleArray, rnd: Random): Int {
            var x = rnd.nextDouble()
            var last = 0
            for (i in d.indices) {
                if (d[i] <= 0) continue
                last = i
                x -= d[i]
                if (x <= 0) return i
            }
            return last
        }

        /** "de la madre", "del padre", "del Ditto". */
        fun ofSlot(slot: Int, c: Combo): String {
            val name = slotName(slot, c)
            return if (name.startsWith("el ")) "del " + name.removePrefix("el ") else "de $name"
        }

        fun slotName(slot: Int, c: Combo): String {
            val parent = if (slot == 0) c.f else c.m
            return when (parent.slot.kind) {
                SlotKind.DITTO -> "el Ditto"
                SlotKind.FEMALE -> "la madre"
                SlotKind.MALE -> "el padre"
                // "Un Bronzor" / "Tu Bronzor (Firme)" → "el Bronzor (Firme)".
                SlotKind.GENDERLESS -> "el " + parent.label.substringAfter(' ')
            }
        }

        /** Dónde va cada objeto: la Piedra Eterna y el recio (-1: en ninguno); lo que no se puede decir aún, en notas. */
        inner class ItemsChoice(val everSlot: Int, val powerStat: Int, val powerSlot: Int, val notes: List<String>)

        /**
         * Los objetos: con todo sabido, lo que dice el cálculo; si no (los IV o la naturaleza de alguno), la Piedra
         * Eterna en quien tenga la naturaleza buena y el recio en quien tenga bueno su stat (0.18.1: antes, sin
         * saberlo todo, el recio no salía).
         */
        fun chooseItems(c: Combo, p: IvProblem, solver: IvSolver, l: IvSolver.Layer, allKnown: Boolean, nat0: Int): ItemsChoice {
            if (allKnown) {
                val it = solver.bestItems(l, c.f.mask!!, c.m.mask!!, nat0)
                return ItemsChoice(it.everstone, it.powerStat, if (it.powerStat >= 0) it.powerSlot else -1, emptyList())
            }
            val notes = ArrayList<String>()
            val have = if (rules.powerItems) statIdx.filter { it in p.powerStats } else emptyList()
            // Suyo, 0.18.2: "lo ideal sería el objeto recio a la hembra que aporta los IV y la Piedra Eterna al
            // padre, así los dos pueden aportar". Se prueban todas las formas de repartir los objetos y se queda la
            // que menos tarda de media sobre lo que no se sabe de los padres (sus IV, su naturaleza).
            val chosen = evaluateItems(c, p, solver, l, have)
            if (chosen != null) {
                val (ever, power) = chosen
                // Ninguno con la naturaleza buena seguro: la regla de la piedra (la primera cría que la tenga).
                if (p.trackNature && ever < 0) {
                    notes += if (c.f.natOk < 1 && c.m.natOk < 1) everstoneRule()
                    // Uno la tiene, pero rinde más el recio en él: la piedra, para cuando el otro también la tenga.
                    else "La Piedra Eterna, de momento en ninguno: en ${if (c.f.natOk >= 1) "la madre" else "el padre"} rinde más el recio. " +
                        "Cuando el otro sea ${joinNatures()} (una cría que te quedes), ponla en él."
                }
                // Sin recio porque no se sabe quién tiene bueno el stat: la regla.
                if (power == null && have.isNotEmpty() && (c.f.mask == null || c.m.mask == null)) notes += powerRule(have)
                if (power != null && manyPower) notes += "Un solo objeto recio: si los dos llevan uno, vale uno de los dos al azar."
                return ItemsChoice(ever, power?.first ?: -1, power?.second ?: -1, notes)
            }
            // Demasiado sin saber para calcularlo: las reglas.
            var everSlot = -1
            if (p.trackNature) when {
                c.f.natOk >= 1 && (c.m.natOk < 1 || !rules.everstoneOnMale) -> everSlot = 0
                c.m.natOk >= 1 && c.f.natOk < 1 && rules.everstoneOnMale -> everSlot = 1
                else -> notes += everstoneRule()
            }
            if (have.isNotEmpty()) notes += powerRule(have)
            return ItemsChoice(everSlot, -1, -1, notes)
        }

        fun everstoneRule(): String = if (rules.everstoneOnMale)
            "La Piedra Eterna, en el que sea ${joinNatures()} (si lo son los dos, en el que no lleve el recio); si ninguno, en la primera cría ${joinNatures()} que te quedes."
        else "La Piedra Eterna, en la madre (o el Ditto) si es ${joinNatures()}; si no, en la primera hembra ${joinNatures()} que te quedes."

        fun powerRule(have: List<Int>): String =
            have.joinToString(" o ") { powerName(it) }.replaceFirstChar { it.uppercase() } +
                ", en el que tenga bueno ese stat y no lleve la Piedra Eterna: ese IV pasa seguro."

        /**
         * El mejor reparto de la Piedra Eterna y un recio (slot de la piedra, -1 ninguno; recio: stat y slot, o null),
         * de media sobre lo que no se sabe de los padres; null si hay demasiado sin saber para calcularlo.
         */
        fun evaluateItems(c: Combo, p: IvProblem, solver: IvSolver, l: IvSolver.Layer, have: List<Int>): Pair<Int, Pair<Int, Int>?>? {
            val sf = states(c.f, p)
            val sm = states(c.m, p)
            val support = sf.count { it > 0 } * sm.count { it > 0 }
            if (support > (if (p.trackNature) 1024 else 256)) return null
            // La piedra, solo en quien seguro tiene la naturaleza buena.
            val everSlots = buildList {
                add(-1)
                if (p.trackNature) {
                    if (c.f.natOk >= 1) add(0)
                    if (c.m.natOk >= 1 && rules.everstoneOnMale) add(1)
                }
            }
            var best: Pair<Int, Pair<Int, Int>?>? = null
            var bestV = Double.MAX_VALUE
            for (ever in everSlots) {
                val powers = buildList<Pair<Int, Int>?> {
                    add(null)
                    for (s in have) for (slot in 0..1) {
                        if (slot == ever) continue
                        // Solo en quien puede tenerlo bueno.
                        val j = statIdx.indexOf(s)
                        val dist = if (slot == 0) sf else sm
                        if (dist.indices.none { st -> dist[st] > 0 && ((st shr 1) shr j) and 1 == 1 }) continue
                        add(s to slot)
                    }
                }
                for (pw in powers) {
                    val items = IvSolver.Items(ever, pw?.first ?: -1, pw?.second ?: -1)
                    var v = 0.0
                    for (a in sf.indices) {
                        if (sf[a] <= 0) continue
                        for (b in sm.indices) {
                            if (sm[b] <= 0) continue
                            v += sf[a] * sm[b] * minOf(solver.valueWith(l, a shr 1, b shr 1, natIdx(a, b), items), 1e15)
                        }
                    }
                    // A la par, con menos objetos.
                    if (v < bestV - 1e-6) {
                        bestV = v
                        best = ever to pw
                    }
                }
            }
            return best
        }


        /** "la Lente Recia", "el Brazal Recio". */
        fun powerName(stat: Int): String {
            val n = BreedItems.name(BreedItems.POWER[stat])
            return if (n.endsWith("o")) "el $n" else "la $n"
        }

        /** Tienes más de un recio de lo que pides: avisar de que solo vale uno. */
        val manyPower: Boolean by lazy { statIdx.count { s -> input.items.any { BreedItems.powerStat(it) == s } } >= 2 }

        /** Los objetos, en una frase (para el texto del paso). */
        fun itemsString(ch: ItemsChoice, c: Combo): String? {
            val parts = ArrayList<String>()
            if (ch.everSlot >= 0) parts += "la Piedra Eterna en ${slotName(ch.everSlot, c)}"
            if (ch.powerStat >= 0) parts += "${powerName(ch.powerStat)} en ${slotName(ch.powerSlot, c)} (su ${STAT_NAMES[ch.powerStat]} pasa seguro)"
            val head = if (parts.isEmpty()) null else "Objetos: " + parts.joinToString("; ") + "."
            return listOfNotNull(head, ch.notes.joinToString(" ").ifEmpty { null }).joinToString(" ").ifEmpty { null }
        }

        /** Qué crías quedarse: las de menos stats buenos que ya hacen cambiar a un padre (de cada sexo). */
        fun keepRules(solver: IvSolver, l: IvSolver.Layer, c: Combo, mf: Int, mm: Int, nat: Int): List<String> {
            val p = solver.p
            val out = ArrayList<String>()
            val genders = when {
                p.genderless -> listOf(2)
                p.femaleChance >= 1 -> listOf(0)
                p.femaleChance <= 0 -> listOf(1)
                else -> listOf(0, 1)
            }
            val natures = if (p.trackNature) listOf(1, 0) else listOf(1)
            for (g in genders) for (cn in natures) {
                for (slot in 0..1) {
                    val hits = (0 until p.masks).filter { solver.decide(l, mf, mm, nat, g, it, cn) == slot }
                    if (hits.isEmpty()) continue
                    val minimal = hits.filter { a -> hits.none { b -> b != a && (b and a) == b } }
                    val who = when (g) {
                        0 -> "Hembra"
                        1 -> "Macho"
                        else -> "Cría"
                    }
                    val natText = when {
                        !p.trackNature -> ""
                        cn == 1 -> " ${joinNatures()}"
                        else -> " de otra naturaleza"
                    }
                    val sets = minimal.sortedBy { Integer.bitCount(it) }.take(4).joinToString(", o ") { statsText(it, p) }
                    val more = if (minimal.size > 4) " (u otras)" else ""
                    out += "$who$natText con $sets$more → en lugar ${ofSlot(slot, c)}."
                }
            }
            if (statIdx.isNotEmpty()) out += "Lo bueno: " + statIdx.joinToString(", ") { "${STAT_NAMES[it]} ${target.ivs[it].label}" } + "."
            return out
        }

        fun statsText(mask: Int, p: IvProblem): String {
            if (mask == 0) return "lo que sea"
            val names = (0 until p.k).filter { (mask shr it) and 1 == 1 }.map { STAT_NAMES[p.stats[it]] }
            return if (names.size == 1) "${names[0]} bueno"
            else names.dropLast(1).joinToString(", ") + " y " + names.last() + " buenos"
        }

        /** Atraparlo tal cual (sin criar): solo si no hacen falta movimientos huevo. */
        fun catchDirectly(): PlanOption? {
            if (eggMoves.isNotEmpty()) return null
            val m = targetMon ?: return null
            // Él o sus preevoluciones (que luego evolucionan).
            val ids = HashSet<Int>()
            var cur: Mon? = m
            var guard = 0
            while (cur != null && guard++ < 4) {
                ids += cur.id
                cur = cur.pre?.let { species[it] }
            }
            val ivChance = q.fold(1.0) { a, b -> a * b }
            val gender: (Mon) -> Double = { mon ->
                val pf = rules.femaleChance(mon.genderRate)
                when (target.gender) {
                    'F' -> pf
                    'M' -> if (mon.genderRate == -1) 0.0 else 1 - pf
                    else -> 1.0
                }
            }
            val nat = if (target.natures.isEmpty()) 1.0 else if (syncLead != null) 0.5 + 0.5 * natureRate else natureRate
            val ab = abilityChance()
            val c = bestCatch(ids, gender, { nat * ab }, syncLead?.takeIf { target.natures.isNotEmpty() }?.let { "Con tu ${it.label} (Sincronía) delante." }) ?: return null
            // Cada uno con naturaleza y habilidad buenas se mira; vale si sus IV caben.
            val checks = 1 / ivChance
            val secs = c.seconds * checks + checks * (if (statIdx.isNotEmpty()) t.checkSeconds else 0)
            if (secs.isInfinite() || secs > 1e11) return null
            val lines = buildList {
                add("${c.where}.")
                c.lead?.let { add(it) }
                add("De cada captura: naturaleza y habilidad buenas, ${pctText(c.after * 100)}; IV buenos, ${pctText(ivChance * 100)}.")
                add("${about(c.encounters * checks, "combate", "combates", false).cap()} y ${about(c.catches * checks, "captura", "capturas", true)}.")
            }
            val step = PlanStep(StepKind.CATCH, "Atrápalo hasta que salga el bueno", lines, secs, mon = c.mon.id, zone = c.view.index,
                access = if (c.now) null else Zones.accessLabel(c.view.order))
            return PlanOption("Atraparlo tal cual", listOf(step), secs, c.now, if (c.now) null else Zones.accessLabel(c.view.order), null)
        }

        /** Lo que cuesta cada condición: el tiempo de la cría sin ella (con la misma pareja). */
        fun costsOf(best: PlanOption): List<CostLine> {
            val c = bestCombo ?: return emptyList()
            val egg = eggMon ?: return emptyList()
            if (best.breed == null) return emptyList()
            val fb = hatchHelper != null || best.steps.any { it.kind == StepKind.CATCH && it.lines.firstOrNull() == HALF_STEPS }
            val base = best.steps.filter { it.kind != StepKind.BREED }.sumOf { it.seconds }
            val out = ArrayList<CostLine>()
            fun with(problem: IvProblem): Double {
                val s = IvSolver(problem, egg.number, input.cancelled)
                // Los padres, con sus stats en la nueva lista.
                val keep = problem.stats.map { statIdx.indexOf(it) }
                fun newMask(mask: Int) = keep.withIndex().fold(0) { acc, (j, old) -> if ((mask shr old) and 1 == 1) acc or (1 shl j) else acc }
                fun remap(p: Parent) = when {
                    p.dist != null -> {
                        val d = DoubleArray((1 shl keep.size) * 2)
                        for (st in p.dist.indices) d[newMask(st shr 1) * 2 + (st and 1)] += p.dist[st]
                        p.copy(dist = d)
                    }
                    p.mask != null -> p.copy(mask = newMask(p.mask))
                    p.probs != null -> p.copy(probs = DoubleArray(keep.size) { j -> p.probs[keep[j]] })
                    else -> p
                }
                return base + expected(s, remap(c.f), remap(c.m))
            }
            if (statIdx.size >= 1) {
                for ((j, s) in statIdx.withIndex()) {
                    val stats = statIdx.filterIndexed { i, _ -> i != j }.toIntArray()
                    val qs = q.filterIndexed { i, _ -> i != j }.toDoubleArray()
                    out += CostLine("${STAT_NAMES[s]} ${target.ivs[s].label}", with(problem(c.everstone, fb, stats, qs)))
                }
            }
            if (target.natures.isNotEmpty()) out += CostLine("Naturaleza ${joinNatures()}", with(problem(false, fb, natRate = 1.0)))
            if (target.ability != null && abilityChance() < 1) out += CostLine(dex.abilityName(target.ability), with(problem(c.everstone, fb, ab = 1.0)))
            if (target.gender != null) out += CostLine(if (target.gender == 'F') "Hembra" else "Macho", with(problem(c.everstone, fb, wantGender = null)))
            return out.sortedBy { it.without }
        }
    }

    // ---------- Texto ----------

    fun round(x: Double): String = when {
        x < 10 -> String.format(java.util.Locale.ROOT, "%.0f", kotlin.math.ceil(x * 2) / 2).let { if (it == "0") "1" else it }
        x < 1000 -> String.format(java.util.Locale.ROOT, "%.0f", x)
        else -> String.format(java.util.Locale("es", "ES"), "%,.0f", x)
    }

    /** 12167 → "12.200"; 950 → "950" (con tres cifras buenas). */
    fun fmtCount(n: Int): String {
        if (n < 1000) return "$n"
        val digits = n.toString().length
        val unit = Math.pow(10.0, (digits - 3).toDouble()).toInt()
        val r = (n + unit / 2) / unit * unit
        return r.toString().reversed().chunked(3).joinToString(".").reversed()
    }

    fun pctText(p: Double): String = when {
        p >= 10 -> String.format(java.util.Locale("es", "ES"), "%.0f %%", p)
        p >= 1 -> String.format(java.util.Locale("es", "ES"), "%.1f %%", p)
        p >= 0.01 -> String.format(java.util.Locale("es", "ES"), "%.2f %%", p)
        else -> "1 de cada " + round(100 / p)
    }

    fun ballsText(balls: Double): String = if (balls <= 1.05) "con una Ultra Ball" else "con unas ${String.format(java.util.Locale("es", "ES"), "%.1f", balls)} Ultra Balls"

    /** "1 captura", "unas 4 capturas", "unos 12 combates". */
    fun about(n: Double, one: String, many: String, fem: Boolean): String {
        val r = round(n)
        return if (r == "1") "1 $one" else (if (fem) "unas" else "unos") + " $r $many"
    }

    fun String.cap(): String = replaceFirstChar { it.uppercase() }

    /**
     * Lo que ahorra una cría (0.21.5): de 5 en 5 min a partir de 10 min ("≈ 25 min", "≈ 1 h 5 min"), porque es una
     * media y un minuto arriba o abajo no dice nada (si no, dos que ahorran lo mismo salían con 23 y 24 min).
     */
    fun fmtSaving(s: Double): String {
        if (s < 600) return fmtSeconds(s)
        val m = (Math.round(s / 300.0) * 5).toInt()
        return if (m < 60) "$m min" else if (m % 60 == 0) "${m / 60} h" else "${m / 60} h ${m % 60} min"
    }

    /** Lo que queda de una cría (0.21.5): en horas con un decimal a partir de 10 h ("≈ 50,3 h"; antes, "2 días"). */
    fun fmtHours(s: Double): String =
        if (s < 10 * 3600 || s >= 1000 * 3600) fmtSeconds(s) else String.format(java.util.Locale("es", "ES"), "%.1f h", s / 3600)

    /** "35 min", "4 h 20 min", "3 días"... */
    fun fmtSeconds(s: Double): String = when {
        s < 60 -> "${s.toInt().coerceAtLeast(1)} s"
        s < 3600 -> "${(s / 60).toInt()} min"
        // Hasta 100 h, en horas (0.21.5): "≈ 50 h" dice más que "2 días", y cuadra con lo de cada cría ("≈ 50,3 h").
        s < 100 * 3600 -> {
            val h = (s / 3600).toInt()
            val m = ((s - h * 3600) / 60).toInt()
            if (m == 0 || h >= 10) "$h h" else "$h h $m min"
        }
        s < 3600 * 24 * 365 -> "${(s / 86400).toInt()} días de juego"
        else -> "más de un año de juego"
    }
}
