package com.pokemetrics.app.ui.filters

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pokemetrics.app.model.PhaseSplit
import com.pokemetrics.app.model.Query
import com.pokemetrics.app.model.isCell
import com.pokemetrics.app.model.rowLabel
import com.pokemetrics.app.model.toggleCell
import com.pokemetrics.app.ui.theme.tabular

/** Lo que ocupa la columna de los nombres de las filas frente a cada columna de cifras. */
private const val LABEL_WEIGHT = 1.45f

/**
 * "Cuándo y de dónde" (suyo, 0.16.5: "aclárame estos filtros, y acláralos en la
 * app"): las fases en filas, la Pokédex regional en columnas, y cuántos hay en
 * cada casilla. Se ve de un vistazo que no son lo mismo: los de la aventura son
 * todos de la región ("—" en la de fuera), pero hay de la región que llegan tras
 * la historia, solo intercambiando o que no están. Tocar una casilla pone justo
 * esos dos filtros (otra vez, los quita); la puesta, en el color de la app.
 */
@Composable
internal fun PhaseTable(region: String, split: PhaseSplit, q: Query, update: ((Query) -> Query) -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Spacer(Modifier.weight(LABEL_WEIGHT))
            ColumnHead("De $region", Modifier.weight(1f))
            ColumnHead("De fuera", Modifier.weight(1f))
        }
        for (phase in PhaseSplit.ROWS) {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    phase.rowLabel(),
                    Modifier.weight(LABEL_WEIGHT),
                    style = MaterialTheme.typography.bodyMedium,
                )
                for (regional in listOf(true, false)) {
                    CountCell(
                        n = split.count(phase, regional),
                        selected = q.isCell(phase, regional),
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 6.dp),
                    ) { update { it.toggleCell(phase, regional) } }
                }
            }
        }
        HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "En total",
                Modifier.weight(LABEL_WEIGHT),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            for (regional in listOf(true, false)) {
                Text(
                    split.total(regional).toString(),
                    Modifier
                        .weight(1f)
                        .padding(start = 6.dp),
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun ColumnHead(text: String, modifier: Modifier) {
    Text(
        text,
        modifier.padding(start = 6.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
    )
}

/** Una casilla: la cifra, tocable si hay alguno; sin ninguno, una raya apagada. */
@Composable
private fun CountCell(n: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier
            .heightIn(min = 34.dp)
            .clip(shape)
            .then(
                when {
                    selected -> Modifier.background(scheme.primaryContainer)
                    n == 0 -> Modifier
                    else -> Modifier.border(1.dp, scheme.outlineVariant, shape)
                },
            )
            .then(if (n > 0 || selected) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (n == 0) "—" else n.toString(),
            style = MaterialTheme.typography.bodyLarge.tabular(),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = when {
                selected -> scheme.onPrimaryContainer
                n == 0 -> scheme.onSurfaceVariant.copy(alpha = 0.5f)
                else -> scheme.onSurface
            },
        )
    }
}
