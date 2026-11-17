@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package com.pokemetrics.app.ui.detail

import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.data.GameJson
import com.pokemetrics.app.model.Availability
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.GameContext
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.Formula
import com.pokemetrics.app.model.FormulaBook
import com.pokemetrics.app.model.Phase
import com.pokemetrics.app.model.PokeType
import com.pokemetrics.app.model.Progress
import com.pokemetrics.app.model.STAT_NAMES
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.decimal
import com.pokemetrics.app.model.formatInt
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.Caption
import com.pokemetrics.app.ui.components.InfoRow
import com.pokemetrics.app.ui.components.PhaseBadge
import com.pokemetrics.app.ui.components.PokeImage
import com.pokemetrics.app.ui.components.Section
import com.pokemetrics.app.ui.components.TitleAction
import com.pokemetrics.app.ui.components.SmallTag
import com.pokemetrics.app.ui.components.TypeBadge
import com.pokemetrics.app.ui.components.TypeBadges
import com.pokemetrics.app.ui.components.statIndexes
import com.pokemetrics.app.ui.components.statLongNames
import com.pokemetrics.app.ui.theme.effectColor
import com.pokemetrics.app.ui.theme.phaseColor
import com.pokemetrics.app.ui.theme.statColor
import com.pokemetrics.app.ui.theme.tabular
import com.pokemetrics.app.ui.theme.typeColor

/**
 * La ficha de un Pokémon, tal como es en el contexto elegido. Deslizando a los
 * lados se pasa al anterior y al siguiente de la lista (con su orden y sus
 * filtros); arriba, en qué posición vas.
 */
