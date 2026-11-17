@file:OptIn(ExperimentalMaterial3Api::class)

package com.pokemetrics.app.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.Bounds
import com.pokemetrics.app.model.DayTime
import com.pokemetrics.app.model.GbaGame
import com.pokemetrics.app.model.Mark
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.Pick
import com.pokemetrics.app.model.Progress
import com.pokemetrics.app.model.STAT_NAMES
import com.pokemetrics.app.model.Season
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.ZoneFilterGroup
import com.pokemetrics.app.model.ZoneMethod
import com.pokemetrics.app.model.ZoneQuery
import com.pokemetrics.app.model.activeFilters
import com.pokemetrics.app.model.cycle
import com.pokemetrics.app.model.toMark
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.builds.MonSearch
import com.pokemetrics.app.ui.components.FieldLabel
import com.pokemetrics.app.ui.components.Pills
import com.pokemetrics.app.ui.components.PokeImage
import com.pokemetrics.app.ui.components.RangeBar
import com.pokemetrics.app.ui.components.TriLegend
import com.pokemetrics.app.ui.components.TriPill
import com.pokemetrics.app.ui.components.TriPills
import com.pokemetrics.app.ui.filters.FilterSection
import com.pokemetrics.app.ui.filters.SwitchRow
import com.pokemetrics.app.ui.theme.evColor
import com.pokemetrics.app.ui.theme.tabular
import java.time.LocalDate
import kotlin.math.roundToInt

private typealias ZoneUpdate = ((ZoneQuery) -> ZoneQuery) -> Unit

/**
 * Los filtros de las zonas (0.16.0, suyo: "una buscadora de zonas de entreno de
 * la hostia... que pueda hacer mucho fine tuning"): qué EVs quieres (y cuáles
 * no), cuánto de cada uno, cuándo juegas, cómo los encuentras y de qué nivel
 * son. Como todos: secciones plegadas, con y sin, aplicado al momento.
 */
@Composable
fun ZoneFiltersScreen(vm: DexViewModel, onBack: () -> Unit) {
    val query by vm.zoneQuery.collectAsStateWithLifecycle()
    val zones by vm.zones.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val z = zones
    val d = dex
    val update: ZoneUpdate = vm::updateZoneQuery
    val byId = remember(mons) { mons.associateBy { it.id } }
    val isWhite = z?.isWhite ?: true
    val chips = query.activeFilters(isWhite) { byId[it]?.displayName ?: "?" }
    var open by rememberSaveable { mutableStateOf(ZoneFilterGroup.EVS.name) }
    val openSet = open.split(',').filter { it.isNotEmpty() }.toSet()
    val methods = remember(d, ctx.game) {
        val keys = d?.zones(ctx.game)?.flatMap { zone -> zone.methods.map { it.key } }?.toSet().orEmpty()
        ZoneMethod.entries.filter { it.key in keys }
    }
    // Hay sitios donde no se entrena (Zona Safari, árboles de miel: solo en Perla).
    val untrainable = remember(d, ctx.game) {
        methods.any { !it.repeatable } || d?.zones(ctx.game)?.any { it.safari } == true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Buscar zonas") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver") }
                },
                actions = {
                    if (chips.isNotEmpty()) {
                        TextButton(onClick = { update { ZoneQuery(text = it.text, sort = it.sort) } }) { Text("Quitar todos") }
                    }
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
                    val n = z?.results?.size ?: 0
                    Text(
                        when (n) {
                            0 -> "Ninguna zona cumple todo"
                            1 -> "Ver 1 zona"
                            else -> "Ver $n zonas"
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
            items(ZoneFilterGroup.entries, key = { it.name }) { g ->
                val mine = chips.filter { it.group == g }
                FilterSection(
                    icon = sectionIcon(g),
                    title = g.label,
                    summary = mine.joinToString(" · ") { it.label }.ifEmpty { null },
                    expanded = g.name in openSet,
                    onToggle = { open = (if (g.name in openSet) openSet - g.name else openSet + g.name).joinToString(",") },
                    onClear = if (mine.isEmpty()) null else ({ update { g.clear(it) } }),
                ) {
                    when (g) {
                        ZoneFilterGroup.EVS -> EvFilters(untrainable, query, update)
                        ZoneFilterGroup.TUNE -> TuneFilters(untrainable, query, update)
                        ZoneFilterGroup.WHEN -> WhenFilters(isWhite, z?.progress, query, update)
                        ZoneFilterGroup.WHERE -> WhereFilters(methods, untrainable, query, update)
                        ZoneFilterGroup.WILD -> WildFilters(mons, byId, d?.let { ctx.effectiveGen(it) } ?: 5, query, update)
                    }
                }
            }
        }
    }
}

