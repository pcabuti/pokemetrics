@file:OptIn(ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.game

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pokemetrics.app.model.Build
import com.pokemetrics.app.model.DayTime
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.EvTraining
import com.pokemetrics.app.model.GameContext
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.Progress
import com.pokemetrics.app.model.STAT_NAMES
import com.pokemetrics.app.model.STAT_SHORT
import com.pokemetrics.app.model.Season
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.ZoneMethod
import com.pokemetrics.app.model.ZoneRef
import com.pokemetrics.app.model.ZoneScenario
import com.pokemetrics.app.model.ZoneTable
import com.pokemetrics.app.ui.builds.MonSearch
import com.pokemetrics.app.ui.components.FieldLabel
import com.pokemetrics.app.ui.components.PokeImage
import com.pokemetrics.app.ui.components.Section
import com.pokemetrics.app.ui.components.TitleAction
import com.pokemetrics.app.ui.filters.SwitchRow
import com.pokemetrics.app.ui.theme.evColor
import com.pokemetrics.app.ui.theme.tabular
import java.time.LocalDateTime

/**
 * El contador de EVs de uno de tus Pokémon (0.16.0): lo que lleva, stat a
 * stat (con la raya de 252); quién sale donde entrena, como botones (tocas a
 * quien derrotas y se suma, con su objeto y el Pokérus); otro Pokémon
 * cualquiera; vitaminas, plumas y bayas; y deshacer lo último.
 */
@Composable
internal fun EvTrainingCard(
    build: Build,
    dex: Dex,
    ctx: GameContext,
    mons: List<Mon>,
    badges: Map<String, Int>,
    gen: Int,
    onBattle: (Mon) -> Unit,
    onItem: (EvTraining.Kind, Int) -> Unit,
    onUndo: () -> Unit,
    onPokerus: (Boolean) -> Unit,
    onPickZone: () -> Unit,
) {
    val byId = remember(mons) { mons.associateBy { it.id } }
    val last = build.evLog.lastOrNull()
    Section(
        "EVs",
        subtitle = "Lleva ${build.evTotal} de ${Build.MAX_EV_TOTAL}. Toca a quien derrotas y se suma lo que da " +
            "(con su objeto y el Pokérus); 252 ya es lo más útil en un stat.",
        action = { if (last != null) TitleAction("Deshacer", onUndo) },
    ) {
        Spacer(Modifier.height(10.dp))
        build.evs.forEachIndexed { i, v -> EvRow(i, v) }
        if (last != null) {
            Text(
                "Lo último: ${last.label} (${deltaText(last.delta)})",
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        SwitchRow("Tiene Pokérus (dobla lo de cada combate)", build.pokerus, onPokerus)
        Text(
            itemText(build.item, dex, gen),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Dónde entrena y quién sale allí.
        val ref = ZoneRef.decode(build.trainZone)
        val zone = ref?.let { r -> dex.zones(r.game).firstOrNull { it.title == r.title } }
        val method = zone?.methods?.firstOrNull { it.key == ref?.method }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FieldLabel("Dónde entrena", Modifier.weight(1f))
            TitleAction(if (method == null) "Elegir zona" else "Cambiar", onPickZone)
        }
        if (ref == null || zone == null || method == null) {
            Text(
                "Elige una zona (o, en una zona, toca \"Entrenar aquí\"): sus Pokémon saldrán aquí como botones.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (ref.game != ctx.game) {
            Text(
                "${zone.title} es de ${dex.games[ref.game]?.n ?: ref.game}: cambia el juego arriba para ver sus Pokémon.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        } else {
            Text(
                "${zone.title} · ${ZoneMethod.of(method.key)?.label ?: method.key}",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            val isWhite = ref.game == GameContext.WHITE
            val now = remember { LocalDateTime.now() }
            val progress = badges[ref.game]
            val national = progress == null || progress >= Progress.FINISHED
            val current = ZoneTable.of(
                method,
                ZoneScenario(
                    season = if (isWhite) Season.ofMonth(now.monthValue) else null,
                    time = if (isWhite) null else DayTime.ofHour(now.hour),
                    national = national,
                ).toMap(),
            )
            // Todos los que pueden salir (en cualquier estación o momento), los de ahora primero.
            val all = remember(method, national) {
                val scenarios = if (isWhite) Season.entries.map { ZoneScenario(season = it, national = national) }
                else DayTime.entries.map { ZoneScenario(time = it, national = national) }
                scenarios.flatMap { sc -> ZoneTable.of(method, sc.toMap()).encounters.map { e -> e.mon } }.distinct()
            }
            val pctNow = current.encounters.associate { it.mon to it.pct }
            val order = all.sortedByDescending { pctNow[it] ?: -1 }
            Text(
                if (isWhite) "Los % son de ${Season.ofMonth(now.monthValue).label.lowercase()}, la estación de ahora."
                else "Los % son de ${DayTime.ofHour(now.hour).label.lowercase()}, la hora de ahora.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                order.forEach { id ->
                    val foe = byId[id] ?: return@forEach
                    DefeatButton(foe, gen, pctNow[id], EvTraining.battle(foe.evs ?: List(6) { 0 }, build.item, build.pokerus, gen)) {
                        onBattle(foe)
                    }
                }
            }
        }

        FieldLabel("Otro Pokémon derrotado")
        MonSearch(mons, placeholder = "Nombre o número", max = 6) { m -> onBattle(m) }

        FieldLabel("Vitaminas, plumas y bayas")
        EvTraining.kindsIn(gen).forEach { kind ->
            Text(
                "${kind.label}: ${EvTraining.itemRule(kind, gen)}",
                Modifier.padding(top = 6.dp, bottom = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (0..5).forEach { s ->
                    ItemButton(STAT_SHORT[s], s, Modifier.weight(1f)) { onItem(kind, s) }
                }
            }
        }
    }
}

/** Un stat: su nombre, la barra hasta 255 con la raya de 252, y el número. */
@Composable
private fun EvRow(stat: Int, value: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(STAT_NAMES[stat], Modifier.width(78.dp), style = MaterialTheme.typography.bodyMedium)
        Box(
            Modifier
                .weight(1f)
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            Box(
                Modifier
                    .fillMaxWidth((value / Build.MAX_EV.toFloat()).coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(evColor(stat)),
            )
            // La raya de 252.
            Box(
                Modifier
                    .fillMaxWidth(Build.USEFUL_EV / Build.MAX_EV.toFloat())
                    .fillMaxHeight(),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(Modifier.width(2.dp).fillMaxHeight().background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)))
            }
        }
        Text(
            value.toString(),
            Modifier.width(44.dp),
            style = MaterialTheme.typography.titleSmall.tabular(),
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            color = if (value >= Build.USEFUL_EV) evColor(stat) else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Un Pokémon que se derrota: su icono, nombre, cuánto sale ahora y lo que suma (+2 At). */
@Composable
private fun DefeatButton(m: Mon, gen: Int, pct: Int?, gain: List<Int>, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .widthIn(min = 84.dp)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PokeImage(Sprites.icon(m.id, gen), Modifier.size(40.dp))
        Text(m.displayName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            "+" + evShort(gain),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = evProfileColor(gain),
        )
        Text(
            pct?.let { "$it % ahora" } ?: "ahora no sale",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ItemButton(label: String, stat: Int, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .height(34.dp)
            .clip(shape)
            .border(1.dp, evColor(stat).copy(alpha = 0.6f), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = evColor(stat))
    }
}

/** "+2 At", "−10 PS". */
private fun deltaText(d: List<Int>): String =
    d.indices.filter { d[it] != 0 }.joinToString(" · ") { (if (d[it] > 0) "+" else "−") + "${kotlin.math.abs(d[it])} ${STAT_SHORT[it]}" }
        .ifEmpty { "no cambió nada" }

/** Lo que hace su objeto con los EVs (o cómo ganar más). */
private fun itemText(item: String?, dex: Dex, gen: Int): String {
    val name = item?.let { dex.item(it)?.n }
    val power = if (gen >= 4) EvTraining.POWER_ITEMS[item] else null
    return when {
        item == EvTraining.MACHO_BRACE -> "Lleva $name: dobla lo que da cada uno (y baja su Velocidad en combate)."
        power != null -> "Lleva $name: +4 de ${STAT_NAMES[power]} en cada combate (antes del Pokérus, que lo dobla)."
        gen >= 4 -> "Con un objeto recio (Pesa, Brazal, Cinto, Lente, Banda o Franja Recia) suma 4 a su stat en cada combate; el Brazal Firme dobla lo que da cada uno. Se elige arriba, en Objeto."
        else -> "El Brazal Firme dobla lo que da cada uno. Se elige arriba, en Objeto."
    }
}
