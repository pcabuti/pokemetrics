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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.data.VariantJson
import com.pokemetrics.app.model.Availability
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.GameContext
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.Phase
import com.pokemetrics.app.model.PokeType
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
import com.pokemetrics.app.ui.components.TypeBadge
import com.pokemetrics.app.ui.components.TypeBadges
import com.pokemetrics.app.ui.components.statIndexes
import com.pokemetrics.app.ui.components.statLongNames
import com.pokemetrics.app.ui.components.statShortNames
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
fun DetailScreen(vm: DexViewModel, id: Int, onBack: () -> Unit, onOpen: (Int) -> Unit) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val d = dex
    val byId = remember(mons) { mons.associateBy { it.id } }
    val bySpecies = remember(mons) { mons.filter { !it.isForm }.associateBy { it.number } }

    // Las páginas: la lista tal como estaba al abrir la ficha. Si este no está
    // en ella (se llegó desde su familia o sus formas), es una ficha suelta.
    val ids = remember(id) {
        val list = vm.results.value.map { it.id }
        if (id in list) list else listOf(id)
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
                            Text(
                                buildString {
                                    append("Nº ").append(m.number.toString().padStart(3, '0'))
                                    if (ids.size > 1) append("  ·  ${pager.currentPage + 1} de ${ids.size}")
                                },
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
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
                    DetailPage(pm, d, ctx, mons, bySpecies, onOpen)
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
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Header(m) }
        item { StatsCard(m) }
        if (changesAcrossGenerations(m)) item { ChangesCard(m, d) }
        item { MatchupCard(m) }
        if (m.gen >= 3 && m.abilities.isNotEmpty()) item { AbilitiesCard(m) }
        item { EvolutionCard(m, bySpecies, onOpen) }
        val a = m.availability
        val game = ctx.game?.let { d.games[it] }
        if (a != null && game != null) item { GameCard(m, a, game.n, bySpecies) }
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
private fun StatsCard(m: Mon) {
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

/** Si sus tipos o sus stats cambian de una generación a otra (dentro de las que cubre la app). */
private fun changesAcrossGenerations(m: Mon): Boolean {
    val v = m.entry.variants
    if (v.size < 2) return false
    val first = v.first()
    return v.any { it.t != first.t || normalizedStats(it) != normalizedStats(first) }
}

/** Los stats sin el doble Especial de la Gen 1, para comparar tramos. */
private fun normalizedStats(v: VariantJson): List<Int> = if (v.g[0] == 1) v.s.take(4) + v.s[5] else v.s

@Composable
private fun ChangesCard(m: Mon, d: Dex) {
    Section("Cambios entre generaciones", subtitle = "Tipos y stats en cada una (el resto de la ficha es de la Gen ${m.gen})") {
        m.entry.variants.forEachIndexed { i, v ->
            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp))
            val range = if (v.g[0] == v.g[1]) "Gen ${v.g[0]}" else "Gen ${v.g[0]}–${v.g[1]}"
            val current = m.gen in v
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    range,
                    Modifier.width(84.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                    color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    v.t.forEach { TypeBadge(d.type(it), compact = true) }
                }
            }
            val gen = v.g[0]
            val names = statShortNames(gen)
            Text(
                statIndexes(gen).mapIndexed { i2, s -> "${names[i2]} ${v.s[s]}" }.joinToString("  ·  "),
                Modifier.padding(start = 84.dp, top = 2.dp),
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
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
                Column(Modifier.width(64.dp)) {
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

@Composable
private fun AbilitiesCard(m: Mon) {
    Section("Habilidades") {
        m.abilities.forEach { a ->
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(a.name, style = MaterialTheme.typography.bodyLarge)
                if (a.hidden) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "oculta",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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
            TypeBadges(n.types, compact = true)
            n.availability?.let {
                Spacer(Modifier.width(6.dp))
                PhaseBadge(it.phase)
            }
        }
    }
    n.next.forEach { sp -> bySpecies[sp]?.let { EvolutionNode(it, depth + 1, current, bySpecies, onOpen) } }
}

@Composable
private fun GameCard(m: Mon, a: Availability, gameName: String, bySpecies: Map<Int, Mon>) {
    Section("En $gameName") {
        Text(a.phase.label, style = MaterialTheme.typography.titleSmall, color = phaseColor(a.phase), fontWeight = FontWeight.Bold)
        val notes = buildList {
            when {
                a.choiceLost && a.choiceKind == "starter" -> add("Elegiste otro inicial: este solo te llega intercambiando.")
                a.choiceLost && a.choiceKind == "fossil" -> add("Elegiste el otro fósil: este solo te llega intercambiando.")
                a.choiceKind == "starter" -> add("Inicial: de los tres, te quedas con uno (dime cuál en el selector de juego).")
                a.choiceKind == "fossil" -> add("Fósil: en el Castillo Ancestral eliges uno de los dos (Tapa o Pluma).")
            }
            if (a.fromOtherVersion) add("Sale en Pokémon Negro: hay que traerlo intercambiando.")
            if (a.phase == Phase.TRADE && a.via.any { it.k == "evo" && it.t?.startsWith("Intercambio") == true }) {
                add("Evoluciona intercambiándolo.")
            }
            if (a.phase == Phase.NONE) {
                add(
                    if (m.originGen == 5) "Solo por evento (repartos oficiales)."
                    else "Solo trayéndolo con el Poké Transfer desde un juego de la 4.ª generación (o por evento).",
                )
            }
            a.note?.let { add(it) }
            if (a.obtainable && a.level != null) add("Lo más pronto que lo tienes: nivel ${a.level}.")
        }
        notes.forEach {
            Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
        }
        if (a.how.isNotEmpty()) {
            Caption("Dónde")
            a.how.forEach { h ->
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
