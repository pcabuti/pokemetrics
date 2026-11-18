package com.pokemetrics.app.model

import com.pokemetrics.app.data.ItemJson
import kotlin.math.abs
import kotlin.math.roundToInt

/** Un multiplicador de la potencia de un ataque, y de dónde sale ("STAB", "Cinta Elección"...). */
data class Factor(val label: String, val times: Double)

/** Qué se puede decir de la potencia de un ataque del build. */
enum class AttackKind {
    /** Tiene potencia (la que sea, con todo lo que la cambia). */
    POWER,
    /** Depende de algo que no se sabe aquí (el peso del rival, los PS...). */
    VARIABLE,
    /** Su daño no sale de la potencia (Sísmico, Superdiente...). */
    FIXED,
    /** Fulminante. */
    OHKO,
    STATUS,
    /** Así no funciona (Lanzamiento sin objeto, Don Natural sin baya). */
    FAILS,
}

/**
 * Una línea de cifras de un ataque en la tabla (suyo, 0.13.1: "aplica un
 * criterio específico pensado para cada grupo de casos"): la potencia (por
 * golpe) con la que se calcula y todo lo que la multiplica ([times]: golpes,
 * STAB, objeto, habilidad...). La principal no lleva [label]; las otras dicen
 * cuándo ("Quemado, envenenado o paralizado", "5.º turno seguido"...).
 */
data class PowerLine(
    val label: String?,
    val power: Double,
    val times: Double,
    /** Es una media (contra los Pokémon de aquí, o del azar). */
    val approx: Boolean = false,
    /** Golpea con otro tipo (Meteorobola con cada clima). */
    val type: PokeType? = null,
)

/** Una de las potencias posibles de un ataque variable, cuándo, y qué parte de los Pokémon de aquí (o del azar). */
data class PowerShare(val power: String, val condition: String, val share: Double? = null)

/**
 * Un caso que se elige de un ataque de potencia variable (suyo, 0.17.2: "en
 * Hierba Lazo debería poder seleccionar cuál de todas sus potencias mostrar...
 * en Vendetta, si quiero que se le aplique el bonus de atacar segundo"): su
 * potencia (por golpe), lo que la multiplica, cuándo es, con qué tipo golpea si
 * cambia (Meteorobola) y qué parte de los Pokémon de aquí (o del azar) cae ahí.
 */
data class PowerOption(
    val key: String,
    val label: String,
    val power: Double,
    val times: Double,
    /** Es una media (contra los de aquí, o del azar). */
    val approx: Boolean = false,
    val type: PokeType? = null,
    val share: Double? = null,
)

/**
 * Un ataque de un build, ya resuelto (suyo, 0.13.0: "visualizar los 4
 * movimientos, qué potencia final tienen según si es superefectivo, normal o
 * poco eficaz, y STAB si aplica, etc."): con qué tipo y categoría golpea, su
 * potencia y todo lo que la multiplica.
 *
 * La "potencia final" es la potencia × golpes × todos los multiplicadores:
 * una medida para comparar (el juego, además, redondea en cada paso). Si la
 * potencia no es una sola, [main] es la que se toma (la media, la de
 * siempre...), [extra] las otras que importan y [spread] todas las posibles.
 */
class BuildAttack(
    val move: Move,
    /** El tipo con el que golpea (Normalidad, Poder Oculto, Sentencia... lo cambian). */
    val type: PokeType,
    val category: MoveCategory,
    val kind: AttackKind,
    /** Su potencia (por golpe) tal como se escribe, si la tiene. */
    val basePower: Int?,
    /** Los golpes que se cuentan (1; 2; 3,1 de media; 5 con Encadenado). */
    val hits: Double,
    /** Lo que multiplica siempre. */
    val factors: List<Factor>,
    /** Solo contra quien recibe superefectivo (Cinta Experto). */
    val superFactor: Factor?,
    /** Solo contra quien lo resiste (Cromolente). */
    val resistedFactor: Factor?,
    /** Lo que hay que saber: golpes, de qué depende, cuándo cambia. */
    val notes: List<String>,
    /**
     * Los tipos a los que da aunque sean inmunes: los Fantasma con Intrépido o
     * tras Profecía (Normal y Lucha), los Volador con Gravedad (Tierra), los
     * Siniestro tras Gran Ojo (Psíquico).
     */
    private val pierces: Set<String> = emptySet(),
    /** Con tormenta de arena (Gen 4+), los de tipo Roca lo reciben ×⅔ (Def. Esp. ×1,5): un especial. */
    val sandRock: Boolean = false,
    /** La línea que cuenta (la cobertura, la potencia final); null si no hay una. */
    val main: PowerLine? = null,
    /** Otras líneas de cifras (con la condición, a tope...). */
    val extra: List<PowerLine> = emptyList(),
    /** De qué depende su potencia: cada caso (con cuántos, si se sabe). */
    val spread: List<PowerShare> = emptyList(),
    val spreadTitle: String? = null,
    /** Los casos que se eligen (0.17.2): el elegido es [main]. */
    val options: List<PowerOption> = emptyList(),
    /** La clave del caso que cuenta (null: ninguno, como Azote hasta que se dice con cuántos PS). */
    val chosen: String? = null,
    /** Sus casos son el clima (Meteorobola): elegir uno cambia el clima de todo el build. */
    val weatherCases: Boolean = false,
    /** Va contra la Defensa del rival: los físicos y Psicocarga, Psicorrayo y Sable Místico. */
    val hitsDefense: Boolean = category == MoveCategory.PHYSICAL,
    /** Hay tormenta de arena y sube la Def. Esp. de los Roca (Gen 4+): cuenta en sus defensas. */
    val sandstorm: Boolean = false,
) {
    /** Cuenta para la cobertura: hace daño y su tipo cambia el daño. */
    val counts: Boolean
        get() = (kind == AttackKind.POWER || kind == AttackKind.VARIABLE) && !move.typeless && type != UNKNOWN_TYPE

    /** Todo lo que multiplica la potencia (golpes incluidos): lo que se enseña como "STAB y eficacia". */
    val times: Double = factors.fold(hits) { acc, f -> acc * f.times }

    /** Se enseñan los multiplicadores (la potencia no es una sola: depende del rival, de los PS, del azar...). */
    val showTimes: Boolean get() = spread.isNotEmpty() && (kind == AttackKind.POWER || kind == AttackKind.VARIABLE)

    /** La potencia final contra un ×1 (null si no tiene). */
    val power: Double? = main?.let { it.power * it.times }

    /** Lo que le hace a un Pokémon de estos tipos (×100): Intrépido, Gravedad y lo que no mira las inmunidades, incluidos. */
    fun effectiveness(dex: Dex, gen: Int, defender: List<PokeType>): Int {
        if (move.typeless) return 100
        return defender.fold(100) { acc, d ->
            var e = dex.effectiveness(gen, type, d)
            if (e == 0 && (move.ignoresImmunity || d.key in pierces)) e = 100
            acc * e / 100
        }
    }

    /** Lo que le baja la arena a un especial contra uno de tipo Roca (×⅔), o 1. */
    fun defenderFactor(defender: List<PokeType>): Double =
        if (sandRock && defender.any { it.key == "rock" }) 2.0 / 3.0 else 1.0

    /** El multiplicador total contra quien recibe [times] (×100): STAB, objeto, habilidad y eficacia. */
    fun timesAgainst(times: Int): Double = lineFactor(this.times, times)

    private fun lineFactor(base: Double, times: Int): Double {
        if (times == 0) return 0.0
        var x = base * times / 100.0
        if (times > 100) superFactor?.let { x *= it.times }
        if (times < 100) resistedFactor?.let { x *= it.times }
        return x
    }

    /** La potencia final de una línea contra quien recibe [times] (×100). */
    fun against(line: PowerLine, times: Int): Double = line.power * lineFactor(line.times, times)

    /** La potencia final (la de la línea principal) contra quien recibe [times] (×100). */
    fun against(times: Int): Double? = main?.let { against(it, times) }

    /** La potencia final contra un Pokémon de estos tipos que recibe [times] (con la arena, los Roca la reducen). */
    fun against(times: Int, defender: List<PokeType>): Double? = against(times)?.let { it * defenderFactor(defender) }

    /**
     * Lo de la Defensa y la Def. Esp. del rival (suyo, 0.19.1: "un factor de
     * def vs special def del defensor"): como el de su Ataque y su At. Esp.,
     * contra la más baja de las dos ×1; contra la otra, × la baja / esa. Con
     * arena (Gen 4+), la Def. Esp. de los Roca ya va ×1,5.
     */
    fun foeFactor(foe: Foe): Factor {
        val sand = sandstorm && foe.rock
        val spd = foe.spDefenseIn(sandstorm)
        val low = minOf(foe.defense, spd)
        val mine = if (hitsDefense) foe.defense else spd
        val spName = if (foe.gen == 1) "Especial" else "Def. Esp."
        val name = if (hitsDefense) "Defensa" else spName
        val shown = if (hitsDefense || !sand) "$mine" else "$mine (×1,5 arena)"
        if (mine <= 0 || low <= 0) return Factor("Su $name", 1.0)
        return if (mine <= low) Factor("Su $name $shown, la más baja", 1.0)
        else Factor("Su $name $shown / ${if (hitsDefense) spName else "Defensa"} $low", low.toDouble() / mine)
    }

    /**
     * La potencia final contra [target]: con su Pokémon y sus defensas (si se
     * cuentan), × lo de las defensas; si no, lo de la arena por los tipos.
     */
    fun against(times: Int, target: Target): Double? = against(times)?.let { p ->
        val foe = target.foe
        p * if (foe != null) foeFactor(foe).times else defenderFactor(target.types)
    }
}

