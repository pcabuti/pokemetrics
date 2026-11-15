package com.pokemetrics.app.model

/*
 * Las explicaciones de los movimientos, legibles (suyo, 0.11.0: "Mejora la
 * descripción de los movimientos. Ahora mismo has pegado una parrafada de
 * campeonato. Usa tablas, negritas, links cuando se necesite a otras cosas,
 * ordena los párrafos, organiza"). El texto es el mismo (traducido de
 * Showdown); aquí solo se ordena: la idea principal arriba, lo demás en
 * apartados (detalles, quién se libra, cuánto dura, cuándo falla), las
 * enumeraciones como tablas, las listas largas de movimientos como fichas,
 * las cifras en negrita y los nombres (movimientos, habilidades, tipos y
 * estados) como enlaces. Nada se inventa: cada tabla sale de las cifras del
 * propio texto; si una frase no encaja, se queda como estaba.
 */

/** Un trozo de una línea: texto normal, en negrita o un enlace. */
sealed interface HowSpan {
    val text: String
}

data class PlainSpan(override val text: String) : HowSpan
data class BoldSpan(override val text: String) : HowSpan
data class LinkSpan(override val text: String, val target: HowLink) : HowSpan

/** A dónde lleva un enlace. */
sealed interface HowLink {
    data class MoveRef(val id: Int) : HowLink
    data class AbilityRef(val id: Int) : HowLink
    data class TypeRef(val key: String) : HowLink
    /** Un estado o concepto ("par", "tox", "ground"...): se explica en el sitio. */
    data class ConceptRef(val key: String) : HowLink
}

typealias HowLine = List<HowSpan>

/** Los apartados en que se ordena lo que no es la idea principal. */
enum class HowSection(val title: String) {
    DETAILS("Detalles"),
    IMMUNE("Quién se libra"),
    END("Cuánto dura y cómo se quita"),
    FAIL("Cuándo falla"),
}

sealed interface HowBlock {
    /** La idea principal (o todo, si es corto). */
    data class Lead(val line: HowLine) : HowBlock

    /** Un apartado con sus puntos: frases ([Lead]) o listas de movimientos ([Names]), en su orden. */
    data class Points(val section: HowSection, val items: List<HowBlock>) : HowBlock

    /** Una enumeración hecha tabla: lo que la presenta, las columnas, las filas y la nota (el redondeo...). */
    data class Table(
        val lead: HowLine?,
        val headers: List<String>,
        val rows: List<List<HowLine>>,
        val note: HowLine? = null,
    ) : HowBlock

    /** Una lista larga de movimientos (los que no elige Metrónomo...), como fichas que se tocan. */
    data class Names(val lead: HowLine, val items: List<LinkSpan>, val tail: HowLine?) : HowBlock
}

/**
 * Lee las explicaciones de la generación [gen]: enlaza los nombres de [dex]
 * (movimientos, habilidades, tipos y, si se explican en esa generación, los
 * estados) y ordena cada texto en bloques ([parse]).
 */
class HowText(private val dex: Dex, private val gen: Int) {

    private val names: Map<String, HowLink>
    private val nameRegex: Regex

    private val typeByName: Map<String, PokeType> = dex.typesIn(gen).associateBy { it.name }

    /**
     * Los tipos, solo detrás de "tipo"/"tipos" (y los que siguen en la misma
     * enumeración: "de tipo Tierra, Roca o Acero"): así la Roca Suave o la Gema
     * Fuego no se toman por tipos.
     */
    private val typeChain: Regex

    init {
        val map = HashMap<String, HowLink>()
        dex.json.abilities.values.forEach { map[it.n] = HowLink.AbilityRef(it.id) }
        // Los movimientos, después: si un nombre es a la vez movimiento y habilidad, es el movimiento.
        dex.moves.forEach { map[it.n] = HowLink.MoveRef(it.id) }
        names = map
        val alternation = map.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
        nameRegex = Regex("(?<![\\p{L}\\p{N}])(?:$alternation)(?![\\p{L}\\p{N}])")
        val types = typeByName.keys.joinToString("|") { Regex.escape(it) }
        typeChain = Regex("(?<=\\btipos? )(?:$types)(?:(?:, | y | o | ni )(?:$types))*(?![\\p{L}])")
    }

