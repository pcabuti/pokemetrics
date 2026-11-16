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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pokemetrics.app.model.Build
import com.pokemetrics.app.model.DayTime
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.EvStep
import com.pokemetrics.app.model.EvTraining
import com.pokemetrics.app.model.GameContext
import com.pokemetrics.app.model.Hit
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
import com.pokemetrics.app.ui.builds.NumberField
import com.pokemetrics.app.ui.components.FieldLabel
import com.pokemetrics.app.ui.components.PokeImage
import com.pokemetrics.app.ui.components.Section
import com.pokemetrics.app.ui.components.TitleAction
import com.pokemetrics.app.ui.components.hitColor
import com.pokemetrics.app.ui.filters.SwitchRow
import com.pokemetrics.app.ui.theme.evColor
import com.pokemetrics.app.ui.theme.tabular
import java.time.LocalDateTime

/**
 * El contador de EVs de uno de tus Pokémon (0.16.0): lo que lleva, stat a
 * stat (con la raya de 252); quién sale donde entrena, como botones (tocas a
 * quien derrotas y se suma, con su objeto y el Pokérus); otro Pokémon
 * cualquiera; vitaminas, plumas y bayas; y deshacer lo último. Con un
 * objetivo (0.16.1, de Claude, del banco: "un objetivo de EVs, o el build al
 * que va, con aviso al llegar"): la raya de cada stat es la suya, lo que falta
 * y lo que sobra, el aviso al llegar y, en los botones, quién le sobra.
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
    goalSources: List<Build> = emptyList(),
    onGoal: (List<Int>?) -> Unit = {},
) {
    val byId = remember(mons) { mons.associateBy { it.id } }
    val last = build.evLog.lastOrNull()
    val goal = build.evGoal
    var editingGoal by remember { mutableStateOf(false) }
    Section(
        "EVs",
        subtitle = "Lleva ${build.evTotal} de ${Build.MAX_EV_TOTAL}. Toca a quien derrotas y se suma lo que da " +
            "(con su objeto y el Pokérus); 252 ya es lo más útil en un stat.",
        action = { if (last != null) TitleAction("Deshacer", onUndo) },
    ) {
        Spacer(Modifier.height(10.dp))
        build.evs.forEachIndexed { i, v -> EvRow(i, v, goal?.get(i)) }
        if (last != null) {
            Text(
                "Lo último: ${last.label} (${deltaText(last.delta)})",
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // El objetivo: a qué EVs va, lo que falta y lo que sobra, y el aviso al llegar.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FieldLabel("Objetivo", Modifier.weight(1f))
            TitleAction(if (goal == null) "Ponerlo" else "Cambiar") { editingGoal = true }
        }
        if (goal == null) {
            Text(
                "Pon los EVs a los que va (o cópialos de su build): te aviso al llegar y te marco quién le sobra.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            GoalStatus(build.evs, goal, last, gen)
        }
        if (editingGoal) {
            EvGoalDialog(
                current = goal,
                sources = goalSources,
                nameOf = { b -> byId[b.mon]?.displayName ?: dex.byId[b.mon]?.n ?: "?" },
                onSave = { g ->
                    onGoal(g)
                    editingGoal = false
                },
                onDismiss = { editingGoal = false },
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
                "${zone.title} es de ${dex.games[ref.game]?.n ?: ref.game}: cambia el juego en Ajustes para ver sus Pokémon.",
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
            // Con objetivo, los que le van bien primero y los que le sobran al final; dentro, los que más salen ahora.
            val fits = all.associateWith { id ->
                val foe = byId[id]
                val gain = EvTraining.battle(foe?.evs ?: List(6) { 0 }, build.item, build.pokerus, gen)
                when {
                    goal != null -> EvTraining.fit(build.evs, gain, goal)
                    EvTraining.capped(build.evs, gain).all { it <= 0 } -> EvTraining.Fit.NOTHING
                    else -> null
                }
            }
            val order = all.sortedWith(compareBy<Int> { EvTraining.fitRank(fits[it]) }.thenByDescending { pctNow[it] ?: -1 })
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
                    val gain = EvTraining.battle(foe.evs ?: List(6) { 0 }, build.item, build.pokerus, gen)
                    DefeatButton(foe, gen, pctNow[id], gain, fits[id]) { onBattle(foe) }
                }
            }
        }

        FieldLabel("Otro Pokémon derrotado")
        MonSearch(mons, placeholder = "Nombre o número", max = 6) { m -> onBattle(m) }

        FieldLabel("Vitaminas, plumas y bayas")
        if (goal != null) {
            Text(
                "Con su objetivo: resaltados, los que le van bien; tachados, los que le sobran o le quitan lo que quiere.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        EvTraining.kindsIn(gen).forEach { kind ->
            Text(
                "${kind.label}: ${EvTraining.itemRule(kind, gen)}",
                Modifier.padding(top = 6.dp, bottom = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (0..5).forEach { s ->
                    val fit = EvTraining.itemFit(build.evs, EvTraining.item(build.evs, kind, s, gen), goal)
                    ItemButton(STAT_SHORT[s], s, fit, Modifier.weight(1f)) { onItem(kind, s) }
                }
            }
        }
    }
}

/**
 * Un stat: su nombre, la barra hasta 255 con la raya de 252 (o la de su
 * objetivo, más marcada), y el número (con el objetivo: "137/252").
 */
