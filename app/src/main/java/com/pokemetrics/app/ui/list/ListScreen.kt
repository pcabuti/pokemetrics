@file:OptIn(ExperimentalMaterial3Api::class)

package com.pokemetrics.app.ui.list

import androidx.compose.foundation.interaction.DragInteraction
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.ActiveFilter
import com.pokemetrics.app.model.CellKind
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.ListColumn
import com.pokemetrics.app.model.MAX_GEN
import com.pokemetrics.app.model.Metric
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.Query
import com.pokemetrics.app.model.ShownColumn
import com.pokemetrics.app.model.FormulaBook
import com.pokemetrics.app.model.SortKey
import com.pokemetrics.app.model.StateCodec
import com.pokemetrics.app.model.activeFilters
import com.pokemetrics.app.model.cleared
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.FastScroller
import com.pokemetrics.app.ui.components.SearchChip
import com.pokemetrics.app.ui.components.SectionTopBar
import com.pokemetrics.app.ui.components.rememberTopSearch
import com.pokemetrics.app.ui.components.RemovableChip
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

@Composable
fun ListScreen(
    vm: DexViewModel,
    onOpen: (Int) -> Unit,
    onFilters: () -> Unit,
    onColumns: () -> Unit,
    onSettings: () -> Unit,
    /** Abrir una de tus fórmulas para cambiarla (null: una nueva). */
    onFormula: (Int?) -> Unit = {},
) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val layout by vm.layout.collectAsStateWithLifecycle()
    val lastOpened by vm.lastOpened.collectAsStateWithLifecycle()
    val book by vm.formulaBook.collectAsStateWithLifecycle()

    var showSort by remember { mutableStateOf(false) }
    val search = rememberTopSearch { s -> vm.updateQuery { it.copy(search = s) } }

    val d = dex
    val gen = if (d != null) ctx.effectiveGen(d) else MAX_GEN
    val hasGame = ctx.game != null
    val chips = if (d != null) query.activeFilters(d, gen, hasGame, book) else emptyList()
    val listState = rememberLazyListState()

    // Al cambiar el orden, los filtros o la búsqueda, la lista vuelve arriba
    // (pero no al volver de una ficha: ahí sigue donde estaba).
    val listKey = "${query.sortKey}|${query.descending}|${query.search}|${chips.joinToString { it.label }}|$ctx"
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

    // Desplazarse por lo que sale mientras se busca es buscar: vuelve la barra y lo buscado se queda.
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { if (it is DragInteraction.Start && search.open) search.commit() }
    }

    Scaffold(
        topBar = {
            val total = if (query.showForms) mons.size else mons.count { !it.isForm }
            val where = d?.let { ctx.label(it) }
            val count = if (mons.isEmpty()) null else if (results.size == total) "$total" else "${results.size} de $total"
            SectionTopBar(
                title = "Pokémon",
                subtitle = listOfNotNull(count, where).joinToString(" · ").ifEmpty { null },
                highlight = mons.isNotEmpty() && results.size != total,
                search = search,
                onSettings = onSettings,
            ) {
                IconButton(onClick = { showSort = true }) {
                    Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Ordenar")
                }
                IconButton(onClick = onFilters) {
                    BadgedBox(badge = { if (chips.isNotEmpty()) Badge { Text(chips.size.toString()) } }) {
                        Icon(Icons.Filled.FilterList, contentDescription = "Filtros")
                    }
                }
            }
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
                // Los filtros puestos y lo buscado (mientras se escribe, no: ya se ve arriba).
                val searched = query.search.takeIf { it.isNotBlank() && !search.open }
                if (chips.isNotEmpty() || searched != null) {
                    FilterChipsBar(
                        chips = chips,
                        searched = searched,
                        onClearSearch = { vm.updateQuery { it.copy(search = "") } },
                        onRemove = { f -> vm.updateQuery(f.remove) },
                        onClearAll = { vm.updateQuery { it.cleared().copy(search = "") } },
                    )
                }
                Table(
                    dex = d,
                    results = results,
                    shown = layout.shown(gen, hasGame, query.sortKey, book),
                    bars = layout.bars,
                    gen = gen,
                    sort = query.sortKey,
                    book = book,
                    descending = query.descending,
                    listState = listState,
                    highlighted = lastOpened,
                    hasFilters = chips.isNotEmpty() || query.search.isNotEmpty(),
                    onSort = { key -> vm.sortBy(key) },
                    onEditColumns = onColumns,
                    onClearFilters = {
                        vm.updateQuery { it.cleared().copy(search = "") }
                        search.cancel()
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
            book = book,
            onPick = { key, desc -> vm.updateQuery { it.sortedBy(key, desc) } },
            onFormula = { id ->
                showSort = false
                onFormula(id)
            },
            onDismiss = { showSort = false },
        )
    }
}

/** Lo buscado y los filtros puestos, en una línea (tocar uno lo quita). Solo sale si hay algo. */
@Composable
private fun FilterChipsBar(
    chips: List<ActiveFilter>,
    searched: String?,
    onClearSearch: () -> Unit,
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
        if (searched != null) item(key = "busqueda") { SearchChip(searched, onClearSearch) }
        items(chips, key = { it.label }) { f -> RemovableChip(f.label) { onRemove(f) } }
        if (chips.size + (if (searched != null) 1 else 0) >= 2) {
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
    sort: SortKey,
    book: FormulaBook,
    descending: Boolean,
    listState: LazyListState,
    highlighted: Int?,
    hasFilters: Boolean,
    onSort: (SortKey) -> Unit,
    onEditColumns: (() -> Unit)?,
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
                            val number = if (sort == SortKey.ByMetric(Metric.REGIONAL) && m.regional != null) m.regional else m.number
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
                        label = { i -> results.getOrNull(i)?.let { bubbleLabel(it, sort, gen, dex, book) } ?: "" },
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
private fun bubbleLabel(m: Mon, key: SortKey, gen: Int, dex: Dex, book: FormulaBook): String = when (key) {
    is SortKey.ByFormula -> book.column(key.id)?.let { "${it.headerIn(gen)} ${it.cell(m, dex).text}" } ?: m.name
    is SortKey.ByMetric -> bubbleLabel(m, key.metric, gen, dex)
}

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

/**
 * Una copia de la lista (suyo, 0.18.4: "que sea una «copia» de la sección, pero
 * no la sección en sí, que pueda volver a donde estaba pulsando atrás... y no
 * modifique lo que tenía en la sección de Pokémon"): la misma tabla con las
 * columnas de la sección, pero sus propios filtros y orden (empieza con
 * [initial]). Se abre encima, sin la barra de abajo: atrás vuelve donde estabas
 * y la sección de Pokémon no cambia. Las fichas que se abren desde aquí pasan
 * por estos, no por los de la sección.
 */
@Composable
fun ListCopyScreen(vm: DexViewModel, initial: Query, onBack: () -> Unit, onOpen: (Int) -> Unit) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val layout by vm.layout.collectAsStateWithLifecycle()
    val lastOpened by vm.lastOpened.collectAsStateWithLifecycle()
    val book by vm.formulaBook.collectAsStateWithLifecycle()
    // Lo suyo, aparte del de la sección (y que sigue al volver de una ficha).
    var encoded by rememberSaveable { mutableStateOf(StateCodec.encode(initial)) }
    val query = remember(encoded) { StateCodec.decodeQuery(encoded) }
    fun update(change: (Query) -> Query) {
        encoded = StateCodec.encode(change(query))
    }
    var showSort by remember { mutableStateOf(false) }

    val d = dex
    val gen = if (d != null) ctx.effectiveGen(d) else MAX_GEN
    val hasGame = ctx.game != null
    val chips = if (d != null) query.activeFilters(d, gen, hasGame, book) else emptyList()
    val results = remember(mons, query, book) { query.apply(mons, book = book) }
    val listState = rememberLazyListState()

    // Al volver de una ficha, el último que miraste, a la vista y resaltado un momento.
    LaunchedEffect(lastOpened, results) {
        val id = lastOpened ?: return@LaunchedEffect
        val index = results.indexOfFirst { it.id == id }
        if (index >= 0) {
            val visible = snapshotFlow { listState.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
            val first = visible.firstOrNull()?.index ?: 0
            val last = visible.lastOrNull()?.index ?: 0
            if (index < first || index > last - 1) listState.scrollToItem((index - 3).coerceAtLeast(0))
        }
        delay(1200)
        vm.clearLastOpened()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás") }
                },
                title = {
                    Column {
                        Text(
                            d?.let { copyTitle(initial, it) } ?: "Pokémon",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val count = if (mons.isEmpty()) null else "${results.size} Pokémon"
                        Text(
                            listOfNotNull(count, d?.let { ctx.label(it) }).joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showSort = true }) {
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Ordenar")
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
                if (chips.isNotEmpty()) {
                    FilterChipsBar(
                        chips = chips,
                        searched = null,
                        onClearSearch = {},
                        onRemove = { f -> update(f.remove) },
                        onClearAll = { update { it.cleared() } },
                    )
                }
                Table(
                    dex = d,
                    results = results,
                    shown = layout.shown(gen, hasGame, query.sortKey, book),
                    bars = layout.bars,
                    gen = gen,
                    sort = query.sortKey,
                    book = book,
                    descending = query.descending,
                    listState = listState,
                    highlighted = lastOpened,
                    hasFilters = chips.isNotEmpty(),
                    onSort = { key -> update { it.toggledSort(key) } },
                    onEditColumns = null,
                    onClearFilters = { update { it.cleared() } },
                    onOpen = { id ->
                        vm.pageThrough(results.map { it.id })
                        onOpen(id)
                    },
                )
            }
        }
    }

    if (showSort && d != null) {
        SortSheet(
            gen = gen,
            hasGame = hasGame,
            query = query,
            book = book,
            onPick = { key, desc -> update { it.sortedBy(key, desc) } },
            onFormula = null,
            onDismiss = { showSort = false },
        )
    }
}

/** El título de la copia: los tipos con los que se abrió ("Tierra/Agua", "Solo Agua", "Con tipo Agua"). */
private fun copyTitle(q: Query, dex: Dex): String {
    val names = q.types.yes.map { dex.type(it).name }
    return when {
        names.isEmpty() -> "Pokémon"
        q.typeCount == names.size && names.size == 1 -> "Solo ${names[0]}"
        q.typeCount == names.size -> names.joinToString("/")
        names.size == 1 -> "Con tipo ${names[0]}"
        else -> "Con tipos " + names.joinToString(" y ")
    }
}