/**
 * Un rival concreto de la cobertura del build (suyo, 0.19.1: "seleccionar un
 * pokémon defensor"): sus tipos y su Defensa y Def. Esp. al nivel del build,
 * con IV 31, sin EVs ni naturaleza (en la Gen 1-2, DV 15), como los de la
 * velocidad.
 */
class Foe(val mon: Mon, val defense: Int, val spDefense: Int, val gen: Int) {
    val rock: Boolean get() = mon.types.any { it.key == "rock" }

    /** Su Def. Esp. en combate: con arena (Gen 4+), la de los Roca ×1,5. */
    fun spDefenseIn(sandstorm: Boolean): Int = if (sandstorm && rock) spDefense * 3 / 2 else spDefense

    /** × cuánto va lo físico (contra la Defensa) y lo especial (contra la Def. Esp.): contra la más baja, ×1. */
    fun sides(sandstorm: Boolean): Pair<Double, Double> {
        val spd = spDefenseIn(sandstorm)
        val low = minOf(defense, spd).toDouble()
        return (if (defense > 0) low / defense else 1.0) to (if (spd > 0) low / spd else 1.0)
    }

    companion object {
        fun of(mon: Mon, level: Int, gen: Int): Foe {
            fun stat(i: Int) = if (gen <= 2) StatCalc.statOld(i, mon.stats[i], 15, level)
            else StatCalc.stat(i, mon.stats[i], Build.MAX_IV, 0, level, null)
            return Foe(mon, stat(2), stat(4), gen)
        }
    }
}

/** Contra quién se mira la cobertura: unos tipos o, con [foe], un Pokémon y sus defensas. */
class Target(val types: List<PokeType>, val foe: Foe? = null) {
    companion object {
        /** Un rival: con sus defensas solo si se cuentan ([stats]). */
        fun of(foe: Foe, stats: Boolean) = Target(foe.mon.types, foe.takeIf { stats })
    }
}

/** Lo que su habilidad hace solo a veces: el usuario dice si contarlo. */
data class Situational(val ability: String, val condition: String)

/**
 * Un build resuelto en una generación: el Pokémon, lo que de verdad lleva
 * (lo que no existe en ella se avisa y no cuenta), sus stats al nivel y sus
 * ataques.
 */
class BuildView(
    val build: Build,
    val mon: Mon,
    val gen: Int,
    val ability: Ability?,
    /** Eligió una habilidad que aquí no tiene (se usa la primera). */
    val abilityMissing: Boolean,
    val item: ItemJson?,
    /** Lleva un objeto que no existe en esta generación. */
    val itemMissing: Boolean,
    /** Solo sirve a otros (la Bola Luminosa, a Pikachu): los nombres. */
    val itemOnlyFor: List<String>,
    /** Sus stats al nivel del build. */
    val stats: List<Int>,
    /** Por hueco: el ataque (null si está vacío o no existe aquí). */
    val attacks: List<BuildAttack?>,
    /** Por hueco: el movimiento elegido no existe en esta generación. */
    val missingMoves: List<Boolean>,
    val situational: Situational?,
    /** Lo del combate que se puede poner (0.18.3): clima, Gravedad, pantallas, subidas... */
    val setup: BattleSetup? = null,
    /** El clima que cuenta (null: ninguno). */
    val weather: Weather? = null,
    /** Su Velocidad en combate: con su objeto (Pañuelo Elección...) y su habilidad con el clima (Nado Rápido...). */
    val speed: Int = stats.getOrElse(5) { 0 },
    /** De dónde sale, si no es la de sus stats: "×1,5 Pañuelo Elección", "×2 Nado Rápido (lluvia)". */
    val speedNotes: List<String> = emptyList(),
) {
    /** Los que cuentan para la cobertura. */
    val counting: List<BuildAttack> get() = attacks.filterNotNull().filter { it.counts }

    /** Lo mejor (×100) que le hace a un Pokémon de estos tipos; sin ataques que cuenten, null. */
    fun bestTimes(dex: Dex, defender: List<PokeType>): Int? =
        counting.maxOfOrNull { it.effectiveness(dex, gen, defender) }

    /** El ataque que más le quita (por potencia final) y cuánto; si ninguno tiene potencia, el de más eficacia. */
    fun best(dex: Dex, defender: List<PokeType>): Pair<BuildAttack, Double?>? = best(dex, Target(defender))

    /** Lo mismo contra un rival (con sus defensas, si se cuentan). */
    fun best(dex: Dex, target: Target): Pair<BuildAttack, Double?>? {
        val withPower = counting.mapNotNull { a -> a.against(a.effectiveness(dex, gen, target.types), target)?.let { a to it } }
        withPower.maxByOrNull { it.second }?.let { return it.first to it.second }
        return counting.maxByOrNull { it.effectiveness(dex, gen, target.types) }?.let { it to null }
    }

    /** Los que lo paran: los que no reciben ni normal de ningún ataque (inmunes primero; luego, los más fuertes). */
    fun walls(dex: Dex, mons: List<Mon>): List<Pair<Mon, Int>> {
        if (counting.isEmpty()) return emptyList()
        return mons.map { it to (bestTimes(dex, it.types) ?: 100) }
            .filter { it.second < 100 }
            .sortedWith(compareBy<Pair<Mon, Int>> { it.second }.thenByDescending { it.first.total }.thenBy { it.first.number })
    }
}

/** De un [Build] a lo que hace en una generación. */
object BuildCalc {
    private val SPECIAL_BY_TYPE = setOf("fire", "water", "grass", "electric", "psychic", "ice", "dragon", "dark")

    /** Hasta la Gen 3, la categoría la da el tipo. */
    fun categoryByType(type: PokeType): MoveCategory =
        if (type.key in SPECIAL_BY_TYPE) MoveCategory.SPECIAL else MoveCategory.PHYSICAL

    // Las habilidades que cambian la potencia (Bulbapedia; comprobado con el código de Showdown, por generación).
    private const val ADAPTABILITY = "adaptability"
    private const val TECHNICIAN = "technician"
    private const val IRON_FIST = "iron-fist"
    private const val RECKLESS = "reckless"
    private const val SHEER_FORCE = "sheer-force"
    private const val TINTED_LENS = "tinted-lens"
    private const val SCRAPPY = "scrappy"
    private const val NORMALIZE = "normalize"
    private const val SKILL_LINK = "skill-link"
    private const val HUSTLE = "hustle"
    private val ATTACK_X2 = setOf("huge-power", "pure-power")
    private val PINCH = mapOf("blaze" to "fire", "overgrow" to "grass", "torrent" to "water", "swarm" to "bug")

    /** Desde qué generación hace algo cada una (las de antes de la 3 no existen). */
    private val SINCE = mapOf(
        ADAPTABILITY to 4, TECHNICIAN to 4, IRON_FIST to 4, RECKLESS to 4, SHEER_FORCE to 5, TINTED_LENS to 4,
        SCRAPPY to 4, NORMALIZE to 4, SKILL_LINK to 4, HUSTLE to 3, "huge-power" to 3, "pure-power" to 3,
        "blaze" to 3, "overgrow" to 3, "torrent" to 3, "swarm" to 3, "guts" to 3, "flash-fire" to 3,
        "toxic-boost" to 5, "flare-boost" to 5, "solar-power" to 4, "sand-force" to 5, "analytic" to 5,
        "rivalry" to 4, "defeatist" to 5, "slow-start" to 4, "plus" to 3, "minus" to 3,
        // Con el clima y lo del combate (0.18.3).
        "flower-gift" to 4, "forecast" to 3, "infiltrator" to 5, "swift-swim" to 3, "chlorophyll" to 3,
        "sand-rush" to 5, "cloud-nine" to 3, "air-lock" to 3, "drizzle" to 3, "drought" to 3, "sand-stream" to 3,
        "snow-warning" to 4,
    )

    /** Cherrim: Don Floral le sube el Ataque con sol. */
    private const val CHERRIM = 421

    /** Los especiales que van contra la Defensa (la arena no les cambia nada). */
    private val VS_DEFENSE = setOf("psyshock", "psystrike", "secret-sword")

    /** Su habilidad le dobla la Velocidad con este clima (Gen 3+; Ímpetu Arena, Gen 5). */
    private val SPEED_WEATHER = mapOf("swift-swim" to Weather.RAIN, "chlorophyll" to Weather.SUN, "sand-rush" to Weather.SAND)

    private fun active(key: String?, gen: Int): String? = key?.takeIf { gen >= (SINCE[it] ?: 99) }

