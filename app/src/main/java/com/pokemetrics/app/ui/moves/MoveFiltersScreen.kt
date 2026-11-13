@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.moves

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.AbilityBoost
import com.pokemetrics.app.model.Bounds
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.EffectGroup
import com.pokemetrics.app.model.FixedDamage
import com.pokemetrics.app.model.Hit
import com.pokemetrics.app.model.LearnWay
import com.pokemetrics.app.model.Move
import com.pokemetrics.app.model.MoveCategory
import com.pokemetrics.app.model.MoveEffect
import com.pokemetrics.app.model.MoveFeature
import com.pokemetrics.app.model.MoveFilterGroup
import com.pokemetrics.app.model.MoveQuery
import com.pokemetrics.app.model.MoveStat
import com.pokemetrics.app.model.PowerCase
import com.pokemetrics.app.model.PowerSide
import com.pokemetrics.app.model.Progress
import com.pokemetrics.app.model.StatDir
import com.pokemetrics.app.model.StatKey
import com.pokemetrics.app.model.TargetGroup
import com.pokemetrics.app.model.activeFilters
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.FieldLabel
import com.pokemetrics.app.ui.components.MedalTrack
import com.pokemetrics.app.ui.components.Pills
import com.pokemetrics.app.ui.components.RangeBar
import com.pokemetrics.app.ui.components.ToggleRow
import com.pokemetrics.app.ui.components.TypeGrid
import com.pokemetrics.app.ui.components.TypeMark
import com.pokemetrics.app.ui.components.categoryColor
import com.pokemetrics.app.ui.components.hitColor
import com.pokemetrics.app.ui.components.hitLabel
import com.pokemetrics.app.ui.filters.FilterSection
import com.pokemetrics.app.ui.filters.SwitchRow
import com.pokemetrics.app.ui.theme.tabular
import kotlin.math.roundToInt

private fun <T> Set<T>.toggle(x: T): Set<T> = if (x in this) this - x else this + x

private typealias MoveUpdate = ((MoveQuery) -> MoveQuery) -> Unit

/**
 * Los filtros de los movimientos, como los de los Pokémon: secciones plegadas
 * que dicen en una línea lo que tienen puesto, todo aplicado al momento y,
 * abajo, cuántos quedan. Dentro de una sección, lo marcado suma (cualquiera
 * de ellos), salvo las características (todas a la vez).
 */
@Composable
fun MoveFiltersScreen(vm: DexViewModel, onBack: () -> Unit) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val query by vm.moveQuery.collectAsStateWithLifecycle()
    val moves by vm.moves.collectAsStateWithLifecycle()
    val results by vm.moveResults.collectAsStateWithLifecycle()
    val env by vm.moveEnv.collectAsStateWithLifecycle()
    val version by vm.version.collectAsStateWithLifecycle()
    val d = dex ?: return
    val gen = ctx.effectiveGen(d)
    val game = ctx.game?.let { d.games[it] }
    val hasGame = game != null
    val update: MoveUpdate = vm::updateMoveQuery

    val groups = MoveFilterGroup.entries.filter { it.availableIn(gen, hasGame) }
    val chips = query.activeFilters(d, gen, hasGame)
    var open by rememberSaveable { mutableStateOf("") }
    val openSet = open.split(',').filter { it.isNotEmpty() }.toSet()
    // Lo que existe en esta generación (para no ofrecer opciones que no dan nada).
    val present = remember(moves) { Present(moves, gen) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Filtrar movimientos") },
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
                            0 -> "Ningún movimiento cumple todo"
                            1 -> "Ver 1 movimiento"
                            else -> "Ver ${results.size} movimientos"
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
            items(groups, key = { it.name }) { g ->
                val mine = chips.filter { it.group == g }
                FilterSection(
                    icon = sectionIcon(g),
                    title = if (g == MoveFilterGroup.GAME) "En ${game?.n ?: ""}" else g.label,
                    summary = mine.joinToString(" · ") { it.label }.ifEmpty { null },
                    expanded = g.name in openSet,
                    onToggle = { open = (if (g.name in openSet) openSet - g.name else openSet + g.name).joinToString(",") },
                    onClear = if (mine.isEmpty()) null else ({ update { g.clear(it) } }),
                ) {
                    when (g) {
                        MoveFilterGroup.GAME -> GameFilters(query, env?.access == null, update)
                        MoveFilterGroup.LEARN -> LearnFilters(
                            query,
                            versionName = version?.let { d.version(it)?.n },
                            update = update,
                        )
                        MoveFilterGroup.TYPE -> TypeFilters(d, gen, present, query, update)
                        MoveFilterGroup.EFFECTIVENESS -> EffectivenessFilters(d, gen, query, update)
                        MoveFilterGroup.NUMBERS -> NumberFilters(moves, query, update)
                        MoveFilterGroup.POWER -> PowerFilters(moves, present, query, update)
                        MoveFilterGroup.EFFECTS -> EffectFilters(gen, present, query, update)
                        MoveFilterGroup.FEATURES -> FeatureFilters(gen, present, query, update)
                        MoveFilterGroup.ORIGIN -> OriginFilters(gen, query, update)
                    }
                }
            }
        }
    }
}

