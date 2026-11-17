package com.pokemetrics.app.model

/** Cómo se dibuja una celda de la lista. */
enum class CellKind {
    /** Una cifra, alineada a la derecha (las unidades, una encima de otra). */
    NUMBER,

    /** Un stat base: la cifra y, si se quiere, su barrita de color debajo. */
    STAT,

    /** Texto alineado a la izquierda, en una línea o dos ([Cell.sub]). */
    TEXT,

    /** Los tipos, uno encima del otro. */
    TYPES,

    /** Un punto del color de cada tipo (los ×4, más marcados). */
    TYPE_DOTS,

    /** Cuándo se consigue en el juego, con su color. */
    PHASE,
}

enum class ColumnGroup(val label: String) {
    BASICS("Básicos"),
    STATS("Stats base"),
    DEFENSE("Debilidades"),
    EVOLUTION("Evolución"),
    TRAINING("Entrenamiento"),
    BREEDING("Cría"),
    BODY("Físico"),
    GAME("En el juego"),
}

/** Lo que enseña una celda: una línea y, si hace falta, otra más pequeña debajo. */
data class Cell(val text: String, val sub: String? = null)

/** Un tipo dentro de una celda de puntos: [strong] para los ×4. */
data class TypeDot(val type: PokeType, val strong: Boolean)

/** Por qué se ordena la lista: algo de la app ([Metric]) o una de tus fórmulas (0.19.0). */
sealed interface SortKey {
    data class ByMetric(val metric: Metric) : SortKey
    data class ByFormula(val id: Int) : SortKey
}

/** El sentido natural de cada criterio: los stats y tus fórmulas, de mayor a menor. */
val SortKey.descByDefault: Boolean
    get() = when (this) {
        is SortKey.ByMetric -> metric.descByDefault
        is SortKey.ByFormula -> true
    }

/**
 * Una columna elegida para la lista: de las de la app ([ListColumn]) o una de
 * tus fórmulas ([FormulaRef]). Así se guardan, en su orden.
 */
sealed interface ColumnRef

/** Una de tus fórmulas como columna (por su número; si se borra, desaparece). */
data class FormulaRef(val id: Int) : ColumnRef

/** Una columna tal como se dibuja en la tabla: la de la app o la de una fórmula. */
interface TableCol {
    /** Ancho mínimo en dp: si sobra pantalla, se reparte entre todas. */
    val width: Int
    val kind: CellKind
    /** Por qué se ordena al tocar su cabecera (null: por ella no se ordena). */
    val sortKey: SortKey?
    fun headerIn(gen: Int): String
    fun cell(m: Mon, dex: Dex): Cell
    fun stat(m: Mon): Int?
    fun dots(m: Mon): List<TypeDot>
    fun phase(m: Mon): Phase?
}

/**
 * Las columnas que se pueden poner en la lista. Cada una sabe su cabecera, su
 * ancho, cómo se dibuja y qué enseña de cada Pokémon; tocar su cabecera ordena
 * la lista por [sort]. Las cosas nuevas de la app (movimientos, la partida...)
 * se añaden aquí como columnas nuevas.
 */
