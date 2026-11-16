@file:OptIn(ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.builds

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pokemetrics.app.model.BattleSetup
import com.pokemetrics.app.model.Build
import com.pokemetrics.app.model.Stages
import com.pokemetrics.app.model.Weather
import com.pokemetrics.app.ui.components.Pill
import com.pokemetrics.app.ui.components.TitleAction
import com.pokemetrics.app.ui.theme.tabular
import com.pokemetrics.app.ui.theme.typeColor

/**
 * "En combate" (0.18.3, suyo: "debo poder settear cosas que cambien algo de
 * los ataques que tengo... si algún ataque es de tipo agua, el switch de
 * lloviendo o no"): el clima, lo demás del combate y sus subidas, solo lo que
 * cambia algo de este build. Va arriba de Ataques y de Cobertura (lo mismo en
 * los dos sitios: se cambia donde se mira); debajo, lo que hace lo puesto.
 */
@Composable
internal fun BattleBar(setup: BattleSetup, update: ((Build) -> Build) -> Unit, modifier: Modifier = Modifier) {
    if (setup.isEmpty) return
    val anyOn = setup.weather != null || setup.conds.any { it.on } || (setup.atkStage ?: 0) != 0 || (setup.spaStage ?: 0) != 0
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "En combate",
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            if (anyOn) {
                TitleAction("Quitar") {
                    update { it.copy(weather = Weather.NONE, battle = emptySet(), atkStage = 0, spaStage = 0) }
                }
            }
        }
        if (setup.weathers.isNotEmpty() || setup.conds.isNotEmpty()) {
            FlowRow(
                Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                setup.weathers.forEach { (w, _) ->
                    val on = w == setup.weather
                    Pill(w.label, on, dot = typeColor(w.ballType)) {
                        update { it.copy(weather = if (on) Weather.NONE else w.key) }
                    }
                }
                setup.conds.forEach { c ->
                    Pill(c.label, c.on) { update { it.withCond(c.cond.key, !c.on) } }
                }
            }
        }
        setup.weatherBlocked?.let {
            Text(
                "Con $it, el clima no hace nada.",
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (setup.atkStage != null || setup.spaStage != null) {
            FlowRow(
                Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                setup.atkStage?.let { s -> StageStepper("Ataque", s) { v -> update { it.copy(atkStage = v) } } }
                setup.spaStage?.let { s -> StageStepper("At. Esp.", s) { v -> update { it.copy(spaStage = v) } } }
            }
        }
        val lines = setup.active
        if (lines.isEmpty()) {
            Text(
                "Toca lo que haya en el combate: la tabla y la cobertura cambian al momento.",
                Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val soft = MaterialTheme.colorScheme.onSurfaceVariant
                lines.forEach { line ->
                    val cut = line.indexOf(": ")
                    // En un solo texto: si no cabe, sigue debajo desde el principio.
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(if (cut > 0) line.substring(0, cut + 1) else line) }
                            if (cut > 0) withStyle(SpanStyle(color = soft)) { append(" " + line.substring(cut + 2)) }
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

/** Una subida de −6 a +6: "Ataque  − +2 +". */
@Composable
private fun StageStepper(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.width(8.dp))
        StepButton("−", value > -Stages.MAX) { onChange(value - 1) }
        Text(
            if (value == 0) "0" else Stages.label(value),
            Modifier.widthIn(min = 30.dp),
            style = MaterialTheme.typography.bodyMedium.tabular(),
            fontWeight = FontWeight.Bold,
            color = when {
                value > 0 -> MaterialTheme.colorScheme.primary
                value < 0 -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            textAlign = TextAlign.Center,
        )
        StepButton("+", value < Stages.MAX) { onChange(value + 1) }
    }
}

@Composable
private fun StepButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(30.dp)
            .clip(CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
        )
    }
}