    /** Lo que hace la habilidad solo a veces (para preguntar si contarlo). */
    fun situational(key: String?, name: String, gen: Int): Situational? {
        val k = active(key, gen) ?: return null
        val text = when (k) {
            in PINCH -> "Con un tercio de sus PS o menos: ×1,5 a los ataques de tipo ${typeName(PINCH.getValue(k))}"
            "guts" -> "Con un problema de estado: ×1,5 a los físicos (y la quemadura no le baja el Ataque)"
            "toxic-boost" -> "Envenenado: ×1,5 a los físicos"
            "flare-boost" -> "Quemado: ×1,5 a los especiales"
            "flash-fire" -> "Tras recibir un ataque de fuego: ×1,5 a los de fuego"
            // Poder Solar y Poder Arena van con el clima (0.18.3: "En combate", en Ataques).
            "analytic" -> "Si ataca el último en el turno: ×1,3"
            "rivalry" -> "Contra uno de su mismo sexo: ×1,25 (contra uno del otro, ×0,75)"
            "defeatist" -> "Con la mitad de sus PS o menos: sus ataques, a la mitad"
            "slow-start" -> "Los cinco primeros turnos: los físicos, a la mitad"
            "plus" -> if (gen <= 4) "Con un aliado con Menos (dobles): ×1,5 a los especiales" else "Con un aliado con Más o Menos (dobles): ×1,5 a los especiales"
            "minus" -> if (gen <= 4) "Con un aliado con Más (dobles): ×1,5 a los especiales" else "Con un aliado con Más o Menos (dobles): ×1,5 a los especiales"
            else -> return null
        }
        return Situational(name, text)
    }

    private fun typeName(key: String): String = when (key) {
        "fire" -> "Fuego"
        "grass" -> "Planta"
        "water" -> "Agua"
        "bug" -> "Bicho"
        else -> key
    }

    /** Lo que hace la habilidad a veces, si se cuenta: el multiplicador para este ataque. */
    private fun situationalFactor(key: String, type: PokeType, cat: MoveCategory): Double? = when (key) {
        in PINCH -> if (type.key == PINCH[key]) 1.5 else null
        "guts", "toxic-boost" -> if (cat == MoveCategory.PHYSICAL) 1.5 else null
        "flare-boost", "plus", "minus" -> if (cat == MoveCategory.SPECIAL) 1.5 else null
        "flash-fire" -> if (type.key == "fire") 1.5 else null
        "analytic" -> 1.3
        "rivalry" -> 1.25
        "defeatist" -> 0.5
        "slow-start" -> if (cat == MoveCategory.PHYSICAL) 0.5 else null
        else -> null
    }

    /**
     * El build en la generación del Pokémon [mon] (ya resuelto en el contexto).
     * [enablers]: los movimientos que valen para lo que pide uno suyo (Carga,
     * Profecía...); de primeras, los del build (al elegir un movimiento se
     * calcula solo ese, con los del build de verdad).
     */
    fun of(b: Build, mon: Mon, dex: Dex, statFactor: Boolean, field: List<Mon> = emptyList(), enablers: List<Int?> = b.moves): BuildView {
        val gen = mon.gen
        val chosen = mon.abilities.firstOrNull { it.id == b.ability }
        val ability = chosen ?: mon.abilities.firstOrNull { !it.hidden } ?: mon.abilities.firstOrNull()
        val abilityKey = ability?.let { dex.ability(it.id)?.k }
        val rawItem = b.item?.let { dex.item(it) }
        val item = rawItem?.takeIf { gen in it.gens }
        val onlyFor = item?.users?.takeIf { it.isNotEmpty() && mon.number !in it }
            ?.mapNotNull { n -> dex.species[n]?.n }.orEmpty()
        val stats = StatCalc.all(mon, b)
        val situational = ability?.let { situational(abilityKey, it.name, gen) }
        val activeAbility = active(abilityKey, gen)
        // El clima: el elegido o el que trae su habilidad; con Aclimatación o Bucle Aire, ninguno.
        val blocked = activeAbility in Weather.BLOCKERS
        val abilityWeather = Weather.ofAbility(activeAbility, gen)
        val weather = when {
            gen < 2 || blocked -> null
            b.weather == Weather.NONE -> null
            else -> (Weather.of(b.weather) ?: abilityWeather)?.takeIf { gen >= it.since }
        }
        // Lo demás: lo que existe en esta generación y, si lo pide, con su movimiento en el build.
        val enablerKeys = enablers.mapNotNull { id -> id?.let { dex.move(it, gen)?.key } }.toSet()
        val conds = b.battle.mapNotNull(BattleCond::of)
            .filter { gen >= it.since && BattleCond.NEEDS_MOVE[it]?.let { need -> need.any { k -> k in enablerKeys } } != false }
            .toSet()
        val ctx = Ctx(
            dex = dex,
            gen = gen,
            mon = mon,
            build = b,
            ability = activeAbility,
            abilityName = ability?.name.orEmpty(),
            item = item?.takeIf { onlyFor.isEmpty() },
            heldItem = item,
            stats = stats,
            statFactor = statFactor,
            situational = b.situational && situational != null,
            field = field,
            weather = weather,
            conds = conds,
        )
        val missing = b.moves.map { id -> id != null && dex.move(id, gen) == null }
        val attacks = b.moves.mapIndexed { slot, id -> id?.let { dex.move(it, gen) }?.let { attack(it, ctx, b.cases.getOrNull(slot)) } }
        val (speed, speedNotes) = speedOf(ctx, item)
        val setup = setupOf(ctx, attacks, abilityWeather.takeIf { b.weather == null && weather != null && weather == abilityWeather }, blocked)
        return BuildView(
            build = b,
            mon = mon,
            gen = gen,
            ability = ability,
            abilityMissing = b.ability != null && chosen == null && gen >= 3,
            item = item,
            itemMissing = rawItem != null && item == null || (b.item != null && rawItem == null),
            itemOnlyFor = onlyFor,
            stats = stats,
            attacks = attacks,
            missingMoves = missing,
            situational = situational,
            setup = setup,
            weather = weather,
            speed = speed,
            speedNotes = speedNotes,
        )
    }

