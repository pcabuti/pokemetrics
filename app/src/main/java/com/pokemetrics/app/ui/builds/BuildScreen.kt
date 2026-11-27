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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.AttackKind
import com.pokemetrics.app.model.Build
import com.pokemetrics.app.model.BuildAttack
import com.pokemetrics.app.model.BuildCalc
import com.pokemetrics.app.model.BuildView
import com.pokemetrics.app.model.BuildScope
import com.pokemetrics.app.model.Foe
import com.pokemetrics.app.model.Target
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.EvTraining
import com.pokemetrics.app.model.ColumnStats
import com.pokemetrics.app.model.SpeedTiers
import com.pokemetrics.app.model.coverageStats
import com.pokemetrics.app.model.Hit
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.MonRoute
import com.pokemetrics.app.model.Nature
import com.pokemetrics.app.model.PokeType
import com.pokemetrics.app.model.PowerLine
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.TypeCombo
import com.pokemetrics.app.model.Query
import com.pokemetrics.app.model.activeFilters
import com.pokemetrics.app.data.GameJson
import com.pokemetrics.app.model.Weather
import com.pokemetrics.app.model.Mark
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.game.EvTrainingCard
import com.pokemetrics.app.ui.game.IvCells
import com.pokemetrics.app.ui.game.IvChip
import com.pokemetrics.app.ui.components.CategoryIcon
import com.pokemetrics.app.ui.components.FieldLabel
import com.pokemetrics.app.ui.components.Pill
import com.pokemetrics.app.ui.components.RemovableChip
import com.pokemetrics.app.ui.components.PokeImage
import com.pokemetrics.app.ui.components.Section
import com.pokemetrics.app.ui.components.Segmented
import com.pokemetrics.app.ui.components.TitleAction
import com.pokemetrics.app.ui.components.TypeGrid
import com.pokemetrics.app.ui.components.TypeBadges
import com.pokemetrics.app.ui.components.TypeIcon
import com.pokemetrics.app.ui.components.hitColor
import com.pokemetrics.app.ui.components.hitLabel
import com.pokemetrics.app.ui.components.statShortNames
import com.pokemetrics.app.ui.theme.tabular
import com.pokemetrics.app.ui.types.ShareBar
import java.util.Locale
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
    /** A una copia de la lista con esos tipos (exact: justo esos y ni uno más) y lo del juego de [game]. */
    onShowTypes: (keys: List<String>, exact: Boolean, game: Query?) -> Unit = { _, _, _ -> },
    /** Al plan de cría recién hecho para conseguirlo. */
    onOpenPlan: (Long) -> Unit = {},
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
    val foeStats by vm.buildFoeStats.collectAsStateWithLifecycle()
    val gameFilter by vm.buildGame.collectAsStateWithLifecycle()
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
                                DropdownMenuItem(text = { Text("Plan para conseguirlo") }, onClick = {
                                    menu = false
                                    vm.newPlanFromBuild(id)?.let(onOpenPlan)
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
                    // Uno tuyo sin habilidad puesta: no la sabemos (el plan de cría no cuenta con ella).
                    abilityUnknown = build.mine && build.ability == null &&
                        mon.abilities.filter { !it.hidden }.map { it.id }.distinct().size > 1,
                )
            }
            if (build.mine && view.gen >= 3) {
                item { BreedingCard(build, mon, update) }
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
                    onCase = { slot, key -> update { it.withCase(slot, key) } },
                    update = update,
                )
            }
            item { StatsCard(view, update) }
            item { SpeedCard(view, mons, onOpenMon) }
            item {
                CoverageCard(
                    view = view,
                    dex = d,
                    species = species,
                    scope = scope,
                    onScope = vm::setBuildScope,
                    onShowTypes = onShowTypes,
                    update = update,
                    game = ctx.game?.let { d.games[it] },
                    gameFilter = gameFilter,
                    onGameFilter = vm::setBuildGame,
                    mons = mons,
                    foeStats = foeStats,
                    onFoeStats = vm::setBuildFoeStats,
                    onOpenMon = onOpenMon,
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

// ---- Para criar (0.17.0): lo que el plan de cría necesita saber de uno tuyo

/**
 * De uno tuyo, para los planes de cría: su sexo, si sus IV (los de Stats) son
 * los de verdad y si es de otro entrenador. Su naturaleza, habilidad y
 * movimientos, los de arriba y abajo.
 */
@Composable
private fun BreedingCard(build: Build, mon: Mon, update: ((Build) -> Build) -> Unit) {
    Section("Para criar", subtitle = "Lo que usan los planes de cría (en Partida → Criar)") {
        if (mon.genderRate in 1..7) {
            FieldLabel("Sexo")
            Segmented(
                listOf<Pair<Char?, String>>(null to "Sin decir", 'M' to "Macho", 'F' to "Hembra"),
                build.gender,
                Modifier.fillMaxWidth(),
            ) { g -> update { it.copy(gender = g) } }
        } else {
            Text(
                when (mon.genderRate) {
                    -1 -> "Sin sexo."
                    0 -> "Siempre macho."
                    else -> "Siempre hembra."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Sus IV son los de verdad", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Los de Stats, comprobados. Si no, el plan cuenta con que pueden ser cualquiera.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Al decir que son los de verdad, los que ya se sabían del todo (de cuando nació) pasan a sus IV (0.21.3).
            Switch(checked = build.ivsKnown, onCheckedChange = { on -> update { it.copy(ivsKnown = on, ivs = if (on) knownIvs(it) else it.ivs) } })
        }
        // De una cría (0.18.2; 0.21.3, en casillas): lo que se vio al nacer, de los seis.
        val known = build.ivKnowledge
        if (!build.ivsKnown && known != null) {
            Text(
                "De cuando nació",
                Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            IvCells(known, build.nature?.takeIf { mon.gen >= 3 }, Modifier.padding(top = 4.dp))
            Text(
                "El plan cuenta con esto hasta que pongas los de verdad.",
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("De otro entrenador", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "De un intercambio o traído de otro juego: con él salen más huevos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = build.otherOt, onCheckedChange = { on -> update { it.copy(otherOt = on) } })
        }
    }
}

/** Sus IV al decir que son los de verdad: los que se sabían del todo (de cuando nació), los demás como estaban. */
private fun knownIvs(b: Build): List<Int> =
    b.ivs.mapIndexed { s, v -> b.ivLow?.getOrNull(s)?.takeIf { lo -> lo == b.ivHigh?.getOrNull(s) } ?: v }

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
    abilityUnknown: Boolean = false,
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
            FieldLabel(
                "Habilidad",
                hint = if (abilityUnknown) "¿Cuál tiene? Sin ella, los planes de cría no cuentan con su habilidad (Cuerpo Llama, Sincronía...); los ataques, con ${view.ability?.name}." else null,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                mon.abilities.forEach { a ->
                    Pill(if (a.hidden) "${a.name} (oculta)" else a.name, !abilityUnknown && view.ability?.id == a.id) { onAbility(a.id) }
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
    onCase: (slot: Int, key: String?) -> Unit,
    update: ((Build) -> Build) -> Unit,
) {
    Section("Ataques", subtitle = "La potencia final según lo que le haga al rival su tipo") {
        // Lo del combate (0.18.3): el clima, Gravedad, las pantallas, sus subidas...
        view.setup?.let { BattleBar(it, update, Modifier.padding(bottom = 4.dp)) }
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
                a != null -> AttackRow(
                    a, routeText(a, routes, versionName), routes != null && routes[a.move.id].isNullOrEmpty(),
                    onCase = { key ->
                        // Los casos de Meteorobola son el clima: cambian el de todo el build.
                        if (a.weatherCases) {
                            val w = when (key) {
                                null -> null
                                "none" -> Weather.NONE
                                else -> Weather.ofBall(key)?.key ?: Weather.NONE
                            }
                            update { it.copy(weather = w) }
                        } else {
                            onCase(slot, key)
                        }
                    },
                ) { onPick(slot) }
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
                "habilidad × lo de «En combate». Sirve para comparar; el juego, además, redondea en cada paso.",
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
private fun AttackRow(a: BuildAttack, route: String?, notLearned: Boolean, onCase: (String?) -> Unit, onClick: () -> Unit) {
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
        // Las otras líneas: con la condición, a tope, con cada clima... (si no se elige el caso).
        if (a.options.isEmpty()) {
            a.extra.forEach { line ->
                LineRow(line.label.orEmpty(), line.type) { PowerCells(a, line, bold = false) }
            }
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
        when {
            a.options.isNotEmpty() -> OptionsView(a, onCase)
            a.spread.isNotEmpty() -> SpreadView(a)
        }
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

/**
 * Los casos de un ataque de potencia variable, para elegir el que cuenta (suyo,
 * 0.17.2): el peso del rival, atacar segundo, el clima, el turno... Cada uno
 * con su potencia (y qué parte de los de aquí cae ahí, si se sabe); el elegido,
 * marcado. Tocar el elegido otra vez vuelve al de primeras.
 */
@Composable
private fun OptionsView(a: BuildAttack, onCase: (String?) -> Unit) {
    Column(Modifier.padding(start = 26.dp, top = 6.dp)) {
        Text(
            a.spreadTitle ?: "Elige el caso",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            a.options.forEach { o ->
                val on = o.key == a.chosen
                val fg = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                val soft = if (on) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                Row(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest)
                        .clickable { onCase(if (on) null else o.key) }
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    o.type?.let {
                        TypeIcon(it, 14.dp)
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        (if (o.approx) "≈" else "") + powerText(o.power),
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        fontWeight = FontWeight.Bold,
                        color = fg,
                    )
                    if (o.label.isNotEmpty()) {
                        Text(" · ${o.label}", style = MaterialTheme.typography.labelSmall, color = soft)
                    }
                    o.share?.let { x ->
                        Text(
                            " · " + if (x > 0 && x < 0.005) "<1 %" else "${(x * 100).roundToInt()} %",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = if (on) fg else MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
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
        val fromBirth = b.ivKnowledge?.takeIf { b.mine && !b.ivsKnown }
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
                        // De una cría sin sus IV de verdad (0.21.3): lo que se sabe, no un 31 que no es.
                        if (fromBirth != null) {
                            IvChip(fromBirth[i], Modifier.width(44.dp))
                        } else {
                            NumberField(b.ivs[i], 0..Build.MAX_IV, Modifier.width(44.dp)) { v ->
                                update { it.copy(ivs = it.ivs.toMutableList().also { l -> l[i] = v }) }
                            }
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
                if (fromBirth == null && b.ivs.any { it != Build.MAX_IV }) TitleAction("IV a 31") { update { it.copy(ivs = List(6) { Build.MAX_IV }) } }
                if (b.evTotal > 0) TitleAction("Quitar EV") { update { it.copy(evs = List(6) { 0 }) } }
            }
            if (fromBirth != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Sus IV, los de cuando nació: los stats de la derecha, con 31 donde aún no se sabe.",
                        Modifier.weight(1f).padding(top = 6.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TitleAction("Poner los de verdad") { update { it.copy(ivsKnown = true, ivs = knownIvs(it)) } }
                }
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
internal fun NatureGrid(current: Nature?, onPick: (Nature) -> Unit) = NatureGrid({ it == current }, onPick)

/** La rejilla de naturalezas con varias marcadas (las que te valen, en un plan de cría). */
@Composable
internal fun NatureGrid(isOn: (Nature) -> Boolean, onPick: (Nature) -> Unit, note: Boolean = true) {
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
                    val on = isOn(n)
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
        if (note) {
            Text(
                "Filas: el stat que sube un 10 %; columnas: el que baja. En la diagonal, las neutras.",
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---- Cobertura: lo que le quita cada ataque a cada tipo o combinación

@Composable
private fun CoverageCard(
    view: BuildView,
    dex: Dex,
    species: List<Mon>,
    scope: BuildScope,
    onScope: (BuildScope) -> Unit,
    onShowTypes: (List<String>, Boolean, Query?) -> Unit,
    update: ((Build) -> Build) -> Unit,
    /** El juego del contexto (sin juego, no hay "En el juego"). */
    game: GameJson? = null,
    gameFilter: Query = Query(),
    onGameFilter: (Query) -> Unit = {},
    /** Todos los de aquí, también las formas (para elegir rivales). */
    mons: List<Mon> = species,
    foeStats: Boolean = true,
    onFoeStats: (Boolean) -> Unit = {},
    onOpenMon: (Int) -> Unit = {},
) {
    val attacks = view.counting
    var all by rememberSaveable { mutableStateOf(false) }
    // El orden de las filas (suyo, 0.16.2: "un selector que me ordena las filas de los
    // tipos, de mejor a menor daño"), uno por modo: los tipos, de primeras en el orden
    // de la tabla; las combinaciones, de la que peor llevas a la que mejor (como antes).
    var typeOrder by rememberSaveable { mutableStateOf(RowOrder.TABLE) }
    var comboOrder by rememberSaveable { mutableStateOf(RowOrder.LEAST) }
    var foeOrder by rememberSaveable { mutableStateOf(RowOrder.TABLE) }
    // Filtrar las combinaciones por tipo (suyo, 0.17.2: "pon arriba dos bolas de tipos,
    // donde yo pueda clicar y poner tipos para filtrar por ellos"): con uno, las que lo
    // tienen; con dos, esa combinación.
    var pick1 by rememberSaveable { mutableStateOf<String?>(null) }
    var pick2 by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf(-1) }
    val order = when (scope) {
        BuildScope.TYPES -> typeOrder
        BuildScope.COMBOS -> comboOrder
        BuildScope.FOES -> foeOrder
    }
    fun setOrder(o: RowOrder) {
        when (scope) {
            BuildScope.TYPES -> typeOrder = o
            BuildScope.COMBOS -> comboOrder = o
            BuildScope.FOES -> foeOrder = o
        }
    }
    Section("Cobertura", subtitle = "Lo que le quita cada ataque a cada uno; el que más, recuadrado") {
        Spacer(Modifier.height(8.dp))
        Segmented(
            BuildScope.entries.map { it to it.label },
            scope,
            Modifier.fillMaxWidth(),
        ) { onScope(it) }
        if (attacks.isEmpty()) {
            Note("Elige ataques que hagan daño para ver su cobertura (no cuentan los de daño fijo ni los fulminantes).")
            return@Section
        }
        // Lo mismo que arriba, en Ataques: se cambia aquí sin subir (suyo, 0.18.3: "para ver las coberturas").
        view.setup?.let { BattleBar(it, update, Modifier.padding(top = 10.dp)) }
        val gen = view.gen
        // Contra tus rivales (suyo, 0.19.1: "seleccionar un pokémon defensor").
        if (scope == BuildScope.FOES) {
            FoesCoverage(view, dex, species, mons, attacks, foeStats, onFoeStats, order, { setOrder(it) }, update, onOpenMon)
            return@Section
        }
        // Con combinaciones, "En el juego" (suyo, 0.18.4): qué Pokémon de aquí cuentan.
        val byGame = scope == BuildScope.COMBOS && game != null
        if (byGame && game != null) {
            CoverageGameFilter(
                gameName = game.n,
                region = game.region,
                summary = remember(gameFilter, gen) { gameFilter.activeFilters(dex, gen, true).map { it.label } },
                q = gameFilter,
                onChange = onGameFilter,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        val gameOn = byGame && gameFilter.gameActive
        val pool = remember(species, gameOn, gameFilter) { if (gameOn) species.filter { gameFilter.matches(it) } else species }
        // Contra los Pokémon del contexto: cuántos en cada grupo.
        val groups = remember(view, pool) {
            val by = pool.groupingBy { Hit.of(view.bestTimes(dex, it.types) ?: 100) }.eachCount()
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
            if (gameOn) "De los ${pool.size} Pokémon de aquí que cuentan (${game?.n}), con su mejor ataque"
            else "De los ${pool.size} Pokémon de aquí, con su mejor ataque",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FieldLabel("Ordenar las filas")
        Segmented(
            RowOrder.entries.map { it to if (it == RowOrder.TABLE) (if (scope == BuildScope.TYPES) "Tipos" else "Pokémon") else it.label },
            order,
            Modifier.fillMaxWidth(),
        ) { setOrder(it) }
        val validTypes = remember(gen) { dex.typesIn(gen).map { it.key }.toSet() }
        val wanted = listOfNotNull(pick1, pick2).distinct().filter { it in validTypes }.map { dex.type(it) }
        if (scope == BuildScope.COMBOS) {
            TypeBalls(
                types = dex.typesIn(gen),
                picks = listOf(pick1, pick2).map { k -> k?.takeIf { it in validTypes }?.let { dex.type(it) } },
                editing = editing,
                onEdit = { editing = it },
                onPick = { slot, key -> if (slot == 0) pick1 = key else pick2 = key },
                onClear = {
                    pick1 = null
                    pick2 = null
                    editing = -1
                },
            )
        }
        Spacer(Modifier.height(10.dp))
        CoverageHeader(attacks, order) { setOrder(it) }
        if (scope == BuildScope.TYPES) {
            val types = remember(view, order) { sortRows(view, dex, dex.typesIn(gen), order) { Target(listOf(it)) } }
            types.forEach { t ->
                MatrixRow(view, dex, Target(listOf(t)), attacks, label = { DefenderLabel(listOf(t), null) { onShowTypes(listOf(t.key), false, null) } })
            }
            Note(orderNote(order, "En el orden de la tabla de tipos.") + " Toca un tipo para ver en la lista los Pokémon que lo tienen.")
            CoverageStatsBlock(
                view = view,
                dex = dex,
                rows = remember(gen) { dex.typesIn(gen).map { Target(listOf(it)) to 1 } },
                rowsText = "Cada uno de los ${dex.typesIn(gen).size} tipos cuenta igual.",
                unit = "Por tipo",
                species = species,
            )
        } else {
            // Las combinaciones de los Pokémon de aquí, en el orden elegido (con "Pokémon", las que más tienen).
            val combos = remember(view, pool, order) {
                val counts = TypeCombo.counts(pool)
                val list = pool.map { TypeCombo.of(it.types) }.distinctBy { it.key }
                    .map { c -> Triple(c, counts[c.key] ?: 0, view.best(dex, c.types)) }
                    .sortedByDescending { it.second }
                if (order == RowOrder.TABLE) list else sortRows(view, dex, list, order) { Target(it.first.types) }
            }
            // Con las bolas: solo las que tienen esos tipos (con dos que ningún Pokémon de aquí junta, esa igual).
            val filtered = remember(combos, wanted) {
                if (wanted.isEmpty()) combos
                else {
                    val hit = combos.filter { (c, _, _) -> wanted.all { w -> c.types.any { it.key == w.key } } }
                    if (hit.isEmpty() && wanted.size == 2) {
                        val c = TypeCombo.of(wanted)
                        listOf(Triple(c, 0, view.best(dex, c.types)))
                    } else hit
                }
            }
            val filteredSpecies = remember(pool, wanted) {
                if (wanted.isEmpty()) pool else pool.filter { m -> wanted.all { w -> m.types.any { it.key == w.key } } }
            }
            val shown = if (all || wanted.isNotEmpty()) filtered else filtered.take(COMBOS_SHOWN)
            shown.forEach { (c, n, _) ->
                MatrixRow(view, dex, Target(c.types), attacks, label = {
                    DefenderLabel(c.types, n) { onShowTypes(c.types.map { it.key }, true, gameFilter.takeIf { gameOn }) }
                })
            }
            if (wanted.isEmpty() && combos.size > COMBOS_SHOWN) {
                TitleAction(if (all) "Ver menos" else "Ver las ${combos.size}") { all = !all }
            }
            Note(
                when {
                    wanted.isEmpty() -> "Las que tienen los Pokémon de aquí (con cuántos). "
                    filtered.singleOrNull()?.second == 0 -> "Ningún Pokémon de aquí es así, pero esta es su cobertura. "
                    else -> "Las de los Pokémon de aquí con ${wanted.joinToString(" y ") { it.name }} (con cuántos). "
                } + orderNote(order, "Las que más Pokémon tienen, primero.") +
                    " Toca una para ver en la lista los Pokémon que son justo así.",
            )
            CoverageStatsBlock(
                view = view,
                dex = dex,
                rows = remember(filtered) { filtered.map { Target(it.first.types) to 1 } },
                rowsText = if (wanted.isEmpty()) "Cada una de las ${combos.size} combinaciones cuenta igual (también las que no se ven arriba)."
                else "Cada una de las ${filtered.size} combinaciones de arriba cuenta igual.",
                unit = "Por combinación",
                species = filteredSpecies,
            )
        }
    }
}

/** La cabecera de la tabla: un ataque por columna y "Mejor" (tocarlo ordena). */
@Composable
private fun CoverageHeader(attacks: List<BuildAttack>, order: RowOrder, labelWidth: Dp = DefenderWidth, onOrder: (RowOrder) -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        Spacer(Modifier.width(labelWidth))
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
        // Tocar "Mejor" también ordena: de más daño a menos y al revés.
        Column(
            Modifier
                .weight(1f)
                .padding(start = 4.dp, end = 6.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable { onOrder(if (order == RowOrder.MOST) RowOrder.LEAST else RowOrder.MOST) },
            horizontalAlignment = Alignment.End,
        ) {
            Spacer(Modifier.height(16.dp))
            Text(
                when (order) {
                    RowOrder.MOST -> "Mejor ↓"
                    RowOrder.LEAST -> "Mejor ↑"
                    RowOrder.TABLE -> "Mejor"
                },
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

/**
 * La cobertura contra tus rivales (suyo, 0.19.1: "seleccionar un pokémon
 * defensor, y entonces al daño final, aparte del factor de ataque vs ataque
 * especial del atacante, también habría un factor de def vs special def del
 * defensor"): los que eliges (se guardan con el build), cada uno una fila, y
 * lo que le quita cada ataque contando sus tipos y, si se pide, su Defensa y
 * su Def. Esp. al nivel del build.
 */
@Composable
private fun FoesCoverage(
    view: BuildView,
    dex: Dex,
    species: List<Mon>,
    mons: List<Mon>,
    attacks: List<BuildAttack>,
    foeStats: Boolean,
    onFoeStats: (Boolean) -> Unit,
    order: RowOrder,
    onOrder: (RowOrder) -> Unit,
    update: ((Build) -> Build) -> Unit,
    onOpenMon: (Int) -> Unit,
) {
    val gen = view.gen
    val level = view.build.level
    val sandstorm = view.weather == Weather.SAND && gen >= 4
    val foes = remember(view.build.foes, mons, level, gen) {
        view.build.foes.mapNotNull { id -> mons.firstOrNull { it.id == id } }.map { Foe.of(it, level, gen) }
    }
    val spName = if (gen == 1) "Especial" else "Def. Esp."
    // Contar sus defensas: como el interruptor de su Ataque y su At. Esp., en Ataques.
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable { onFoeStats(!foeStats) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Contar su Defensa y su $spName", style = MaterialTheme.typography.bodyLarge)
            Text(
                "Lo físico va contra su Defensa y lo especial contra su $spName: contra la más baja, ×1; contra la otra, × la baja / esa. " +
                    "A nivel $level, con " + (if (gen <= 2) "DV 15" else "IV 31, sin EVs ni naturaleza") + ".",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = foeStats, onCheckedChange = null)
    }
    FieldLabel("Tus rivales", hint = "Se guardan con este build. Toca uno para quitarlo.")
    if (foes.isNotEmpty()) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            foes.forEach { f ->
                RemovableChip(f.mon.displayName) { update { b -> b.copy(foes = b.foes - f.mon.id) } }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    MonSearch(mons, placeholder = "Añadir un rival: nombre o número", max = 6) { m ->
        update { b -> if (m.id in b.foes) b else b.copy(foes = b.foes + m.id) }
    }
    if (foes.isEmpty()) {
        // De Claude: para empezar, los que le paran (los que no reciben ni normal).
        val walls = remember(view, species) { view.walls(dex, species).take(FOE_QUICK).map { it.first.id } }
        if (walls.isNotEmpty()) {
            TitleAction("Añadir los ${walls.size} que más le paran") { update { b -> b.copy(foes = (b.foes + walls).distinct()) } }
        }
        Note("Añade los Pokémon contra los que quieras verlo: los del jefe del metro, los que más te cuestan…")
        return
    }
    FieldLabel("Ordenar las filas")
    Segmented(
        RowOrder.entries.map { it to if (it == RowOrder.TABLE) "Añadidos" else it.label },
        order,
        Modifier.fillMaxWidth(),
    ) { onOrder(it) }
    Spacer(Modifier.height(10.dp))
    CoverageHeader(attacks, order, FoeWidth, onOrder)
    val rows = remember(view, foes, order, foeStats) { sortRows(view, dex, foes, order) { Target.of(it, foeStats) } }
    rows.forEach { f ->
        MatrixRow(view, dex, Target.of(f, foeStats), attacks, label = { FoeLabel(f, foeStats, sandstorm, spName) { onOpenMon(f.mon.id) } })
    }
    // Lo que hacen sus defensas a cada lado (solo lo que no es ×1).
    if (foeStats) {
        val sides = rows.mapNotNull { f ->
            val (phys, spec) = f.sides(sandstorm)
            when {
                phys < 1.0 -> "${f.mon.displayName}: lo físico ×${factorText(phys)}"
                spec < 1.0 -> "${f.mon.displayName}: lo especial ×${factorText(spec)}" + if (sandstorm && f.rock) " (arena)" else ""
                else -> null
            }
        }
        if (sides.isNotEmpty()) Note(sides.joinToString(" · ") + ".")
    }
    Note(orderNote(order, "Como los añadiste.") + " Toca uno para ver su ficha.")
    CoverageStatsBlock(
        view = view,
        dex = dex,
        rows = remember(rows, foeStats) { rows.map { Target.of(it, foeStats) to 1 } },
        rowsText = "Cada uno de tus ${rows.size} rivales cuenta igual.",
        unit = "Por rival",
        species = null,
    )
}

/** Un factor con dos decimales y coma: 0,9. */
private fun factorText(x: Double): String = String.format(Locale("es", "ES"), "%.2f", x).trimEnd('0').trimEnd(',')

/** Un rival en su fila: icono y nombre y, debajo, sus defensas (o sus tipos, si no se cuentan). */
@Composable
private fun FoeLabel(f: Foe, stats: Boolean, sandstorm: Boolean, spName: String, onClick: () -> Unit) {
    Row(
        Modifier
            .width(FoeWidth)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PokeImage(Sprites.icon(f.mon.id, f.mon.gen), Modifier.size(24.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Text(
                f.mon.displayName,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (stats) {
                val spd = f.spDefenseIn(sandstorm)
                Text(
                    "Df ${f.defense} · ${if (spName == "Especial") "Esp" else "DfE"} $spd",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp).tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            } else {
                Row { f.mon.types.forEach { TypeIcon(it, 12.dp, Modifier.padding(end = 2.dp)) } }
            }
        }
    }
}

/**
 * Las dos bolas de tipo de la cobertura por combinaciones (suyo, 0.17.2): tocar
 * una abre debajo los tipos para elegir el suyo (otra vez el mismo, la vacía);
 * con una, salen las combinaciones que lo tienen; con las dos, esa.
 */
@Composable
private fun TypeBalls(
    types: List<PokeType>,
    picks: List<PokeType?>,
    editing: Int,
    onEdit: (Int) -> Unit,
    onPick: (slot: Int, key: String?) -> Unit,
    onClear: () -> Unit,
) {
    FieldLabel(
        "Filtrar por tipo",
        hint = if (picks.all { it == null }) "Toca una bola y elige un tipo: salen las combinaciones que lo tienen; con dos, esa." else null,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        picks.forEachIndexed { slot, t ->
            if (slot > 0) {
                Text(
                    "/",
                    Modifier.padding(horizontal = 6.dp),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val open = editing == slot
            Column(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onEdit(if (open) -1 else slot) }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .border(if (open) 2.dp else 1.5.dp, if (open) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                        .padding(3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (t != null) {
                        TypeIcon(t, 38.dp)
                    } else {
                        Text("+", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    t?.name ?: "Tipo ${slot + 1}",
                    Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (t != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (t != null) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        if (picks.any { it != null }) TitleAction("Quitar", onClear)
    }
    if (editing in picks.indices) {
        val other = picks.getOrNull(1 - editing)?.key
        val current = picks[editing]?.key
        TypeGrid(
            types.filter { it.key != other },
            mark = { if (it.key == current) Mark.ON else Mark.OFF },
            modifier = Modifier.padding(top = 8.dp),
        ) { t ->
            onPick(editing, if (t.key == current) null else t.key)
            onEdit(-1)
        }
    }
}

// ---- La estadística de la cobertura (suyo, 0.16.2: "debajo de la tabla... información
// estadística. La media, el total, la desviación, etc.")

/** Una fila de la estadística: su nombre, de dónde sale, cómo se escribe y qué es mejor (más, menos o nada). */
private class StatLine(
    val label: String,
    val value: (ColumnStats) -> Double?,
    val format: (Double) -> String,
    val better: Int,
    /** Puede pasar de 10.000 (el total por Pokémon): entonces la fila va en miles, para que quepa. */
    val big: Boolean = false,
)

private class StatGroup(val title: String, val lines: List<StatLine>)

private val STAT_GROUPS = listOf(
    StatGroup(
        "Cuánto quita",
        listOf(
            StatLine("Media", { it.mean }, ::roundText, 1),
            StatLine("Total", { it.total }, ::roundText, 1, big = true),
        ),
    ),
    StatGroup(
        "Reparto, de menos a más",
        listOf(
            StatLine("Mínimo", { it.min }, ::roundText, 1),
            StatLine("Cuartil 1", { it.q1 }, ::roundText, 1),
            StatLine("Mediana", { it.median }, ::roundText, 1),
            StatLine("Cuartil 3", { it.q3 }, ::roundText, 1),
            StatLine("Máximo", { it.max }, ::roundText, 1),
        ),
    ),
    StatGroup(
        "Dispersión",
        listOf(
            StatLine("Desv. típica", { it.sd }, ::roundText, -1),
            StatLine("Coef. var.", { it.cv }, { x -> "${(x * 100).roundToInt()} %" }, -1),
        ),
    ),
    StatGroup(
        "Cuántos reciben",
        listOf(
            StatLine("×2 o más", { it.hits[Hit.SUPER]?.toDouble() }, ::roundText, 1),
            StatLine("×1", { it.hits[Hit.NEUTRAL]?.toDouble() }, ::roundText, 0),
            StatLine("×½ o menos", { it.hits[Hit.RESISTED]?.toDouble() }, ::roundText, -1),
            StatLine("×0", { it.hits[Hit.IMMUNE]?.toDouble() }, ::roundText, -1),
        ),
    ),
)

private fun roundText(x: Double): String = x.roundToInt().toString()

/** En miles, con un decimal: 80.966 → "81,0". */
private fun thousandsText(x: Double): String = String.format(Locale("es", "ES"), "%.1f", x / 1000)

/**
 * Debajo de la tabla, su estadística: por columna (cada ataque y el mejor),
 * en filas alineadas con las de arriba. Cada fila de la tabla cuenta igual
 * o, de Claude, cada Pokémon de aquí (con sus dos tipos) una vez.
 */
@Composable
private fun CoverageStatsBlock(
    view: BuildView,
    dex: Dex,
    rows: List<Pair<Target, Int>>,
    rowsText: String,
    unit: String,
    /** Los Pokémon de aquí para "Por Pokémon" (null: no se ofrece, como con tus rivales). */
    species: List<Mon>?,
) {
    var perMonSaved by rememberSaveable { mutableStateOf(false) }
    val perMon = perMonSaved && species != null
    val byMon = remember(species) {
        species.orEmpty().groupBy { TypeCombo.of(it.types).key }.values.map { g -> Target(TypeCombo.of(g.first().types).types) to g.size }
    }
    val stats = remember(view, rows, byMon, perMon) { view.coverageStats(dex, if (perMon) byMon else rows) }
    HorizontalDivider(Modifier.padding(top = 14.dp, bottom = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Text("Estadística", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    if (species != null) {
        Segmented(listOf(false to unit, true to "Por Pokémon"), perMon, Modifier.fillMaxWidth()) { perMonSaved = it }
    }
    Note(if (perMon) "Cada uno de los ${species?.size ?: 0} Pokémon de aquí cuenta una vez, con sus tipos." else rowsText)
    STAT_GROUPS.forEach { group ->
        Text(
            group.title,
            Modifier.padding(top = 10.dp, bottom = 2.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        group.lines.forEach { line -> StatRow(line, stats) }
    }
    val approx = view.counting.any { it.main?.approx == true }
    Note(
        "Desv. típica: cuánto se aparta de la media lo que quita a cada uno (de todos: no es una muestra). " +
            "Coef. var.: la desviación entre la media; cuanto más bajo, más parejo pega. " +
            "Cuartiles: a una cuarta parte les quita menos que el cuartil 1 y a tres cuartas partes, menos que el 3. " +
            "En negrita, el mejor ataque de cada fila (en la dispersión, el más parejo)." +
            if (approx) " Los ≈ cuentan con su media." else "",
    )
}

/** Una fila de la estadística, con las casillas donde las de la tabla (la del mejor, sombreada). */
@Composable
private fun StatRow(line: StatLine, stats: List<ColumnStats>) {
    val values = stats.map(line.value)
    // Los totales grandes (por Pokémon, de cinco o seis cifras) no caben: la fila entera, en miles.
    val thousands = line.big && values.any { (it ?: 0.0) >= 10_000.0 }
    val format: (Double) -> String = if (thousands) ::thousandsText else line.format
    // El mejor ataque (no cuenta la columna del mejor): si hay al menos dos y no son todos iguales.
    val attacks = values.dropLast(1).filterNotNull()
    val top = when {
        line.better == 0 || attacks.size < 2 || attacks.distinct().size < 2 -> null
        line.better > 0 -> attacks.max()
        else -> attacks.min()
    }
    Row(Modifier.padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (thousands) "${line.label} (miles)" else line.label,
            Modifier.width(DefenderWidth),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        values.forEachIndexed { i, v ->
            val last = i == values.lastIndex
            Box(
                Modifier
                    .weight(1f)
                    .padding(start = if (last) 4.dp else 1.dp, end = if (last) 0.dp else 1.dp)
                    .height(22.dp)
                    .then(
                        if (last) {
                            Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    v?.let(format) ?: "—",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    fontWeight = if (last || (top != null && v == top)) FontWeight.Bold else FontWeight.Normal,
                    color = if (v == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

// ---- La velocidad frente a los de aquí (de Claude, 0.16.2, del banco: "a quién adelanta")

@Composable
private fun SpeedCard(view: BuildView, mons: List<Mon>, onOpenMon: (Int) -> Unit) {
    val gen = view.gen
    val level = view.build.level
    // En combate (0.18.3): con su objeto y su habilidad con el clima (Nado Rápido...).
    val mine = view.speed
    val field = remember(view.mon, mons) { SpeedTiers.field(view.mon, mons) }
    if (field.isEmpty()) return
    val faster = MaterialTheme.colorScheme.error
    val slower = hitColor(Hit.SUPER)
    val how = if (view.speedNotes.isEmpty()) "" else " (${view.stats[5]} ${view.speedNotes.joinToString(" ")})"
    Section("Velocidad", subtitle = "La suya: $mine$how a nivel $level. Frente a los ${field.size} Pokémon de aquí, al mismo nivel") {
        val benches = SpeedTiers.benches(gen)
        benches.forEach { bench ->
            val t = remember(mine, field, level, gen, bench) { SpeedTiers.tally(mine, field, level, gen, bench) }
            Text(
                bench.label,
                Modifier.padding(top = 10.dp, bottom = 4.dp),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp)),
            ) {
                listOf(t.slower to slower, t.tie to MaterialTheme.colorScheme.outline, t.faster to faster)
                    .filter { it.first > 0 }
                    .forEach { (n, c) ->
                        Box(
                            Modifier
                                .weight(n.toFloat())
                                .fillMaxHeight()
                                .background(c),
                        )
                    }
            }
            // Sin redondear a 0 % o a 100 % lo que no lo es (5 de 648: "1 %"; 2 de 648: "<1 %").
            fun pct(n: Int): String {
                val p = n * 100.0 / t.total
                return when {
                    n > 0 && p < 0.5 -> "<1 %"
                    n < t.total && p > 99.5 -> ">99 %"
                    else -> "${p.roundToInt()} %"
                }
            }
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = slower, fontWeight = FontWeight.SemiBold)) { append("Adelanta a ${t.slower} (${pct(t.slower)})") }
                    if (t.tie > 0) append(" · empata con ${t.tie}")
                    append(" · ")
                    withStyle(SpanStyle(color = faster, fontWeight = FontWeight.SemiBold)) { append("le adelantan ${t.faster} (${pct(t.faster)})") }
                },
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        // La escalera de alrededor, con la primera referencia.
        val bench = benches.first()
        val ladder = remember(mine, field, level, gen, bench) { SpeedTiers.ladder(mine, field, level, gen, bench) }
        FieldLabel("Los de al lado (los otros ${bench.short})")
        ladder.above.forEach { (m, sp) -> SpeedRow(m, sp, faster, mine = false) { onOpenMon(m.id) } }
        SpeedRow(view.mon, mine, MaterialTheme.colorScheme.onSurface, mine = true) { }
        ladder.ties.take(4).forEach { (m, sp) -> SpeedRow(m, sp, MaterialTheme.colorScheme.onSurfaceVariant, mine = false) { onOpenMon(m.id) } }
        if (ladder.ties.size > 4) Note("…y ${ladder.ties.size - 4} más con $mine.")
        ladder.below.forEach { (m, sp) -> SpeedRow(m, sp, slower, mine = false) { onOpenMon(m.id) } }
        if (gen >= 3) {
            val r = SpeedTiers.range(view.mon, level, gen)
            Note(
                "Según sus IV, EVs y naturaleza, la suya va de ${r.first} (IV 0, sin EVs, naturaleza que la baja) a ${r.last} (a tope) a nivel $level" +
                    if (view.speedNotes.isEmpty()) "." else ", sin objeto ni clima.",
            )
        }
        if (gen >= 4) Note("Con Espacio Raro, al revés: mueve antes que los que le adelantan.")
    }
}

/** Un escalón: icono, nombre y velocidad (el suyo, resaltado). */
@Composable
private fun SpeedRow(m: Mon, speed: Int, color: Color, mine: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp)
            .clip(RoundedCornerShape(8.dp))
            .then(
                if (mine) Modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)) else Modifier.clickable(onClick = onClick),
            )
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PokeImage(Sprites.icon(m.id, m.gen), Modifier.size(28.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            if (mine) "${m.displayName} (el suyo)" else m.displayName,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (mine) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            speed.toString(),
            style = MaterialTheme.typography.bodyMedium.tabular(),
            fontWeight = FontWeight.SemiBold,
            color = color,
        )
    }
}

private val DefenderWidth = 104.dp

/** Con tus rivales, algo más ancha: el nombre y debajo "Df 151 · DfE 136". */
private val FoeWidth = 124.dp
private const val COMBOS_SHOWN = 20

/** Cuántos de "los que le paran" se añaden de un toque como rivales. */
private const val FOE_QUICK = 8

/** Cómo van las filas de la cobertura. */
private enum class RowOrder(val label: String) {
    /** Los tipos, en el orden de la tabla; las combinaciones, las que más Pokémon tienen primero. */
    TABLE("Tabla"),
    MOST("Más daño"),
    LEAST("Menos daño"),
}

/**
 * Ordena las filas por lo que les quita el mejor ataque (la columna "Mejor"; sin
 * potencia, por la eficacia) y, si empatan, por lo que suman todos los ataques.
 * Con [RowOrder.TABLE], tal como vienen (el sort es estable).
 */
private fun <T> sortRows(view: BuildView, dex: Dex, rows: List<T>, order: RowOrder, target: (T) -> Target): List<T> {
    if (order == RowOrder.TABLE) return rows
    val keyed = rows.map { r ->
        val t = target(r)
        val best = view.best(dex, t)?.second ?: (view.bestTimes(dex, t.types) ?: 0).toDouble()
        val sum = view.counting.sumOf { a -> a.against(a.effectiveness(dex, view.gen, t.types), t) ?: 0.0 }
        Triple(r, best, sum)
    }
    val asc = compareBy<Triple<T, Double, Double>>({ it.second }, { it.third })
    return keyed.sortedWith(if (order == RowOrder.MOST) asc.reversed() else asc).map { it.first }
}

private fun orderNote(order: RowOrder, table: String): String = when (order) {
    RowOrder.TABLE -> table
    RowOrder.MOST -> "De lo que más les quita su mejor ataque a lo que menos (si empatan, por lo que suman todos)."
    RowOrder.LEAST -> "De lo que menos les quita su mejor ataque a lo que más: lo que peor llevas, primero."
}

@Composable
private fun DefenderLabel(types: List<PokeType>, count: Int?, onClick: () -> Unit) {
    // Suyo (0.16.3): tocar la combinación lleva a la lista con sus Pokémon.
    Row(
        Modifier
            .width(DefenderWidth)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
    target: Target,
    attacks: List<BuildAttack>,
    label: @Composable () -> Unit,
) {
    val cells = attacks.map { a ->
        val e = a.effectiveness(dex, view.gen, target.types)
        Triple(a, e, a.against(e, target))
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
    Row(Modifier.padding(vertical = if (target.types.size > 1) 2.dp else 1.dp), verticalAlignment = Alignment.CenterVertically) {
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