private fun sectionIcon(g: ZoneFilterGroup): ImageVector = when (g) {
    ZoneFilterGroup.EVS -> Icons.Filled.FitnessCenter
    ZoneFilterGroup.TUNE -> Icons.Filled.Tune
    ZoneFilterGroup.WHEN -> Icons.Filled.Schedule
    ZoneFilterGroup.WHERE -> Icons.Filled.Map
    ZoneFilterGroup.WILD -> Icons.Filled.Pets
}

// ---- Cada sección

@Composable
private fun EvFilters(untrainable: Boolean, q: ZoneQuery, update: ZoneUpdate) {
    Hint(
        "Marca lo que quieres entrenar: salen las zonas donde alguien da EVs de eso, primero donde más " +
            "apariciones dan solo eso. Tachado: donde nadie da nada de ese stat. Lo de «solo eso», en Afinar.",
    )
    Spacer(Modifier.height(8.dp))
    TriPills(
        options = (0..5).toList(),
        mark = { q.evs.markOf(it) },
        label = { STAT_NAMES[it] },
        dot = { evColor(it) },
        onTap = { s -> update { it.copy(evs = it.evs.cycle(s)).forTraining(untrainable) } },
    )
    if (untrainable) {
        Hint("Al pedir EVs se pone también «Se puede entrenar» (en Dónde y cómo): sin la Zona Safari ni los árboles de miel. Se puede quitar.")
    }
}

@Composable
private fun TuneFilters(untrainable: Boolean, q: ZoneQuery, update: ZoneUpdate) {
    Hint(
        "El % de apariciones que dan solo ese stat. Por ejemplo, la Ruta 2 de Blanco: 80 % solo Ataque " +
            "(Patrat y Lillipup) y 20 % solo Velocidad (Purrloin).",
    )
    (0..5).forEach { s ->
        PctRow("Solo ${STAT_NAMES[s]}", q.only[s], dot = { evColor(s) }) { b ->
            update { it.copy(only = if (b == null) it.only - s else it.only + (s to b)).forTraining(untrainable) }
        }
    }
    if (q.evs.yes.isNotEmpty()) {
        PctRow("Solo lo que pides (${q.evs.yes.sorted().joinToString(" o ") { STAT_NAMES[it] }})", q.useful) { b ->
            update { it.copy(useful = b).forTraining(untrainable) }
        }
    }
}

@Composable
private fun WhenFilters(isWhite: Boolean, progress: Int?, q: ZoneQuery, update: ZoneUpdate) {
    if (isWhite) {
        val now = Season.ofMonth(LocalDate.now().monthValue)
        FieldLabel("Estación", hint = "En Blanco cambia cada mes. Con todas, cada zona sale una vez por cada tabla distinta.")
        val options = listOf(ZoneQuery.NOW) + Season.entries.map { it.key } + listOf(ALL)
        Pills(
            options,
            selected = { (q.season ?: ALL) == it },
            label = {
                when (it) {
                    ZoneQuery.NOW -> "Ahora (${now.label.lowercase()})"
                    ALL -> "Todas"
                    else -> Season.of(it)?.label ?: it
                }
            },
        ) { k -> update { it.copy(season = if (k == ALL) null else k) } }
        Hint(Season.entries.joinToString(" · ") { "${it.label}: ${it.months}" })
    } else {
        FieldLabel("Momento del día", hint = "Por la hora de la DS. Con todos, cada zona sale una vez por cada tabla distinta.")
        Pills(
            listOf(ALL) + DayTime.entries.map { it.key },
            selected = { (q.time ?: ALL) == it },
            label = { if (it == ALL) "Todos" else DayTime.of(it)?.let { t -> "${t.short} (${t.hours.removePrefix("de ")})" } ?: it },
        ) { k -> update { it.copy(time = if (k == ALL) null else k) } }
        FieldLabel(
            "Tras la Pokédex Nacional",
            hint = if (progress != null && progress < Progress.FINISHED) "Cuentan cuando tus medallas dicen Fin (historia acabada)." else null,
        )
        Text("Juego de GBA en la ranura de la DS", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(6.dp))
        Pills(GbaGame.entries, { it == q.gba }, { it.label }) { g -> update { it.copy(gba = g) } }
        Spacer(Modifier.height(4.dp))
        SwitchRow("Con el Pokéradar", q.radar) { on -> update { it.copy(radar = on) } }
        SwitchRow("Con la aparición masiva (la de ese día en esa ruta)", q.swarm) { on -> update { it.copy(swarm = on) } }
    }
}

