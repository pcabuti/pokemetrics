package com.pokemetrics.app.model

import com.pokemetrics.app.data.ZoneJson
import com.pokemetrics.app.data.ZoneMethodJson

/*
 * Las zonas de un juego (suyo, 0.16.0: "de cada juego que tengamos... todas
 * las apariciones de todos los Pokémon en todas las rutas y sitios. Luego,
 * saber todas estas rutas y sitios a partir de cuándo son accesibles, lo que
 * dará lugar a poder hacer una buscadora de zonas de entreno... tengo X
 * medallas, quiero un sitio con un 80 % de aparición de Pokémon de únicamente
 * EV de ataque y el 20 % de velocidad"). Los datos, de PokeAPI (contrastados):
 * cada sitio, cada forma de encontrar Pokémon y su tabla con condiciones
 * (estación, momento del día, Pokédex Nacional, ranura GBA...). Aquí se
 * resuelve la tabla de cada momento y lo que da de EVs.
 */

/** Cada forma de encontrar Pokémon en un sitio. [repeatable]: se puede repetir para entrenar. */
enum class ZoneMethod(
    val key: String,
    val label: String,
    val note: String? = null,
    val repeatable: Boolean = true,
) {
    WALK("walk", "Caminando"),
    DARK_GRASS("dark-grass", "Hierba oscura", "A veces salen dos a la vez (combate doble), y de más nivel."),
    GRASS_SPOTS("grass-spots", "Hierba que se mueve", "Solo al pisar la hierba que se mueve."),
    CAVE_SPOTS("cave-spots", "Nube de polvo", "Solo al pisar una nube de polvo (a veces es un objeto)."),
    BRIDGE_SPOTS("bridge-spots", "Sombra en el puente", "Solo al pisar la sombra de un pájaro (a veces es una pluma)."),
    SURF("surf", "Surf"),
    SURF_SPOTS("surf-spots", "Surf en agua que se mueve", "Solo en el agua que se mueve."),
    OLD_ROD("old-rod", "Caña Vieja"),
    GOOD_ROD("good-rod", "Caña Buena"),
    SUPER_ROD("super-rod", "Supercaña"),
    SUPER_ROD_SPOTS("super-rod-spots", "Supercaña en agua que se mueve", "Solo pescando en el agua que se mueve."),
    HONEY_TREE("honey-tree", "Árbol de miel", "Untando Miel y volviendo al cabo de unas horas: un combate cada vez.", repeatable = false);

    companion object {
        fun of(key: String): ZoneMethod? = entries.firstOrNull { it.key == key }
    }
}

/** Las estaciones de Blanco: cada una dura un mes (Bulbapedia, Serebii). */
enum class Season(val key: String, val label: String, val months: String) {
    SPRING("sp", "Primavera", "enero, mayo y septiembre"),
    SUMMER("su", "Verano", "febrero, junio y octubre"),
    AUTUMN("au", "Otoño", "marzo, julio y noviembre"),
    WINTER("wi", "Invierno", "abril, agosto y diciembre");

    companion object {
        fun of(key: String?): Season? = entries.firstOrNull { it.key == key }

        /** La del mes [month] (1-12): enero primavera, febrero verano... */
        fun ofMonth(month: Int): Season = entries[(month - 1).mod(4)]
    }
}

/** El momento del día de Perla (Gen 4; Bulbapedia, "Time"). */
enum class DayTime(val key: String, val label: String, val short: String, val hours: String) {
    MORNING("mo", "Por la mañana", "Mañana", "de 4:00 a 9:59"),
    DAY("da", "De día", "Día", "de 10:00 a 19:59"),
    NIGHT("ni", "De noche", "Noche", "de 20:00 a 3:59");

    companion object {
        fun of(key: String?): DayTime? = entries.firstOrNull { it.key == key }

        fun ofHour(hour: Int): DayTime = when (hour) {
            in 4..9 -> MORNING
            in 10..19 -> DAY
            else -> NIGHT
        }
    }
}

/** Los juegos de GBA que se pueden poner en la ranura de la DS (Perla, tras la Pokédex Nacional). */
enum class GbaGame(val key: String, val label: String) {
    NONE("-", "Ninguno"),
    RUBY("ru", "Rubí"),
    SAPPHIRE("sa", "Zafiro"),
    EMERALD("em", "Esmeralda"),
    FIRERED("fr", "Rojo Fuego"),
    LEAFGREEN("lg", "Verde Hoja");