    /** Los estados que se explican (en esta generación), con las palabras que los nombran. */
    private val concepts: List<Pair<Regex, String>> = CONCEPTS
        .filter { (_, key) -> dex.mechanic(key, gen) != null }
        .map { (pattern, key) -> Regex("(?<![\\p{L}])(?:$pattern)(?![\\p{L}])", RegexOption.IGNORE_CASE) to key }

    /** Una línea con las cifras en negrita y los nombres enlazados ([self]: el propio movimiento, sin enlace). */
    fun inline(text: String, self: Int? = null): HowLine {
        data class Hit(val start: Int, val end: Int, val span: HowSpan)
        val hits = ArrayList<Hit>()
        nameRegex.findAll(text).forEach { m ->
            val target = names[m.value] ?: return@forEach
            val span = if (target is HowLink.MoveRef && target.id == self) BoldSpan(m.value) else LinkSpan(m.value, target)
            hits += Hit(m.range.first, m.range.last + 1, span)
        }
        typeChain.findAll(text).forEach { chain ->
            Regex("\\p{Lu}\\p{L}+").findAll(chain.value).forEach { t ->
                typeByName[t.value]?.let { type ->
                    val at = chain.range.first + t.range.first
                    hits += Hit(at, at + t.value.length, LinkSpan(t.value, HowLink.TypeRef(type.key)))
                }
            }
        }
        // Una celda que es solo un tipo ("Hielo", en la tabla de Meteorobola).
        typeByName[text.trim()]?.let { type -> return listOf(LinkSpan(text.trim(), HowLink.TypeRef(type.key))) }
        concepts.forEach { (regex, key) ->
            regex.findAll(text).forEach { m -> hits += Hit(m.range.first, m.range.last + 1, LinkSpan(m.value, HowLink.ConceptRef(key))) }
        }
        NUMBER.findAll(text).forEach { m -> hits += Hit(m.range.first, m.range.last + 1, BoldSpan(m.value)) }
        // Sin solaparse: primero el que empieza antes; a la par, el más largo.
        val chosen = ArrayList<Hit>()
        var pos = 0
        for (h in hits.sortedWith(compareBy<Hit> { it.start }.thenByDescending { it.end - it.start })) {
            if (h.start < pos) continue
            chosen += h
            pos = h.end
        }
        val out = ArrayList<HowSpan>()
        var at = 0
        for (h in chosen) {
            if (h.start > at) out += PlainSpan(text.substring(at, h.start))
            out += h.span
            at = h.end
        }
        if (at < text.length) out += PlainSpan(text.substring(at))
        return out
    }

    /**
     * Como [inline], con la primera letra en mayúscula después de enlazar (así
     * "granizo", el clima, no pasa a ser Granizo, el movimiento).
     */
    private fun capInline(text: String, self: Int?): HowLine {
        val line = inline(text, self)
        val first = line.firstOrNull()
        return when (first) {
            is PlainSpan -> listOf(PlainSpan(cap(first.text))) + line.drop(1)
            is BoldSpan -> listOf(BoldSpan(cap(first.text))) + line.drop(1)
            is LinkSpan -> if (first.target is HowLink.ConceptRef) listOf(first.copy(text = cap(first.text))) + line.drop(1) else line
            null -> line
        }
    }

