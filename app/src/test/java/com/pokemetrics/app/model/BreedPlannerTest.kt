package com.pokemetrics.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** El ayudante de cría (0.17.0), con los datos de la app: Blanco y Perla. */
class BreedPlannerTest {
    private val dex = TestDex.dex
    private val ls = TestDex.learnsets
    private val white = TestDex.white()
    private val whiteGame = dex.games.getValue(GameContext.WHITE)
    private val whiteMoves = MoveAccessCalc.computeAll(ls, whiteGame, white)

    private fun w(name: String) = white.first { it.name == name }

    private fun plan(
        target: BreedTarget,
        owned: List<OwnedMon> = emptyList(),
        items: Set<String> = emptySet(),
        badges: Int? = Progress.FINISHED,
        quick: Boolean = true,
    ) = BreedPlanner.plan(PlanInput(dex, GameContext.WHITE, whiteGame, white, ls, whiteMoves, target, owned, items, badges, BreedTimes(), 11, quick))

    private fun ivs(vararg pairs: Pair<Int, IvRange>): List<IvRange> =
        List(6) { IvRange.ANY }.toMutableList().also { l -> pairs.forEach { (s, r) -> l[s] = r } }

    private val adamant = setOf(Nature.ADAMANT)
    private val goodIvs = ivs(0 to IvRange.PERFECT, 1 to IvRange.PERFECT, 5 to IvRange(25, 31))

    @Test
    fun aScraggyFromNothing() {
        val p = plan(BreedTarget(w("Scraggy").id, natures = adamant, ivs = goodIvs), quick = false)
        val best = assertNotNull(p.best).let { p.best!! }
        assertTrue(best.now)
        assertTrue(best.seconds in 60.0..1e7)
        assertTrue(best.steps.any { it.kind == StepKind.BREED })
        // Sin Piedra Eterna: el plan la consigue (Roggenrola la lleva la mitad de las veces).
        assertTrue(best.steps.any { it.kind == StepKind.ITEM && "Roggenrola" in it.lines.first() })
        // Lo que cuesta cada cosa: una línea por condición; sin ella, siempre menos.
        assertEquals(4, p.costs.size)
        assertTrue(p.costs.all { it.without <= best.seconds + 1 })
        val b = best.breed!!
        assertTrue(b.p50Seconds!! <= b.p90Seconds!!)
    }

    @Test
    fun aVolcaronaFromTheGiftEgg() {
        // 0.21.7, suyo: "la app me dice que no encuentra cómo conseguir los padres... ¿no puedo criar con el Volcarona
        // que te dan a nivel alto y su larva en un huevo? ¿O con un Ditto?". Larvesta solo sale del huevo de regalo de
        // la Ruta 18 y Volcarona, del Castillo Ancestral tras la historia: ninguno de los dos se atrapa en una zona.
        val target = BreedTarget(w("Volcarona").id, natures = setOf(Nature.TIMID), ivs = ivs(3 to IvRange.PERFECT, 5 to IvRange.PERFECT))
        val p = plan(target, quick = false)
        assertTrue(p.problems.toString(), p.problems.isEmpty())
        val best = p.best!!
        val steps = best.steps.joinToString(" | ") { it.title }
        assertTrue(steps, best.steps.any { it.kind == StepKind.BREED })
        // Con lo que se consigue una vez, y el sexo dicho: con un Ditto vale lo que salga; con otro, solo si sale bien.
        val oneOff = best.steps.filter { "huevo de Larvesta" in it.title || "Volcarona" in it.title && "Castillo Ancestral" in it.title }
        assertTrue(steps, oneOff.isNotEmpty())
        for (o in listOf(best) + p.others) {
            val t = o.steps.joinToString(" | ") { it.title + " " + it.lines.joinToString() + " " + it.alert }
            if ("huevo de Larvesta" in t && "Ditto" !in t) assertTrue(t, "Solo si sale" in t)
        }
        // Y, si ya tienes uno (con su sexo), cuenta con él y no vuelve a pedirlo.
        val mine = OwnedMon(1, w("Larvesta"), "Larvesta", 'F', Nature.TIMID, null, null, emptySet(), false)
        val p2 = plan(target, listOf(mine))
        assertTrue(p2.best!!.steps.any { it.kind == StepKind.HAVE })
        assertTrue(p2.best!!.steps.none { "huevo de Larvesta" in it.title })
    }

    @Test
    fun dittoInPearlAndWhyThereAreNoParents() {
        // En Perla, Ditto solo sale con el Pokéradar (tras la Nacional): sin él, nada sin sexo se podía criar (0.21.7).
        val pearl = TestDex.pearl()
        val game = dex.games.getValue(GameContext.PEARL)
        val gm = MoveAccessCalc.computeAll(ls, game, pearl)
        val bronzor = pearl.first { it.name == "Bronzor" }
        val p = BreedPlanner.plan(PlanInput(dex, GameContext.PEARL, game, pearl, ls, gm, BreedTarget(bronzor.id, ivs = goodIvs),
            emptyList(), emptySet(), Progress.FINISHED, BreedTimes(), 11, true))
        assertTrue(p.problems.toString(), p.problems.isEmpty())
        assertTrue(p.best!!.steps.any { it.kind == StepKind.CATCH && "Ditto" in it.title && it.lines.any { l -> "Pokéradar" in l } })
        // Y, si no hay padres, por qué: en Blanco, lo que solo sale en el Bosque Blanco.
        val q = plan(BreedTarget(w("Abra").id, ivs = goodIvs))
        assertTrue(q.problems.toString(), q.problems.single().contains("Bosque Blanco"))
    }

    @Test
    fun yourOwnParentsAndWhatToKeep() {
        // Una Scraggy y un Scraggy tuyos, Firmes, con sus IV sabidos: el plan los usa y dice qué crías quedarse.
        val f = OwnedMon(1, w("Scraggy"), "Scraggy", 'F', Nature.ADAMANT, null, listOf(31, 20, 5, 5, 5, 28), emptySet(), false)
        val m = OwnedMon(2, w("Scraggy"), "Scraggy", 'M', Nature.HARDY, null, listOf(3, 31, 5, 5, 5, 10), emptySet(), false)
        val p = plan(BreedTarget(w("Scraggy").id, natures = adamant, ivs = goodIvs), listOf(f, m), setOf(BreedItems.EVERSTONE))
        val best = p.best!!
        // Los dos padres y la Piedra Eterna, con su ✓.
        assertEquals(3, best.steps.count { it.kind == StepKind.HAVE })
        assertTrue(best.steps.any { it.kind == StepKind.HAVE && "Piedra Eterna" in it.title })
        assertTrue(best.breed!!.rules.isNotEmpty())
        assertTrue(best.breed!!.items!!.contains("Piedra Eterna"))
        // Mejor que empezar de cero.
        val fromScratch = plan(BreedTarget(w("Scraggy").id, natures = adamant, ivs = goodIvs)).best!!
        assertTrue(best.seconds < fromScratch.seconds)
    }

    @Test
    fun theEggMoveFather() {
        val drain = dex.moves.first { it.n == "Puño Drenaje" }.id
        val p = plan(BreedTarget(w("Scrafty").id, natures = adamant, ivs = goodIvs, moves = listOf(drain)))
        assertEquals(listOf(drain), p.eggMoves)
        assertTrue(p.best!!.steps.any { it.kind == StepKind.FATHER })
        // Y evolucionarlo, después.
        assertTrue(p.later.any { it.kind == StepKind.EVOLVE })
    }

    @Test
    fun yourFlameBodyCounts() {
        // Sin él, el plan va a por un Litwick con Cuerpo Llama (y lo apunta con esa habilidad).
        val target = BreedTarget(w("Scraggy").id, natures = adamant, ivs = goodIvs)
        val fbAbility = w("Litwick").abilities.first { it.name == "Cuerpo Llama" }.id
        val catchFb = plan(target).best!!.steps.first { it.kind == StepKind.CATCH && it.ability != null }
        assertEquals(fbAbility, catchFb.ability)
        // Con el tuyo: un paso con ✓ y ya no hay que atraparlo; tarda menos.
        val litwick = OwnedMon(4, w("Litwick"), "Litwick", null, null, fbAbility, null, emptySet(), false)
        val with = plan(target, listOf(litwick)).best!!
        assertTrue(with.steps.any { it.kind == StepKind.HAVE && "Cuerpo Llama" in it.title })
        assertTrue(with.steps.none { it.kind == StepKind.CATCH && it.ability != null })
        // Sin saber su habilidad (puede ser Absorbe Fuego), no cuenta.
        val unknown = plan(target, listOf(litwick.copy(ability = null))).best!!
        assertTrue(unknown.steps.none { it.kind == StepKind.HAVE })
    }

    // ---- 0.18.1: más listo con lo tuyo ("si le marco que tengo uno con el movimiento huevo, que no me haga
    // pillar al otro"; "que no me diga de pillar un Tympole si ya le digo que tengo un Seismitoad").