    /**
     * Lo que se puede poner del combate (0.18.3): de cada clima y de cada
     * cosa, lo que les hace a sus ataques; solo sale lo que cambia algo (el
     * clima de ahora, siempre).
     */
    private fun setupOf(
        c: Ctx,
        attacks: List<BuildAttack?>,
        fromAbility: Weather?,
        blocked: Boolean,
    ): BattleSetup {
        val gen = c.gen
        val all = attacks.filterNotNull()
        val hurting = all.filter { it.counts }
        fun names(list: List<BuildAttack>): String {
            val n = list.map { it.move.name }.distinct()
            return if (n.size == 1) n[0] else n.dropLast(1).joinToString(", ") + " y " + n.last()
        }
        fun verb(list: List<BuildAttack>, one: String, many: String) = if (list.map { it.move.id }.distinct().size == 1) one else many
        val physical = hurting.filter { it.category == MoveCategory.PHYSICAL && it.move.key != "foul-play" }
        val special = hurting.filter { it.category == MoveCategory.SPECIAL }

        fun weatherEffects(w: Weather): List<String> {
            val out = ArrayList<String>()
            for (a in all) {
                val m = a.move
                when (m.key) {
                    "weather-ball" -> if (gen >= 3) out += "${m.name}: ${c.dex.type(w.ballType).name}, 100"
                    "solar-beam" -> when {
                        w == Weather.SUN -> out += "${m.name} sin cargar"
                        w == Weather.RAIN || gen >= 3 && (w == Weather.SAND || w == Weather.HAIL) -> out += "${m.name} ×½"
                    }
                    "thunder", "hurricane" -> when (w) {
                        Weather.RAIN -> out += "${m.name} no falla"
                        Weather.SUN -> out += "${m.name}, precisión 50 %"
                        else -> {}
                    }
                    "blizzard" -> if (gen >= 4 && w == Weather.HAIL) out += "${m.name} no falla"
                }
                if (a.counts && m.key != "weather-ball") {
                    val t = a.type.key
                    if (w == Weather.RAIN && t == "water" || w == Weather.SUN && t == "fire") out += "${m.name} ×1,5"
                    if (w == Weather.RAIN && t == "fire" || w == Weather.SUN && t == "water") out += "${m.name} ×½"
                }
            }
            if (w == Weather.SAND && gen >= 4 && special.any { it.move.key !in VS_DEFENSE }) {
                out += "los especiales, ×⅔ contra los de tipo Roca"
            }
            when {
                c.ability == "solar-power" && w == Weather.SUN && special.isNotEmpty() -> out += "${c.abilityName}: los especiales ×1,5 (pierde PS)"
                c.ability == "flower-gift" && w == Weather.SUN && c.mon.number == CHERRIM && physical.isNotEmpty() ->
                    out += "${c.abilityName}: los físicos ×1,5"
                c.ability == "sand-force" && w == Weather.SAND && hurting.any { it.type.key in setOf("rock", "ground", "steel") } ->
                    out += "${c.abilityName}: Roca, Tierra y Acero ×1,3"
                c.ability == "forecast" && w != Weather.SAND -> out += "${c.abilityName}: pasa a tipo ${c.dex.type(w.ballType).name} (su STAB)"
                SPEED_WEATHER[c.ability] == w -> out += "${c.abilityName}: Velocidad ×2"
            }
            return out
        }

        val current = c.weather
        val weathers = if (gen < 2 || blocked) emptyList() else Weather.entries.filter { gen >= it.since }
            .map { it to weatherEffects(it) }
            .filter { (w, e) -> e.isNotEmpty() || w == current }
            .map { (w, e) -> w to e.joinToString(" · ") }

        val conds = ArrayList<CondOption>()
        fun add(cond: BattleCond, label: String, effect: String) {
            if (gen >= cond.since) conds += CondOption(cond, label, effect, cond in c.conds)
        }
        // Gravedad: Tierra da a los Volador; lo que se eleva falla; todos aciertan más.
        run {
            val ground = hurting.filter { it.type.key == "ground" }
            val banned = all.filter { it.move.key in BattleCond.GRAVITY_BANNED }
            val parts = listOfNotNull(
                ground.takeIf { it.isNotEmpty() }?.let { "${names(it)} ${verb(it, "da", "dan")} a los de tipo Volador" },
                banned.takeIf { it.isNotEmpty() }?.let { "${names(it)} no se ${verb(it, "puede", "pueden")} usar" },
            )
            if (parts.isNotEmpty()) add(BattleCond.GRAVITY, "Gravedad", (parts + "todo acierta más (×5/3)").joinToString(" · "))
        }
        // Profecía o Rastreo (suyo): Normal y Lucha dan a los Fantasma.
        all.firstOrNull { it.move.key in BattleCond.NEEDS_MOVE.getValue(BattleCond.FORESIGHT) }?.let { f ->
            val hit = hurting.filter { it.type.key == "normal" || it.type.key == "fighting" }
            if (hit.isNotEmpty() && c.ability != SCRAPPY) {
                add(BattleCond.FORESIGHT, "Tras ${f.move.name}", "${names(hit)} ${verb(hit, "da", "dan")} a los de tipo Fantasma")
            }
        }
        // Gran Ojo (suyo): Psíquico da a los Siniestro.
        all.firstOrNull { it.move.key == "miracle-eye" }?.let { f ->
            val hit = hurting.filter { it.type.key == "psychic" }
            if (hit.isNotEmpty()) add(BattleCond.MIRACLE_EYE, "Tras ${f.move.name}", "${names(hit)} ${verb(hit, "da", "dan")} a los de tipo Siniestro")
        }
        // Carga (suya): el siguiente eléctrico, el doble.
        all.firstOrNull { it.move.key == "charge" }?.let { f ->
            val hit = hurting.filter { it.type.key == "electric" }
            if (hit.isNotEmpty()) add(BattleCond.CHARGE, "Tras ${f.move.name}", "${names(hit)} ×2 (el siguiente)")
        }
        // Las pantallas del rival.
        if (c.ability != "infiltrator") {
            val doubles = if (gen >= 3) " (en dobles, ×⅔)" else ""
            val phys = physical.filter { it.move.key != "brick-break" }
            if (phys.isNotEmpty()) {
                val bb = all.firstOrNull { it.move.key == "brick-break" }?.let { "; ${it.move.name} lo rompe antes" } ?: ""
                add(BattleCond.REFLECT, "Reflejo del rival", "los físicos ×½$doubles$bb")
            }
            if (special.isNotEmpty()) add(BattleCond.LIGHT_SCREEN, "Pantalla de Luz del rival", "los especiales ×½$doubles")
        }

        val atk = c.atkStage.takeIf { physical.isNotEmpty() }
        val spa = c.spaStage.takeIf { special.isNotEmpty() }
        val active = buildList {
            if (current != null) {
                val e = weathers.firstOrNull { it.first == current }?.second.orEmpty()
                val from = fromAbility?.let { " (${c.abilityName})" } ?: ""
                add("${current.label}$from: " + e.ifEmpty { "no cambia nada de sus ataques" })
            }
            conds.filter { it.on }.forEach { add("${it.label}: ${it.effect}") }
            if (atk != null && atk != 0) add("Ataque ${Stages.label(atk)}: los físicos ${timesShort(Stages.times(atk, gen))}")
            if (spa != null && spa != 0) add("At. Esp. ${Stages.label(spa)}: los especiales ${timesShort(Stages.times(spa, gen))}")
        }
        return BattleSetup(
            weathers = weathers.map { (w, e) -> w to e },
            weather = current,
            weatherFrom = fromAbility?.let { c.abilityName },
            weatherBlocked = if (blocked && gen >= 2) c.abilityName else null,
            conds = conds,
            atkStage = atk,
            spaStage = spa,
            active = active,
        )
    }

    /**
     * Su Velocidad en combate (Showdown): Pañuelo Elección ×1,5 (Gen 4+); Bola
     * Férrea y los objetos recios ×0,5 (Gen 4+); Brazal Firme ×0,5 (Gen 3+);
     * Nado Rápido con lluvia, Clorofila con sol, Ímpetu Arena con arena ×2.
     */
    private fun speedOf(c: Ctx, item: ItemJson?): Pair<Int, List<String>> {
        var x = c.stats.getOrElse(5) { 0 }.toDouble()
        val notes = ArrayList<String>()
        val k = item?.k
        val itemTimes = when {
            k == "choice-scarf" && c.gen >= 4 -> 1.5
            k == "iron-ball" && c.gen >= 4 -> 0.5
            k == "macho-brace" && c.gen >= 3 -> 0.5
            k != null && k in POWER_ITEMS && c.gen >= 4 -> 0.5
            else -> null
        }
        if (itemTimes != null) {
            x *= itemTimes
            notes += "${timesShort(itemTimes)} ${item!!.n}"
        }
        val w = SPEED_WEATHER[c.ability]
        if (w != null && w == c.weather) {
            x *= 2
            notes += "×2 ${c.abilityName} (${w.label.lowercase()})"
        }
        return x.toInt() to notes
    }

    private val POWER_ITEMS = setOf("power-weight", "power-bracer", "power-belt", "power-lens", "power-band", "power-anklet")

    private fun timesShort(x: Double): String = when {
        abs(x - 0.5) < 1e-9 -> "×½"
        abs(x - 2.0 / 3) < 1e-9 -> "×⅔"
        abs(x - 1.0 / 3) < 1e-9 -> "×⅓"
        abs(x - 0.25) < 1e-9 -> "×¼"
        else -> "×${decimal(x)}"
    }

    private class Ctx(
        val dex: Dex,
        val gen: Int,
        val mon: Mon,
        val build: Build,
        /** La clave de la habilidad, si en esta generación hace algo. */
        val ability: String?,
        val abilityName: String,
        /** El objeto, si hace algo (si es de otro, null). */
        val item: ItemJson?,
        /** El objeto que lleva, haga algo o no (para Lanzamiento, Acróbata...). */
        val heldItem: ItemJson?,
        val stats: List<Int>,
        val statFactor: Boolean,
        val situational: Boolean,
        /** Los Pokémon de aquí (para las medias: peso, velocidad). */
        val field: List<Mon>,
        /** El clima que cuenta (null: ninguno). */
        val weather: Weather? = null,
        /** Lo demás del combate que cuenta. */
        val conds: Set<BattleCond> = emptySet(),
    ) {
        val atkStage: Int get() = build.atkStage.coerceIn(-Stages.MAX, Stages.MAX)
        val spaStage: Int get() = build.spaStage.coerceIn(-Stages.MAX, Stages.MAX)
    }

    /** Un ataque del build: tipo, categoría, potencia y lo que la multiplica. */
    fun attack(move: Move, b: Build, mon: Mon, dex: Dex, statFactor: Boolean = false, field: List<Mon> = emptyList()): BuildAttack =
        of(b.copy(moves = listOf(move.id, null, null, null), cases = List(4) { null }), mon, dex, statFactor, field, enablers = b.moves).attacks[0]!!

