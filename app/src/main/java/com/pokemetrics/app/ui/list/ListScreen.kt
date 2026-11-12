@file:OptIn(ExperimentalMaterial3Api::class)

package com.pokemetrics.app.ui.list

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.ActiveFilter
import com.pokemetrics.app.model.CellKind
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.ListColumn
import com.pokemetrics.app.model.MAX_GEN
import com.pokemetrics.app.model.Metric
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.ShownColumn
import com.pokemetrics.app.model.activeFilters
import com.pokemetrics.app.model.cleared
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.FastScroller
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

@Composable
fun ListScreen(vm: DexViewModel, onOpen: (Int) -> Unit, onFilters: () -> Unit, onColumns: () -> Unit) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val layout by vm.layout.collectAsStateWithLifecycle()
    val lastOpened by vm.lastOpened.collectAsStateWithLifecycle()

    var searching by rememberSaveable { mutableStateOf(query.search.isNotEmpty()) }
    var showSort by remember { mutableStateOf(false) }
    var showContext by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showImages by remember { mutableStateOf(false) }

    val d = dex
    val gen = if (d != null) ctx.effectiveGen(d) else MAX_GEN
    val hasGame = ctx.game != null
    val chips = if (d != null) query.activeFilters(d, gen, hasGame) else emptyList()
    val listState = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    // La barra de arriba se esconde al bajar por la lista y vuelve al subir:
    // más sitio para la tabla (su cabecera se queda siempre).
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    fun closeSearch() {
        searching = false
        vm.updateQuery { it.copy(search = "") }
    }
    BackHandler(enabled = searching) { closeSearch() }

    // Al cambiar el orden, los filtros o la búsqueda, la lista vuelve arriba
    // (pero no al volver de una ficha: ahí sigue donde estaba).
    val listKey = "${query.sort}|${query.descending}|${query.search}|${chips.joinToString { it.label }}|$ctx"
    var lastKey by rememberSaveable { mutableStateOf(listKey) }
    LaunchedEffect(listKey) {
        if (listKey != lastKey) {
            lastKey = listKey
            listState.scrollToItem(0)
        }
    }

    // Al volver de la ficha (quizá habiendo pasado a otros Pokémon), el último
    // que miraste se ve en la lista y se resalta un momento.
    LaunchedEffect(lastOpened, results) {
        val id = lastOpened ?: return@LaunchedEffect
        val index = results.indexOfFirst { it.id == id }
        if (index >= 0) {
            // Se espera a que la lista esté colocada (al volver, aún no lo está).
            val visible = snapshotFlow { listState.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
            val first = visible.firstOrNull()?.index ?: 0
            val last = visible.lastOrNull()?.index ?: 0
            if (index < first || index > last - 1) listState.scrollToItem((index - 3).coerceAtLeast(0))
        }
        delay(1200)
        vm.clearLastOpened()
    }

    // Al desplazarse por la lista mientras se busca, el teclado se aparta.
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { if (it) keyboard?.hide() }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    if (searching) {
                        SearchField(query.search, onDone = { keyboard?.hide() }) { s -> vm.updateQuery { it.copy(search = s) } }
                    } else {
                        val total = if (query.showForms) mons.size else mons.count { !it.isForm }
                        ContextTitle(
                            label = if (d != null) ctx.label(d) else "Pokemetrics",
                            count = if (mons.isEmpty()) null else if (results.size == total) "$total Pokémon" else "${results.size} de $total",
                            filtered = results.size != total,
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
                        IconButton(onClick = { searching = true }) {
                            Icon(Icons.Filled.Search, contentDescription = "Buscar")
                        }
                    }
                    IconButton(onClick = { showSort = true }) {
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Ordenar")
                    }
                    IconButton(onClick = onFilters) {
                        BadgedBox(badge = { if (chips.isNotEmpty()) Badge { Text(chips.size.toString()) } }) {
                            Icon(Icons.Filled.FilterList, contentDescription = "Filtros")
                        }
                    }
                    if (!searching) {
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "Más")
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Columnas de la lista") },
                                    onClick = {
                                        showMenu = false
                                        onColumns()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Imágenes sin conexión") },
                                    onClick = {
                                        showMenu = false
                                        showImages = true
                                    },
                                )
                            }
                        }
                    }
                },
                // Del mismo color que la cabecera de la tabla, aunque haya lista por debajo.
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
            if (d == null || mons.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                if (chips.isNotEmpty()) {
                    FilterChipsBar(
                        chips = chips,
                        onRemove = { f -> vm.updateQuery(f.remove) },
                        onClearAll = { vm.updateQuery { it.cleared() } },
                    )
                }
                Table(
                    dex = d,
                    results = results,
                    shown = layout.shown(gen, hasGame, query.sort),
                    bars = layout.bars,
                    gen = gen,
                    sort = query.sort,
                    descending = query.descending,
                    listState = listState,
                    highlighted = lastOpened,
                    hasFilters = chips.isNotEmpty() || query.search.isNotEmpty(),
                    onSort = vm::sortBy,
                    onEditColumns = onColumns,
                    onClearFilters = {
                        vm.updateQuery { it.cleared() }
                        if (searching) closeSearch()
                    },
                    onOpen = onOpen,
                )
            }
        }
    }

    if (showSort && d != null) {
        SortSheet(
            gen = gen,
            hasGame = hasGame,
            query = query,
            onPick = { metric, desc -> vm.updateQuery { it.copy(sort = metric, descending = desc) } },
            onDismiss = { showSort = false },
        )
    }
    if (showContext && d != null) {
        ContextSheet(dex = d, ctx = ctx, onChange = vm::setContext, onDismiss = { showContext = false })
    }
    if (showImages && d != null) {
        val download by vm.download.collectAsStateWithLifecycle()
        ImagesDialog(
            contextLabel = ctx.label(d),
            state = download,
            onDownload = vm::downloadImages,
            onCancel = vm::cancelDownload,
            onDismiss = { showImages = false },
        )
    }
}

