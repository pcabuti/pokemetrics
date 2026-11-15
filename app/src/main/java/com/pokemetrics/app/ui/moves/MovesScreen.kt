@file:OptIn(ExperimentalMaterial3Api::class)

package com.pokemetrics.app.ui.moves

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.Access
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.Effectiveness
import com.pokemetrics.app.model.Hit
import com.pokemetrics.app.model.MAX_GEN
import com.pokemetrics.app.model.Move
import com.pokemetrics.app.model.MoveFilterChip
import com.pokemetrics.app.model.MonRoute
import com.pokemetrics.app.model.MoveSort
import com.pokemetrics.app.model.Phase
import com.pokemetrics.app.model.PokeType
import com.pokemetrics.app.model.activeFilters
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.CategoryIcon
import com.pokemetrics.app.ui.components.ContextTitle
import com.pokemetrics.app.ui.components.FastScroller
import com.pokemetrics.app.ui.components.RemovableChip
import com.pokemetrics.app.ui.components.SearchBackHandler
import com.pokemetrics.app.ui.components.SearchField
import com.pokemetrics.app.ui.components.TypeTag
import com.pokemetrics.app.ui.components.hitColor
import com.pokemetrics.app.ui.components.numberOrDash
import com.pokemetrics.app.ui.components.priorityText
import com.pokemetrics.app.ui.list.ContextSheet
import com.pokemetrics.app.ui.theme.phaseColor
import com.pokemetrics.app.ui.theme.tabular
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * Todos los movimientos del contexto en una tabla, como la de los Pokémon: el
 * nombre fijo a la izquierda y, a la derecha, tipo, categoría, potencia,
 * precisión, PP, prioridad y su MT/MO (con juego, también las medallas que
 * hacen falta para tenerlo; con la eficacia filtrada, el multiplicador).
 * Tocar una cabecera ordena por ella. Arriba, buscar y los filtros (su
 * pantalla, y los puestos en una línea, que se quitan tocándolos).
 */
