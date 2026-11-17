@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.filters

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.SportsMma
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.VideogameAsset
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.data.GameJson
import com.pokemetrics.app.model.AbilityWay
import com.pokemetrics.app.model.AttackStyle
import com.pokemetrics.app.model.Bounds
import com.pokemetrics.app.model.Category
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.EvoCat
import com.pokemetrics.app.model.EvoState
import com.pokemetrics.app.model.FilterGroup
import com.pokemetrics.app.model.GenderKind
import com.pokemetrics.app.model.Metric
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.Phase
import com.pokemetrics.app.model.PhaseSplit
import com.pokemetrics.app.model.Pick
import com.pokemetrics.app.model.cycle
import com.pokemetrics.app.model.filterLabel
import com.pokemetrics.app.model.Mark
import com.pokemetrics.app.model.WHEN_PHASES
import com.pokemetrics.app.model.cycleObtainable
import com.pokemetrics.app.model.cyclePhase
import com.pokemetrics.app.model.obtainable
import com.pokemetrics.app.model.toMark
import com.pokemetrics.app.model.Progress
import com.pokemetrics.app.model.Query
import com.pokemetrics.app.model.TextSearch
import com.pokemetrics.app.model.activeFilters
import com.pokemetrics.app.model.cleared
import com.pokemetrics.app.model.decimal
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.FieldLabel
import com.pokemetrics.app.model.FormulaBook
import com.pokemetrics.app.model.ValueRange
import com.pokemetrics.app.ui.formulas.FormulaRangeControl
import com.pokemetrics.app.ui.components.MedalTrack
import com.pokemetrics.app.ui.components.Pills
import com.pokemetrics.app.ui.components.RangeBar
import com.pokemetrics.app.ui.components.Segmented
import com.pokemetrics.app.ui.components.TypeGrid
import com.pokemetrics.app.ui.components.TriLegend
import com.pokemetrics.app.ui.components.TriPill
import com.pokemetrics.app.ui.components.TriPills
import com.pokemetrics.app.ui.components.TriToggleRow
import com.pokemetrics.app.ui.theme.tabular
import kotlin.math.pow
import kotlin.math.roundToInt

private typealias Update = ((Query) -> Query) -> Unit

/**
 * Los filtros, por secciones plegadas: cada una dice en una línea lo que
 * tiene puesto (o "Sin filtrar") y se abre al tocarla. Todo se aplica al
 * momento; abajo, cuántos Pokémon quedan.
 */
@Composable
fun FiltersScreen(vm: DexViewModel, onFormula: (Int?) -> Unit = {}, onBack: () -> Unit) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val book by vm.formulaBook.collectAsStateWithLifecycle()
    val d = dex ?: return
    val gen = ctx.effectiveGen(d)
    val game = ctx.game?.let { d.games[it] }
    val hasGame = game != null
    val update: Update = vm::updateQuery

    val groups = FilterGroup.entries.filter { it.availableIn(gen, hasGame) }
    val chips = query.activeFilters(d, gen, hasGame, book)
    // Las secciones abiertas (sus nombres, separados por comas: así se guarda solo).
    var open by rememberSaveable { mutableStateOf("") }
    val openSet = open.split(',').filter { it.isNotEmpty() }.toSet()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Filtros") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    if (chips.isNotEmpty()) TextButton(onClick = { update { it.cleared() } }) { Text("Quitar todos") }
                },
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Button(
                    onClick = onBack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(
                        if (results.isEmpty()) "Ningún Pokémon cumple todo" else "Ver ${results.size} Pokémon",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            item(key = "leyenda") { TriLegend(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)) }
            items(groups, key = { it.name }) { g ->
                val mine = chips.filter { it.group == g }
                FilterSection(
                    icon = sectionIcon(g),
                    title = if (g == FilterGroup.GAME) "En ${game?.n ?: ""}" else g.label,
                    summary = mine.joinToString(" · ") { it.label }.ifEmpty { null },
                    expanded = g.name in openSet,
                    onToggle = { open = (if (g.name in openSet) openSet - g.name else openSet + g.name).joinToString(",") },
                    onClear = if (mine.isEmpty()) null else ({ update { g.clear(it) } }),
                ) {
                    when (g) {
                        FilterGroup.GAME -> GameFilters(game, mons, query, update)
                        FilterGroup.TYPES -> TypeFilters(d, gen, query, update)
                        FilterGroup.STATS -> StatFilters(gen, mons, query, book, onFormula, update)
                        FilterGroup.DEFENSE -> DefenseFilters(d, gen, mons, query, update)
                        FilterGroup.EVOLUTION -> EvolutionFilters(query, update)
                        FilterGroup.ABILITIES -> AbilityFilters(d, gen, game?.n, mons, query, update)
                        FilterGroup.MOVES -> MoveFilters(d, gen, hasGame, query, update)
                        FilterGroup.TRAINING -> TrainingFilters(d, gen, mons, query, update)
                        FilterGroup.BREEDING -> BreedingFilters(d, mons, query, update)
                        FilterGroup.ORIGIN -> OriginFilters(d, gen, query, update)
                        FilterGroup.BODY -> BodyFilters(mons, query, update)
                    }
                }
            }
        }
    }
}

