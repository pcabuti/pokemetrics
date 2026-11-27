@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.game

import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.Build
import com.pokemetrics.app.model.DayTime
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.EvTraining
import com.pokemetrics.app.model.GameContext
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.Progress
import com.pokemetrics.app.model.STAT_SHORT
import com.pokemetrics.app.model.Season
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.ZoneFilterChip
import com.pokemetrics.app.model.ZoneQuery
import com.pokemetrics.app.model.ZoneRef
import com.pokemetrics.app.model.ZoneState
import com.pokemetrics.app.model.ZoneView
import com.pokemetrics.app.model.activeFilters
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.builds.MonSearch
import com.pokemetrics.app.ui.builds.summary
import com.pokemetrics.app.ui.components.MedalTrack
import com.pokemetrics.app.ui.components.PokeImage
import com.pokemetrics.app.ui.components.RemovableChip
import com.pokemetrics.app.ui.components.SearchChip
import com.pokemetrics.app.ui.components.SectionTopBar
import com.pokemetrics.app.ui.components.rememberTopSearch
import com.pokemetrics.app.ui.components.Section
import com.pokemetrics.app.ui.components.Segmented
import com.pokemetrics.app.ui.components.TitleAction
import com.pokemetrics.app.ui.theme.evColor
import com.pokemetrics.app.ui.theme.tabular
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Las dos partes de la sección Partida. */
enum class GameTab(val label: String) {
    MINE("Mis Pokémon"),
    PLANS("Criar"),
    ZONES("Zonas"),
}

/**
 * La sección Partida (0.16.0): tus Pokémon de verdad (con la cuenta de sus
 * EVs) y tus builds; y las zonas del juego del contexto (todo lo que sale en
 * cada sitio, desde cuándo, y el buscador de zonas para entrenar EVs).
 */
