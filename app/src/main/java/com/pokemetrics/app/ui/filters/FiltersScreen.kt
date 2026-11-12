@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.filters

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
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
import com.pokemetrics.app.model.STAT_NAMES
import com.pokemetrics.app.model.TextSearch
import com.pokemetrics.app.model.activeFilters
import com.pokemetrics.app.model.cleared
import com.pokemetrics.app.model.decimal
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.Caption
import com.pokemetrics.app.ui.components.ChoiceChips
import com.pokemetrics.app.ui.components.Section
import com.pokemetrics.app.ui.components.TypeChips
import kotlinx.coroutines.launch
import kotlin.math.pow
import kotlin.math.roundToInt

private fun <T> Set<T>.toggle(x: T): Set<T> = if (x in this) this - x else this + x

/** Todos los filtros. Se aplican al momento: abajo, cuántos quedan. */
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
    val update: ((Query) -> Query) -> Unit = vm::updateQuery

    val hasGame = game != null
    val groups = FilterGroup.entries.filter { it.availableIn(gen, hasGame) }
    val chips = query.activeFilters(d, gen, hasGame)
    val counts = groups.associateWith { g -> chips.count { it.group == g } }
    val anyActive = counts.values.any { it > 0 }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    /** El "Quitar" de una sección: solo si tiene algo puesto. */
    fun action(g: FilterGroup): (@Composable () -> Unit)? {
        val n = counts[g] ?: 0
        if (n == 0) return null
        val clear: @Composable () -> Unit = {
            TextButton(onClick = { update { g.clear(it) } }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text("Quitar ($n)")
            }
        }
        return clear
    }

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
                    if (anyActive) TextButton(onClick = { update { it.cleared() } }) { Text("Quitar todos") }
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
                    Text(if (results.isEmpty()) "Ningún Pokémon cumple todo" else "Ver ${results.size} Pokémon")
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            // El índice: saltar a una sección; las que tienen algo puesto, marcadas y con cuántos.
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(groups, key = { it.name }) { g ->
                    val n = counts[g] ?: 0
                    FilterChip(
                        selected = n > 0,
                        onClick = { scope.launch { listState.animateScrollToItem(groups.indexOf(g)) } },
                        label = { Text(if (n > 0) "${g.label} · $n" else g.label) },
                    )
                }
            }
            HorizontalDivider()
            LazyColumn(
                Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(groups, key = { it.name }) { g ->
                    val a = action(g)
                    when (g) {
                        FilterGroup.GAME -> GameSection(game?.n ?: "", query, a, update)
                        FilterGroup.TYPES -> TypesSection(d, gen, query, a, update)
                        FilterGroup.STATS -> StatsSection(gen, mons, query, a, update)
                        FilterGroup.DEFENSE -> DefenseSection(d, gen, mons, query, a, update)
                        FilterGroup.EVOLUTION -> EvolutionSection(query, a, update)
                        FilterGroup.ABILITIES -> AbilitiesSection(d, mons, query, a, update)
                        FilterGroup.BODY -> BodySection(mons, query, a, update)
                        FilterGroup.ORIGIN -> OriginSection(gen, query, a, update)
                        FilterGroup.BREEDING -> BreedingSection(d, mons, query, a, update)
                        FilterGroup.TRAINING -> TrainingSection(d, gen, mons, query, a, update)
                    }
                }
            }
        }
    }
}

@Composable
private fun GameSection(name: String, q: Query, action: (@Composable () -> Unit)?, update: ((Query) -> Query) -> Unit) {
    Section("En $name", action = action) {
        Caption("Hasta dónde has llegado (solo lo que ya puedes conseguir)")
        ChoiceChips(
            options = listOf<Int?>(null) + (0..Progress.FINISHED).toList(),
            selected = { it == q.progress },
            label = { it?.let { step -> Progress.label(step) } ?: "Sin límite" },
            onToggle = { p -> update { it.copy(progress = p) } },
        )
        Spacer(Modifier.height(4.dp))
        SwitchRow("Quitar los que solo salen tras la historia", q.hidePost) { v -> update { it.copy(hidePost = v) } }
        SwitchRow("Quitar los que solo se consiguen intercambiando", q.hideTrade) { v -> update { it.copy(hideTrade = v) } }
        SwitchRow("Quitar los que no están en el juego", q.hideMissing) { v -> update { it.copy(hideMissing = v) } }
        SwitchRow("Solo los de la Pokédex regional", q.onlyRegional) { v -> update { it.copy(onlyRegional = v) } }
    }
}

