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
 * Un ataque de un build, ya resuelto (suyo, 0.13.0: "visualizar los 4
 * movimientos, qué potencia final tienen según si es superefectivo, normal o
 * poco eficaz, y STAB si aplica, etc."): con qué tipo y categoría golpea, su
 * potencia y todo lo que la multiplica.
 *
 * La "potencia final" es la potencia × golpes × todos los multiplicadores:
 * una medida para comparar (el juego, además, redondea en cada paso).
 */
class BuildAttack(
    val move: Move,
    /** El tipo con el que golpea (Normalidad, Poder Oculto, Sentencia... lo cambian). */
    val type: PokeType,
    val category: MoveCategory,
    val kind: AttackKind,
    /** Su potencia (por golpe), si la tiene. */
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
) {
    /** Cuenta para la cobertura: hace daño y su tipo cambia el daño. */
    val counts: Boolean
        get() = (kind == AttackKind.POWER || kind == AttackKind.VARIABLE) && !move.typeless && type != UNKNOWN_TYPE

    /** La potencia final contra un ×1 (null si no tiene). */
    val power: Double? = if (kind == AttackKind.POWER && basePower != null) {
        factors.fold(basePower * hits) { acc, f -> acc * f.times }
    } else {
        null
    }

    /** Lo que le hace a un Pokémon de estos tipos (×100): Intrépido y lo que no mira las inmunidades, incluidos. */
    fun effectiveness(dex: Dex, gen: Int, defender: List<PokeType>): Int {
        if (move.typeless) return 100
        return defender.fold(100) { acc, d ->
            var e = dex.effectiveness(gen, type, d)
            if (e == 0 && (move.ignoresImmunity || (hitsGhosts && d.key == "ghost"))) e = 100
            acc * e / 100
        }
    }

    /** La potencia final contra quien recibe [times] (×100). */
    fun against(times: Int): Double? {
        val p = power ?: return null
        if (times == 0) return 0.0
        var x = p * times / 100.0
        if (times > 100) superFactor?.let { x *= it.times }
        if (times < 100) resistedFactor?.let { x *= it.times }
        return x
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
    fun of(b: Build, mon: Mon, dex: Dex, statFactor: Boolean): BuildView {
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
        )
        val missing = b.moves.map { id -> id != null && dex.move(id, gen) == null }
        val attacks = b.moves.map { id -> id?.let { dex.move(it, gen) }?.let { attack(it, ctx) } }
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
    )

    /** Un ataque del build: tipo, categoría, potencia y lo que la multiplica. */
    fun attack(move: Move, b: Build, mon: Mon, dex: Dex, statFactor: Boolean = false): BuildAttack =
        of(b.copy(moves = listOf(move.id, null, null, null)), mon, dex, statFactor).attacks[0]!!

    private fun attack(m: Move, c: Ctx): BuildAttack {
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
                notes += if (c.gen == 2) "Con DV 15 en todo: ${type.name}, $p" else "Según sus IV: ${type.name}, $p"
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
            "weather-ball" -> notes += "Con clima, el doble y del tipo del clima"
            "eruption", "water-spout" -> notes += "Con todos sus PS; baja a la vez que ellos"
            "facade" -> if (c.gen >= 3) notes += "Quemado, envenenado o paralizado: el doble"
            "triple-kick" -> {
                basePower = 60
                notes += "Tres patadas, de 10, 20 y 30 (si aciertan todas)"
            }
        }
        if (kind == AttackKind.POWER && basePower == null) kind = AttackKind.VARIABLE

        // Normalidad (Gen 4-5): todo pasa a Normal, menos Forcejeo.
        if (c.ability == NORMALIZE && m.key != "struggle" && kind != AttackKind.STATUS) type = c.dex.type("normal")

        val category = when {
            m.category == MoveCategory.BY_TYPE -> categoryByType(type)
            else -> m.category
        }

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

        // De qué depende (los que no se resuelven aquí).
        if (m.key !in RESOLVED && m.powerCases.isNotEmpty()) {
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

        val factors = ArrayList<Factor>()
        var superFactor: Factor? = null
        var resistedFactor: Factor? = null
        val damaging = kind == AttackKind.POWER || kind == AttackKind.VARIABLE
        if (damaging) {
            // STAB.
            if (!m.typeless && c.mon.types.any { it.key == type.key }) {
                factors += if (c.ability == ADAPTABILITY) Factor("STAB (${c.abilityName})", 2.0) else Factor("STAB", 1.5)
            }
            // Habilidad.
            when (c.ability) {
                TECHNICIAN -> if (m.key != "struggle" && (basePower ?: Int.MAX_VALUE) <= 60) factors += Factor(c.abilityName, 1.5)
                IRON_FIST -> if (MoveTrait.PUNCH in m.traits) factors += Factor(c.abilityName, 1.2)
                RECKLESS -> if (m.recoil != null || m.key in MoveFeature.CRASH) factors += Factor(c.abilityName, 1.2)
                SHEER_FORCE -> if (m.secondary) factors += Factor("${c.abilityName} (sin el efecto)", 1.3)
                HUSTLE -> if (category == MoveCategory.PHYSICAL) factors += Factor("${c.abilityName} (precisión ×0,8)", 1.5)
                in ATTACK_X2 -> if (category == MoveCategory.PHYSICAL) factors += Factor(c.abilityName, 2.0)
                TINTED_LENS -> resistedFactor = Factor(c.abilityName, 2.0)
            }
            if (c.situational && c.ability != null) {
                situationalFactor(c.ability, type, category)?.let { factors += Factor("${c.abilityName} (a veces)", it) }
            }
            // Objeto.
            c.item?.let { item ->
                for (p in item.power) {
                    if (c.gen !in p) continue
                    val x = p.times / 100.0
                    when (p.kind) {
                        "type" -> if (type.key == p.arg) factors += Factor(item.n, x)
                        "gem" -> if (type.key == p.arg) factors += Factor("${item.n} (se gasta)", x)
                        "phys", "atk" -> if (category == MoveCategory.PHYSICAL) factors += Factor(item.n, x)
                        "spec", "spa" -> if (category == MoveCategory.SPECIAL) factors += Factor(item.n, x)
                        "all", "dmg" -> factors += Factor(item.n, x)
                        "se" -> superFactor = Factor(item.n, x)
                    }
                }
            }
            // Acróbata (Gen 5): sin objeto, el doble (la Gema Voladora se gasta antes de golpear).
            if (m.key == "acrobatics") {
                val gemFirst = held?.power?.any { it.kind == "gem" && it.arg == type.key && c.gen in it } == true
                if (held == null || gemFirst) {
                    factors += Factor(if (held == null) "Sin objeto" else "Sin objeto (tras gastar la gema)", 2.0)
                } else {
                    notes += "Sin objeto, el doble"
                }
            }
            // Ataque o Ataque Especial (si se pide): frente al más alto de los dos.
            if (c.statFactor) {
                val atk = c.stats[1]
                val spa = c.stats[3]
                val mine = if (category == MoveCategory.PHYSICAL) atk else spa
                val top = maxOf(atk, spa)
                if (mine < top && top > 0) {
                    val label = if (category == MoveCategory.PHYSICAL) "Ataque $atk / At. Esp. $spa" else "At. Esp. $spa / Ataque $atk"
                    factors += Factor(label, mine.toDouble() / top)
                }
            }
        }
        if (c.ability == SCRAPPY) {
            if (type.key == "normal" || type.key == "fighting") notes += "Da a los Fantasma (${c.abilityName})"
        }
        return BuildAttack(
            move = m,
            type = type,
            category = category,
            kind = kind,
            basePower = basePower,
            hits = hits,
            factors = factors,
            superFactor = superFactor,
            resistedFactor = resistedFactor,
            notes = notes,
            hitsGhosts = c.ability == SCRAPPY && (type.key == "normal" || type.key == "fighting"),
        )
    }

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
