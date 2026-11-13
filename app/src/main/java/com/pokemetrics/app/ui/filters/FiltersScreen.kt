@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.filters

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.pokemetrics.app.model.Progress
import com.pokemetrics.app.model.Query
import com.pokemetrics.app.model.TextSearch
import com.pokemetrics.app.model.activeFilters
import com.pokemetrics.app.model.cleared
import com.pokemetrics.app.model.decimal
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.FieldLabel
import com.pokemetrics.app.ui.components.MedalTrack
import com.pokemetrics.app.ui.components.Pills
import com.pokemetrics.app.ui.components.RangeBar
import com.pokemetrics.app.ui.components.RemovableChip
import com.pokemetrics.app.ui.components.Segmented
import com.pokemetrics.app.ui.components.ToggleRow
import com.pokemetrics.app.ui.components.TypeGrid
import com.pokemetrics.app.ui.components.TypeMark
import com.pokemetrics.app.ui.theme.tabular
import kotlin.math.pow
import kotlin.math.roundToInt

private fun <T> Set<T>.toggle(x: T): Set<T> = if (x in this) this - x else this + x

private typealias Update = ((Query) -> Query) -> Unit

/**
 * Los filtros, por secciones plegadas: cada una dice en una línea lo que
 * tiene puesto (o "Sin filtrar") y se abre al tocarla. Todo se aplica al
 * momento; abajo, cuántos Pokémon quedan.
 */
@Composable
fun FiltersScreen(vm: DexViewModel, onBack: () -> Unit) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val d = dex ?: return
    val gen = ctx.effectiveGen(d)
    val game = ctx.game?.let { d.games[it] }
    val hasGame = game != null
    val update: Update = vm::updateQuery

    val groups = FilterGroup.entries.filter { it.availableIn(gen, hasGame) }
    val chips = query.activeFilters(d, gen, hasGame)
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
                        FilterGroup.GAME -> GameFilters(query, update)
                        FilterGroup.TYPES -> TypeFilters(d, gen, query, update)
                        FilterGroup.STATS -> StatFilters(gen, mons, query, update)
                        FilterGroup.DEFENSE -> DefenseFilters(d, gen, mons, query, update)
                        FilterGroup.EVOLUTION -> EvolutionFilters(query, update)
                        FilterGroup.ABILITIES -> AbilityFilters(d, mons, query, update)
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
private fun GameFilters(q: Query, update: Update) {
    FieldLabel(
        "Medallas que tienes",
        hint = when (q.progress) {
            null -> "Toca las que tienes: solo saldrá lo que ya puedes conseguir."
            Progress.FINISHED -> "Historia acabada: todo lo que se consigue en el juego."
            0 -> "Sin medallas: solo lo que ya puedes conseguir."
            1 -> "Con 1 medalla: solo lo que ya puedes conseguir."
            else -> "Con ${q.progress} medallas: solo lo que ya puedes conseguir."
        },
    )
    MedalTrack(q.progress, Progress.FINISHED) { p -> update { it.copy(progress = p) } }
    Spacer(Modifier.height(12.dp))
    SwitchRow("Solo los de la Pokédex regional", q.onlyRegional) { v -> update { it.copy(onlyRegional = v) } }
    SwitchRow("Quitar los que salen tras la historia", q.hidePost) { v -> update { it.copy(hidePost = v) } }
    SwitchRow("Quitar los que solo se consiguen intercambiando", q.hideTrade) { v -> update { it.copy(hideTrade = v) } }
    SwitchRow("Quitar los que no están en el juego", q.hideMissing) { v -> update { it.copy(hideMissing = v) } }
}

