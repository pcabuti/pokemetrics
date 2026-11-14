@file:OptIn(ExperimentalMaterial3Api::class)

package com.pokemetrics.app.ui.builds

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.Build
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.PokeImage
import com.pokemetrics.app.ui.components.Section
import com.pokemetrics.app.ui.components.TypeIcon
import com.pokemetrics.app.ui.list.ContextSheet
import kotlinx.coroutines.launch

/**
 * La sección Builds (suyo, 0.13.0): arriba, empezar uno nuevo buscando el
 * Pokémon; debajo, los guardados (el último, primero). Cada uno se ve en el
 * contexto de ahora: si su Pokémon no existe en él, se dice.
 */
@Composable
fun BuildsScreen(vm: DexViewModel, onOpen: (Long) -> Unit) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val builds by vm.builds.collectAsStateWithLifecycle()
    var showContext by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val d = dex

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = d != null) { showContext = true }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    ) {
                        Text("Builds", style = MaterialTheme.typography.titleLarge)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (d != null) "En ${ctx.label(d)}" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                Icons.Filled.ArrowDropDown,
                                contentDescription = "Cambiar de juego o generación",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (d == null || mons.isEmpty()) {
            Box(
                Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            return@Scaffold
        }
        val byId = remember(mons) { mons.associateBy { it.id } }
        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Section(
                    "Nuevo build",
                    subtitle = "Elige el Pokémon; después, sus movimientos, objeto, habilidad, nivel, naturaleza, IV y EV",
                ) {
                    Spacer(Modifier.height(8.dp))
                    MonSearch(mons) { m -> onOpen(vm.newBuild(m.id)) }
                }
            }
            if (builds.isEmpty()) {
                item {
                    Text(
                        "Aún no tienes ninguno. Cada build se guarda solo, con todo lo que le pongas.",
                        Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(builds, key = { it.id }) { b ->
                BuildCard(
                    b = b,
                    dex = d,
                    mon = byId[b.mon],
                    contextName = ctx.label(d),
                    onOpen = { onOpen(b.id) },
                    onDuplicate = { vm.duplicateBuild(b.id) },
                    onDelete = del@{
                        val gone = vm.deleteBuild(b.id) ?: return@del
                        scope.launch {
                            snackbar.currentSnackbarData?.dismiss()
                            val name = byId[b.mon]?.name ?: d.byId[b.mon]?.n ?: "?"
                            val r = snackbar.showSnackbar("Build de $name borrado", actionLabel = "Deshacer", withDismissAction = true)
                            if (r == SnackbarResult.ActionPerformed) vm.restoreBuild(gone.first, gone.second)
                        }
                    },
                )
            }
        }
    }

    if (showContext && d != null) {
        ContextSheet(dex = d, ctx = ctx, onChange = vm::setContext, onDismiss = { showContext = false })
    }
}

/**
 * Un build en la lista: el Pokémon, lo que lleva en una línea y sus cuatro
 * movimientos con el color de su tipo. Si el Pokémon no existe en el
 * contexto, en tenue y dicho.
 */
@Composable
private fun BuildCard(
    b: Build,
    dex: Dex,
    mon: Mon?,
    contextName: String,
    onOpen: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val gen = mon?.gen
    Surface(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PokeImage(Sprites.icon(b.mon, gen ?: 5), Modifier.size(44.dp).alpha(if (mon == null) 0.4f else 1f))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        mon?.displayName ?: dex.byId[b.mon]?.n ?: "?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (mon == null) "No está en $contextName" else summary(b, dex, mon),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (mon == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Más")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Duplicar") }, onClick = {
                            menu = false
                            onDuplicate()
                        })
                        DropdownMenuItem(text = { Text("Borrar") }, onClick = {
                            menu = false
                            onDelete()
                        })
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            // Los cuatro movimientos, en dos columnas.
            b.moves.chunked(2).forEach { pair ->
                Row(Modifier.padding(end = 8.dp)) {
                    pair.forEach { id ->
                        Row(Modifier.weight(1f).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            val move = id?.let { dex.move(it, gen ?: 5) }
                            if (move != null) {
                                TypeIcon(move.type, 16.dp)
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                when {
                                    id == null -> "—"
                                    else -> dex.moveName(id)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (id == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** "Nv. 50 · Firme · Agallas · Cinta Elección": lo que lleva, en corto. */
internal fun summary(b: Build, dex: Dex, mon: Mon): String = buildList {
    add("Nv. ${b.level}")
    if (mon.gen >= 3) b.nature?.let { add(it.label) }
    if (mon.gen >= 3) {
        val ability = mon.abilities.firstOrNull { it.id == b.ability } ?: mon.abilities.firstOrNull { !it.hidden }
        ability?.let { add(it.name) }
    }
    b.item?.let { k -> dex.item(k)?.takeIf { mon.gen in it.gens }?.let { add(it.n) } }
}.joinToString(" · ")
