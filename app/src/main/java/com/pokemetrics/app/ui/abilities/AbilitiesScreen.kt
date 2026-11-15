@file:OptIn(ExperimentalMaterial3Api::class)

package com.pokemetrics.app.ui.abilities

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Psychology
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.AbilityFilterChip
import com.pokemetrics.app.model.GameContext
import com.pokemetrics.app.model.activeFilters
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.ContextTitle
import com.pokemetrics.app.ui.components.FastScroller
import com.pokemetrics.app.ui.components.RemovableChip
import com.pokemetrics.app.ui.components.SearchBackHandler
import com.pokemetrics.app.ui.components.SearchField
import com.pokemetrics.app.ui.list.ContextSheet
import com.pokemetrics.app.ui.theme.tabular
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * Todas las habilidades del contexto, por nombre: cada una con su descripción
 * y cuántos Pokémon la tienen (contando las ocultas). Antes de la Gen 3 no hay.
 * Se filtran como los movimientos (0.8.0): los puestos, en fichas arriba.
 */
@Composable
fun AbilitiesScreen(vm: DexViewModel, onOpen: (Int) -> Unit, onFilters: () -> Unit) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val results by vm.abilityResults.collectAsStateWithLifecycle()
    val search by vm.abilitySearch.collectAsStateWithLifecycle()
    val lastAbility by vm.lastAbility.collectAsStateWithLifecycle()
    val query by vm.abilityQuery.collectAsStateWithLifecycle()
    val index by vm.abilityIndex.collectAsStateWithLifecycle()
    var searching by rememberSaveable { mutableStateOf(search.isNotEmpty()) }
    var showContext by remember { mutableStateOf(false) }
    val d = dex
    val listState = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    val total = if (d != null) d.abilitiesIn(ctx.effectiveGen(d)).size else 0
    val gen = if (d != null) ctx.effectiveGen(d) else 5
    val chips = if (d != null) query.activeFilters(d, gen, ctx.game != null) else emptyList()

    fun closeSearch() {
        searching = false
        vm.setAbilitySearch("")
    }
    SearchBackHandler(searching) { closeSearch() }
    LaunchedEffect(search) { listState.scrollToItem(0) }
    LaunchedEffect(lastAbility, results) {
        val id = lastAbility ?: return@LaunchedEffect
        val index = results.indexOfFirst { it.id == id }
        if (index >= 0) {
            val visible = snapshotFlow { listState.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
            val first = visible.firstOrNull()?.index ?: 0
            val last = visible.lastOrNull()?.index ?: 0
            if (index < first || index > last - 1) listState.scrollToItem((index - 2).coerceAtLeast(0))
        }
        delay(1200)
        vm.clearLastAbility()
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
                        SearchField(search, placeholder = "Nombre de la habilidad", onDone = { keyboard?.hide() }, onChange = vm::setAbilitySearch)
                    } else {
                        ContextTitle(
                            label = "Habilidades",
                            count = if (d == null) null else buildString {
                                if (total > 0) append(if (results.size != total) "${results.size} de $total" else "$total").append(" · ")
                                append(ctx.label(d))
                            },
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
                    if (!searching && total > 0) {
                        IconButton(onClick = { searching = true }) { Icon(Icons.Filled.Search, contentDescription = "Buscar") }
                    }
                    if (total > 0) {
                        IconButton(onClick = onFilters) {
                            BadgedBox(badge = { if (chips.isNotEmpty()) Badge { Text(chips.size.toString()) } }) {
                                Icon(Icons.Filled.FilterList, contentDescription = "Filtros")
                            }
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
            if (chips.isNotEmpty() && total > 0) {
                AbilityChipsBar(
                    chips = chips,
                    onRemove = { f -> vm.updateAbilityQuery(f.remove) },
                    onClearAll = { vm.updateAbilityQuery { it.cleared() } },
                )
            }
            Box(Modifier.fillMaxSize()) {
                when {
                    d == null || mons.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    total == 0 -> NoAbilities(ctx) { showContext = true }
                    results.isEmpty() && chips.isNotEmpty() -> Message("Ninguna habilidad cumple todo.", "Quitar los filtros", Icons.Filled.SearchOff) {
                        vm.updateAbilityQuery { it.cleared() }
                        vm.setAbilitySearch("")
                    }
                    results.isEmpty() -> Message("Ninguna habilidad se llama así.", "Borrar la búsqueda", Icons.Filled.SearchOff) { vm.setAbilitySearch("") }
                    else -> {
                        LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                            itemsIndexed(results, key = { _, a -> a.id }) { i, a ->
                                val highlighted = a.id == lastAbility
                                val base = if (i % 2 == 1) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface
                                val background by animateColorAsState(
                                    if (highlighted) MaterialTheme.colorScheme.primaryContainer else base,
                                    tween(if (highlighted) 150 else 900),
                                    label = "row",
                                )
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .drawBehind { drawRect(background) }
                                        .clickable { onOpen(a.id) }
                                        .padding(horizontal = 16.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(a.n, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            a.d,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            (index[a.id]?.count ?: 0).toString(),
                                            style = MaterialTheme.typography.titleMedium.tabular(),
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text("Pokémon", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            }
                        }
                        FastScroller(
                            state = listState,
                            count = results.size,
                            label = { i -> results.getOrNull(i)?.n?.take(1)?.uppercase() ?: "" },
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                }
            }
        }
    }
    if (showContext && d != null) {
        ContextSheet(dex = d, ctx = ctx, onChange = vm::setContext, onDismiss = { showContext = false })
    }
}

/** Los filtros puestos, en una línea (tocar uno lo quita). Solo sale si hay alguno. */
@Composable
private fun AbilityChipsBar(
    chips: List<AbilityFilterChip>,
    onRemove: (AbilityFilterChip) -> Unit,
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

@Composable
private fun NoAbilities(ctx: GameContext, onChange: () -> Unit) {
    Message(
        "En la Gen ${ctx.gen} no hay habilidades: llegaron en la Gen 3 (Rubí y Zafiro).",
        "Cambiar de generación",
        Icons.Filled.Psychology,
        onChange,
    )
}

@Composable
private fun Message(text: String, button: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.outline,
        )
        Spacer(Modifier.height(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onClick) { Text(button) }
    }
}