@Composable
private fun TypesSection(d: Dex, gen: Int, q: Query, action: (@Composable () -> Unit)?, update: ((Query) -> Query) -> Unit) {
    val types = d.typesIn(gen)
    Section("Tipos", action = action) {
        Caption("Con el tipo")
        TypeChips(types, q.types) { k -> update { it.copy(types = it.types.toggle(k)) } }
        if (q.types.size >= 2) {
            Spacer(Modifier.height(4.dp))
            ChoiceChips(
                options = listOf(false, true),
                selected = { it == q.typesAll },
                label = { if (it) "Con todos a la vez" else "Con cualquiera de ellos" },
                onToggle = { all -> update { it.copy(typesAll = all) } },
            )
        }
        Caption("Cuántos tipos")
        ChoiceChips(
            options = listOf(1, 2),
            selected = { it == q.typeCount },
            label = { if (it == 1) "Un solo tipo" else "Dos tipos" },
            onToggle = { n -> update { it.copy(typeCount = if (it.typeCount == n) null else n) } },
        )
        Caption("Sin el tipo")
        TypeChips(types, q.typesNot) { k -> update { it.copy(typesNot = it.typesNot.toggle(k)) } }
    }
}

@Composable
private fun StatsSection(gen: Int, mons: List<Mon>, q: Query, action: (@Composable () -> Unit)?, update: ((Query) -> Query) -> Unit) {
    Section("Stats base", subtitle = "Desliza los extremos para acotar", action = action) {
        val metrics = listOf(
            Metric.TOTAL, Metric.HP, Metric.ATTACK, Metric.DEFENSE,
            Metric.SP_ATTACK, Metric.SP_DEFENSE, Metric.SPEED, Metric.BEST_ATTACK,
        ).filter { it.availableIn(gen, false) }
        metrics.forEach { m -> MetricRange(m, gen, mons, q, update) }
        Caption("Estilo de ataque")
        ChoiceChips(
            options = AttackStyle.entries,
            selected = { it == q.style },
            label = { it.label },
            onToggle = { s -> update { it.copy(style = if (it.style == s) null else s) } },
        )
    }
}

@Composable
private fun DefenseSection(d: Dex, gen: Int, mons: List<Mon>, q: Query, action: (@Composable () -> Unit)?, update: ((Query) -> Query) -> Unit) {
    val types = d.typesIn(gen)
    Section("Debilidades y resistencias", subtitle = "Según la tabla de tipos de la generación $gen", action = action) {
        MetricRange(Metric.WEAKNESSES, gen, mons, q, update)
        MetricRange(Metric.RESISTANCES, gen, mons, q, update)
        SwitchRow("Con alguna debilidad doble (×4)", q.hasX4) { v -> update { it.copy(hasX4 = v) } }
        Caption("Débil a (cualquiera de)")
        TypeChips(types, q.weakTo) { k -> update { it.copy(weakTo = it.weakTo.toggle(k)) } }
        Caption("Resiste o es inmune a (todos)")
        TypeChips(types, q.resists) { k -> update { it.copy(resists = it.resists.toggle(k)) } }
        Caption("Inmune a")
        TypeChips(types, q.immuneTo) { k -> update { it.copy(immuneTo = it.immuneTo.toggle(k)) } }
    }
}

@Composable
private fun EvolutionSection(q: Query, action: (@Composable () -> Unit)?, update: ((Query) -> Query) -> Unit) {
    Section("Evolución", action = action) {
        Caption("Etapa")
        ChoiceChips(
            options = listOf(1, 2, 3),
            selected = { it in q.stages },
            label = { listOf("Base", "1.ª evolución", "2.ª evolución")[it - 1] },
            onToggle = { s -> update { it.copy(stages = it.stages.toggle(s)) } },
        )
        Caption("Estado")
        ChoiceChips(
            options = EvoState.entries,
            selected = { it == q.evoState },
            label = { it.label },
            onToggle = { s -> update { it.copy(evoState = if (it.evoState == s) null else s) } },
        )
        Caption("Evoluciona por")
        ChoiceChips(
            options = EvoCat.entries,
            selected = { it in q.evolvesBy },
            label = { it.label },
            onToggle = { c -> update { it.copy(evolvesBy = it.evolvesBy.toggle(c)) } },
        )
        Caption("Se consigue evolucionando por")
        ChoiceChips(
            options = EvoCat.entries,
            selected = { it in q.reachedBy },
            label = { it.label },
            onToggle = { c -> update { it.copy(reachedBy = it.reachedBy.toggle(c)) } },
        )
    }
}

