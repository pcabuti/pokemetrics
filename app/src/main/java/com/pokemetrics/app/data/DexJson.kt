package com.pokemetrics.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

// El fichero de datos (assets/pokedex.json), tal cual lo escribe
// tools/build_data.py. Claves cortas para que pese poco. Se lee "a mano" con
// el árbol JSON (sin el plugin del compilador): así se prueba igual fuera de
// Android y R8 no tiene nada que romper.

data class DexJson(
    val v: Int,
    val types: List<TypeJson>,
    val chart: Map<String, List<List<Int>>>,
    val abilities: Map<String, AbilityJson>,
    val eggGroups: Map<String, String>,
    val growth: Map<String, String>,
    val colors: Map<String, String>,
    val games: Map<String, GameJson>,
    val pokemon: List<PokemonJson>,
    val moves: List<MoveJson> = emptyList(),
    val versions: List<VersionJson> = emptyList(),
    /** Conceptos que se explican en las fichas de los movimientos (la parálisis, tocar el suelo...), por clave. */
    val mechanics: Map<String, MechanicJson> = emptyMap(),
    /** Los objetos que se pueden equipar (Gen 2-5), por nombre. */
    val items: List<ItemJson> = emptyList(),
    /** Por juego ("white", "pearl"): todos sus sitios con lo que sale en cada uno (0.16.0). */
    val zones: Map<String, List<ZoneJson>> = emptyMap(),
) {
    companion object {
        fun parse(text: String): DexJson {
            val o = Json.parseToJsonElement(text).jsonObject
            return DexJson(
                v = o.int("v"),
                types = o.array("types").map { val t = it.jsonObject; TypeJson(t.str("k"), t.str("n")) },
                chart = o.obj("chart").mapValues { (_, rows) -> rows.jsonArray.map { it.intList() } },
                abilities = o.obj("abilities").mapValues { (id, a) ->
                    val x = a.jsonObject
                    AbilityJson(
                        id = id.toInt(),
                        n = x.str("n"),
                        g = x.int("g"),
                        k = x.strOrNull("k") ?: "",
                        d = x.strOrNull("d") ?: "",
                        notes = x["notes"]?.let(::notes).orEmpty(),
                        effects = x["ef"]?.jsonObject?.mapValues { it.value.jsonPrimitive.int }.orEmpty(),
                        how = x["how"]?.let(::notes).orEmpty(),
                        field = x["field"]?.let(::notes).orEmpty(),
                        mechanics = x["mk"]?.jsonObject?.mapValues { it.value.jsonPrimitive.int }.orEmpty(),
                    )
                },
                eggGroups = o.obj("eggGroups").strings(),
                growth = o.obj("growth").strings(),
                colors = o.obj("colors").strings(),
                games = o.obj("games").mapValues { (_, g) ->
                    val x = g.jsonObject
                    GameJson(
                        n = x.str("n"),
                        gen = x.int("gen"),
                        dex = x.str("dex"),
                        vg = x.intOr("vg", 0),
                        starters = x["starters"]?.stringList().orEmpty(),
                        fossils = x["fossils"]?.stringList().orEmpty(),
                        moveSources = x["msrc"]?.jsonObject?.entries?.associate { (mid, list) ->
                            mid.toInt() to list.jsonArray.map { el ->
                                val m = el.jsonObject
                                MoveSourceJson(
                                    key = m.str("k"),
                                    where = m.str("w"),
                                    phase = m.str("ph"),
                                    order = m["ord"]?.jsonPrimitive?.intOrNull,
                                )
                            }
                        }.orEmpty(),
                        dayCare = x["daycare"]?.jsonObject?.let { PlaceJson(it.str("w"), it.int("ord")) },
                        fossilWhere = x.strOrNull("fossilWhere"),
                        pair = x.strOrNull("pair"),
                        transfer = x.strOrNull("transfer"),
                        noneNote = x.strOrNull("none"),
                        noneNoteNew = x.strOrNull("none5"),
                        region = x.strOrNull("region"),
                        story = x.strOrNull("story"),
                        singleUseTms = x.bool("tmOnce"),
                        evFix = x["evs"]?.jsonObject?.entries?.associate { (id, ev) -> id.toInt() to ev.intList() }.orEmpty(),
                    )
                },
                pokemon = o.array("pokemon").map { pokemon(it.jsonObject) },
                moves = o["moves"]?.jsonArray?.map { move(it.jsonObject) }.orEmpty(),
                versions = o["versions"]?.jsonArray?.map { el ->
                    val v = el.jsonObject
                    VersionJson(v.int("id"), v.str("n"), v.str("s"), v.int("g"))
                }.orEmpty(),
                mechanics = o["mechanics"]?.jsonObject?.mapValues { (_, m) ->
                    val x = m.jsonObject
                    MechanicJson(x.str("n"), notes(x.getValue("t")))
                }.orEmpty(),
                items = o["items"]?.jsonArray?.map { el ->
                    val x = el.jsonObject
                    ItemJson(
                        k = x.str("k"),
                        n = x.str("n"),
                        gens = x["gs"]?.intList() ?: x.array("g").intList().let { (a, b) -> (a..b).toList() },
                        power = x["pw"]?.jsonArray?.map { p ->
                            val a = p.jsonArray
                            ItemPowerJson(
                                from = a[0].jsonPrimitive.int,
                                to = a[1].jsonPrimitive.int,
                                kind = a[2].jsonPrimitive.content,
                                arg = a[3].jsonPrimitive.contentOrNull,
                                times = a[4].jsonPrimitive.int,
                            )
                        }.orEmpty(),
                        users = x["u"]?.intList().orEmpty(),
                        fling = x["fl"]?.jsonPrimitive?.intOrNull,
                        naturalGift = x["ng"]?.jsonArray?.let { it[0].jsonPrimitive.int to it[1].jsonPrimitive.content },
                        plate = x["pl"]?.jsonPrimitive?.contentOrNull,
                        drive = x["dr"]?.jsonPrimitive?.contentOrNull,
                        berry = x.intOr("b", 0) == 1,
                    )
                }.orEmpty(),
                zones = o["zones"]?.jsonObject?.mapValues { (_, list) -> list.jsonArray.map { zone(it.jsonObject) } }.orEmpty(),
            )
        }

        private fun zone(o: JsonObject) = ZoneJson(
            name = o.str("n"),
            part = o.strOrNull("s"),
            order = o.int("o"),
            safari = o.intOr("safari", 0) == 1,
            note = o.strOrNull("note")?.takeIf { it.isNotEmpty() },
            methods = o.array("ms").map { el ->
                val m = el.jsonObject
                ZoneMethodJson(
                    key = m.str("m"),
                    order = m.int("o"),
                    rows = m.array("r").map { r ->
                        val a = r.jsonArray
                        ZoneRowJson(
                            mon = a[0].jsonPrimitive.int,
                            pct = a[1].jsonPrimitive.int,
                            lo = a[2].jsonPrimitive.int,
                            hi = a[3].jsonPrimitive.int,
                            cond = ZoneCond.parse(a[4].jsonPrimitive.content),
                        )
                    },
                    pools = m["p"]?.jsonArray?.map { p ->
                        val a = p.jsonArray
                        ZonePoolJson(
                            pct = a[0].jsonPrimitive.int,
                            lo = a[1].jsonPrimitive.int,
                            hi = a[2].jsonPrimitive.int,
                            cond = ZoneCond.parse(a[3].jsonPrimitive.content),
                            alts = a[4].jsonArray.map { x ->
                                val alt = x.jsonArray
                                alt[0].jsonPrimitive.int to ZoneCond.parse(alt[1].jsonPrimitive.content)
                            },
                        )
                    }.orEmpty(),
                )
            },
        )

        /** [[desde, hasta, texto], ...] */
        private fun notes(el: JsonElement): List<NoteJson> = el.jsonArray.map { item ->
            val n = item.jsonArray
            NoteJson(n[0].jsonPrimitive.int, n[1].jsonPrimitive.int, n[2].jsonPrimitive.content)
        }

        private fun move(o: JsonObject) = MoveJson(
            id = o.int("id"),
            k = o.str("k"),
            n = o.str("n"),
            g = o.int("g"),
            d = o.str("d"),
            how = o["how"]?.let(::notes).orEmpty(),
            variants = o.array("var").map { el ->
                val v = el.jsonObject
                MoveVariantJson(
                    g = v.array("g").intList(),
                    t = v.str("t"),
                    c = v.str("c"),
                    p = v["p"]?.jsonPrimitive?.intOrNull,
                    a = v["a"]?.jsonPrimitive?.intOrNull,
                    pp = v["pp"]?.jsonPrimitive?.intOrNull,
                    pr = v.intOr("pr", 0),
                    ch = v["ch"]?.jsonPrimitive?.intOrNull,
                    chx = v.intOr("chx", 0) == 1,
                    tg = v.strOrNull("tg"),
                    fx = v["fx"]?.stringList().orEmpty(),
                    // Golpes: un número fijo o [mínimo, máximo].
                    h = v["h"]?.let { h -> (h as? JsonArray)?.intList() ?: h.jsonPrimitive.int.let { listOf(it, it) } },
                    dr = v["dr"]?.intList(),
                    rc = v["rc"]?.intList(),
                    dmg = v["dmg"]?.jsonPrimitive?.content,
                    ef = v["ef"]?.stringList().orEmpty(),
                    vp = v["vp"]?.stringList().orEmpty(),
                    fd = v.strOrNull("fd"),
                    vt = v.intOr("vt", 0) == 1,
                    ii = v.intOr("ii", 0) == 1,
                    nt = v.intOr("nt", 0) == 1,
                    sf = v.intOr("sf", 0) == 1,
                    nb = v["nb"]?.stringList().orEmpty(),
                )
            },
            mt = o["mt"]?.jsonObject?.entries?.associate { (vg, label) -> vg.toInt() to label.jsonPrimitive.content }.orEmpty(),
        )

        private fun pokemon(o: JsonObject) = PokemonJson(
            id = o.int("id"),
            sp = o.int("sp"),
            n = o.str("n"),
            g = o.int("g"),
            ge = o.str("ge"),
            h = o.int("h"),
            w = o.int("w"),
            fk = o.strOrNull("fk"),
            f = o.strOrNull("f"),
            bo = o.bool("bo"),
            variants = o.array("var").map { el ->
                val v = el.jsonObject
                VariantJson(
                    g = v.array("g").intList(),
                    t = v.array("t").stringList(),
                    s = v.array("s").intList(),
                    a = v["a"]?.jsonArray?.map { it.intList() }.orEmpty(),
                    ev = v["ev"]?.intList(),
                )
            },
            dx = o["dx"]?.jsonObject?.mapValues { it.value.jsonPrimitive.int }.orEmpty(),
            eg = o["eg"]?.stringList().orEmpty(),
            gr = o.intOr("gr", 0),
            cr = o.intOr("cr", 0),
            bh = o.intOr("bh", 0),
            hc = o.intOr("hc", 0),
            grw = o.strOrNull("grw") ?: "",
            col = o.strOrNull("col") ?: "",
            ch = o.intOr("ch", 0),
            pre = o["pre"]?.jsonPrimitive?.intOrNull,
            evo = o["evo"]?.jsonArray?.map { el ->
                val r = el.jsonObject
                EvoRangeJson(
                    g = r.array("g").intList(),
                    m = r.array("m").map { mm ->
                        val m = mm.jsonObject
                        EvoMethodJson(m.str("c"), m.str("t"), m["lv"]?.jsonPrimitive?.intOrNull)
                    },
                )
            }.orEmpty(),
            baby = o.bool("baby"),
            leg = o.bool("leg"),
            myth = o.bool("myth"),
            base = o["base"]?.jsonPrimitive?.intOrNull,
            av = o["av"]?.jsonObject?.mapValues { availability(it.value.jsonObject) }.orEmpty(),
        )

        private fun availability(o: JsonObject) = AvailabilityJson(
            ph = o.str("ph"),
            lv = o["lv"]?.jsonPrimitive?.intOrNull,
            ord = o["ord"]?.jsonPrimitive?.intOrNull,
            how = o["how"]?.jsonArray?.map { el ->
                val h = el.jsonObject
                HowJson(h.str("where"), h.str("how"), h.str("lv"), h.bool("post"), h.strOrNull("note"), h.strOrNull("gba"))
            }.orEmpty(),
            via = o["via"]?.jsonArray?.map { el ->
                val v = el.jsonObject
                ViaJson(v.str("k"), v.int("from"), v.strOrNull("t"))
            }.orEmpty(),
            choice = o.strOrNull("choice"),
            otherVersion = o.bool("ov") || o.bool("black"),
            note = o.strOrNull("note"),
        )
    }
}

