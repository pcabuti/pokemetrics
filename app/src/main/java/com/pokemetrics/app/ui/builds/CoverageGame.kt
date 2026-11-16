package com.pokemetrics.app.ui.builds

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.VideogameAsset
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pokemetrics.app.model.Mark
import com.pokemetrics.app.model.Phase
import com.pokemetrics.app.model.Progress
import com.pokemetrics.app.model.Query
import com.pokemetrics.app.model.WHEN_PHASES
import com.pokemetrics.app.model.cycle
import com.pokemetrics.app.model.cycleObtainable
import com.pokemetrics.app.model.cyclePhase
import com.pokemetrics.app.model.filterLabel
import com.pokemetrics.app.model.obtainable
import com.pokemetrics.app.model.toMark
import com.pokemetrics.app.ui.components.FieldLabel
import com.pokemetrics.app.ui.components.MedalTrack
import com.pokemetrics.app.ui.components.TitleAction
import com.pokemetrics.app.ui.components.TriPill
import com.pokemetrics.app.ui.components.TriPills

/**
 * "En el juego" de la cobertura por combinaciones (suyo, 0.18.4: "añade filtro
 * de «en el juego» cuando está puesto el modo combinaciones de tipo en
 * cobertura"): qué Pokémon de aquí cuentan, como en la sección "En el juego"
 * de los filtros de la lista (sin su tabla): con cuántas medallas, si se
 * consiguen y cuándo, de la Pokédex regional. Plegado, una línea con lo
 * puesto; tocarla lo abre. Cuenta en las combinaciones, la barra, la
 * estadística y la lista que se abre al tocar una.
 */
@Composable
internal fun CoverageGameFilter(
    gameName: String,
    region: String?,
    /** Lo puesto, en palabras (las fichas de los filtros). */
    summary: List<String>,
    q: Query,
    onChange: (Query) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val active = q.gameActive
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { open = !open }
                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.VideogameAsset,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("En $gameName", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    if (summary.isEmpty()) "Cuentan todos los Pokémon de aquí" else summary.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (active) TitleAction("Quitar") { onChange(Query()) }
            Icon(
                if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (open) "Cerrar" else "Abrir",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (open) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                FieldLabel("Medallas que tienes", hint = "Solo los que ya puedes conseguir con ellas.")
                MedalTrack(q.progress, Progress.FINISHED) { p -> onChange(q.copy(progress = p)) }
                FieldLabel("Disponibilidad", hint = "Tachado: solo los que no se consiguen (de otro juego o por evento).")
                TriPill(Phase.NONE.filterLabel(), q.phases.obtainable()) { onChange(q.copy(phases = q.phases.cycleObtainable())) }
                if (q.phases.obtainable() != Mark.OUT) {
                    FieldLabel("Cuándo se consiguen, como pronto", hint = "Cada uno va en una sola: cuándo lo tienes por primera vez.")
                    TriPills(
                        options = WHEN_PHASES,
                        mark = { q.phases.markOf(it) },
                        label = { it.filterLabel() },
                        onTap = { ph -> onChange(q.copy(phases = q.phases.cyclePhase(ph))) },
                    )
                }
                FieldLabel("Pokédex", hint = "De dónde es, no cuándo se consigue.")
                TriPill(
                    if (region == null) "En la Pokédex regional" else "En la Pokédex de $region",
                    q.regional.toMark(),
                ) { onChange(q.copy(regional = q.regional.cycle())) }
            }
        }
    }
}