    companion object {
        fun of(key: String?): GbaGame = entries.firstOrNull { it.key == key } ?: NONE
    }
}

/**
 * Lo que se cumple en un momento: la estación (Blanco) o el momento del día
 * (Perla); tras la historia, la Pokédex Nacional; y lo que se pone a mano
 * (la ranura GBA, el Pokéradar, la aparición masiva, el del día del Jardín
 * Trofeo, el grupo del árbol de miel).
 */
data class ZoneScenario(
    val season: Season? = null,
    val time: DayTime? = null,
    val national: Boolean = false,
    val gba: GbaGame = GbaGame.NONE,
    val radar: Boolean = false,
    val swarm: Boolean = false,
    val daily: Boolean = false,
    val honey: Char = 'a',
) {
    fun toMap(): Map<Char, String> = buildMap {
        season?.let { put('s', it.key) }
        time?.let { put('t', it.key) }
        put('n', if (national) "1" else "0")
        put('g', gba.key)
        put('r', if (radar) "1" else "0")
        put('w', if (swarm) "1" else "0")
        put('k', if (daily) "1" else "0")
        put('h', honey.toString())
    }
}

/** Un Pokémon de una tabla: cuánto sale (%) y a qué niveles. */
data class ZoneEncounter(val mon: Int, val pct: Int, val lo: Int, val hi: Int)

/** Un hueco del día: [pct] % que es uno de [alts] (cambia cada día). */
data class ZoneDaily(val pct: Int, val lo: Int, val hi: Int, val alts: List<Int>)

/** Lo que sale en una forma de un sitio en un momento: suma 100 % (o nada, si ese momento no hay). */
data class ZoneTable(val encounters: List<ZoneEncounter>, val daily: List<ZoneDaily> = emptyList()) {
    val total: Int get() = encounters.sumOf { it.pct } + daily.sumOf { it.pct }
    val isEmpty: Boolean get() = total == 0
    val lo: Int get() = (encounters.map { it.lo } + daily.map { it.lo }).minOrNull() ?: 0
    val hi: Int get() = (encounters.map { it.hi } + daily.map { it.hi }).maxOrNull() ?: 0
    val mons: Set<Int> get() = encounters.map { it.mon }.toSet() + daily.flatMap { it.alts }

    companion object {
        /** La tabla de [m] cuando se cumple [scenario]: cada Pokémon una vez (sus filas, sumadas). */
        fun of(m: ZoneMethodJson, scenario: Map<Char, String>): ZoneTable {
            val by = LinkedHashMap<Int, IntArray>()
            for (r in m.rows) {
                if (!r.cond.matches(scenario)) continue
                val cur = by[r.mon]
                if (cur == null) {
                    by[r.mon] = intArrayOf(r.pct, r.lo, r.hi)
                } else {
                    cur[0] += r.pct
                    cur[1] = minOf(cur[1], r.lo)
                    cur[2] = maxOf(cur[2], r.hi)
                }
            }
            val daily = m.pools.filter { it.cond.matches(scenario) }.mapNotNull { p ->
                val alts = p.alts.filter { it.second.matches(scenario) }.map { it.first }
                if (alts.isEmpty()) null else ZoneDaily(p.pct, p.lo, p.hi, alts)
            }
            val list = by.map { (mon, a) -> ZoneEncounter(mon, a[0], a[1], a[2]) }
                .sortedWith(compareByDescending<ZoneEncounter> { it.pct }.thenBy { it.lo })
            return ZoneTable(list, daily)
        }
    }
}

/**
 * Lo que da de EVs una tabla: por cada aparición, los EVs del Pokémon (en el
 * orden de los stats). Los huecos del día no se saben ([variable] %).
 */
class ZoneEvs(private val entries: List<Pair<Int, List<Int>>>, val variable: Int) {
    private fun statsOf(ev: List<Int>) = ev.indices.filter { ev[it] > 0 }

    /** % de apariciones que dan EVs solo de [stat]. */
    fun only(stat: Int): Int = entries.sumOf { (pct, ev) -> if (statsOf(ev) == listOf(stat)) pct else 0 }

    /** % de apariciones que dan algo de [stat] (solo o con otro). */
    fun any(stat: Int): Int = entries.sumOf { (pct, ev) -> if (ev[stat] > 0) pct else 0 }