    private fun attack(m: Move, c: Ctx, caseKey: String?): BuildAttack {
        val notes = ArrayList<String>()
        var type = m.type
        var basePower = m.power
        var kind = when {
            m.category == MoveCategory.STATUS -> AttackKind.STATUS
            MoveTrait.OHKO in m.traits -> AttackKind.OHKO
            m.fixedKind != null -> AttackKind.FIXED
            else -> AttackKind.POWER
        }
        val held = c.heldItem

        // Lo que depende del build: tipo y potencia.
        when (m.key) {
            "hidden-power" -> if (c.gen >= 2) {
                val (t, p) = if (c.gen == 2) HiddenPower.ofDv(15, 15, 15, 15) else HiddenPower.of(c.build.ivs)
                type = c.dex.type(t)
                basePower = p
                notes += if (c.gen == 2) "Tipo y potencia con DV 15 en todo" else "Tipo y potencia según sus IV"
            }
            "return" -> {
                basePower = 102
                notes += "Con la amistad al máximo (con menos, menos potencia)"
            }
            "frustration" -> {
                basePower = 102
                notes += "Con la amistad al mínimo (con más, menos potencia)"
            }
            "fling" -> {
                val f = held?.fling
                if (f == null) {
                    kind = AttackKind.FAILS
                    notes += if (held == null) "Sin objeto, falla" else "No puede lanzar ${held.n}: falla"
                } else {
                    basePower = f
                    notes += "Lanza ${held.n} (potencia $f) y se queda sin él"
                }
            }
            "natural-gift" -> {
                val ng = held?.naturalGift
                if (ng == null) {
                    kind = AttackKind.FAILS
                    notes += "Sin una baya, falla"
                } else {
                    basePower = ng.first
                    type = c.dex.type(ng.second)
                    notes += "Con ${held.n}: ${type.name}, ${ng.first} (se la come)"
                }
            }
            "judgment" -> held?.plate?.let {
                type = c.dex.type(it)
                notes += "Del tipo de su tabla (${held.n})"
            }
            "techno-blast" -> held?.drive?.let {
                type = c.dex.type(it)
                notes += "Del tipo de su disco (${held.n})"
            }
            "triple-kick" -> {
                basePower = 60
                notes += "Tres patadas, de 10, 20 y 30 (si aciertan todas)"
            }
        }
        if (kind == AttackKind.POWER && basePower == null) kind = AttackKind.VARIABLE
        // Con Gravedad, lo que se eleva no se puede usar.
        if (BattleCond.GRAVITY in c.conds && m.key in BattleCond.GRAVITY_BANNED) {
            kind = AttackKind.FAILS
            notes += "Con Gravedad no se puede usar"
        }

        // Normalidad (Gen 4-5): todo pasa a Normal, menos Forcejeo.
        if (c.ability == NORMALIZE && m.key != "struggle" && kind != AttackKind.STATUS) type = c.dex.type("normal")

        fun categoryOf(t: PokeType): MoveCategory = when {
            m.category == MoveCategory.BY_TYPE -> categoryByType(t)
            else -> m.category
        }
        val category = categoryOf(type)

        // Golpes.
        var hits = 1.0
        m.hits?.let { r ->
            if (m.key == "triple-kick") return@let
            if (r.first == r.last) {
                hits = r.first.toDouble()
                notes += "Golpea ${r.first} veces"
            } else if (c.ability == SKILL_LINK) {
                hits = r.last.toDouble()
                notes += "Siempre ${r.last} golpes (${c.abilityName})"
            } else {
                // De 2 a 5: 3/8, 3/8, 1/8, 1/8 hasta la Gen 4; 35, 35, 15, 15 % desde la 5.
                hits = if (r.first == 2 && r.last == 5) (if (c.gen >= 5) 3.1 else 3.0) else (r.first + r.last) / 2.0
                notes += "De ${r.first} a ${r.last} golpes: ${decimal(hits)} de media"
            }
        }

        val damaging = kind == AttackKind.POWER || kind == AttackKind.VARIABLE

        /** Todo lo que multiplica la potencia de un ataque de tipo [t] y categoría [cat] con potencia [bp] (con el clima [w]). */
        fun factorsFor(t: PokeType, cat: MoveCategory, bp: Int?, w: Weather? = c.weather): Triple<List<Factor>, Factor?, Factor?> {
            val factors = ArrayList<Factor>()
            var superFactor: Factor? = null
            var resistedFactor: Factor? = null
            if (!damaging) return Triple(factors, null, null)
            // STAB (con Predicción, Castform es del tipo del clima: sol, lluvia o granizo).
            val ownTypes = if (c.ability == "forecast" && w != null && w != Weather.SAND) listOf(w.ballType) else c.mon.types.map { it.key }
            if (!m.typeless && t.key in ownTypes) {
                factors += if (c.ability == ADAPTABILITY) Factor("STAB (${c.abilityName})", 2.0) else Factor("STAB", 1.5)
            }
            // Habilidad.
            when (c.ability) {
                TECHNICIAN -> if (m.key != "struggle" && bp != null && bp <= 60) factors += Factor(c.abilityName, 1.5)
                IRON_FIST -> if (MoveTrait.PUNCH in m.traits) factors += Factor(c.abilityName, 1.2)
                RECKLESS -> if (m.recoil != null || m.key in MoveFeature.CRASH) factors += Factor(c.abilityName, 1.2)
                SHEER_FORCE -> if (m.secondary) factors += Factor("${c.abilityName} (sin el efecto)", 1.3)
                HUSTLE -> if (cat == MoveCategory.PHYSICAL) factors += Factor("${c.abilityName} (precisión ×0,8)", 1.5)
                in ATTACK_X2 -> if (cat == MoveCategory.PHYSICAL) factors += Factor(c.abilityName, 2.0)
                TINTED_LENS -> resistedFactor = Factor(c.abilityName, 2.0)
            }
            if (c.situational && c.ability != null) {
                situationalFactor(c.ability, t, cat)?.let { factors += Factor("${c.abilityName} (a veces)", it) }
            }
            // Habilidades con el clima.
            when {
                c.ability == "solar-power" && w == Weather.SUN && cat == MoveCategory.SPECIAL -> factors += Factor(c.abilityName, 1.5)
                c.ability == "flower-gift" && w == Weather.SUN && cat == MoveCategory.PHYSICAL && c.mon.number == CHERRIM ->
                    factors += Factor(c.abilityName, 1.5)
                c.ability == "sand-force" && w == Weather.SAND && t.key in setOf("rock", "ground", "steel") -> factors += Factor(c.abilityName, 1.3)
            }
            // El clima: Agua y Fuego.
            when {
                w == Weather.RAIN && t.key == "water" || w == Weather.SUN && t.key == "fire" -> factors += Factor(w!!.label, 1.5)
                w == Weather.RAIN && t.key == "fire" || w == Weather.SUN && t.key == "water" -> factors += Factor(w!!.label, 0.5)
            }
            // Carga: el siguiente eléctrico, el doble.
            if (BattleCond.CHARGE in c.conds && t.key == "electric") factors += Factor("Carga", 2.0)
            // Sus subidas (Juego Sucio va con el Ataque del rival).
            if (cat == MoveCategory.PHYSICAL && c.atkStage != 0 && m.key != "foul-play") {
                factors += Factor("Ataque ${Stages.label(c.atkStage)}", Stages.times(c.atkStage, c.gen))
            }
            if (cat == MoveCategory.SPECIAL && c.spaStage != 0) {
                factors += Factor("At. Esp. ${Stages.label(c.spaStage)}", Stages.times(c.spaStage, c.gen))
            }
            // Las pantallas del rival: Demolición las rompe antes (Gen 3+); Allanamiento las salta (Gen 5).
            if (c.ability != "infiltrator") {
                if (BattleCond.REFLECT in c.conds && cat == MoveCategory.PHYSICAL && m.key != "brick-break") {
                    factors += Factor("Reflejo del rival", 0.5)
                }
                if (BattleCond.LIGHT_SCREEN in c.conds && cat == MoveCategory.SPECIAL) {
                    factors += Factor("Pantalla de Luz del rival", 0.5)
                }
            }
            // Objeto.
            c.item?.let { item ->
                for (p in item.power) {
                    if (c.gen !in p) continue
                    val x = p.times / 100.0
                    when (p.kind) {
                        "type" -> if (t.key == p.arg) factors += Factor(item.n, x)
                        "gem" -> if (t.key == p.arg) factors += Factor("${item.n} (se gasta)", x)
                        "phys", "atk" -> if (cat == MoveCategory.PHYSICAL) factors += Factor(item.n, x)
                        "spec", "spa" -> if (cat == MoveCategory.SPECIAL) factors += Factor(item.n, x)
                        "all", "dmg" -> factors += Factor(item.n, x)
                        "se" -> superFactor = Factor(item.n, x)
                    }
                }
            }
            // Acróbata (Gen 5): sin objeto, el doble (la Gema Voladora se gasta antes de golpear).
            if (m.key == "acrobatics") {
                val gemFirst = held?.power?.any { it.kind == "gem" && it.arg == t.key && c.gen in it } == true
                if (held == null || gemFirst) {
                    factors += Factor(if (held == null) "Sin objeto" else "Sin objeto (tras gastar la gema)", 2.0)
                }
            }
            // Ataque o Ataque Especial (si se pide): frente al más alto de los dos. Lo dice también
            // cuando es el más alto (×1), para que se vea que se cuenta.
            if (c.statFactor) {
                val atk = c.stats[1]
                val spa = c.stats[3]
                val top = maxOf(atk, spa)
                val mine = if (cat == MoveCategory.PHYSICAL) atk else spa
                val (name, other) = if (cat == MoveCategory.PHYSICAL) "Ataque" to "At. Esp. $spa" else "At. Esp." to "Ataque $atk"
                if (top > 0) {
                    factors += if (mine >= top) Factor("$name $mine, el más alto", 1.0)
                    else Factor("$name $mine / $other", mine.toDouble() / top)
                }
            }
            return Triple(factors, superFactor, resistedFactor)
        }

        val (factors, superFactor, resistedFactor) = factorsFor(type, category, basePower)
        val times = factors.fold(hits) { acc, f -> acc * f.times }
        fun timesFor(t: PokeType, bp: Int?, w: Weather?): Double =
            factorsFor(t, categoryOf(t), bp, w).first.fold(hits) { acc, f -> acc * f.times }

        // La potencia que no es una sola: un criterio para cada grupo de casos.
        val v = if (damaging) variants(m, c, type, basePower, held, ::timesFor) else null
        v?.notes?.let { notes += it }
        if (v != null && c.ability == TECHNICIAN && (v.main == null || v.main.approx || v.extra.isNotEmpty())) {
            notes += "${c.abilityName}: ×1,5 cuando la potencia es 60 o menos (ya contado en cada cifra)"
        }

        // De qué depende (lo que no se trata aparte).
        if (v == null && m.key !in RESOLVED && m.powerCases.isNotEmpty()) {
            val cases = m.powerCases.joinToString(", ") { it.label }
            notes += if (kind == AttackKind.VARIABLE) "Su potencia depende de $cases" else "Puede cambiar según $cases"
        }
        when (kind) {
            AttackKind.FIXED -> notes += when (m.fixedKind) {
                FixedDamage.LEVEL -> "Quita tantos PS como su nivel (${c.build.level})"
                FixedDamage.FIXED -> "Quita siempre ${m.fixedDamage} PS"
                else -> m.fixedKind?.label ?: ""
            }
            AttackKind.OHKO -> notes += "Fulminante: si acierta, debilita"
            else -> {}
        }
        if (m.typeless && kind != AttackKind.STATUS) notes += "Sin tipo: ×1 contra todo"
        if (c.ability == SCRAPPY && (type.key == "normal" || type.key == "fighting")) notes += "Da a los Fantasma (${c.abilityName})"
        // La precisión con el clima (Showdown): Trueno y Vendaval, con lluvia no fallan y con sol, 50 %; Ventisca, con granizo (Gen 4+).
        when {
            m.key == "thunder" || m.key == "hurricane" -> when (c.weather) {
                Weather.RAIN -> notes += "Con lluvia, no falla"
                Weather.SUN -> notes += "Con sol, precisión 50 %"
                else -> {}
            }
            m.key == "blizzard" && c.gen >= 4 && c.weather == Weather.HAIL -> notes += "Con granizo, no falla"
        }

        // El caso elegido (o el de primeras); si golpea con otro tipo (Meteorobola con sol), todo con ese tipo.
        // Los de Meteorobola son el clima: el del build.
        val options = v?.options.orEmpty()
        val weatherCases = m.key == "weather-ball" && options.isNotEmpty()
        val key = if (weatherCases) c.weather?.ballType ?: "none" else caseKey
        val chosen = options.firstOrNull { it.key == key } ?: options.firstOrNull { it.key == v?.defaultKey }
        val finalType = chosen?.type ?: type
        val finalCategory = if (chosen?.type != null) categoryOf(finalType) else category
        val (finalFactors, finalSuper, finalResisted) =
            if (chosen?.type != null) factorsFor(finalType, finalCategory, chosen.power.toInt()) else Triple(factors, superFactor, resistedFactor)
        val main = when {
            options.isNotEmpty() -> chosen?.let { PowerLine(null, it.power, it.times, it.approx, it.type) }
            v != null -> v.main
            damaging && basePower != null -> PowerLine(null, basePower.toDouble(), times)
            else -> null
        }
        return BuildAttack(
            move = m,
            type = finalType,
            category = finalCategory,
            kind = kind,
            basePower = basePower,
            hits = hits,
            factors = finalFactors,
            superFactor = finalSuper,
            resistedFactor = finalResisted,
            notes = notes,
            pierces = piercing(c, finalType),
            sandRock = damaging && c.weather == Weather.SAND && c.gen >= 4 && finalCategory == MoveCategory.SPECIAL && m.key !in VS_DEFENSE,
            main = main,
            extra = v?.extra.orEmpty(),
            spread = v?.spread.orEmpty(),
            spreadTitle = v?.title,
            options = options,
            chosen = chosen?.key,
            weatherCases = weatherCases,
            hitsDefense = finalCategory == MoveCategory.PHYSICAL || m.key in VS_DEFENSE,
            sandstorm = c.weather == Weather.SAND && c.gen >= 4,
        )
    }