    private val mud by lazy { dex.moves.first { it.n == "Bomba Fango" }.id }
    private val swift by lazy { w("Tympole").abilities.first { it.name == "Nado Rápido" }.id }
    private val seismitoad by lazy {
        BreedTarget(w("Seismitoad").id, natures = setOf(Nature.QUIET), ability = swift,
            ivs = ivs(0 to IvRange(30, 31), 2 to IvRange.PERFECT, 3 to IvRange.PERFECT), moves = listOf(mud))
    }

    @Test
    fun yourOwnEggMoveFather() {
        val tympole = OwnedMon(5, w("Tympole"), "Tympole", 'M', null, swift, null, setOf(mud), false)
        // Macho y lo sabe: es el padre; nada de buscar otro.
        val male = plan(seismitoad, listOf(tympole)).best!!
        assertTrue(male.steps.none { it.kind == StepKind.FATHER })
        assertTrue(male.steps.any { it.kind == StepKind.HAVE && "Tympole" in it.title })
        // Sin decir el sexo: se pregunta (con un toque), y mientras tanto el plan busca otro padre.
        val unknown = plan(seismitoad, listOf(tympole.copy(gender = null)))
        val ask = unknown.asks.single()
        assertEquals(5L, ask.buildId)
        assertTrue("Bomba Fango" in ask.why)
        assertEquals(listOf('M', 'F'), ask.answers.map { it.gender })
        // Hembra: no lo pasa (Gen 5: solo el padre), y el plan lo dice arriba del paso del padre (0.19.3).
        val female = plan(seismitoad, listOf(tympole.copy(gender = 'F'))).best!!
        val father = female.steps.single { it.kind == StepKind.FATHER }
        assertTrue(father.alert.toString(), "solo los pasa el padre" in father.alert!!)
    }

    @Test
    fun yourSeismitoadIsUsed() {
        val seis = OwnedMon(6, w("Seismitoad"), "Seismitoad", null, null, swift, null, emptySet(), false)
        assertTrue(plan(seismitoad, listOf(seis)).asks.any { it.buildId == 6L })
        // Hembra: es la madre; no se atrapa ningún Tympole.
        val asMother = plan(seismitoad, listOf(seis.copy(gender = 'F'))).best!!
        assertTrue(asMother.steps.any { it.kind == StepKind.HAVE && "Seismitoad" in it.title })
        assertTrue(asMother.steps.none { it.kind == StepKind.CATCH && it.mon == w("Tympole").id })
        // Macho con Bomba Fango: es el padre; la madre que se atrapa lo dice.
        val asFather = plan(seismitoad, listOf(seis.copy(gender = 'M', moves = setOf(mud)))).best!!
        assertTrue(asFather.steps.none { it.kind == StepKind.FATHER })
        assertTrue(asFather.steps.any { st -> st.lines.any { "Es la madre: tu Seismitoad es macho" in it } })
        // Macho sin Bomba Fango (no la puede aprender): no sirve de padre, y se dice por qué.
        val useless = plan(seismitoad, listOf(seis.copy(gender = 'M')))
        assertTrue(useless.unused.any { "Seismitoad" in it && "no sabe Bomba Fango" in it })
    }

    @Test
    fun yourMaleLearnsTheEggMove() {
        // Un Stunfisk ♂ tuyo que aún no sabe Bomba Fango (lo aprende subiendo de nivel): se le enseña.
        val stunfisk = OwnedMon(4, w("Stunfisk"), "Stunfisk", 'M', null, null, null, emptySet(), false)
        val best = plan(seismitoad, listOf(stunfisk)).best!!
        assertTrue(best.steps.none { it.kind == StepKind.FATHER })
        val teach = best.steps.single { it.kind == StepKind.TEACH }
        assertEquals(4L, teach.buildId)
        assertEquals(listOf(mud), teach.moves)
    }

    @Test
    fun yourHelpersAbilityIsAsked() {
        val litwick = OwnedMon(9, w("Litwick"), "Litwick", null, null, null, null, emptySet(), false)
        val ask = plan(BreedTarget(w("Scraggy").id, natures = adamant, ivs = goodIvs), listOf(litwick)).asks.single()
        assertTrue(ask.answers.any { it.label == "Cuerpo Llama" && it.ability != null })
    }

    @Test
    fun tooLateToLearnIt() {
        // Infierno: Chandelure no lo aprende; Lampent sí, al nivel 38. Un Chandelure tuyo ya no; un Lampent, sí.
        val inferno = dex.moves.first { it.n == "Infierno" }.id
        val target = BreedTarget(w("Chandelure").id, moves = listOf(inferno))
        val chandelure = OwnedMon(7, w("Chandelure"), "Chandelure", 'M', null, null, null, emptySet(), false)
        val late = plan(target, listOf(chandelure))
        assertTrue(late.best!!.seconds > 0)
        assertTrue(late.unused.any { "ya no puede aprender Infierno" in it && "Lampent" in it })
        val lampent = OwnedMon(8, w("Lampent"), "Lampent", 'M', null, null, null, emptySet(), false)
        val now = plan(target, listOf(lampent))
        assertEquals(0.0, now.best!!.seconds, 0.0)
        assertTrue(now.later.any { it.kind == StepKind.TEACH && "Infierno" in it.title })
        assertTrue(now.later.any { it.kind == StepKind.EVOLVE })
    }

    @Test
    fun powerItemsAlwaysSaid() {
        // Una madre tuya Mansa con At. Esp. 31 y un padre del que no sabes los IV: la piedra en ella y el recio, dicho.
        val mom = OwnedMon(1, w("Palpitoad"), "Palpitoad", 'F', Nature.QUIET, swift, listOf(10, 10, 10, 31, 10, 10), emptySet(), false)
        val dad = OwnedMon(4, w("Stunfisk"), "Stunfisk", 'M', null, null, null, setOf(mud), false)
        val withPower = plan(seismitoad, listOf(mom, dad), setOf(BreedItems.EVERSTONE, "power-weight")).best!!
        val items = withPower.breed!!.items!!
        assertTrue(items, "Piedra Eterna en la madre" in items && "Pesa Recia" in items)
        // Las fichas de los dos: su papel, lo que lleva, sus IV y lo que aporta.
        val parents = withPower.breed!!.parents
        assertEquals(listOf("Madre", "Padre"), parents.map { it.role })
        assertEquals("Piedra Eterna", parents[0].item)
        assertEquals("31", parents[0].ivs.single { it.stat == "AtE" }.text)
        assertEquals(true, parents[0].ivs.single { it.stat == "AtE" }.good)
        assertTrue(parents[1].brings.any { "Bomba Fango" in it })
        // Sin ninguno: dónde se consiguen.
        val without = plan(seismitoad, listOf(mom, dad), setOf(BreedItems.EVERSTONE)).best!!
        assertTrue(without.steps.single { it.kind == StepKind.BREED }.lines.any { "16 PB" in it })
        // Con los IV de los dos, el recio en el que tiene bueno un stat (y la piedra no la lleva).
        val known = plan(seismitoad, listOf(mom.copy(nature = Nature.CAREFUL), dad.copy(ivs = listOf(30, 0, 31, 0, 0, 0), nature = Nature.HARDY)),
            setOf(BreedItems.EVERSTONE, "power-lens")).best!!
        assertTrue(known.breed!!.items!!.contains("Lente Recia"))
        assertTrue(known.breed!!.parents.any { it.item == "Lente Recia" && it.role == "Madre" })
    }

    @Test
    fun itemsWhereBothCanGive() {
        // Su caso (0.18.2): una cría hembra Mansa con AtE 31 y un padre Mansa que sabe Bomba Fango (sin saber sus IV).
        // "Lo ideal sería el objeto recio a la hembra que aporta los IV y la Piedra Eterna al padre."
        val target = seismitoad.copy(ivs = ivs(0 to IvRange(30, 31), 2 to IvRange.PERFECT, 3 to IvRange.PERFECT, 4 to IvRange.PERFECT))
        val mom = OwnedMon(1, w("Tympole"), "Tympole", 'F', Nature.QUIET, swift, listOf(0, 0, 0, 31, 0, 0), emptySet(), false)
        val dad = OwnedMon(2, w("Tympole"), "Tympole", 'M', Nature.QUIET, swift, null, setOf(mud), false)
        val best = plan(target, listOf(mom, dad), setOf(BreedItems.EVERSTONE, "power-weight", "power-lens")).best!!
        val parents = best.breed!!.parents
        println(best.breed!!.items)
        assertEquals("Lente Recia", parents.single { it.role == "Madre" }.item)
        assertEquals("Piedra Eterna", parents.single { it.role == "Padre" }.item)
    }