enum class ListColumn(
    /** El nombre largo, en el editor de columnas. */
    val label: String,
    /** La cabecera (corta). */
    val header: String,
    override val width: Int,
    val group: ColumnGroup,
    override val kind: CellKind,
    /** Por qué se ordena al tocar su cabecera (null: por ella no se ordena). */
    val sort: Metric?,
    val minGen: Int = 1,
    val needsGame: Boolean = false,
) : ColumnRef, TableCol {
    TYPES("Tipos", "Tipos", 56, ColumnGroup.BASICS, CellKind.TYPES, Metric.TYPE),
    REGIONAL("Número de la Pokédex regional", "Reg.", 34, ColumnGroup.BASICS, CellKind.NUMBER, Metric.REGIONAL, needsGame = true),
    GENERATION("Generación en la que apareció", "Gen", 28, ColumnGroup.BASICS, CellKind.NUMBER, Metric.GENERATION),
    CATEGORY("Legendario, singular o bebé", "Clase", 52, ColumnGroup.BASICS, CellKind.TEXT, null),
    COLOR("Color de la Pokédex", "Color", 52, ColumnGroup.BASICS, CellKind.TEXT, null),

    HP("PS", "PS", 30, ColumnGroup.STATS, CellKind.STAT, Metric.HP),
    ATTACK("Ataque", "At", 30, ColumnGroup.STATS, CellKind.STAT, Metric.ATTACK),
    DEFENSE("Defensa", "Df", 30, ColumnGroup.STATS, CellKind.STAT, Metric.DEFENSE),
    SP_ATTACK("Ataque Especial", "AtE", 30, ColumnGroup.STATS, CellKind.STAT, Metric.SP_ATTACK),
    SP_DEFENSE("Defensa Especial", "DfE", 30, ColumnGroup.STATS, CellKind.STAT, Metric.SP_DEFENSE, minGen = 2),
    SPEED("Velocidad", "Vel", 30, ColumnGroup.STATS, CellKind.STAT, Metric.SPEED),
    TOTAL("Total de stats", "Total", 36, ColumnGroup.STATS, CellKind.NUMBER, Metric.TOTAL),
    BEST_ATTACK("Mejor ataque (el mayor de At y AtE)", "Mejor", 36, ColumnGroup.STATS, CellKind.STAT, Metric.BEST_ATTACK),
    PHYSICAL_BULK("Aguante físico (PS × Defensa)", "PS×Df", 48, ColumnGroup.STATS, CellKind.NUMBER, Metric.PHYSICAL_BULK),
    SPECIAL_BULK("Aguante especial (PS × Def. Especial)", "PS×DfE", 50, ColumnGroup.STATS, CellKind.NUMBER, Metric.SPECIAL_BULK),

    WEAK_TYPES("A qué tipos es débil (los ×4, con borde)", "Débil a", 88, ColumnGroup.DEFENSE, CellKind.TYPE_DOTS, Metric.WEAKNESSES),
    WEAKNESSES("Número de debilidades", "Deb.", 32, ColumnGroup.DEFENSE, CellKind.NUMBER, Metric.WEAKNESSES),
    WEAK_X4("Debilidades dobles (×4)", "×4", 26, ColumnGroup.DEFENSE, CellKind.NUMBER, Metric.WEAK_X4),
    RESISTANCES("Resistencias e inmunidades", "Res.", 32, ColumnGroup.DEFENSE, CellKind.NUMBER, Metric.RESISTANCES),
    IMMUNITIES("Inmunidades", "Inm.", 30, ColumnGroup.DEFENSE, CellKind.NUMBER, Metric.IMMUNITIES),

    STAGE("Etapa en su familia (2/3: la segunda de tres)", "Etapa", 34, ColumnGroup.EVOLUTION, CellKind.TEXT, Metric.STAGE),
    EVOLUTIONS_LEFT("Evoluciones que le quedan", "Evos", 32, ColumnGroup.EVOLUTION, CellKind.NUMBER, Metric.EVOLUTIONS_LEFT),
    EVOLVED_FROM("Cómo se llega a él evolucionando", "Desde", 92, ColumnGroup.EVOLUTION, CellKind.TEXT, Metric.EVOLUTION_LEVEL),
    EVOLVES("Cómo evoluciona", "Evoluciona", 96, ColumnGroup.EVOLUTION, CellKind.TEXT, Metric.EVOLVES_AT),

    EVS("EVs que da al derrotarlo", "EVs", 52, ColumnGroup.TRAINING, CellKind.TEXT, Metric.EV_YIELD, minGen = 3),
    GROWTH("Ritmo de subida de nivel", "Subida", 62, ColumnGroup.TRAINING, CellKind.TEXT, Metric.GROWTH),
    CAPTURE_RATE("Ratio de captura (más alto, más fácil)", "Capt.", 34, ColumnGroup.TRAINING, CellKind.NUMBER, Metric.CAPTURE_RATE),
    ABILITIES("Habilidades (debajo, la oculta)", "Habilidades", 132, ColumnGroup.TRAINING, CellKind.TEXT, null, minGen = 3),

    EGG_GROUPS("Grupos huevo", "Huevo", 66, ColumnGroup.BREEDING, CellKind.TEXT, null, minGen = 2),
    EGG_CYCLES("Ciclos para eclosionar el huevo", "Ciclos", 36, ColumnGroup.BREEDING, CellKind.NUMBER, Metric.EGG_CYCLES, minGen = 2),
    MALE_RATE("Proporción de machos (%)", "%♂", 36, ColumnGroup.BREEDING, CellKind.NUMBER, Metric.MALE_RATE, minGen = 2),
    FRIENDSHIP("Amistad base", "Amist.", 38, ColumnGroup.BREEDING, CellKind.NUMBER, Metric.BASE_FRIENDSHIP, minGen = 2),

    WEIGHT("Peso (kg)", "kg", 42, ColumnGroup.BODY, CellKind.NUMBER, Metric.WEIGHT),
    HEIGHT("Altura (m)", "m", 34, ColumnGroup.BODY, CellKind.NUMBER, Metric.HEIGHT),

    PHASE("Cuándo se consigue (aventura, después, intercambio...)", "Cuándo", 54, ColumnGroup.GAME, CellKind.PHASE, Metric.AVAILABILITY, needsGame = true),
    BADGES("Medallas que hacen falta para conseguirlo", "Med.", 32, ColumnGroup.GAME, CellKind.NUMBER, Metric.AVAILABILITY, needsGame = true),
    OBTAIN_LEVEL("Nivel más bajo al que se consigue", "Nv.mín", 42, ColumnGroup.GAME, CellKind.NUMBER, Metric.OBTAIN_LEVEL, needsGame = true),
    WHERE("Dónde se consigue", "Dónde", 124, ColumnGroup.GAME, CellKind.TEXT, Metric.AVAILABILITY, needsGame = true);

    fun availableIn(gen: Int, hasGame: Boolean): Boolean = gen >= minGen && (!needsGame || hasGame)

    override val sortKey: SortKey? get() = sort?.let { SortKey.ByMetric(it) }

    /** En la Gen 1, el Ataque Especial es el Especial. */
    fun labelIn(gen: Int): String = when {
        gen != 1 -> label
        this == SP_ATTACK -> "Especial"
        this == SPECIAL_BULK -> "Aguante especial (PS × Especial)"
        else -> label
    }

    override fun headerIn(gen: Int): String = when {
        gen != 1 -> header
        this == SP_ATTACK -> "Esp"
        this == SPECIAL_BULK -> "PS×Esp"
        else -> header
    }

    /** El valor de las columnas de stat (para la barrita de color). */
    override fun stat(m: Mon): Int? = when (this) {
        HP -> m.hp
        ATTACK -> m.attack
        DEFENSE -> m.defense
        SP_ATTACK -> m.spAttack
        SP_DEFENSE -> m.spDefense
        SPEED -> m.speed
        BEST_ATTACK -> maxOf(m.attack, m.spAttack)
        else -> null
    }

    /** Los tipos de las columnas de tipos y de puntos. */
    override fun dots(m: Mon): List<TypeDot> = when (this) {
        TYPES -> m.types.map { TypeDot(it, false) }
        WEAK_TYPES -> m.weak4.map { TypeDot(it, true) } + m.weak2.map { TypeDot(it, false) }
        else -> emptyList()
    }

    /** Cuándo se consigue (las columnas de fase). */
    override fun phase(m: Mon): Phase? = if (this == PHASE) m.availability?.phase else null

    /** Lo que se lee en la celda. */
    override fun cell(m: Mon, dex: Dex): Cell = when (this) {
        TYPES, WEAK_TYPES -> Cell(dots(m).joinToString(" ") { it.type.name }.ifEmpty { NONE })
        REGIONAL -> Cell(m.regional?.let { it.toString().padStart(3, '0') } ?: NONE)
        GENERATION -> Cell(m.originGen.toString())
        CATEGORY -> Cell(categoryText(m))
        COLOR -> Cell(dex.colorName(m.speciesEntry.col))

        HP, ATTACK, DEFENSE, SP_ATTACK, SP_DEFENSE, SPEED, BEST_ATTACK -> Cell(stat(m).toString())
        TOTAL -> Cell(m.total.toString())
        PHYSICAL_BULK, SPECIAL_BULK, WEAKNESSES, WEAK_X4, RESISTANCES, IMMUNITIES,
        EVOLUTIONS_LEFT, CAPTURE_RATE, EGG_CYCLES, FRIENDSHIP, OBTAIN_LEVEL -> Cell(number(m))

        STAGE -> Cell(if (m.hasFamily) "${m.stage}/${m.lineStages}" else NONE)
        EVOLVED_FROM -> Cell(EvoText.join(m.incoming, m.incoming.size))
        EVOLVES -> Cell(EvoText.join(m.evolutions, m.next.size))

        EVS -> Cell(evText(m))
        GROWTH -> Cell(dex.growthName(m.speciesEntry.grw))
        ABILITIES -> {
            val normal = m.abilities.filter { !it.hidden }.joinToString(" / ") { it.name }
            Cell(normal.ifEmpty { NONE }, m.abilities.firstOrNull { it.hidden }?.name)
        }

        EGG_GROUPS -> {
            val groups = m.speciesEntry.eg.map(dex::eggGroupName)
            Cell(groups.firstOrNull() ?: NONE, groups.getOrNull(1))
        }
        MALE_RATE -> Cell(maleRate(m.genderRate)?.let(::percent) ?: NONE)

        WEIGHT -> Cell(decimal(m.entry.w))
        HEIGHT -> Cell(decimal(m.entry.h))

        PHASE -> Cell(m.availability?.phase?.let(::phaseText) ?: NONE)
        BADGES -> Cell(badgesText(m))
        WHERE -> whereCell(m, dex)
    }

    /** Las columnas numéricas que salen directamente de su métrica. */
    private fun number(m: Mon): String = sort?.value(m)?.let { formatInt(it.toLong()) } ?: NONE

    companion object {
        const val NONE = "—"

        /** Las de siempre: los tipos, los seis stats y el total. */
        val DEFAULT = listOf(TYPES, HP, ATTACK, DEFENSE, SP_ATTACK, SP_DEFENSE, SPEED, TOTAL)

        /**
         * La columna que enseña aquello por lo que se ordena (para ponerla si no
         * está). El número, el regional y el nombre ya se ven a la izquierda.
         */
        fun forMetric(metric: Metric): ListColumn? = when (metric) {
            Metric.NATIONAL, Metric.REGIONAL, Metric.NAME -> null
            Metric.WEAKNESSES -> WEAKNESSES
            Metric.AVAILABILITY -> PHASE
            else -> entries.firstOrNull { it.sort == metric }
        }

        fun phaseText(p: Phase): String = when (p) {
            Phase.PRE -> "Aventura"
            Phase.POST -> "Después"
            Phase.TRADE -> "Interc."
            Phase.NONE -> "No está"
        }

        fun categoryText(m: Mon): String = when (Query.category(m)) {
            Category.MYTHICAL -> "Singular"
            Category.LEGENDARY -> "Legendario"
            Category.BABY -> "Bebé"
            Category.REGULAR -> ""
        }

        private val EV_NAMES = listOf("PS", "At", "Df", "AtE", "DfE", "Vel")

        /** "2 At", "1 PS 1 At" (el número pegado a su stat: no se separan al partir la línea). */
        fun evText(m: Mon): String {
            val evs = m.evs ?: return NONE
            val parts = evs.indices.filter { evs[it] > 0 }.map { "${evs[it]} ${EV_NAMES[it]}" }
            return parts.joinToString(" ").ifEmpty { NONE }
        }

        fun badgesText(m: Mon): String {
            val a = m.availability ?: return NONE
            return when (a.phase) {
                Phase.PRE -> Progress.badgesFor(a)?.toString() ?: NONE
                Phase.POST -> "Post"
                else -> NONE
            }
        }

        /** Dónde se consigue: el sitio y, debajo, cómo (o de qué evoluciona, o de qué huevo sale). */
        fun whereCell(m: Mon, dex: Dex): Cell {
            val a = m.availability ?: return Cell(NONE)
            // Lo de la ranura GBA (Gen 4) no cuenta: solo si no hay otra cosa.
            val own = a.how.filter { it.gba == null }
            val how = own.firstOrNull { a.phase != Phase.PRE || !it.post } ?: own.firstOrNull()
            if (how != null) return Cell(how.where, listOf(how.how, how.lv).filter { it.isNotEmpty() }.joinToString(" · "))
            val via = a.via.firstOrNull()
            if (via != null) {
                val from = dex.species[via.from]?.n ?: "?"
                return when (via.k) {
                    "evo" -> Cell("Evolucionando a $from", via.t?.let { EvoText.short(it) })
                    "egg" -> Cell("Huevo de $from")
                    else -> Cell(from)
                }
            }
            val gba = a.how.firstOrNull { it.gba != null }
            if (a.phase == Phase.NONE && gba != null) return Cell(gba.where, "Con ${gba.gba} en la ranura GBA")
            return Cell(
                when {
                    a.phase == Phase.TRADE && a.fromOtherVersion -> "De " + (a.pairName ?: "la otra edición")
                    a.phase == Phase.TRADE -> "Intercambiando"
                    else -> NONE
                },
            )
        }
    }
}

