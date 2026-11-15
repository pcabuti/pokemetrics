package com.pokemetrics.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    }
}
