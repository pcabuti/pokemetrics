@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.pokemetrics.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pokemetrics.app.model.Phase
import com.pokemetrics.app.model.PokeType
import com.pokemetrics.app.ui.theme.onTypeColor
import com.pokemetrics.app.ui.theme.phaseColor
import com.pokemetrics.app.ui.theme.statColor
import com.pokemetrics.app.ui.theme.tabular
import com.pokemetrics.app.ui.theme.typeColor

/** El tipo, con su color. [compact] para las filas de la lista. */
@Composable
fun TypeBadge(type: PokeType, compact: Boolean = false, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(if (compact) 4.dp else 6.dp))
            .background(typeColor(type.key))
            .padding(horizontal = if (compact) 5.dp else 10.dp, vertical = if (compact) 1.dp else 4.dp),
    ) {
        Text(
            type.name,
            color = onTypeColor(type.key),
            style = if (compact) MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)
            else MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
fun TypeBadges(types: List<PokeType>, compact: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp)) {
        types.forEach { TypeBadge(it, compact) }
    }
}

/** Cuándo se consigue en el juego, como una etiqueta de color. Nada si es durante la aventura. */
@Composable
fun PhaseBadge(phase: Phase, long: Boolean = false, modifier: Modifier = Modifier) {
    if (phase == Phase.PRE && !long) return
    val c = phaseColor(phase)
    Box(
        modifier
            .clip(RoundedCornerShape(4.dp))
            .border(1.dp, c, RoundedCornerShape(4.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(
            if (long) phase.label else phase.short,
            color = c,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/** Las cifras de los stats en fila, cada una con su barrita de color debajo. */
@Composable
fun StatStrip(stats: List<Int>, gen: Int, modifier: Modifier = Modifier) {
    Row(modifier) {
        statIndexes(gen).forEach { i ->
            val v = stats[i]
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    v.toString(),
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Box(
                    Modifier
                        .width(28.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((v.coerceAtMost(180) / 180f).coerceAtLeast(0.04f))
                            .height(3.dp)
                            .background(statColor(v)),
                    )
                }
            }
        }
    }
}

/** Qué stats se enseñan: en la Gen 1, el Especial una sola vez. */
fun statIndexes(gen: Int): List<Int> = if (gen == 1) listOf(0, 1, 2, 3, 5) else listOf(0, 1, 2, 3, 4, 5)

fun statShortNames(gen: Int): List<String> =
    if (gen == 1) listOf("PS", "At", "Df", "Esp", "Vel") else listOf("PS", "At", "Df", "AtE", "DfE", "Vel")

fun statLongNames(gen: Int): List<String> =
    if (gen == 1) listOf("PS", "Ataque", "Defensa", "Especial", "Velocidad")
    else listOf("PS", "Ataque", "Defensa", "At. Esp.", "Def. Esp.", "Velocidad")

/** Un bloque con título, como las tarjetas de la ficha y de los filtros. */
@Composable
fun Section(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

/** Un rótulo pequeño dentro de una sección. */
@Composable
fun Caption(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(top = 8.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Fichas para elegir varias (o una) opciones; se colocan en varias filas si hace falta. */
@Composable
fun <T> ChoiceChips(
    options: List<T>,
    selected: (T) -> Boolean,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    onToggle: (T) -> Unit,
) {
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { o ->
            FilterChip(
                selected = selected(o),
                onClick = { onToggle(o) },
                label = { Text(label(o), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
    }
}

/** Fichas de tipos, cada una con su color cuando está elegida. */
@Composable
fun TypeChips(
    types: List<PokeType>,
    selected: Set<String>,
    modifier: Modifier = Modifier,
    onToggle: (String) -> Unit,
) {
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        types.forEach { t ->
            val on = t.key in selected
            Surface(
                onClick = { onToggle(t.key) },
                shape = RoundedCornerShape(8.dp),
                color = if (on) typeColor(t.key) else Color.Transparent,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (on) typeColor(t.key) else MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
                Text(
                    t.name,
                    Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) onTypeColor(t.key) else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Una línea "etiqueta ...... valor" de la ficha. */
@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
        Text(
            label,
            Modifier.weight(0.42f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, Modifier.weight(0.58f), style = MaterialTheme.typography.bodyMedium)
    }
}