    /** % de apariciones que dan EVs de varios stats. */
    val mixed: Int get() = entries.sumOf { (pct, ev) -> if (statsOf(ev).size > 1) pct else 0 }

    /** EVs de [stat] por combate, de media. */
    fun perBattle(stat: Int): Double = entries.sumOf { (pct, ev) -> pct * ev[stat] } / 100.0

    /** EVs de los stats [stats] por combate, de media. */
    fun perBattle(stats: Set<Int>): Double = stats.sumOf { perBattle(it) }

    /** % de apariciones que solo dan EVs de [wanted] (ninguno de otro stat). */
    fun useful(wanted: Set<Int>): Int =
        if (wanted.isEmpty()) 0 else entries.sumOf { (pct, ev) -> if (statsOf(ev).all { it in wanted }) pct else 0 }

    /** % de apariciones que dan algo de [unwanted]. */
    fun bad(unwanted: Set<Int>): Int = entries.sumOf { (pct, ev) -> if (statsOf(ev).any { it in unwanted }) pct else 0 }

    /**
     * La mezcla, para dibujarla: qué stats da cada grupo (solo Ataque; Ataque y
     * Velocidad), con su %, de más a menos. Lo que da 1 y lo que da 2 del mismo
     * stat van juntos (cuánto, ya lo dice cada Pokémon): por eso cada perfil es
     * 1 o 0 por stat.
     */
    fun profiles(): List<Pair<List<Int>, Int>> =
        entries.groupBy({ (_, ev) -> ev.map { if (it > 0) 1 else 0 } }, { it.first })
            .map { (stats, pcts) -> stats to pcts.sum() }
            .sortedWith(compareByDescending<Pair<List<Int>, Int>> { it.second })

    companion object {
        fun of(t: ZoneTable, evsOf: (Int) -> List<Int>?): ZoneEvs {
            var unknown = t.daily.sumOf { it.pct }
            val list = ArrayList<Pair<Int, List<Int>>>()
            for (e in t.encounters) {
                val ev = evsOf(e.mon)
                if (ev == null) unknown += e.pct else list += e.pct to ev
            }
            return ZoneEvs(list, unknown)
        }
    }
}

/**
 * Una fila del buscador: una forma de un sitio (caminando por la Ruta 10) con
 * su tabla en unos momentos ([moments]: las estaciones o los momentos del día
 * en que sale así; vacío, siempre igual) y lo que da de EVs.
 */
data class ZoneView(
    /** El sitio, por su posición en la lista del juego (para abrir su ficha). */
    val index: Int,
    val zone: ZoneJson,
    val method: ZoneMethod,
    /** Desde cuándo se llega (el orden de la aventura de esta forma). */
    val order: Int,
    val moments: List<String>,
    val momentLabel: String?,
    val table: ZoneTable,
    val evs: ZoneEvs,
    /** La tabla con el Pokéradar puesto (Perla, tras la Nacional): solo la usa el plan de cría (0.21.7). */
    val radar: Boolean = false,
) {
    /** Medallas para llegar (0-8), o null si es tras la historia. */
    val badges: Int? get() = Zones.badges(order)
    val key: String get() = "$index/${method.key}/${moments.joinToString(",")}" + if (radar) "/r" else ""
}

object Zones {
    /** Medallas que hacen falta para llegar a algo con este orden de la aventura (null: tras la historia). */
    fun badges(order: Int): Int? = Progress.badgesFor(if (order >= POST) Phase.POST else Phase.PRE, order)

    fun reachable(order: Int, progress: Int?): Boolean =
        progress == null || Progress.reachable(if (order >= POST) Phase.POST else Phase.PRE, order, progress)

    /** Desde cuándo se llega, en palabras: "Desde el principio", "Con 3 medallas", "Tras la historia". */
    fun accessLabel(order: Int): String = when (val b = badges(order)) {
        null -> "Tras la historia"
        0 -> "Desde el principio"
        1 -> "Con 1 medalla"
        else -> "Con $b medallas"
    }

    /** Las estaciones (Blanco) o los momentos del día (Perla) en que se juega. */
    fun moments(isWhite: Boolean): List<String> =
        if (isWhite) Season.entries.map { it.key } else DayTime.entries.map { it.key }