    /** Un texto ordenado en bloques (ver arriba). */
    fun parse(text: String, self: Int? = null): List<HowBlock> {
        val sentences = sentences(text)
        val tables = sentences.map { s -> table(s, self) }
        val lists = sentences.map { s -> namesList(s, self) }
        val plain = tables.all { it == null } && lists.all { it == null }
        // Corto y sin nada que ordenar (dos frases que van juntas): un párrafo.
        if (plain && (sentences.size == 1 || (sentences.size == 2 && classify(sentences[1]) == HowSection.DETAILS))) {
            return listOf(HowBlock.Lead(inline(text, self)))
        }
        val top = ArrayList<HowBlock>()
        val sections = LinkedHashMap<HowSection, MutableList<HowBlock>>()
        sentences.forEachIndexed { i, s ->
            val table = tables[i]
            val list = lists[i]
            when {
                table != null -> top += table
                i == 0 -> top.add(0, list ?: HowBlock.Lead(inline(s, self)))
                else -> sections.getOrPut(classify(s)) { ArrayList() } += list ?: HowBlock.Lead(inline(s, self))
            }
        }
        // La idea principal y las tablas, primero; luego los apartados en su orden.
        return top + HowSection.entries.mapNotNull { sec -> sections[sec]?.let { HowBlock.Points(sec, it) } }
    }

    // ---- Tablas

    private fun table(s: String, self: Int?): HowBlock.Table? =
        flail(s, self) ?: layers(s, self) ?: stealthRock(s, self) ?: weatherHeal(s, self) ?: weatherType(s, self) ?:
            chances(s, self) ?: valueFirst(s, self) ?: valueLast(s, self) ?: typeNumbers(s, self)

    /** "La potencia depende del peso del objetivo: 20 si pesa menos de 10 kg, 40 si menos de 25 kg..." */
    private fun valueFirst(s: String, self: Int?): HowBlock.Table? {
        val (lead, list, note) = splitList(s) ?: return null
        val items = items(list)
        if (items.size < 3) return null
        val rows = items.map { item ->
            val m = Regex("^(\\d+) (?:si |con )(.+)$").find(item) ?: return null
            m.groupValues[2] to m.groupValues[1]
        }
        val l = lead.lowercase()
        val (h1, clean) = when {
            "peso del usuario" in l -> "Peso del usuario ÷ peso del objetivo" to { c: String -> c.removePrefix("da ") }
            "peso del objetivo" in l -> "Peso del objetivo" to { c: String -> c.removePrefix("pesa ") }
            "velocidad" in l -> "Velocidad del usuario ÷ del objetivo" to { c: String -> c.removePrefix("da ") }
            " pp " in " $l " -> "PP que le quedan" to { c: String -> c.removeSuffix(" PP") }
            else -> "Cuando" to { c: String -> c }
        }
        val h2 = if ("potencia" in l) "Potencia" else "Valor"
        return HowBlock.Table(
            lead = inline("$lead:", self),
            headers = listOf(h1, h2),
            rows = rows.map { (c, v) -> listOf(capInline(clean(c), self), listOf(BoldSpan(v))) },
            note = note?.let { inline(it, self) },
        )
    }

    /** "...según su reserva: 1/4 de sus PS máximos con 1, la mitad con 2 (...) y todos con 3." */
    private fun valueLast(s: String, self: Int?): HowBlock.Table? {
        val (lead, list, note) = splitList(s) ?: return null
        val items = items(list)
        if (items.size < 3) return null
        var extraNote = note
        val rows = items.map { item ->
            val m = Regex("^(.+?) con (\\d+)(\\s*\\((.+)\\))?$").find(item) ?: return null
            m.groupValues[4].takeIf { it.isNotEmpty() }?.let { p -> extraNote = listOfNotNull(extraNote, "Con ${m.groupValues[2]}: $p.").joinToString(" ") }
            m.groupValues[2] to m.groupValues[1]
        }
        val header = when {
            "reserva" in lead.lowercase() -> "Reserva"
            else -> "Con"
        }
        val what = if ("recupera" in lead.lowercase()) "Recupera" else "Valor"
        return HowBlock.Table(
            lead = inline("$lead:", self),
            headers = listOf(header, what),
            rows = rows.map { (n, v) -> listOf(listOf(BoldSpan(n)), capInline(v, self)) },
            note = extraNote?.let { capInline(it, self) },
        )
    }

