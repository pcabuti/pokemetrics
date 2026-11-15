@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.builds

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.AttackKind
import com.pokemetrics.app.model.Build
import com.pokemetrics.app.model.BuildAttack
import com.pokemetrics.app.model.BuildCalc
import com.pokemetrics.app.model.BuildView
import com.pokemetrics.app.model.CoverageScope
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.EvTraining
import com.pokemetrics.app.model.Hit
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.MonRoute
import com.pokemetrics.app.model.Nature
import com.pokemetrics.app.model.PokeType
import com.pokemetrics.app.model.PowerLine
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.TypeCombo
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.game.EvTrainingCard
import com.pokemetrics.app.ui.components.CategoryIcon
import com.pokemetrics.app.ui.components.FieldLabel
import com.pokemetrics.app.ui.components.Pill
import com.pokemetrics.app.ui.components.PokeImage
import com.pokemetrics.app.ui.components.Section
import com.pokemetrics.app.ui.components.Segmented
import com.pokemetrics.app.ui.components.TitleAction
import com.pokemetrics.app.ui.components.TypeBadges
import com.pokemetrics.app.ui.components.TypeIcon
import com.pokemetrics.app.ui.components.hitColor
import com.pokemetrics.app.ui.components.hitLabel
import com.pokemetrics.app.ui.components.statShortNames
import com.pokemetrics.app.ui.theme.tabular
import com.pokemetrics.app.ui.types.ShareBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** El ancho de cada columna de números de la tabla de ataques (×4 … ×¼). */
private val Cell = 42.dp

/** Los multiplicadores de la tabla de ataques, de más a menos (×100). */
private val TIMES = listOf(400, 200, 100, 50, 25)

/**
 * La página de un build (suyo, 0.13.0): el Pokémon con su habilidad y su
 * objeto; sus cuatro ataques con la potencia final contra ×4, ×2, ×1, ×½ y
 * ×¼ (STAB, objeto y habilidad dentro; si se pide, también su Ataque frente
 * a su At. Esp.); sus stats al nivel, con naturaleza, IV y EV; y su
 * cobertura: lo que le quita cada ataque a cada tipo (o combinación) y
 * quién le para. Todo se guarda al momento.
 */