    @Test
    fun judgeANewChild() {
        // Suyo, 0.18.2: "Cría nueva": que me diga si descartarla o no.
        val mom = OwnedMon(1, w("Palpitoad"), "Palpitoad", 'F', Nature.QUIET, swift, listOf(10, 10, 10, 31, 10, 10), emptySet(), false)
        val dad = OwnedMon(5, w("Tympole"), "Tympole", 'M', Nature.HARDY, swift, listOf(30, 0, 31, 0, 0, 0), setOf(mud), false)
        val p = plan(seismitoad, listOf(mom, dad), setOf(BreedItems.EVERSTONE))
        val judge = assertNotNull(p.judge).let { p.judge!! }
        fun v(g: Char?, n: Nature?, good: Map<Int, Boolean>, ab: Int? = swift) = judge.verdict(NewChild(g, n, ab, good)).also {
            println("cría $g ${n?.label} $good → ${it.kind} ${it.title} ${it.lines}")
        }
        assertEquals(VerdictKind.NEED_INFO, v(null, Nature.QUIET, emptyMap()).kind)
        assertEquals(VerdictKind.FINAL, v('F', Nature.QUIET, mapOf(0 to true, 2 to true, 3 to true)).kind)
        assertEquals(VerdictKind.DISCARD, v('F', Nature.HARDY, mapOf(0 to false, 2 to false, 3 to false)).kind)
        // Una hembra Mansa con PS, Df y AtE buenos salvo la habilidad: mejor que la madre (solo AtE).
        val keep = v('F', Nature.QUIET, mapOf(0 to true, 2 to true, 3 to true), ab = w("Tympole").abilities.first { it.name != "Nado Rápido" && !it.hidden }.id)
        assertEquals(VerdictKind.KEEP, keep.kind)
        assertEquals(1L, keep.replaces)
        // Sin saber sus IV: depende, y dice qué mirar.
        val depends = v('F', Nature.QUIET, emptyMap())
        assertEquals(VerdictKind.DEPENDS, depends.kind)
        assertTrue(depends.title.startsWith("Mira"))
        assertTrue(depends.lines.any { "descártala" in it })
        // Lo que se sabe de una cría ("vale", "no vale") cuenta como sus IV en el plan.
        val child = OwnedMon(7, w("Tympole"), "Tympole", 'F', Nature.QUIET, swift, null, setOf(mud), false,
            ivRanges = List(6) { 0..31 }.toMutableList().also { it[0] = 30..31; it[2] = 31..31; it[3] = 31..31 })
        assertEquals(0.0, plan(seismitoad, listOf(child)).best!!.seconds, 0.0)
    }

    @Test
    fun alreadyHaveIt() {
        val mine = OwnedMon(3, w("Scraggy"), "Scraggy", 'M', Nature.ADAMANT, null, listOf(31, 31, 0, 0, 0, 26), emptySet(), false)
        val p = plan(BreedTarget(w("Scrafty").id, natures = adamant, ivs = goodIvs), listOf(mine))
        assertEquals(0.0, p.best!!.seconds, 0.0)
        assertTrue(p.later.any { it.kind == StepKind.EVOLVE })
    }

    @Test
    fun genderlessAndMaleOnlyNeedDitto() {
        // Klink no tiene sexo, Throh es siempre macho: con Ditto, que en Blanco es de después de la historia.
        // Con un IV, atraparlo tal cual (1 de cada 32) es lo más rápido; con tres, criar con Ditto, aunque haya que esperar.
        for (name in listOf("Klink", "Throh")) {
            val one = plan(BreedTarget(w(name).id, ivs = ivs(1 to IvRange.PERFECT)), badges = 5).best!!
            assertEquals(name, "Atraparlo tal cual", one.label)
            val three = plan(BreedTarget(w(name).id, ivs = ivs(0 to IvRange.PERFECT, 1 to IvRange.PERFECT, 5 to IvRange.PERFECT)), badges = 5).best!!
            assertTrue(name, !three.now)
            assertTrue(name, three.steps.any { "Ditto" in it.title })
        }
    }

    @Test
    fun whatCannotBe() {
        // Zekrom no se cría ni sale en las zonas.
        assertNull(plan(BreedTarget(w("Zekrom").id, ivs = ivs(0 to IvRange.PERFECT))).best)
        // Hembra imposible.
        assertTrue(plan(BreedTarget(w("Throh").id, gender = 'F')).problems.isNotEmpty())
    }

    @Test
    fun pearlToo() {
        val pearl = TestDex.pearl()
        val game = dex.games.getValue(GameContext.PEARL)
        val gm = MoveAccessCalc.computeAll(ls, game, pearl)
        val shinx = pearl.first { it.name == "Shinx" }
        val p = BreedPlanner.plan(
            PlanInput(dex, GameContext.PEARL, game, pearl, ls, gm, BreedTarget(shinx.id, natures = adamant, ivs = goodIvs), emptyList(), emptySet(), null, BreedTimes(), 11, true),
        )
        val best = p.best!!
        assertTrue(best.steps.any { it.kind == StepKind.BREED })
        // En Perla no hay objetos recios en la cría, y la Piedra Eterna la llevan Geodude y Graveler (5 %).
        assertTrue(best.steps.none { "Recia" in it.title || "Recio" in it.title })
    }

    @Test
    fun plansAreSaved() {
        val t = BreedTarget(w("Scraggy").id, 'F', adamant + Nature.JOLLY, 7, goodIvs, listOf(1, 2))
        val back = StateCodec.decodePlans(StateCodec.encodePlans(listOf(BreedPlanSpec(42, t))))
        assertEquals(listOf(BreedPlanSpec(42, t)), back)
        assertEquals(emptyList<BreedPlanSpec>(), StateCodec.decodePlans("[{\"id\":1}]"))
        val items = mapOf(GameContext.WHITE to setOf(BreedItems.EVERSTONE, "power-anklet"))
        assertEquals(items, StateCodec.decodeBreedItems(StateCodec.encodeBreedItems(items)))
        val times = BreedTimes(bikeStepsPerSecond = 12.0, checkSeconds = 90)
        assertEquals(times, StateCodec.decodeBreedTimes(StateCodec.encodeBreedTimes(times)))
        val b = Build(id = 5, mon = 559, mine = true, gender = 'F', ivsKnown = true, otherOt = true)
        val bb = StateCodec.decodeBuilds(StateCodec.encodeBuilds(listOf(b))).single()
        assertEquals('F', bb.gender)
        assertTrue(bb.ivsKnown && bb.otherOt)
        // Lo de antes de la 0.17.0 se lee igual (sin sexo ni IV sabidos).
        val old = StateCodec.decodeBuilds("[{\"id\":5,\"mon\":559,\"mine\":true}]").single()
        assertNull(old.gender)
        assertTrue(!old.ivsKnown && !old.otherOt)
        assertNull(old.ivLow)
        // Lo que se sabe de una cría (0.18.2), guardado.
        val child = Build(id = 6, mon = 535, mine = true, ivLow = listOf(30, 0, 31, 0, 0, 0), ivHigh = listOf(31, 31, 31, 30, 31, 31))
        val cb = StateCodec.decodeBuilds(StateCodec.encodeBuilds(listOf(child))).single()
        assertEquals(child.ivLow, cb.ivLow)
        assertEquals(child.ivHigh, cb.ivHigh)
    }

    // ---- 0.19.2: el padre de la ficha y el del plan; qué buscar al atrapar.

    private val tepig by lazy { TestDex.white(starter = "tepig") }
    private val tepigMoves by lazy { MoveAccessCalc.computeAll(ls, whiteGame, tepig) }
    private fun tw(name: String) = tepig.first { it.name == name }
    private val leechSeed by lazy { dex.moves.first { it.n == "Drenadoras" }.id }

    private fun tepigPlan(target: BreedTarget, owned: List<OwnedMon> = emptyList(), items: Set<String> = emptySet()) =
        BreedPlanner.plan(PlanInput(dex, GameContext.WHITE, whiteGame, tepig, ls, tepigMoves, target, owned, items, Progress.FINISHED, BreedTimes(), 11, true))

    @Test
    fun theTradedCottoneeIsFemale() {
        // Suyo: "la app me dice que Drenadoras lo aprende con un Cottonee, pero la sección de crianza me dice que
        // con Sunkern". El Cottonee de Ciudad Esmalte es hembra: de padre, solo criando un macho.
        val ferrothorn = tw("Ferrothorn")
        val route = MonLearn.routesOf(ferrothorn, tepig.filter { !it.isForm }.associateBy { it.number }, ls, whiteGame.vg, dex, tepigMoves)[leechSeed]!!
            .first { it.way == MonLearnWay.EGG }
        assertEquals("Cottonee", route.father?.name)
        assertTrue(route.fatherHow!!.bredMale)
        val lines = route.explain(ferrothorn, tepigMoves.breeding, "Guardería").second
        assertTrue(lines.toString(), lines.any { "Ciudad Esmalte es hembra" in it })
        // Los demás que lo saben, sin su propia familia ni la del elegido; Sunkern entre ellos.
        val others = route.fathers.map { it.first.name }
        assertTrue(others.toString(), "Sunkern" in others && "Ferroseed" !in others && "Whimsicott" !in others)
        // Munchlax solo llega macho; un macho de Cottonee, criándolo.
        assertEquals('F', tepigMoves.breeding.onlySex(tw("Cottonee")))
        assertEquals('F', tepigMoves.breeding.onlySex(tw("Whimsicott")))
        assertEquals('M', tepigMoves.breeding.onlySex(tw("Munchlax")))
        assertNull(tepigMoves.breeding.onlySex(tw("Petilil")))
    }

