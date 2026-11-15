package com.pokemetrics.app.model

import com.pokemetrics.app.data.GameJson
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
)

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
    private const val HALF_STEPS = "Con él en el equipo, los huevos nacen en la mitad de pasos."

    private val STAT_NAMES = listOf("PS", "At", "Df", "AtE", "DfE", "Vel")

    fun plan(input: PlanInput): BreedPlan = Planner(input).run()

    private class Planner(val input: PlanInput) {
        val dex = input.dex
        val t = input.times
        val target = input.target
        val byId = input.mons.associateBy { it.id }
        val species = input.mons.filter { !it.isForm }.associateBy { it.number }
        val breeding = input.gameMoves?.breeding ?: Breeding(input.mons)
        val rules = BreedRules.of(input.game.gen)
        val isWhite = input.gameKey == GameContext.WHITE
        val problems = ArrayList<String>()
        val notes = ArrayList<String>()
        val natureRate = if (target.natures.isEmpty()) 1.0 else target.natures.size / 25.0
        val statIdx = (0 until 6).filter { !target.ivs[it].any }.toIntArray()
        val q = DoubleArray(statIdx.size) { target.ivs[statIdx[it]].chance }

        val views: List<ZoneView> = run {
            val moments = if (isWhite) listOf(Season.ofMonth(input.month).key) else Zones.moments(false)
            val national = input.badges == null || input.badges >= Progress.FINISHED
            Zones.views(dex.zones(input.gameKey), isWhite, moments, ZoneScenario(national = national)) { byId[it]?.evs }
                .filter { it.method != ZoneMethod.HONEY_TREE && !it.zone.safari }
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
                    }
                }
                val mon = top ?: continue
                if (pa <= 0) continue
                val c = Catch(v, mon, pv, pa / pv, lvl, lead)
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

        fun sortMoves() {
            val m = targetMon ?: return
            val ls = input.learnsets ?: return
            val gm = input.gameMoves ?: return
            if (target.moves.isEmpty()) return
            val routes = MonLearn.routesOf(m, species, ls, input.game.vg, dex, gm)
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
        )

        fun maskOf(ivs: List<Int>): Int {
            var mask = 0
            for ((j, s) in statIdx.withIndex()) if (target.ivs[s].accepts(ivs[s])) mask = mask or (1 shl j)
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
            val lines = buildList {
                if (o.ivs == null && statIdx.isNotEmpty()) add("No sé sus IV: cuando los sepas, ponlos en Tus Pokémon.")
                if (o.otherOt) add("De otro entrenador: hay más huevos.")
            }
            return Parent(
                label = label,
                slot = SlotInfo(kind, if (kind == SlotKind.DITTO) DITTO else o.mon.number, o.otherOt),
                steps = listOf(PlanStep(StepKind.HAVE, "Ya tienes ${label.removePrefix("tu ")}", lines, mon = o.mon.id)),
                seconds = if (o.ivs == null && statIdx.isNotEmpty()) t.checkSeconds.toDouble() else 0.0,
                order = 0,
                mask = o.ivs?.let(::maskOf),
                natOk = natOk,
                needsCheck = o.ivs == null && statIdx.isNotEmpty(),
                owned = o,
                mover = mover,
            )
        }

        /** Atrapar uno: hembra/macho de la familia o Ditto, con o sin la naturaleza que vale. */
        fun wildParent(ids: Set<Int>, kind: SlotKind, wantNature: Boolean): Parent? {
            val sexOf: (Mon) -> Double = { m ->
                val pf = rules.femaleChance(m.genderRate)
                when (kind) {
                    SlotKind.FEMALE -> pf
                    SlotKind.MALE -> if (m.genderRate == -1) 0.0 else 1 - pf
                    else -> 1.0
                }
            }
            val sync = syncLead.takeIf { wantNature }
            val natAfter: (Mon) -> Double = { if (!wantNature) 1.0 else if (sync != null) 0.5 + 0.5 * natureRate else natureRate }
            val plain = bestCatch(ids, sexOf, natAfter, sync?.let { "Con tu ${it.label} (Sincronía) delante." })
            // Con Gran Encanto delante (no a la vez que Sincronía).
            val want = when (kind) {
                SlotKind.FEMALE -> 'F'
                SlotKind.MALE -> 'M'
                else -> null
            }
            val charm = want?.let(::cuteCharmLead)
            val charmed = if (charm != null) {
                val vis: (Mon) -> Double = { m ->
                    val base = sexOf(m)
                    if (m.genderRate in 1..7) 2 / 3.0 + base / 3 else base
                }
                val after: (Mon) -> Double = { if (!wantNature) 1.0 else natureRate }
                bestCatch(ids, vis, after, "Con tu ${charm.label} (Gran Encanto) delante.")
            } else null
            val c = listOfNotNull(plain, charmed).minByOrNull { it.seconds + if (it.now) 0.0 else 1e12 } ?: return null
            val sex = when (kind) {
                SlotKind.FEMALE -> " ♀"
                SlotKind.MALE -> " ♂"
                else -> ""
            }
            val natText = if (wantNature) " ${joinNatures()}" else ""
            val what = "un ${c.mon.name}$sex$natText"
            val slotPct = c.view.table.encounters.filter { it.mon in ids }.sumOf { it.pct }
            val detail = buildList {
                add("${c.where}: sale el ${pctText(slotPct.toDouble())} de las veces.")
                if (kind == SlotKind.FEMALE || kind == SlotKind.MALE) {
                    add("${if (kind == SlotKind.FEMALE) "Hembra" else "Macho"}, el ${pctText(c.visible / (slotPct / 100.0) * 100)}.")
                }
                if (wantNature) add("Con la naturaleza buena, el ${pctText(c.after * 100)} de los que atrapes.")
                c.lead?.let { add(it) }
                add(catchLine(c))
                if (statIdx.isNotEmpty()) add("Luego, mírale los IV.")
            }
            return Parent(
                label = what,
                slot = SlotInfo(kind, if (kind == SlotKind.DITTO) DITTO else c.mon.number, false),
                steps = listOf(
                    PlanStep(StepKind.CATCH, "Atrapa $what", detail, c.seconds, mon = c.mon.id, zone = c.view.index,
                        access = if (c.now) null else Zones.accessLabel(c.view.order)),
                ),
                seconds = c.seconds + if (statIdx.isNotEmpty()) t.checkSeconds else 0,
                order = c.view.order,
                mask = null,
                natOk = if (wantNature) 1.0 else natureRate,
                needsCheck = statIdx.isNotEmpty(),
                owned = null,
                mover = false,
            )
        }

        /** "Unos 6 combates y 1 captura (con una Ultra Ball)." */
        fun catchLine(c: Catch): String {
            val caps = about(c.catches, "captura", "capturas", true)
            val balls = if (c.catches < 1.5) ballsText(c.balls) else ballsText(c.balls).removePrefix("con ") + " cada una"
            return "${about(c.encounters, "combate", "combates", false).cap()} y $caps ($balls)."
        }

        fun joinNatures(): String {
            val n = target.natures.sortedBy { it.ordinal }.map { it.label }
            return if (n.size <= 3) n.joinToString(" o ") else n.take(2).joinToString(", ") + " u otra que vale"
        }

        // ---------- El padre de los movimientos huevo ----------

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
                if (!o.moves.containsAll(eggMoves)) continue
                out += ownedParent(o, SlotKind.MALE, mover = true)
            }
            val gm = input.gameMoves ?: return out
            // Los que se pueden conseguir y saben todos (sin cadenas de varias crías).
            val sets = eggMoves.map { gm.fatherHow[it].orEmpty() }
            val common = sets.map { it.keys }.reduce { a, b -> a intersect b }
            var best: Parent? = null
            for (fid in common) {
                val f = byId[fid] ?: continue
                if (!breeding.breedable(f) || !breeding.canBeMale(f) || breeding.eggGroups(f).none { it in groups }) continue
                val routes = eggMoves.map { gm.fatherHow[it]!![fid]!! }
                if (routes.any { !it.access.obtainable }) continue
                val chained = routes.filter { it.way == LearnWay.EGG }
                if (chained.size > 1 || (chained.isNotEmpty() && eggMoves.size > 1)) continue
                val p = if (chained.isEmpty()) directFather(f, routes) else chainFather(f, routes.single(), egg)
                if (p != null && (best == null || score(p) < score(best))) best = p
            }
            best?.let { out += it }
            return out
        }

        fun score(p: Parent): Double = p.seconds + if (reachable(p.order)) 0.0 else 1e12

        /** Atrapar un macho de [f] (o de una preevolución que evolucione subiendo de nivel) y enseñarle los movimientos. */
        fun directFather(f: Mon, routes: List<MoveRoute>): Parent? {
            val needLevel = routes.mapNotNull { if (it.way == LearnWay.LEVEL) it.level else null }.maxOrNull() ?: 0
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
            val c = bestCatch(
                candidates.keys,
                visible = { m -> if (m.genderRate == -1) 0.0 else 1 - rules.femaleChance(m.genderRate) },
                after = { 1.0 },
                extra = { m, lvl -> maxOf(0, maxOf(needLevel, candidates[m.id] ?: 0) - lvl) * t.levelSeconds.toDouble() },
            ) ?: return null
            val levels = maxOf(0, maxOf(needLevel, candidates[c.mon.id] ?: 0) - c.level)
            val moveOrder = routes.maxOf { it.access.order ?: 0 }
            val names = eggMoves.joinToString(" y ") { dex.moveName(it) }
            val lines = buildList {
                add("${c.where}: sale el ${pctText(c.view.table.encounters.filter { it.mon in candidates.keys }.sumOf { it.pct }.toDouble())} de las veces.")
                add(catchLine(c))
                if (c.mon.id != f.id) add("Evoluciónalo a ${f.name}.")
                for ((i, r) in routes.withIndex()) {
                    val mv = dex.moveName(eggMoves[i])
                    add(
                        when (r.way) {
                            LearnWay.LEVEL -> "$mv: lo aprende al nivel ${r.level}."
                            LearnWay.MACHINE -> "$mv: con la ${r.source?.key ?: "MT"}" + (r.source?.where?.let { " ($it)" } ?: "") + "."
                            LearnWay.TUTOR -> "$mv: con el tutor" + (r.source?.where?.let { " ($it)" } ?: "") + "."
                            LearnWay.EGG -> "$mv: por cría."
                        },
                    )
                }
                if (levels > 0) add("Súbelo $levels niveles (desde el ${c.level}).")
                else if (needLevel > 0) add("Si al atraparlo no lo sabe (los salvajes saben los últimos cuatro de su nivel), el Recordador de Movimientos se lo enseña.")
            }
            val secs = c.seconds + levels * t.levelSeconds
            return Parent(
                label = "un ${f.name} ♂ que sepa $names",
                slot = SlotInfo(SlotKind.MALE, f.number, false),
                steps = listOf(PlanStep(StepKind.FATHER, "Consigue un ${f.name} ♂ que sepa $names", lines, secs, mon = f.id, zone = c.view.index,
                    access = if (reachable(maxOf(c.view.order, moveOrder))) null else Zones.accessLabel(maxOf(c.view.order, moveOrder)))),
                seconds = secs + if (statIdx.isNotEmpty()) t.checkSeconds else 0,
                order = maxOf(c.view.order, moveOrder),
                mask = null,
                natOk = natureRate,
                needsCheck = statIdx.isNotEmpty(),
                owned = null,
                mover = true,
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
            )
        }

        /** El tiempo esperado de la cría desde estos padres (de media sobre sus IV si no se saben). */
        fun expected(solver: IvSolver, f: Parent, m: Parent): Double {
            val l = solver.layer(f.slot, m.slot)
            val k = solver.p.k
            val masks = 1 shl k
            fun maskProbs(p: Parent): DoubleArray {
                val out = DoubleArray(masks)
                if (p.mask != null) {
                    out[p.mask] = 1.0
                    return out
                }
                for (mask in 0 until masks) {
                    var pr = 1.0
                    for (j in 0 until k) pr *= if ((mask shr j) and 1 == 1) solver.p.q[j] else 1 - solver.p.q[j]
                    out[mask] = pr
                }
                return out
            }
            val pf = maskProbs(f)
            val pm = maskProbs(m)
            val nats = if (solver.p.trackNature) listOf(0, 1, 2, 3) else listOf(0)
            var sum = 0.0
            for (nat in nats) {
                val pn = if (!solver.p.trackNature) 1.0 else {
                    val nf = (nat shr 1) and 1
                    val nm = nat and 1
                    (if (nf == 1) f.natOk else 1 - f.natOk) * (if (nm == 1) m.natOk else 1 - m.natOk)
                }
                if (pn <= 0) continue
                for (a in 0 until masks) {
                    if (pf[a] <= 0) continue
                    for (b in 0 until masks) {
                        if (pm[b] <= 0) continue
                        val v = solver.value(l, a, b, nat)
                        if (v == Double.MAX_VALUE) return Double.MAX_VALUE
                        sum += pn * pf[a] * pm[b] * v
                    }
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

            val options = ArrayList<PlanOption>()
            if (breedable) options += breedOptions(egg!!)
            catchDirectly()?.let { options += it }
            val sorted = options.filter { it.seconds < Double.MAX_VALUE / 2 }.sortedWith(compareBy({ !it.now }, { it.seconds }))
            if (sorted.isEmpty()) {
                if (!breedable) problems += "${m.name} no se puede criar y no sale para atraparlo así en ${input.game.n}."
                else problems += "No encuentro cómo conseguir los padres en ${input.game.n}."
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
            return BreedPlan(target, best, sorted.filter { it !== best }.take(6), costs, evolveSteps() + later, problems, notes, eggMoves.toList())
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
                    (statIdx.isEmpty() || (o.ivs != null && statIdx.all { target.ivs[it].accepts(o.ivs[it]) })) &&
                    o.moves.containsAll(eggMoves)
            } ?: return null
            val evolve = evolveSteps(hit.mon)
            val teach = later.filter { st -> target.moves.none { mv -> dex.moveName(mv) == st.title.removePrefix("Enséñale ") && mv in hit.moves } }
            val have = PlanStep(StepKind.HAVE, "Ya lo tienes: tu ${hit.label}", listOf("Cumple todo lo que pides."), mon = hit.mon.id)
            val option = PlanOption("Ya lo tienes", listOf(have), 0.0, true, null, null)
            return BreedPlan(target, option, emptyList(), emptyList(), evolve + teach, problems, notes, eggMoves.toList())
        }

        fun judgeNote() {
            if (statIdx.isEmpty()) return
            notes += if (isWhite) {
                "Para saber los IV: se sacan de sus stats y su nivel o, tras los créditos, el Juez de la Estación Engranaje (Metro Batalla) dice cuál es el mejor stat y si es 31."
            } else {
                "En Perla no hay juez de IV (llega en Platino): los IV se sacan de sus stats y su nivel."
            }
        }

        /** Las parejas posibles y su tiempo, con y sin Piedra Eterna. */
        var bestCombo: Combo? = null

        inner class Combo(val f: Parent, val m: Parent, val everstone: Boolean, val everSteps: List<PlanStep>, val everSecs: Double, val everOrder: Int)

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
            for (o in input.owned) {
                if (o.mon.id in famIds && ownedGender(o) == null) notes += "Dime el sexo de tu ${o.label} (en Tus Pokémon) para contar con él."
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
            for (nat in if (wants) listOf(false, true) else listOf(false)) {
                if (genderless) wildParent(famIds, SlotKind.GENDERLESS, nat)?.let { fSides += it }
                else if (!maleOnly) wildParent(motherIds, SlotKind.FEMALE, nat)?.let { fSides += it }
                wildParent(setOf(DITTO), SlotKind.DITTO, nat)?.let {
                    fSides += it
                    if (!needMoves) mSides += it
                }
                if (!needMoves && !genderless && !femaleOnly) wildParent(maleIds, SlotKind.MALE, nat)?.let { mSides += it }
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
            val solvers = HashMap<Pair<Boolean, Boolean>, IvSolver>()
            fun solver(ever: Boolean, fb: Boolean) = solvers.getOrPut(ever to fb) { IvSolver(problem(ever, fb), egg.number) }

            val combos = ArrayList<Pair<Combo, Double>>()
            for (f in fSides) for (mm in mSides) {
                if (f.slot.kind == SlotKind.DITTO && mm.slot.kind == SlotKind.DITTO) continue
                if (f.owned != null && f.owned == mm.owned) continue
                if (f.slot.kind == SlotKind.GENDERLESS && mm.slot.kind != SlotKind.DITTO) continue
                if (genderless && f.slot.kind != SlotKind.GENDERLESS) continue
                if (needMoves && !mm.mover) continue
                if (maleOnly && f.slot.kind != SlotKind.DITTO) continue
                if (femaleOnly && mm.slot.kind == SlotKind.MALE && mm.slot.species == egg.number) continue
                for (ever in everVariants) {
                    // Naturaleza buscada solo tiene sentido con la piedra.
                    val natWild = (f.owned == null && f.natOk == 1.0 && wants) || (mm.owned == null && mm.natOk == 1.0 && wants)
                    if (natWild && !ever) continue
                    val everSteps = if (ever && !haveEverstone && everCatch != null) listOf(everstoneStep(everCatch)) else emptyList()
                    val everSecs = if (ever && !haveEverstone && everCatch != null) everCatch.seconds else 0.0
                    val everOrder = if (ever && !haveEverstone && everCatch != null) everCatch.view.order else 0
                    val combo = Combo(f, mm, ever, everSteps, everSecs, everOrder)
                    val breedSecs = expected(solver(ever, fbOwned), f, mm)
                    if (breedSecs >= Double.MAX_VALUE / 2) continue
                    combos += combo to (f.seconds + mm.seconds + everSecs + breedSecs)
                }
            }
            if (combos.isEmpty()) return emptyList()
            val dayOrder = input.game.dayCare?.order ?: 0
            fun orderOf(c: Combo) = maxOf(c.f.order, c.m.order, c.everOrder, dayOrder)
            val ranked = combos.sortedWith(compareBy({ !reachable(orderOf(it.first)) }, { it.second }))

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
            if (!fbOwned) {
                val fbCatch = hatchCatch()
                if (fbCatch != null) {
                    val withFb = option(first, solver(first.everstone, true), true, comboLabel(first), egg, fbCatch)
                    if (withFb.seconds < out.first().seconds && withFb.now == out.first().now) {
                        // Las demás, sin él: que se vea en qué se diferencian de la buena.
                        for (i in out.indices) out[i] = out[i].copy(label = out[i].label + ", sin Cuerpo Llama")
                        out.add(0, withFb)
                    }
                }
            }
            return out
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
            steps += c.f.steps
            steps += c.m.steps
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
                    val sim = solver.simulate(c.f.slot, c.m.slot, {
                        Triple(c.f.mask ?: randomMask(p, rnd), c.m.mask ?: randomMask(p, rnd), randomNat(p, c.f, c.m, rnd))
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
            val itemsText = if (known && natKnown) itemsText(solver.bestItems(l, c.f.mask!!, c.m.mask!!, nat0), c) else defaultItems(c, p)
            val rules = if (known && natKnown) keepRules(solver, l, c, c.f.mask!!, c.m.mask!!, nat0) else emptyList()
            val lines = buildList {
                add("${c.f.label.replaceFirstChar { it.uppercase() }} y ${c.m.label}, en la ${input.game.dayCare?.where ?: "guardería"}.")
                add("Huevo: ${pctText(l.eggChance * 100)} cada 256 pasos" + (if (l.sameSpecies) " (misma especie)" else "") + (if (l.differentOt) " (otro entrenador)" else "") + ".")
                add("Nace en ${rules0().hatchSteps(egg.speciesEntry.hc, fb)} pasos" + (if (fb) " (con Cuerpo Llama)" else "") + "; con 5 a la vez, ${fmtSeconds(perEgg)} por huevo, mirándolo.")
                itemsText?.let { add(it) }
                if (rules.isEmpty() && statIdx.isNotEmpty()) add("Cuando sepas los IV de los padres (ponlos en Tus Pokémon), te digo qué crías quedarte.")
            }
            val detail = BreedDetail(eggs, p50, p90, perEgg, l.eggChance, itemsText, rules)
            val step = PlanStep(StepKind.BREED, "Cría hasta el bueno", lines, mean, mon = egg.id, access = null)
            return step to detail
        }

        fun rules0() = rules

        fun randomMask(p: IvProblem, rnd: Random): Int {
            var mask = 0
            for (j in 0 until p.k) if (rnd.nextDouble() < p.q[j]) mask = mask or (1 shl j)
            return mask
        }

        fun randomNat(p: IvProblem, f: Parent, m: Parent, rnd: Random): Int {
            if (!p.trackNature) return 0
            val nf = if (rnd.nextDouble() < f.natOk) 1 else 0
            val nm = if (rnd.nextDouble() < m.natOk) 1 else 0
            return (nf shl 1) or nm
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

        fun itemsText(items: IvSolver.Items, c: Combo): String? {
            val parts = ArrayList<String>()
            if (items.everstone >= 0) parts += "la Piedra Eterna, en ${slotName(items.everstone, c)}"
            if (items.powerStat >= 0) parts += "${BreedItems.name(BreedItems.POWER[items.powerStat])}, en ${slotName(items.powerSlot, c)}"
            return if (parts.isEmpty()) null else "Lleva " + parts.joinToString(" y ") + "."
        }

        fun defaultItems(c: Combo, p: IvProblem): String? {
            if (!p.trackNature) return null
            return when {
                c.f.natOk >= 1 -> "La Piedra Eterna, en ${slotName(0, c)}."
                c.m.natOk >= 1 && rules.everstoneOnMale -> "La Piedra Eterna, en ${slotName(1, c)}."
                rules.everstoneOnMale -> "La Piedra Eterna, en el padre que sea ${joinNatures()}; si ninguno, quédate la primera cría ${joinNatures()} y ponle la piedra."
                else -> "La Piedra Eterna, en la madre (o el Ditto) si es ${joinNatures()}; si no, quédate la primera hembra ${joinNatures()} y ponle la piedra."
            }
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
                val s = IvSolver(problem, egg.number)
                // Los padres, con sus stats en la nueva lista.
                val keep = problem.stats.map { statIdx.indexOf(it) }
                fun remap(p: Parent) = if (p.mask == null) p else Parent(p.label, p.slot, p.steps, p.seconds, p.order,
                    keep.withIndex().fold(0) { acc, (j, old) -> if ((p.mask shr old) and 1 == 1) acc or (1 shl j) else acc },
                    p.natOk, p.needsCheck, p.owned, p.mover)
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

    /** "35 min", "4 h 20 min", "3 días"... */
    fun fmtSeconds(s: Double): String = when {
        s < 60 -> "${s.toInt().coerceAtLeast(1)} s"
        s < 3600 -> "${(s / 60).toInt()} min"
        s < 48 * 3600 -> {
            val h = (s / 3600).toInt()
            val m = ((s - h * 3600) / 60).toInt()
            if (m == 0 || h >= 10) "$h h" else "$h h $m min"
        }
        s < 3600 * 24 * 365 -> "${(s / 86400).toInt()} días de juego"
        else -> "más de un año de juego"
    }
}