data class TypeJson(val k: String, val n: String)

/** Una habilidad: su descripción (la de la Gen 5), cómo funciona en cada generación y lo que hace fuera de combate. */
data class AbilityJson(
    val id: Int,
    val n: String,
    val g: Int,
    val k: String = "",
    val d: String = "",
    val notes: List<NoteJson> = emptyList(),
    /** Qué hace, para filtrar (claves de [com.pokemetrics.app.model.AbilityEffect]) y desde qué generación. */
    val effects: Map<String, Int> = emptyMap(),
    /** Cómo funciona en combate, con todo detalle, por tramos de generaciones (desde la 3). */
    val how: List<NoteJson> = emptyList(),
    /** Lo que hace fuera de combate, por tramos de generaciones. */
    val field: List<NoteJson> = emptyList(),
    /** Los conceptos que se explican en su ficha ("par", "ground"...) y desde qué generación. */
    val mechanics: Map<String, Int> = emptyMap(),
) {
    /** Cómo funciona en la generación [gen] (null si aún no existe o es de antes de la 3). */
    fun howIn(gen: Int): String? = how.firstOrNull { gen in it }?.text

    fun fieldIn(gen: Int): String? = field.firstOrNull { gen in it }?.text
}

/** Una nota que vale para las generaciones [from] a [to]. */
data class NoteJson(val from: Int, val to: Int, val text: String) {
    operator fun contains(gen: Int) = gen in from..to