@Composable
private fun EvRow(stat: Int, value: Int, goal: Int?) {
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
                    .background(if (goal == 0) MaterialTheme.colorScheme.error else evColor(stat)),
            )
            // La raya: la de su objetivo o, sin él, la de 252.
            val mark = goal ?: Build.USEFUL_EV
            if (mark > 0) {
                Box(
                    Modifier
                        .fillMaxWidth(mark / Build.MAX_EV.toFloat())
                        .fillMaxHeight(),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Box(
                        Modifier
                            .width(if (goal != null) 3.dp else 2.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (goal != null) 0.85f else 0.45f)),
                    )
                }
            }
        }
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        val small = MaterialTheme.typography.labelSmall.fontSize
        val color = when {
            goal == null -> if (value >= Build.USEFUL_EV) evColor(stat) else MaterialTheme.colorScheme.onSurface
            value > goal -> MaterialTheme.colorScheme.error
            goal > 0 && value == goal -> evColor(stat)
            goal == 0 -> muted
            else -> MaterialTheme.colorScheme.onSurface
        }
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold)) { append(value.toString()) }
                if (goal != null && goal > 0) {
                    if (value == goal) {
                        withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) { append(" ✓") }
                    } else {
                        withStyle(SpanStyle(color = muted, fontSize = small)) { append("/$goal") }
                    }
                }
            },
            Modifier.width(if (goal != null) 76.dp else 44.dp),
            style = MaterialTheme.typography.titleSmall.tabular(),
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

