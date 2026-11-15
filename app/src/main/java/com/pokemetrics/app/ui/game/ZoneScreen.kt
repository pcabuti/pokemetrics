@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.data.ZoneJson
import com.pokemetrics.app.data.ZoneMethodJson
import com.pokemetrics.app.model.Build
import com.pokemetrics.app.model.DayTime
import com.pokemetrics.app.model.GameContext
import com.pokemetrics.app.model.GbaGame
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.Progress
import com.pokemetrics.app.model.STAT_NAMES
import com.pokemetrics.app.model.Season
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.ZoneEvs
import com.pokemetrics.app.model.ZoneMethod
import com.pokemetrics.app.model.ZoneRef
import com.pokemetrics.app.model.ZoneScenario
import com.pokemetrics.app.model.ZoneTable
import com.pokemetrics.app.model.Zones
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.FieldLabel
import com.pokemetrics.app.ui.components.Pills
import com.pokemetrics.app.ui.components.PokeImage
import com.pokemetrics.app.ui.components.Section
import com.pokemetrics.app.ui.components.Segmented
import com.pokemetrics.app.ui.components.TitleAction
import com.pokemetrics.app.ui.filters.SwitchRow
import com.pokemetrics.app.ui.theme.EvMixedColor
import com.pokemetrics.app.ui.theme.evColor
import com.pokemetrics.app.ui.theme.tabular
import java.time.LocalDateTime

/**
 * La página de un sitio (0.16.0): desde cuándo se llega y, por cada forma de
 * encontrarlos (caminando, Surf, cañas...), quién sale, cuánto, a qué nivel
 * y qué EVs da; arriba, la estación (Blanco) o el momento del día (Perla) y,
 * en Perla tras la Nacional, la ranura GBA, el Pokéradar...
 */