    @Test
    fun thePlanSaysWhyItsFather() {
        val p = tepigPlan(BreedTarget(tw("Ferrothorn").id, ivs = ivs(2 to IvRange.PERFECT), moves = listOf(leechSeed)))
        val father = p.best!!.steps.single { it.kind == StepKind.FATHER }
        assertTrue(father.lines.toString(), father.lines.any { it.startsWith("Por qué Sunkern") })
        assertTrue(father.lines.toString(), father.lines.any { "Cottonee (el de la ficha)" in it && "solo llega hembra" in it })
        // A su nivel (47) ya no sabe Drenadoras: el Recordador, con una Escama Corazón.
        assertTrue(father.lines.any { "Recordador de Movimientos de Ciudad Loza" in it })
        // Con Ditto, el huevo sería de Sunkern: nunca "un Ditto + un Sunkern".
        assertTrue((listOf(p.best!!) + p.others).none { "Ditto + un Sunkern" in it.label })
        // Con una Escama Corazón, el Recordador cuesta menos.
        val withScale = tepigPlan(BreedTarget(tw("Ferrothorn").id, ivs = ivs(2 to IvRange.PERFECT), moves = listOf(leechSeed)), items = setOf(BreedItems.HEART_SCALE))
        assertTrue(withScale.best!!.seconds < p.best!!.seconds)
        assertTrue(withScale.best!!.steps.single { it.kind == StepKind.FATHER }.lines.any { "(tienes)" in it })
    }

    @Test
    fun aWildFatherThatAlreadyKnowsIt() {
        // Un Stunfisk salvaje sabe Bomba Fango si es de nivel bajo (los cuatro últimos de su nivel).
        val stunfisk = w("Stunfisk")
        val lv = ls.of(stunfisk.id, whiteGame.vg)!!.levelUp
        val until = WildMoves.knowsUntil(lv, mud, 30, 60)!!
        assertTrue(mud in WildMoves.at(lv, until) && mud !in WildMoves.at(lv, until + 1))
        val father = plan(seismitoad).best!!.steps.single { it.kind == StepKind.FATHER }
        assertTrue(father.lines.toString(), father.lines.any { "ya lo sabe" in it })
        assertTrue(father.lines.none { "Recordador" in it })
    }

    @Test
    fun whatToLookForWhenCatching() {
        // Solo Df 31: compensa escoger el padre (1 de cada 32) y lo dice en concreto.
        val p = tepigPlan(BreedTarget(tw("Ferrothorn").id, ivs = ivs(2 to IvRange.PERFECT), moves = listOf(leechSeed)))
        val steps = p.best!!.steps
        val picky = steps.mapNotNull { it.look }.single { !it.any }
        assertEquals(listOf("Df 31"), picky.items)
        assertTrue(picky.notes.toString(), picky.notes.any { "1 de cada 32" in it } && picky.notes.any { "antes que quedándote" in it })
        // El total cuenta las capturas de más.
        assertEquals(steps.sumOf { it.seconds }, p.best!!.seconds, 1.0)
        // Con naturaleza y tres IV: vale la primera, y dice lo poco que ahorraría escoger.
        val three = tepigPlan(BreedTarget(tw("Ferrothorn").id, natures = setOf(Nature.RELAXED), moves = listOf(leechSeed),
            ivs = ivs(0 to IvRange.PERFECT, 2 to IvRange.PERFECT, 4 to IvRange.PERFECT)), items = setOf(BreedItems.EVERSTONE))
        val mother = three.best!!.steps.first { it.kind == StepKind.CATCH && it.mon == tw("Ferroseed").id }.look!!
        assertTrue(mother.any)
        assertTrue(mother.notes.toString(), mother.notes.any { "ahorraría" in it && "no compensa" in it })
    }

    @Test
    fun aBadFerroseedOfYours() {
        // Suyo: "si le registro un Ferroseed malo, ¿me seguirá diciendo que capture un Ferroseed?". Cuesta casi lo
        // mismo que uno nuevo: se usa el tuyo. Y si no, se dice qué le falta.
        val target = BreedTarget(tw("Ferrothorn").id, natures = setOf(Nature.RELAXED), moves = listOf(leechSeed),
            ivs = ivs(0 to IvRange.PERFECT, 2 to IvRange.PERFECT, 4 to IvRange.PERFECT))
        val bad = OwnedMon(1, tw("Ferroseed"), "Ferroseed", 'F', Nature.BRAVE, null, listOf(10, 10, 10, 10, 10, 10), emptySet(), false)
        val p = tepigPlan(target, listOf(bad), setOf(BreedItems.EVERSTONE))
        assertTrue(p.best!!.steps.any { it.kind == StepKind.HAVE && "Ferroseed" in it.title })
        // Solo con el Df: uno escogido ahorra mucho más que el tuyo, que no tiene nada.
        val df = tepigPlan(BreedTarget(tw("Ferrothorn").id, ivs = ivs(2 to IvRange.PERFECT), moves = listOf(leechSeed)),
            listOf(bad.copy(ivs = listOf(31, 31, 0, 31, 31, 31))))
        assertTrue(df.unused.toString(), df.best!!.steps.any { it.kind == StepKind.HAVE && "Ferroseed" in it.title } ||
            df.unused.any { "no tiene ninguno de los IV que pides" in it })
    }

    @Test
    fun whatChildrenServe() {
        // Suyo, 0.20.0: "me gustaría que al menos me diera todo lo que puede salir que nos sirva". Ferrothorn Plácida
        // con PS, Df y DfE 31 y Drenadoras, sin nada tuyo: la buena, las que mejoran a un padre, y las demás.
        val target = BreedTarget(tw("Ferrothorn").id, natures = setOf(Nature.RELAXED), moves = listOf(leechSeed),
            ivs = ivs(0 to IvRange.PERFECT, 2 to IvRange.PERFECT, 4 to IvRange.PERFECT))
        val b = tepigPlan(target, items = setOf(BreedItems.EVERSTONE)).best!!.breed!!
        println(b.useful.joinToString("\n") { "${it.title} · ${it.lead} ${it.blocks} ${BreedPlanner.pctText(it.chance * 100)}" })
        println(b.usefulNote)
        println(b.atBirth)
        assertEquals(1.0, b.useful.sumOf { it.chance }, 1e-6)
        assertEquals(VerdictKind.FINAL, b.useful.first().kind)
        assertEquals(VerdictKind.DISCARD, b.useful.last().kind)
        assertTrue(b.useful.any { it.kind == VerdictKind.KEEP && it.blocks.isNotEmpty() && it.blocks.all { bl -> bl.rows.isNotEmpty() } })
        // Lo que se mira al nacer: la característica y su Df a nivel 1 (Plácida): con 6, no vale.
        assertTrue(b.atBirth.toString(), b.atBirth.any { "«Buen fajador»" in it })
        assertTrue(b.atBirth.toString(), b.atBirth.any { "A nivel 1, Plácida" in it && "Df 6" in it })
    }

