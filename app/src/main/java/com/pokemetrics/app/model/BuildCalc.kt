package com.pokemetrics.app.model

import com.pokemetrics.app.data.ItemJson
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
    /** Intrépido: sus ataques Normal y Lucha dan a los Fantasma. */
    private val hitsGhosts: Boolean,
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

    /** Lo que le hace a un Pokémon de estos tipos (×100): Intrépido y lo que no mira las inmunidades, incluidos. */
    fun effectiveness(dex: Dex, gen: Int, defender: List<PokeType>): Int {
        if (move.typeless) return 100
        return defender.fold(100) { acc, d ->
            var e = dex.effectiveness(gen, type, d)
            if (e == 0 && (move.ignoresImmunity || (hitsGhosts && d.key == "ghost"))) e = 100
            acc * e / 100
        }
    }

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
) {
    /** Los que cuentan para la cobertura. */
    val counting: List<BuildAttack> get() = attacks.filterNotNull().filter { it.counts }

    /** Lo mejor (×100) que le hace a un Pokémon de estos tipos; sin ataques que cuenten, null. */
    fun bestTimes(dex: Dex, defender: List<PokeType>): Int? =
        counting.maxOfOrNull { it.effectiveness(dex, gen, defender) }

    /** El ataque que más le quita (por potencia final) y cuánto; si ninguno tiene potencia, el de más eficacia. */
    fun best(dex: Dex, defender: List<PokeType>): Pair<BuildAttack, Double?>? {
        val withPower = counting.mapNotNull { a -> a.against(a.effectiveness(dex, gen, defender))?.let { a to it } }
        withPower.maxByOrNull { it.second }?.let { return it.first to it.second }
        return counting.maxByOrNull { it.effectiveness(dex, gen, defender) }?.let { it to null }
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
    )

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
            "solar-power" -> "Con sol intenso: ×1,5 a los especiales (y pierde PS cada turno)"
            "sand-force" -> "Con tormenta de arena: ×1,3 a los de tipo Roca, Tierra y Acero"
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
        "flare-boost", "solar-power", "plus", "minus" -> if (cat == MoveCategory.SPECIAL) 1.5 else null
        "flash-fire" -> if (type.key == "fire") 1.5 else null
        "sand-force" -> if (type.key in setOf("rock", "ground", "steel")) 1.3 else null
        "analytic" -> 1.3
        "rivalry" -> 1.25
        "defeatist" -> 0.5
        "slow-start" -> if (cat == MoveCategory.PHYSICAL) 0.5 else null
        else -> null
    }

    /** El build en la generación del Pokémon [mon] (ya resuelto en el contexto). */
    fun of(b: Build, mon: Mon, dex: Dex, statFactor: Boolean, field: List<Mon> = emptyList()): BuildView {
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
        val ctx = Ctx(
            dex = dex,
            gen = gen,
            mon = mon,
            build = b,
            ability = active(abilityKey, gen),
            abilityName = ability?.name.orEmpty(),
            item = item?.takeIf { onlyFor.isEmpty() },
            heldItem = item,
            stats = stats,
            statFactor = statFactor,
            situational = b.situational && situational != null,
            field = field,
        )
        val missing = b.moves.map { id -> id != null && dex.move(id, gen) == null }
        val attacks = b.moves.mapIndexed { slot, id -> id?.let { dex.move(it, gen) }?.let { attack(it, ctx, b.cases.getOrNull(slot)) } }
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
        )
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
    )

    /** Un ataque del build: tipo, categoría, potencia y lo que la multiplica. */
    fun attack(move: Move, b: Build, mon: Mon, dex: Dex, statFactor: Boolean = false, field: List<Mon> = emptyList()): BuildAttack =
        of(b.copy(moves = listOf(move.id, null, null, null), cases = List(4) { null }), mon, dex, statFactor, field).attacks[0]!!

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

        /** Todo lo que multiplica la potencia de un ataque de tipo [t] y categoría [cat] con potencia [bp]. */
        fun factorsFor(t: PokeType, cat: MoveCategory, bp: Int?): Triple<List<Factor>, Factor?, Factor?> {
            val factors = ArrayList<Factor>()
            var superFactor: Factor? = null
            var resistedFactor: Factor? = null
            if (!damaging) return Triple(factors, null, null)
            // STAB.
            if (!m.typeless && c.mon.types.any { it.key == t.key }) {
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
        fun timesFor(t: PokeType, bp: Int?): Double =
            factorsFor(t, categoryOf(t), bp).first.fold(hits) { acc, f -> acc * f.times }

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

        // El caso elegido (o el de primeras); si golpea con otro tipo (Meteorobola con sol), todo con ese tipo.
        val options = v?.options.orEmpty()
        val chosen = options.firstOrNull { it.key == caseKey } ?: options.firstOrNull { it.key == v?.defaultKey }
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
            hitsGhosts = c.ability == SCRAPPY && (finalType.key == "normal" || finalType.key == "fighting"),
            main = main,
            extra = v?.extra.orEmpty(),
            spread = v?.spread.orEmpty(),
            spreadTitle = v?.title,
            options = options,
            chosen = chosen?.key,
        )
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
        timesFor: (PokeType, Int?) -> Double,
    ): Variants? {
        val gen = c.gen
        val field = c.field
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
            // Clima.
            "weather-ball" -> if (gen >= 3) {
                val weathers = listOf("Con sol" to "fire", "Con lluvia" to "water", "Con tormenta de arena" to "rock", "Con granizo" to "ice")
                Variants(
                    main = line(null, 50),
                    extra = weathers.map { (label, t) ->
                        val wt = c.dex.type(t)
                        PowerLine("$label: ${wt.name}", 100.0, timesFor(wt, 100), type = wt)
                    },
                    title = "Según el clima: con uno, potencia 100 y su tipo",
                    options = listOf(opt("none", "Sin clima", 50)) + weathers.map { (label, t) ->
                        val wt = c.dex.type(t)
                        PowerOption(t, label, 100.0, timesFor(wt, 100), type = wt)
                    },
                    defaultKey = "none",
                )
            } else null
            "solar-beam" -> if (gen >= 3) Variants(
                main = line(null, 120),
                extra = listOf(line("Con lluvia, tormenta de arena o granizo", 60)),
                notes = listOf("Con sol, sin cargar un turno"),
                options = listOf(opt("120", "Sin clima o con sol", 120), opt("60", "Con lluvia, tormenta de arena o granizo", 60)),
                defaultKey = "120",
            ) else null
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
        "weather-ball", "eruption", "water-spout", "facade", "triple-kick",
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
