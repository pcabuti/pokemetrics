@file:OptIn(ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.STAT_NAMES
import com.pokemetrics.app.model.STAT_SHORT
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.ZoneEvs
import com.pokemetrics.app.model.ZoneView
import com.pokemetrics.app.model.Zones
import com.pokemetrics.app.ui.components.PokeImage
import com.pokemetrics.app.ui.theme.EvMixedColor
import com.pokemetrics.app.ui.theme.evColor
import com.pokemetrics.app.ui.theme.tabular
import java.util.Locale

// Piezas de las zonas: la barra de los EVs, la ficha de cada zona en la lista,
// cuánto se tarda en llegar...

/** "2 At", "1 PS · 1 Vel": los EVs de un Pokémon en corto. */
internal fun evShort(ev: List<Int>?): String =
    ev?.indices?.filter { ev[it] > 0 }?.joinToString(" · ") { "${ev[it]} ${STAT_SHORT[it]}" } ?: "?"

/** El color de lo que da uno: el de su stat si es uno solo; si son varios, el de "varios". */
internal fun evProfileColor(ev: List<Int>): Color {
    val stats = ev.indices.filter { ev[it] > 0 }
    return if (stats.size == 1) evColor(stats[0]) else EvMixedColor
}

/** Un número con coma: 1,3. */
internal fun decimal(x: Double): String = String.format(Locale("es", "ES"), "%.1f", x).removeSuffix(",0")

/** "1 EV", "1,3 EVs", "2 EVs". */
internal fun evsText(x: Double): String = decimal(x).let { if (it == "1") "1 EV" else "$it EVs" }

/**
 * Lo que da de EVs una zona, como una barra partida: cada trozo, lo que da un
 * grupo de Pokémon (en el color de su stat; los de varios stats, en gris
 * violeta; lo que cambia cada día, en gris).
 */
@Composable
internal fun EvMixBar(evs: ZoneEvs, modifier: Modifier = Modifier, height: Int = 10) {
    val parts = evs.profiles()
    Row(
        modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(RoundedCornerShape(height.dp / 2))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        parts.forEach { (ev, pct) ->
            if (pct > 0) {
                Box(
                    Modifier
                        .weight(pct.toFloat())
                        .fillMaxHeight()
                        .background(evProfileColor(ev)),
                )
            }
        }
        if (evs.variable > 0) {
            Box(
                Modifier
                    .weight(evs.variable.toFloat())
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
        }
    }
}

/** Lo que da, en palabras: "80 % solo Ataque · 20 % solo PS" (lo más grande primero). */
internal fun evMixText(evs: ZoneEvs, max: Int = 3): String {
    val parts = evs.profiles().take(max).map { (ev, pct) ->
        val stats = ev.indices.filter { ev[it] > 0 }
        if (stats.size == 1) "$pct % solo ${STAT_NAMES[stats[0]]}"
        else "$pct % " + stats.joinToString(" y ") { STAT_NAMES[it] }
    }
    val tail = if (evs.variable > 0) listOf("${evs.variable} % cambia cada día") else emptyList()
    return (parts + tail).joinToString(" · ")
}

/** Cuándo se llega: el número de medallas en una pastilla ("Fin": tras la historia). */
@Composable
internal fun AccessBadge(order: Int, modifier: Modifier = Modifier) {
    val b = Zones.badges(order)
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.MilitaryTech,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = if (b == null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(2.dp))
        Text(
            b?.toString() ?: "Fin",
            style = MaterialTheme.typography.labelMedium.tabular(),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Una zona en la lista: el sitio y la forma, desde cuándo, los niveles; la
 * barra de los EVs y lo que da (o, si se busca algo, cuánto de eso); y quién
 * sale, con su % y sus EVs.
 */
@Composable
internal fun ZoneCard(
    v: ZoneView,
    wanted: Set<Int>,
    byId: Map<Int, Mon>,
    gen: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        v.zone.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(
                            v.method.label,
                            levelText(v.table.lo, v.table.hi),
                            v.momentLabel,
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                AccessBadge(v.order)
            }
            if (!v.zone.safari) {
                Spacer(Modifier.height(8.dp))
                EvMixBar(v.evs)
                Spacer(Modifier.height(5.dp))
                if (wanted.isNotEmpty()) {
                    Text(
                        "Lo que buscas: ${v.evs.useful(wanted)} % · ${evsText(v.evs.perBattle(wanted))} por combate",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    evMixText(v.evs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Zona Safari: sin combates, no da EVs",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                v.table.encounters.forEach { e ->
                    val m = byId[e.mon]
                    MonPct(e.mon, gen, e.pct, m?.evs)
                }
                v.table.daily.forEach { d ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            contentAlignment = Alignment.Center,
                        ) { Text("?", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Text("${d.pct} %", style = MaterialTheme.typography.labelMedium.tabular(), fontWeight = FontWeight.SemiBold)
                        Text("del día", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** Un Pokémon de una zona en corto: su icono, cuánto sale y qué EVs da. */
@Composable
private fun MonPct(id: Int, gen: Int, pct: Int, ev: List<Int>?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PokeImage(Sprites.icon(id, gen), Modifier.size(32.dp))
        Text("$pct %", style = MaterialTheme.typography.labelMedium.tabular(), fontWeight = FontWeight.SemiBold)
        Text(
            evShort(ev),
            style = MaterialTheme.typography.labelSmall,
            color = ev?.let(::evProfileColor) ?: MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

internal fun levelText(lo: Int, hi: Int): String? = when {
    lo <= 0 -> null
    lo == hi -> "Nv. $lo"
    else -> "Nv. $lo–$hi"
}
