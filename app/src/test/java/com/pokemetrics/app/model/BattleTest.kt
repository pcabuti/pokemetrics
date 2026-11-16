package com.pokemetrics.app.model

import com.pokemetrics.app.model.TestDex.named
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Lo del combate en el build (0.18.3, suyo: "debo poder settear cosas que
 * cambien algo de los ataques que tengo, por ejemplo... el switch de lloviendo
 * o no"): el clima, Gravedad, Profecía, Carga, las pantallas y las subidas,
 * comprobado con el código de Pokémon Showdown por generación.
 */
class BattleTest {
    private val dex = TestDex.dex
    private val white = TestDex.white(starter = "tepig")
    private val field = white.filter { !it.isForm }

    private fun view(
        name: String,
        moves: List<String>,
        ability: String? = null,
        item: String? = null,
        mons: List<Mon> = white,
        change: (Build) -> Build = { it },
    ): BuildView {
        val mon = mons.named(name)
        val b = Build(
            id = 1,
            mon = mon.id,
            moves = moves.map { k -> dex.moves.first { it.k == k }.id } + List(4 - moves.size) { null },
            ability = ability?.let { a -> mon.abilities.first { it.name == a }.id },
            item = item,
        )
        return BuildCalc.of(change(b), mon, dex, false, field)
    }

    private fun types(vararg keys: String) = keys.map { dex.type(it) }

    @Test
    fun rainAndSunOnWaterAndFire() {
        val moves = listOf("surf", "flamethrower")
        val dry = view("Seismitoad", moves)
        val rain = view("Seismitoad", moves) { it.copy(weather = "rain") }
        val sun = view("Seismitoad", moves) { it.copy(weather = "sun") }
        assertEquals(dry.attacks[0]!!.power!! * 1.5, rain.attacks[0]!!.power!!, 1e-9)
        assertEquals(dry.attacks[1]!!.power!! * 0.5, rain.attacks[1]!!.power!!, 1e-9)
        assertEquals(dry.attacks[0]!!.power!! * 0.5, sun.attacks[0]!!.power!!, 1e-9)
        assertEquals(dry.attacks[1]!!.power!! * 1.5, sun.attacks[1]!!.power!!, 1e-9)
        assertTrue(rain.attacks[0]!!.factors.any { it.label == "Lluvia" && it.times == 1.5 })
        // Solo lo que cambia algo: sol y lluvia (Agua y Fuego) y arena (los especiales contra los Roca); granizo, no.
        assertEquals(listOf(Weather.SUN, Weather.RAIN, Weather.SAND), dry.setup!!.weathers.map { it.first })
        assertTrue(dry.setup!!.active.isEmpty())
        assertEquals("Lluvia: Surf ×1,5 · Lanzallamas ×½ · Nado Rápido: Velocidad ×2", rain.setup!!.active.first())
        // Sin ataques de Agua ni de Fuego, ni especiales: el clima no sale.
        assertTrue(view("Garchomp", listOf("dragon-claw")).setup!!.weathers.isEmpty())
        // En la Gen 1 no hay clima, y el granizo llega en la 3.
        val g1 = view("Blastoise", listOf("surf"), mons = TestDex.gen(1)) { it.copy(weather = "rain") }
        assertNull(g1.weather)
        val g2 = view("Lapras", listOf("ice-beam"), mons = TestDex.gen(2)) { it.copy(weather = "hail") }
        assertNull(g2.weather)
    }

    @Test
    fun swiftSwimAndSpeedItems() {
        // Su Seismitoad tiene Nado Rápido: con lluvia, el doble de Velocidad.
        val dry = view("Seismitoad", listOf("surf"), ability = "Nado Rápido")
        val rain = view("Seismitoad", listOf("surf"), ability = "Nado Rápido") { it.copy(weather = "rain") }
        assertEquals(dry.stats[5], dry.speed)
        assertEquals(dry.stats[5] * 2, rain.speed)
        assertTrue(rain.speedNotes.single().contains("Nado Rápido"))
        // Y por eso la lluvia sale aunque no tuviera ataques de Agua.
        val noWater = view("Seismitoad", listOf("earthquake"), ability = "Nado Rápido")
        assertTrue(noWater.setup!!.weathers.any { it.first == Weather.RAIN && "Velocidad ×2" in it.second })
        // Pañuelo Elección ×1,5; un objeto recio, a la mitad.
        val scarf = view("Garchomp", listOf("earthquake"), item = "choice-scarf")
        assertEquals((scarf.stats[5] * 1.5).toInt(), scarf.speed)
        val lens = view("Garchomp", listOf("earthquake"), item = "power-lens")
        assertEquals(lens.stats[5] / 2, lens.speed)
    }

    @Test
    fun abilityWeatherAndCloudNine() {
        // Tyranitar con Chorro Arena: de primeras, tormenta de arena; "sin clima", ninguna.
        val ttar = view("Tyranitar", listOf("crunch", "fire-blast"), ability = "Chorro Arena")
        assertEquals(Weather.SAND, ttar.weather)
        assertEquals("Chorro Arena", ttar.setup!!.weatherFrom)
        assertNull(view("Tyranitar", listOf("crunch"), ability = "Chorro Arena") { it.copy(weather = Weather.NONE) }.weather)
        // Golduck con Aclimatación: el clima no hace nada.
        val duck = view("Golduck", listOf("surf"), ability = "Aclimatación") { it.copy(weather = "rain") }
        assertNull(duck.weather)
        assertEquals("Aclimatación", duck.setup!!.weatherBlocked)
        assertFalse(duck.attacks[0]!!.factors.any { it.label == "Lluvia" })
    }

    @Test
    fun sandstormAndRockTypes() {
        // Con arena (Gen 4+), los Roca reciben los especiales ×⅔; Psicocarga va contra la Defensa: igual.
        val v = view("Reuniclus", listOf("psychic", "psyshock")) { it.copy(weather = "sand") }
        val psychic = v.attacks[0]!!
        val psyshock = v.attacks[1]!!
        val rock = types("rock")
        assertEquals(psychic.against(100)!! * 2 / 3, psychic.against(100, rock)!!, 1e-9)
        assertEquals(psyshock.against(100)!!, psyshock.against(100, rock)!!, 1e-9)
        assertEquals(psychic.against(100)!!, psychic.against(100, types("water"))!!, 1e-9)
        // En la Gen 3, la arena no sube la Def. Esp.
        val g3 = view("Alakazam", listOf("psychic"), mons = TestDex.gen(3)) { it.copy(weather = "sand") }
        assertFalse(g3.attacks[0]!!.sandRock)
    }

    @Test
    fun weatherBallAndSolarBeamFollowTheWeather() {
        // Castform con Predicción y lluvia: Meteorobola de Agua, 100, con STAB (pasa a Agua) y la lluvia.
        val cast = view("Castform", listOf("weather-ball"), ability = "Predicción") { it.copy(weather = "rain") }
        val ball = cast.attacks[0]!!
        assertEquals("water", ball.type.key)
        assertEquals("water", ball.chosen)
        assertEquals(100 * 1.5 * 1.5, ball.power!!, 1e-9)
        // Rayo Solar: con lluvia, a la mitad; con sol, entero. En la Gen 2, la arena no le hace nada.
        assertEquals(60.0, view("Venusaur", listOf("solar-beam")) { it.copy(weather = "rain") }.attacks[0]!!.main!!.power, 0.0)
        assertEquals(120.0, view("Venusaur", listOf("solar-beam")) { it.copy(weather = "sun") }.attacks[0]!!.main!!.power, 0.0)
        assertEquals(120.0, view("Venusaur", listOf("solar-beam"), mons = TestDex.gen(2)) { it.copy(weather = "sand") }.attacks[0]!!.main!!.power, 0.0)
        assertEquals(60.0, view("Venusaur", listOf("solar-beam"), mons = TestDex.gen(2)) { it.copy(weather = "rain") }.attacks[0]!!.main!!.power, 0.0)
        // Trueno con lluvia no falla.
        assertTrue(view("Zapdos", listOf("thunder")) { it.copy(weather = "rain") }.attacks[0]!!.notes.contains("Con lluvia, no falla"))
    }

    @Test
    fun gravityForesightAndMiracleEye() {
        val flying = types("flying")
        // Gravedad: Terremoto da a los Volador (a Skarmory, ×2 por el Acero); Vuelo no se puede usar.
        val dry = view("Garchomp", listOf("earthquake", "fly"))
        val grav = view("Garchomp", listOf("earthquake", "fly")) { it.withCond("gravity", true) }
        assertEquals(0, dry.attacks[0]!!.effectiveness(dex, 5, flying))
        assertEquals(100, grav.attacks[0]!!.effectiveness(dex, 5, flying))
        assertEquals(200, grav.attacks[0]!!.effectiveness(dex, 5, types("steel", "flying")))
        assertEquals(AttackKind.FAILS, grav.attacks[1]!!.kind)
        assertTrue(dry.setup!!.conds.any { it.cond == BattleCond.GRAVITY && !it.on })
        // Profecía: solo cuenta si la lleva en el build.
        val ghost = types("ghost")
        val withIt = view("Ursaring", listOf("return", "foresight")) { it.withCond("foresight", true) }
        val without = view("Ursaring", listOf("return")) { it.withCond("foresight", true) }
        assertEquals(100, withIt.attacks[0]!!.effectiveness(dex, 5, ghost))
        assertEquals(0, without.attacks[0]!!.effectiveness(dex, 5, ghost))
        assertEquals("Tras Profecía", withIt.setup!!.conds.single { it.cond == BattleCond.FORESIGHT }.label)
        // Gran Ojo: Psíquico da a los Siniestro.
        val eye = view("Xatu", listOf("psychic", "miracle-eye")) { it.withCond("miracle-eye", true) }
        assertEquals(100, eye.attacks[0]!!.effectiveness(dex, 5, types("dark")))
    }

    @Test
    fun stagesScreensAndCharge() {
        val base = view("Garchomp", listOf("earthquake", "brick-break", "draco-meteor"))
        val up = view("Garchomp", listOf("earthquake", "brick-break", "draco-meteor")) { it.copy(atkStage = 2, spaStage = -1) }
        assertEquals(base.attacks[0]!!.power!! * 2, up.attacks[0]!!.power!!, 1e-9)
        assertEquals(base.attacks[2]!!.power!! * 2 / 3, up.attacks[2]!!.power!!, 1e-9)
        assertEquals(listOf("Ataque +2: los físicos ×2", "At. Esp. -1: los especiales ×⅔"), up.setup!!.active)
        // Juego Sucio va con el Ataque del rival.
        val foul = view("Krookodile", listOf("foul-play")) { it.copy(atkStage = 2) }
        assertFalse(foul.attacks[0]!!.factors.any { it.label.startsWith("Ataque") })
        // Reflejo: los físicos ×½, salvo Demolición (lo rompe); Pantalla de Luz, los especiales.
        val screens = view("Garchomp", listOf("earthquake", "brick-break", "draco-meteor")) {
            it.withCond("reflect", true).withCond("light-screen", true)
        }
        assertEquals(base.attacks[0]!!.power!! / 2, screens.attacks[0]!!.power!!, 1e-9)
        assertEquals(base.attacks[1]!!.power!!, screens.attacks[1]!!.power!!, 1e-9)
        assertEquals(base.attacks[2]!!.power!! / 2, screens.attacks[2]!!.power!!, 1e-9)
        // Carga: el siguiente eléctrico, el doble (solo con Carga en el build).
        val charge = view("Eelektross", listOf("thunderbolt", "charge")) { it.withCond("charge", true) }
        val plain = view("Eelektross", listOf("thunderbolt", "charge"))
        assertEquals(plain.attacks[0]!!.power!! * 2, charge.attacks[0]!!.power!!, 1e-9)
        // Las bajadas en la Gen 1-2, en %.
        assertEquals(0.66, Stages.times(-1, 2), 0.0)
        assertEquals(2.0 / 3, Stages.times(-1, 5), 1e-12)
        assertEquals(4.0, Stages.times(6, 5), 0.0)
    }

    @Test
    fun codecKeepsIt() {
        val b = Build(1, 537, weather = "rain", battle = setOf("gravity", "reflect"), atkStage = -1, spaStage = 2)
        val back = StateCodec.decodeBuilds(StateCodec.encodeBuilds(listOf(b))).single()
        assertEquals("rain", back.weather)
        assertEquals(setOf("gravity", "reflect"), back.battle)
        assertEquals(-1, back.atkStage)
        assertEquals(2, back.spaStage)
        // Lo de antes (sin nada de esto) se lee igual; lo que no se entiende, fuera.
        val old = StateCodec.decodeBuilds("""[{"id":5,"mon":1,"weather":"tornado","battle":["gravity","nada"],"atkStage":40}]""").single()
        assertNull(old.weather)
        assertEquals(setOf("gravity"), old.battle)
        assertEquals(6, old.atkStage)
    }
}