@Composable
fun GameScreen(
    vm: DexViewModel,
    onOpenBuild: (Long) -> Unit,
    onOpenZone: (Int) -> Unit,
    onZoneFilters: () -> Unit,
    onOpenPlan: (Long) -> Unit = {},
    onSettings: () -> Unit = {},
) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val zones by vm.zones.collectAsStateWithLifecycle()
    val query by vm.zoneQuery.collectAsStateWithLifecycle()
    val tab by vm.gameTab.collectAsStateWithLifecycle()
    val search = rememberTopSearch { t -> vm.updateZoneQuery { it.copy(text = t) } }
    val snackbar = remember { SnackbarHostState() }
    val zonesState = rememberLazyListState()
    val d = dex
    val byId = remember(mons) { mons.associateBy { it.id } }
    val z = zones
    val chips = if (z != null) query.activeFilters(z.isWhite) { id -> byId[id]?.displayName ?: "?" } else emptyList()
    val zoneTab = tab == GameTab.ZONES

    // La búsqueda es de las zonas: al cambiar de pestaña se va.
    LaunchedEffect(zoneTab) { if (!zoneTab) search.cancel() }
    // Desplazarse por lo que sale mientras se busca es buscar: vuelve la barra y lo buscado se queda.
    LaunchedEffect(zonesState) {
        zonesState.interactionSource.interactions.collect { if (it is DragInteraction.Start && search.open) search.commit() }
    }

    Scaffold(
        topBar = {
            SectionTopBar(
                title = "Partida",
                subtitle = when {
                    d == null -> null
                    zoneTab && z != null -> "${z.results.size} de ${z.total} zonas · ${ctx.label(d)}"
                    else -> ctx.label(d)
                },
                highlight = zoneTab && z != null && z.results.size != z.total,
                search = if (zoneTab && z != null) search else null,
                searchHint = "Sitio o Pokémon",
                onSettings = onSettings,
            ) {
                if (zoneTab && z != null) {
                    IconButton(onClick = onZoneFilters) {
                        BadgedBox(badge = { if (chips.isNotEmpty()) Badge { Text(chips.size.toString()) } }) {
                            Icon(Icons.Filled.FilterList, contentDescription = "Filtros de las zonas")
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            Segmented(
                options = GameTab.entries.map { it to it.label },
                selected = tab,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) { vm.setGameTab(it) }
            if (d == null || mons.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                return@Column
            }
            when (tab) {
                GameTab.MINE -> MineList(vm, d, ctx, mons, byId, snackbar, onOpenBuild)
                GameTab.PLANS -> PlansList(vm, d, ctx, mons, byId, snackbar, onOpenPlan)
                GameTab.ZONES -> if (z == null) {
                    NoGame(ctx) { game -> vm.setContext(ctx.copy(game = game)) }
                } else {
                    ZonesList(
                        state = z,
                        gameName = ctx.label(d),
                        query = query,
                        chips = chips,
                        byId = byId,
                        gen = ctx.effectiveGen(d),
                        onBadges = { vm.setBadges(z.game, it) },
                        onRemoveChip = { f -> vm.updateZoneQuery(f.remove) },
                        onOpen = { v -> onOpenZone(v.index) },
                        searched = query.text.takeIf { it.isNotBlank() && !search.open },
                        onClearSearch = { vm.updateZoneQuery { it.copy(text = "") } },
                        listState = zonesState,
                    )
                }
            }
        }
    }
}

// ---- Zonas

/**
 * La lista de zonas: arriba, tus medallas (hasta dónde llegas); los filtros
 * puestos; en qué momento se mira; y las zonas, cada una con lo que da.
 */
@Composable
internal fun ZonesList(
    state: ZoneState,
    gameName: String,
    query: ZoneQuery,
    chips: List<ZoneFilterChip>,
    byId: Map<Int, Mon>,
    gen: Int,
    onBadges: (Int?) -> Unit,
    onRemoveChip: (ZoneFilterChip) -> Unit,
    onOpen: (ZoneView) -> Unit,
    header: (LazyListScope.() -> Unit)? = null,
    searched: String? = null,
    onClearSearch: () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        header?.invoke(this)
        item(key = "medallas") { BadgesLine(gameName, state.progress, onBadges) }
        if (chips.isNotEmpty() || searched != null) {
            item(key = "fichas") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (searched != null) item(key = "busqueda") { SearchChip(searched, onClearSearch) }
                    items(chips, key = { it.label }) { f -> RemovableChip(f.label) { onRemoveChip(f) } }
                }
            }
        }
        item(key = "momento") {
            Text(
                momentText(state, query),
                Modifier.padding(horizontal = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.results.isEmpty()) {
            item(key = "nada") {
                Text(
                    if (chips.isNotEmpty() || query.text.isNotBlank()) "Ninguna zona cumple todo: prueba a quitar algún filtro o la búsqueda."
                    else "Aún no llegas a ninguna zona.",
                    Modifier.padding(horizontal = 8.dp, vertical = 24.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        items(state.results, key = { it.key }) { v ->
            ZoneCard(v, query.evs.yes, byId, gen) { onOpen(v) }
        }
    }
}

/** En qué momento se mira: la estación (Blanco) o el momento del día (Perla). */
private fun momentText(state: ZoneState, q: ZoneQuery): String = if (state.isWhite) {
    when (q.season) {
        null -> "En todas las estaciones (cuando algo cambia, cada una aparte)"
        ZoneQuery.NOW -> {
            val s = Season.ofMonth(LocalDate.now().monthValue)
            "En ${s.label.lowercase()}, la estación de este mes (en Blanco cambia cada mes)"
        }
        else -> "En ${Season.of(q.season)?.label?.lowercase()}"
    }
} else {
    DayTime.of(q.time)?.let { "${it.label}, ${it.hours}" }
        ?: "A cualquier hora (si cambia por la mañana, de día o de noche, cada una aparte)"
}

/**
 * Tus medallas en la partida (hasta dónde llegas; sin decir, se ve todo), en
 * una línea: se cambian una vez cada mucho, así que la tira sale al tocarla
 * (0.18.0). Son las mismas que las de Ajustes.
 */
@Composable
private fun BadgesLine(gameName: String, progress: Int?, onChange: (Int?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { open = !open }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.MilitaryTech,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    buildAnnotatedString {
                        append("Tus medallas: ")
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                            append(
                                when (progress) {
                                    null -> "sin decir"
                                    0 -> "ninguna"
                                    Progress.FINISHED -> "historia acabada"
                                    else -> "$progress de 8"
                                },
                            )
                        }
                        if (progress == null) append(" · salen todas")
                    },
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (open) "Plegar" else "Cambiar las medallas",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (open) {
                Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                    MedalTrack(progress, Progress.FINISHED, onSelect = onChange)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        when (progress) {
                            null -> "En $gameName, sin decir: salen todas, también las de después de la historia. Toca las que tienes."
                            Progress.FINISHED -> "Historia acabada: todas (con la Pokédex Nacional, lo que cambia con ella)."
                            else -> "Solo los sitios a los que ya llegas (con lo que hace falta: Surf, cañas...)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Sin juego en el contexto: las zonas son de un juego. */
@Composable
private fun NoGame(ctx: GameContext, onPick: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(12.dp))
        Text(
            "Las zonas son de un juego: ahora miras la Gen ${ctx.gen}, sin juego.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onPick(GameContext.WHITE) }) { Text("Pokémon Blanco") }
            OutlinedButton(onClick = { onPick(GameContext.PEARL) }) { Text("Pokémon Perla") }
        }
    }
}

// ---- Criar: los planes de cría (0.17.0)

/**
 * Los planes: uno por Pokémon exacto que quieres. Arriba, para empezar uno
 * nuevo (o desde un build, con ⋮ en su página); cada plan, con lo que pide.
 */
@Composable
private fun PlansList(
    vm: DexViewModel,
    d: Dex,
    ctx: GameContext,
    mons: List<Mon>,
    byId: Map<Int, Mon>,
    snackbar: SnackbarHostState,
    onOpen: (Long) -> Unit,
) {
    val plans by vm.plans.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "nuevo") {
            Section(
                "Planes de cría",
                subtitle = "El Pokémon exacto que quieres y la forma más rápida de tenerlo",
            ) {
                planGameNote(ctx, d)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(6.dp))
                }
                Spacer(Modifier.height(4.dp))
                MonSearch(mons, placeholder = "Nuevo plan: nombre o número") { m -> onOpen(vm.newPlan(m.id)) }
            }
        }
        if (plans.isEmpty()) {
            item(key = "sin-planes") { Hint("Aún no tienes ninguno. También se empieza desde un build: ⋮ → Plan para conseguirlo.") }
        }
        items(plans, key = { it.id }) { p ->
            val mon = byId[p.target.mon]
            var menu by remember { mutableStateOf(false) }
            Surface(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onOpen(p.id) },
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    PokeImage(Sprites.icon(p.target.mon, mon?.gen ?: 5), Modifier.size(44.dp).alpha(if (mon == null) 0.4f else 1f))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            mon?.displayName ?: d.byId[p.target.mon]?.n ?: "?",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            planSummary(p.target, d),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Más") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Borrar") }, onClick = {
                                menu = false
                                vm.deletePlan(p.id)?.let { gone ->
                                    scope.launch {
                                        snackbar.currentSnackbarData?.dismiss()
                                        val r = snackbar.showSnackbar(
                                            "Plan de ${mon?.name ?: "?"} borrado",
                                            actionLabel = "Deshacer",
                                            withDismissAction = true,
                                        )
                                        if (r == SnackbarResult.ActionPerformed) vm.restorePlan(gone.first, gone.second)
                                    }
                                }
                            })
                        }
                    }
                }
            }
        }
    }
}