    /** Azote y Inversión: la potencia según X (y X según los PS que le quedan). */
    private fun flail(s: String, self: Int?): HowBlock.Table? {
        if ("si X está entre" !in s) return null
        val scale = Regex("X = PS actuales del usuario × (\\d+) / sus PS máximos").find(s)?.groupValues?.get(1)?.toInt() ?: return null
        val rows = Regex("(\\d+) (?:si (?:X )?(?:está )?)?entre (\\d+) y (\\d+)").findAll(s).map {
            Triple(it.groupValues[1].toInt(), it.groupValues[2].toInt(), it.groupValues[3].toInt())
        }.toMutableList()
        Regex("(\\d+) si X es 0 o 1").find(s)?.let { rows += Triple(it.groupValues[1].toInt(), 0, 1) }
        if (rows.size < 4) return null
        fun pct(x: Double) = kotlin.math.round(x * 100).toInt()
        return HowBlock.Table(
            lead = inline("La potencia depende de los PS que le quedan al usuario:", self),
            headers = listOf("PS que le quedan", "X", "Potencia"),
            rows = rows.sortedBy { it.first }.map { (power, a, b) ->
                val low = pct(a.toDouble() / scale)
                val high = pct((b + 1).toDouble() / scale).coerceAtMost(100)
                val ps = when {
                    a == 0 -> "menos del $high %"
                    high >= 100 -> "$low % o más"
                    else -> "del $low al $high %"
                }
                listOf(listOf(PlainSpan(cap(ps))), listOf(PlainSpan(if (a == b) "$a" else "$a–$b")), listOf(BoldSpan("$power")))
            },
            note = inline(
                "X = PS actuales × $scale / PS máximos (redondeando hacia abajo); los porcentajes son aproximados.",
                self,
            ),
        )
    }

    /** Púas y Púas Tóxicas: "Con una capa, ...; con dos, ...; con tres, ...". */
    private fun layers(s: String, self: Int?): HowBlock.Table? {
        val m = Regex("^Con una capa, (.+?); con dos, (.+?)(?:; con tres, (.+?))?(\\s*\\((.+)\\))?\\.$").find(s) ?: return null
        val values = listOfNotNull(m.groupValues[1], m.groupValues[2], m.groupValues[3].takeIf { it.isNotEmpty() }).toMutableList()
        val fraction = Regex("(\\d+/\\d+)")
        val header: String
        if (values.drop(1).all { it.matches(Regex("\\d+/\\d+")) }) {
            values[0] = fraction.find(values[0])?.value ?: return null
            header = "Pierden al entrar (de sus PS máximos)"
        } else {
            for (i in values.indices) values[i] = values[i].removePrefix("los rivales quedan ")
            header = "Al entrar, quedan"
        }
        return HowBlock.Table(
            lead = null,
            headers = listOf("Capas", header),
            rows = values.mapIndexed { i, v -> listOf(listOf(BoldSpan("${i + 1}")), capInline(v, self)) },
            note = m.groupValues[5].takeIf { it.isNotEmpty() }?.let { capInline(it + ".", self) },
        )
    }

    /** Trampa Rocas: lo que quita según lo que les afecte el tipo Roca. */
    private fun stealthRock(s: String, self: Int?): HowBlock.Table? {
        val m = Regex("pierden (.+?) de sus PS máximos(?: \\((.+?)\\))? según lo que les afecte el tipo (\\p{L}+): (.+)\\.$").find(s) ?: return null
        val fractions = items(m.groupValues[1])
        val times = items(m.groupValues[4])
        if (fractions.size != times.size || fractions.size < 3) return null
        return HowBlock.Table(
            lead = inline("Al entrar, los rivales pierden según lo que les afecte el tipo ${m.groupValues[3]}:", self),
            headers = listOf("Eficacia de ${m.groupValues[3]}", "Pierden (de sus PS máximos)"),
            rows = times.zip(fractions).map { (t, f) -> listOf(listOf(PlainSpan(cap(t))), listOf(BoldSpan(f))) },
            note = m.groupValues[2].takeIf { it.isNotEmpty() }?.let { capInline(it + ".", self) },
        )
    }