/** Lo que hay entre los movimientos de la generación: categorías, efectos, potencias que cambian... */
private class Present(moves: List<Move>, gen: Int) {
    val categories: List<MoveCategory> = MoveCategory.entries.filter { c -> moves.any { it.category == c } }
    val powerCases: Set<PowerCase> = moves.flatMap { it.powerCases }.toSet()
    val fixed: Set<FixedDamage> = moves.mapNotNull { it.fixedKind }.toSet()
    val variableType: Boolean = moves.any { it.variableType }
    val effects: Set<MoveEffect> = moves.flatMap { it.effects }.toSet()
    val stats: List<StatKey> = StatKey.inGen(gen).filter { s -> moves.any { m -> m.statChanges.any { it.second == s.key } } }
    val features: List<MoveFeature> = MoveFeature.entries.filter { f -> gen >= f.sinceGen && moves.any { f.matches(it) } }
    val boosts: List<AbilityBoost> = AbilityBoost.entries.filter { b -> gen >= b.sinceGen && moves.any { b.matches(it) } }
}

private fun sectionIcon(g: MoveFilterGroup): ImageVector = when (g) {
    MoveFilterGroup.GAME -> Icons.Filled.VideogameAsset
    MoveFilterGroup.LEARN -> Icons.Filled.School
    MoveFilterGroup.TYPE -> Icons.Filled.Palette
    MoveFilterGroup.EFFECTIVENESS -> Icons.Filled.TrackChanges
    MoveFilterGroup.NUMBERS -> Icons.Filled.Tune
    MoveFilterGroup.POWER -> Icons.Filled.Bolt
    MoveFilterGroup.EFFECTS -> Icons.Filled.Science
    MoveFilterGroup.FEATURES -> Icons.Filled.Extension
    MoveFilterGroup.ORIGIN -> Icons.Filled.History
}

// ---- Cada sección