    @Test
    fun aNewChildByWhatYouSee() {
        // Suyo, 0.20.0: "poder simplemente poner los stats, naturaleza y sexo y la app ya me diga si debo investigar
        // más o qué debo hacer". Con su Ferroseed madre (Plácida, Df 31) y un padre con Drenadoras.
        val target = BreedTarget(tw("Ferrothorn").id, natures = setOf(Nature.RELAXED), moves = listOf(leechSeed),
            ivs = ivs(0 to IvRange.PERFECT, 2 to IvRange.PERFECT, 4 to IvRange.PERFECT))
        val mom = OwnedMon(1, tw("Ferroseed"), "Ferroseed", 'F', Nature.RELAXED, null, listOf(10, 10, 31, 10, 10, 10), emptySet(), false)
        val p = tepigPlan(target, listOf(mom), setOf(BreedItems.EVERSTONE))
        val judge = p.judge!!
        fun v(c: NewChild) = judge.verdict(c).also { println("${c.gender} ${c.nature?.label} ${c.seen} → ${it.kind} ${it.title} ${it.lines} ${it.checks} ${it.reads}") }
        // Df 6 a nivel 1: no vale (IV 0-17), lo dice solo.
        val low = v(NewChild('F', Nature.RELAXED, null, emptyMap(), ChildSeen(1, mapOf(2 to 6))))
        assertEquals(false, low.reads[2]!!.good)
        assertTrue(low.reads[2]!!.deduced)
        assertEquals("IV 0-17", low.reads[2]!!.possible)
        // Sin stats: qué mirar a nivel 1 y cómo saber el resto (la característica, el juez, subirla de nivel).
        val none = v(NewChild('F', Nature.RELAXED, null, emptyMap()))
        assertEquals(VerdictKind.DEPENDS, none.kind)
        assertTrue(none.reads[2]!!.hint.toString(), none.reads[2]!!.hint!!.contains("con 6, no vale"))
        assertTrue(none.checks.toString(), none.checks.any { "característica" in it })
        assertTrue(none.checks.toString(), none.checks.any { "juez" in it && "«inmejorable»" in it })
        assertTrue(none.checks.toString(), none.checks.any { it.startsWith("A nivel 8") && "Df 24 o más" in it })
        // "Duerme mucho": ningún 31; el juez lo confirma de la Df.
        val sleepy = v(NewChild('F', Nature.RELAXED, null, emptyMap(), ChildSeen(characteristic = Characteristic(0, 2))))
        assertTrue(sleepy.reads.values.all { it.good == false })
        val named = v(NewChild('F', Nature.RELAXED, null, emptyMap(), ChildSeen(judge = JudgeSaid(setOf(0, 2, 4), 3))))
        assertEquals(VerdictKind.FINAL, named.kind)
        // Lo apuntado que no cuadra.
        assertEquals("Algo no cuadra", v(NewChild('F', Nature.RELAXED, null, emptyMap(), ChildSeen(1, mapOf(2 to 9)))).title)
        // Suyo: "que contemple cuántos caramelos raros tengo, para poder hacer soft reset". Con 10, llega a nivel 11:
        // la Df y los PS se ven; la DfE (nivel 34), no del todo. Con 40, todo de una vez, antes que el juez.
        val ten = v(NewChild('F', Nature.RELAXED, null, emptyMap(), ChildSeen(1, mapOf(0 to 12, 2 to 7)), candies = 10))
        assertTrue(ten.checks.toString(), ten.checks.any { "reinicia sin guardar" in it && "llegas a nivel 11" in it })
        assertTrue(ten.checks.toString(), ten.checks.any { it.startsWith("Su DfE se ve del todo a nivel 34") && "te faltan 23" in it })
        val forty = v(NewChild('F', Nature.RELAXED, null, emptyMap(), ChildSeen(1, mapOf(0 to 12, 2 to 7)), candies = 40))
        assertTrue(forty.checks.toString(), forty.checks.any { it.startsWith("Con tus 40 Caramelos Raros") })
        assertTrue(forty.checks.toString(), forty.checks.any { it.startsWith("A nivel 34 (33 en total)") })
        assertTrue(forty.checks.indexOfFirst { it.startsWith("Con tus 40") } < forty.checks.indexOfFirst { "juez" in it })
        assertTrue(StateCodec.decodeCounts(StateCodec.encodeCounts(mapOf("white" to 12))) == mapOf("white" to 12))
    }

    @Test
    fun whatIsHardToSeeAndTheRecipe() {
        // Suyo, 0.21.0: "tener un IV fuera de 31 dificulta su detección: los de 31 te los dice el juez, pero los
        // otros no... Quiero que esté todo contemplado, y sea más claro en cómo se hará".
        val zero = IvRange(0, 0)
        fun target(vel: IvRange) = BreedTarget(tw("Ferrothorn").id, natures = setOf(Nature.RELAXED), ivs = ivs(0 to IvRange.PERFECT, 2 to IvRange.PERFECT, 5 to vel))
        fun plan(t: BreedTarget, items: Set<String>, badges: Int? = Progress.FINISHED, candies: Int? = 40) =
            BreedPlanner.plan(PlanInput(dex, GameContext.WHITE, whiteGame, tepig, ls, tepigMoves, t, emptyList(), items, badges, BreedTimes(), 11, true, candies))
        // La Vel 0 cuesta más que la Vel 31: el juez no la ve, hay que subir las crías.
        val ever = setOf(BreedItems.EVERSTONE)
        assertTrue(plan(target(zero), ever).best!!.seconds > plan(target(IvRange.PERFECT), ever).best!!.seconds)
        // Sin el juez (antes de los créditos), los 31 también cuestan más.
        assertTrue(plan(target(IvRange.PERFECT), ever, badges = 5).best!!.seconds > plan(target(IvRange.PERFECT), ever).best!!.seconds)
        // Con la Franja Recia, la Vel 0 va fija en quien la lleva: no hay que mirarla.
        val fixed = plan(target(zero), ever + "power-anklet").best!!.breed!!
        assertTrue(fixed.recipeIntro.any { "Vel 0 solo se ve subiendo" in it })
        assertTrue(fixed.recipe.toString(), fixed.recipe.any { st -> st.items?.contains("Franja Recia") == true && st.checks.any { "pasa seguro" in it } })
        // La receta: de lo que hay a la buena, fase a fase, cada una con lo que sirve.
        assertTrue(fixed.recipe.last().final)
        assertTrue(fixed.recipe.all { it.eggs > 0 && it.wants.isNotEmpty() })
        assertTrue(fixed.recipe.dropLast(1).all { it.likely != null })
        // Sin caramelos bastantes, subirlas es en la guardería: más caro.
        assertTrue(plan(target(zero), ever, candies = 0).best!!.seconds > plan(target(zero), ever).best!!.seconds)
        // Lo que se guarda: la Escama Corazón y el tiempo de cada caramelo.
        val items = mapOf(GameContext.WHITE to setOf(BreedItems.EVERSTONE, BreedItems.HEART_SCALE))
        assertEquals(items, StateCodec.decodeBreedItems(StateCodec.encodeBreedItems(items)))
        assertEquals(5, StateCodec.decodeBreedTimes(StateCodec.encodeBreedTimes(BreedTimes(candySeconds = 5))).candySeconds)
    }

    @Test
    fun theTwoInYourDaycare() {
        // Suyo, 0.21.0: "tengo dos Ferroseed con DfE 31 en la guarde, el macho con Drenadoras, ninguno con la
        // naturaleza... ha salido una cría con At 31 además de la DfE y me dice que la tire si no tiene la Vel 0".
        // El plan contaba con otra pareja (un Ditto con Vel 0); con los de la guardería, esa cría vale.
        val zero = IvRange(0, 0)
        val f = OwnedMon(1, tw("Ferroseed"), "Ferroseed", 'F', Nature.HARDY, null, listOf(10, 10, 10, 10, 31, 10), emptySet(), false)
        val m = OwnedMon(2, tw("Ferroseed"), "Ferroseed", 'M', Nature.HARDY, null, listOf(10, 10, 10, 10, 31, 10), setOf(leechSeed), false)
        val t = BreedTarget(tw("Ferrothorn").id, natures = setOf(Nature.RELAXED), moves = listOf(leechSeed),
            ivs = ivs(1 to IvRange.PERFECT, 4 to IvRange.PERFECT, 5 to zero), daycare = listOf(1L, 2L))
        val p = BreedPlanner.plan(PlanInput(dex, GameContext.WHITE, whiteGame, tepig, ls, tepigMoves, t, listOf(f, m), setOf(BreedItems.EVERSTONE),
            Progress.FINISHED, BreedTimes(), 11, true, 40))
        val breed = p.best!!.steps.single { it.kind == StepKind.BREED }
        assertTrue(breed.lines.first(), breed.lines.first().startsWith("Tu Ferroseed ♀") && "tu Ferroseed ♂" in breed.lines.first())
        val v = p.judge!!.verdict(NewChild('F', Nature.HARDY, null, mapOf(1 to true, 4 to true)))
        assertEquals(VerdictKind.KEEP, v.kind)
        assertEquals(1L, v.replaces)
        assertTrue(v.title, v.title.endsWith("en lugar de la madre (tu Ferroseed)"))
        assertTrue(v.against!!.startsWith("Con los de la guardería"))
        val male = p.judge!!.verdict(NewChild('M', Nature.HARDY, null, mapOf(1 to true, 4 to true)))
        assertTrue(male.title, male.title.endsWith("en lugar del padre (tu Ferroseed)"))
        // Si otra pareja es más rápida, se dice aparte.
        assertTrue(p.notes.toString(), p.notes.any { "menos que con los de la guardería" in it })
        // Sin decir la guardería, la pareja del plan, y se dice contra cuál se juzga.
        val free = BreedPlanner.plan(PlanInput(dex, GameContext.WHITE, whiteGame, tepig, ls, tepigMoves, t.copy(daycare = emptyList()), listOf(f, m),
            setOf(BreedItems.EVERSTONE), Progress.FINISHED, BreedTimes(), 11, true, 40))
        assertTrue(free.judge!!.verdict(NewChild('F', Nature.HARDY, null, emptyMap())).against!!.startsWith("Con la pareja del plan"))
        // Se guarda con el plan.
        val back = StateCodec.decodePlans(StateCodec.encodePlans(listOf(BreedPlanSpec(7, t)))).single()
        assertEquals(listOf(1L, 2L), back.target.daycare)
    }