    /** A qué tipos da aunque sean inmunes: Intrépido o Profecía (Normal y Lucha → Fantasma), Gravedad (Tierra → Volador), Gran Ojo (Psíquico → Siniestro). */
    private fun piercing(c: Ctx, t: PokeType): Set<String> = buildSet {
        val normalOrFighting = t.key == "normal" || t.key == "fighting"
        if (normalOrFighting && (c.ability == SCRAPPY || BattleCond.FORESIGHT in c.conds)) add("ghost")
        if (t.key == "ground" && BattleCond.GRAVITY in c.conds) add("flying")
        if (t.key == "psychic" && BattleCond.MIRACLE_EYE in c.conds) add("dark")
    }

    /** Lo que sale de un ataque de potencia no fija: la línea principal, otras, los casos y notas. */
    private class Variants(
        val main: PowerLine?,
        val extra: List<PowerLine> = emptyList(),
        val spread: List<PowerShare> = emptyList(),
        val title: String? = null,
        val notes: List<String> = emptyList(),
        /** Los casos que se eligen (0.17.2) y el de primeras (null: ninguno). */
        val options: List<PowerOption> = emptyList(),
        val defaultKey: String? = null,
    )

    /** La clave del caso "la media" (contra los de aquí, o del azar). */
    const val MEAN = "media"

