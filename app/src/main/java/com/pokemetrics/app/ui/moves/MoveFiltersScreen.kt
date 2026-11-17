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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Adjust
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CatchingPokemon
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
import androidx.compose.material3.OutlinedTextField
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
import com.pokemetrics.app.model.LearnerFilter
import com.pokemetrics.app.model.Mark
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.MonLearn
import com.pokemetrics.app.model.MonLearnWay
import com.pokemetrics.app.model.Move
import com.pokemetrics.app.model.MoveEnv
import com.pokemetrics.app.model.Phase
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.TextSearch
import com.pokemetrics.app.model.cycle
import com.pokemetrics.app.model.filterLabel
import com.pokemetrics.app.model.WHEN_PHASES
import com.pokemetrics.app.model.cycleObtainable
import com.pokemetrics.app.model.cyclePhase
import com.pokemetrics.app.model.obtainable
import com.pokemetrics.app.model.toMark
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
import com.pokemetrics.app.ui.components.RangeBar
import com.pokemetrics.app.ui.components.TypeGrid
import com.pokemetrics.app.ui.components.PokeImage
import com.pokemetrics.app.ui.components.TriLegend
import com.pokemetrics.app.ui.components.TriPill
import com.pokemetrics.app.ui.components.TriPills
import com.pokemetrics.app.ui.components.TriToggleRow
import com.pokemetrics.app.ui.components.categoryColor
import com.pokemetrics.app.ui.components.hitColor
import com.pokemetrics.app.ui.components.hitLabel
import com.pokemetrics.app.ui.filters.FilterSection
import com.pokemetrics.app.ui.theme.tabular
import kotlin.math.roundToInt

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
    val mons by vm.mons.collectAsStateWithLifecycle()
    val d = dex ?: return
    val gen = ctx.effectiveGen(d)
    val game = ctx.game?.let { d.games[it] }
    val hasGame = game != null
    val update: MoveUpdate = vm::updateMoveQuery
    val versionName = version?.let { d.version(it)?.n }

    val groups = MoveFilterGroup.entries.filter { it.availableIn(gen, hasGame) }
    val learnerName = query.learner?.let { l -> mons.firstOrNull { it.id == l.mon }?.displayName }
    val chips = query.activeFilters(d, gen, hasGame, learnerName)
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
            item(key = "leyenda") { TriLegend(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)) }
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
                        MoveFilterGroup.LEARN -> LearnFilters(query, versionName, update)
                        MoveFilterGroup.LEARNER -> LearnerFilters(d, ctx.label(d), mons, env, versionName, query, update)
                        MoveFilterGroup.TYPE -> TypeFilters(d, gen, present, query, update)
                        MoveFilterGroup.SIMPLE -> SimpleFilters(moves, query, update)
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
    MoveFilterGroup.LEARNER -> Icons.Filled.CatchingPokemon
    MoveFilterGroup.TYPE -> Icons.Filled.Palette
    MoveFilterGroup.SIMPLE -> Icons.Filled.Adjust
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
    MedalTrack(q.progress, Progress.FINISHED) { s -> update { it.copy(progress = s) } }
    FieldLabel("Disponibilidad", hint = "Tachado: solo los que no se consiguen (hace falta un evento o traerlo de otro juego).")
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
        "Un movimiento se tiene cuando tienes a alguien que lo aprende y, si hace falta, la MT o MO, el tutor " +
            "o la guardería y un padre que lo sepa. " +
            (if (q.ways.yes.isNotEmpty()) "Solo por lo pedido en «Cómo se aprende». " else "") +
            "Sin eventos ni nada traído de otro juego.",
    )
    if (loading) Hint("Calculando…")
}

@Composable
private fun LearnFilters(q: MoveQuery, versionName: String?, update: MoveUpdate) {
    FieldLabel(
        "Se aprende",
        hint = (versionName?.let { "En $it" } ?: "En el juego de referencia") +
            ", por alguien: de alguna de las formas pedidas y de ninguna de las tachadas.",
    )
    TriToggleRow(LearnWay.entries.map { it to it.short }, mark = { q.ways.markOf(it) }) { w ->
        update { it.copy(ways = it.ways.cycle(w)) }
    }
}

/**
 * Lo aprende un Pokémon: buscarlo y elegirlo; luego, si lo aprende o no y, si
 * lo aprende, de qué formas sí y de cuáles no (con cuántos de cada una).
 */