    @Test
    fun whatServesWithThePowerItem() {
        // Suyo, 0.21.1: "¿por qué no me contempla un padre Grosero con DfE 31 y At 31? ¿O uno con PS y Df?". Su
        // guardería: una Huraña con At y DfE 31 (con el Brazal Recio) y un Grosero con DfE 31 y Drenadoras. El At lo
        // tienen todas las crías: no cuenta como mejora, y un macho con PS (o con Df) ya sirve, sea cual sea su
        // naturaleza.
        val f = OwnedMon(1, tw("Ferroseed"), "Ferroseed", 'F', Nature.LONELY, null, null, emptySet(), false,
            listOf(12..30, 31..31, 0..17, 0..31, 31..31, 0..30))
        val m = OwnedMon(2, tw("Ferroseed"), "Ferroseed", 'M', Nature.SASSY, null, null, setOf(leechSeed), false,
            listOf(12..30, 0..30, 0..17, 0..31, 31..31, 0..30))
        val t = BreedTarget(tw("Ferrothorn").id, natures = setOf(Nature.RELAXED, Nature.SASSY), moves = listOf(leechSeed),
            ivs = ivs(0 to IvRange.PERFECT, 1 to IvRange.PERFECT, 2 to IvRange.PERFECT, 4 to IvRange.PERFECT, 5 to IvRange(0, 4)),
            daycare = listOf(1L, 2L))
        val p = BreedPlanner.plan(PlanInput(dex, GameContext.WHITE, whiteGame, tepig, ls, tepigMoves, t, listOf(f, m),
            setOf(BreedItems.EVERSTONE, "power-bracer"), Progress.FINISHED, BreedTimes(), 11, true, 40))
        val b = p.best!!.breed!!
        assertEquals("At 31", b.usefulSure!!.chip)
        assertTrue(b.usefulSure!!.text, "Brazal Recio de la madre (tu Ferroseed)" in b.usefulSure!!.text)
        val male = b.useful.single { it.kind == VerdictKind.KEEP && it.lead == "Macho" }
        // El At del recio sale como columna segura (0.21.5), no como algo que pedir.
        assertTrue(male.columns.single { it.name == "At" }.sure)
        fun rows(block: UsefulBlock) = block.rows.map { r -> r.map { male.columns[it].name } }.toSet()
        // Un macho Grosero o Plácido con PS o con Df; con otra naturaleza, dos de los tres (0.21.4: contando con lo que
        // de verdad se hará después, perder la naturaleza del padre pesa). Desde la 0.21.5, lo que es mejor en todo
        // también sale aunque ahorre poco (DfE y Vel con la naturaleza buena: el padre de ahora y además la Vel); lo
        // que cambia unas cosas por otras y ahorra poco no sale: se dice abajo, en las que se descartan.
        assertEquals(setOf(listOf("PS"), listOf("Df"), listOf("DfE", "Vel")), rows(male.blocks.single { it.natureGood }))
        // Con otra naturaleza, dos de PS, Df y DfE. (Hasta la 0.21.6 también PS o Df con la Vel: ≈ 8 min de ≈ 48,7 h,
        // menos del listón; entraban cuando lo de ahora aún era más alto y no salían.)
        assertEquals(setOf(listOf("PS", "Df"), listOf("PS", "DfE"), listOf("Df", "DfE")),
            rows(male.blocks.single { it.nature == "Otra naturaleza" }))
        assertEquals(male.chance, male.blocks.sumOf { it.chance }, 1e-9)
        assertTrue(b.useful.last().note.toString(), b.useful.last().note!!.startsWith("Incluye las que casi no cambian nada"))
        // Todas las que sirven salen: ninguna fila se corta, y cualquiera con más de una fila también vale.
        val j = p.judge!!
        for (g in listOf('F', 'M')) for (nature in listOf(Nature.SASSY, Nature.HARDY)) {
            val u = b.useful.single { it.kind == VerdictKind.KEEP && it.lead == (if (g == 'F') "Hembra" else "Macho") }
            val block = u.blocks.singleOrNull { it.nature == "Cualquier naturaleza" } ?: u.blocks.single { it.natureGood == (nature == Nature.SASSY) }
            val idx = u.columns.indices.filter { !u.columns[it].sure }
            val stats = idx.map { c -> listOf("PS", "At", "Df", "AtE", "DfE", "Vel").indexOf(u.columns[c].name) }
            for (mask in 0 until (1 shl idx.size)) {
                val has = idx.indices.filter { (mask shr it) and 1 == 1 }.map { idx[it] }
                val v = j.verdict(NewChild(g, nature, null, idx.indices.associate { stats[it] to ((mask shr it) and 1 == 1) }))
                val serves = block.rows.any { r -> has.containsAll(r) }
                assertEquals("$g $nature $has", serves, v.kind == VerdictKind.KEEP || v.kind == VerdictKind.FINAL)
            }
        }
        // El suyo: Grosero con At y DfE, sin PS, Df ni Vel. Lo mismo que el padre: se dice por qué.
        val his = j.verdict(NewChild('M', Nature.SASSY, null, mapOf(0 to false, 1 to true, 2 to false, 4 to true, 5 to false)))
        assertEquals(VerdictKind.DISCARD, his.kind)
        assertTrue(his.lines.toString(), his.lines.single().startsWith("Lo que tiene (Grosera y DfE 31) ya lo tiene el padre (tu Ferroseed)."))
        assertTrue(his.lines.toString(), "Su At 31 no cuenta" in his.lines.single())
        // Uno con PS y Df (sin mirar su At): se queda en lugar del padre.
        val psDf = j.verdict(NewChild('M', Nature.HARDY, null, mapOf(0 to true, 2 to true, 4 to false, 5 to false)))
        assertEquals(VerdictKind.KEEP, psDf.kind)
        // Sin marcar el At, se da por hecho: lo asegura el recio.
        val at = psDf.reads.getValue(1)
        assertEquals(true, at.good)
        assertTrue(at.deduced)
        assertTrue(at.possible!!.startsWith("Seguro con el Brazal Recio"))
        // En la receta, cada fase dice lo suyo.
        assertTrue(b.recipe.first().sure != null)

        // Su segundo caso (0.21.1: "¿no sería lo mismo que lo que tengo ahora, pero intercambiando ataque por defensa?"):
        // un padre Grosero nuevo con At y Df 31, la Banda Recia en la madre. Una hembra con Df y DfE (sin At) solo
        // reparte de otra forma lo mismo: se descarta, y se dice por qué.
        val m2 = m.copy(ivRanges = listOf(12..30, 31..31, 31..31, 0..31, 0..27, 0..30))
        val p2 = BreedPlanner.plan(PlanInput(dex, GameContext.WHITE, whiteGame, tepig, ls, tepigMoves, t, listOf(f, m2),
            setOf(BreedItems.EVERSTONE, "power-bracer", "power-band"), Progress.FINISHED, BreedTimes(), 11, true, 40))
        assertEquals("DfE 31", p2.best!!.breed!!.usefulSure!!.chip)
        for (nature in listOf(Nature.HARDY, Nature.SASSY)) {
            val swap = p2.judge!!.verdict(NewChild('F', nature, null, mapOf(0 to false, 1 to false, 2 to true, 4 to true, 5 to false)))
            assertEquals(VerdictKind.DISCARD, swap.kind)
            assertTrue(swap.lines.toString(), swap.lines.single().startsWith("En la madre (tu Ferroseed) cambiarías At 31 por Df 31"))
            assertTrue(swap.lines.toString(), "solo repartido de otra forma" in swap.lines.single())
        }
        val her = p2.best!!.breed!!.useful.single { it.kind == VerdictKind.KEEP && it.lead == "Hembra" }
        assertTrue(her.blocks.none { bl -> bl.rows.any { r -> r.map { her.columns[it].name } == listOf("Df") } })
    }

    @Test
    fun whatIsSavedOfAChild() {
        // Suyo, 0.21.3: "las crías que pongo en «Cría nueva», cuando se añaden a mis Pokémon, no se les pasa bien toda
        // la info, los IV, márgenes". Se guarda lo que se sabe de los seis: lo marcado, el del recio, y lo que dicen
        // sus stats, la característica y el juez (también de los stats que no pides).
        val f = OwnedMon(1, tw("Ferroseed"), "Ferroseed", 'F', Nature.LONELY, null, null, emptySet(), false,
            listOf(12..30, 31..31, 0..17, 0..31, 31..31, 0..30))
        val m = OwnedMon(2, tw("Ferroseed"), "Ferroseed", 'M', Nature.SASSY, null, null, setOf(leechSeed), false,
            listOf(12..30, 0..30, 0..17, 0..31, 31..31, 0..30))
        val t = BreedTarget(tw("Ferrothorn").id, natures = setOf(Nature.RELAXED, Nature.SASSY), moves = listOf(leechSeed),
            ivs = ivs(0 to IvRange.PERFECT, 1 to IvRange.PERFECT, 2 to IvRange.PERFECT, 4 to IvRange.PERFECT, 5 to IvRange(0, 4)),
            daycare = listOf(1L, 2L))
        val j = BreedPlanner.plan(PlanInput(dex, GameContext.WHITE, whiteGame, tepig, ls, tepigMoves, t, listOf(f, m),
            setOf(BreedItems.EVERSTONE, "power-bracer"), Progress.FINISHED, BreedTimes(), 11, true, 40)).judge!!
        // Lo marcado a mano y el At del Brazal Recio (sin marcarlo).
        val marked = j.verdict(NewChild('F', Nature.HARDY, null, mapOf(0 to false, 2 to true, 4 to true, 5 to false)))
        assertEquals(mapOf(0 to 0..30, 1 to 31..31, 2 to 31..31, 4 to 31..31, 5 to 5..31), marked.ivRanges)
        // Lo que dice el juez: los tres 31 y los demás por debajo, también la AtE (que no se pide).
        val judged = j.verdict(NewChild('F', Nature.HARDY, null, mapOf(5 to false),
            ChildSeen(judge = JudgeSaid(setOf(1, 2, 4), 3, null))))
        assertEquals(mapOf(0 to 0..30, 1 to 31..31, 2 to 31..31, 3 to 0..30, 4 to 31..31, 5 to 5..30), judged.ivRanges)
        // Lo que se guarda: los exactos como sus IV; los demás, entre qué valores; si se saben los seis, de verdad.
        val (ivs, low, high) = Build.childIvs(judged.ivRanges)
        assertEquals(listOf(31, 31, 31, 31, 31, 31), ivs)
        assertEquals(listOf(0, 31, 31, 0, 31, 5), low)
        assertEquals(listOf(30, 31, 31, 30, 31, 30), high)
        val all = Build.childIvs((0 until 6).associateWith { s -> (s * 5)..(s * 5) })
        assertEquals(listOf(0, 5, 10, 15, 20, 25), all.first)
        assertNull(all.second)
        // Y cómo se ve.
        val b = Build(id = 1, mon = 597, mine = true, ivs = ivs, ivLow = low, ivHigh = high)
        assertEquals(listOf("≤ 30", "31", "31", "≤ 30", "31", "5-30"), b.ivKnowledge!!.map { Build.ivText(it) })
        assertEquals("?", Build.ivText(0..31))
        assertEquals("≥ 25", Build.ivText(25..31))
        assertNull(Build(id = 2, mon = 597).ivKnowledge)
    }

