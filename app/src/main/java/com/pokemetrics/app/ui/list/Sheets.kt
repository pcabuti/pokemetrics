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

/** De qué juego (o generación) se habla, y lo que has elegido en tu partida. */
@Composable
fun ContextSheet(dex: Dex, ctx: GameContext, onChange: (GameContext) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding(),
        ) {
            Text("¿A qué juegas?", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            dex.games.forEach { (key, game) ->
                ContextOption(
                    title = game.n,
                    subtitle = "Generación ${game.gen}: sus stats, tipos y habilidades, y dónde se consigue cada Pokémon",
                    selected = ctx.game == key,
                ) { onChange(ctx.copy(game = key)) }
            }
            ContextOption(
                title = "Ningún juego en concreto",
                subtitle = "Solo una generación: cómo eran entonces los Pokémon, sin nada de un juego",
                selected = ctx.game == null,
            ) { onChange(ctx.copy(game = null)) }

            val game = ctx.game?.let { dex.games[it] }
            if (game == null) {
                Caption("Generación")
                Pills(
                    options = (1..MAX_GEN).toList(),
                    selected = { it == ctx.gen },
                    label = { "Gen $it" },
                    onToggle = { onChange(ctx.copy(gen = it)) },
                )
            } else {
                fun name(key: String) = dex.species.values.firstOrNull { it.n.lowercase() == key }?.n ?: key
                Caption("Tu inicial en ${game.n}")
                Pills(
                    options = listOf<String?>(null) + game.starters,
                    selected = { it == ctx.starter },
                    label = { it?.let(::name) ?: "Sin decir" },
                    onToggle = { onChange(ctx.withPick(GameContext.STARTER, it)) },
                )
                if (game.fossils.isNotEmpty()) {
                    Caption("Tu fósil")
                    Pills(
                        options = listOf<String?>(null) + game.fossils,
                        selected = { it == ctx.fossil },
                        label = { it?.let(::name) ?: "Sin decir" },
                        onToggle = { onChange(ctx.withPick(GameContext.FOSSIL, it)) },
                    )
                }
                Text(
                    "Si lo dices, los que no elegiste pasan a «solo intercambiando», con sus evoluciones. " +
                        "Cada juego recuerda lo suyo.",
                    Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ContextOption(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