@Composable
fun BuildScreen(
    vm: DexViewModel,
    id: Long,
    onBack: () -> Unit,
    onPickMove: (Int) -> Unit,
    onPickItem: () -> Unit,
    onChangeMon: () -> Unit,
    onOpenMon: (Int) -> Unit,
    onOpenBuild: (Long) -> Unit,
    onPickZone: () -> Unit = {},
) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val badges by vm.badges.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val builds by vm.builds.collectAsStateWithLifecycle()
    val learnerRoutes by vm.learnerRoutes.collectAsStateWithLifecycle()
    val version by vm.version.collectAsStateWithLifecycle()
    val statFactor by vm.buildStatFactor.collectAsStateWithLifecycle()
    val scope by vm.buildScope.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val d = dex
    val build = builds.firstOrNull { it.id == id }
    val mon = remember(mons, build?.mon) { build?.let { b -> mons.firstOrNull { it.id == b.mon } } }
    val update: ((Build) -> Build) -> Unit = { change -> vm.updateBuild(id, change) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás") }
                },
                title = {
                    Column {
                        Text(
                            mon?.displayName ?: build?.let { d?.byId?.get(it.mon)?.n } ?: "Build",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (d != null) {
                            Text(
                                (if (build?.mine == true) "Tuyo · " else "Build · ") + ctx.label(d),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                },
                actions = {
                    if (build != null) {
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Más") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Cambiar de Pokémon") }, onClick = {
                                    menu = false
                                    onChangeMon()
                                })
                                DropdownMenuItem(text = { Text("Duplicar") }, onClick = {
                                    menu = false
                                    vm.duplicateBuild(id)?.let(onOpenBuild)
                                })
                                DropdownMenuItem(
                                    text = { Text(if (build.mine) "Pasar a builds" else "Es mío: llevar sus EVs") },
                                    onClick = {
                                        menu = false
                                        vm.setMine(id, !build.mine)
                                    },
                                )
                                DropdownMenuItem(text = { Text("Borrar") }, onClick = {
                                    menu = false
                                    confirmDelete = true
                                })
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (d == null || mons.isEmpty()) {
            Box(
                Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            return@Scaffold
        }
        if (build == null || mon == null) {
            Column(
                Modifier
                    .padding(padding)
                    .padding(24.dp)
                    .fillMaxSize(),
            ) {
                Text(
                    if (build == null) "Este build ya no existe."
                    else "${d.byId[build.mon]?.n ?: "Este Pokémon"} no está en ${ctx.label(d)}. Cambia el contexto (en la lista de Builds) o el Pokémon.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (build != null) TextButton(onClick = onChangeMon) { Text("Cambiar de Pokémon") }
            }
            return@Scaffold
        }
        val species = remember(mons) { mons.filter { !it.isForm } }
        // Con los Pokémon de aquí, para las medias (Hierba Lazo por el peso, Giro Bola por la velocidad...).
        val view = remember(build, mon, d, statFactor, species) { BuildCalc.of(build, mon, d, statFactor, species) }
        // Cómo aprende cada movimiento (en el juego de referencia): se calcula aparte.
        val routes by produceState<Map<Int, List<MonRoute>>?>(null, mon.id, learnerRoutes) {
            val r = learnerRoutes
            value = if (r == null) null else withContext(Dispatchers.Default) { r(mon.id) }
        }
        val versionName = version?.let { d.version(it)?.n }

        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                HeaderCard(
                    view = view,
                    dex = d,
                    onChangeMon = onChangeMon,
                    onOpenMon = { onOpenMon(mon.id) },
                    onAbility = { a -> update { it.copy(ability = a, situational = false) } },
                    onSituational = { on -> update { it.copy(situational = on) } },
                    onPickItem = onPickItem,
                    nick = if (build.mine) build.nick ?: "" else null,
                    onNick = { t -> update { it.copy(nick = t.ifBlank { null }) } },
                )
            }
            if (build.mine && view.gen >= 3) {
                item {
                    EvTrainingCard(
                        build = build,
                        dex = d,
                        ctx = ctx,
                        mons = mons,
                        badges = badges,
                        gen = view.gen,
                        onBattle = { foe -> vm.trainBattle(id, foe) },
                        onItem = { kind, stat -> vm.trainItem(id, kind, stat, view.gen) },
                        onUndo = { vm.undoEvs(id) },
                        onPokerus = { on -> update { it.copy(pokerus = on) } },
                        onPickZone = onPickZone,
                        goalSources = remember(build, builds, mons) { EvTraining.goalSources(build, builds, mons) },
                        onGoal = { goal -> vm.setEvGoal(id, goal) },
                    )
                }
            }
            item {
                AttacksCard(
                    view = view,
                    dex = d,
                    routes = routes,
                    versionName = versionName,
                    statFactor = statFactor,
                    onStatFactor = vm::setBuildStatFactor,
                    onPick = onPickMove,
                )
            }
            item { StatsCard(view, update) }
            item {
                CoverageCard(
                    view = view,
                    dex = d,
                    species = species,
                    scope = scope,
                    onScope = vm::setBuildScope,
                )
            }
            item { WallsCard(view, d, species, onOpenMon) }
        }
    }

    if (confirmDelete) {
        val name = mon?.name ?: "este Pokémon"
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("¿Borrar el build?") },
            text = { Text("Se borra el build de $name con todo lo que tiene.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.deleteBuild(id)
                    onBack()
                }) { Text("Borrar") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }
}

// ---- El Pokémon, su habilidad y su objeto

@Composable
private fun HeaderCard(
    view: BuildView,
    dex: Dex,
    onChangeMon: () -> Unit,
    onOpenMon: () -> Unit,
    onAbility: (Int) -> Unit,
    onSituational: (Boolean) -> Unit,
    onPickItem: () -> Unit,
    nick: String? = null,
    onNick: (String) -> Unit = {},
) {
    val mon = view.mon
    val gen = view.gen
    Section("Pokémon", action = { TitleAction("Cambiar", onChangeMon) }) {
        if (nick != null) {
            OutlinedTextField(
                value = nick,
                onValueChange = { onNick(it.take(10)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 2.dp),
                label = { Text("Mote (si lo tiene)") },
                singleLine = true,
            )
        }
        Row(
            Modifier
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenMon),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PokeImage(Sprites.game(mon.id, gen), Modifier.size(72.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                TypeBadges(mon.types, link = false)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Nº ${mon.number} · total ${mon.total} · ver su ficha",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (gen >= 3 && mon.abilities.isNotEmpty()) {
            FieldLabel("Habilidad")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                mon.abilities.forEach { a ->
                    Pill(if (a.hidden) "${a.name} (oculta)" else a.name, view.ability?.id == a.id) { onAbility(a.id) }
                }
            }
            if (view.abilityMissing) {
                Note("La habilidad que tenía elegida no la tiene en esta generación: se cuenta ${view.ability?.name}.", warn = true)
            }
            view.situational?.let { s ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSituational(!view.build.situational) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Contar ${s.ability}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(s.condition, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = view.build.situational, onCheckedChange = null)
                }
            }
        }
        if (gen >= 2) {
            FieldLabel("Objeto")
            val item = view.item
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                    .clickable(onClick = onPickItem)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item?.n ?: "Sin objeto",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (item != null) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (item != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val effect = item?.let { itemEffect(it, gen, dex) }
                    if (effect != null) {
                        Text(effect, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (item != null) {
                        Text("No cambia la potencia de sus ataques", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (view.itemMissing) {
                val name = view.build.item?.let { dex.item(it)?.n } ?: "Su objeto"
                Note("$name no existe en la Gen $gen: no cuenta.", warn = true)
            }
            if (view.itemOnlyFor.isNotEmpty()) {
                Note("Solo le sirve a ${view.itemOnlyFor.joinToString(" y ")}: aquí no hace nada.", warn = true)
            }
        }
    }
}

@Composable
private fun Note(text: String, warn: Boolean = false) {
    Text(
        text,
        Modifier.padding(top = 6.dp),
        style = MaterialTheme.typography.bodySmall,
        color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

// ---- Los cuatro ataques, con su potencia final

@Composable
private fun AttacksCard(
    view: BuildView,
    dex: Dex,
    routes: Map<Int, List<MonRoute>>?,
    versionName: String?,
    statFactor: Boolean,
    onStatFactor: (Boolean) -> Unit,
    onPick: (Int) -> Unit,
) {
    Section("Ataques", subtitle = "La potencia final según lo que le haga al rival su tipo") {
        Spacer(Modifier.height(8.dp))
        // Cabecera: los multiplicadores, con el color de lo que son.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            TIMES.forEach { t ->
                Text(
                    timesLabel(t),
                    Modifier.width(Cell),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (t == 100) MaterialTheme.colorScheme.onSurface else hitColor(Hit.of(t)),
                    textAlign = TextAlign.End,
                )
            }
        }
        HorizontalDivider(Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
        view.build.moves.forEachIndexed { slot, id ->
            val a = view.attacks[slot]
            when {
                a != null -> AttackRow(a, routeText(a, routes, versionName), routes != null && routes[a.move.id].isNullOrEmpty()) { onPick(slot) }
                id != null && view.missingMoves[slot] -> MissingRow(dex.moveName(id), view.gen) { onPick(slot) }
                else -> EmptyRow(slot) { onPick(slot) }
            }
            if (slot < 3) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
        // Su Ataque frente a su Ataque Especial, si se pide.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { onStatFactor(!statFactor) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Contar su Ataque y su At. Esp.", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                val atk = view.stats[1]
                val spa = view.stats[3]
                Text(
                    when {
                        atk == spa -> "Ataque y At. Esp. iguales ($atk): no cambia nada"
                        atk > spa -> "Con At. Esp. $spa y Ataque $atk, los especiales ${timesText(spa.toDouble() / atk)}"
                        else -> "Con Ataque $atk y At. Esp. $spa, los físicos ${timesText(atk.toDouble() / spa)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = statFactor, onCheckedChange = null)
        }
        Text(
            "×1 es la potencia final contra quien lo recibe normal: potencia × golpes × STAB × objeto × " +
                "habilidad. Sirve para comparar; el juego, además, redondea en cada paso.",
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
        )
    }
}

private fun timesLabel(t: Int): String = when (t) {
    400 -> "×4"
    200 -> "×2"
    100 -> "×1"
    50 -> "×½"
    25 -> "×¼"
    else -> "×${t / 100}"
}

/** Cómo lo aprende (la mejor forma): "Nv. 48", "MT26", "Huevo ♂ Gible"... */
private fun routeText(a: BuildAttack, routes: Map<Int, List<MonRoute>>?, versionName: String?): String? {
    if (routes == null) return null
    val r = routes[a.move.id]?.firstOrNull() ?: return "No lo aprende" + (versionName?.let { " en $it" } ?: "")
    return listOfNotNull(r.short, r.shortDetail).joinToString(" ")
}

/** Todo lo que sale en la línea de debajo: potencia, multiplicadores y lo que hay que saber. */
private fun detailLine(a: BuildAttack): String = buildList {
    val main = a.main
    if (main != null && (a.kind == AttackKind.POWER || a.kind == AttackKind.VARIABLE)) {
        add(if (main.approx) "Pot. media ≈${powerText(main.power)}" else "Pot. ${powerText(main.power)}")
    }
    a.factors.forEach { add("${it.label} ${timesText(it.times)}") }
    a.superFactor?.let { add("${it.label} ${timesText(it.times)} si es superefectivo") }
    a.resistedFactor?.let { add("${it.label} ${timesText(it.times)} si lo resiste") }
    addAll(a.notes)
}.joinToString(" · ")

@Composable
private fun AttackRow(a: BuildAttack, route: String?, notLearned: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                TypeIcon(a.type, 20.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    a.move.name,
                    Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(4.dp))
                CategoryIcon(a.category, 14.dp)
            }
            val main = a.main
            when {
                main != null -> PowerCells(a, main, bold = true)
                a.showTimes -> TimesCells(a)
                else -> Text(
                    when (a.kind) {
                        AttackKind.STATUS -> "De estado"
                        AttackKind.VARIABLE -> "Potencia variable"
                        AttackKind.FIXED -> "Daño fijo"
                        AttackKind.OHKO -> "Fulminante"
                        AttackKind.FAILS -> "Falla"
                        AttackKind.POWER -> ""
                    },
                    Modifier.width(Cell * TIMES.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (a.kind == AttackKind.FAILS) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
        }
        // Si la potencia no es una sola: el multiplicador (STAB, eficacia, objeto...) en su línea.
        if (a.showTimes && a.main != null) {
            LineRow("Multiplicador", null) { TimesCells(a) }
        }
        // Las otras líneas: con la condición, a tope, con cada clima...
        a.extra.forEach { line ->
            LineRow(line.label.orEmpty(), line.type) { PowerCells(a, line, bold = false) }
        }
        val detail = detailLine(a)
        if (detail.isNotEmpty()) {
            Text(
                detail,
                Modifier.padding(start = 26.dp, top = 2.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (a.spread.isNotEmpty()) SpreadView(a)
        if (route != null) {
            Text(
                route,
                Modifier.padding(start = 26.dp, top = 1.dp),
                style = MaterialTheme.typography.labelSmall,
                color = if (notLearned) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** Las cifras de una línea: la potencia final contra ×4 … ×¼ ("≈" si es una media). */
@Composable
private fun PowerCells(a: BuildAttack, line: PowerLine, bold: Boolean) {
    TIMES.forEach { t ->
        Text(
            (if (line.approx) "≈" else "") + powerText(a.against(line, t)),
            Modifier.width(Cell),
            style = (if (bold) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall).tabular(),
            fontWeight = if (bold && t == 100) FontWeight.Bold else FontWeight.Normal,
            color = if (bold && t == 100) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

/** Los multiplicadores contra ×4 … ×¼: STAB, objeto, habilidad y eficacia juntos ("×3"). */
@Composable
private fun TimesCells(a: BuildAttack) {
    TIMES.forEach { t ->
        Text(
            timesText(a.timesAgainst(t)),
            Modifier.width(Cell),
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = if (t == 100) MaterialTheme.colorScheme.onSurface else hitColor(Hit.of(t)),
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

/** Una línea más de un ataque: a la izquierda, cuándo (con el tipo, si cambia); a la derecha, sus cifras. */
@Composable
private fun LineRow(label: String, type: PokeType?, cells: @Composable () -> Unit) {
    Row(Modifier.padding(start = 26.dp, top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (type != null) {
                TypeIcon(type, 14.dp)
                Spacer(Modifier.width(4.dp))
            }
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        cells()
    }
}

/** De qué depende la potencia: cada caso con su potencia (y qué parte de los Pokémon de aquí, si se sabe). */
@Composable
private fun SpreadView(a: BuildAttack) {
    Column(Modifier.padding(start = 26.dp, top = 6.dp)) {
        a.spreadTitle?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(
            Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            a.spread.forEach { sh ->
                Row(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(sh.power, style = MaterialTheme.typography.labelMedium.tabular(), fontWeight = FontWeight.Bold)
                    if (sh.condition.isNotEmpty()) {
                        Text(
                            " · ${sh.condition}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    sh.share?.let { x ->
                        Text(
                            " · " + if (x > 0 && x < 0.005) "<1 %" else "${(x * 100).roundToInt()} %",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MissingRow(name: String, gen: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "$name no existe en la Gen $gen",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun EmptyRow(slot: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Add, contentDescription = null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(6.dp))
        Text(
            "Movimiento ${slot + 1}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

// ---- Stats: nivel, naturaleza, IV y EV

@Composable
private fun StatsCard(view: BuildView, update: ((Build) -> Build) -> Unit) {
    val b = view.build
    val mon = view.mon
    val gen = view.gen
    val modern = gen >= 3
    var natures by rememberSaveable { mutableStateOf(false) }
    Section("Stats", subtitle = "A nivel ${b.level}") {
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Nivel",
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
            )
            IconButton(onClick = { update { it.copy(level = (it.level - 1).coerceAtLeast(1)) } }, enabled = b.level > 1) {
                Icon(Icons.Filled.Remove, contentDescription = "Un nivel menos")
            }
            NumberField(b.level, 1..100, Modifier.width(56.dp)) { lv -> update { it.copy(level = lv) } }
            IconButton(onClick = { update { it.copy(level = (it.level + 1).coerceAtMost(100)) } }, enabled = b.level < 100) {
                Icon(Icons.Filled.Add, contentDescription = "Un nivel más")
            }
        }
        if (modern) {
            FieldLabel("Naturaleza")
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                    .clickable { natures = true }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val n = b.nature
                Column(Modifier.weight(1f)) {
                    Text(
                        n?.label ?: "Sin elegir",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (n != null) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    Text(
                        when {
                            n == null -> "Como una neutra: no sube ni baja nada"
                            n.neutral -> "Neutra: no sube ni baja nada"
                            else -> "+${LONG[n.up]} · −${LONG[n.down]}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // La tabla: base, IV, EV y lo que sale.
        Spacer(Modifier.height(12.dp))
        val names = statShortNames(gen)
        val indexes = if (gen == 1) listOf(0, 1, 2, 3, 5) else listOf(0, 1, 2, 3, 4, 5)
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeaderText("", Modifier.weight(1f), TextAlign.Start)
            HeaderText("Base", Modifier.width(44.dp))
            if (modern) {
                HeaderText("IV", Modifier.width(56.dp))
                HeaderText("EV", Modifier.width(62.dp))
            }
            HeaderText("Nv. ${b.level}", Modifier.width(56.dp))
        }
        val nature = b.nature?.takeIf { modern && !it.neutral }
        indexes.forEachIndexed { row, i ->
            val color = when (i) {
                nature?.up -> NatureUp
                nature?.down -> NatureDown
                else -> MaterialTheme.colorScheme.onSurface
            }
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(names[row], Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = color)
                Text(
                    "${mon.stats[i]}",
                    Modifier.width(44.dp),
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                )
                if (modern) {
                    Box(Modifier.width(56.dp), contentAlignment = Alignment.CenterEnd) {
                        NumberField(b.ivs[i], 0..Build.MAX_IV, Modifier.width(44.dp)) { v ->
                            update { it.copy(ivs = it.ivs.toMutableList().also { l -> l[i] = v }) }
                        }
                    }
                    Box(Modifier.width(62.dp), contentAlignment = Alignment.CenterEnd) {
                        NumberField(b.evs[i], 0..Build.MAX_EV, Modifier.width(50.dp)) { v ->
                            update {
                                // Nunca más de 510 en total: lo que no cabe, no entra.
                                val others = it.evTotal - it.evs[i]
                                val ok = v.coerceAtMost(Build.MAX_EV_TOTAL - others).coerceAtLeast(0)
                                it.copy(evs = it.evs.toMutableList().also { l -> l[i] = ok })
                            }
                        }
                    }
                }
                Text(
                    "${view.stats[i]}",
                    Modifier.width(56.dp),
                    style = MaterialTheme.typography.bodyLarge.tabular(),
                    fontWeight = FontWeight.Bold,
                    color = color,
                    textAlign = TextAlign.End,
                )
            }
        }
        if (modern) {
            val left = Build.MAX_EV_TOTAL - b.evTotal
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "EV: ${b.evTotal} de ${Build.MAX_EV_TOTAL}" + if (left > 0) " · quedan $left" else " · todos puestos",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (b.ivs.any { it != Build.MAX_IV }) TitleAction("IV a 31") { update { it.copy(ivs = List(6) { Build.MAX_IV }) } }
                if (b.evTotal > 0) TitleAction("Quitar EV") { update { it.copy(evs = List(6) { 0 }) } }
            }
            Note("Más de ${Build.USEFUL_EV} EV en un stat no sirven: cada 4 son un punto a nivel 100.")
        } else {
            Note("En la Gen $gen, con DV 15 y sin experiencia de stats (aún no se pueden cambiar aquí).")
        }
    }
    if (natures) {
        NatureDialog(b.nature, onPick = { n ->
            update { it.copy(nature = n) }
            natures = false
        }, onDismiss = { natures = false })
    }
}

private val LONG = listOf("PS", "Ataque", "Defensa", "At. Esp.", "Def. Esp.", "Velocidad")
private val SHORT = listOf("PS", "At", "Df", "AtE", "DfE", "Vel")

@Composable
private fun HeaderText(text: String, modifier: Modifier, align: TextAlign = TextAlign.End) {
    Text(
        text,
        modifier,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold,
        textAlign = align,
        maxLines = 1,
    )
}

/** Elegir la naturaleza en un cuadro (la rejilla de [NatureGrid]). */
@Composable
private fun NatureDialog(current: Nature?, onPick: (Nature?) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Naturaleza") },
        text = { NatureGrid(current, onPick) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
        dismissButton = { TextButton(onClick = { onPick(null) }) { Text("Sin naturaleza") } },
    )
}

/**
 * Las 25 naturalezas como en los juegos: una rejilla con lo que sube en las
 * filas (en rojo) y lo que baja en las columnas (en azul); en la diagonal,
 * las neutras.
 */
@Composable
internal fun NatureGrid(current: Nature?, onPick: (Nature) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "",
                Modifier.width(40.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Nature.GRID_STATS.forEach { s ->
                Text(
                    SHORT[s],
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = NatureDown,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Nature.entries.chunked(5).forEachIndexed { r, row ->
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    SHORT[Nature.GRID_STATS[r]],
                    Modifier.width(40.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = NatureUp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                row.forEach { n ->
                    val on = n == current
                    Box(
                        Modifier
                            .weight(1f)
                            .padding(2.dp)
                            .heightIn(min = 36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                when {
                                    on -> MaterialTheme.colorScheme.primary
                                    n.neutral -> Color.Transparent
                                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                            )
                            .clickable { onPick(n) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            n.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                on -> MaterialTheme.colorScheme.onPrimary
                                n.neutral -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
        Text(
            "Filas: el stat que sube un 10 %; columnas: el que baja. En la diagonal, las neutras.",
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---- Cobertura: lo que le quita cada ataque a cada tipo o combinación

@Composable
private fun CoverageCard(
    view: BuildView,
    dex: Dex,
    species: List<Mon>,
    scope: CoverageScope,
    onScope: (CoverageScope) -> Unit,
) {
    val attacks = view.counting
    var all by rememberSaveable { mutableStateOf(false) }
    var byBest by rememberSaveable { mutableStateOf(false) }
    Section("Cobertura", subtitle = "Lo que le quita cada ataque a cada uno; el que más, recuadrado") {
        Spacer(Modifier.height(8.dp))
        Segmented(
            CoverageScope.entries.map { it to it.label },
            scope,
            Modifier.fillMaxWidth(),
        ) { onScope(it) }
        if (attacks.isEmpty()) {
            Note("Elige ataques que hagan daño para ver su cobertura (no cuentan los de daño fijo ni los fulminantes).")
            return@Section
        }
        val gen = view.gen
        // Contra los Pokémon del contexto: cuántos en cada grupo.
        val groups = remember(view, species) {
            val by = species.groupingBy { Hit.of(view.bestTimes(dex, it.types) ?: 100) }.eachCount()
            Hit.entries.map { it to (by[it] ?: 0) }
        }
        Spacer(Modifier.height(12.dp))
        ShareBar(groups)
        FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            groups.filter { it.second > 0 }.forEach { (h, n) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(hitColor(h)),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("${hitLabel(h)} $n", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(
            "De los ${species.size} Pokémon de aquí, con su mejor ataque",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        // La cabecera: un ataque por columna.
        Row(verticalAlignment = Alignment.Top) {
            Spacer(Modifier.width(DefenderWidth))
            attacks.forEach { a ->
                Column(
                    Modifier
                        .weight(1f)
                        .padding(start = 2.dp, end = 6.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    TypeIcon(a.type, 16.dp)
                    // Dos palabras, en dos líneas; una sola, entera o con puntos (sin partirla).
                    val words = ' ' in a.move.name
                    Text(
                        a.move.name,
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (words) 2 else 1,
                        softWrap = words,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                    )
                }
            }
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 4.dp, end = 6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = scope == CoverageScope.TYPES) { byBest = !byBest },
                horizontalAlignment = Alignment.End,
            ) {
                Spacer(Modifier.height(16.dp))
                Text(
                    if (scope == CoverageScope.TYPES && byBest) "Mejor ↑" else "Mejor",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
        if (scope == CoverageScope.TYPES) {
            // En el orden de la tabla o, tocando "Mejor", de lo que peor llevas a lo que mejor.
            val types = remember(view, byBest) {
                val all = dex.typesIn(gen)
                if (!byBest) all
                else all.sortedWith(
                    compareBy<PokeType>({ view.bestTimes(dex, listOf(it)) ?: 100 }, { view.best(dex, listOf(it))?.second ?: 0.0 }),
                )
            }
            types.forEach { t ->
                MatrixRow(view, dex, listOf(t), attacks, label = { DefenderLabel(listOf(t), null) })
            }
            Note("Toca \"Mejor\" para ordenar de lo que peor llevas a lo que mejor.")
        } else {
            // Las combinaciones de los Pokémon de aquí: las que peor llevas, primero.
            val combos = remember(view, species) {
                val counts = TypeCombo.counts(species)
                species.map { TypeCombo.of(it.types) }.distinctBy { it.key }
                    .map { c -> Triple(c, counts[c.key] ?: 0, view.best(dex, c.types)) }
                    .sortedWith(
                        compareBy<Triple<TypeCombo, Int, Pair<BuildAttack, Double?>?>>(
                            { view.bestTimes(dex, it.first.types) ?: 100 },
                            { it.third?.second ?: 0.0 },
                        ).thenByDescending { it.second },
                    )
            }
            val shown = if (all) combos else combos.take(COMBOS_SHOWN)
            shown.forEach { (c, n, _) ->
                MatrixRow(view, dex, c.types, attacks, label = { DefenderLabel(c.types, n) })
            }
            if (combos.size > COMBOS_SHOWN) {
                TitleAction(if (all) "Ver menos" else "Ver las ${combos.size}") { all = !all }
            }
            Note("Las que tienen los Pokémon de aquí (con cuántos), de la que peor llevas a la que mejor.")
        }
    }
}

private val DefenderWidth = 104.dp
private const val COMBOS_SHOWN = 20

@Composable
private fun DefenderLabel(types: List<PokeType>, count: Int?) {
    Row(Modifier.width(DefenderWidth), verticalAlignment = Alignment.CenterVertically) {
        types.forEach { TypeIcon(it, 16.dp, Modifier.padding(end = 2.dp)) }
        Spacer(Modifier.width(2.dp))
        // Dos tipos: uno encima del otro (en una línea no caben).
        Column(Modifier.weight(1f, fill = false)) {
            types.forEach { t ->
                Text(
                    t.name,
                    style = if (types.size > 1) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (count != null) {
            Text(
                " $count",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** Una fila: el defensor y, por ataque, lo que le quita (con el color de lo que le hace). */
@Composable
private fun MatrixRow(
    view: BuildView,
    dex: Dex,
    defender: List<PokeType>,
    attacks: List<BuildAttack>,
    label: @Composable () -> Unit,
) {
    val cells = attacks.map { a ->
        val e = a.effectiveness(dex, view.gen, defender)
        Triple(a, e, a.against(e))
    }
    // La mejor: la que más quita; si ninguna tiene potencia, la de más eficacia.
    val best = cells.filter { it.third != null }.maxWithOrNull(compareBy<Triple<BuildAttack, Int, Double?>>({ it.third }, { it.second }))
        ?: cells.maxByOrNull { it.second }
    // Suyo (0.16.1): "no solo poner el mejor sino resaltar el que es". Recuadrado,
    // en el color de lo que le hace; si dos quitan lo mismo, los dos. Si ninguno
    // le hace nada, ninguno.
    fun isBest(c: Triple<BuildAttack, Int, Double?>): Boolean =
        best != null && best.second > 0 && (best.third ?: 1.0) > 0.0 &&
            c.second == best.second && c.third == best.third
    Row(Modifier.padding(vertical = if (defender.size > 1) 2.dp else 1.dp), verticalAlignment = Alignment.CenterVertically) {
        label()
        cells.forEach { cell ->
            val (_, e, p) = cell
            val hit = Hit.of(e)
            val top = isBest(cell)
            val shape = RoundedCornerShape(5.dp)
            Box(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 1.dp)
                    .height(26.dp)
                    .clip(shape)
                    .background(
                        when {
                            top -> hitColor(hit).copy(alpha = if (hit == Hit.NEUTRAL) 0.12f else 0.28f)
                            hit == Hit.NEUTRAL -> Color.Transparent
                            else -> hitColor(hit).copy(alpha = 0.16f)
                        },
                    )
                    .then(
                        if (top) {
                            Modifier.border(
                                2.dp,
                                if (hit == Hit.NEUTRAL) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f) else hitColor(hit),
                                shape,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    cellText(cell.first, e, p),
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    fontWeight = if (top) FontWeight.Bold else FontWeight.Normal,
                    color = when (hit) {
                        Hit.NEUTRAL -> MaterialTheme.colorScheme.onSurface
                        else -> hitColor(hit)
                    },
                    maxLines = 1,
                )
            }
        }
        // La mejor, en su columna (suyo, 0.13.1: "el valor más alto que recibe de los ataques cada tipo").
        val hit = Hit.of(best?.second ?: 100)
        Box(
            Modifier
                .weight(1f)
                .padding(start = 4.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(hitColor(hit).copy(alpha = if (hit == Hit.NEUTRAL) 0.12f else 0.28f))
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Text(
                best?.let { cellText(it.first, it.second, it.third) } ?: "—",
                style = MaterialTheme.typography.bodySmall.tabular(),
                fontWeight = FontWeight.Bold,
                color = if (hit == Hit.NEUTRAL) MaterialTheme.colorScheme.onSurface else hitColor(hit),
                maxLines = 1,
            )
        }
    }
}

/** Lo que va en una casilla: la potencia final ("≈" si es una media) o, si no tiene, el multiplicador. */
private fun cellText(a: BuildAttack, times: Int, power: Double?): String = when {
    power == null -> timesLabel(times)
    a.main?.approx == true && times > 0 -> "≈" + powerText(power)
    else -> powerText(power)
}

// ---- Quién le para

@Composable
private fun WallsCard(view: BuildView, dex: Dex, species: List<Mon>, onOpenMon: (Int) -> Unit) {
    if (view.counting.isEmpty()) return
    val walls = remember(view, species) { view.walls(dex, species) }
    var all by rememberSaveable { mutableStateOf(false) }
    Section(
        "Le paran",
        subtitle = if (walls.isEmpty()) "Ninguno: a todos les llega al menos normal" else "${walls.size} que no reciben ni normal de ningún ataque",
    ) {
        if (walls.isEmpty()) return@Section
        Spacer(Modifier.height(6.dp))
        val shown = if (all) walls else walls.take(WALLS_SHOWN)
        shown.forEach { (m, x) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onOpenMon(m.id) }
                    .padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PokeImage(Sprites.icon(m.id, m.gen), Modifier.size(32.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    m.displayName,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                TypeBadges(m.types, compact = true, link = false)
                Spacer(Modifier.width(8.dp))
                Text(
                    timesLabel(x),
                    Modifier.width(32.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = hitColor(Hit.of(x)),
                    textAlign = TextAlign.End,
                )
            }
        }
        if (walls.size > WALLS_SHOWN) TitleAction(if (all) "Ver menos" else "Ver los ${walls.size}") { all = !all }
    }
}

private const val WALLS_SHOWN = 10