    /** "en primavera y verano", "salvo de noche"... (null si son todos). */
    fun momentLabel(isWhite: Boolean, keys: List<String>): String? {
        val all = moments(isWhite)
        if (keys.toSet() == all.toSet()) return null
        if (isWhite) {
            val names = keys.mapNotNull { Season.of(it) }.map { it.label.lowercase() }
            if (keys.size == 3) return "salvo en " + Season.entries.first { it.key !in keys }.label.lowercase()
            return "en " + joinWords(names, "y")
        }
        val times = keys.mapNotNull { DayTime.of(it) }
        if (keys.size == 2) return "salvo " + DayTime.entries.first { it.key !in keys }.label.lowercase()
        return times.joinToString(" y ") { it.label.lowercase() }
    }

    /**
     * Las filas de un juego: por sitio y forma, la tabla en cada momento de
     * [moments] (los que tienen la misma, juntos). [base]: lo demás del
     * momento (la Nacional, la ranura GBA...).
     */
    fun views(
        zones: List<ZoneJson>,
        isWhite: Boolean,
        moments: List<String>,
        base: ZoneScenario,
        evsOf: (Int) -> List<Int>?,
    ): List<ZoneView> {
        val out = ArrayList<ZoneView>()
        zones.forEachIndexed { i, z ->
            for (m in z.methods) {
                val method = ZoneMethod.of(m.key) ?: continue
                val groups = LinkedHashMap<ZoneTable, MutableList<String>>()
                for (k in moments) {
                    val sc = if (isWhite) base.copy(season = Season.of(k)) else base.copy(time = DayTime.of(k))
                    val t = ZoneTable.of(m, sc.toMap())
                    if (!t.isEmpty) groups.getOrPut(t) { ArrayList() } += k
                }
                for ((t, keys) in groups) {
                    val label = if (moments.size < 2) null else momentLabel(isWhite, keys)
                    out += ZoneView(i, z, method, m.order, keys, label, t, ZoneEvs.of(t, evsOf))
                }
            }
        }
        return out
    }

    /** Lo de después de la historia empieza en 400 (el mismo orden de la disponibilidad). */
    const val POST = 400
}

/** Las zonas de la partida en un momento: las que se pueden visitar ([total]) y las que entran en los filtros. */
data class ZoneState(
    val game: String,
    val isWhite: Boolean,
    /** Las medallas de la partida (null: sin decir, se ve todo). */
    val progress: Int?,
    /** Las estaciones o momentos del día que se miran. */
    val moments: List<String>,
    val total: Int,
    val results: List<ZoneView>,
)

/** Cómo se ordena el buscador de zonas. */
enum class ZoneSort(val label: String) {
    /** Lo que se pide, de más a menos (si no se pide ningún EV, el orden de la aventura). */
    USEFUL("Lo que buscas"),
    PER_BATTLE("EVs por combate"),
    ORDER("Orden de la aventura"),
    LEVEL("Nivel más bajo"),
}

/**
 * El buscador de zonas (0.16.0): qué EVs quieres (y cuáles no), cuánto de cada
 * uno, dónde, en qué estación o momento del día, de qué nivel... Lo que se llega
 * a ver depende de las medallas de la partida (en el contexto, por juego).
 */