@Composable
private fun AbilitiesSection(d: Dex, mons: List<Mon>, q: Query, action: (@Composable () -> Unit)?, update: ((Query) -> Query) -> Unit) {
    var text by remember { mutableStateOf("") }
    val all = remember(mons) {
        mons.flatMap { it.abilities }.distinctBy { it.id }.sortedBy { TextSearch.normalize(it.name) }
    }
    Section("Habilidades", subtitle = "Los que tienen alguna de las elegidas (también la oculta)", action = action) {
        if (q.abilities.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                q.abilities.map { it to d.abilityName(it) }.sortedBy { it.second }.forEach { (id, name) ->
                    InputChip(
                        selected = true,
                        onClick = { update { it.copy(abilities = it.abilities - id) } },
                        label = { Text(name) },
                        trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "Quitar", modifier = Modifier.width(18.dp)) },
                    )
                }
            }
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
            Spacer(Modifier.height(4.dp))
            if (matches.isEmpty()) {
                Text("Ninguna", style = MaterialTheme.typography.bodySmall)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    matches.forEach { a ->
                        SuggestionChip(
                            onClick = {
                                update { it.copy(abilities = it.abilities + a.id) }
                                text = ""
                            },
                            label = { Text(a.name) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BodySection(mons: List<Mon>, q: Query, action: (@Composable () -> Unit)?, update: ((Query) -> Query) -> Unit) {
    Section("Físico", action = action) {
        MetricRange(Metric.WEIGHT, 5, mons, q, update)
        MetricRange(Metric.HEIGHT, 5, mons, q, update)
    }
}

@Composable
private fun OriginSection(gen: Int, q: Query, action: (@Composable () -> Unit)?, update: ((Query) -> Query) -> Unit) {
    Section("Categoría y origen", action = action) {
        Caption("Categoría")
        ChoiceChips(
            options = Category.entries,
            selected = { it in q.categories },
            label = { it.label },
            onToggle = { c -> update { it.copy(categories = it.categories.toggle(c)) } },
        )
        if (gen > 1) {
            Caption("Generación en la que apareció")
            ChoiceChips(
                options = (1..gen).toList(),
                selected = { it in q.gens },
                label = { "Gen $it" },
                onToggle = { g -> update { it.copy(gens = it.gens.toggle(g)) } },
            )
        }
        SwitchRow("Incluir las formas alternativas (Rotom, Deoxys, Giratina...)", q.showForms) { v ->
            update { it.copy(showForms = v) }
        }
    }
}

@Composable
private fun BreedingSection(d: Dex, mons: List<Mon>, q: Query, action: (@Composable () -> Unit)?, update: ((Query) -> Query) -> Unit) {
    val groups = remember(mons) { mons.flatMap { it.speciesEntry.eg }.distinct().sortedBy { d.eggGroupName(it) } }
    Section("Cría", action = action) {
        Caption("Grupo huevo")
        ChoiceChips(
            options = groups,
            selected = { it in q.eggGroups },
            label = { d.eggGroupName(it) },
            onToggle = { g -> update { it.copy(eggGroups = it.eggGroups.toggle(g)) } },
        )
        Caption("Sexo")
        ChoiceChips(
            options = GenderKind.entries,
            selected = { it in q.genders },
            label = { it.label },
            onToggle = { g -> update { it.copy(genders = it.genders.toggle(g)) } },
        )
    }
}

@Composable
private fun TrainingSection(d: Dex, gen: Int, mons: List<Mon>, q: Query, action: (@Composable () -> Unit)?, update: ((Query) -> Query) -> Unit) {
    Section("Entrenamiento", action = action) {
        if (gen >= 3) {
            Caption("Da EVs de")
            ChoiceChips(
                options = (0..5).toList(),
                selected = { it in q.evStats },
                label = { STAT_NAMES[it] },
                onToggle = { s -> update { it.copy(evStats = it.evStats.toggle(s)) } },
            )
        }
        MetricRange(Metric.CAPTURE_RATE, gen, mons, q, update)
        Caption("Crecimiento")
        val growth = listOf("slow-then-very-fast", "fast", "medium", "medium-slow", "slow", "fast-then-very-slow")
        ChoiceChips(
            options = growth,
            selected = { it in q.growth },
            label = { d.growthName(it) },
            onToggle = { g -> update { it.copy(growth = it.growth.toggle(g)) } },
        )
        Caption("Color de la Pokédex")
        ChoiceChips(
            options = d.json.colors.keys.sortedBy { d.colorName(it) },
            selected = { it in q.colors },
            label = { d.colorName(it) },
            onToggle = { c -> update { it.copy(colors = it.colors.toggle(c)) } },
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/**
 * Un rango para una métrica: el dominio sale de los Pokémon del contexto. El
 * peso y la altura van en curva (más precisión en los pequeños, que son casi
 * todos).
 */
@Composable
private fun MetricRange(metric: Metric, gen: Int, mons: List<Mon>, q: Query, update: ((Query) -> Query) -> Unit) {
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
    Column(Modifier.padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(metric.labelIn(gen), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(
                "${format(toValue(range.start))} – ${format(toValue(range.endInclusive))}",
                style = MaterialTheme.typography.bodyMedium,
                color = if (current != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
            )
        }
        RangeSlider(
            value = range,
            onValueChange = { range = it },
            valueRange = 0f..1f,
            onValueChangeFinished = {
                val a = toValue(range.start)
                val b = toValue(range.endInclusive)
                update {
                    if (a <= lo && b >= hi) it.copy(ranges = it.ranges - metric)
                    else it.copy(ranges = it.ranges + (metric to Bounds(a, b)))
                }
            },
        )
    }
}