/** Los métodos de evolución, en corto (para una celda). */
object EvoText {
    /** "Nivel 16" → "Nv. 16"; "Intercambio equipado con Mejora" → "Interc. + Mejora"... */
    fun short(text: String): String {
        val level = Regex("^Nivel (\\d+)").find(text)
        return when {
            level != null && text.contains(", ") -> "Nv. ${level.groupValues[1]}" + text.substringBefore(", ").substring(level.value.length)
            level != null -> "Nv. ${level.groupValues[1]}"
            text.startsWith("Intercambio equipado con ") -> "Interc. + " + text.removePrefix("Intercambio equipado con ")
            text.startsWith("Intercambio por un ") -> "Interc. por " + text.removePrefix("Intercambio por un ")
            text.startsWith("Subir de nivel con mucha amistad") -> "Amistad" + text.removePrefix("Subir de nivel con mucha amistad")
            text.startsWith("Subir de nivel equipado con ") -> text.removePrefix("Subir de nivel equipado con ")
            text.startsWith("Subir de nivel ") -> text.removePrefix("Subir de nivel ").substringBefore(" (").replaceFirstChar { it.uppercase() }
            else -> text
        }
    }

    fun short(e: EvoMethod): String = short(e.text)

    /**
     * Todos los métodos en una celda: uno o dos distintos, tal cual; más, "N
     * evoluciones" ([branches]: en cuántos evoluciona).
     */
    fun join(methods: List<EvoMethod>, branches: Int): String {
        if (methods.isEmpty()) return ListColumn.NONE
        val distinct = methods.map(::short).distinct()
        return if (distinct.size <= 2) distinct.joinToString(" / ") else "$branches evoluciones"
    }
}