@Composable
fun ZoneScreen(
    vm: DexViewModel,
    index: Int,
    onBack: () -> Unit,
    onOpenMon: (Int) -> Unit,
    onOpenBuild: (Long) -> Unit,
) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val badges by vm.badges.collectAsStateWithLifecycle()
    val query by vm.zoneQuery.collectAsStateWithLifecycle()
    val builds by vm.builds.collectAsStateWithLifecycle()
    val d = dex
    val game = ctx.game
    val zone = d?.zones(game)?.getOrNull(index)
    val isWhite = game == GameContext.WHITE
    val progress = game?.let { badges[it] }
    val now = remember { LocalDateTime.now() }

    // El momento que se mira: el de los filtros o, si son todos, el de ahora.
    var season by rememberSaveable {
        mutableStateOf(Season.of(query.season)?.key ?: Season.ofMonth(now.monthValue).key)
    }
    var time by rememberSaveable { mutableStateOf(DayTime.of(query.time)?.key ?: DayTime.ofHour(now.hour).key) }
    var national by rememberSaveable { mutableStateOf(progress == null || progress >= Progress.FINISHED) }
    var gba by rememberSaveable { mutableStateOf(query.gba.key) }
    var radar by rememberSaveable { mutableStateOf(query.radar) }
    var swarm by rememberSaveable { mutableStateOf(query.swarm) }
    var daily by rememberSaveable { mutableStateOf(false) }
    var trainOn by remember { mutableStateOf<ZoneMethodJson?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás") }
                },
                title = {
                    Column {
                        // El sitio arriba y, debajo, la parte ("oeste (hacia Pueblo Caelestis)"):
                        // juntos no caben en una línea.
                        Text(
                            zone?.name ?: "Zona",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (d != null && zone != null) {
                            Text(
                                listOf(zone.part ?: ctx.label(d), Zones.accessLabel(zone.order).lowercase()).joinToString(" · "),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (d == null || mons.isEmpty()) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        if (zone == null) {
            Text(
                "Esta zona no está en ${ctx.label(d)}.",
                Modifier.padding(padding).padding(24.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
            return@Scaffold
        }
        val byId = remember(mons) { mons.associateBy { it.id } }
        val gen = ctx.effectiveGen(d)
        val scenario = ZoneScenario(
            season = if (isWhite) Season.of(season) else null,
            time = if (isWhite) null else DayTime.of(time),
            national = national,
            gba = if (national) GbaGame.of(gba) else GbaGame.NONE,
            radar = national && radar,
            swarm = national && swarm,
            daily = national && daily,
        ).toMap()
        val tokens = remember(zone) { zone.methods.flatMap { m -> m.rows.flatMap { it.cond.by.keys } + m.pools.flatMap { it.cond.by.keys } }.toSet() }

        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "cuando") {
                Section(
                    if (isWhite) "Estación" else "Momento del día",
                    subtitle = if (isWhite) "En Blanco cambia cada mes; ahora es ${Season.ofMonth(now.monthValue).label.lowercase()}"
                    else DayTime.of(time)?.hours?.let { "Por la hora de la DS: $it" },
                ) {
                    Spacer(Modifier.height(8.dp))
                    if (isWhite) {
                        Segmented(Season.entries.map { it.key to it.label }, season) { season = it }
                    } else {
                        Segmented(DayTime.entries.map { it.key to it.short }, time) { time = it }
                        if (!isWhite && ('n' in tokens || 'g' in tokens || 'r' in tokens || 'w' in tokens || 'k' in tokens)) {
                            Spacer(Modifier.height(4.dp))
                            SwitchRow("Con la Pokédex Nacional (tras la historia)", national) { national = it }
                            if (national) {
                                if ('g' in tokens) {
                                    FieldLabel("Juego de GBA en la ranura de la DS")
                                    Pills(GbaGame.entries, { it.key == gba }, { it.label }) { gba = it.key }
                                }
                                if ('r' in tokens) SwitchRow("Con el Pokéradar", radar) { radar = it }
                                if ('w' in tokens) SwitchRow("Con la aparición masiva de hoy aquí", swarm) { swarm = it }
                                if ('k' in tokens) SwitchRow("Con el Pokémon del día (te lo dice el dueño)", daily) { daily = it }
                            }
                        }
                    }
                }
            }
            zone.note?.let { note ->
                item(key = "nota") { Note(note) }
            }
            zone.methods.forEach { m ->
                val method = ZoneMethod.of(m.key) ?: return@forEach
                item(key = "m-${m.key}") {
                    MethodCard(
                        zone = zone,
                        m = m,
                        method = method,
                        scenario = scenario,
                        byId = byId,
                        gen = gen,
                        trainable = !zone.safari && method.repeatable,
                        onOpenMon = onOpenMon,
                        onTrain = { trainOn = m },
                    )
                }
            }
        }

        trainOn?.let { m ->
            val mine = builds.filter { it.mine }
            AlertDialog(
                onDismissRequest = { trainOn = null },
                title = { Text("¿Quién entrena aquí?") },
                text = {
                    if (mine.isEmpty()) {
                        Text("Aún no tienes Pokémon tuyos: añádelos en Partida → Mis Pokémon.")
                    } else {
                        Column {
                            Text(
                                "Sus Pokémon saldrán como botones en su contador de EVs.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                            mine.forEach { b -> TrainerRow(b, byId[b.mon], gen) {
                                trainOn = null
                                vm.setTrainZone(b.id, ZoneRef(game ?: "", zone.title, m.key))
                                onOpenBuild(b.id)
                            } }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { trainOn = null }) { Text("Cancelar") } },
            )
        }
    }
}

/** Una forma de encontrarlos en el sitio: desde cuándo, la mezcla de EVs y la tabla. */
@Composable
private fun MethodCard(
    zone: ZoneJson,
    m: ZoneMethodJson,
    method: ZoneMethod,
    scenario: Map<Char, String>,
    byId: Map<Int, Mon>,
    gen: Int,
    trainable: Boolean,
    onOpenMon: (Int) -> Unit,
    onTrain: () -> Unit,
) {
    val table = ZoneTable.of(m, scenario)
    val evs = ZoneEvs.of(table) { byId[it]?.evs }
    Section(
        method.label,
        subtitle = listOfNotNull(Zones.accessLabel(m.order), levelText(table.lo, table.hi), method.note).joinToString(" · "),
        action = { if (trainable && !table.isEmpty) TitleAction("Entrenar aquí", onTrain) },
    ) {
        if (table.isEmpty) {
            Spacer(Modifier.height(6.dp))
            Text(
                "En este momento no sale nada aquí.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Section
        }
        if (!zone.safari) {
            Spacer(Modifier.height(8.dp))
            EvMixBar(evs, height = 12)
            Spacer(Modifier.height(6.dp))
            EvLegend(evs)
            Spacer(Modifier.height(4.dp))
        }
        table.encounters.forEach { e ->
            val mon = byId[e.mon]
            EncounterRow(mon, e.mon, gen, e.pct, levelText(e.lo, e.hi), onClick = { onOpenMon(e.mon) })
        }
        table.daily.forEach { day ->
            Spacer(Modifier.height(6.dp))
            Text(
                "${day.pct} % cambia cada día${levelText(day.lo, day.hi)?.let { " ($it)" } ?: ""}: uno de estos",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                day.alts.forEach { id ->
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenMon(id) }
                            .padding(end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PokeImage(Sprites.icon(id, gen), Modifier.size(28.dp))
                        Text(byId[id]?.displayName ?: "?", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** Qué quiere decir cada color de la barra, con los EVs de media por combate. */
@Composable
private fun EvLegend(evs: ZoneEvs) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        (0..5).forEach { s ->
            val only = evs.only(s)
            val per = evs.perBattle(s)
            if (per > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(evColor(s)))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "${STAT_NAMES[s]}: solo $only % · ${decimal(per)} por combate",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (evs.mixed > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(EvMixedColor))
                Spacer(Modifier.width(4.dp))
                Text("Varios stats: ${evs.mixed} %", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Un Pokémon de la tabla: icono, nombre, cuánto sale (con su barrita), nivel y EVs. */
@Composable
private fun EncounterRow(mon: Mon?, id: Int, gen: Int, pct: Int, levels: String?, onClick: () -> Unit) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PokeImage(Sprites.icon(id, gen), Modifier.size(36.dp))
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    mon?.displayName ?: "?",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(levels, mon?.evs?.let { "da ${evShort(it)}" }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(Modifier.width(76.dp), horizontalAlignment = Alignment.End) {
                Text("$pct %", style = MaterialTheme.typography.titleMedium.tabular(), fontWeight = FontWeight.SemiBold)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(pct / 100f)
                            .height(4.dp)
                            .background(mon?.evs?.let(::evProfileColor) ?: MaterialTheme.colorScheme.outline),
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
            .padding(12.dp),
        style = MaterialTheme.typography.bodyMedium,
    )
}

/** Uno de tus Pokémon, para elegir quién entrena. */
@Composable
private fun TrainerRow(b: Build, mon: Mon?, gen: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PokeImage(Sprites.icon(b.mon, gen), Modifier.size(36.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(b.nick ?: mon?.displayName ?: "?", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text("${b.evTotal} de ${Build.MAX_EV_TOTAL} EVs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
