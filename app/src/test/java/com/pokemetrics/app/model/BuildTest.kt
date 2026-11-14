package com.pokemetrics.app.model

import com.pokemetrics.app.model.TestDex.named
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** El build (0.13.0): stats, Poder Oculto, la potencia final de sus ataques y cómo se guarda. */
class BuildTest {
    private val dex = TestDex.dex
    private val white = TestDex.white(starter = "tepig")

    private fun move(key: String, gen: Int = 5) = dex.movesIn(gen).first { it.key == key }
    private fun ability(mon: Mon, name: String) = mon.abilities.first { it.name == name }.id

    private fun view(
        name: String,
        moves: List<String>,
        item: String? = null,
        ability: String? = null,
        mons: List<Mon> = white,
        statFactor: Boolean = false,
        situational: Boolean = false,
        ivs: List<Int> = List(6) { 31 },
        form: String? = null,
    ): BuildView {
        val mon = mons.named(name, form)
        val b = Build(
            id = 1,
            mon = mon.id,
            moves = moves.map { k -> dex.moves.first { it.k == k }.id } + List(4 - moves.size) { null },
            item = item,
            ability = ability?.let { ability(mon, it) },
            ivs = ivs,
            situational = situational,
        )
        return BuildCalc.of(b, mon, dex, statFactor)
    }

    @Test
    fun statsAsInTheGames() {
        // Garchomp con naturaleza Firme y 252 EV en Ataque: 394 a nivel 100, 200 a nivel 50.
        assertEquals(394, StatCalc.stat(1, 130, 31, 252, 100, Nature.ADAMANT))
        assertEquals(200, StatCalc.stat(1, 130, 31, 252, 50, Nature.ADAMANT))
        assertEquals(357, StatCalc.stat(0, 108, 31, 0, 100, null))
        // Lo que baja, ×0,9 hacia abajo.
        assertEquals(StatCalc.stat(3, 80, 31, 0, 50, null) * 9 / 10, StatCalc.stat(3, 80, 31, 0, 50, Nature.ADAMANT))
        // Shedinja, siempre 1 PS.
        val shedinja = white.named("Shedinja")
        assertEquals(1, StatCalc.all(shedinja, Build(1, shedinja.id))[0])
        // Gen 1, DV 15 sin experiencia: Mewtwo a nivel 100.
        assertEquals(255, StatCalc.statOld(1, 110, 15, 100))
        assertEquals(352, StatCalc.statOld(0, 106, 15, 100))
    }

    @Test
    fun naturesGrid() {
        assertEquals(25, Nature.entries.size)
        assertEquals(5, Nature.entries.count { it.neutral })
        // Cada pareja (sube, baja) una sola vez.
        assertEquals(20, Nature.entries.filter { !it.neutral }.map { it.up to it.down }.toSet().size)
        assertEquals(110, Nature.MODEST.percent(3))
        assertEquals(90, Nature.MODEST.percent(1))
        assertEquals(100, Nature.SERIOUS.percent(5))
        // La rejilla de los juegos: fila = la que sube, columna = la que baja.
        Nature.entries.forEachIndexed { i, n ->
            assertEquals(Nature.GRID_STATS[i / 5], n.up)
            assertEquals(Nature.GRID_STATS[i % 5], n.down)
        }
    }

    @Test
    fun hiddenPower() {
        assertEquals("dark" to 70, HiddenPower.of(List(6) { 31 }))
        // Las de siempre (PS, Ataque, Defensa, At. Esp., Def. Esp., Velocidad).
        assertEquals("fire" to 70, HiddenPower.of(listOf(31, 30, 31, 30, 31, 30)))
        assertEquals("ice" to 70, HiddenPower.of(listOf(31, 30, 30, 31, 31, 31)))
        assertEquals("grass" to 70, HiddenPower.of(listOf(31, 30, 31, 30, 31, 31)))
        assertEquals("fighting" to 30, HiddenPower.of(List(6) { 0 }))
        assertEquals("dark" to 70, HiddenPower.ofDv(15, 15, 15, 15))
        // En el build, con sus IV.
        val v = view("Garchomp", listOf("hidden-power"), ivs = listOf(31, 30, 31, 30, 31, 30))
        assertEquals("fire", v.attacks[0]!!.type.key)
        assertEquals(70, v.attacks[0]!!.basePower)
    }

    @Test
    fun stabItemAndEffectiveness() {
        val v = view("Garchomp", listOf("earthquake", "dragon-claw", "fire-blast", "swords-dance"), item = "choice-band")
        val eq = v.attacks[0]!!
        assertEquals(listOf("STAB", "Cinta Elección"), eq.factors.map { it.label })
        assertEquals(225.0, eq.power!!, 0.001)
        assertEquals(450.0, eq.against(200)!!, 0.001)
        assertEquals(112.5, eq.against(50)!!, 0.001)
        assertEquals(0.0, eq.against(0)!!, 0.001)
        // Llamarada es especial: la Cinta Elección no la toca; sin STAB.
        assertEquals(120.0, v.attacks[2]!!.power!!, 0.001)
        assertEquals(AttackKind.STATUS, v.attacks[3]!!.kind)
        assertFalse(v.attacks[3]!!.counts)
    }