    /** Luz Lunar, Síntesis, Sol Matinal: lo que recupera según el clima. */
    private fun weatherHeal(s: String, self: Int?): HowBlock.Table? {
        val m = Regex("^(.+?) recupera (.+?) sin clima, (.+?) con sol intenso y (.+?) con (.+?)(?:\\s*\\((.+)\\))?\\.$").find(s) ?: return null
        return HowBlock.Table(
            lead = inline("${m.groupValues[1]} recupera según el clima:", self),
            headers = listOf("Clima", "Recupera"),
            rows = listOf(
                listOf(inline("Sin clima", self), capInline(m.groupValues[2], self)),
                listOf(inline("Sol intenso", self), capInline(m.groupValues[3], self)),
                listOf(capInline(m.groupValues[5], self), capInline(m.groupValues[4], self)),
            ),
            note = m.groupValues[6].takeIf { it.isNotEmpty() }?.let { capInline(it + ".", self) },
        )
    }

    /** Meteorobola: "el tipo cambia: Hielo con granizo, Agua con lluvia...". */
    private fun weatherType(s: String, self: Int?): HowBlock.Table? {
        val (lead, list, note) = splitList(s) ?: return null
        if (!lead.endsWith("el tipo cambia")) return null
        val rows = items(list).map { item ->
            val m = Regex("^(\\p{Lu}\\p{L}+) con (.+)$").find(item) ?: return null
            listOf(capInline(m.groupValues[2], self), inline(m.groupValues[1], self))
        }
        if (rows.size < 3) return null
        return HowBlock.Table(inline("$lead:", self), listOf("Clima", "Tipo"), rows, note?.let { inline(it, self) })
    }

    /** Presente y Magnitud: probabilidades de cada potencia o efecto. */
    private fun chances(s: String, self: Int?): HowBlock.Table? {
        val (lead, list, note) = splitList(s) ?: return null
        val items = items(list)
        if (items.size < 3) return null
        val parsed = items.map { item ->
            val m = Regex("^(?:otro )?(\\d+(?:/\\d+)?(?: %)?) (?:de probabilidades )?de (.+)$").find(item) ?: return null
            m.groupValues[1] to m.groupValues[2]
        }
        val numeric = parsed.all { it.second.matches(Regex("\\d+")) }
        return if (numeric) {
            HowBlock.Table(
                lead = inline("$lead:", self),
                headers = listOf("Potencia", "Probabilidad"),
                rows = parsed.sortedBy { it.second.toInt() }.map { (p, v) -> listOf(listOf(BoldSpan(v)), listOf(PlainSpan(p))) },
                note = note?.let { inline(it, self) },
            )
        } else {
            HowBlock.Table(
                lead = inline("$lead:", self),
                headers = listOf("Probabilidad", "Efecto"),
                rows = parsed.map { (p, v) -> listOf(listOf(BoldSpan(p)), capInline(v, self)) },
                note = note?.let { inline(it, self) },
            )
        }
    }

    /** Presente en la Gen 2: "Los números de cada tipo son: Normal 0, Lucha 1...". */
    private fun typeNumbers(s: String, self: Int?): HowBlock.Table? {
        val (lead, list, note) = splitList(s) ?: return null
        val rows = items(list).map { item ->
            val m = Regex("^(\\p{Lu}\\p{L}+) (\\d+)$").find(item) ?: return null
            listOf(inline(m.groupValues[1], self), listOf(BoldSpan(m.groupValues[2])))
        }
        if (rows.size < 5) return null
        return HowBlock.Table(inline("$lead:", self), listOf("Tipo", "Número"), rows, note?.let { inline(it, self) })
    }