@Composable
private fun GameFilters(q: MoveQuery, loading: Boolean, update: MoveUpdate) {
    val p = q.progress
    FieldLabel(
        "Medallas que tienes",
        hint = when (p) {
            null -> "Toca las que tienes: solo saldrán los que ya puedes tener."
            Progress.FINISHED -> "Historia acabada: todos los que se consiguen en el juego."
            else -> "${Progress.label(p)}: solo los que ya puedes tener."
        },
    )
    MedalTrack(q.progress, Progress.FINISHED) { p -> update { it.copy(progress = p) } }
    Hint(
        "Un movimiento se tiene cuando tienes a alguien que lo aprende y, si hace falta, la MT o MO, el tutor " +
            "o la guardería y un padre que lo sepa. " +
            (if (q.ways.isNotEmpty()) "Solo por lo marcado en «Cómo se aprende». " else "") +
            "Sin eventos ni Poké Transfer.",
    )
    if (loading) Hint("Calculando…")
    Spacer(Modifier.height(4.dp))
    SwitchRow("Quitar los que solo se tienen tras la historia", q.hidePost) { v -> update { it.copy(hidePost = v) } }
    SwitchRow("Quitar los que solo se tienen intercambiando", q.hideTrade) { v -> update { it.copy(hideTrade = v) } }
    SwitchRow("Quitar los que no se consiguen en el juego", q.hideMissing) { v -> update { it.copy(hideMissing = v) } }
}

@Composable
private fun LearnFilters(q: MoveQuery, versionName: String?, update: MoveUpdate) {
    FieldLabel(
        "Se aprende",
        hint = (versionName?.let { "En $it" } ?: "En el juego de referencia") + ", de alguna de las formas marcadas.",
    )
    ToggleRow(LearnWay.entries.map { it to it.short }, selected = { it in q.ways }) { w ->
        update { it.copy(ways = it.ways.toggle(w)) }
    }
}

@Composable
private fun TypeFilters(d: Dex, gen: Int, present: Present, q: MoveQuery, update: MoveUpdate) {
    Hint("Un toque: de ese tipo. Otro: sin él (tachado). Otro más: como estaba.")
    Spacer(Modifier.height(8.dp))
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
    FieldLabel("Categoría", hint = if (gen <= 3) "Hasta la Gen 3, la da el tipo." else null)
    Pills(
        options = present.categories,
        selected = { it in q.categories },
        label = { it.label },
        dot = { categoryColor(it) },
        onToggle = { c -> update { it.copy(categories = it.categories.toggle(c)) } },
    )
}

@Composable
private fun EffectivenessFilters(d: Dex, gen: Int, q: MoveQuery, update: MoveUpdate) {
    FieldLabel(
        "Contra un Pokémon de tipo",
        hint = "Uno o dos (como un Pokémon de dos tipos). Con un tercero, se cambia el primero.",
    )
    TypeGrid(d.typesIn(gen), mark = { if (it.key in q.against) TypeMark.ON else TypeMark.OFF }) { t ->
        val k = t.key
        update {
            val list = it.against
            it.copy(
                against = when {
                    k in list -> list - k
                    list.size >= 2 -> listOf(list[1], k)
                    else -> list + k
                },
            )
        }
    }
    FieldLabel("Cómo le llega", hint = if (q.against.isEmpty()) "Elige antes el tipo." else null)
    val colors = Hit.entries.associateWith { hitColor(it) }
    Pills(
        options = Hit.entries,
        selected = { it in q.hits },
        label = { hitLabel(it) },
        dot = { colors.getValue(it) },
        onToggle = { h -> update { it.copy(hits = it.hits.toggle(h)) } },
    )
    Hint(
        "Sin los de estado ni los que cambian de tipo (Poder Oculto, Meteorobola...), y sin contar habilidades. " +
            "Con un tipo elegido, la lista enseña el multiplicador.",
    )
}

@Composable
private fun NumberFilters(moves: List<Move>, q: MoveQuery, update: MoveUpdate) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    MoveStat.entries.forEach { stat ->
        BoundsRow(
            stat = stat,
            moves = moves,
            current = q.ranges[stat],
            open = open == stat.name,
            onOpen = { open = if (open == stat.name) null else stat.name },
        ) { b -> update { if (b == null) it.copy(ranges = it.ranges - stat) else it.copy(ranges = it.ranges + (stat to b)) } }
    }
    Spacer(Modifier.height(4.dp))
    SwitchRow("Solo los que no fallan nunca", q.neverMisses) { v -> update { it.copy(neverMisses = v) } }
    Hint("Sin precisión, contra otro: Rapidez, Golpe Aéreo, Esfera Aural... La probabilidad es la de su efecto (si es seguro, 100 %).")
}