    @Test
    fun yourFemaleThatKnowsTheEggMove() {
        // Suyo, 0.19.3: "le tengo puesto que tengo un Ferroseed con Drenadoras, y me sigue diciendo que capture un
        // Sunkern con Drenadoras". Si es hembra, no la pasa (Gen 5: solo el padre): el paso del padre lo dice arriba.
        val target = BreedTarget(tw("Ferrothorn").id, ivs = ivs(2 to IvRange.PERFECT), moves = listOf(leechSeed))
        val her = OwnedMon(7, tw("Ferroseed"), "Ferroseed", 'F', null, null, null, setOf(leechSeed), false)
        val father = tepigPlan(target, listOf(her)).best!!.steps.single { it.kind == StepKind.FATHER }
        assertTrue(father.alert.toString(), father.alert!!.contains("solo los pasa el padre") && father.alert!!.startsWith("Tu Ferroseed ♀"))
        assertNull(father.ask)
        // Sin el sexo apuntado: la pregunta, en el mismo paso; contestada "macho", el paso sobra.
        val unknown = tepigPlan(target, listOf(her.copy(gender = null))).best!!.steps.single { it.kind == StepKind.FATHER }
        assertEquals(7L, unknown.ask!!.buildId)
        assertTrue(unknown.alert!!.startsWith("¿Tu Ferroseed es macho?"))
        val male = tepigPlan(target, listOf(her.copy(gender = 'M'))).best!!
        assertTrue(male.steps.none { it.kind == StepKind.FATHER })
        assertTrue(male.steps.any { it.kind == StepKind.HAVE && "Ferroseed" in it.title })
    }

    // ---- 0.21.4: el Sunkern de Vel 0 y pedir menos nunca tarda más.

    private val hisMother by lazy {
        OwnedMon(1, tw("Ferroseed"), "Ferroseed", 'F', Nature.SASSY, null, null, setOf(leechSeed), false,
            listOf(12..30, 31..31, 31..31, 0..31, 31..31, 31..31))
    }
    private val hisMale by lazy {
        OwnedMon(2, tw("Ferroseed"), "Ferroseed", 'M', Nature.SASSY, null, null, setOf(leechSeed), false,
            listOf(12..30, 31..31, 0..31, 0..31, 31..31, 0..30))
    }
    private val hisSunkern by lazy {
        OwnedMon(3, tw("Sunkern"), "Sunkern", 'M', Nature.HARDY, null, null, setOf(leechSeed), false,
            listOf(0..31, 0..31, 0..31, 0..31, 0..31, 0..0))
    }
    private fun hisTarget(dfe: IvRange) = BreedTarget(tw("Ferrothorn").id, natures = setOf(Nature.RELAXED, Nature.SASSY), moves = listOf(leechSeed),
        ivs = ivs(0 to IvRange.PERFECT, 1 to IvRange.PERFECT, 2 to IvRange.PERFECT, 4 to dfe, 5 to IvRange(0, 0)))
    private fun hisPlan(dfe: IvRange, owned: List<OwnedMon>, times: BreedTimes = BreedTimes(), candies: Int = 40) = BreedPlanner.plan(PlanInput(dex,
        GameContext.WHITE, whiteGame, tepig, ls, tepigMoves, hisTarget(dfe), owned, setOf(BreedItems.EVERSTONE, "power-bracer", "power-band", "power-anklet"),
        Progress.FINISHED, times, 11, true, candies))

    @Test
    fun theSunkernIsABridge() {
        // Suyo, 0.21.4: "me sale que para mejorar el macho (el Sunkern) me pide unas barbaridades... con que tan solo
        // salga con un IV a 31 heredado de la madre más el de velocidad por el objeto recio, y sea macho grosero, ya
        // sería suficiente". Lo era: la política se calcula ya con el listón de lo que compensa, y con un Ferroseed de
        // padre los huevos salen al 50 % (con el Sunkern, al 20 %).
        val p = hisPlan(IvRange.PERFECT, listOf(hisMother, hisMale, hisSunkern))
        assertTrue(p.best!!.label, "tu Sunkern" in p.best!!.label)
        val b = p.best!!.breed!!
        assertEquals("Vel 0", b.usefulSure!!.chip)
        val male = b.useful.single { it.kind == VerdictKind.KEEP && it.lead == "Macho" }
        fun rows(block: UsefulBlock) = block.rows.map { r -> r.map { male.columns[it].name } }.toSet()
        val good = rows(male.blocks.single { it.natureGood })
        assertTrue(good.toString(), listOf("PS") in good && listOf("Df") in good && good.all { it.size <= 2 })
        assertTrue(male.note.toString(), male.note!!.startsWith("Con dos Ferroseed los huevos salen al 50\u00A0% (ahora, al 20\u00A0%)"))
        // Un macho Grosero con Df 31 (y la Vel 0 del recio): en lugar del Sunkern, y se dice lo de los huevos.
        val df = p.judge!!.verdict(NewChild('M', Nature.SASSY, null, mapOf(0 to false, 1 to false, 2 to true, 4 to false)))
        assertEquals(VerdictKind.KEEP, df.kind)
        assertTrue(df.title, df.title.endsWith("en lugar del padre (tu Sunkern)"))
        assertTrue(df.lines.toString(), df.lines.any { "salen al 50\u00A0%" in it })
        // Uno con solo At (0.21.5, como él decía: "con que tan solo salga con un IV a 31 heredado de la madre"): es
        // mejor en todo que el Sunkern (lo de los dos, más la naturaleza y los huevos al 50 %), así que también.
        val at = p.judge!!.verdict(NewChild('M', Nature.SASSY, null, mapOf(0 to false, 1 to true, 2 to false, 4 to false)))
        assertEquals(VerdictKind.KEEP, at.kind)
        assertTrue(at.lines.toString(), at.lines.any { "salen al 50\u00A0%" in it })
    }