    /** "Gen 3" o "Gen 3–5". */
    val gens: String get() = if (from == to) "Gen $from" else "Gen $from–$to"
}

/** Un concepto de combate ("La parálisis") y lo que es en cada tramo de generaciones. */
data class MechanicJson(val n: String, val t: List<NoteJson>)

/** Un juego (de los de PokeAPI: "version group"), p. ej. Negro y Blanco. */
data class VersionJson(val id: Int, val n: String, val short: String, val gen: Int)

/** Un movimiento: nombre, descripción (la de la Gen 5), sus datos por generación y sus MT/MO por juego. */
data class MoveJson(
    val id: Int,
    val k: String,
    val n: String,
    val g: Int,
    val d: String,
    val variants: List<MoveVariantJson>,
    val mt: Map<Int, String> = emptyMap(),
    /** Cómo funciona, en detalle, por tramos de generaciones (de Showdown, traducido). */
    val how: List<NoteJson> = emptyList(),
)

/** Los datos de combate de un movimiento en un tramo de generaciones [g]. */
data class MoveVariantJson(
    val g: List<Int>,
    val t: String,
    /** ph, sp, st o var (hasta la Gen 3, según el tipo que tome). */
    val c: String,
    val p: Int? = null,
    val a: Int? = null,
    val pp: Int? = null,
    val pr: Int = 0,
    val ch: Int? = null,
    val chx: Boolean = false,
    val tg: String? = null,
    val fx: List<String> = emptyList(),
    val h: List<Int>? = null,
    val dr: List<Int>? = null,
    val rc: List<Int>? = null,
    val dmg: String? = null,
    /** Efectos: "par", "conf", "up:atk" (sube los suyos), "down:def" (baja los del rival)... */
    val ef: List<String> = emptyList(),
    /** Por qué cambia su potencia ("weight", "hp"...). */
    val vp: List<String> = emptyList(),
    /** Daño que no sale de la potencia: "fixed", "level", "hp", "counter". */
    val fd: String? = null,
    /** Su tipo cambia (Poder Oculto, Meteorobola...). */
    val vt: Boolean = false,
    /** No le afectan las inmunidades de tipo (Sísmico en la Gen 1, Venganza). */
    val ii: Boolean = false,
    /** Daño sin tipo: ×1 contra todo (Premonición hasta la Gen 4, Paliza...). */
    val nt: Boolean = false,
    /** Tiene efecto secundario (Gen 5): Potencia Bruta lo potencia. */
    val sf: Boolean = false,
    /** Los conceptos que se explican en su ficha ("par", "tox", "ground"...). */
    val nb: List<String> = emptyList(),
) {
    operator fun contains(gen: Int) = gen >= g[0] && gen <= g[1]
}