@Composable
private fun PowerFilters(moves: List<Move>, present: Present, q: MoveQuery, update: MoveUpdate) {
    Hint("Los que cambian de potencia por algo. Marca una o varias circunstancias: salen los de cualquiera.")
    PowerSide.entries.forEach { side ->
        val cases = PowerCase.entries.filter { it.side == side && it in present.powerCases }
        if (cases.isEmpty()) return@forEach
        FieldLabel(side.label)
        Pills(
            options = cases,
            selected = { it in q.powerCases },
            label = { it.label.replaceFirstChar { c -> c.uppercase() } },
            onToggle = { c -> update { it.copy(powerCases = it.powerCases.toggle(c)) } },
        )
    }
    // Lo marcado, con sus movimientos: así se ve qué entra en cada grupo.
    val chosen = PowerCase.entries.filter { it in q.powerCases }
    if (chosen.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        chosen.forEach { c ->
            Examples(
                c.label.replaceFirstChar { it.uppercase() },
                c.hint,
                moves.filter { c in it.powerCases },
            )
        }
    }
    if (present.fixed.isNotEmpty()) {
        FieldLabel("Daño que no sale de la potencia")
        Pills(
            options = FixedDamage.entries.filter { it in present.fixed },
            selected = { it in q.fixedDamage },
            label = { it.label },
            onToggle = { f -> update { it.copy(fixedDamage = it.fixedDamage.toggle(f)) } },
        )
        FixedDamage.entries.filter { it in q.fixedDamage }.let { list ->
            if (list.isNotEmpty()) Spacer(Modifier.height(10.dp))
            list.forEach { f -> Examples(f.label, null, moves.filter { it.fixedKind == f }) }
        }
    }
    if (present.variableType) {
        Spacer(Modifier.height(8.dp))
        SwitchRow("Solo los que cambian de tipo", q.variableType) { v -> update { it.copy(variableType = v) } }
        Hint(moves.filter { it.variableType }.joinToString(", ") { it.name } + ".")
    }
}

@Composable
private fun EffectFilters(gen: Int, present: Present, q: MoveQuery, update: MoveUpdate) {
    Hint("Seguros o con probabilidad. Lo marcado suma: salen los que hagan cualquiera de ellas.")
    EffectGroup.entries.forEach { group ->
        val options = MoveEffect.entries.filter { it.group == group && it in present.effects }
        if (options.isEmpty()) return@forEach
        if (group == EffectGroup.OTHER) StatFilters(gen, present, q, update)
        FieldLabel(group.label)
        Pills(
            options = options,
            selected = { it in q.effects },
            label = { it.label },
            onToggle = { e -> update { it.copy(effects = it.effects.toggle(e)) } },
        )
        val hints = options.filter { it in q.effects && it.hint != null }
        if (hints.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            hints.forEach { Hint("${it.label}: ${it.hint}") }
        }
    }
}

/** Los cambios de stats: hacia dónde y de quién, y cuáles (las dos cosas, o solo una). */
@Composable
private fun StatFilters(gen: Int, present: Present, q: MoveQuery, update: MoveUpdate) {
    FieldLabel("Cambios de stats", hint = "Hacia dónde, cuáles, o las dos cosas.")
    ToggleRow(
        listOf(StatDir.UP_SELF to "Sube los suyos", StatDir.DOWN_SELF to "Baja los suyos"),
        selected = { it in q.statDirs },
    ) { dir -> update { it.copy(statDirs = it.statDirs.toggle(dir)) } }
    Spacer(Modifier.height(6.dp))
    ToggleRow(
        listOf(StatDir.DOWN_FOE to "Baja los del rival", StatDir.UP_FOE to "Sube los del rival"),
        selected = { it in q.statDirs },
    ) { dir -> update { it.copy(statDirs = it.statDirs.toggle(dir)) } }
    Spacer(Modifier.height(8.dp))
    Pills(
        options = present.stats,
        selected = { it in q.stats },
        label = { it.labelIn(gen) },
        onToggle = { s -> update { it.copy(stats = it.stats.toggle(s)) } },
    )
}

