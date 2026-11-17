@file:OptIn(ExperimentalMaterial3Api::class)

package com.pokemetrics.app.ui.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.GameContext
import com.pokemetrics.app.model.MAX_GEN
import com.pokemetrics.app.model.Metric
import com.pokemetrics.app.model.MetricGroup
import com.pokemetrics.app.model.Query
import com.pokemetrics.app.model.FormulaBook
import com.pokemetrics.app.model.SortKey
import com.pokemetrics.app.ui.components.Caption
import com.pokemetrics.app.ui.components.Pills

/**
 * Elegir por qué se ordena la lista y en qué sentido: lo de la app o una de
 * tus fórmulas (0.19.0; [onFormula]: abrir una para cambiarla, o null para una
 * nueva; sin él, no se crean desde aquí).
 */
@Composable
fun SortSheet(
    gen: Int,
    hasGame: Boolean,
    query: Query,
    book: FormulaBook,
    onPick: (SortKey, Boolean) -> Unit,
    onFormula: ((Int?) -> Unit)?,
    onDismiss: () -> Unit,
) {
    val current = query.sortKey
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Text(
                    "Ordenar por",
                    Modifier.padding(horizontal = 24.dp),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    "También tocando la cabecera de una columna de la lista. Si no se ve, se pone al final.",
                    Modifier.padding(horizontal = 24.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = !query.descending,
                        onClick = { onPick(current, false) },
                        label = { Text("De menor a mayor") },
                        leadingIcon = { Icon(Icons.Filled.ArrowUpward, contentDescription = null) },
                    )
                    FilterChip(
                        selected = query.descending,
                        onClick = { onPick(current, true) },
                        label = { Text("De mayor a menor") },
                        leadingIcon = { Icon(Icons.Filled.ArrowDownward, contentDescription = null) },
                    )
                }
            }
            // Tus fórmulas, lo primero: es lo que se hace a medida.
            val formulas = book.formulas.filter { book.has(it.id) }
            if (formulas.isNotEmpty() || onFormula != null) {
                item(key = "formulas") {
                    Text(
                        "Tus fórmulas",
                        Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                items(formulas, key = { "f${it.id}" }) { f ->
                    val key = SortKey.ByFormula(f.id)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                onPick(key, if (key == current) query.descending else true)
                                onDismiss()
                            }
                            .padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = key == current, onClick = null, modifier = Modifier.padding(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(f.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                f.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (onFormula != null) {
                            IconButton(onClick = { onFormula(f.id) }) {
                                Icon(
                                    Icons.Filled.Edit,
                                    contentDescription = "Cambiar la fórmula",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                if (onFormula != null) {
                    item(key = "newFormula") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onFormula(null) }
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Nueva fórmula", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
                                if (formulas.isEmpty()) {
                                    Text(
                                        "Ordena por lo que quieras: At + Vel, máx(At, AtE) + Vel…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            MetricGroup.entries.forEach { group ->
                val metrics = Metric.entries.filter { it.group == group && it.availableIn(gen, hasGame) }
                if (metrics.isNotEmpty()) {
                    item(key = group.name) {
                        Text(
                            group.label,
                            Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    items(metrics, key = { it.name }) { m ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    // Al cambiar de criterio, su sentido natural (los stats, de mayor a menor).
                                    val key = SortKey.ByMetric(m)
                                    val desc = if (key == current) query.descending else m.descByDefault
                                    onPick(key, desc)
                                    onDismiss()
                                }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = SortKey.ByMetric(m) == current, onClick = null, modifier = Modifier.padding(12.dp))
                            Text(m.labelIn(gen), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
}