    // ---- Listas de nombres

    /**
     * Una lista de 5 o más movimientos seguidos ("que no sea Contraataque, Mismo Destino... ni Ladrón")
     * o de 5 o más habilidades (las que no cuentan para Rompemoldes, 0.15.0).
     */
    private fun namesList(s: String, self: Int?): HowBlock.Names? =
        namesList(s, self) { it is HowLink.MoveRef } ?: namesList(s, self) { it is HowLink.AbilityRef }

    private fun namesList(s: String, self: Int?, kind: (HowLink?) -> Boolean): HowBlock.Names? {
        val found = nameRegex.findAll(s).filter { kind(names[it.value]) }.toList()
        if (found.size < 5) return null
        // La racha más larga de nombres separados solo por ", ", " y ", " o " o " ni ".
        var best: List<MatchResult> = emptyList()
        var run = ArrayList<MatchResult>()
        for (m in found) {
            val prev = run.lastOrNull()
            if (prev != null && s.substring(prev.range.last + 1, m.range.first) !in SEPARATORS) {
                if (run.size > best.size) best = run
                run = ArrayList()
            }
            run += m
        }
        if (run.size > best.size) best = run
        if (best.size < 5) return null
        val start = best.first().range.first
        val end = best.last().range.last + 1
        val tail = s.substring(end).trim()
        // Si después siguen nombres (Relevo) o la frase sigue ("...de todos los Pokémon en combate"),
        // la lista es parte de algo más: mejor como texto, con enlaces.
        if (nameRegex.containsMatchIn(tail)) return null
        val rest = tail.removeSuffix(".").trim()
        if (rest.isNotEmpty() && !rest.startsWith("ni ")) return null
        val lead = s.substring(0, start).trim().removeSuffix(",").trimEnd()
        val tailLine = tail.removeSuffix(".").trim().let { t ->
            when {
                t.isEmpty() -> null
                t.startsWith("ni ") -> inline("Tampoco " + t.removePrefix("ni ") + ".", self)
                else -> capInline("$t.", self)
            }
        }
        return HowBlock.Names(
            lead = inline(if (lead.endsWith(":")) lead else "$lead:", self),
            items = best.map { LinkSpan(it.value, names.getValue(it.value)) },
            tail = tailLine,
        )
    }

    // ---- Apartados

    private fun classify(s: String): HowSection {
        val l = s.lowercase()
        return when {
            l.startsWith("falla ") || l.startsWith("también falla") || l.startsWith("no funciona") -> HowSection.FAIL
            Regex("^(se quita|se acaba|dura |termina|acaba|desaparece|el efecto (dura|acaba|termina|se acaba))").containsMatchIn(l) ||
                " desaparece" in l -> HowSection.END
            Regex("^(a los que|a los de tipo|los de tipo .* no|no afecta|no le afecta|no les afecta|salvo)").containsMatchIn(l) ||
                "se libra" in l || "no les quita" in l || "no le quita" in l || " evita que" in l -> HowSection.IMMUNE
            else -> HowSection.DETAILS
        }
    }