@Composable
fun MovesScreen(vm: DexViewModel, onOpen: (Int) -> Unit, onFilters: () -> Unit) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val query by vm.moveQuery.collectAsStateWithLifecycle()
    val all by vm.moves.collectAsStateWithLifecycle()
    val results by vm.moveResults.collectAsStateWithLifecycle()
    val version by vm.version.collectAsStateWithLifecycle()
    val env by vm.moveEnv.collectAsStateWithLifecycle()
    val lastMove by vm.lastMove.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()

    var searching by rememberSaveable { mutableStateOf(query.search.isNotEmpty()) }
    var showContext by remember { mutableStateOf(false) }
    val d = dex
    val gen = if (d != null) ctx.effectiveGen(d) else MAX_GEN
    val hasGame = ctx.game != null
    val learnerName = query.learner?.let { l -> mons.firstOrNull { it.id == l.mon }?.displayName }
    val chips = if (d != null) query.activeFilters(d, gen, hasGame, learnerName) else emptyList()
    val listState = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    fun closeSearch() {
        searching = false
        vm.updateMoveQuery { it.copy(search = "") }
    }
    SearchBackHandler(searching) { closeSearch() }

    // Al cambiar el orden, los filtros o la búsqueda, arriba del todo (al volver de una ficha, no).
    val listKey = "$query|$ctx|$version"
    var lastKey by rememberSaveable { mutableStateOf(listKey) }
    LaunchedEffect(listKey) {
        if (listKey != lastKey) {
            lastKey = listKey
            listState.scrollToItem(0)
        }
    }
    // Al volver de la ficha, el último que miraste se ve y se resalta un momento.
    LaunchedEffect(lastMove, results) {
        val id = lastMove ?: return@LaunchedEffect
        val index = results.indexOfFirst { it.id == id }
        if (index >= 0) {
            val visible = snapshotFlow { listState.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
            val first = visible.firstOrNull()?.index ?: 0
            val last = visible.lastOrNull()?.index ?: 0
            if (index < first || index > last - 1) listState.scrollToItem((index - 3).coerceAtLeast(0))
        }
        delay(1200)
        vm.clearLastMove()
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { if (it) keyboard?.hide() }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    if (searching) {
                        SearchField(query.search, placeholder = "Nombre del movimiento", onDone = { keyboard?.hide() }) { s ->
                            vm.updateMoveQuery { it.copy(search = s) }
                        }
                    } else {
                        val filtered = results.size != all.size
                        ContextTitle(
                            label = "Movimientos",
                            count = if (d == null || all.isEmpty()) null else buildString {
                                append(if (filtered) "${results.size} de ${all.size}" else "${all.size}")
                                append(" · ").append(ctx.label(d))
                                // Sin juego, de qué juego son las MT de la tabla.
                                if (ctx.game == null) version?.let { d.version(it) }?.let { append(" · MT de ").append(it.short) }
                            },
                            filtered = filtered,
                        ) { showContext = true }
                    }
                },
                navigationIcon = {
                    if (searching) {
                        IconButton(onClick = { closeSearch() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cerrar la búsqueda")
                        }
                    }
                },
                actions = {
                    if (!searching) {
                        IconButton(onClick = { searching = true }) { Icon(Icons.Filled.Search, contentDescription = "Buscar") }
                    }
                    IconButton(onClick = onFilters) {
                        BadgedBox(badge = { if (chips.isNotEmpty()) Badge { Text(chips.size.toString()) } }) {
                            Icon(Icons.Filled.FilterList, contentDescription = "Filtros")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.surface),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            val e = env
            if (d == null || all.isEmpty() || e == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                return@Column
            }
            if (chips.isNotEmpty()) {
                MoveChipsBar(
                    chips = chips,
                    onRemove = { f -> vm.updateMoveQuery(f.remove) },
                    onClearAll = { vm.updateMoveQuery { it.cleared() } },
                )
            }
            val against = remember(query.against, gen, d) { query.againstTypes(d, gen) }
            MoveTable(
                dex = d,
                results = results,
                version = version,
                versionShort = version?.let { d.version(it)?.short },
                against = against,
                accessOf = if (e.access != null) {
                    { m: Move -> query.accessIn(e, m) }
                } else {
                    null
                },
                // Con un Pokémon elegido en "Lo aprende": cómo lo aprende él (suyo, 0.10.0).
                howOf = if (query.learner?.learning == true && e.learnerRoutes != null) {
                    { m: Move -> query.bestRoute(e, m) }
                } else {
                    null
                },
                sort = query.effectiveSort(e),
                descending = query.descending,
                listState = listState,
                highlighted = lastMove,
                onSort = vm::sortMovesBy,
                onOpen = onOpen,
                empty = {
                    EmptyMoves(chips.isNotEmpty() || query.search.isNotEmpty()) {
                        vm.updateMoveQuery { it.cleared().copy(search = "") }
                        if (searching) closeSearch()
                    }
                },
            )
        }
    }

    if (showContext && d != null) {
        ContextSheet(dex = d, ctx = ctx, onChange = vm::setContext, onDismiss = { showContext = false })
    }
}

/** Los filtros puestos, en una línea (tocar uno lo quita). Solo sale si hay alguno. */
@Composable
private fun MoveChipsBar(
    chips: List<MoveFilterChip>,
    onRemove: (MoveFilterChip) -> Unit,
    onClearAll: () -> Unit,
) {
    LazyRow(
        Modifier
            .fillMaxWidth()
            .height(48.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(chips, key = { it.label }) { f -> RemovableChip(f.label) { onRemove(f) } }
        if (chips.size >= 2) {
            item { TextButton(onClick = onClearAll) { Text("Quitar todos") } }
        }
    }
}

// ---- La tabla

private val HeaderHeight = 30.dp
private val RowHeight = 38.dp
private val Start = 12.dp
private val TableEnd = 8.dp

/** Una columna de la tabla de movimientos: su orden, su cabecera y su ancho (a letra normal). */
@Immutable
private enum class MoveColumn(val sort: MoveSort, val width: Dp, val end: Boolean) {
    /** Con un Pokémon elegido en "Lo aprende": cómo lo aprende él ("Nv. 19", "MT26", "Huevo" con el padre...). */
    HOW(MoveSort.HOW, 80.dp, false),

    /** El multiplicador contra los tipos elegidos en la eficacia (solo si hay). */
    EFFECT(MoveSort.EFFECT, 34.dp, true),
    TYPE(MoveSort.TYPE, 40.dp, false),
    CATEGORY(MoveSort.CATEGORY, 34.dp, false),
    POWER(MoveSort.POWER, 38.dp, true),
    ACCURACY(MoveSort.ACCURACY, 40.dp, true),
    PP(MoveSort.PP, 30.dp, true),
    PRIORITY(MoveSort.PRIORITY, 36.dp, true),
    MACHINE(MoveSort.MACHINE, 44.dp, true),
    /** Con juego: las medallas que hacen falta para tenerlo ("Post", "Int.", "—"). */
    ACCESS(MoveSort.ACCESS, 38.dp, true),
}

@Immutable
private class MoveTableSizes(fontScale: Float) {
    val scale: Float = fontScale.coerceAtLeast(1f)
    val name: Dp = 128.dp * scale
    val row: Dp = RowHeight * (1f + (scale - 1f) * 0.8f)
}

@Composable
private fun MoveTable(
    dex: Dex,
    results: List<Move>,
    version: Int?,
    versionShort: String?,
    against: List<PokeType>,
    accessOf: ((Move) -> Access)?,
    howOf: ((Move) -> MonRoute?)?,
    sort: MoveSort,
    descending: Boolean,
    listState: androidx.compose.foundation.lazy.LazyListState,
    highlighted: Int?,
    onSort: (MoveSort) -> Unit,
    onOpen: (Int) -> Unit,
    empty: @Composable () -> Unit,
) {
    val scroll = rememberScrollState()
    val fontScale = LocalDensity.current.fontScale
    val sizes = remember(fontScale) { MoveTableSizes(fontScale) }
    val hasAgainst = against.isNotEmpty()
    val hasAccess = accessOf != null
    val hasHow = howOf != null
    val columns = remember(version, hasAgainst, hasAccess, hasHow) {
        MoveColumn.entries.filter {
            when (it) {
                MoveColumn.HOW -> hasHow
                MoveColumn.MACHINE -> version != null
                MoveColumn.EFFECT -> hasAgainst
                MoveColumn.ACCESS -> hasAccess
                else -> true
            }
        }
    }
    val cells = remember(dex, against, accessOf, howOf) { MoveCells(dex, against, accessOf, howOf) }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .scrollable(scroll, Orientation.Horizontal, reverseDirection = true),
    ) {
        // Si sobra sitio, se reparte entre las columnas (las cifras siguen alineadas a la derecha).
        val sum = columns.sumOf { it.width.value.toDouble() }.toFloat() * sizes.scale
        val room = (maxWidth - Start - sizes.name - TableEnd).value - columns.size
        val stretch = if (room > sum) room / sum else 1f
        val widths = columns.associateWith { (it.width.value * sizes.scale * stretch).dp }
        Column(Modifier.fillMaxSize()) {
            Header(columns, widths, sizes, versionShort, sort, descending, scroll, onSort)
            HorizontalDivider()
            if (results.isEmpty()) {
                empty()
            } else {
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                        itemsIndexed(results, key = { _, m -> m.id }) { i, m ->
                            MoveRow(m, columns, widths, sizes, version, cells, sort, i % 2 == 1, m.id == highlighted, scroll) { onOpen(m.id) }
                        }
                    }
                    FastScroller(
                        state = listState,
                        count = results.size,
                        label = { i -> results.getOrNull(i)?.let { bubble(it, sort, version, cells) } ?: "" },
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }
        }
        if (scroll.canScrollForward) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .width(20.dp)
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))),
                    ),
            )
        }
    }
}