/**
 * Un objeto que se puede equipar: en qué generaciones existe y lo que hace
 * con la potencia de los ataques (curado en build_data.py, comprobado con
 * Showdown).
 */
data class ItemJson(
    val k: String,
    val n: String,
    val gens: List<Int>,
    val power: List<ItemPowerJson>,
    /** Solo hace algo si lo lleva uno de estos (número nacional); vacío: cualquiera. */
    val users: List<Int>,
    /** La potencia de Lanzamiento con él (Gen 4-5). */
    val fling: Int?,
    /** Don Natural con ella (bayas, Gen 4-5): potencia y tipo. */
    val naturalGift: Pair<Int, String>?,
    /** El tipo que da a Sentencia (tablas) o a Tecno Shock (discos). */
    val plate: String?,
    val drive: String?,
    val berry: Boolean,
)

/** Lo que hace un objeto con la potencia en unas generaciones: qué ("type", "gem", "atk"...), de qué tipo y ×100. */
data class ItemPowerJson(val from: Int, val to: Int, val kind: String, val arg: String?, val times: Int) {
    operator fun contains(gen: Int) = gen in from..to
}

data class GameJson(
    val n: String,
    val gen: Int,
    val dex: String,
    /** Su juego en PokeAPI (version group): para los movimientos que se aprenden. */
    val vg: Int = 0,
    val starters: List<String> = emptyList(),
    val fossils: List<String> = emptyList(),
    /** Por movimiento: dónde se consiguen su MT/MO o su tutor en el juego. */
    val moveSources: Map<Int, List<MoveSourceJson>> = emptyMap(),
    /** La guardería (para criar). */
    val dayCare: PlaceJson? = null,
    /** Dónde se elige el fósil ("en el Castillo Ancestral eliges uno de los dos..."), si se elige. */
    val fossilWhere: String? = null,
    /** Su pareja, de donde llega lo que aquí no sale ("Pokémon Negro"). */
    val pair: String? = null,
    /** Cómo se trae algo de otra generación ("el Poké Transfer", "el Parque Compi"). */
    val transfer: String? = null,
    /** Qué quiere decir "no está" aquí (de dónde podría venir). */
    val noneNote: String? = null,
    /** Lo mismo para los Pokémon de la generación del juego (que no vienen de otra anterior). */
    val noneNoteNew: String? = null,
    /** Su región ("Teselia"): la de su Pokédex regional. */
    val region: String? = null,
    /** Cuándo acaba la historia y llega la Pokédex Nacional (con ella, los de fuera de la región). */
    val story: String? = null,
    /** Cada MT se gasta al usarla (hasta la Gen 4; las MO, no). */
    val singleUseTms: Boolean = false,
    /** Los EVs que da un Pokémon (por su id) cuando en este juego no son los de su generación (Watchog en Blanco). */
    val evFix: Map<Int, List<Int>> = emptyMap(),
)

