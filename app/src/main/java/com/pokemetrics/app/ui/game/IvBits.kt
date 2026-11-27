package com.pokemetrics.app.ui.game

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pokemetrics.app.model.Build
import com.pokemetrics.app.model.Nature
import com.pokemetrics.app.ui.builds.NatureDown
import com.pokemetrics.app.ui.builds.NatureUp
import com.pokemetrics.app.ui.theme.tabular

private val IV_NAMES = listOf("PS", "At", "Df", "AtE", "DfE", "Vel")

/**
 * Sus seis IV de un vistazo (0.21.3, suyo: "algo muy visual que me diga los IV que tiene a 31 y la naturaleza desde
 * la ficha, sin tener que entrar"): una casilla por stat con lo que se sabe; los 31, llenos de color; lo que sube y
 * baja su naturaleza, en la cabecera de su stat (rojo +, azul −, como en los juegos).
 */
@Composable
internal fun IvCells(known: List<IntRange>, nature: Nature?, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (s in 0 until 6) {
            val r = known.getOrNull(s) ?: 0..Build.MAX_IV
            val up = nature != null && !nature.neutral && nature.up == s
            val down = nature != null && !nature.neutral && nature.down == s
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    IV_NAMES[s] + when {
                        up -> "+"
                        down -> "−"
                        else -> ""
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (up || down) FontWeight.Bold else FontWeight.Normal,
                    color = when {
                        up -> NatureUp
                        down -> NatureDown
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
                IvChip(r, Modifier.fillMaxWidth())
            }
        }
    }
}

/** Un IV: "31" lleno de color; un número o un tramo ("≤ 17", "12-30"), en gris; "?" si puede ser cualquiera. */
@Composable
internal fun IvChip(r: IntRange, modifier: Modifier = Modifier) {
    val perfect = r.first == Build.MAX_IV
    val unknown = r.first <= 0 && r.last >= Build.MAX_IV
    val shape = RoundedCornerShape(6.dp)
    Surface(
        modifier
            .height(22.dp)
            .then(if (unknown) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape) else Modifier),
        shape = shape,
        color = when {
            perfect -> MaterialTheme.colorScheme.tertiary
            unknown -> MaterialTheme.colorScheme.surface
            else -> MaterialTheme.colorScheme.surfaceContainerHighest
        },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                Build.ivText(r).replace(" ", ""),
                Modifier.padding(horizontal = 2.dp),
                style = MaterialTheme.typography.labelMedium.tabular(),
                fontWeight = if (perfect) FontWeight.Bold else FontWeight.SemiBold,
                color = when {
                    perfect -> MaterialTheme.colorScheme.onTertiary
                    unknown -> MaterialTheme.colorScheme.outline
                    else -> MaterialTheme.colorScheme.onSurface
                },
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

/** La naturaleza en una ficha: su nombre y lo que sube y baja ("Huraña +At −Df"); neutra, solo el nombre. */
@Composable
internal fun NatureChip(nature: Nature, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(nature.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (!nature.neutral) {
                Text(" +${IV_NAMES[nature.up]}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = NatureUp, maxLines = 1)
                Text(" −${IV_NAMES[nature.down]}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = NatureDown, maxLines = 1)
            }
        }
    }
}