/**
 * Una sección: el título y, debajo, lo que tiene puesto (en el color de la
 * app) o "Sin filtrar"; a la derecha, quitarlo y la flecha. Abierta, sus
 * controles debajo.
 */
/** El icono de cada sección: para encontrarla de un vistazo. */
private fun sectionIcon(g: FilterGroup): ImageVector = when (g) {
    FilterGroup.GAME -> Icons.Filled.VideogameAsset
    FilterGroup.TYPES -> Icons.Filled.Palette
    FilterGroup.STATS -> Icons.Filled.BarChart
    FilterGroup.DEFENSE -> Icons.Filled.Shield
    FilterGroup.EVOLUTION -> Icons.Filled.AutoAwesome
    FilterGroup.ABILITIES -> Icons.Filled.Psychology
    FilterGroup.MOVES -> Icons.Filled.SportsMma
    FilterGroup.TRAINING -> Icons.Filled.FitnessCenter
    FilterGroup.BREEDING -> Icons.Filled.ChildCare
    FilterGroup.ORIGIN -> Icons.Filled.Star
    FilterGroup.BODY -> Icons.Filled.Straighten
}

@Composable
internal fun FilterSection(
    icon: ImageVector,
    title: String,
    summary: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
    onClear: (() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "flecha")
    Column(
        Modifier
            .fillMaxWidth()
            .animateContentSize(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clickable(onClick = onToggle)
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val active = summary != null
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (active) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    summary ?: "Sin filtrar",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (summary != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (summary != null) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onClear != null) {
                TextButton(onClick = onClear) { Text("Quitar") }
            }
            Icon(
                Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Cerrar" else "Abrir",
                modifier = Modifier
                    .padding(8.dp)
                    .rotate(rotation),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (expanded) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
                content = content,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }
}

// ---- Cada sección

@Composable
private fun GameFilters(game: GameJson?, mons: List<Mon>, q: Query, update: Update) {
    val split = remember(mons) { PhaseSplit.of(mons) }
    val region = game?.region
    FieldLabel(
        "Medallas que tienes",
        hint = when (q.progress) {
            null -> "Toca las que tienes: solo saldrá lo que ya puedes conseguir."
            Progress.FINISHED -> "Historia acabada: lo de la aventura y lo de después (sin intercambios)."
            0 -> "Sin medallas: solo lo que ya puedes conseguir."
            1 -> "Con 1 medalla: solo lo que ya puedes conseguir."
            else -> "Con ${q.progress} medallas: solo lo que ya puedes conseguir."
        },
    )
    MedalTrack(q.progress, Progress.FINISHED) { p -> update { it.copy(progress = p) } }
    FieldLabel("Disponibilidad", hint = "Tachado: solo los que no se consiguen (de otro juego o por evento).")
    TriPill(Phase.NONE.filterLabel(), q.phases.obtainable()) { update { it.copy(phases = it.phases.cycleObtainable()) } }
    if (q.phases.obtainable() != Mark.OUT) {
        // Suyo, 0.16.5: "¿son el mismo invertido?". No: cada uno va en una sola, la primera.
        FieldLabel(
            "Cuándo se consiguen, como pronto",
            hint = "Cada Pokémon va en una sola: cuándo lo tienes por primera vez. Los de la aventura " +
                "siguen ahí después, pero solo salen en «Durante la aventura». Marcar varias las suma.",
        )
        TriPills(
            options = WHEN_PHASES,
            mark = { q.phases.markOf(it) },
            label = { it.filterLabel() },
            onTap = { ph -> update { it.copy(phases = it.phases.cyclePhase(ph)) } },
        )
    }
    FieldLabel(
        "Pokédex",
        hint = if (region == null) "De dónde es, no cuándo se consigue."
        else "De dónde es, no cuándo se consigue: los ${split.total(true)} de la Pokédex de $region. " +
            "Lo de la aventura es todo de aquí, pero no todo lo de aquí es de la aventura (la tabla de abajo).",
    )
    TriPill(
        if (region == null) "En la Pokédex regional" else "En la Pokédex de $region",
        q.regional.toMark(),
    ) { update { it.copy(regional = it.regional.cycle()) } }
    if (region != null) {
        FieldLabel("Cuándo y de dónde", hint = "Todos los del juego, sin los demás filtros. Toca una casilla para ver solo esos.")
        PhaseTable(region, split, q, update)
        game?.story?.let {
            Text(
                it,
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TypeFilters(d: Dex, gen: Int, q: Query, update: Update) {
    TypeGrid(d.typesIn(gen), mark = { q.types.markOf(it.key) }) { t ->
        update {
            val p = it.types.cycle(t.key)
            it.copy(types = p, typesAll = if (p.yes.size < 2) false else it.typesAll)
        }
    }
    if (q.types.yes.size >= 2) {
        FieldLabel("Con los marcados")
        Segmented(
            listOf(false to "Cualquiera de ellos", true to "Todos a la vez"),
            q.typesAll,
            Modifier.fillMaxWidth(),
        ) { all -> update { it.copy(typesAll = all) } }
    }
    FieldLabel("Cuántos tipos tiene")
    Segmented(
        listOf<Pair<Int?, String>>(null to "Da igual", 1 to "Uno", 2 to "Dos"),
        q.typeCount,
        Modifier.fillMaxWidth(),
    ) { n -> update { it.copy(typeCount = n) } }
}

@Composable
private fun StatFilters(gen: Int, mons: List<Mon>, q: Query, book: FormulaBook, onFormula: (Int?) -> Unit, update: Update) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val metrics = listOf(
        Metric.TOTAL, Metric.HP, Metric.ATTACK, Metric.DEFENSE,
        Metric.SP_ATTACK, Metric.SP_DEFENSE, Metric.SPEED, Metric.BEST_ATTACK,
    ).filter { it.availableIn(gen, false) }
    metrics.forEach { m ->
        RangeRow(m, gen, mons, q, open == m.name, onOpen = { open = if (open == m.name) null else m.name }, update = update)
    }
    // Tus fórmulas (suyo, 0.19.0: "combinar varios stats, y que lleguen mínimo a tanto").
    FieldLabel(
        "Tus fórmulas",
        hint = "Varios stats juntos, como quieras, y hasta dónde tienen que llegar: At + Vel desde 200, máx(At, AtE) + Vel…",
    )
    book.formulas.filter { book.has(it.id) }.forEach { f ->
        val key = "f${f.id}"
        FormulaRangeRow(f.id, book, q, open == key, onOpen = { open = if (open == key) null else key }, onEdit = { onFormula(f.id) }, update = update)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clickable { onFormula(null) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text("Nueva fórmula", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    }
    FieldLabel(
        "Estilo de ataque",
        hint = "Físico: más Ataque que At. Esp. Especial: al revés. Mixto: a 10 o menos uno del otro.",
    )
    TriToggleRow(
        listOf(AttackStyle.PHYSICAL to "Físico", AttackStyle.SPECIAL to "Especial", AttackStyle.MIXED to "Mixto"),
        mark = { q.styles.markOf(it) },
    ) { st -> update { it.copy(styles = it.styles.cycle(st)) } }
}

private enum class DefenseMode { WEAK, RESISTS, IMMUNE }

@Composable
private fun DefenseFilters(d: Dex, gen: Int, mons: List<Mon>, q: Query, update: Update) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    RangeRow(Metric.WEAKNESSES, gen, mons, q, open == "w", onOpen = { open = if (open == "w") null else "w" }, update = update)
    RangeRow(Metric.RESISTANCES, gen, mons, q, open == "r", onOpen = { open = if (open == "r") null else "r" }, update = update)
    Spacer(Modifier.height(6.dp))
    TriPill("Con alguna debilidad doble (×4)", q.x4.toMark()) { update { it.copy(x4 = it.x4.cycle()) } }

    var mode by rememberSaveable { mutableStateOf(DefenseMode.WEAK) }
    fun pick(m: DefenseMode, of: Query) = when (m) {
        DefenseMode.WEAK -> of.weakTo
        DefenseMode.RESISTS -> of.resists
        DefenseMode.IMMUNE -> of.immuneTo
    }
    fun label(m: DefenseMode, base: String) = pick(m, q).let { it.yes.size + it.no.size }.let { if (it > 0) "$base · $it" else base }
    FieldLabel(
        "Por tipo",
        hint = when (mode) {
            DefenseMode.WEAK -> "Débil a alguno de los marcados; a los tachados, no."
            DefenseMode.RESISTS -> "Resiste todos los marcados (o es inmune); los tachados, no."
            DefenseMode.IMMUNE -> "Inmune a todos los marcados; a los tachados, no."
        },
    )
    Segmented(
        listOf(
            DefenseMode.WEAK to label(DefenseMode.WEAK, "Débil a"),
            DefenseMode.RESISTS to label(DefenseMode.RESISTS, "Resiste"),
            DefenseMode.IMMUNE to label(DefenseMode.IMMUNE, "Inmune a"),
        ),
        mode,
        Modifier.fillMaxWidth(),
    ) { mode = it }
    Spacer(Modifier.height(10.dp))
    TypeGrid(d.typesIn(gen), mark = { t -> pick(mode, q).markOf(t.key) }) { t ->
        val k = t.key
        update {
            when (mode) {
                DefenseMode.WEAK -> it.copy(weakTo = it.weakTo.cycle(k))
                DefenseMode.RESISTS -> it.copy(resists = it.resists.cycle(k))
                DefenseMode.IMMUNE -> it.copy(immuneTo = it.immuneTo.cycle(k))
            }
        }
    }
}

@Composable
private fun EvolutionFilters(q: Query, update: Update) {
    FieldLabel("Etapa")
    TriToggleRow(
        listOf(1 to "Básico", 2 to "1.ª evolución", 3 to "2.ª evolución"),
        mark = { q.stages.markOf(it) },
    ) { s -> update { it.copy(stages = it.stages.cycle(s)) } }
    FieldLabel("Estado", hint = "Etapa final: ya no evoluciona (también los solitarios). Solitario: ni evoluciona ni viene de otro.")
    TriPills(
        options = EvoState.entries,
        mark = { q.evoStates.markOf(it) },
        label = {
            when (it) {
                EvoState.FINAL -> "Etapa final"
                EvoState.CAN_EVOLVE -> "Puede evolucionar"
                EvoState.ALONE -> "Solitario"
            }
        },
        onTap = { s -> update { it.copy(evoStates = it.evoStates.cycle(s)) } },
    )
    FieldLabel("Evoluciona por")
    TriPills(
        options = EvoCat.entries,
        mark = { q.evolvesBy.markOf(it) },
        label = { it.label },
        onTap = { c -> update { it.copy(evolvesBy = it.evolvesBy.cycle(c)) } },
    )
    FieldLabel("Se llega a él evolucionando por")
    TriPills(
        options = EvoCat.entries,
        mark = { q.reachedBy.markOf(it) },
        label = { it.label },
        onTap = { c -> update { it.copy(reachedBy = it.reachedBy.cycle(c)) } },
    )
}

@Composable
private fun AbilityFilters(d: Dex, gen: Int, gameName: String?, mons: List<Mon>, q: Query, update: Update) {
    val all = remember(mons) {
        mons.flatMap { it.abilities }.distinctBy { it.id }.map { it.id to it.name }
    }
    PickSearch(
        title = "Con alguna de estas",
        hint = if (gen >= 5) "Las tachadas: que no la tenga. La oculta cuenta según lo de abajo." else "Las tachadas: que no la tenga.",
        placeholder = "Buscar una habilidad",
        pick = q.abilities,
        all = all,
        nameOf = { d.abilityName(it) },
        empty = "Ninguna se llama así.",
    ) { p -> update { it.copy(abilities = p(it.abilities)) } }
    // Suyo, 0.19.0: "debo poder poner si permito o no oculta o solo oculta". Las ocultas, desde la Gen 5.
    if (gen >= 5) {
        FieldLabel(
            "La oculta",
            hint = "Cómo tiene que tenerla (y, las tachadas, cómo no)." +
                if (gameName != null) " En $gameName, la oculta solo llega del Dream World o de eventos." else "",
        )
        Segmented(
            AbilityWay.entries.map { it to it.label },
            q.abilityWay,
            Modifier.fillMaxWidth(),
        ) { w -> update { it.copy(abilityWay = w) } }
    }
}

/** Los que aprenden todos los movimientos pedidos y ninguno de los excluidos. */
@Composable
private fun MoveFilters(d: Dex, gen: Int, hasGame: Boolean, q: Query, update: Update) {
    val all = remember(d, gen) { d.movesIn(gen).map { it.id to it.name } }
    PickSearch(
        title = "Aprende todos estos",
        hint = (if (hasGame) "En este juego" else "En algún juego de la Gen $gen") +
            ", de cualquier forma: también por huevo de la especie de la que nace y antes de evolucionar; sin eventos. " +
            "Los tachados: que no los aprenda.",
        placeholder = "Buscar un movimiento",
        pick = q.moves,
        all = all,
        nameOf = { d.moveName(it) },
        empty = "Ninguno se llama así.",
    ) { p -> update { it.copy(moves = p(it.moves)) } }
    // Con juego: que pueda tenerlos con lo que hay en él (suyo, 0.10.0: "lo aprende sin intercambios").
    if (hasGame && q.moves.yes.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        TriPill("Sin intercambios", q.movesInGame.toMark()) { update { it.copy(movesInGame = it.movesInGame.cycle()) } }
        Hint(
            if (q.movesInGame == false) {
                "Tachado: los que solo pueden tener alguno intercambiando o trayendo algo de otro juego."
            } else {
                "Que pueda tenerlos todos con lo que hay en el juego, sin intercambiar ni traer nada de otro juego: él, la MT o el " +
                    "tutor y, en la cría, el padre. En la ficha del movimiento, abierta desde la suya, sale cómo."
            },
        )
    }
}

/**
 * Elegir cosas de una lista larga (habilidades, movimientos) buscándolas: las
 * elegidas, arriba, como opciones con/sin (un toque las excluye; otro, las
 * quita); al buscar, las que encajan, para añadirlas (pedidas).
 */
@Composable
private fun PickSearch(
    title: String,
    hint: String,
    placeholder: String,
    pick: Pick<Int>,
    all: List<Pair<Int, String>>,
    nameOf: (Int) -> String,
    empty: String,
    update: ((Pick<Int>) -> Pick<Int>) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    FieldLabel(title, hint = hint)
    val chosen = (pick.yes + pick.no).sortedBy { TextSearch.normalize(nameOf(it)) }
    if (chosen.isNotEmpty()) {
        TriPills(
            options = chosen,
            mark = { pick.markOf(it) },
            label = nameOf,
            onTap = { id -> update { it.cycle(id) } },
        )
        Spacer(Modifier.height(10.dp))
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        singleLine = true,
    )
    val needle = TextSearch.normalize(text)
    if (needle.isNotEmpty()) {
        val matches = all
            .filter { (id, name) -> id !in pick.yes && id !in pick.no && needle.split(' ').all { w -> w in TextSearch.normalize(name) } }
            .sortedBy { TextSearch.normalize(it.second) }
            .take(16)
        Spacer(Modifier.height(10.dp))
        if (matches.isEmpty()) {
            Text(empty, style = MaterialTheme.typography.bodySmall)
        } else {
            Pills(
                options = matches,
                selected = { false },
                label = { it.second },
                onToggle = { (id, _) ->
                    update { it.with(id, true) }
                    text = ""
                },
            )
        }
    }
}

@Composable
private fun TrainingFilters(d: Dex, gen: Int, mons: List<Mon>, q: Query, update: Update) {
    if (gen >= 3) {
        FieldLabel("Da EVs de", hint = "Al derrotarlo (alguno de los marcados; de los tachados, no).")
        TriToggleRow(
            listOf("PS", "At", "Df", "AtE", "DfE", "Vel").mapIndexed { i, n -> i to n },
            mark = { q.evStats.markOf(it) },
        ) { s -> update { it.copy(evStats = it.evStats.cycle(s)) } }
    }
    FieldLabel("Ritmo de subida de nivel", hint = "De más rápido a más lento.")
    TriPills(
        options = listOf("slow-then-very-fast", "fast", "medium", "medium-slow", "slow", "fast-then-very-slow"),
        mark = { q.growth.markOf(it) },
        label = { d.growthName(it) },
        onTap = { g -> update { it.copy(growth = it.growth.cycle(g)) } },
    )
    Spacer(Modifier.height(8.dp))
    var open by rememberSaveable { mutableStateOf(false) }
    RangeRow(Metric.CAPTURE_RATE, gen, mons, q, open, onOpen = { open = !open }, update = update)
}

@Composable
private fun BreedingFilters(d: Dex, mons: List<Mon>, q: Query, update: Update) {
    val groups = remember(mons) { mons.flatMap { it.speciesEntry.eg }.distinct().sortedBy { d.eggGroupName(it) } }
    FieldLabel("Grupo huevo")
    TriPills(
        options = groups,
        mark = { q.eggGroups.markOf(it) },
        label = { d.eggGroupName(it) },
        onTap = { g -> update { it.copy(eggGroups = it.eggGroups.cycle(g)) } },
    )
    FieldLabel("Sexo")
    TriPills(
        options = GenderKind.entries,
        mark = { q.genders.markOf(it) },
        label = { it.label },
        onTap = { g -> update { it.copy(genders = it.genders.cycle(g)) } },
    )
}

@Composable
private fun OriginFilters(d: Dex, gen: Int, q: Query, update: Update) {
    FieldLabel("Categoría")
    TriPills(
        options = Category.entries,
        mark = { q.categories.markOf(it) },
        label = { it.label },
        onTap = { c -> update { it.copy(categories = it.categories.cycle(c)) } },
    )
    if (gen > 1) {
        FieldLabel("Generación en la que apareció")
        TriToggleRow(
            (1..gen).map { it to "Gen $it" },
            mark = { q.gens.markOf(it) },
        ) { g -> update { it.copy(gens = it.gens.cycle(g)) } }
    }
    FieldLabel("Color de la Pokédex")
    TriPills(
        options = d.json.colors.keys.sortedBy { d.colorName(it) },
        mark = { q.colors.markOf(it) },
        label = { d.colorName(it) },
        dot = ::pokedexColor,
        onTap = { c -> update { it.copy(colors = it.colors.cycle(c)) } },
    )
    Spacer(Modifier.height(8.dp))
    SwitchRow("Incluir las formas (Rotom, Deoxys, Giratina...)", q.showForms) { v -> update { it.copy(showForms = v) } }
}

@Composable
private fun BodyFilters(mons: List<Mon>, q: Query, update: Update) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    RangeRow(Metric.WEIGHT, 5, mons, q, open == "w", onOpen = { open = if (open == "w") null else "w" }, update = update)
    RangeRow(Metric.HEIGHT, 5, mons, q, open == "h", onOpen = { open = if (open == "h") null else "h" }, update = update)
}

/** El color de cada color de la Pokédex, para su muestra. */
private fun pokedexColor(key: String): Color = when (key) {
    "black" -> Color(0xFF2B2B2B)
    "blue" -> Color(0xFF3F74D6)
    "brown" -> Color(0xFF8D6340)
    "gray" -> Color(0xFF9E9E9E)
    "green" -> Color(0xFF4CAF50)
    "pink" -> Color(0xFFF28CB1)
    "purple" -> Color(0xFF9466C9)
    "red" -> Color(0xFFE0453A)
    "white" -> Color(0xFFF5F5F5)
    "yellow" -> Color(0xFFF2CF3A)
    else -> Color.Gray
}

// ---- Piezas

@Composable
internal fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** El nombre corto de cada rango (en una fila no cabe el largo). */
private fun rangeLabel(metric: Metric, gen: Int): String = when (metric) {
    Metric.BEST_ATTACK -> "Mejor ataque (At o AtE)"
    Metric.WEAKNESSES -> "Número de debilidades"
    Metric.RESISTANCES -> "Resistencias e inmunidades"
    Metric.CAPTURE_RATE -> "Ratio de captura"
    else -> metric.labelIn(gen)
}

/**
 * Un rango, plegado en una fila: el nombre y lo que hay puesto
 * ("Cualquiera" si nada). Al tocarla se abre su barra para acotarlo; el
 * dominio sale de los Pokémon del contexto. El peso y la altura van en curva
 * (más precisión en los pequeños, que son casi todos).
 */
@Composable
private fun RangeRow(
    metric: Metric,
    gen: Int,
    mons: List<Mon>,
    q: Query,
    open: Boolean,
    onOpen: () -> Unit,
    update: Update,
) {
    val domain = remember(mons, metric) {
        val values = mons.mapNotNull { metric.value(it)?.roundToInt() }
        if (values.isEmpty()) 0..0 else values.min()..values.max()
    }
    if (domain.first == domain.last) return
    val curve = if (metric == Metric.WEIGHT || metric == Metric.HEIGHT) 2.5f else 1f
    val lo = domain.first
    val hi = domain.last
    fun toPos(v: Int): Float = ((v - lo).toFloat() / (hi - lo)).coerceIn(0f, 1f).pow(1f / curve)
    fun toValue(p: Float): Int = (lo + (hi - lo) * p.coerceIn(0f, 1f).pow(curve)).roundToInt()
    fun format(v: Int): String = when (metric) {
        Metric.WEIGHT -> "${decimal(v)} kg"
        Metric.HEIGHT -> "${decimal(v)} m"
        else -> v.toString()
    }

    val current = q.ranges[metric]
    var range by remember(current, domain) {
        mutableStateOf(toPos(current?.min ?: lo)..toPos(current?.max ?: hi))
    }
    val active = current != null
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clickable(onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                rangeLabel(metric, gen),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (active || open) "${format(toValue(range.start))} – ${format(toValue(range.endInclusive))}" else "Cualquiera",
                style = MaterialTheme.typography.bodyMedium.tabular(),
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            )
            if (active) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "Quitar",
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .size(30.dp)
                        .clip(CircleShape)
                        .clickable { update { it.copy(ranges = it.ranges - metric) } }
                        .padding(6.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (open) {
            RangeBar(
                value = range,
                onChange = { range = it },
                onDone = {
                    val a = toValue(range.start)
                    val b = toValue(range.endInclusive)
                    update {
                        if (a <= lo && b >= hi) it.copy(ranges = it.ranges - metric)
                        else it.copy(ranges = it.ranges + (metric to Bounds(a, b)))
                    }
                },
            )
            Row(Modifier.fillMaxWidth()) {
                Text(format(lo), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(format(hi), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/**
 * Una de tus fórmulas, plegada como los rangos de los stats: su nombre y lo
 * puesto ("≥ 200" o "Cualquiera"); abierta, la barra y las dos cifras, y
 * cuántos quedan. El lápiz la abre para cambiarla.
 */
@Composable
private fun FormulaRangeRow(
    id: Int,
    book: FormulaBook,
    q: Query,
    open: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    update: Update,
) {
    val info = book.info(id) ?: return
    val current = q.formulaRanges[id] ?: ValueRange()
    val active = !current.isEmpty
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clickable(onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(info.formula.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    info.formula.text,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                current.text(),
                style = MaterialTheme.typography.bodyMedium.tabular(),
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            )
            if (active) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "Quitar",
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .size(30.dp)
                        .clip(CircleShape)
                        .clickable { update { it.copy(formulaRanges = it.formulaRanges - id) } }
                        .padding(6.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.Filled.Edit,
                contentDescription = "Cambiar la fórmula",
                modifier = Modifier
                    .padding(start = 2.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onEdit)
                    .padding(6.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val lo = info.lo
        val hi = info.hi
        if (open && lo != null && hi != null) {
            FormulaRangeControl(lo, hi, info.decimals, current) { r ->
                update { if (r.isEmpty) it.copy(formulaRanges = it.formulaRanges - id) else it.copy(formulaRanges = it.formulaRanges + (id to r)) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Una aclaración pequeña debajo de un control. */
@Composable
private fun Hint(text: String) {
    Text(
        text,
        Modifier.padding(top = 6.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