/**
 * Un sitio de un juego, o una parte de él ("Monte Corona · planta 2"), con
 * cada forma de encontrar Pokémon (caminando, Surf, cañas...). [order] es el
 * de la aventura (el mismo que la disponibilidad: desde cuándo se llega); 400
 * o más, tras la historia.
 */
data class ZoneJson(
    val name: String,
    val part: String?,
    val order: Int,
    val methods: List<ZoneMethodJson>,
    /** La Zona Safari (el Gran Pantano): no hay combates. */
    val safari: Boolean = false,
    val note: String? = null,
) {
    val title: String get() = if (part == null) name else "$name · $part"
}

/** Una forma de encontrarlos en un sitio ("walk", "surf"...), desde cuándo, y su tabla. */
data class ZoneMethodJson(
    val key: String,
    val order: Int,
    val rows: List<ZoneRowJson>,
    /** Huecos que cambian cada día: uno de varios (el del Jardín Trofeo, los del Gran Pantano). */
    val pools: List<ZonePoolJson> = emptyList(),
)

/** Un Pokémon de la tabla: su porcentaje y niveles cuando se cumple [cond]. */
data class ZoneRowJson(val mon: Int, val pct: Int, val lo: Int, val hi: Int, val cond: ZoneCond)

/** Un hueco del día: [pct] % que es uno de [alts] (cada uno con lo suyo: tras la Nacional...). */
data class ZonePoolJson(val pct: Int, val lo: Int, val hi: Int, val cond: ZoneCond, val alts: List<Pair<Int, ZoneCond>>)

/**
 * Cuándo vale una fila: por tipo de condición, los valores que la cumplen
 * (los del mismo tipo suman; los de tipos distintos, todos). Tipos: s
 * estación (sp su au wi), t momento del día (mo da ni), n Pokédex Nacional
 * (0 1), g juego de GBA en la ranura (- ru sa em fr lg), r Pokéradar (0 1),
 * w aparición masiva (0 1), k el del día del Jardín Trofeo (0 1), h grupo
 * del árbol de miel (a b c).
 */