@Composable
private fun WhereFilters(methods: List<ZoneMethod>, untrainable: Boolean, q: ZoneQuery, update: ZoneUpdate) {
    FieldLabel("Cómo los encuentras", hint = "Marcado: solo eso. Tachado: todo menos eso.")
    TriPills(
        options = methods,
        mark = { q.methods.markOf(it) },
        label = { it.label },
        onTap = { m -> update { it.copy(methods = it.methods.cycle(m)) } },
    )
    Hint("Hierba oscura: a veces salen dos a la vez (combate doble), de más nivel. La hierba que se mueve, las nubes de polvo, las sombras y el agua que se mueve: solo en esas manchas.")
    // En Blanco se puede entrenar en todas: no sale (salvo si quedó puesto de Perla, para poder quitarlo).
    if (untrainable || q.trainable != null) {
        FieldLabel("Para entrenar", hint = "Donde los combates se repiten: ni la Zona Safari (no hay combates) ni los árboles de miel (uno de vez en cuando). Tachado: solo esos.")
        TriPill("Se puede entrenar", q.trainable.toMark()) { update { it.copy(trainable = it.trainable.cycle()) } }
    }
}

@Composable
private fun WildFilters(mons: List<Mon>, byId: Map<Int, Mon>, gen: Int, q: ZoneQuery, update: ZoneUpdate) {
    LevelRow(q.levels) { b -> update { it.copy(levels = b) } }
    FieldLabel("Un Pokémon", hint = "Las zonas donde sale (o, tachado, donde no sale).")
    val chosen = q.mon?.let { byId[it] }
    if (chosen == null) {
        MonSearch(mons, placeholder = "Nombre o número", max = 6) { m -> update { it.copy(mon = m.id, monIn = true) } }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PokeImage(Sprites.icon(chosen.id, gen), Modifier.size(36.dp))
            Spacer(Modifier.width(6.dp))
            TriPill(if (q.monIn == false) "No sale ${chosen.displayName}" else "Sale ${chosen.displayName}", q.monIn.toMark()) {
                update { it.copy(monIn = if (it.monIn == true) false else true) }
            }
            Spacer(Modifier.weight(1f))
            Icon(
                Icons.Filled.Close,
                contentDescription = "Quitar",
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable { update { it.copy(mon = null, monIn = null) } }
                    .padding(6.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---- Piezas

private const val ALL = "all"

@Composable
private fun Hint(text: String) {
    Text(
        text,
        Modifier.padding(top = 6.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Un % de 0 a 100 acotado: una fila con lo puesto ("Cualquiera" si nada); al
 * tocarla se abre la barra (de 5 en 5).
 */
@Composable
private fun PctRow(label: String, current: Bounds?, dot: (() -> Color)? = null, onSet: (Bounds?) -> Unit) {
    RangeRow(label, current, 0, 100, step = 5, unit = " %", dot = dot, onSet = onSet)
}

/** Los niveles de los salvajes: entre cuánto y cuánto. */
@Composable
private fun LevelRow(current: Bounds?, onSet: (Bounds?) -> Unit) {
    RangeRow("Nivel de los salvajes", current, 1, 75, step = 1, unit = "", onSet = onSet)
}

@Composable
private fun RangeRow(
    label: String,
    current: Bounds?,
    lo: Int,
    hi: Int,
    step: Int,
    unit: String,
    dot: (() -> Color)? = null,
    onSet: (Bounds?) -> Unit,
) {
    fun toPos(v: Int): Float = ((v - lo).toFloat() / (hi - lo)).coerceIn(0f, 1f)
    fun toValue(p: Float): Int = ((lo + (hi - lo) * p.coerceIn(0f, 1f)) / step).roundToInt() * step
    var open by rememberSaveable(label) { mutableStateOf(false) }
    var range by remember(current) { mutableStateOf(toPos(current?.min ?: lo)..toPos(current?.max ?: hi)) }
    val active = current != null
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clickable { open = !open },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (dot != null) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(dot()),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(
                if (active || open) "${toValue(range.start).coerceAtLeast(lo)}$unit – ${toValue(range.endInclusive).coerceAtMost(hi)}$unit"
                else "Cualquiera",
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
                    val a = toValue(range.start).coerceAtLeast(lo)
                    val b = toValue(range.endInclusive).coerceAtMost(hi)
                    onSet(if (a <= lo && b >= hi) null else Bounds(a, b))
                },
            )
            Row(Modifier.fillMaxWidth()) {
                Text("$lo$unit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text("$hi$unit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
