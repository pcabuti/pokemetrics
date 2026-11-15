@file:OptIn(ExperimentalMaterial3Api::class)

package com.pokemetrics.app.ui.abilities

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CatchingPokemon
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.VideogameAsset
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.AbilityEffect
import com.pokemetrics.app.model.AbilityEffectGroup
import com.pokemetrics.app.model.AbilityFilterGroup
import com.pokemetrics.app.model.AbilityInfo
import com.pokemetrics.app.model.AbilityQuery
import com.pokemetrics.app.model.AbilitySlot
import com.pokemetrics.app.model.Bounds
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.Mark
import com.pokemetrics.app.model.Phase
import com.pokemetrics.app.model.Progress
import com.pokemetrics.app.model.WHEN_PHASES
import com.pokemetrics.app.model.activeFilters
import com.pokemetrics.app.model.cycle
import com.pokemetrics.app.model.cycleObtainable
import com.pokemetrics.app.model.cyclePhase
import com.pokemetrics.app.model.filterLabel
import com.pokemetrics.app.model.obtainable
import com.pokemetrics.app.model.toMark
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.FieldLabel
import com.pokemetrics.app.ui.components.MedalTrack
import com.pokemetrics.app.ui.components.RangeBar
import com.pokemetrics.app.ui.components.TriLegend
import com.pokemetrics.app.ui.components.TriPill
import com.pokemetrics.app.ui.components.TriPills
import com.pokemetrics.app.ui.components.TriToggleRow
import com.pokemetrics.app.ui.components.TypeGrid
import com.pokemetrics.app.ui.filters.FilterSection
import com.pokemetrics.app.ui.theme.tabular
import kotlin.math.roundToInt

private typealias AbilityUpdate = ((AbilityQuery) -> AbilityQuery) -> Unit

/**
 * Los filtros de las habilidades (suyo, 0.8.0: "como con los movimientos"):
 * secciones plegadas que dicen en una línea lo que tienen puesto, todo con y
 * sin, en positivo y aplicado al momento; abajo, cuántas quedan.
 */
@Composable
fun AbilityFiltersScreen(vm: DexViewModel, onBack: () -> Unit) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val query by vm.abilityQuery.collectAsStateWithLifecycle()
    val index by vm.abilityIndex.collectAsStateWithLifecycle()
    val results by vm.abilityResults.collectAsStateWithLifecycle()
    val d = dex ?: return
    val gen = ctx.effectiveGen(d)
    val game = ctx.game?.let { d.games[it] }
    val hasGame = game != null
    val update: AbilityUpdate = vm::updateAbilityQuery

    val groups = AbilityFilterGroup.entries.filter { it.availableIn(gen, hasGame) }
    val chips = query.activeFilters(d, gen, hasGame)
    var open by rememberSaveable { mutableStateOf("") }
    val openSet = open.split(',').filter { it.isNotEmpty() }.toSet()
    val infos = remember(index) { index.values.sortedBy { it.ability.n } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Filtrar habilidades") },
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
                        when (results.size) {
                            0 -> "Ninguna habilidad cumple todo"
                            1 -> "Ver 1 habilidad"
                            else -> "Ver ${results.size} habilidades"
                        },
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
                    title = if (g == AbilityFilterGroup.GAME) "En ${game?.n ?: ""}" else g.label,
                    summary = mine.joinToString(" · ") { it.label }.ifEmpty { null },
                    expanded = g.name in openSet,
                    onToggle = { open = (if (g.name in openSet) openSet - g.name else openSet + g.name).joinToString(",") },
                    onClear = if (mine.isEmpty()) null else ({ update { g.clear(it) } }),
                ) {
                    when (g) {
                        AbilityFilterGroup.GAME -> GameFilters(query, update)
                        AbilityFilterGroup.HOLDERS -> HolderFilters(d, gen, infos, query, update)
                        AbilityFilterGroup.EFFECTS -> EffectFilters(gen, infos, query, update)
                        AbilityFilterGroup.ORIGIN -> OriginFilters(gen, query, update)
                    }
                }
            }
        }
    }
}

private fun sectionIcon(g: AbilityFilterGroup): ImageVector = when (g) {
    AbilityFilterGroup.GAME -> Icons.Filled.VideogameAsset
    AbilityFilterGroup.HOLDERS -> Icons.Filled.CatchingPokemon
    AbilityFilterGroup.EFFECTS -> Icons.Filled.Science
    AbilityFilterGroup.ORIGIN -> Icons.Filled.History
}

// ---- Cada sección

@Composable
private fun GameFilters(q: AbilityQuery, update: AbilityUpdate) {
    val p = q.progress
    FieldLabel(
        "Medallas que tienes",
        hint = when (p) {
            null -> "Toca las que tienes: solo saldrán las que ya puede tener alguno de tus Pokémon."
            Progress.FINISHED -> "Historia acabada: todas las que se consiguen en el juego."
            else -> "${Progress.label(p)}: solo las que ya puedes tener."
        },
    )
    MedalTrack(q.progress, Progress.FINISHED) { s -> update { it.copy(progress = s) } }
    FieldLabel("Disponibilidad", hint = "Tachado: solo las que no se consiguen (hace falta un evento o traerlo de otro juego).")
    TriPill(Phase.NONE.filterLabel(), q.phases.obtainable()) { update { it.copy(phases = it.phases.cycleObtainable()) } }
    if (q.phases.obtainable() != Mark.OUT) {
        FieldLabel("Cuándo se tienen")
        TriPills(
            options = WHEN_PHASES,
            mark = { q.phases.markOf(it) },
            label = { it.filterLabel() },
            onTap = { ph -> update { it.copy(phases = it.phases.cyclePhase(ph)) } },
        )
    }
    Hint(
        "Una habilidad se tiene cuando consigues un Pokémon que la tenga como habilidad normal. Las ocultas no " +
            "cuentan (llegan en la 5.ª generación): solo venían del Dream World, ya cerrado, o de eventos.",
    )
}