data class ZoneQuery(
    val text: String = "",
    /** Las formas (caminando, Surf...): con y sin. */
    val methods: Pick<ZoneMethod> = Pick(),
    /** Blanco: la estación elegida; [NOW] (la del mes de ahora) o null (todas). */
    val season: String? = NOW,
    /** Perla: el momento del día elegido; null (todos). */
    val time: String? = null,
    /** Perla, tras la Nacional: lo que se pone a mano. */
    val gba: GbaGame = GbaGame.NONE,
    val radar: Boolean = false,
    val swarm: Boolean = false,
    /** Los EVs: pedidos (quiero) y excluidos (que no den nada de ellos). */
    val evs: Pick<Int> = Pick(),
    /** Afinar: por stat, el % de apariciones que dan solo ese stat (de min a max). */
    val only: Map<Int, Bounds> = emptyMap(),
    /** Afinar: el % de apariciones que solo dan lo que pides. */
    val useful: Bounds? = null,
    /** Los niveles de los salvajes: todos entre [Bounds.min] y [Bounds.max]. */
    val levels: Bounds? = null,
    /** Que salga (o no) un Pokémon. */
    val mon: Int? = null,
    val monIn: Boolean? = null,
    /**
     * Se puede entrenar (0.18.6): hay combates que se repiten (no la Zona
     * Safari ni los árboles de miel). Antes iba escondido en el filtro de los
     * EVs; ahora es uno más, con y sin, y se pone solo al pedir EVs.
     */
    val trainable: Boolean? = null,
    val sort: ZoneSort = ZoneSort.USEFUL,
    val desc: Boolean = false,
) {
    val wantsEvs: Boolean get() = evs.yes.isNotEmpty() || evs.no.isNotEmpty() || only.isNotEmpty() || useful != null

    /**
     * Al pedir EVs, "Se puede entrenar" se pone solo (se ve como una ficha y se
     * quita); [applies]: si en el juego hay sitios donde no se puede (Perla sí;
     * en Blanco no hay Zona Safari ni árboles de miel).
     */
    fun forTraining(applies: Boolean = true): ZoneQuery =
        if (applies && trainable == null && wantsEvs) copy(trainable = true) else this

    /** Las estaciones o momentos que se miran. */
    fun moments(isWhite: Boolean, month: Int): List<String> = if (isWhite) {
        when (season) {
            null -> Zones.moments(true)
            NOW -> listOf(Season.ofMonth(month).key)
            else -> listOf(season)
        }
    } else {
        time?.let { listOf(it) } ?: Zones.moments(false)
    }

    fun scenario(progress: Int?): ZoneScenario {
        val after = progress == null || progress >= Progress.FINISHED
        return ZoneScenario(
            national = after,
            gba = if (after) gba else GbaGame.NONE,
            radar = after && radar,
            swarm = after && swarm,
        )
    }

    /** Si una fila entra (con [progress], las medallas de la partida; null, todo). */
    fun matches(v: ZoneView, progress: Int?, nameOf: (Int) -> String): Boolean {
        if (!Zones.reachable(v.order, progress)) return false
        if (!methods.admits(v.method)) return false
        if (text.isNotBlank()) {
            val needle = TextSearch.normalize(text)
            val hay = TextSearch.normalize(v.zone.title + " " + v.table.mons.joinToString(" ") { nameOf(it) })
            if (!needle.split(' ').all { it in hay }) return false
        }
        if (mon != null && monIn != null && (mon in v.table.mons) != monIn) return false
        levels?.let { if (v.table.lo < it.min || v.table.hi > it.max) return false }
        if (!trainable.admits(!v.zone.safari && v.method.repeatable)) return false
        // Los EVs (suyo, 0.18.6: "un filtro y su inverso SIEMPRE debe dar el total"):
        // con, que alguien de la zona dé algo de ese stat; tachado, que nadie. Lo de
        // "solo eso", en Afinar y en el orden (lo que buscas, primero).
        if (evs.yes.isNotEmpty() && evs.yes.none { v.evs.any(it) > 0 }) return false
        if (evs.no.any { v.evs.any(it) > 0 }) return false
        if (wantsEvs) {
            for ((stat, b) in only) {
                val x = v.evs.only(stat)
                if (x < b.min || x > b.max) return false
            }
            useful?.let { b ->
                val x = v.evs.useful(evs.yes)
                if (x < b.min || x > b.max) return false
            }
        }
        return true
    }

    /** El orden: lo que se pide primero; a igualdad, lo de antes en la aventura. */
    fun comparator(): Comparator<ZoneView> {
        val wanted = evs.yes
        val byOrder = compareBy<ZoneView> { it.order }.thenBy { it.zone.title }.thenBy { it.method.ordinal }
        val main: Comparator<ZoneView> = when (sort) {
            ZoneSort.USEFUL -> if (wanted.isEmpty()) byOrder
            else compareByDescending<ZoneView> { it.evs.useful(wanted) }.thenByDescending { it.evs.perBattle(wanted) }
            ZoneSort.PER_BATTLE -> if (wanted.isEmpty()) compareByDescending { v -> (0..5).sumOf { v.evs.perBattle(it) } }
            else compareByDescending<ZoneView> { it.evs.perBattle(wanted) }.thenByDescending { it.evs.useful(wanted) }
            ZoneSort.ORDER -> byOrder
            ZoneSort.LEVEL -> compareBy<ZoneView> { it.table.hi }.thenBy { it.table.lo }
        }
        val c = main.then(byOrder)
        return if (desc) c.reversed() else c
    }

    fun apply(views: List<ZoneView>, progress: Int?, nameOf: (Int) -> String): List<ZoneView> =
        views.filter { matches(it, progress, nameOf) }.sortedWith(comparator())

    companion object {
        /** La estación de ahora (la del mes del móvil, que es la de la DS si la fecha es la misma). */
        const val NOW = "now"
    }
}

