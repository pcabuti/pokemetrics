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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.GameContext
import com.pokemetrics.app.model.MAX_GEN
import com.pokemetrics.app.model.Metric
import com.pokemetrics.app.model.MetricGroup
import com.pokemetrics.app.model.Query
import com.pokemetrics.app.ui.components.Caption
import com.pokemetrics.app.ui.components.Pills

/** Elegir por qué se ordena la lista y en qué sentido. */
@Composable
fun SortSheet(
    gen: Int,
    hasGame: Boolean,
    query: Query,
    onPick: (Metric, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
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
                        onClick = { onPick(query.sort, false) },
                        label = { Text("De menor a mayor") },
                        leadingIcon = { Icon(Icons.Filled.ArrowUpward, contentDescription = null) },
                    )
                    FilterChip(
                        selected = query.descending,
                        onClick = { onPick(query.sort, true) },
                        label = { Text("De mayor a menor") },
                        leadingIcon = { Icon(Icons.Filled.ArrowDownward, contentDescription = null) },
                    )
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
                                    val desc = if (m == query.sort) query.descending else m.descByDefault
                                    onPick(m, desc)
                                    onDismiss()
                                }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = m == query.sort, onClick = null, modifier = Modifier.padding(12.dp))
                            Text(m.labelIn(gen), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
}