/** Lo que se calcula de cada movimiento para sus celdas: la eficacia y cuándo se tiene. */
private class MoveCells(
    val dex: Dex,
    val against: List<PokeType>,
    val accessOf: ((Move) -> Access)?,
    val howOf: ((Move) -> MonRoute?)?,
) {
    fun effect(m: Move): Int? = if (against.isEmpty()) null else Effectiveness.of(dex, m, against)
    fun access(m: Move): Access? = accessOf?.invoke(m)
    fun how(m: Move): MonRoute? = howOf?.invoke(m)
}

private fun bubble(m: Move, sort: MoveSort, version: Int?, cells: MoveCells): String = when (sort) {
    MoveSort.NAME -> m.name.take(1).uppercase()
    MoveSort.TYPE -> m.type.name
    MoveSort.CATEGORY -> m.category.label
    MoveSort.POWER -> "Pot. ${numberOrDash(m.power)}"
    MoveSort.ACCURACY -> "Prec. ${numberOrDash(m.accuracy)}"
    MoveSort.PP -> "PP ${numberOrDash(m.pp)}"
    MoveSort.PRIORITY -> "Prio. ${priorityText(m.priority).ifEmpty { "0" }}"
    MoveSort.MACHINE -> version?.let { m.machine(it) } ?: "—"
    MoveSort.GEN -> "Gen ${m.originGen}"
    MoveSort.EFFECT -> cells.effect(m)?.let { Effectiveness.label(it) } ?: "—"
    MoveSort.ACCESS -> cells.access(m)?.label ?: "—"
    MoveSort.HOW -> cells.how(m)?.short ?: "—"
}