    @Test
    fun abilities() {
        // Scizor con Experto: Puño Bala (40) ×1,5 ×1,5.
        assertEquals(90.0, view("Scizor", listOf("bullet-punch"), ability = "Experto").attacks[0]!!.power!!, 0.001)
        assertEquals(60.0, view("Scizor", listOf("bullet-punch"), ability = "Enjambre").attacks[0]!!.power!!, 0.001)
        // Cloyster con Encadenado: Carámbano (25), siempre 5 golpes, con STAB.
        val icicle = view("Cloyster", listOf("icicle-spear"), ability = "Encadenado").attacks[0]!!
        assertEquals(5.0, icicle.hits, 0.0)
        assertEquals(187.5, icicle.power!!, 0.001)
        // Sin Encadenado, 3,1 de media en la Gen 5.
        assertEquals(3.1, view("Cloyster", listOf("icicle-spear"), ability = "Caparazón").attacks[0]!!.hits, 0.0)
        // Normalidad: todo es Normal (y con STAB, Delcatty es Normal); a los Fantasma no les afecta.
        val norm = view("Delcatty", listOf("thunderbolt"), ability = "Normalidad").attacks[0]!!
        assertEquals("normal", norm.type.key)
        assertTrue(norm.factors.any { it.label == "STAB" })
        assertEquals(0, norm.effectiveness(dex, 5, listOf(dex.type("ghost"))))
        // Intrépido: Normal y Lucha dan a los Fantasma.
        val scrappy = view("Kangaskhan", listOf("return"), ability = "Intrépido").attacks[0]!!
        assertEquals(100, scrappy.effectiveness(dex, 5, listOf(dex.type("ghost"))))
        assertEquals(102, scrappy.basePower) // Retribución, con la amistad al máximo
        // Cromolente: contra lo que lo resiste, el doble.
        val tinted = view("Yanmega", listOf("bug-buzz"), ability = "Cromolente").attacks[0]!!
        assertEquals(135.0, tinted.against(50)!!, 0.001)
        assertEquals(270.0, tinted.against(200)!!, 0.001)
        // Potencia Bruta: solo los que tienen efecto secundario.
        val sf = view("Landorus", listOf("earth-power", "earthquake"), ability = "Potencia Bruta")
        assertTrue(sf.attacks[0]!!.factors.any { it.times == 1.3 })
        assertFalse(sf.attacks[1]!!.factors.any { it.times == 1.3 })
        // Mar Llamas, solo si se cuenta.
        assertNull(view("Emboar", listOf("flare-blitz"), ability = "Mar Llamas").attacks[0]!!.factors.firstOrNull { it.times == 1.5 && it.label != "STAB" })
        assertEquals(
            120 * 1.5 * 1.5,
            view("Emboar", listOf("flare-blitz"), ability = "Mar Llamas", situational = true).attacks[0]!!.power!!,
            0.001,
        )
    }

    @Test
    fun items() {
        // Bola Luminosa: solo Pikachu (en la Gen 5, Ataque y At. Esp. ×2).
        val pika = view("Pikachu", listOf("thunderbolt", "volt-tackle"), item = "light-ball")
        assertEquals(95 * 1.5 * 2, pika.attacks[0]!!.power!!, 0.001)
        val raichu = view("Raichu", listOf("thunderbolt"), item = "light-ball")
        assertEquals(listOf("Pikachu"), raichu.itemOnlyFor)
        assertEquals(95 * 1.5, raichu.attacks[0]!!.power!!, 0.001)
        // Cinta Experto: solo contra superefectivo.
        val belt = view("Garchomp", listOf("earthquake"), item = "expert-belt").attacks[0]!!
        assertEquals(150.0, belt.against(100)!!, 0.001)
        assertEquals(360.0, belt.against(200)!!, 0.001)
        // Gema (se gasta) y Acróbata: tras gastar la Gema Voladora, también el doble.
        val acro = view("Unfezant", listOf("acrobatics"), item = "flying-gem").attacks[0]!!
        assertEquals(55 * 1.5 * 1.5 * 2, acro.power!!, 0.001)
        val acroItem = view("Unfezant", listOf("acrobatics"), item = "leftovers").attacks[0]!!
        assertEquals(55 * 1.5, acroItem.power!!, 0.001)
        // Lanzamiento sin objeto: falla; con la Bola Férrea, 130.
        assertEquals(AttackKind.FAILS, view("Garchomp", listOf("fling")).attacks[0]!!.kind)
        assertEquals(130, view("Garchomp", listOf("fling"), item = "iron-ball").attacks[0]!!.basePower)
        // En la Gen 3 no hay Vidasfera: se avisa y no cuenta.
        val g3 = view("Salamence", listOf("dragon-claw"), item = "life-orb", mons = TestDex.gen(3))
        assertTrue(g3.itemMissing)
        assertEquals(80 * 1.5, g3.attacks[0]!!.power!!, 0.001)
        // En la Gen 3, el Carbón es ×1,1; en la 4, ×1,2.
        assertEquals(1.1, view("Blaziken", listOf("flamethrower"), item = "charcoal", mons = TestDex.gen(3)).attacks[0]!!.factors.last().times, 0.0)
        assertEquals(1.2, view("Blaziken", listOf("flamethrower"), item = "charcoal", mons = TestDex.gen(4)).attacks[0]!!.factors.last().times, 0.0)
        // Hasta la Gen 3, la categoría la da el tipo: Cinta Elección no toca Puño Fuego (Fuego = especial).
        assertEquals(75 * 1.5, view("Blaziken", listOf("fire-punch"), item = "choice-band", mons = TestDex.gen(3)).attacks[0]!!.power!!, 0.001)
    }