@Composable
private fun LearnerFilters(
    d: Dex,
    contextLabel: String,
    mons: List<Mon>,
    env: MoveEnv?,
    versionName: String?,
    q: MoveQuery,
    update: MoveUpdate,
) {
    val l = q.learner
    if (l == null) {
        var text by rememberSaveable { mutableStateOf("") }
        FieldLabel(
            "Elige un Pokémon",
            hint = "Salen los movimientos que puede aprender" + (versionName?.let { " en $it" } ?: "") + ".",
        )
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Nombre o número") },
            singleLine = true,
        )
        val needle = TextSearch.normalize(text)
        if (needle.isNotEmpty()) {
            val number = text.trim().toIntOrNull()
            // Primero los que empiezan así (Gabite antes que Kangaskhan).
            val found = mons.filter { TextSearch.matches(it, needle, number) }
                .sortedBy { if (TextSearch.normalize(it.displayName).startsWith(needle)) 0 else 1 }
                .take(8)
            Spacer(Modifier.height(6.dp))
            if (found.isEmpty()) {
                Hint("Ninguno se llama así.")
            } else {
                found.forEach { m ->
                    MonPickRow(m) {
                        update { it.copy(learner = LearnerFilter(m.id)) }
                        text = ""
                    }
                }
            }
        }
        return
    }
    val mon = mons.firstOrNull { it.id == l.mon }
    Spacer(Modifier.height(4.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (mon != null) {
            PokeImage(Sprites.icon(mon.id, mon.gen), Modifier.size(40.dp))
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                mon?.displayName ?: d.byId[l.mon]?.n ?: "?",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            if (mon != null) {
                Text(
                    "N.º ${mon.number}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        TextButton(onClick = { update { it.copy(learner = null) } }) { Text("Cambiar") }
    }
    if (mon == null) {
        Hint("No está en $contextLabel: no sale ningún movimiento.")
        return
    }
    Spacer(Modifier.height(8.dp))
    TriPill("Lo aprende", l.learns.toMark()) {
        update { mq -> mq.copy(learner = mq.learner?.let { f -> f.copy(learns = f.learns.cycle()) }) }
    }
    if (l.learns == null) Hint("Marcado: los que aprende. Tachado: los que no.")
    if (l.learns == true) {
        val counts = remember(env, l.mon) {
            val byMove = env?.learnerWays?.invoke(l.mon).orEmpty()
            MonLearnWay.entries.associateWith { w -> byMove.count { w in it.value } }
        }
        FieldLabel("Cómo", hint = "De alguna de las formas pedidas y de ninguna de las tachadas.")
        TriPills(
            options = MonLearnWay.entries.filter { (counts[it] ?: 0) > 0 || it in l.ways.yes || it in l.ways.no },
            mark = { l.ways.markOf(it) },
            label = { "${it.label} ${counts[it] ?: 0}" },
            onTap = { w -> update { it.copy(learner = it.learner?.let { f -> f.copy(ways = f.ways.cycle(w)) }) } },
        )
        Hint(
            "Huevo: también los de la especie de la que nace. Antes de evolucionar: los que solo aprenden sus " +
                "preevoluciones (hay que enseñárselos antes).",
        )
        // Con juego: si se puede con lo que hay en él (suyo, 0.10.0: "lo aprende sin intercambios").
        if (env != null && env.access != null) {
            val inGame = remember(env, l.mon, l.ways) {
                env.learnerRoutes?.invoke(l.mon).orEmpty().values.count { routes ->
                    routes.any { it.way in l.ways.no } == false && MonLearn.admitted(routes, l.ways).any { it.inGame }
                }
            }
            FieldLabel("En $contextLabel")
            TriPill("Sin intercambios $inGame", l.inGame.toMark()) {
                update { mq -> mq.copy(learner = mq.learner?.let { f -> f.copy(inGame = f.inGame.cycle()) }) }
            }
            Hint(
                when (l.inGame) {
                    false -> "Tachado: los que solo puede tener intercambiando o trayendo algo de otro juego."
                    else -> "Los que puede tener con lo que hay en $contextLabel, sin intercambiar ni traer nada de otro juego: " +
                        "él, la MT o el tutor y, en la cría, el padre. En la tabla, la columna «Cómo» dice cómo."
                },
            )
        }
    }
}

/** Un Pokémon para elegir en el buscador: su icono, su nombre y su número. */
@Composable
private fun MonPickRow(m: Mon, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PokeImage(Sprites.icon(m.id, m.gen), Modifier.size(32.dp))
        Spacer(Modifier.width(8.dp))
        Text(m.displayName, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(
            m.number.toString(),
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TypeFilters(d: Dex, gen: Int, present: Present, q: MoveQuery, update: MoveUpdate) {
    TypeGrid(d.typesIn(gen), mark = { q.types.markOf(it.key) }) { t ->
        update { it.copy(types = it.types.cycle(t.key)) }
    }
    FieldLabel("Categoría", hint = if (gen <= 3) "Hasta la Gen 3, la da el tipo." else null)
    TriPills(
        options = present.categories,
        mark = { q.categories.markOf(it) },
        label = { it.label },
        dot = { categoryColor(it) },
        onTap = { c -> update { it.copy(categories = it.categories.cycle(c)) } },
    )
}

@Composable
private fun EffectivenessFilters(d: Dex, gen: Int, q: MoveQuery, update: MoveUpdate) {
    FieldLabel(
        "Contra un Pokémon de tipo",
        hint = "Uno o dos (como un Pokémon de dos tipos). Con un tercero, se cambia el primero.",
    )
    TypeGrid(d.typesIn(gen), mark = { if (it.key in q.against) Mark.ON else Mark.OFF }) { t ->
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
    TriPills(
        options = Hit.entries,
        mark = { q.hits.markOf(it) },
        label = { hitLabel(it) },
        dot = { colors.getValue(it) },
        onTap = { h -> update { it.copy(hits = it.hits.cycle(h)) } },
    )
    Hint(
        "Sin los de estado ni los que cambian de tipo (Poder Oculto, Meteorobola...), y sin contar habilidades. " +
            "Con un tipo elegido, la lista enseña el multiplicador.",
    )
}

/**
 * Ataques simples (suyo, 0.18.5: "un filtro de ataques simples, es decir,
 * ataques sin efectos secundarios, y/o de potencia fija"): los dos juntos, el
 * golpe y nada más, siempre igual. Tachados, todos los demás, también los de
 * estado (suyo, 0.18.6: "un filtro y su inverso SIEMPRE debe dar el total").
 */
@Composable
private fun SimpleFilters(moves: List<Move>, q: MoveQuery, update: MoveUpdate) {
    val total = moves.size
    val only = remember(moves) { moves.count { it.onlyDamage } }
    val fixed = remember(moves) { moves.count { it.fixedPower } }
    val both = remember(moves) { moves.count { it.onlyDamage && it.fixedPower } }
    TriPill("Solo el golpe", q.onlyDamage.toMark()) { update { it.copy(onlyDamage = it.onlyDamage.cycle()) } }
    Hint(
        "Hace daño y nada más ($only de $total): ni estados ni retroceder, ni cambios de stats, ni absorber, " +
            "ni daño al usuario, ni cargar o descansar un turno, ni robar o quitar objetos, ni romper pantallas, " +
            "ni bloquearse varios turnos, ni fallar si no se cumple algo. La prioridad, los críticos y los " +
            "varios golpes sí valen. Tachado: los otros ${total - only}, también los de estado.",
    )
    Spacer(Modifier.height(8.dp))
    TriPill("Potencia fija", q.fixedPower.toMark()) { update { it.copy(fixedPower = it.fixedPower.cycle()) } }
    Hint(
        "Siempre la misma ($fixed de $total): ni según el peso, los PS, el clima, el turno o el azar, ni de 2 a 5 " +
            "golpes, ni daño fijo ni fulminantes. Terremoto y Surf sí cuentan (el doble contra quien se esconde, " +
            "no). Tachado: los otros ${total - fixed}, también los de estado.",
    )
    Hint("Con los dos, los ataques simples de verdad: $both.")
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
    Spacer(Modifier.height(8.dp))
    TriPill("Acierta siempre", q.neverMisses.toMark()) { update { it.copy(neverMisses = it.neverMisses.cycle()) } }
    Hint(
        "Sin precisión, contra otro: Rapidez, Golpe Aéreo, Esfera Aural... Tachado: todos los demás (los que " +
            "pueden fallar y los que no van contra otro, como Danza Espada). " +
            "La probabilidad es la de su efecto (si es seguro, 100 %).",
    )
}

@Composable
private fun PowerFilters(moves: List<Move>, present: Present, q: MoveQuery, update: MoveUpdate) {
    Hint("Los que cambian de potencia por algo: salen los de cualquiera de las pedidas y de ninguna de las tachadas.")
    PowerSide.entries.forEach { side ->
        val cases = PowerCase.entries.filter { it.side == side && it in present.powerCases }
        if (cases.isEmpty()) return@forEach
        FieldLabel(side.label)
        TriPills(
            options = cases,
            mark = { q.powerCases.markOf(it) },
            label = { it.label.replaceFirstChar { c -> c.uppercase() } },
            onTap = { c -> update { it.copy(powerCases = it.powerCases.cycle(c)) } },
        )
    }
    // Lo marcado, con sus movimientos: así se ve qué entra en cada grupo.
    val chosen = PowerCase.entries.filter { it in q.powerCases.yes || it in q.powerCases.no }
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
        TriPills(
            options = FixedDamage.entries.filter { it in present.fixed },
            mark = { q.fixedDamage.markOf(it) },
            label = { it.label },
            onTap = { f -> update { it.copy(fixedDamage = it.fixedDamage.cycle(f)) } },
        )
        FixedDamage.entries.filter { it in q.fixedDamage.yes || it in q.fixedDamage.no }.let { list ->
            if (list.isNotEmpty()) Spacer(Modifier.height(10.dp))
            list.forEach { f -> Examples(f.label, null, moves.filter { it.fixedKind == f }) }
        }
    }
    if (present.variableType) {
        FieldLabel("Tipo")
        TriPill("Su tipo cambia", q.variableType.toMark()) { update { it.copy(variableType = it.variableType.cycle()) } }
        Hint(moves.filter { it.variableType }.joinToString(", ") { it.name } + ".")
    }
}

@Composable
private fun EffectFilters(gen: Int, present: Present, q: MoveQuery, update: MoveUpdate) {
    Hint("Seguros o con probabilidad: salen los que hagan alguna de las pedidas y ninguna de las tachadas.")
    EffectGroup.entries.forEach { group ->
        val options = MoveEffect.entries.filter { it.group == group && it in present.effects }
        if (options.isEmpty()) return@forEach
        if (group == EffectGroup.OTHER) StatFilters(gen, present, q, update)
        FieldLabel(group.label)
        TriPills(
            options = options,
            mark = { q.effects.markOf(it) },
            label = { it.label },
            onTap = { e -> update { it.copy(effects = it.effects.cycle(e)) } },
        )
        val hints = options.filter { (it in q.effects.yes || it in q.effects.no) && it.hint != null }
        if (hints.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            hints.forEach { Hint("${it.label}: ${it.hint}") }
        }
    }
}

/** Los cambios de stats: hacia dónde y de quién, y cuáles (las dos cosas, o solo una). */
@Composable
private fun StatFilters(gen: Int, present: Present, q: MoveQuery, update: MoveUpdate) {
    FieldLabel(
        "Cambios de stats",
        hint = "Hacia dónde, cuáles, o las dos cosas. Tachado «Baja los suyos»: los que no bajan nada suyo.",
    )
    TriToggleRow(
        listOf(StatDir.UP_SELF to "Sube los suyos", StatDir.DOWN_SELF to "Baja los suyos"),
        mark = { q.statDirs.markOf(it) },
    ) { dir -> update { it.copy(statDirs = it.statDirs.cycle(dir)) } }
    Spacer(Modifier.height(6.dp))
    TriToggleRow(
        listOf(StatDir.DOWN_FOE to "Baja los del rival", StatDir.UP_FOE to "Sube los del rival"),
        mark = { q.statDirs.markOf(it) },
    ) { dir -> update { it.copy(statDirs = it.statDirs.cycle(dir)) } }
    Spacer(Modifier.height(8.dp))
    TriPills(
        options = present.stats,
        mark = { q.stats.markOf(it) },
        label = { it.labelIn(gen) },
        onTap = { s -> update { it.copy(stats = it.stats.cycle(s)) } },
    )
}

@Composable
private fun FeatureFilters(gen: Int, present: Present, q: MoveQuery, update: MoveUpdate) {
    FieldLabel("Características", hint = "Todas las pedidas a la vez y ninguna de las tachadas.")
    TriPills(
        options = present.features,
        mark = { q.features.markOf(it) },
        label = { it.label },
        onTap = { f -> update { it.copy(features = it.features.cycle(f)) } },
    )
    if (present.boosts.isNotEmpty()) {
        FieldLabel("Los potencia una habilidad", hint = "Del usuario: alguna de las pedidas, ninguna de las tachadas.")
        TriPills(
            options = present.boosts,
            mark = { q.boosts.markOf(it) },
            label = { it.label },
            onTap = { b -> update { it.copy(boosts = it.boosts.cycle(b)) } },
        )
        val chosen = present.boosts.filter { it in q.boosts.yes || it in q.boosts.no }
        if (chosen.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            chosen.forEach { Hint("${it.label}: ${it.hint}") }
        }
    }
    if (gen >= 3) {
        FieldLabel("A quién va", hint = "En combates dobles y triples.")
        TriPills(
            options = TargetGroup.entries,
            mark = { q.targets.markOf(it) },
            label = { it.label },
            onTap = { t -> update { it.copy(targets = it.targets.cycle(t)) } },
        )
    }
}

@Composable
private fun OriginFilters(gen: Int, q: MoveQuery, update: MoveUpdate) {
    FieldLabel("Generación en la que apareció")
    TriToggleRow((1..gen).map { it to "Gen $it" }, mark = { q.gens.markOf(it) }) { g ->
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
