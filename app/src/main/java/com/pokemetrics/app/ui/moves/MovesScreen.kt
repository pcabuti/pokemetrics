@file:OptIn(ExperimentalMaterial3Api::class)

package com.pokemetrics.app.ui.moves

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.MAX_GEN
import com.pokemetrics.app.model.Move
import com.pokemetrics.app.model.MoveCategory
import com.pokemetrics.app.model.MoveQuery
import com.pokemetrics.app.model.MoveSort
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.CategoryIcon
import com.pokemetrics.app.ui.components.ContextTitle
import com.pokemetrics.app.ui.components.FastScroller
import com.pokemetrics.app.ui.components.Pill
import com.pokemetrics.app.ui.components.SearchField
import com.pokemetrics.app.ui.components.TypeGrid
import com.pokemetrics.app.ui.components.TypeMark
import com.pokemetrics.app.ui.components.TypeTag
import com.pokemetrics.app.ui.components.categoryColor
import com.pokemetrics.app.ui.components.numberOrDash
import com.pokemetrics.app.ui.components.priorityText
import com.pokemetrics.app.ui.list.ContextSheet
import com.pokemetrics.app.ui.theme.tabular
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * Todos los movimientos del contexto en una tabla, como la de los Pokémon: el
 * nombre fijo a la izquierda y, a la derecha, tipo, categoría, potencia,
 * precisión, PP, prioridad y su MT/MO. Tocar una cabecera ordena por ella.
 * Arriba, buscar y filtrar por categoría, tipo y "solo MT/MO".
 */
@Composable
fun MovesScreen(vm: DexViewModel, onOpen: (Int) -> Unit) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val query by vm.moveQuery.collectAsStateWithLifecycle()
    val all by vm.moves.collectAsStateWithLifecycle()
    val results by vm.moveResults.collectAsStateWithLifecycle()
    val version by vm.version.collectAsStateWithLifecycle()
    val lastMove by vm.lastMove.collectAsStateWithLifecycle()

    var searching by rememberSaveable { mutableStateOf(query.search.isNotEmpty()) }
    var showContext by remember { mutableStateOf(false) }
    var showTypes by remember { mutableStateOf(false) }
    val d = dex
    val listState = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    fun closeSearch() {
        searching = false
        vm.updateMoveQuery { it.copy(search = "") }
    }
    BackHandler(enabled = searching) { closeSearch() }

    // Al cambiar el orden, los filtros o la búsqueda, arriba del todo (al volver de una ficha, no).
    val listKey = "${query.sort}|${query.descending}|${query.search}|${query.types}|${query.categories}|${query.onlyMachines}|$ctx|$version"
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
            if (d == null || all.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                return@Column
            }
            val versionShort = version?.let { d.version(it)?.short }
            FilterStrip(d, query, versionShort, onTypes = { showTypes = true }) { change -> vm.updateMoveQuery(change) }
            MoveTable(
                results = results,
                version = version,
                versionShort = versionShort,
                sort = query.sort,
                descending = query.descending,
                listState = listState,
                highlighted = lastMove,
                onSort = vm::sortMovesBy,
                onOpen = onOpen,
                empty = {
                    EmptyMoves(query.filtered || query.search.isNotEmpty()) {
                        vm.updateMoveQuery { MoveQuery(sort = it.sort, descending = it.descending) }
                        if (searching) closeSearch()
                    }
                },
            )
        }
    }

    if (showContext && d != null) {
        ContextSheet(dex = d, ctx = ctx, onChange = vm::setContext, onDismiss = { showContext = false })
    }
    if (showTypes && d != null) {
        TypeSheet(d, ctx.effectiveGen(d), query.types, onDismiss = { showTypes = false }) { types ->
            vm.updateMoveQuery { it.copy(types = types) }
        }
    }
}

/**
 * Los filtros, en una línea que se desliza: las tres categorías, el tipo (abre
 * la rejilla) y "solo MT/MO" (del juego de referencia).
 */