// ---- Mis Pokémon y builds

@Composable
private fun MineList(
    vm: DexViewModel,
    d: Dex,
    ctx: GameContext,
    mons: List<Mon>,
    byId: Map<Int, Mon>,
    snackbar: SnackbarHostState,
    onOpen: (Long) -> Unit,
) {
    val builds by vm.builds.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val mine = builds.filter { it.mine }
    val plans = builds.filter { !it.mine }
    val contextName = ctx.label(d)

    fun delete(b: Build) {
        val gone = vm.deleteBuild(b.id) ?: return
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val name = b.nick ?: byId[b.mon]?.name ?: d.byId[b.mon]?.n ?: "?"
            val r = snackbar.showSnackbar(
                if (b.mine) "$name borrado de tus Pokémon" else "Build de $name borrado",
                actionLabel = "Deshacer",
                withDismissAction = true,
            )
            if (r == SnackbarResult.ActionPerformed) vm.restoreBuild(gone.first, gone.second)
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Suyo, 0.18.2: "con 5 Pokémon ya me ocupa dos pantallas, imposible tener todo ahí": una lista de
        // filas compactas (una por Pokémon, con sus EVs en una barra) y el buscador para añadir, solo al pedirlo.
        item(key = "tuyos") {
            var adding by rememberSaveable { mutableStateOf(false) }
            Section(
                if (mine.isEmpty()) "Tus Pokémon" else "Tus Pokémon · ${mine.size}",
                subtitle = "Los de tu partida, con la cuenta de sus EVs",
                action = { if (mine.isNotEmpty()) TitleAction(if (adding) "Cerrar" else "Añadir") { adding = !adding } },
            ) {
                if (adding || mine.isEmpty()) {
                    MonSearch(mons, placeholder = "Añadir uno tuyo: nombre o número") { m ->
                        adding = false
                        onOpen(vm.newMine(m.id))
                    }
                    Spacer(Modifier.height(4.dp))
                }
                if (mine.isEmpty()) Hint("Aún no has añadido ninguno.")
                mine.forEachIndexed { i, b ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    MineRow(
                        b = b,
                        dex = d,
                        mon = byId[b.mon],
                        contextName = contextName,
                        onOpen = { onOpen(b.id) },
                        onDuplicate = { vm.duplicateBuild(b.id) },
                        onToBuild = { vm.setMine(b.id, false) },
                        onDelete = { delete(b) },
                    )
                }
            }
        }
        item(key = "builds") {
            var adding by rememberSaveable { mutableStateOf(false) }
            Section(
                if (plans.isEmpty()) "Builds" else "Builds · ${plans.size}",
                subtitle = "Para planear: ataques, stats y cobertura",
                action = { if (plans.isNotEmpty()) TitleAction(if (adding) "Cerrar" else "Nuevo") { adding = !adding } },
            ) {
                if (adding || plans.isEmpty()) {
                    MonSearch(mons, placeholder = "Nuevo build: nombre o número") { m ->
                        adding = false
                        onOpen(vm.newBuild(m.id))
                    }
                    Spacer(Modifier.height(4.dp))
                }
                if (plans.isEmpty()) Hint("Aún no tienes ninguno.")
                plans.forEachIndexed { i, b ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    BuildRow(
                        b = b,
                        dex = d,
                        mon = byId[b.mon],
                        contextName = contextName,
                        onOpen = { onOpen(b.id) },
                        onDuplicate = { vm.duplicateBuild(b.id) },
                        onDelete = { delete(b) },
                        onMakeMine = { vm.setMine(b.id, true) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Uno tuyo en la lista, en una fila (0.18.2): icono, mote (o nombre) y sexo, lo que lleva y sus EVs en una barra de
 * colores (cada stat del suyo, sobre 510 o sobre su objetivo) con el total o lo que falta.
 */
@Composable
private fun MineRow(
    b: Build,
    dex: Dex,
    mon: Mon?,
    contextName: String,
    onOpen: () -> Unit,
    onDuplicate: () -> Unit,
    onToBuild: () -> Unit,
    onDelete: () -> Unit,
) {
    RowShell(b, dex, mon, onOpen, menu = listOf("Duplicar" to onDuplicate, "Pasar a builds" to onToBuild, "Borrar" to onDelete)) {
        // La naturaleza y sus IV, de un vistazo (0.21.3, suyo: "algo muy visual que me diga los IV que tiene a 31 y
        // la naturaleza desde la ficha, sin tener que entrar").
        val modern = mon != null && mon.gen >= 3
        val nature = b.nature?.takeIf { modern }
        Row(verticalAlignment = Alignment.CenterVertically) {
            nature?.let {
                NatureChip(it)
                Spacer(Modifier.width(6.dp))
            }
            Text(
                if (mon == null) "No está en $contextName" else summary(b, dex, mon, withNature = nature == null) + if (b.pokerus) " · Pokérus" else "",
                style = MaterialTheme.typography.bodySmall,
                color = if (mon == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        b.ivKnowledge?.takeIf { modern }?.let { known ->
            IvCells(known, nature, Modifier.padding(top = 4.dp))
        }
        // Los EVs, si los entrena (una cría recién nacida no: 0 de 510 sería ruido).
        if (b.evTotal > 0 || b.evGoal != null || b.evLog.isNotEmpty() || b.ivKnowledge == null) Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            EvStrip(b.evs, b.evGoal, Modifier.weight(1f).height(6.dp))
            Spacer(Modifier.width(8.dp))
            val goal = b.evGoal
            Text(
                when {
                    goal == null -> "${b.evTotal}/${Build.MAX_EV_TOTAL}"
                    EvTraining.done(b.evs, goal) -> "✓ objetivo"
                    EvTraining.extra(b.evs, goal).any { it > 0 } -> "le sobran"
                    else -> "faltan ${EvTraining.missing(b.evs, goal).sum()}"
                },
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Un build en la lista, en una fila: icono, nombre, lo que lleva y sus cuatro ataques en una línea. */
@Composable
private fun BuildRow(
    b: Build,
    dex: Dex,
    mon: Mon?,
    contextName: String,
    onOpen: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onMakeMine: () -> Unit,
) {
    RowShell(b, dex, mon, onOpen, menu = listOf("Duplicar" to onDuplicate, "Es mío: llevar sus EVs" to onMakeMine, "Borrar" to onDelete)) {
        Text(
            if (mon == null) "No está en $contextName" else summary(b, dex, mon),
            style = MaterialTheme.typography.bodySmall,
            color = if (mon == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val moves = b.moves.filterNotNull()
        Text(
            if (moves.isEmpty()) "Sin ataques" else moves.joinToString(" · ") { dex.moveName(it) },
            Modifier.padding(top = 2.dp),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Lo común de las filas: icono, nombre (y mote, sexo), lo de debajo y el menú ⋮. */
@Composable
private fun RowShell(
    b: Build,
    dex: Dex,
    mon: Mon?,
    onOpen: () -> Unit,
    menu: List<Pair<String, () -> Unit>>,
    content: @Composable () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PokeImage(Sprites.icon(b.mon, mon?.gen ?: 5), Modifier.size(40.dp).alpha(if (mon == null) 0.4f else 1f))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            val name = mon?.displayName ?: dex.byId[b.mon]?.n ?: "?"
            val sex = when (b.gender) {
                'M' -> " ♂"
                'F' -> " ♀"
                else -> ""
            }
            Text(
                (b.nick?.let { "$it ($name)" } ?: name) + sex,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            content()
        }
        Box {
            IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Más") }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                menu.forEach { (label, action) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = {
                        open = false
                        action()
                    })
                }
            }
        }
    }
}

/** Los EVs en una barra: cada stat con su color, sobre 510 (o sobre su objetivo); lo que sobra, en rojo. */
@Composable
private fun EvStrip(evs: List<Int>, goal: List<Int>?, modifier: Modifier) {
    val total = goal?.sum()?.takeIf { it > 0 } ?: Build.MAX_EV_TOTAL
    Row(
        modifier
            .clip(RoundedCornerShape(3.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        evs.forEachIndexed { i, v ->
            if (v > 0) {
                Box(
                    Modifier
                        .weight(v.toFloat())
                        .fillMaxHeight()
                        .background(if (goal != null && v > goal[i]) MaterialTheme.colorScheme.error else evColor(i)),
                )
            }
        }
        val rest = total - evs.sum()
        if (rest > 0) Spacer(Modifier.weight(rest.toFloat()))
    }
}

/**
 * Los seis EVs en columnitas: el stat, una barra hasta 252 (en su color) y el
 * número. Con objetivo, la barra llega hasta el suyo (✓ al llegar; en rojo, lo
 * que sobra).
 */
@Composable
internal fun EvColumns(evs: List<Int>, modifier: Modifier = Modifier, goal: List<Int>? = null) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        evs.forEachIndexed { i, v ->
            val g = goal?.get(i)
            val full = if (g != null && g > 0) g else Build.USEFUL_EV
            val over = g != null && v > g
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(STAT_SHORT[i], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((v / full.toFloat()).coerceIn(0f, 1f))
                            .height(5.dp)
                            .background(if (over) MaterialTheme.colorScheme.error else evColor(i)),
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    if (g != null && g > 0 && v == g) "$v ✓" else v.toString(),
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    fontWeight = if (v > 0) FontWeight.SemiBold else FontWeight.Normal,
                    color = when {
                        over -> MaterialTheme.colorScheme.error
                        g != null && g > 0 && v == g -> evColor(i)
                        v > 0 -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
        }
    }
}
