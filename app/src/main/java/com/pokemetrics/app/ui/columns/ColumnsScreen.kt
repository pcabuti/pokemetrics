@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.columns

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.ColumnGroup
import com.pokemetrics.app.model.ColumnPreset
import com.pokemetrics.app.model.ListColumn
import com.pokemetrics.app.model.ListLayout
import com.pokemetrics.app.model.MAX_GEN
import com.pokemetrics.app.model.Metric
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.Pill
import com.pokemetrics.app.ui.list.TableSizes
import com.pokemetrics.app.ui.list.tableWidth

/** Qué columnas tiene la lista y en qué orden. Los cambios se ven al momento. */
@Composable
fun ColumnsScreen(vm: DexViewModel, onBack: () -> Unit) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val layout by vm.layout.collectAsStateWithLifecycle()
    val d = dex
    val gen = if (d != null) ctx.effectiveGen(d) else MAX_GEN
    val hasGame = ctx.game != null
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val fontScale = LocalDensity.current.fontScale

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Columnas de la lista") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    if (layout.columns != ListLayout().columns) {
                        TextButton(onClick = { vm.updateLayout { it.copy(columns = ListLayout().columns) } }) {
                            Text("Las de siempre")
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            item {
                Hint(
                    "A la izquierda siempre se ven el icono, el nombre y el número. En la lista, toca la " +
                        "cabecera de una columna para ordenar por ella; otra vez, al revés.",
                )
            }

            item { Title("De un toque") }
            item {
                FlowRow(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ColumnPreset.entries.filter { !it.needsGame || hasGame }.forEach { p ->
                        Pill(p.label, selected = layout.columns == p.columns) {
                            vm.updateLayout { it.copy(columns = p.columns) }
                        }
                    }
                }
            }

            item {
                Title("En la lista, por este orden")
                val shown = layout.shown(gen, hasGame, Metric.NATIONAL).map { it.column }
                Hint(
                    when {
                        shown.isEmpty() -> "Ninguna: la lista enseña solo quién es cada uno."
                        tableWidth(shown, TableSizes(fontScale)) <= screenWidth -> "Caben todas a lo ancho de la pantalla."
                        else -> "No caben todas: desliza la lista a los lados (lo de la izquierda se queda fijo)."
                    } + if (layout.columns.size > 1) " Arrastra ≡ para cambiar el orden." else "",
                )
            }
            item {
                OrderedColumns(
                    columns = layout.columns,
                    gen = gen,
                    hasGame = hasGame,
                    onMove = { from, to -> vm.updateLayout { it.move(from, to) } },
                    onRemove = { c -> vm.updateLayout { it.toggle(c) } },
                )
            }
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { vm.updateLayout { it.copy(bars = !it.bars) } }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Barritas de color bajo los stats", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "De rojo (bajo) a verde (alto), para verlos de un vistazo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = layout.bars, onCheckedChange = null)
                }
                HorizontalDivider()
            }

            ColumnGroup.entries.forEach { group ->
                val columns = ListColumn.entries.filter { it.group == group }
                item(key = "g-${group.name}") { Title(group.label) }
                items(columns, key = { it.name }) { c ->
                    CatalogRow(
                        column = c,
                        gen = gen,
                        checked = c in layout.columns,
                        note = c.unavailableNote(gen, hasGame),
                    ) { vm.updateLayout { it.toggle(c) } }
                }
            }
        }
    }
}

/** Por qué una columna elegida no se ve ahora (null: sí se ve). */
private fun ListColumn.unavailableNote(gen: Int, hasGame: Boolean): String? = when {
    needsGame && !hasGame -> "Solo se ve con un juego elegido"
    gen < minGen -> "No existe en la Gen $gen (desde la $minGen)"
    else -> null
}

@Composable
private fun Title(text: String) {
    Text(
        text,
        Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** La cabecera tal como sale en la lista, en pequeño. */
@Composable
private fun HeaderTag(text: String) {
    Box(
        Modifier
            .widthIn(min = 40.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/**
 * Las columnas elegidas, en su orden: se arrastran por el asa (≡) para
 * moverlas y la ✕ las quita. Hecho a mano: cada fila mide lo mismo, así que al
 * pasar media fila se intercambia con la vecina y sigue bajo el dedo.
 */
@Composable
private fun OrderedColumns(
    columns: List<ListColumn>,
    gen: Int,
    hasGame: Boolean,
    onMove: (Int, Int) -> Unit,
    onRemove: (ListColumn) -> Unit,
) {
    val rowHeight = 52.dp
    val rowPx = with(LocalDensity.current) { rowHeight.toPx() }
    var dragged by remember { mutableStateOf<ListColumn?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val current by rememberUpdatedState(columns)
    val move by rememberUpdatedState(onMove)
    val haptics = LocalHapticFeedback.current

    Column(Modifier.fillMaxWidth()) {
        columns.forEach { c ->
            key(c) {
                val isDragged = dragged == c
                val note = c.unavailableNote(gen, hasGame)
                Row(
                    Modifier
                        .zIndex(if (isDragged) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (isDragged) offset else 0f
                            shadowElevation = if (isDragged) 8f else 0f
                        }
                        .fillMaxWidth()
                        .height(rowHeight)
                        .background(
                            if (isDragged) MaterialTheme.colorScheme.surfaceContainerHigh
                            else MaterialTheme.colorScheme.surface,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(rowHeight)
                            .pointerInput(c) {
                                detectDragGestures(
                                    onDragStart = {
                                        dragged = c
                                        offset = 0f
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDragEnd = {
                                        dragged = null
                                        offset = 0f
                                    },
                                    onDragCancel = {
                                        dragged = null
                                        offset = 0f
                                    },
                                ) { change, amount ->
                                    change.consume()
                                    offset += amount.y
                                    val list = current
                                    val from = list.indexOf(c)
                                    if (offset > rowPx / 2 && from in 0 until list.lastIndex) {
                                        move(from, from + 1)
                                        offset -= rowPx
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } else if (offset < -rowPx / 2 && from > 0) {
                                        move(from, from - 1)
                                        offset += rowPx
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.DragHandle,
                            contentDescription = "Arrastrar para mover",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        Modifier
                            .weight(1f)
                            .alpha(if (note == null) 1f else 0.5f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HeaderTag(c.headerIn(gen))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                c.labelIn(gen),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (note != null) {
                                Text(
                                    note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    IconButton(onClick = { onRemove(c) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Quitar ${c.labelIn(gen)}")
                    }
                }
            }
        }
    }
}

/** Una columna del catálogo: marcada, está en la lista (al final, al ponerla). */
@Composable
private fun CatalogRow(column: ListColumn, gen: Int, checked: Boolean, note: String?, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(12.dp))
        Column(
            Modifier
                .weight(1f)
                .alpha(if (note == null) 1f else 0.6f),
        ) {
            Text(column.labelIn(gen), style = MaterialTheme.typography.bodyLarge)
            if (note != null) {
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(8.dp))
        HeaderTag(column.headerIn(gen))
        Spacer(Modifier.width(12.dp))
    }
}