/** Con objetivo: el aviso al llegar, lo que sobra (y con qué baya se quita) y lo que falta. */
@Composable
private fun GoalStatus(evs: List<Int>, goal: List<Int>, last: EvStep?, gen: Int) {
    val good = hitColor(Hit.SUPER)
    val before = last?.let { st -> evs.mapIndexed { i, v -> v - st.delta[i] } }
    val reachedNow = before?.let { EvTraining.reached(it, evs, goal) }.orEmpty()
    val done = EvTraining.done(evs, goal)
    if (done || reachedNow.isNotEmpty()) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(good.copy(alpha = 0.16f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(
                when {
                    done -> "¡Objetivo cumplido! Tiene justo sus EVs: ya no le hace falta entrenar más."
                    else -> "¡" + joinEs(reachedNow.map { STAT_NAMES[it] }) +
                        (if (reachedNow.size == 1) " ya está en su objetivo" else " ya están en su objetivo") + "!"
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = good,
            )
        }
    }
    val extra = EvTraining.extra(evs, goal)
    extra.indices.filter { extra[it] > 0 }.forEach { s ->
        val berry = if (EvTraining.Kind.BERRY in EvTraining.kindsIn(gen)) " (una ${EvTraining.itemName(EvTraining.Kind.BERRY, s)} le quita 10)" else ""
        Text(
            (if (goal[s] == 0) "Tiene ${extra[s]} de ${STAT_NAMES[s]} que no quieres" else "Le sobran ${extra[s]} de ${STAT_NAMES[s]}") + berry,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
    val missing = EvTraining.missing(evs, goal)
    if (missing.any { it > 0 }) {
        Text(
            "Le faltan " + joinEs(missing.indices.filter { missing[it] > 0 }.map { "${missing[it]} de ${STAT_NAMES[it]}" }) +
                if (missing.count { it > 0 } > 1) " (${missing.sum()} en total)" else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** "A", "A y B", "A, B y C". */
private fun joinEs(parts: List<String>): String = when (parts.size) {
    0 -> ""
    1 -> parts[0]
    else -> parts.dropLast(1).joinToString(", ") + " y " + parts.last()
}

/** Elegir los EVs a los que va: a mano (de 0 a 255, 510 en total) o los de un build suyo. */
@Composable
private fun EvGoalDialog(
    current: List<Int>?,
    sources: List<Build>,
    nameOf: (Build) -> String,
    onSave: (List<Int>?) -> Unit,
    onDismiss: () -> Unit,
) {
    var values by remember { mutableStateOf(current ?: List(6) { 0 }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Objetivo de EVs") },
        text = { EvGoalForm(values, { values = it }, sources, nameOf) },
        confirmButton = {
            TextButton(onClick = { onSave(values) }, enabled = EvTraining.goalValid(values)) { Text("Guardar") }
        },
        dismissButton = {
            Row {
                if (current != null) TextButton(onClick = { onSave(null) }) { Text("Quitar") }
                TextButton(onClick = onDismiss) { Text("Cancelar") }
            }
        },
    )
}

/** Lo de dentro de [EvGoalDialog] (aparte, para poder verlo en las capturas). */
@Composable
internal fun EvGoalForm(
    values: List<Int>,
    onValues: (List<Int>) -> Unit,
    sources: List<Build>,
    nameOf: (Build) -> String,
) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text(
            "Los EVs a los que va. 252 en un stat ya es lo más útil; los que no quieras, a 0.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        (0..1).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                (0..2).forEach { col ->
                    val st = row * 3 + col
                    Column(Modifier.weight(1f)) {
                        Text(
                            STAT_NAMES[st],
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = evColor(st),
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(3.dp))
                        NumberField(values[st], 0..Build.MAX_EV, Modifier.fillMaxWidth()) { v ->
                            onValues(values.toMutableList().also { it[st] = v })
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        val total = values.sum()
        Text(
            "En total, $total de ${Build.MAX_EV_TOTAL}" + if (total > Build.MAX_EV_TOTAL) ": te pasas" else "",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (total > Build.MAX_EV_TOTAL) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (sources.isNotEmpty()) {
            FieldLabel("Los de un build suyo")
            sources.forEach { o ->
                val shape = RoundedCornerShape(10.dp)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .clip(shape)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                        .clickable { onValues(o.evs) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        listOfNotNull(nameOf(o), "Nv. ${o.level}", o.nature?.label).joinToString(" · "),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        evShort(o.evs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * Un Pokémon que se derrota: su icono, nombre, cuánto sale ahora y lo que suma
 * (+2 At). Con objetivo: los que le van bien, con el borde de su color; los que
 * le sobran (se pasa o da de lo que no quieres), en rojo y con el porqué.
 */
@Composable
private fun DefeatButton(m: Mon, gen: Int, pct: Int?, gain: List<Int>, fit: EvTraining.Fit?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val bad = fit == EvTraining.Fit.OVER || fit == EvTraining.Fit.UNWANTED
    Column(
        Modifier
            .widthIn(min = 84.dp)
            .alpha(if (fit == EvTraining.Fit.NOTHING) 0.5f else 1f)
            .clip(shape)
            .border(
                if (fit == EvTraining.Fit.GOOD || bad) 1.5.dp else 1.dp,
                when {
                    bad -> MaterialTheme.colorScheme.error
                    fit == EvTraining.Fit.GOOD -> evProfileColor(gain)
                    else -> MaterialTheme.colorScheme.outlineVariant
                },
                shape,
            )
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
        val why = when (fit) {
            EvTraining.Fit.OVER -> "te pasas"
            EvTraining.Fit.UNWANTED -> "no lo quieres"
            EvTraining.Fit.NOTHING -> "ya no suma"
            else -> null
        }
        if (why != null) {
            Text(
                why,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Una vitamina, pluma o baya para un stat. Con objetivo: la que le va bien,
 * resaltada; la que le sobra o le quita lo que quiere, tachada en gris (en rojo
 * se confundiría con los PS, que son rojos); la que no haría nada, apagada.
 */
@Composable
private fun ItemButton(label: String, stat: Int, fit: EvTraining.Fit?, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    val bad = fit == EvTraining.Fit.OVER || fit == EvTraining.Fit.UNWANTED || fit == EvTraining.Fit.LOSES
    val color = if (bad) MaterialTheme.colorScheme.onSurfaceVariant else evColor(stat)
    Box(
        modifier
            .height(34.dp)
            .alpha(if (fit == EvTraining.Fit.NOTHING) 0.35f else 1f)
            .clip(shape)
            .background(if (fit == EvTraining.Fit.GOOD) evColor(stat).copy(alpha = 0.18f) else Color.Transparent)
            .border(
                if (fit == EvTraining.Fit.GOOD) 2.dp else 1.dp,
                when {
                    fit == EvTraining.Fit.GOOD -> color
                    bad -> MaterialTheme.colorScheme.outlineVariant
                    else -> color.copy(alpha = 0.6f)
                },
                shape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = color,
            textDecoration = if (bad) TextDecoration.LineThrough else null,
        )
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
