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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.ActiveFilter
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.MAX_GEN
import com.pokemetrics.app.model.Metric
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.ShownColumn
import com.pokemetrics.app.model.activeFilters
import com.pokemetrics.app.model.cleared
import com.pokemetrics.app.ui.DexViewModel

@Composable
fun ListScreen(vm: DexViewModel, onOpen: (Int) -> Unit, onFilters: () -> Unit, onColumns: () -> Unit) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val layout by vm.layout.collectAsStateWithLifecycle()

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (searching) {
                        SearchField(query.search) { s -> vm.updateQuery { it.copy(search = s) } }
                    } else {
                        ContextTitle(if (d != null) ctx.label(d) else "Pokemetrics") { showContext = true }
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
                SummaryBar(
                    count = results.size,
                    sortLabel = query.sort.labelIn(gen),
                    descending = query.descending,
                    chips = chips,
                    onSort = { showSort = true },
                    onRemove = { f -> vm.updateQuery(f.remove) },
                    onClearAll = { vm.updateQuery { it.cleared() } },
                )
                Table(
                    dex = d,
                    results = results,
                    shown = layout.shown(gen, hasGame, query.sort),
                    bars = layout.bars,
                    gen = gen,
                    sort = query.sort,
                    descending = query.descending,
                    listState = listState,
                    hasFilters = chips.isNotEmpty(),
                    onSort = vm::sortBy,
                    onEditColumns = onColumns,
                    onClearFilters = { vm.updateQuery { it.cleared() } },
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

@Composable
private fun ContextTitle(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(
                "Pokemetrics",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
            Text(label, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
        Icon(Icons.Filled.ArrowDropDown, contentDescription = "Cambiar de juego o generación")
    }
}

@Composable
private fun SearchField(text: String, onChange: (String) -> Unit) {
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

/** El número de resultados, el orden y los filtros puestos (tocar uno lo quita). */
@Composable
private fun SummaryBar(
    count: Int,
    sortLabel: String,
    descending: Boolean,
    chips: List<ActiveFilter>,
    onSort: () -> Unit,
    onRemove: (ActiveFilter) -> Unit,
    onClearAll: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onSort)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("$count Pokémon") }
                    append(" · por ${sortLabel.lowercase()}, ")
                    append(if (descending) "de mayor a menor" else "de menor a mayor")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (chips.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                                modifier = Modifier.width(18.dp),
                            )
                        },
                    )
                }
                if (chips.size >= 2) {
                    item { TextButton(onClick = onClearAll) { Text("Quitar todos") } }
                }
            }
        }
    }
}

/**
 * La tabla: las cabeceras (fijas arriba) y las filas. Deslizar a los lados en
 * cualquier sitio mueve todas las columnas a la vez; lo de la izquierda se queda.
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
    hasFilters: Boolean,
    onSort: (Metric) -> Unit,
    onEditColumns: () -> Unit,
    onClearFilters: () -> Unit,
    onOpen: (Int) -> Unit,
) {
    val scroll = rememberScrollState()
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .scrollable(scroll, Orientation.Horizontal, reverseDirection = true),
    ) {
        val columns = remember(shown, sort, maxWidth) { tableColumns(shown, sort, maxWidth) }
        Column(Modifier.fillMaxSize()) {
            TableHeader(columns, gen, sort, descending, scroll, onSort, onEditColumns)
            HorizontalDivider()
            if (results.isEmpty()) {
                EmptyState(hasFilters, onClearFilters)
            } else {
                LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                    itemsIndexed(results, key = { _, m -> m.id }) { i, m ->
                        val number = if (sort == Metric.REGIONAL && m.regional != null) m.regional else m.number
                        TableRow(m, dex, columns, number, bars, striped = i % 2 == 1, scroll = scroll) { onOpen(m.id) }
                    }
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

@Composable
private fun EmptyState(hasFilters: Boolean, onClear: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "Ningún Pokémon cumple todo lo que has pedido.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        if (hasFilters) {
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onClear) { Text("Quitar los filtros") }
        }
    }
}