/** De qué juego o generación se habla (tocar para cambiarlo) y cuántos Pokémon salen. */
@Composable
private fun ContextTitle(label: String, count: String?, filtered: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Cambiar de juego o generación")
        }
        if (count != null) {
            Text(
                count,
                style = MaterialTheme.typography.labelMedium,
                color = if (filtered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (filtered) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

@Composable
private fun SearchField(text: String, onDone: () -> Unit, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TextField(
        value = text,
        onValueChange = onChange,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focus),
        placeholder = { Text("Nombre o número") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onDone() }),
        trailingIcon = {
            if (text.isNotEmpty()) {
                IconButton(onClick = { onChange("") }) { Icon(Icons.Filled.Close, contentDescription = "Borrar") }
            }
        },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

/** Los filtros puestos, en una línea (tocar uno lo quita). Solo sale si hay alguno. */
@Composable
private fun FilterChipsBar(
    chips: List<ActiveFilter>,
    onRemove: (ActiveFilter) -> Unit,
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
        items(chips, key = { it.label }) { f ->
            InputChip(
                selected = true,
                onClick = { onRemove(f) },
                label = { Text(f.label, maxLines = 1) },
                trailingIcon = {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Quitar",
                        modifier = Modifier.size(18.dp),
                    )
                },
            )
        }
        if (chips.size >= 2) {
            item { TextButton(onClick = onClearAll) { Text("Quitar todos") } }
        }
    }
}

/**
 * La tabla: las cabeceras (fijas arriba) y las filas. Deslizar a los lados en
 * cualquier sitio mueve todas las columnas a la vez; lo de la izquierda se queda.
 * A la derecha, la barra para ir rápido (con lo que vas a ver en la bombolla).
 */
@Composable
private fun Table(
    dex: Dex,
    results: List<Mon>,
    shown: List<ShownColumn>,
    bars: Boolean,
    gen: Int,
    sort: Metric,
    descending: Boolean,
    listState: LazyListState,
    highlighted: Int?,
    hasFilters: Boolean,
    onSort: (Metric) -> Unit,
    onEditColumns: () -> Unit,
    onClearFilters: () -> Unit,
    onOpen: (Int) -> Unit,
) {
    val scroll = rememberScrollState()
    val fontScale = LocalDensity.current.fontScale
    val sizes = remember(fontScale) { TableSizes(fontScale) }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .scrollable(scroll, Orientation.Horizontal, reverseDirection = true),
    ) {
        val columns = remember(shown, sort, maxWidth, sizes) { tableColumns(shown, sort, maxWidth, sizes) }
        Column(Modifier.fillMaxSize()) {
            TableHeader(columns, sizes, gen, sort, descending, scroll, onSort, onEditColumns)
            HorizontalDivider()
            if (results.isEmpty()) {
                EmptyState(hasFilters, onClearFilters)
            } else {
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                        itemsIndexed(results, key = { _, m -> m.id }) { i, m ->
                            val number = if (sort == Metric.REGIONAL && m.regional != null) m.regional else m.number
                            TableRow(
                                m, dex, columns, sizes, number, bars,
                                striped = i % 2 == 1,
                                highlighted = m.id == highlighted,
                                scroll = scroll,
                            ) { onOpen(m.id) }
                        }
                    }
                    FastScroller(
                        state = listState,
                        count = results.size,
                        label = { i -> results.getOrNull(i)?.let { bubbleLabel(it, sort, gen, dex) } ?: "" },
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }
        }
        // Si hay más columnas a la derecha, el borde se difumina.
        if (scroll.canScrollForward) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .width(20.dp)
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
                        ),
                    ),
            )
        }
    }
}

/** Lo que dice la bombolla de la barra rápida: aquello por lo que está ordenada la lista. */
private fun bubbleLabel(m: Mon, sort: Metric, gen: Int, dex: Dex): String = when (sort) {
    Metric.NAME -> m.name.take(1).uppercase()
    Metric.NATIONAL -> m.number.toString().padStart(3, '0')
    Metric.REGIONAL -> m.regional?.toString()?.padStart(3, '0') ?: ListColumn.NONE
    Metric.TYPE -> m.types.first().name
    else -> {
        val c = ListColumn.forMetric(sort)
        when {
            c == null -> m.name
            c.kind == CellKind.NUMBER || c.kind == CellKind.STAT -> "${c.headerIn(gen)} ${c.cell(m, dex).text}"
            c.kind == CellKind.PHASE -> m.availability?.phase?.let { ListColumn.phaseText(it) } ?: ListColumn.NONE
            else -> c.cell(m, dex).text
        }
    }
}

@Composable
private fun EmptyState(hasFilters: Boolean, onClear: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Filled.SearchOff,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.outline,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Ningún Pokémon cumple todo lo que has pedido.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        if (hasFilters) {
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onClear) { Text("Quitar los filtros y la búsqueda") }
        }
    }
}