    /**
     * Un criterio para cada grupo de casos (fórmulas de Showdown, por
     * generación): por el peso o la velocidad del rival, la media contra los
     * Pokémon de aquí y cuántos caen en cada caso; por los PS, la tabla; si
     * se dobla con algo (un estado, el turno...), las dos líneas; si sube al
     * repetirlo, la primera vez y a tope; si es al azar, la media y cada caso.
     * null: no es de estos (se queda como está).
     */
    private fun variants(
        m: Move,
        c: Ctx,
        type: PokeType,
        basePower: Int?,
        held: ItemJson?,
        timesIn: (PokeType, Int?, Weather?) -> Double,
    ): Variants? {
        val gen = c.gen
        val field = c.field
        // Con el clima de ahora (Meteorobola mira cada uno).
        fun timesFor(t: PokeType, bp: Int?): Double = timesIn(t, bp, c.weather)
        // Cada cifra con lo que la multiplica a esa potencia (Experto, solo hasta 60).
        fun line(label: String?, power: Number) = PowerLine(label, power.toDouble(), timesFor(type, power.toInt()))
        // Una media: de cada potencia ya multiplicada, para que Experto cuente solo donde toca.
        fun meanLine(powers: List<Int>): PowerLine {
            val plain = timesFor(type, Int.MAX_VALUE)
            val avg = powers.map { p -> p * timesFor(type, p) }.average()
            return PowerLine(null, if (plain > 0) avg / plain else 0.0, plain, approx = true)
        }
        // Los casos que se eligen: uno por potencia (con qué parte de los de aquí cae ahí) y la media.
        fun opt(key: String, label: String, power: Int, share: Double? = null) =
            PowerOption(key, label, power.toDouble(), timesFor(type, power), share = share)
        fun meanOpt(powers: List<Int>, label: String): PowerOption {
            val l = meanLine(powers)
            return PowerOption(MEAN, label, l.power, l.times, approx = true)
        }
        fun shareOf(powers: List<Int>, p: Int): Double? = if (powers.isEmpty()) null else powers.count { it == p }.toDouble() / powers.size
        /** Lo normal y el doble (Vendetta atacando segundo, Fachada con un estado...): de primeras, lo normal. */
        fun doubled(normal: String, label: String) = basePower?.let {
            Variants(
                line(null, it), listOf(line(label, it * 2)),
                options = listOf(opt("x1", normal, it), opt("x2", label, it * 2)), defaultKey = "x1",
            )
        }
        fun pct(x: Double): String = "${decimal(x)} %"
        fun shares(powers: List<Int>, label: (Int) -> String): List<PowerShare> =
            powers.groupingBy { it }.eachCount().toSortedMap()
                .map { (p, n) -> PowerShare("$p", label(p), n.toDouble() / powers.size) }
        val here = "los ${field.size} Pokémon de aquí"

        return when (m.key) {
            // Peso del rival.
            "low-kick", "grass-knot" -> {
                if (basePower != null) return null // Patada Baja, 50 en la Gen 1-2
                val powers = field.map { weightPower(it.weight) }
                Variants(
                    main = if (powers.isEmpty()) null else meanLine(powers),
                    spread = shares(powers) { p -> WEIGHT_LABEL.getValue(p) },
                    title = "Según el peso del rival" + if (powers.isEmpty()) "" else " · el %, cuántos de $here",
                    options = listOfNotNull(powers.takeIf { it.isNotEmpty() }?.let { meanOpt(it, "Media de los de aquí") }) +
                        WEIGHT_LABEL.keys.sorted().map { p -> opt("$p", WEIGHT_LABEL.getValue(p), p, shareOf(powers, p)) },
                    defaultKey = if (powers.isEmpty()) null else MEAN,
                )
            }
            // Peso de los dos.
            "heavy-slam", "heat-crash" -> {
                val mine = c.mon.weight
                val powers = field.map { ratioPower(mine, it.weight) }
                Variants(
                    main = if (powers.isEmpty()) null else meanLine(powers),
                    spread = shares(powers) { p -> RATIO_LABEL.getValue(p) },
                    title = "Según lo que pesa (${decimal(mine / 10.0)} kg) frente al rival" + if (powers.isEmpty()) "" else " · el %, cuántos de $here",
                    options = listOfNotNull(powers.takeIf { it.isNotEmpty() }?.let { meanOpt(it, "Media de los de aquí") }) +
                        RATIO_LABEL.keys.sorted().map { p -> opt("$p", RATIO_LABEL.getValue(p), p, shareOf(powers, p)) },
                    defaultKey = if (powers.isEmpty()) null else MEAN,
                )
            }
            // Velocidad: la suya de verdad frente a la de los rivales al mismo nivel (IV 31, sin EV ni naturaleza).
            "gyro-ball", "electro-ball" -> {
                if (field.isEmpty()) return null
                val mine = c.stats[5]
                val gyro = m.key == "gyro-ball"
                val powers = field.map { t ->
                    val theirs = StatCalc.stat(5, t.speed, Build.MAX_IV, 0, c.build.level, null)
                    if (gyro) minOf(150, 25 * theirs / maxOf(1, mine) + 1)
                    else listOf(40, 60, 80, 120, 150)[minOf(mine / maxOf(1, theirs), 4)]
                }
                val spread = if (gyro) {
                    GYRO_RANGES.map { (r, label) ->
                        PowerShare(label, if (r.first == 150) "la más alta" else "", powers.count { it in r }.toDouble() / powers.size)
                    }.filter { (it.share ?: 0.0) > 0 }
                } else {
                    shares(powers) { p -> ELECTRO_LABEL.getValue(p) }
                }
                val options = if (gyro) {
                    // 25 × la del rival / la suya + 1, hasta 150.
                    listOf(0.5 to "Rival la mitad de rápido", 1.0 to "Rival igual de rápido", 2.0 to "Rival el doble de rápido",
                        3.0 to "Rival 3 veces más rápido", 4.0 to "Rival 4 veces más rápido", 6.0 to "Rival 6 veces más rápido o más")
                        .map { (r, label) -> opt("r$r", label, minOf(150, (25 * r).toInt() + 1)) }
                } else {
                    ELECTRO_LABEL.keys.sorted().map { p -> opt("$p", ELECTRO_LABEL.getValue(p), p, shareOf(powers, p)) }
                }
                Variants(
                    main = meanLine(powers),
                    spread = spread,
                    title = "Según la velocidad: la suya (${mine}) frente a la de $here, a nivel ${c.build.level} " +
                        "con IV 31, sin EV ni naturaleza",
                    options = listOf(meanOpt(powers, "Media de los de aquí")) + options,
                    defaultKey = MEAN,
                )
            }
            // Sus PS.
            "flail", "reversal" -> {
                val k = if (gen == 4) 64 else 48
                val cuts = if (gen == 4) listOf(2, 6, 13, 22, 43) else listOf(2, 5, 10, 17, 33)
                val powers = listOf(200, 150, 100, 80, 40)
                val spread = cuts.mapIndexed { i, cut -> PowerShare("${powers[i]}", "PS por debajo del ${pct(cut * 100.0 / k)}") } +
                    PowerShare("20", "el resto")
                Variants(
                    main = null,
                    extra = listOf(line("Con menos del ${pct(cuts[0] * 100.0 / k)} de PS", 200)),
                    spread = spread,
                    title = "Según los PS que le quedan: toca con cuántos para contarlo",
                    options = cuts.mapIndexed { i, cut -> opt("${powers[i]}", "PS por debajo del ${pct(cut * 100.0 / k)}", powers[i]) } +
                        opt("20", "Más PS", 20),
                )
            }
            "eruption", "water-spout" -> Variants(
                main = line(null, 150),
                extra = listOf(line("Con la mitad de PS", 75)),
                spread = listOf(100, 75, 50, 25).map { p -> PowerShare("${150 * p / 100}", "con el $p % de PS") },
                title = "Baja a la vez que sus PS",
                options = listOf(100, 75, 50, 25).map { p -> opt("$p", if (p == 100) "PS a tope" else "Con el $p % de PS", 150 * p / 100) },
                defaultKey = "100",
            )
            // PS del rival.
            "crush-grip", "wring-out" -> {
                val full = if (gen == 4) 121 else 120
                fun at(p: Int) = if (gen == 4) 120 * p / 100 + 1 else 120 * p / 100
                Variants(
                    main = line(null, full),
                    extra = listOf(line("Con el rival a la mitad de PS", at(50))),
                    spread = listOf(100, 75, 50, 25).map { p -> PowerShare("${at(p)}", "rival con el $p % de PS") },
                    title = "Según los PS que le quedan al rival",
                    options = listOf(100, 75, 50, 25).map { p -> opt("$p", if (p == 100) "Rival a tope" else "Rival con el $p % de PS", at(p)) },
                    defaultKey = "100",
                )
            }
            "brine" -> doubled("Rival con más de la mitad de PS", "Rival con la mitad de PS o menos")
            // Se dobla con un estado.
            "facade" -> if (gen >= 3) {
                doubled("Sin problema de estado", "Quemado, envenenado o paralizado")?.let {
                    Variants(it.main, it.extra, notes = listOf("Quemado, el daño sigue bajando a la mitad (salvo con Agallas)"),
                        options = it.options, defaultKey = it.defaultKey)
                }
            } else null
            "hex" -> doubled("Rival sin problema de estado", "Rival con un problema de estado")
            "venoshock" -> doubled("Rival sin envenenar", "Rival envenenado")
            "smelling-salts" -> doubled("Rival sin parálisis", "Rival paralizado (y lo cura)")
            "wake-up-slap" -> doubled("Rival despierto", "Rival dormido (y lo despierta)")
            // Se dobla según el turno.
            "payback" -> doubled("Ataca antes que el rival", if (gen >= 5) "Ataca después del rival (y no acaba de entrar)" else "Ataca después del rival")
            "revenge", "avalanche" -> doubled("Sin daño del rival antes", "El rival le ha dado antes en el turno")
            "assurance" -> doubled("Rival sin daño en el turno", "El rival ya ha recibido daño en el turno")
            "retaliate" -> doubled("Normal", "Se debilitó uno de su equipo el turno anterior")
            "pursuit" -> doubled("Normal", "Contra el rival que se retira")
            // Sube al repetirlo.
            "rollout", "ice-ball" -> Variants(
                main = line(null, 30),
                extra = listOf(line("5.º turno seguido", 480)),
                spread = listOf(30, 60, 120, 240, 480).mapIndexed { i, p -> PowerShare("$p", "${i + 1}.º turno") },
                title = "Sigue 5 turnos y dobla cada vez (con Rizo Defensa antes, el doble)",
                options = listOf(30, 60, 120, 240, 480).mapIndexed { i, p -> opt("${i + 1}", "${i + 1}.º turno", p) },
                defaultKey = "1",
            )
            "fury-cutter" -> {
                val seq = if (gen >= 5) listOf(20, 40, 80, 160) else listOf(10, 20, 40, 80, 160)
                Variants(
                    main = line(null, seq.first()),
                    extra = listOf(line("A tope (${seq.size}.ª vez seguida)", 160)),
                    spread = seq.mapIndexed { i, p -> PowerShare("$p", "${i + 1}.ª vez seguida") },
                    title = "Dobla cada vez que acierta seguido, hasta 160",
                    options = seq.mapIndexed { i, p -> opt("${i + 1}", "${i + 1}.ª vez seguida", p) },
                    defaultKey = "1",
                )
            }
            "echoed-voice" -> Variants(
                main = line(null, 40),
                extra = listOf(line("5.º turno seguido", 200)),
                spread = listOf(40, 80, 120, 160, 200).mapIndexed { i, p -> PowerShare("$p", "${i + 1}.º turno") },
                title = "+40 cada turno seguido que alguien lo usa, hasta 200",
                options = listOf(40, 80, 120, 160, 200).mapIndexed { i, p -> opt("${i + 1}", "${i + 1}.º turno", p) },
                defaultKey = "1",
            )
            "spit-up" -> Variants(
                main = line(null, 300),
                extra = listOf(line("Con 1 Reserva", 100)),
                spread = listOf(1, 2, 3).map { n -> PowerShare("${100 * n}", "con $n Reserva${if (n > 1) "s" else ""}") },
                title = "Según las Reservas que lleve (sin ninguna, falla)",
                options = listOf(1, 2, 3).map { n -> opt("$n", "Con $n Reserva${if (n > 1) "s" else ""}", 100 * n) },
                defaultKey = "3",
            )
            "trump-card" -> Variants(
                main = line(null, 40),
                extra = listOf(line("El último PP", 200)),
                spread = listOf(
                    PowerShare("40", "le quedan 4 o más PP"),
                    PowerShare("50", "le quedan 3"),
                    PowerShare("60", "le quedan 2"),
                    PowerShare("80", "le queda 1"),
                    PowerShare("200", "era el último"),
                ),
                title = "Según los PP que le quedan después de usarlo",
                options = listOf(
                    opt("4", "Le quedan 4 PP o más", 40),
                    opt("3", "Le quedan 3", 50),
                    opt("2", "Le quedan 2", 60),
                    opt("1", "Le queda 1", 80),
                    opt("0", "Era el último", 200),
                ),
                defaultKey = "4",
            )
            // Cambios de stats.
            "stored-power" -> Variants(
                main = line(null, 20),
                extra = listOf(line("Con 4 subidas (p. ej., dos Paz Mental)", 100)),
                spread = listOf(1, 2, 3, 4, 6, 8).map { n -> PowerShare("${20 + 20 * n}", "+$n") },
                title = "+20 por cada nivel que tenga subido",
                options = listOf(0, 1, 2, 3, 4, 6, 8, 12).map { n -> opt("$n", if (n == 0) "Sin subidas" else "+$n", 20 + 20 * n) },
                defaultKey = "0",
            )
            "punishment" -> Variants(
                main = line(null, 60),
                extra = listOf(line("Rival con 3 subidas", 120)),
                spread = (1..7).map { n -> PowerShare("${minOf(200, 60 + 20 * n)}", if (n == 7) "+7 o más" else "+$n") },
                title = "+20 por cada nivel que tenga subido el rival, hasta 200",
                options = (0..7).map { n -> opt("$n", if (n == 0) "Rival sin subidas" else if (n == 7) "Rival +7 o más" else "Rival +$n", minOf(200, 60 + 20 * n)) },
                defaultKey = "0",
            )
            // Azar.
            "magnitude" -> {
                val cases = listOf(4 to 10, 5 to 30, 6 to 50, 7 to 70, 8 to 90, 9 to 110, 10 to 150)
                val odds = listOf(5, 10, 20, 30, 20, 10, 5)
                val all = cases.indices.flatMap { i -> List(odds[i]) { cases[i].second } }
                Variants(
                    main = meanLine(all),
                    spread = cases.mapIndexed { i, (mag, p) -> PowerShare("$p", "Magnitud $mag", odds[i] / 100.0) },
                    title = "Al azar · el %, cuántas veces sale cada una (contra quien está bajo tierra, el doble)",
                    options = listOf(meanOpt(all, "Media")) + cases.mapIndexed { i, (mag, p) -> opt("m$mag", "Magnitud $mag", p, odds[i] / 100.0) },
                    defaultKey = MEAN,
                )
            }
            "present" -> Variants(
                main = meanLine(List(4) { 40 } + List(3) { 80 } + List(1) { 120 } + List(2) { 0 }),
                spread = listOf(
                    PowerShare("40", "", 0.4),
                    PowerShare("80", "", 0.3),
                    PowerShare("120", "", 0.1),
                    PowerShare("—", "cura al rival ¼ de sus PS", 0.2),
                ),
                title = "Al azar · la media cuenta las veces que cura al rival (el 20 %)",
                options = listOf(
                    meanOpt(List(4) { 40 } + List(3) { 80 } + List(1) { 120 } + List(2) { 0 }, "Media"),
                    opt("40", "", 40, 0.4),
                    opt("80", "", 80, 0.3),
                    opt("120", "", 120, 0.1),
                ),
                defaultKey = MEAN,
            )
            // Clima: el del build (0.18.3). Meteorobola, cada caso con su clima (elegir uno lo pone).
            "weather-ball" -> if (gen >= 3) {
                val weathers = Weather.entries.filter { gen >= it.since }
                val blocked = c.ability in Weather.BLOCKERS
                if (blocked) {
                    Variants(line(null, 50), notes = listOf("Con ${c.abilityName}, el clima no hace nada: siempre Normal, 50"))
                } else Variants(
                    main = line(null, 50),
                    title = "Según el clima (es el de todo el build: al elegir uno, cambia arriba, en «En combate»)",
                    options = listOf(PowerOption("none", "Sin clima", 50.0, timesIn(type, 50, null))) + weathers.map { w ->
                        val wt = c.dex.type(w.ballType)
                        PowerOption(w.ballType, w.with.replaceFirstChar { it.uppercase() }, 100.0, timesIn(wt, 100, w), type = wt)
                    },
                    defaultKey = "none",
                )
            } else null
            // Rayo Solar: a la mitad con lluvia (Gen 2) o con lluvia, arena o granizo (Gen 3+); con sol, sin cargar.
            "solar-beam" -> if (gen >= 2) {
                val w = c.weather
                val weak = w == Weather.RAIN || (gen >= 3 && (w == Weather.SAND || w == Weather.HAIL))
                Variants(
                    main = line(null, if (weak) 60 else 120),
                    notes = listOf(
                        when {
                            weak -> "${w!!.with.replaceFirstChar { it.uppercase() }}, a la mitad"
                            w == Weather.SUN -> "Con sol, sin cargar un turno"
                            else -> "Carga un turno (con sol, no); " + if (gen >= 3) "con lluvia, arena o granizo, a la mitad" else "con lluvia, a la mitad"
                        },
                    ),
                )
            } else null
            // Acróbata con objeto: sin él, el doble.
            "acrobatics" -> if (held != null && basePower != null) {
                val gemFirst = held.power.any { it.kind == "gem" && it.arg == type.key && gen in it }
                if (gemFirst) null else Variants(
                    line(null, basePower), listOf(line("Sin objeto (o tras gastarlo)", basePower * 2)),
                    options = listOf(opt("item", "Con ${held.n}", basePower), opt("none", "Sin objeto (o tras gastarlo)", basePower * 2)),
                    defaultKey = "item",
                )
            } else null
            // Un golpe por cada uno del equipo.
            "beat-up" -> if (gen >= 5) Variants(
                main = line(null, 5 + c.mon.attack / 10),
                notes = listOf(
                    "Un golpe por cada Pokémon sano de su equipo, de 5 + el Ataque base de cada uno / 10: " +
                        "aquí, el suyo (${5 + c.mon.attack / 10})",
                ),
            ) else null
            else -> null
        } ?: positionNote(m, gen)?.let { note ->
            // Dónde está el rival: lo normal y el doble, para elegir.
            basePower?.let { bp ->
                Variants(
                    line(null, bp),
                    options = listOf(opt("x1", "Normal", bp), opt("x2", note.removePrefix("El doble c").let { "C$it" }, bp * 2)),
                    defaultKey = "x1",
                )
            }
        }
    }