/** El tipo en tres letras ("Eléctrico" → "ELÉ"): no se repite ninguna. */
val PokeType.abbr: String get() = name.take(3).uppercase()

/** El nombre de la forma, sin repetir el de la especie: "Rotom Calor" → "Calor". */
fun Mon.formShort(): String? = form?.let { f ->
    f.removePrefix("$name ").removePrefix("Forma ").ifEmpty { f }
}

/** Las columnas que se ven y si la de ordenar está puesta solo de paso (no estaba elegida). */
data class ShownColumn(val column: TableCol, val extra: Boolean)

/** Cómo es la lista: qué columnas se ven (en orden; también tus fórmulas) y si los stats llevan barrita. */
data class ListLayout(
    val columns: List<ColumnRef> = ListColumn.DEFAULT,
    val bars: Boolean = true,
) {
    /**
     * Las que se ven en un contexto (las que no existen en él se saltan, y las
     * fórmulas que ya no están) y, si se ordena por algo que no está, su
     * columna al final, de paso.
     */
    fun shown(gen: Int, hasGame: Boolean, sort: SortKey, book: FormulaBook = FormulaBook.EMPTY): List<ShownColumn> {
        val base = columns.mapNotNull { ref ->
            when (ref) {
                is ListColumn -> ref.takeIf { it.availableIn(gen, hasGame) }
                is FormulaRef -> book.column(ref.id)
            }
        }.map { ShownColumn(it, false) }
        if (base.any { it.column.sortKey == sort }) return base
        val extra: TableCol = when (sort) {
            is SortKey.ByMetric -> ListColumn.forMetric(sort.metric)?.takeIf { it.availableIn(gen, hasGame) }
            is SortKey.ByFormula -> book.column(sort.id)
        } ?: return base
        return base + ShownColumn(extra, true)
    }

    fun shown(gen: Int, hasGame: Boolean, sort: Metric): List<ShownColumn> = shown(gen, hasGame, SortKey.ByMetric(sort))

    /** Las de la app (sin tus fórmulas), para comparar con los juegos de un toque. */
    val fixed: List<ListColumn> get() = columns.filterIsInstance<ListColumn>()

    /** Un juego de un toque: sus columnas y, detrás, tus fórmulas que ya estaban. */
    fun withPreset(p: List<ListColumn>): ListLayout = copy(columns = p + columns.filterIsInstance<FormulaRef>())

    /**
     * Pone o quita una columna. Las de la app van al final; tus fórmulas,
     * delante (tras los tipos): son lo que acabas de pedir, a la vista sin
     * deslizar (luego se mueven en Columnas).
     */
    fun toggle(c: ColumnRef): ListLayout = copy(
        columns = when {
            c in columns -> columns - c
            c is FormulaRef -> columns.toMutableList().apply { add(indexOf(ListColumn.TYPES) + 1, c) }
            else -> columns + c
        },
    )

    /** Sin la columna de una fórmula (al borrarla). */
    fun withoutFormula(id: Int): ListLayout = copy(columns = columns - FormulaRef(id))

    /** Mueve la columna de la posición [from] a [to]. */
    fun move(from: Int, to: Int): ListLayout {
        if (from !in columns.indices || to !in columns.indices || from == to) return this
        val list = columns.toMutableList()
        list.add(to, list.removeAt(from))
        return copy(columns = list)
    }
}