private val headerStyle: TextStyle
    @Composable get() = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp)

private fun arrow(descending: Boolean) = if (descending) "↓" else "↑"

@Composable
private fun sortedTint(): Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)

@Composable
private fun Header(
    columns: List<MoveColumn>,
    widths: Map<MoveColumn, Dp>,
    sizes: MoveTableSizes,
    versionShort: String?,
    sort: MoveSort,
    descending: Boolean,
    scroll: ScrollState,
    onSort: (MoveSort) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(HeaderHeight * sizes.scale)
            .background(MaterialTheme.colorScheme.surface),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(Start))
        HeaderLabel("Movimiento", sort == MoveSort.NAME, descending, Modifier.width(sizes.name), end = false) { onSort(MoveSort.NAME) }
        Row(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalScroll(scroll, enabled = false),
        ) {
            columns.forEach { c ->
                val label = when (c) {
                    MoveColumn.TYPE -> "Tipo"
                    MoveColumn.CATEGORY -> "Cat."
                    MoveColumn.POWER -> "Pot."
                    MoveColumn.ACCURACY -> "Prec."
                    MoveColumn.PP -> "PP"
                    MoveColumn.PRIORITY -> "Prio."
                    MoveColumn.MACHINE -> "MT"
                    MoveColumn.EFFECT -> "Efic."
                    MoveColumn.ACCESS -> "Med."
                    MoveColumn.HOW -> "Cómo"
                }
                HeaderLabel(label, sort == c.sort, descending, Modifier.width(widths.getValue(c)), end = c.end) { onSort(c.sort) }
            }
            Spacer(Modifier.width(TableEnd))
        }
    }
}