@Composable
private fun FeatureFilters(gen: Int, present: Present, q: MoveQuery, update: MoveUpdate) {
    FieldLabel("Características", hint = "Todas las marcadas a la vez.")
    Pills(
        options = present.features,
        selected = { it in q.features },
        label = { it.label },
        onToggle = { f ->
            update {
                // Con contacto y sin contacto a la vez no sale nada: marcar uno quita el otro.
                val other = when (f) {
                    MoveFeature.CONTACT -> MoveFeature.NO_CONTACT
                    MoveFeature.NO_CONTACT -> MoveFeature.CONTACT
                    else -> null
                }
                it.copy(features = (it.features - setOfNotNull(other)).toggle(f))
            }
        },
    )
    if (present.boosts.isNotEmpty()) {
        FieldLabel("Los potencia una habilidad", hint = "Del usuario. Cualquiera de las marcadas.")
        Pills(
            options = present.boosts,
            selected = { it in q.boosts },
            label = { it.label },
            onToggle = { b -> update { it.copy(boosts = it.boosts.toggle(b)) } },
        )
        val chosen = present.boosts.filter { it in q.boosts }
        if (chosen.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            chosen.forEach { Hint("${it.label}: ${it.hint}") }
        }
    }
    if (gen >= 3) {
        FieldLabel("A quién va", hint = "En combates dobles y triples.")
        Pills(
            options = TargetGroup.entries,
            selected = { it in q.targets },
            label = { it.label },
            onToggle = { t -> update { it.copy(targets = it.targets.toggle(t)) } },
        )
    }
}

@Composable
private fun OriginFilters(gen: Int, q: MoveQuery, update: MoveUpdate) {
    FieldLabel("Generación en la que apareció")
    ToggleRow((1..gen).map { it to "Gen $it" }, selected = { it in q.gens }) { g ->
        update { it.copy(gens = it.gens.toggle(g)) }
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

/** Un grupo marcado y los movimientos que entran en él (en la generación), para que se vea qué es cada cosa. */
@Composable
private fun Examples(title: String, hint: String?, moves: List<Move>) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text(
            "•",
            Modifier.padding(end = 6.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Column {
            Text(
                buildString {
                    append(title)
                    if (hint != null) append(" (").append(hint.replaceFirstChar { it.lowercase() }).append(")")
                },
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                moves.sortedBy { it.name }.joinToString(", ") { it.name },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Un rango de un número de los movimientos, plegado en una fila: el nombre y lo
 * que hay puesto ("Cualquiera" si nada). Al tocarla se abre su barra; el
 * dominio sale de los movimientos de la generación.
 */
@Composable
private fun BoundsRow(
    stat: MoveStat,
    moves: List<Move>,
    current: Bounds?,
    open: Boolean,
    onOpen: () -> Unit,
    onSet: (Bounds?) -> Unit,
) {
    val domain = remember(moves, stat) {
        val values = moves.mapNotNull { stat.value(it) }
        if (values.isEmpty()) 0..0 else values.min()..values.max()
    }
    if (domain.first == domain.last) return
    val lo = domain.first
    val hi = domain.last
    fun toPos(v: Int): Float = ((v - lo).toFloat() / (hi - lo)).coerceIn(0f, 1f)
    fun toValue(p: Float): Int = (lo + (hi - lo) * p.coerceIn(0f, 1f)).roundToInt()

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
                stat.label,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (active || open) "${stat.format(toValue(range.start))} – ${stat.format(toValue(range.endInclusive))}" else "Cualquiera",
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
                Text(stat.format(lo), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(stat.format(hi), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