@Composable
fun DetailScreen(
    vm: DexViewModel,
    id: Int,
    onBack: () -> Unit,
    onOpen: (Int) -> Unit,
    onOpenMove: (Int) -> Unit = {},
    onOpenAbility: (Int) -> Unit = {},
    onShowMoves: ((Int) -> Unit)? = null,
    /** Abrir un movimiento sabiendo desde qué Pokémon (su ficha explica cómo lo aprende él). */
    onOpenMoveOf: ((move: Int, mon: Int) -> Unit)? = null,
    /** Hacer un build con este Pokémon (0.13.0). */
    onNewBuild: ((Int) -> Unit)? = null,
    /** Ver las zonas donde sale, con cuánto en cada una (0.16.0). */
    onShowZones: ((Int) -> Unit)? = null,
) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val learnsets by vm.learnsets.collectAsStateWithLifecycle()
    val version by vm.version.collectAsStateWithLifecycle()
    val routes by vm.learnerRoutes.collectAsStateWithLifecycle()
    val book by vm.formulaBook.collectAsStateWithLifecycle()
    val d = dex
    val byId = remember(mons) { mons.associateBy { it.id } }
    val bySpecies = remember(mons) { mons.filter { !it.isForm }.associateBy { it.number } }

    // Las páginas: la lista tal como estaba al abrir la ficha (la de la sección o,
    // desde una copia de la lista, la de la copia: 0.18.4). Si este no está en
    // ella (se llegó desde su familia o sus formas), es una ficha suelta.
    val ids: List<Int> = rememberSaveable(id) {
        val list = vm.takePages(id) ?: vm.results.value.map { it.id }
        ArrayList(if (id in list) list else listOf(id))
    }
    val pager = rememberPagerState(initialPage = ids.indexOf(id).coerceAtLeast(0)) { ids.size }
    val currentId = ids[pager.currentPage.coerceIn(0, ids.lastIndex)]
    LaunchedEffect(currentId) { vm.opened(currentId) }
    val m = byId[currentId]

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (m != null) {
                        Column {
                            Text(m.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (ids.size > 1) {
                                Text(
                                    "${pager.currentPage + 1} de ${ids.size}",
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    if (onNewBuild != null && m != null) {
                        IconButton(onClick = { onNewBuild(m.id) }) {
                            Icon(Icons.Filled.Build, contentDescription = "Hacer un build con ${m.name}")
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
        } else {
            HorizontalPager(
                state = pager,
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                beyondViewportPageCount = 1,
                key = { ids[it] },
            ) { page ->
                val pm = byId[ids[page]]
                if (pm == null) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "Este Pokémon no existe en ${ctx.label(d)}.",
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    DetailPage(
                        pm, d, ctx, mons, bySpecies, onOpen,
                        moves = MovesInput(learnsets, version, bySpecies, onShowMoves, routes = routes) { v ->
                            vm.setVersion(ctx.effectiveGen(d), v)
                        },
                        onOpenMove = { mv -> if (onOpenMoveOf != null) onOpenMoveOf(mv, pm.id) else onOpenMove(mv) },
                        onOpenAbility = onOpenAbility,
                        onShowZones = onShowZones,
                        book = book,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailPage(
    m: Mon,
    d: Dex,
    ctx: GameContext,
    mons: List<Mon>,
    bySpecies: Map<Int, Mon>,
    onOpen: (Int) -> Unit,
    moves: MovesInput,
    onOpenMove: (Int) -> Unit,
    onOpenAbility: (Int) -> Unit,
    onShowZones: ((Int) -> Unit)? = null,
    book: FormulaBook = FormulaBook.EMPTY,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Header(m) }
        item { StatsCard(m, book) }
        if (changesAcrossGenerations(m)) item { ChangesCard(m, d) }
        item { MatchupCard(m) }
        if (m.gen >= 3 && m.abilities.isNotEmpty()) item { AbilitiesCard(m, d, onOpenAbility) }
        item { EvolutionCard(m, bySpecies, onOpen) }
        item { MovesCard(m, d, ctx, moves, onOpenMove) }
        val a = m.availability
        val game = ctx.game?.let { d.games[it] }
        if (a != null && game != null) {
            item {
                val zoneCount = remember(d, ctx.game, m.id) {
                    d.zones(ctx.game).count { z ->
                        z.methods.any { mm -> mm.rows.any { it.mon == m.id } || mm.pools.any { p -> p.alts.any { it.first == m.id } } }
                    }
                }
                GameCard(m, a, game, bySpecies, zoneCount, onShowZones?.let { f -> { f(m.id) } })
            }
        }
        val forms = mons.filter { it.number == m.number }
        if (forms.size > 1) item { FormsCard(m, forms, onOpen) }
        item { DataCard(m, d) }
    }
}

/** Qué imagen se ve en grande en la ficha. */
private enum class PicView { GAME, ANIMATED, ART }

/**
 * Quién es: la imagen grande sobre el color de sus tipos, el nombre, los
 * números, los tipos y cuándo se consigue; debajo, qué imagen ver.
 */
@Composable
private fun Header(m: Mon) {
    val gen = m.gen
    var view by rememberSaveable(m.id) {
        mutableStateOf(if (Sprites.hasAnimated(gen)) PicView.ANIMATED else PicView.GAME)
    }
    var shiny by rememberSaveable(m.id) { mutableStateOf(false) }
    val urls = when (view) {
        PicView.ART -> Sprites.artwork(m.id, shiny)
        PicView.ANIMATED -> Sprites.game(m.id, gen, shiny, animated = true)
        PicView.GAME -> Sprites.game(m.id, gen, shiny)
    }
    val first = typeColor(m.types.first().key)
    val second = typeColor(m.types.last().key)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .background(Brush.linearGradient(listOf(first.copy(alpha = 0.30f), second.copy(alpha = 0.10f)))),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(128.dp), contentAlignment = Alignment.Center) {
                    PokeImage(
                        urls,
                        Modifier.size(if (view == PicView.ART) 128.dp else 120.dp),
                        pixelated = view != PicView.ART,
                        contentDescription = m.name,
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        buildString {
                            append("Nº ").append(m.number.toString().padStart(3, '0'))
                            m.regional?.let { append("  ·  Reg. ").append(it.toString().padStart(3, '0')) }
                        },
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(m.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    m.form?.let {
                        Text(it, style = MaterialTheme.typography.titleSmall)
                    }
                    Text(m.genus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    TypeBadges(m.types)
                    m.availability?.let {
                        Spacer(Modifier.height(8.dp))
                        PhaseBadge(it.phase, long = true)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val options = buildList {
                    add(PicView.GAME to "Sprite")
                    if (Sprites.hasAnimated(gen)) add(PicView.ANIMATED to "Animado")
                    add(PicView.ART to "Arte")
                }
                Segmented(options, view, Modifier.weight(1f)) { view = it }
                if (Sprites.hasShiny(gen) || view == PicView.ART) {
                    Spacer(Modifier.width(8.dp))
                    ShinyToggle(shiny) { shiny = !shiny }
                }
            }
            Text(
                when (view) {
                    PicView.GAME -> "Sprite de ${Sprites.gameName(gen)}"
                    PicView.ANIMATED -> "Animado de Negro y Blanco"
                    PicView.ART -> "Arte oficial"
                } + if (shiny) " · variocolor" else "",
                Modifier.padding(start = 4.dp, top = 6.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (m.battleOnly) {
                Text(
                    "Forma que solo aparece durante el combate.",
                    Modifier.padding(start = 4.dp, top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Elegir una opción entre pocas, como un interruptor de varias posiciones. */
@Composable
private fun <T> Segmented(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    Row(
        modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.75f))
            .padding(3.dp),
    ) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(15.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable { onSelect(value) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** El variocolor: encendido, en el color de la app. */
@Composable
private fun ShinyToggle(on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.75f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "✦",
            style = MaterialTheme.typography.titleMedium,
            color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun StatsCard(m: Mon, book: FormulaBook) {
    Section("Stats base", subtitle = if (m.gen == 1) "En la Gen 1 hay un solo Especial (ataque y defensa)" else null) {
        val names = statLongNames(m.gen)
        statIndexes(m.gen).forEachIndexed { i, s -> StatBar(names[i], m.stats[s]) }
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Total", Modifier.width(StatLabelWidth), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            Text(
                m.total.toString(),
                Modifier.width(StatValueWidth),
                style = MaterialTheme.typography.bodyLarge.tabular(),
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.End,
            )
        }
        // Tus fórmulas (0.19.0): lo que da y en qué puesto queda entre los de aquí.
        val mine = book.formulas.mapNotNull { f -> book.info(f.id)?.let { info -> info.compiled.value(m)?.let { info to it } } }
        if (mine.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            Text(
                "Tus fórmulas",
                Modifier.padding(bottom = 2.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            mine.forEach { (info, v) ->
                val (place, of) = info.rank(v)
                Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        info.formula.name,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        Formula.format(v),
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "puesto $place de $of",
                        Modifier
                            .padding(start = 10.dp)
                            .width(112.dp),
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
    }
}

private val StatLabelWidth = 84.dp
private val StatValueWidth = 36.dp

@Composable
private fun StatBar(label: String, value: Int) {
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(StatLabelWidth), style = MaterialTheme.typography.bodyMedium)
        Text(
            value.toString(),
            Modifier.width(StatValueWidth),
            style = MaterialTheme.typography.bodyMedium.tabular(),
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
        )
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            Box(
                Modifier
                    .fillMaxWidth((value.coerceAtMost(200) / 200f).coerceAtLeast(0.02f))
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(statColor(value)),
            )
        }
    }
}

/** Un tramo de generaciones con los mismos tipos y stats. */
private data class GenSpan(val from: Int, val to: Int, val types: List<String>, val stats: List<Int>) {
    val label: String get() = if (from == to) "Gen $from" else "Gen $from–$to"
    operator fun contains(gen: Int) = gen in from..to
}

/** Los tramos de sus datos, juntando los seguidos que son iguales (las habilidades no cuentan). */
private fun genSpans(m: Mon): List<GenSpan> {
    val out = ArrayList<GenSpan>()
    for (v in m.entry.variants) {
        val last = out.lastOrNull()
        if (last != null && last.types == v.t && last.stats == v.s) {
            out[out.lastIndex] = last.copy(to = v.g[1])
        } else {
            out += GenSpan(v.g[0], v.g[1], v.t, v.s)
        }
    }
    return out
}

/** Si sus tipos o sus stats cambian de una generación a otra (dentro de las que cubre la app). */
private fun changesAcrossGenerations(m: Mon): Boolean = genSpans(m).size > 1

private val ChangeCell = 38.dp

/**
 * Cómo eran sus tipos y stats en cada tramo de generaciones, en una tabla:
 * lo que cambia respecto al tramo anterior, resaltado. En la Gen 1, el
 * Especial ocupa las dos columnas especiales.
 */
@Composable
private fun ChangesCard(m: Mon, d: Dex) {
    val spans = genSpans(m)
    val typesChange = spans.any { it.types != spans.first().types }
    Section("Cambios entre generaciones", subtitle = "Lo que cambia, resaltado (el resto de la ficha es de la Gen ${m.gen})") {
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            listOf("PS", "At", "Df", "AtE", "DfE", "Vel").forEach {
                Text(it, Modifier.width(ChangeCell), style = MaterialTheme.typography.labelSmall, color = muted, textAlign = TextAlign.End)
            }
        }
        spans.forEachIndexed { i, span ->
            val prev = spans.getOrNull(i - 1)
            val current = m.gen in span
            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        span.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                        color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    if (typesChange) {
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            span.types.forEach { TypeBadge(d.type(it), compact = true) }
                        }
                    }
                }
                ChangeValue(span, prev, 0, ChangeCell)
                ChangeValue(span, prev, 1, ChangeCell)
                ChangeValue(span, prev, 2, ChangeCell)
                if (span.to == 1) {
                    // Solo la Gen 1: un solo Especial, en el sitio de los dos.
                    ChangeValue(span, prev, 3, ChangeCell * 2, " Esp")
                } else {
                    ChangeValue(span, prev, 3, ChangeCell)
                    ChangeValue(span, prev, 4, ChangeCell)
                }
                ChangeValue(span, prev, 5, ChangeCell)
            }
        }
    }
}

/** Un stat de un tramo: resaltado si es distinto del tramo anterior. */
@Composable
private fun ChangeValue(span: GenSpan, prev: GenSpan?, index: Int, width: Dp, suffix: String = "") {
    val changed = prev != null && prev.stats[index] != span.stats[index]
    Text(
        span.stats[index].toString() + suffix,
        Modifier.width(width),
        style = MaterialTheme.typography.bodyMedium.tabular(),
        fontWeight = if (changed) FontWeight.Bold else FontWeight.Normal,
        color = if (changed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.End,
    )
}

@Composable
private fun MatchupCard(m: Mon) {
    Section(
        "Debilidades y resistencias",
        subtitle = "Lo que le hace cada tipo, con la tabla de la Gen ${m.gen}",
    ) {
        val rows = listOf(400 to m.weak4, 200 to m.weak2, 50 to m.resist2, 25 to m.resist4, 0 to m.immune)
            .filter { it.second.isNotEmpty() }
        rows.forEachIndexed { i, (times, types) ->
            if (i > 0) Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.width(92.dp)) {
                    Text(
                        multiplierText(times),
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        fontWeight = FontWeight.Bold,
                        color = effectColor(times),
                    )
                    Text(
                        when (times) {
                            400 -> "muy débil"
                            200 -> "débil"
                            50 -> "resiste"
                            25 -> "resiste mucho"
                            else -> "inmune"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FlowRow(
                    Modifier
                        .weight(1f)
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    types.forEach { TypeBadge(it) }
                }
            }
        }
        if (m.weak4.isEmpty() && m.weak2.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Ningún tipo le hace más daño de lo normal.", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun multiplierText(times: Int): String = when (times) {
    400 -> "×4"
    200 -> "×2"
    50 -> "×½"
    25 -> "×¼"
    else -> "×0"
}

/** Sus habilidades, con lo que hacen (tocar una abre su ficha). */
@Composable
private fun AbilitiesCard(m: Mon, d: Dex, onOpenAbility: (Int) -> Unit) {
    Section("Habilidades") {
        m.abilities.forEachIndexed { i, a ->
            val info = d.ability(a.id)
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onOpenAbility(a.id) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(a.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        if (a.hidden) {
                            Spacer(Modifier.width(8.dp))
                            SmallTag("oculta", MaterialTheme.colorScheme.tertiary)
                        }
                    }
                    info?.let {
                        // Cómo funciona en su generación (0.15.0), en corto; entero, en su ficha.
                        Text(
                            it.howIn(m.gen) ?: it.d,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EvolutionCard(m: Mon, bySpecies: Map<Int, Mon>, onOpen: (Int) -> Unit) {
    var root = m.number
    while (true) root = bySpecies[root]?.pre ?: break
    val rootMon = bySpecies[root]
    Section("Evolución", subtitle = "En la Gen ${m.gen}") {
        if (rootMon == null || (rootMon.next.isEmpty() && rootMon.pre == null)) {
            Text("No evoluciona.", style = MaterialTheme.typography.bodyMedium)
        } else {
            EvolutionNode(rootMon, 0, m, bySpecies, onOpen)
        }
    }
}

@Composable
private fun EvolutionNode(n: Mon, depth: Int, current: Mon, bySpecies: Map<Int, Mon>, onOpen: (Int) -> Unit) {
    val indent = (depth * 18).dp
    if (depth > 0) {
        Text(
            "↳ " + n.incoming.joinToString("  o  ") { it.text },
            Modifier.padding(start = indent, top = 6.dp, bottom = 2.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val isCurrent = n.number == current.number
    Surface(
        onClick = { if (!isCurrent) onOpen(n.id) },
        modifier = Modifier.padding(start = indent),
        shape = RoundedCornerShape(10.dp),
        color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            Modifier.padding(start = 6.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PokeImage(Sprites.icon(n.id, n.gen), Modifier.size(32.dp))
            Spacer(Modifier.width(6.dp))
            Text(n.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            TypeBadges(n.types, compact = true, link = false)
            n.availability?.let {
                Spacer(Modifier.width(6.dp))
                PhaseBadge(it.phase)
            }
        }
    }
    n.next.forEach { sp -> bySpecies[sp]?.let { EvolutionNode(it, depth + 1, current, bySpecies, onOpen) } }
}

@Composable
private fun GameCard(
    m: Mon,
    a: Availability,
    game: GameJson,
    bySpecies: Map<Int, Mon>,
    zoneCount: Int = 0,
    onZones: (() -> Unit)? = null,
) {
    Section(
        "En ${game.n}",
        action = { if (zoneCount > 0 && onZones != null) TitleAction("Cuánto sale", onZones) },
    ) {
        Text(a.phase.label, style = MaterialTheme.typography.titleSmall, color = phaseColor(a.phase), fontWeight = FontWeight.Bold)
        val notes = buildList {
            when {
                a.choiceLost && a.choiceKind == "starter" -> add("Elegiste otro inicial: este solo te llega intercambiando.")
                a.choiceLost && a.choiceKind == "fossil" -> add("Elegiste el otro fósil: este solo te llega intercambiando.")
                a.choiceKind == "starter" -> add("Inicial: de los tres, te quedas con uno (dime cuál en el selector de juego).")
                a.choiceKind == "fossil" -> add("Fósil: " + (game.fossilWhere ?: "eliges uno de los que se ofrecen") + ".")
            }
            if (a.fromOtherVersion) add("Sale en ${game.pair ?: "la otra edición"}: hay que traerlo intercambiando.")
            if (a.phase == Phase.TRADE && a.via.any { it.k == "evo" && it.t?.startsWith("Intercambio") == true }) {
                add("Evoluciona intercambiándolo.")
            }
            if (a.phase == Phase.NONE) {
                val newNote = game.noneNoteNew
                add(
                    if (m.originGen == game.gen && newNote != null) newNote
                    else game.noneNote ?: "Solo trayéndolo de otro juego (o por evento).",
                )
            }
            a.note?.let { add(it) }
            // De Claude, 0.16.5 (tras su pregunta de la Pokédex regional): por qué uno de fuera es de después.
            if (a.phase == Phase.POST && m.regional == null && game.region != null) {
                add("No es de la Pokédex de ${game.region}: los de fuera no salen hasta la Pokédex Nacional, tras la historia.")
            }
            if (a.obtainable) {
                // Cuándo, como pronto: con cuántas medallas (o tras la historia) y a qué nivel.
                val badges = Progress.badgesFor(a)
                val whenText = when {
                    a.phase == Phase.POST -> "tras la historia"
                    badges == null || badges == 0 -> "desde el principio"
                    else -> Progress.label(badges).replaceFirstChar { it.lowercase() }.let { "con $it" }
                }
                add("Lo más pronto que lo tienes: $whenText" + (a.level?.let { ", a nivel $it" } ?: "") + ".")
            }
        }
        notes.forEach {
            Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
        }
        val (own, gba) = a.how.partition { it.gba == null }
        if (own.isNotEmpty()) {
            Caption("Dónde")
            own.forEach { h ->
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(h.where, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            if (h.post) {
                                Spacer(Modifier.width(6.dp))
                                PhaseBadge(Phase.POST)
                            }
                        }
                        Text(
                            listOfNotNull(h.how, h.note).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(h.lv, style = MaterialTheme.typography.bodySmall.tabular())
                }
            }
        }
        if (a.via.isNotEmpty()) {
            Caption("También")
            a.via.forEach { v ->
                val from = bySpecies[v.from]?.name ?: "?"
                val text = when (v.k) {
                    "evo" -> "Evolucionando a $from: ${v.t?.replaceFirstChar { it.lowercase() } ?: ""}"
                    else -> "Criando a $from" + (v.t?.let { " $it" } ?: "") + " (en la Guardería)"
                }
                Text(text, Modifier.padding(vertical = 3.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (gba.isNotEmpty()) {
            // La Gen 4 con un juego de GBA puesto: no cuenta para la fase (hace falta otro juego), pero se dice.
            Caption("Con un juego de GBA en la ranura")
            Text(
                "Tras la Pokédex Nacional, con el juego puesto en la ranura de la DS o la DS Lite (la DSi y la 3DS no la tienen).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            gba.groupBy { it.gba.orEmpty() }.forEach { (cart, hs) ->
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                    Text(
                        cart,
                        Modifier.width(96.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        hs.joinToString(" · ") { "${it.where} (${it.how.replaceFirstChar { c -> c.lowercase() }}, ${it.lv})" },
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        if (zoneCount > 0 && onZones != null) {
            Text(
                "Sale en " + (if (zoneCount == 1) "1 sitio" else "$zoneCount sitios") +
                    ": toca \"Cuánto sale\" para ver el % y los niveles en cada uno.",
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FormsCard(m: Mon, forms: List<Mon>, onOpen: (Int) -> Unit) {
    Section("Formas") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            forms.forEach { f ->
                val isCurrent = f.id == m.id
                Surface(
                    onClick = { if (!isCurrent) onOpen(f.id) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        Modifier.padding(start = 6.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PokeImage(Sprites.icon(f.id, f.gen), Modifier.size(28.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(f.form ?: "Normal", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun DataCard(m: Mon, d: Dex) {
    val s = m.speciesEntry
    Section("Datos") {
        InfoRow("Altura", "${decimal(m.entry.h)} m")
        InfoRow("Peso", "${decimal(m.entry.w)} kg")
        InfoRow("Ratio de captura", "${s.cr} (de 3, el más difícil, a 255)")
        InfoRow("Crecimiento", d.growthName(s.grw) + (com.pokemetrics.app.model.growthExperience(s.grw)?.let { " · ${formatInt(it.toLong())} exp. al nivel 100" } ?: ""))
        if (m.gen >= 2) {
            InfoRow("Amistad base", s.bh.toString())
            InfoRow("Sexo", genderText(s.gr))
            InfoRow("Grupo huevo", s.eg.joinToString(", ") { d.eggGroupName(it) })
            val steps = s.hc * (if (m.gen >= 5) 257 else 256)
            InfoRow("Huevo", "${s.hc} ciclos (unos ${formatInt(steps.toLong())} pasos)")
        }
        m.evs?.let { evs ->
            InfoRow("EVs que da", evs.withIndex().filter { it.value > 0 }.joinToString(", ") { "${it.value} ${STAT_NAMES[it.index]}" })
        }
        InfoRow("Color", d.colorName(s.col))
        val dexes = s.dx.entries.sortedBy { DEX_ORDER.indexOf(it.key) }
        if (dexes.isNotEmpty()) {
            Caption("Pokédex regionales")
            dexes.forEach { (k, n) -> InfoRow(DEX_NAMES[k] ?: k, n.toString().padStart(3, '0')) }
        }
    }
}

private fun genderText(rate: Int): String {
    if (rate < 0) return "Sin sexo"
    val female = rate * 125 // décimas de %
    fun pct(tenths: Int) = if (tenths % 10 == 0) "${tenths / 10} %" else "${tenths / 10},${tenths % 10} %"
    return when (rate) {
        0 -> "Solo macho"
        8 -> "Solo hembra"
        else -> "${pct(1000 - female)} macho · ${pct(female)} hembra"
    }
}

private val DEX_ORDER = listOf("kanto", "johto", "johtoHGSS", "hoenn", "sinnoh", "sinnohPt", "unova", "unova2")
private val DEX_NAMES = mapOf(
    "kanto" to "Kanto",
    "johto" to "Johto (Oro, Plata, Cristal)",
    "johtoHGSS" to "Johto (HeartGold, SoulSilver)",
    "hoenn" to "Hoenn",
    "sinnoh" to "Sinnoh (Diamante, Perla)",
    "sinnohPt" to "Sinnoh (Platino)",
    "unova" to "Teselia (Negro, Blanco)",
    "unova2" to "Teselia (Negro 2, Blanco 2)",
)