    /** Contra quién se dobla por dónde está (Bulbapedia; por generación, como en los datos). */
    private fun positionNote(m: Move, gen: Int): String? {
        if (PowerCase.POSITION !in m.powerCases) return null
        return when (m.key) {
            "earthquake", "magnitude" -> "El doble contra quien está bajo tierra (Excavar)"
            "surf", "whirlpool" -> "El doble contra quien está bajo el agua (Buceo)"
            "gust", "twister" -> if (gen >= 5) "El doble contra quien está en el aire (Vuelo, Bote, Caída Libre)" else "El doble contra quien está en el aire (Vuelo, Bote)"
            else -> "El doble contra quien ha usado Reducción"
        }
    }

    /** Patada Baja y Hierba Lazo (Gen 3+), por el peso del rival (en hg). */
    fun weightPower(hg: Int): Int = when {
        hg >= 2000 -> 120
        hg >= 1000 -> 100
        hg >= 500 -> 80
        hg >= 250 -> 60
        hg >= 100 -> 40
        else -> 20
    }

    private val WEIGHT_LABEL = mapOf(
        20 to "menos de 10 kg", 40 to "10–24,9 kg", 60 to "25–49,9 kg",
        80 to "50–99,9 kg", 100 to "100–199,9 kg", 120 to "200 kg o más",
    )

    /** Cuerpo Pesado y Golpe Calor (Gen 5): cuántas veces pesa más que el rival. */
    fun ratioPower(mine: Int, theirs: Int): Int = when {
        mine >= theirs * 5 -> 120
        mine >= theirs * 4 -> 100
        mine >= theirs * 3 -> 80
        mine >= theirs * 2 -> 60
        else -> 40
    }

    private val RATIO_LABEL = mapOf(
        120 to "pesa 5 veces más o más", 100 to "4 veces más", 80 to "3 veces más",
        60 to "2 veces más", 40 to "menos del doble",
    )

    private val ELECTRO_LABEL = mapOf(
        150 to "4 veces más rápido o más", 120 to "3 veces más rápido", 80 to "2 veces más rápido",
        60 to "igual o algo más rápido", 40 to "más lento",
    )

    private val GYRO_RANGES = listOf(
        1..25 to "1–25", 26..50 to "26–50", 51..75 to "51–75", 76..100 to "76–100", 101..149 to "101–149", 150..150 to "150",
    )

    /** Los que ya se resuelven con el build (no hace falta decir de qué dependen). */
    private val RESOLVED = setOf(
        "hidden-power", "return", "frustration", "fling", "natural-gift", "acrobatics",
        "weather-ball", "eruption", "water-spout", "facade", "triple-kick", "solar-beam",
    )

    /** Un número con coma y sin decimales de más: 3,1; 1,5; 2. */
    fun decimal(x: Double): String {
        val r = (x * 100).roundToInt()
        return when {
            r % 100 == 0 -> (r / 100).toString()
            r % 10 == 0 -> "${r / 100},${(r % 100) / 10}"
            else -> "${r / 100},${(r % 100).toString().padStart(2, '0')}"
        }
    }
}