    companion object {
        private val cache = HashMap<Pair<Dex, Int>, HowText>()

        /** El de [dex] en la generación [gen] (se hace una vez: lleva una expresión con todos los nombres). */
        fun of(dex: Dex, gen: Int): HowText = synchronized(cache) { cache.getOrPut(dex to gen) { HowText(dex, gen) } }

        /** Las cifras que van en negrita (con su unidad, si la tienen). */
        private val NUMBER = Regex(
            "(?<![\\p{L}\\p{N}/,])(?:×\\s?)?[+−]?\\d+(?:,\\d+)?(?:/(?:\\d+|X))?(?:\\s?%)?" +
                "(?:\\s(?:PS|PP|turnos?|veces|golpes?|niveles?|kg))?(?![\\p{L}\\p{N}])",
        )

        private val SEPARATORS = setOf(", ", " y ", " o ", " ni ")

        /** Las palabras de cada estado (de más a menos concreta: "gravemente envenenado" antes que "envenenado"). */
        private val CONCEPTS = listOf(
            "gravemente envenenad[oa]s?|envenena(?:r|n)? gravemente|envenenamiento grave|veneno grave" to "tox",
            "envenen\\p{L}*" to "psn",
            "paraliz\\p{L}*|parálisis" to "par",
            "quemadura|quemad[oa]s?|quema(?:r|n)?" to "brn",
            "dormid[oa]s?|dormir|duerme(?:n)?|sueño" to "slp",
            "congelad[oa]s?|congela(?:r|n)?|congelación" to "frz",
            "confusión|confundid[oa]s?|confundir|confunde(?:n)?" to "conf",
            "retroced\\p{L}*" to "flinch",
            "to(?:c|qu)\\p{L}* el suelo" to "ground",
        )

        /** Separa un texto en frases (por el punto seguido de mayúscula o cifra). */
        fun sentences(text: String): List<String> =
            text.split(Regex("(?<=[.!?])\\s+(?=[\\p{Lu}0-9¿¡])")).map { it.trim() }.filter { it.isNotEmpty() }

        /**
         * Una frase con enumeración: lo de antes de los dos puntos, la lista (sin
         * el punto final) y, si la lista acaba en un paréntesis, ese paréntesis
         * como nota ("Redondeando hacia abajo.").
         */
        internal fun splitList(s: String): Triple<String, String, String?>? {
            val colon = s.indexOf(": ")
            if (colon < 0) return null
            val lead = s.substring(0, colon).trim()
            var list = s.substring(colon + 2).trim().removeSuffix(".")
            var note: String? = null
            val paren = Regex("\\s*\\(([^()]+)\\)$").find(list)
            if (paren != null) {
                note = paren.groupValues[1].replaceFirstChar { it.uppercase() } + "."
                list = list.substring(0, paren.range.first)
            }
            return Triple(lead, list, note)
        }

        /**
         * Los elementos de una enumeración: por ", " y "; " (no dentro de un
         * paréntesis, ni en "×0,25") y por la "y" u "o" que une los dos últimos.
         */
        internal fun items(list: String): List<String> {
            val parts = ArrayList<String>()
            var depth = 0
            var from = 0
            var i = 0
            while (i < list.length) {
                val c = list[i]
                when {
                    c == '(' -> depth++
                    c == ')' -> depth = (depth - 1).coerceAtLeast(0)
                    depth == 0 && (c == ',' || c == ';') && i + 1 < list.length && list[i + 1] == ' ' -> {
                        parts += list.substring(from, i)
                        from = i + 2
                        i++
                    }
                }
                i++
            }
            parts += list.substring(from)
            val out = ArrayList<String>()
            val joiner = Regex("\\s+(?:y|o)\\s+(?=(?:otro )?\\d|×|normal\\b|todos\\b|la mitad\\b|\\p{Lu})")
            for (p in parts) {
                val text = p.trim()
                // La "y"/"o" fuera de paréntesis.
                val depthAt = IntArray(text.length + 1)
                var d = 0
                text.forEachIndexed { k, ch ->
                    if (ch == '(') d++
                    if (ch == ')') d = (d - 1).coerceAtLeast(0)
                    depthAt[k + 1] = d
                }
                val cut = joiner.findAll(text).map { it.range }.filter { depthAt[it.first] == 0 }.toList()
                var at = 0
                for (r in cut) {
                    out += text.substring(at, r.first)
                    at = r.last + 1
                }
                out += text.substring(at)
            }
            return out.map { it.trim().removePrefix("y ").removePrefix("o ").trim() }.filter { it.isNotEmpty() }
        }

        private fun cap(s: String): String = s.replaceFirstChar { it.uppercase() }
    }
}