    @Test
    fun statFactor() {
        // Garchomp a nivel 50, IV 31, sin EV: Ataque 150, At. Esp. 100: Cometa Draco, ×2/3.
        val v = view("Garchomp", listOf("draco-meteor", "earthquake"), statFactor = true)
        assertEquals(150, v.stats[1])
        assertEquals(100, v.stats[3])
        assertEquals(140 * 1.5 * 100 / 150.0, v.attacks[0]!!.power!!, 0.001) // Cometa Draco: 140 hasta la Gen 5
        assertEquals(150.0, v.attacks[1]!!.power!!, 0.001)
    }

    @Test
    fun coverageAndWalls() {
        val v = view("Garchomp", listOf("earthquake", "dragon-claw"))
        val flying = listOf(dex.type("flying"))
        assertEquals(100, v.bestTimes(dex, flying))
        assertEquals("dragon-claw", v.best(dex, flying)!!.first.move.key)
        // A Skarmory (Acero/Volador) no le llega ni normal: le para.
        val species = white.filter { !it.isForm }
        assertTrue(v.walls(dex, species).any { it.first.name == "Skarmory" })
        assertFalse(v.walls(dex, species).any { it.first.name == "Gyarados" })
        // Sísmico no cuenta (daño fijo) y dice cuánto quita a su nivel.
        val st = view("Garchomp", listOf("seismic-toss")).attacks[0]!!
        assertEquals(AttackKind.FIXED, st.kind)
        assertFalse(st.counts)
        assertTrue(st.notes.any { "50" in it })
    }

    @Test
    fun missingInContext() {
        // Garchomp no existe en la Gen 3: el build no se resuelve ahí (lo dice la pantalla).
        assertTrue(TestDex.gen(3).none { it.name == "Garchomp" })
        // Un movimiento de la Gen 5 en un build visto en la Gen 4.
        val g4 = TestDex.gen(4)
        val mon = g4.named("Garchomp")
        val b = Build(1, mon.id, moves = listOf(dex.moves.first { it.k == "dragon-tail" }.id, null, null, null))
        val v = BuildCalc.of(b, mon, dex, false)
        assertTrue(v.missingMoves[0])
        assertNull(v.attacks[0])
    }

    @Test
    fun codecRoundTripAndGarbage() {
        val b = Build(
            id = 1731500000000,
            mon = 445,
            moves = listOf(89, null, 337, null),
            item = "choice-band",
            ability = 8,
            level = 100,
            nature = Nature.JOLLY,
            ivs = listOf(31, 31, 31, 0, 31, 31),
            evs = listOf(4, 252, 0, 0, 0, 252),
            situational = true,
        )
        val other = Build(id = 2, mon = 25)
        assertEquals(listOf(b, other), StateCodec.decodeBuilds(StateCodec.encodeBuilds(listOf(b, other))))
        assertEquals(emptyList<Build>(), StateCodec.decodeBuilds("no es json"))
        assertEquals(emptyList<Build>(), StateCodec.decodeBuilds(null))
        // Uno roto no se lleva a los demás; los valores imposibles vuelven a lo de siempre.
        val mixed = StateCodec.decodeBuilds("""[{"mon":3},{"id":5,"mon":6,"ivs":[99],"level":0,"moves":[1]}]""")
        assertEquals(1, mixed.size)
        assertEquals(List(6) { 31 }, mixed[0].ivs)
        assertEquals(Build.DEFAULT_LEVEL, mixed[0].level)
        assertEquals(listOf(1, null, null, null), mixed[0].moves)
    }

    @Test
    fun itemsData() {
        val g5 = dex.itemsIn(5)
        assertTrue(g5.size > 150)
        assertTrue(dex.itemsIn(1).isEmpty())
        // Las del Lazo Rosa y la Cintalunares, solo en la Gen 2; las gemas, solo en la 5 (una por tipo).
        assertEquals(listOf(2), dex.item("pinkbow")!!.gens)
        assertEquals(17, g5.count { i -> i.power.any { it.kind == "gem" } })
        assertTrue(dex.itemsIn(4).none { i -> i.power.any { it.kind == "gem" } })
        // Sin Poké Balls ni fósiles.
        assertNull(dex.item("poke-ball"))
        assertNull(dex.item("helix-fossil"))
        // Las tablas dan su tipo a Sentencia.
        assertEquals("fire", dex.item("flame-plate")!!.plate)
    }
}