@Composable
private fun HolderFilters(d: Dex, gen: Int, infos: List<AbilityInfo>, q: AbilityQuery, update: AbilityUpdate) {
    if (gen >= 5) {
        FieldLabel("Cómo la tienen", hint = "Marcado: alguno la tiene así. Tachado: ninguno.")
        TriToggleRow(
            listOf(AbilitySlot.NORMAL to "Como normal", AbilitySlot.HIDDEN to "Como oculta"),
            mark = { q.slots.markOf(it) },
        ) { s -> update { it.copy(slots = it.slots.cycle(s)) } }
    }
    FieldLabel("De qué tipo son", hint = "Marcados: la tiene alguno de esos tipos. Tachados: ninguno de esos tipos.")
    TypeGrid(d.typesIn(gen), mark = { q.types.markOf(it.key) }) { t ->
        update { it.copy(types = it.types.cycle(t.key)) }
    }
    Spacer(Modifier.height(4.dp))
    CountRow(infos, q.count) { b -> update { it.copy(count = b) } }
    TriPill("De una sola familia", q.oneFamily.toMark()) { update { it.copy(oneFamily = it.oneFamily.cycle()) } }
    Hint("De una sola familia: todos los que la tienen son de la misma familia evolutiva (Multitipo, Ausente...).")
}

/** Lo que hacen, en tres grupos; debajo, las que entran en cada opción marcada. */
@Composable
private fun EffectFilters(gen: Int, infos: List<AbilityInfo>, q: AbilityQuery, update: AbilityUpdate) {
    Hint("Salen las que hagan alguna de las pedidas y ninguna de las tachadas.")
    val present = remember(infos) { infos.flatMap { it.effects }.toSet() }
    AbilityEffectGroup.entries.forEach { group ->
        val options = AbilityEffect.entries.filter { it.group == group && it in present }
        if (options.isEmpty()) return@forEach
        FieldLabel(group.label)
        TriPills(
            options = options,
            mark = { q.effects.markOf(it) },
            label = { it.labelIn(gen) },
            onTap = { e -> update { it.copy(effects = it.effects.cycle(e)) } },
        )
        val marked = options.filter { it in q.effects.yes || it in q.effects.no }
        if (marked.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            marked.forEach { e -> Examples(e.labelIn(gen), infos.filter { e in it.effects }.map { it.ability.n }) }
        }
    }
}

@Composable
private fun OriginFilters(gen: Int, q: AbilityQuery, update: AbilityUpdate) {
    FieldLabel("Generación en la que apareció")
    TriToggleRow((3..gen).map { it to "Gen $it" }, mark = { q.gens.markOf(it) }) { g ->
        update { it.copy(gens = it.gens.cycle(g)) }
    }
}

// ---- Piezas

@Composable
private fun Hint(text: String) {
    Text(
        text,
        Modifier.padding(top = 6.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Una opción marcada y las habilidades que entran en ella. */
@Composable
private fun Examples(title: String, names: List<String>) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text(
            "•",
            Modifier.padding(end = 6.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Column {
            Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            Text(
                names.sorted().joinToString(", "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Cuántos Pokémon la tienen: una fila con lo puesto ("Cualquiera" si nada);
 * al tocarla se abre la barra, con el dominio de las habilidades del contexto.
 */
@Composable
private fun CountRow(infos: List<AbilityInfo>, current: Bounds?, onSet: (Bounds?) -> Unit) {
    val domain = remember(infos) {
        val values = infos.map { it.count }
        if (values.isEmpty()) 0..0 else values.min()..values.max()
    }
    if (domain.first == domain.last) return
    val lo = domain.first
    val hi = domain.last
    fun toPos(v: Int): Float = ((v - lo).toFloat() / (hi - lo)).coerceIn(0f, 1f)
    fun toValue(p: Float): Int = (lo + (hi - lo) * p.coerceIn(0f, 1f)).roundToInt()

    var open by rememberSaveable { mutableStateOf(false) }
    var range by remember(current, domain) {
        mutableStateOf(toPos(current?.min ?: lo)..toPos(current?.max ?: hi))
    }
    val active = current != null
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clickable { open = !open },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Cuántos Pokémon la tienen", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(
                if (active || open) "${toValue(range.start)} – ${toValue(range.endInclusive)}" else "Cualquiera",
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
                        .clickable { onSet(null) }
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
                    onSet(if (a <= lo && b >= hi) null else Bounds(a, b))
                },
            )
            Row(Modifier.fillMaxWidth()) {
                Text(lo.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(hi.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