@Composable
private fun FilterStrip(
    d: Dex,
    q: MoveQuery,
    versionShort: String?,
    onTypes: () -> Unit,
    update: ((MoveQuery) -> MoveQuery) -> Unit,
) {
    LazyRow(
        Modifier
            .fillMaxWidth()
            .height(48.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item {
            val types = d.types.filter { it.key in q.types }
            Pill(
                text = when {
                    types.isEmpty() -> "Tipo ▾"
                    types.size <= 2 -> types.joinToString(" o ") { it.name } + " ▾"
                    else -> "${types.size} tipos ▾"
                },
                selected = types.isNotEmpty(),
                onClick = onTypes,
            )
        }
        val cats = listOf(MoveCategory.PHYSICAL, MoveCategory.SPECIAL, MoveCategory.STATUS)
        cats.forEach { c ->
            item {
                Pill(c.label, selected = c in q.categories, dot = categoryColor(c)) {
                    update { it.copy(categories = if (c in it.categories) it.categories - c else it.categories + c) }
                }
            }
        }
        item {
            Pill("Solo MT/MO", selected = q.onlyMachines) {
                update { it.copy(onlyMachines = !it.onlyMachines) }
            }
        }
        if (q.filtered) {
            item {
                TextButton(onClick = { update { it.copy(types = emptySet(), categories = emptySet(), onlyMachines = false) } }) {
                    Text("Quitar")
                }
            }
        }
    }
}

/** La rejilla de tipos para filtrar (tocar uno lo marca o lo quita). */
@Composable
private fun TypeSheet(d: Dex, gen: Int, selected: Set<String>, onDismiss: () -> Unit, onChange: (Set<String>) -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tipo del movimiento", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                if (selected.isNotEmpty()) TextButton(onClick = { onChange(emptySet()) }) { Text("Quitar") }
            }
            Text(
                "Los marcados (uno u otro).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            TypeGrid(d.typesIn(gen), mark = { if (it.key in selected) TypeMark.ON else TypeMark.OFF }) { t ->
                onChange(if (t.key in selected) selected - t.key else selected + t.key)
            }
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
    TYPE(MoveSort.TYPE, 40.dp, false),
    CATEGORY(MoveSort.CATEGORY, 34.dp, false),
    POWER(MoveSort.POWER, 38.dp, true),
    ACCURACY(MoveSort.ACCURACY, 40.dp, true),
    PP(MoveSort.PP, 30.dp, true),
    PRIORITY(MoveSort.PRIORITY, 36.dp, true),
    MACHINE(MoveSort.MACHINE, 44.dp, true),
}

@Immutable
private class MoveTableSizes(fontScale: Float) {
    val scale: Float = fontScale.coerceAtLeast(1f)
    val name: Dp = 128.dp * scale
    val row: Dp = RowHeight * (1f + (scale - 1f) * 0.8f)
}

@Composable
private fun MoveTable(
    results: List<Move>,
    version: Int?,
    versionShort: String?,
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
    val columns = remember(version) { MoveColumn.entries.filter { it != MoveColumn.MACHINE || version != null } }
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
                            MoveRow(m, columns, widths, sizes, version, sort, i % 2 == 1, m.id == highlighted, scroll) { onOpen(m.id) }
                        }
                    }
                    FastScroller(
                        state = listState,
                        count = results.size,
                        label = { i -> results.getOrNull(i)?.let { bubble(it, sort, version) } ?: "" },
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

private fun bubble(m: Move, sort: MoveSort, version: Int?): String = when (sort) {
    MoveSort.NAME -> m.name.take(1).uppercase()
    MoveSort.TYPE -> m.type.name
    MoveSort.CATEGORY -> m.category.label
    MoveSort.POWER -> "Pot. ${numberOrDash(m.power)}"
    MoveSort.ACCURACY -> "Prec. ${numberOrDash(m.accuracy)}"
    MoveSort.PP -> "PP ${numberOrDash(m.pp)}"
    MoveSort.PRIORITY -> "Prio. ${priorityText(m.priority).ifEmpty { "0" }}"
    MoveSort.MACHINE -> version?.let { m.machine(it) } ?: "—"
    MoveSort.GEN -> "Gen ${m.originGen}"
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