@Composable
private fun HeaderLabel(text: String, sorted: Boolean, descending: Boolean, modifier: Modifier, end: Boolean, onClick: () -> Unit) {
    Box(
        modifier
            .fillMaxHeight()
            .background(if (sorted) sortedTint() else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = if (end) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Text(
            if (sorted) text + arrow(descending) else text,
            style = headerStyle,
            color = if (sorted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (sorted) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

private val numberStyle: TextStyle
    @Composable get() = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 14.sp).tabular()

@Composable
private fun MoveRow(
    m: Move,
    columns: List<MoveColumn>,
    widths: Map<MoveColumn, Dp>,
    sizes: MoveTableSizes,
    version: Int?,
    cells: MoveCells,
    sort: MoveSort,
    striped: Boolean,
    highlighted: Boolean,
    scroll: ScrollState,
    onClick: () -> Unit,
) {
    val base = if (striped) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface
    val background by animateColorAsState(
        if (highlighted) MaterialTheme.colorScheme.primaryContainer else base,
        tween(if (highlighted) 150 else 900),
        label = "row",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(sizes.row)
            .drawBehind { drawRect(background) }
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(Start))
        Box(
            Modifier
                .width(sizes.name)
                .fillMaxHeight()
                .background(if (sort == MoveSort.NAME) sortedTint() else Color.Transparent)
                .padding(end = 4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                m.name,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 16.sp),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalScroll(scroll, enabled = false),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            columns.forEach { c ->
                Box(
                    Modifier
                        .width(widths.getValue(c))
                        .fillMaxHeight()
                        .background(if (sort == c.sort) sortedTint() else Color.Transparent)
                        .padding(horizontal = 4.dp),
                    contentAlignment = if (c.end) Alignment.CenterEnd else Alignment.CenterStart,
                ) {
                    when (c) {
                        MoveColumn.TYPE -> TypeTag(m.type, scale = sizes.scale)
                        MoveColumn.CATEGORY -> CategoryIcon(m.category, 18.dp * sizes.scale)
                        MoveColumn.POWER -> Num(numberOrDash(m.power), sort == c.sort)
                        MoveColumn.ACCURACY -> Num(numberOrDash(m.accuracy), sort == c.sort)
                        MoveColumn.PP -> Num(numberOrDash(m.pp), sort == c.sort)
                        MoveColumn.PRIORITY -> Num(priorityText(m.priority), sort == c.sort)
                        MoveColumn.MACHINE -> Num(version?.let { m.machine(it) }.orEmpty(), sort == c.sort, small = true)
                        MoveColumn.EFFECT -> EffectCell(cells.effect(m))
                        MoveColumn.ACCESS -> AccessCell(cells.access(m), sort == c.sort)
                        MoveColumn.HOW -> HowCell(cells.how(m), sort == c.sort)
                    }
                }
            }
            Spacer(Modifier.width(TableEnd))
        }
    }
}

@Composable
private fun Num(text: String, strong: Boolean, small: Boolean = false) {
    Text(
        text,
        style = if (small) numberStyle.copy(fontSize = 11.sp) else numberStyle,
        color = if (text == "—") MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
        fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal,
        maxLines = 1,
        softWrap = false,
    )
}

/** El multiplicador, en el color de cómo le llega ("—" si no tiene sentido: de estado o de tipo que cambia). */
@Composable
private fun EffectCell(times: Int?) {
    Text(
        times?.let { Effectiveness.label(it) } ?: "—",
        style = numberStyle,
        color = times?.let { hitColor(Hit.of(it)) } ?: MaterialTheme.colorScheme.outline,
        fontWeight = if (times != null && times != 100) FontWeight.Bold else FontWeight.Normal,
        maxLines = 1,
        softWrap = false,
    )
}

/** Las medallas que hacen falta; si no es durante la aventura, "Post", "Int." o "—", en el color de su fase. */
@Composable
private fun AccessCell(a: Access?, strong: Boolean) {
    val phase = a?.phase ?: Phase.NONE
    Text(
        a?.short ?: "—",
        style = if (phase == Phase.PRE) numberStyle else numberStyle.copy(fontSize = 10.sp),
        color = if (phase == Phase.PRE) MaterialTheme.colorScheme.onSurface else phaseColor(phase),
        fontWeight = if (strong || phase != Phase.PRE) FontWeight.Bold else FontWeight.Normal,
        maxLines = 1,
        softWrap = false,
    )
}

/**
 * Cómo lo aprende el Pokémon elegido: arriba la forma ("Nv. 19", "MT26",
 * "Huevo", "Preev."), debajo con quién (el padre, la preevolución). Si solo
 * se puede intercambiando o trayendo algo de otro juego, en el color de esa fase.
 */
@Composable
private fun HowCell(r: MonRoute?, strong: Boolean) {
    if (r == null) {
        Text("—", style = numberStyle, color = MaterialTheme.colorScheme.outline, maxLines = 1)
        return
    }
    val phase = r.access?.phase
    val off = phase != null && phase != Phase.PRE && phase != Phase.POST
    val color = if (off) phaseColor(phase!!) else MaterialTheme.colorScheme.onSurface
    Column(verticalArrangement = Arrangement.Center) {
        Text(
            r.short,
            style = numberStyle,
            color = color,
            fontWeight = if (strong) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
        r.shortDetail?.let { detail ->
            Text(
                detail,
                style = numberStyle.copy(fontSize = 10.sp, lineHeight = 11.sp),
                color = if (off) color else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EmptyMoves(hasFilters: Boolean, onClear: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.SearchOff, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(12.dp))
        Text(
            "Ningún movimiento cumple todo lo que has pedido.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        if (hasFilters) {
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onClear) { Text("Quitar los filtros y la búsqueda") }
        }
    }
}