@Composable
private fun TypeFilters(d: Dex, gen: Int, q: Query, update: Update) {
    Text(
        "Un toque: con ese tipo. Otro: sin él (tachado). Otro más: como estaba.",
        Modifier.padding(bottom = 10.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    TypeGrid(
        d.typesIn(gen),
        mark = { t ->
            when (t.key) {
                in q.types -> TypeMark.ON
                in q.typesNot -> TypeMark.OUT
                else -> TypeMark.OFF
            }
        },
    ) { t ->
        val k = t.key
        update {
            when (k) {
                in it.types -> it.copy(types = it.types - k, typesNot = it.typesNot + k)
                in it.typesNot -> it.copy(typesNot = it.typesNot - k)
                else -> it.copy(types = it.types + k)
            }
        }
    }
    if (q.types.size >= 2) {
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
private fun StatFilters(gen: Int, mons: List<Mon>, q: Query, update: Update) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val metrics = listOf(
        Metric.TOTAL, Metric.HP, Metric.ATTACK, Metric.DEFENSE,
        Metric.SP_ATTACK, Metric.SP_DEFENSE, Metric.SPEED, Metric.BEST_ATTACK,
    ).filter { it.availableIn(gen, false) }
    metrics.forEach { m ->
        RangeRow(m, gen, mons, q, open == m.name, onOpen = { open = if (open == m.name) null else m.name }, update = update)
    }
    FieldLabel("Estilo de ataque")
    Segmented(
        listOf<Pair<AttackStyle?, String>>(
            null to "Da igual",
            AttackStyle.PHYSICAL to "Físico",
            AttackStyle.SPECIAL to "Especial",
            AttackStyle.MIXED to "Mixto",
        ),
        q.style,
        Modifier.fillMaxWidth(),
    ) { s -> update { it.copy(style = s) } }
    Text(
        when (q.style) {
            AttackStyle.PHYSICAL -> "Más Ataque que Ataque Especial."
            AttackStyle.SPECIAL -> "Más Ataque Especial que Ataque."
            AttackStyle.MIXED -> "Ataque y Ataque Especial a 10 o menos uno del otro."
            null -> "Según su Ataque y su Ataque Especial."
        },
        Modifier.padding(top = 6.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private enum class DefenseMode { WEAK, RESISTS, IMMUNE }

@Composable
private fun DefenseFilters(d: Dex, gen: Int, mons: List<Mon>, q: Query, update: Update) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    RangeRow(Metric.WEAKNESSES, gen, mons, q, open == "w", onOpen = { open = if (open == "w") null else "w" }, update = update)
    RangeRow(Metric.RESISTANCES, gen, mons, q, open == "r", onOpen = { open = if (open == "r") null else "r" }, update = update)
    SwitchRow("Con alguna debilidad doble (×4)", q.hasX4) { v -> update { it.copy(hasX4 = v) } }

    var mode by rememberSaveable { mutableStateOf(DefenseMode.WEAK) }
    fun set(m: DefenseMode, of: Query) = when (m) {
        DefenseMode.WEAK -> of.weakTo
        DefenseMode.RESISTS -> of.resists
        DefenseMode.IMMUNE -> of.immuneTo
    }
    fun label(m: DefenseMode, base: String) = set(m, q).size.let { if (it > 0) "$base · $it" else base }
    FieldLabel(
        "Por tipo",
        hint = when (mode) {
            DefenseMode.WEAK -> "Débil a alguno de los marcados."
            DefenseMode.RESISTS -> "Resiste todos los marcados (o es inmune)."
            DefenseMode.IMMUNE -> "Inmune a todos los marcados."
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
    TypeGrid(d.typesIn(gen), mark = { t -> if (t.key in set(mode, q)) TypeMark.ON else TypeMark.OFF }) { t ->
        val k = t.key
        update {
            when (mode) {
                DefenseMode.WEAK -> it.copy(weakTo = it.weakTo.toggle(k))
                DefenseMode.RESISTS -> it.copy(resists = it.resists.toggle(k))
                DefenseMode.IMMUNE -> it.copy(immuneTo = it.immuneTo.toggle(k))
            }
        }
    }
}

@Composable
private fun EvolutionFilters(q: Query, update: Update) {
    FieldLabel("Etapa")
    ToggleRow(
        listOf(1 to "Básico", 2 to "1.ª evolución", 3 to "2.ª evolución"),
        selected = { it in q.stages },
    ) { s -> update { it.copy(stages = it.stages.toggle(s)) } }
    FieldLabel("Estado")
    Pills(
        options = EvoState.entries,
        selected = { it == q.evoState },
        label = {
            when (it) {
                EvoState.FINAL -> "Ya no evoluciona"
                EvoState.CAN_EVOLVE -> "Puede evolucionar"
                EvoState.ALONE -> "Sin familia"
            }
        },
        onToggle = { s -> update { it.copy(evoState = if (it.evoState == s) null else s) } },
    )
    FieldLabel("Evoluciona por")
    Pills(
        options = EvoCat.entries,
        selected = { it in q.evolvesBy },
        label = { it.label },
        onToggle = { c -> update { it.copy(evolvesBy = it.evolvesBy.toggle(c)) } },
    )
    FieldLabel("Se llega a él evolucionando por")
    Pills(
        options = EvoCat.entries,
        selected = { it in q.reachedBy },
        label = { it.label },
        onToggle = { c -> update { it.copy(reachedBy = it.reachedBy.toggle(c)) } },
    )
}

@Composable
private fun AbilityFilters(d: Dex, mons: List<Mon>, q: Query, update: Update) {
    var text by rememberSaveable { mutableStateOf("") }
    val all = remember(mons) {
        mons.flatMap { it.abilities }.distinctBy { it.id }.sortedBy { TextSearch.normalize(it.name) }
    }
    FieldLabel("Con alguna de estas", hint = "También cuenta la oculta.")
    if (q.abilities.isNotEmpty()) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            q.abilities.map { it to d.abilityName(it) }.sortedBy { it.second }.forEach { (id, name) ->
                RemovableChip(name) { update { it.copy(abilities = it.abilities - id) } }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Buscar una habilidad") },
        singleLine = true,
    )
    val needle = TextSearch.normalize(text)
    if (needle.isNotEmpty()) {
        val matches = all.filter { it.id !in q.abilities && needle in TextSearch.normalize(it.name) }.take(16)
        Spacer(Modifier.height(10.dp))
        if (matches.isEmpty()) {
            Text("Ninguna se llama así.", style = MaterialTheme.typography.bodySmall)
        } else {
            Pills(
                options = matches,
                selected = { false },
                label = { it.name },
                onToggle = { a ->
                    update { it.copy(abilities = it.abilities + a.id) }
                    text = ""
                },
            )
        }
    }
}

/** Los que aprenden todos los movimientos elegidos (en el juego, o en algún juego de la generación). */
@Composable
private fun MoveFilters(d: Dex, gen: Int, hasGame: Boolean, q: Query, update: Update) {
    var text by rememberSaveable { mutableStateOf("") }
    val all = remember(d, gen) { d.movesIn(gen).sortedBy { TextSearch.normalize(it.name) } }
    FieldLabel(
        "Aprende todos estos",
        hint = if (hasGame) "En este juego, de cualquier forma (nivel, MT/MO, huevo, tutor); sin eventos."
        else "En algún juego de la Gen $gen, de cualquier forma; sin eventos.",
    )
    if (q.moves.isNotEmpty()) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            q.moves.map { it to d.moveName(it) }.sortedBy { it.second }.forEach { (id, name) ->
                RemovableChip(name) { update { it.copy(moves = it.moves - id) } }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Buscar un movimiento") },
        singleLine = true,
    )
    val needle = TextSearch.normalize(text)
    if (needle.isNotEmpty()) {
        val matches = all.filter { it.id !in q.moves && needle.split(' ').all { w -> w in TextSearch.normalize(it.name) } }.take(16)
        Spacer(Modifier.height(10.dp))
        if (matches.isEmpty()) {
            Text("Ninguno se llama así.", style = MaterialTheme.typography.bodySmall)
        } else {
            Pills(
                options = matches,
                selected = { false },
                label = { it.name },
                onToggle = { mv ->
                    update { it.copy(moves = it.moves + mv.id) }
                    text = ""
                },
            )
        }
    }
}

@Composable
private fun TrainingFilters(d: Dex, gen: Int, mons: List<Mon>, q: Query, update: Update) {
    if (gen >= 3) {
        FieldLabel("Da EVs de", hint = "Al derrotarlo (alguno de los marcados).")
        ToggleRow(
            listOf("PS", "At", "Df", "AtE", "DfE", "Vel").mapIndexed { i, n -> i to n },
            selected = { it in q.evStats },
        ) { s -> update { it.copy(evStats = it.evStats.toggle(s)) } }
    }
    FieldLabel("Ritmo de subida de nivel", hint = "De más rápido a más lento.")
    Pills(
        options = listOf("slow-then-very-fast", "fast", "medium", "medium-slow", "slow", "fast-then-very-slow"),
        selected = { it in q.growth },
        label = { d.growthName(it) },
        onToggle = { g -> update { it.copy(growth = it.growth.toggle(g)) } },
    )
    Spacer(Modifier.height(8.dp))
    var open by rememberSaveable { mutableStateOf(false) }
    RangeRow(Metric.CAPTURE_RATE, gen, mons, q, open, onOpen = { open = !open }, update = update)
}

@Composable
private fun BreedingFilters(d: Dex, mons: List<Mon>, q: Query, update: Update) {
    val groups = remember(mons) { mons.flatMap { it.speciesEntry.eg }.distinct().sortedBy { d.eggGroupName(it) } }
    FieldLabel("Grupo huevo")
    Pills(
        options = groups,
        selected = { it in q.eggGroups },
        label = { d.eggGroupName(it) },
        onToggle = { g -> update { it.copy(eggGroups = it.eggGroups.toggle(g)) } },
    )
    FieldLabel("Sexo")
    Pills(
        options = GenderKind.entries,
        selected = { it in q.genders },
        label = { it.label },
        onToggle = { g -> update { it.copy(genders = it.genders.toggle(g)) } },
    )
}

@Composable
private fun OriginFilters(d: Dex, gen: Int, q: Query, update: Update) {
    FieldLabel("Categoría")
    Pills(
        options = Category.entries,
        selected = { it in q.categories },
        label = { it.label },
        onToggle = { c -> update { it.copy(categories = it.categories.toggle(c)) } },
    )
    if (gen > 1) {
        FieldLabel("Generación en la que apareció")
        ToggleRow(
            (1..gen).map { it to "Gen $it" },
            selected = { it in q.gens },
        ) { g -> update { it.copy(gens = it.gens.toggle(g)) } }
    }
    FieldLabel("Color de la Pokédex")
    Pills(
        options = d.json.colors.keys.sortedBy { d.colorName(it) },
        selected = { it in q.colors },
        label = { d.colorName(it) },
        dot = ::pokedexColor,
        onToggle = { c -> update { it.copy(colors = it.colors.toggle(c)) } },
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