/** Juegos de columnas listos para un uso (se ponen de un toque; luego se retocan). */
enum class ColumnPreset(val label: String, val columns: List<ListColumn>, val needsGame: Boolean = false) {
    STATS("Stats", ListColumn.DEFAULT),
    BATTLE(
        "Combate",
        listOf(ListColumn.TYPES, ListColumn.BEST_ATTACK, ListColumn.SPEED, ListColumn.PHYSICAL_BULK, ListColumn.SPECIAL_BULK, ListColumn.WEAK_TYPES),
    ),
    TRAINING("Entrenar", listOf(ListColumn.TYPES, ListColumn.EVS, ListColumn.GROWTH, ListColumn.CAPTURE_RATE, ListColumn.ABILITIES)),
    EVOLUTION("Evolución", listOf(ListColumn.TYPES, ListColumn.STAGE, ListColumn.EVOLUTIONS_LEFT, ListColumn.EVOLVED_FROM, ListColumn.EVOLVES)),
    BREEDING("Cría", listOf(ListColumn.EGG_GROUPS, ListColumn.EGG_CYCLES, ListColumn.MALE_RATE, ListColumn.FRIENDSHIP, ListColumn.ABILITIES)),
    GAME("En la partida", listOf(ListColumn.TYPES, ListColumn.PHASE, ListColumn.BADGES, ListColumn.OBTAIN_LEVEL, ListColumn.WHERE), needsGame = true),
}