data class ZoneCond(val by: Map<Char, Set<String>> = emptyMap()) {
    val isAlways: Boolean get() = by.isEmpty()

    fun matches(scenario: Map<Char, String>): Boolean = by.all { (type, values) -> scenario[type] in values }

    companion object {
        val ALWAYS = ZoneCond()

        fun parse(text: String): ZoneCond {
            if (text.isBlank()) return ALWAYS
            val out = HashMap<Char, MutableSet<String>>()
            for (token in text.trim().split(' ')) {
                val type = token[0]
                out.getOrPut(type) { HashSet() }.add(token.substring(2))
            }
            return ZoneCond(out)
        }
    }
}

/** Una MT/MO ([key] "MT26") o un tutor ([key] "tutor"): dónde y cuándo (fase y orden de la aventura). */
data class MoveSourceJson(val key: String, val where: String, val phase: String, val order: Int?)

data class PlaceJson(val where: String, val order: Int)

/** Un Pokémon o una de sus formas (las formas llevan [base]: la especie). */
data class PokemonJson(
    val id: Int,
    val sp: Int,
    val n: String,
    val g: Int,
    val ge: String,
    val h: Int,
    val w: Int,
    val fk: String? = null,
    val f: String? = null,
    val bo: Boolean = false,
    val variants: List<VariantJson>,
    val dx: Map<String, Int> = emptyMap(),
    val eg: List<String> = emptyList(),
    val gr: Int = 0,
    val cr: Int = 0,
    val bh: Int = 0,
    val hc: Int = 0,
    val grw: String = "",
    val col: String = "",
    val ch: Int = 0,
    val pre: Int? = null,
    val evo: List<EvoRangeJson> = emptyList(),
    val baby: Boolean = false,
    val leg: Boolean = false,
    val myth: Boolean = false,
    val base: Int? = null,
    val av: Map<String, AvailabilityJson> = emptyMap(),
)

/** Tipos, stats, habilidades y EVs de un tramo de generaciones [g]. */
data class VariantJson(
    val g: List<Int>,
    val t: List<String>,
    val s: List<Int>,
    val a: List<List<Int>> = emptyList(),
    val ev: List<Int>? = null,
) {
    operator fun contains(gen: Int) = gen >= g[0] && gen <= g[1]
}

data class EvoRangeJson(val g: List<Int>, val m: List<EvoMethodJson>) {
    operator fun contains(gen: Int) = gen >= g[0] && gen <= g[1]
}

data class EvoMethodJson(val c: String, val t: String, val lv: Int? = null)

data class AvailabilityJson(
    val ph: String,
    val lv: Int? = null,
    val ord: Int? = null,
    val how: List<HowJson> = emptyList(),
    val via: List<ViaJson> = emptyList(),
    val choice: String? = null,
    /** No sale en este juego pero sí en su pareja ([GameJson.pair]). */
    val otherVersion: Boolean = false,
    val note: String? = null,
)

data class HowJson(
    val where: String,
    val how: String,
    val lv: String,
    val post: Boolean,
    val note: String? = null,
    /** Solo con este juego de GBA en la ranura de la DS (Gen 4): se enseña, pero no cuenta para la fase. */
    val gba: String? = null,
)

data class ViaJson(val k: String, val from: Int, val t: String? = null)

// ---- Ayudas para leer el árbol JSON

internal fun JsonObject.obj(key: String): JsonObject = getValue(key).jsonObject
internal fun JsonObject.array(key: String): JsonArray = getValue(key).jsonArray
internal fun JsonObject.int(key: String): Int = getValue(key).jsonPrimitive.int
internal fun JsonObject.intOr(key: String, default: Int): Int = this[key]?.jsonPrimitive?.intOrNull ?: default
internal fun JsonObject.str(key: String): String = getValue(key).jsonPrimitive.content
internal fun JsonObject.strOrNull(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
internal fun JsonObject.bool(key: String): Boolean = this[key]?.jsonPrimitive?.booleanOrNull ?: false
internal fun JsonObject.strings(): Map<String, String> = mapValues { it.value.jsonPrimitive.content }
internal fun JsonElement.intList(): List<Int> = jsonArray.map { it.jsonPrimitive.int }
internal fun JsonElement.stringList(): List<String> = jsonArray.map { it.jsonPrimitive.content }