    @Test
    fun askingLessIsNeverSlower() {
        // Suyo, 0.21.4: "si le bajo los requisitos de 31 de defensa especial a 30-31, me dice que tardo como 3 veces
        // más... como muchísimo puedo quedarme igual".
        for (owned in listOf(listOf(hisMother, hisSunkern), listOf(hisMother, hisMale))) {
            val strict = hisPlan(IvRange.PERFECT, owned)
            val loose = hisPlan(IvRange(30, 31), owned)
            assertTrue("${loose.best!!.seconds} > ${strict.best!!.seconds}", loose.best!!.seconds <= strict.best!!.seconds + 1.0)
        }
        // Suyo, 0.21.4: "puedo ver los stats de un Pokémon a nivel 50 usando el metro batalla de truco". Allí el 30 de
        // la DfE se ve de una vez (con 116 o más, a nivel 50, Grosera), y por eso pedir "≥ 30" acaba mucho antes.
        val loose = hisPlan(IvRange(30, 31), listOf(hisMother, hisSunkern))
        assertTrue(loose.best!!.seconds < hisPlan(IvRange.PERFECT, listOf(hisMother, hisSunkern)).best!!.seconds * 0.8)
        assertTrue(loose.best!!.breed!!.recipe.any { st -> st.checks.any { "DfE: llevándola al Metro Batalla, donde está a nivel 50" in it } })
        val v = loose.judge!!.verdict(NewChild('F', Nature.SASSY, null, emptyMap()))
        // El juez, los 31; el Metro Batalla, la DfE: cada uno lo suyo, seguidos.
        val judgeAt = v.checks.indexOfFirst { it.startsWith("Llévala al juez") }
        assertTrue(v.checks.toString(), judgeAt >= 0 &&
            v.checks[judgeAt + 1] == "Su DfE, en el Metro Batalla (Ciudad Mayólica), donde está a nivel 50: con 116 o más, vale; si no, no.")
        // Sin nada del juez (de una que solo tiene "≥ 30" por mirar), es otra forma: "O llévala...".
        val dfeOnly = loose.judge!!.verdict(NewChild('F', Nature.SASSY, null, mapOf(0 to true, 1 to true, 2 to true)))
        assertTrue(dfeOnly.checks.toString(), dfeOnly.checks.any { it.startsWith("Llévala al Metro Batalla (Ciudad Mayólica), donde está a nivel 50") && "con DfE 116 o más, vale" in it })
        // A nivel 50 un 31 y un 30 dan lo mismo: con DfE 31, el Metro Batalla no sirve para mirarla.
        val v31 = hisPlan(IvRange.PERFECT, listOf(hisMother, hisSunkern)).judge!!.verdict(NewChild('F', Nature.SASSY, null, emptyMap()))
        assertTrue(v31.checks.none { "Metro Batalla" in it })
        // Si mirar el 30 costara muchísimo (sin caramelos y el Metro Batalla carísimo): va solo a por el 31, y lo dice.
        val costly = BreedTimes(subwaySeconds = 100_000)
        for (owned in listOf(listOf(hisMother, hisSunkern), listOf(hisMother, hisMale))) {
            val strict = hisPlan(IvRange.PERFECT, owned, costly, 0)
            val narrowed = hisPlan(IvRange(30, 31), owned, costly, 0)
            assertTrue("${narrowed.best!!.seconds} > ${strict.best!!.seconds}", narrowed.best!!.seconds <= strict.best!!.seconds + 1.0)
            val note = narrowed.best!!.steps.single { it.kind == StepKind.BREED }.alert!!
            assertTrue(note, note.startsWith("El plan va solo a por DfE 31 (pides DfE ≥ 30)") && "contando el 30, ≈ " in note)
            assertTrue(note, "el juez no nombra su DfE, súbela a nivel 50 antes de soltarla: con 30 también te vale." in note)
            assertEquals(IvRange(30, 31), narrowed.target.ivs[4])
        }
        // Sin el juez (antes de los créditos), no hay nada que ganar así: el plan pide lo que pides.
        val early = BreedPlanner.plan(PlanInput(dex, GameContext.WHITE, whiteGame, tepig, ls, tepigMoves, hisTarget(IvRange(30, 31)),
            listOf(hisMother, hisSunkern), setOf(BreedItems.EVERSTONE, "power-anklet"), 8, BreedTimes(), 11, true, 40))
        assertTrue(early.best!!.steps.none { it.alert?.startsWith("El plan va solo a por") == true })
        // El tiempo del Metro Batalla se guarda.
        assertEquals(77, StateCodec.decodeBreedTimes(StateCodec.encodeBreedTimes(BreedTimes(subwaySeconds = 77))).subwaySeconds)
    }

    // ---- 0.21.5: lo que de verdad ahorra cada cría (su guardería: "speed 2" y su Ferroseed).

    @Test
    fun whatReallyServesInHisDaycare() {
        // Suyo, 0.21.5: "¿cómo es que me dice que una hembra con ataque, defensa y velocidad correctas sería una mejora
        // a la hembra que tengo?... para el padre, ¿tan solo con ataque y PS bastaría?... y no me dice que uno de
        // ataque, def y special def (igual que el actual) pero con Grosero me lo cuente como mejor". Su madre: Grosera
        // con Df 31, DfE 30 y Vel 2 (la Piedra Eterna); su padre: Alocado con At, Df y DfE 31 (el Brazal Recio).
        val f = OwnedMon(1, tw("Ferroseed"), "speed 2", 'F', Nature.SASSY, null, null, setOf(leechSeed), false,
            listOf(19..19, 22..22, 31..31, 0..31, 30..30, 2..2))
        val m = OwnedMon(2, tw("Ferroseed"), "Ferroseed", 'M', Nature.RASH, null, null, setOf(leechSeed), false,
            listOf(9..9, 31..31, 31..31, 0..31, 31..31, 27..27))
        val t = BreedTarget(tw("Ferrothorn").id, natures = setOf(Nature.RELAXED, Nature.SASSY), moves = listOf(leechSeed),
            ivs = ivs(0 to IvRange.PERFECT, 1 to IvRange.PERFECT, 2 to IvRange.PERFECT, 4 to IvRange(30, 31), 5 to IvRange(0, 2)),
            daycare = listOf(1L, 2L))
        val p = BreedPlanner.plan(PlanInput(dex, GameContext.WHITE, whiteGame, tepig, ls, tepigMoves, t, listOf(f, m),
            setOf(BreedItems.EVERSTONE) + BreedItems.POWER, Progress.FINISHED, BreedTimes(), 11, true, 40))
        val j = p.judge!!
        // La hembra con At, Df y Vel: lo mismo que ya tienen entre los dos, repartido de otra forma; casi no ahorra.
        val reshuffle = j.verdict(NewChild('F', Nature.SASSY, null, mapOf(0 to false, 2 to true, 4 to false, 5 to true)))
        assertEquals(VerdictKind.DISCARD, reshuffle.kind)
        assertTrue(reshuffle.lines.toString(), "solo repartido de otra forma" in reshuffle.lines.single())
        // Con la DfE también, sí (de verdad ahorra).
        assertEquals(VerdictKind.KEEP, j.verdict(NewChild('F', Nature.SASSY, null, mapOf(0 to false, 2 to true, 4 to true, 5 to true))).kind)
        // Un macho con PS y At (el At, del recio): trae el PS que no tiene ninguno; lo demás lo sigue teniendo la madre.
        val ps = j.verdict(NewChild('M', Nature.RASH, null, mapOf(0 to true, 2 to false, 4 to false, 5 to false)))
        assertEquals(VerdictKind.KEEP, ps.kind)
        // Uno igual que su padre pero Grosero: mejor en todo, así que sí, aunque ahorre poco.
        val grosero = j.verdict(NewChild('M', Nature.SASSY, null, mapOf(0 to false, 2 to true, 4 to true, 5 to false)))
        assertEquals(VerdictKind.KEEP, grosero.kind)
        // La tabla: el At del recio sale como columna (seguro) y cada fila dice por qué.
        val b = p.best!!.breed!!
        val male = b.useful.single { it.kind == VerdictKind.KEEP && it.lead == "Macho" }
        assertTrue(male.columns.single { it.name == "At" }.sure)
        for (block in male.blocks) assertEquals(block.rows.size, block.whys.size)
        val good = male.blocks.single { it.natureGood }
        val psRow = good.rows.indexOfFirst { r -> r.map { male.columns[it].name } == listOf("PS") }
        assertTrue(good.rows.toString(), psRow >= 0)
        assertTrue(good.whys[psRow]!!, good.whys[psRow]!!.startsWith("Trae PS 31, que no tiene ninguno"))
        // La receta llega a la buena sin dar vueltas (antes, con la política a medias, repetía la misma fase).
        assertTrue(b.recipe.size in 2..9)
        assertTrue(b.recipe.last().final)
    }

    // ---- 0.21.6: lo que tarda el cálculo.

    @Test
    fun aPlanNoLongerNeededStops() {
        // Suyo, 0.21.6: "lleva 10 minutos calculando". Al cambiar algo mientras calcula, el cálculo viejo se para en
        // cuanto se pregunta (antes acababa, y luego empezaba el nuevo).
        val f = OwnedMon(1, tw("Ferroseed"), "speed 2", 'F', Nature.SASSY, null, null, setOf(leechSeed), false,
            listOf(19..19, 22..22, 31..31, 0..31, 30..30, 2..2))
        val m = OwnedMon(2, tw("Ferroseed"), "Ferroseed", 'M', Nature.RASH, null, null, setOf(leechSeed), false,
            listOf(9..9, 31..31, 31..31, 0..31, 31..31, 27..27))
        val t = BreedTarget(tw("Ferrothorn").id, natures = setOf(Nature.RELAXED, Nature.SASSY), moves = listOf(leechSeed),
            ivs = listOf(IvRange.PERFECT, IvRange(29, 31), IvRange(29, 31), IvRange.ANY, IvRange(29, 31), IvRange(0, 2)),
            daycare = listOf(1L, 2L))
        val input = PlanInput(dex, GameContext.WHITE, whiteGame, tepig, ls, tepigMoves, t, listOf(f, m),
            setOf(BreedItems.EVERSTONE) + BreedItems.POWER, Progress.FINISHED, BreedTimes(), 11, false, 40)
        var asked = 0
        val t0 = System.nanoTime()
        try {
            BreedPlanner.plan(input.copyWith { ++asked > 20 })
            fail("Tenía que pararse")
        } catch (_: java.util.concurrent.CancellationException) {
        }
        assertTrue("Se ha parado en ${(System.nanoTime() - t0) / 1_000_000} ms", System.nanoTime() - t0 < 3_000_000_000L)
    }
}

