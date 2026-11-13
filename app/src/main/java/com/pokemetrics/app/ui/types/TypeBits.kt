@file:OptIn(ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.types

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pokemetrics.app.model.ChartDiff
import com.pokemetrics.app.model.Hit
import com.pokemetrics.app.model.PokeType
import com.pokemetrics.app.model.timesText
import com.pokemetrics.app.ui.components.TypeBadge
import com.pokemetrics.app.ui.components.hitColor
import com.pokemetrics.app.ui.theme.effectColor
import com.pokemetrics.app.ui.theme.tabular

/** El color de un multiplicador visto desde quien recibe (×4 rojo... ×0 gris); lo normal, discreto. */
@Composable
internal fun defenseColor(times: Int): Color = if (times == 100) MaterialTheme.colorScheme.outline else effectColor(times)

/** Visto desde quien ataca (superefectivo verde... no afecta rojo). */
@Composable
internal fun attackColor(times: Int): Color = hitColor(Hit.of(times))

internal fun defenseLabel(times: Int): String = when (times) {
    400 -> "muy débil"
    200 -> "débil"
    100 -> "normal"
    50 -> "resiste"
    25 -> "resiste mucho"
    else -> "inmune"
}

internal fun attackLabel(times: Int): String = when (times) {
    200 -> "superefectivo"
    100 -> "normal"
    50 -> "poco eficaz"
    else -> "no afecta"
}

/**
 * Los tipos por multiplicador: a la izquierda el multiplicador en grande y en
 * palabras; a la derecha, los tipos (cada uno abre su página). Lo normal, en
 * discreto, para que no tape lo demás.
 */
@Composable
internal fun MultiplierRows(
    groups: List<Pair<Int, List<PokeType>>>,
    label: (Int) -> String,
    color: @Composable (Int) -> Color,
) {
    // La columna de la izquierda crece con la letra del sistema: así "superefectivo · 1"
    // no deja la cifra sola en otra línea.
    val labelWidth = 96.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    groups.forEachIndexed { i, (times, types) ->
        if (i > 0) Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.width(labelWidth)) {
                Text(
                    timesText(times),
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    fontWeight = FontWeight.Bold,
                    color = color(times),
                )
                Text(
                    "${label(times)} · ${types.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FlowRow(
                Modifier
                    .weight(1f)
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                types.forEach { t -> if (times == 100) SoftTypeBadge(t) else TypeBadge(t) }
            }
        }
    }
}

/** Una diferencia con la otra tabla: el tipo y "×0 en la Gen 1 (aquí ×2)". */
@Composable
internal fun DiffRow(diff: ChartDiff, otherGen: String, color: @Composable (Int) -> Color) {
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.width(132.dp)) { TypeBadge(diff.other) }
        Text(
            timesText(diff.there),
            style = MaterialTheme.typography.titleSmall.tabular(),
            fontWeight = FontWeight.Bold,
            color = color(diff.there),
        )
        Text(
            " en la $otherGen (aquí ${timesText(diff.here)})",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** "Gen 1" o "Gen 2–5": cómo se llama la otra tabla. */
internal fun chartName(gen: Int): String = if (gen == 1) "Gen 1" else "Gen 2–5"