/** Las secciones de los filtros de las zonas. */
enum class ZoneFilterGroup(val label: String) {
    EVS("Qué EVs quieres"),
    TUNE("Afinar los EVs"),
    WHEN("Cuándo juegas"),
    WHERE("Dónde y cómo"),
    WILD("Los salvajes");

    fun clear(q: ZoneQuery): ZoneQuery = when (this) {
        EVS -> q.copy(evs = Pick())
        TUNE -> q.copy(only = emptyMap(), useful = null)
        WHEN -> q.copy(season = ZoneQuery.NOW, time = null, gba = GbaGame.NONE, radar = false, swarm = false)
        WHERE -> q.copy(methods = Pick(), text = "", trainable = null)
        WILD -> q.copy(levels = null, mon = null, monIn = null)
    }

}

class ZoneFilterChip(val label: String, val group: ZoneFilterGroup, val remove: (ZoneQuery) -> ZoneQuery)

/** Los filtros puestos, como fichas que se quitan (sin la búsqueda, que va en su campo). */
fun ZoneQuery.activeFilters(isWhite: Boolean, nameOf: (Int) -> String): List<ZoneFilterChip> {
    val out = ArrayList<ZoneFilterChip>()
    fun add(group: ZoneFilterGroup, label: String, remove: (ZoneQuery) -> ZoneQuery) {
        out += ZoneFilterChip(label, group, remove)
    }
    pickChips(
        evs, { STAT_NAMES[it] }, "EVs de ", "Nada de ", "o", "ni", naturalOrder(),
        { q: ZoneQuery, f -> q.copy(evs = f(q.evs)) },
    ) { text, remove -> add(ZoneFilterGroup.EVS, text, remove) }
    for ((stat, b) in only.toSortedMap()) {
        add(ZoneFilterGroup.TUNE, "Solo ${STAT_NAMES[stat]}: ${boundsText(b)}") { q -> q.copy(only = q.only - stat) }
    }
    useful?.let { add(ZoneFilterGroup.TUNE, "Lo que pides: ${boundsText(it)}") { q -> q.copy(useful = null) } }
    if (isWhite) {
        when (season) {
            ZoneQuery.NOW -> Unit
            null -> add(ZoneFilterGroup.WHEN, "Todas las estaciones") { q -> q.copy(season = ZoneQuery.NOW) }
            else -> add(ZoneFilterGroup.WHEN, "En " + (Season.of(season)?.label?.lowercase() ?: season)) { q -> q.copy(season = ZoneQuery.NOW) }
        }
    } else {
        DayTime.of(time)?.let { add(ZoneFilterGroup.WHEN, it.label) { q -> q.copy(time = null) } }
        if (gba != GbaGame.NONE) add(ZoneFilterGroup.WHEN, "Con ${gba.label} en la ranura") { q -> q.copy(gba = GbaGame.NONE) }
        if (radar) add(ZoneFilterGroup.WHEN, "Con el Pokéradar") { q -> q.copy(radar = false) }
        if (swarm) add(ZoneFilterGroup.WHEN, "Con la aparición masiva") { q -> q.copy(swarm = false) }
    }
    pickChips(
        methods, { it.label.lowercase() }, "", "Sin ", "o", "ni", compareBy { it.ordinal },
        { q: ZoneQuery, f -> q.copy(methods = f(q.methods)) },
    ) { text, remove -> add(ZoneFilterGroup.WHERE, text, remove) }
    levels?.let { b ->
        add(ZoneFilterGroup.WILD, if (b.min <= 1) "Hasta el nivel ${b.max}" else "Nivel ${b.min}–${b.max}") { q -> q.copy(levels = null) }
    }
    trainable?.let { add(ZoneFilterGroup.WHERE, if (it) "Se puede entrenar" else "No se puede entrenar") { q -> q.copy(trainable = null) } }
    if (mon != null && monIn != null) {
        add(ZoneFilterGroup.WILD, (if (monIn) "Sale " else "No sale ") + nameOf(mon)) { q -> q.copy(mon = null, monIn = null) }
    }
    return out.sortedBy { it.group.ordinal }
}

private fun boundsText(b: Bounds): String = when {
    b.max >= 100 -> "${b.min} % o más"
    b.min <= 0 -> "hasta el ${b.max} %"
    else -> "del ${b.min} al ${b.max} %"
}
