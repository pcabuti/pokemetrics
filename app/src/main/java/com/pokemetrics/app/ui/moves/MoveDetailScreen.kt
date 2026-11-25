@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.moves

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.data.LearnMethod
import com.pokemetrics.app.data.Learnsets
import com.pokemetrics.app.data.MoveVariantJson
import com.pokemetrics.app.data.NoteJson
import com.pokemetrics.app.model.Access
import com.pokemetrics.app.model.Breeding
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.GameContext
import com.pokemetrics.app.model.HowText
import com.pokemetrics.app.model.LearnWay
import com.pokemetrics.app.model.Learning
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.MonLearnWay
import com.pokemetrics.app.model.MonRoute
import com.pokemetrics.app.model.Move
import com.pokemetrics.app.model.MoveAccess
import com.pokemetrics.app.model.MoveCategory
import com.pokemetrics.app.model.MoveLearner
import com.pokemetrics.app.model.MoveRoute
import com.pokemetrics.app.model.Phase
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.CardBottom
import com.pokemetrics.app.ui.components.CardTop
import com.pokemetrics.app.ui.components.CategoryIcon
import com.pokemetrics.app.ui.components.CategoryLabel
import com.pokemetrics.app.ui.components.MonRow
import com.pokemetrics.app.ui.components.Pill
import com.pokemetrics.app.ui.components.PokeImage
import com.pokemetrics.app.ui.components.Section
import com.pokemetrics.app.ui.components.Segmented
import com.pokemetrics.app.ui.components.SmallTag
import com.pokemetrics.app.ui.components.TitleAction
import com.pokemetrics.app.ui.components.TypeBadge
import com.pokemetrics.app.ui.components.TypeIcon
import com.pokemetrics.app.ui.components.TypeTag
import com.pokemetrics.app.ui.components.typeLink
import com.pokemetrics.app.ui.components.numberOrDash
import com.pokemetrics.app.ui.components.priorityText
import com.pokemetrics.app.ui.theme.phaseColor
import com.pokemetrics.app.ui.theme.tabular
import com.pokemetrics.app.ui.theme.typeColor

/**
 * La ficha de un movimiento, tal como es en el contexto: sus números, qué
 * hace, cómo ha cambiado entre generaciones, sus MT/MO y quién lo aprende (en
 * el juego del contexto o, sin juego, en el que elijas de la generación).
 * Deslizando se pasa al anterior y al siguiente de la lista.
 */
@Composable
fun MoveDetailScreen(
    vm: DexViewModel,
    id: Int,
    onBack: () -> Unit,
    onOpenMon: (Int) -> Unit,
    onShowInList: (Int) -> Unit,
    monId: Int? = null,
    /** Abrir otro movimiento o una habilidad desde un enlace de las explicaciones. */
    links: HowLinks = HowLinks(),
) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val learnsets by vm.learnsets.collectAsStateWithLifecycle()
    val version by vm.version.collectAsStateWithLifecycle()
    val access by vm.moveAccess.collectAsStateWithLifecycle()
    val routesIndex by vm.learnerRoutes.collectAsStateWithLifecycle()
    val gameMoves by vm.gameMoves.collectAsStateWithLifecycle()
    val d = dex
    // De quién se explica cómo lo aprende: el de "Lo aprende" o el de la ficha de la que se viene.
    val learner = remember(mons, monId) { monId?.let { id -> mons.firstOrNull { it.id == id } } }
    val learnerRoutes = remember(routesIndex, learner) { learner?.let { routesIndex?.invoke(it.id) } }
    val breeding = remember(gameMoves, mons) { gameMoves?.breeding ?: Breeding(mons) }

    val ids = remember(id) {
        val list = vm.moveResults.value.map { it.id }
        if (id in list) list else listOf(id)
    }
    val pager = rememberPagerState(initialPage = ids.indexOf(id).coerceAtLeast(0)) { ids.size }
    val currentId = ids[pager.currentPage.coerceIn(0, ids.lastIndex)]
    LaunchedEffect(currentId) { vm.openedMove(currentId) }
    val gen = if (d != null) ctx.effectiveGen(d) else 5

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(d?.moveName(currentId) ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (ids.size > 1) {
                            Text(
                                "${pager.currentPage + 1} de ${ids.size}",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver") }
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
        HorizontalPager(
            state = pager,
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            beyondViewportPageCount = 1,
            key = { ids[it] },
        ) { page ->
            val move = d.move(ids[page], gen)
            if (move == null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Este movimiento no existe en ${ctx.label(d)}: llegó en la Gen ${d.moveJson(ids[page])?.g ?: "?"}.",
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                MovePage(
                    move, d, ctx, mons, learnsets, version,
                    access = if (ctx.game == null) null else (access?.get(move.id) ?: if (access == null) null else MoveAccess.EMPTY),
                    accessLoading = ctx.game != null && access == null,
                    learnerInfo = learner?.let { mon ->
                        LearnerInfo(
                            mon = mon,
                            routes = learnerRoutes?.get(move.id),
                            breeding = breeding,
                            dayCare = gameMoves?.game?.dayCare?.where,
                            gameName = ctx.game?.let { d.games[it]?.n },
                            versionName = version?.let { d.version(it)?.n },
                        )
                    },
                    onVersion = { v -> vm.setVersion(gen, v) },
                    onOpenMon = onOpenMon,
                    onShowInList = { onShowInList(move.id) },
                    links = links,
                )
            }
        }
    }
}

@Composable
private fun MovePage(
    m: Move,
    d: Dex,
    ctx: GameContext,
    mons: List<Mon>,
    learnsets: Learnsets?,
    version: Int?,
    access: MoveAccess?,
    accessLoading: Boolean,
    learnerInfo: LearnerInfo?,
    onVersion: (Int) -> Unit,
    onOpenMon: (Int) -> Unit,
    onShowInList: () -> Unit,
    links: HowLinks,
) {
    val choices = remember(d, ctx) { d.versionChoices(ctx) }
    val learners = remember(learnsets, m.id, version, mons) {
        if (learnsets == null || version == null) null else Learning.learners(learnsets, m.id, version, mons)
    }
    // El huevo con Bola Luminosa (Placaje Eléctrico de Pichu) va con los demás huevos.
    fun MoveLearner.groups() = learner.methods.map { if (it == LearnMethod.LIGHT_BALL) LearnMethod.EGG else it }.toSet()
    val methods = remember(learners) { LearnMethod.entries.filter { meth -> learners.orEmpty().any { meth in it.groups() } } }
    var method by rememberSaveable(m.id) { mutableStateOf<LearnMethod?>(null) }
    val shownMethod = method?.takeIf { it in methods } ?: methods.firstOrNull()
    val shown = learners.orEmpty().filter { shownMethod != null && shownMethod in it.groups() }.let { list ->
        if (shownMethod == LearnMethod.LEVEL) list.sortedBy { it.learner.levels.minOrNull() ?: 0 } else list
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
    ) {
        item { MoveHeader(m, version) }
        if (learnerInfo != null) {
            item { Spacer(Modifier.height(12.dp)) }
            item { LearnerCard(learnerInfo, onOpenMon) }
        }
        item { Spacer(Modifier.height(12.dp)) }
        item { WhatItDoes(m, d, links) }
        val concepts = m.mechanicKeys.mapNotNull { d.mechanic(it, m.gen) }
        if (concepts.isNotEmpty()) {
            item { Spacer(Modifier.height(12.dp)) }
            item { ConceptsCard(concepts, m.gen, d, links) }
        }
        val gameName = ctx.game?.let { d.games[it]?.n }
        if (gameName != null) {
            item { Spacer(Modifier.height(12.dp)) }
            item { InGameCard(gameName, ctx.game?.let { d.games[it]?.singleUseTms } == true, access, accessLoading, onOpenMon) }
        }
        val spans = spans(m)
        if (spans.size > 1) {
            item { Spacer(Modifier.height(12.dp)) }
            item { ChangesCard(m, spans, d) }
        }
        val elsewhere = m.howElsewhere
        if (elsewhere.isNotEmpty()) {
            item { Spacer(Modifier.height(12.dp)) }
            item { ElsewhereCard(elsewhere, m, d, links) }
        }
        if (m.json.mt.isNotEmpty()) {
            item { Spacer(Modifier.height(12.dp)) }
            item { MachinesCard(m, d) }
        }
        item { Spacer(Modifier.height(12.dp)) }
        item {
            val versionName = version?.let { d.version(it)?.n }
            CardTop(
                "Quién lo aprende",
                subtitle = when {
                    learners == null -> "Cargando…"
                    versionName != null -> "En $versionName · ${learners.size} Pokémon (sin contar eventos)"
                    else -> null
                },
                action = {
                    if (!learners.isNullOrEmpty()) TitleAction("Ver en la lista", onShowInList)
                },
            ) {
                if (choices.size > 1 && version != null) {
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        choices.forEach { v -> Pill(v.n, selected = v.id == version) { onVersion(v.id) } }
                    }
                }
                if (methods.size > 1) {
                    Spacer(Modifier.height(10.dp))
                    Segmented(
                        methods.map { meth -> meth to "${meth.short} ${learners.orEmpty().count { meth in it.groups() }}" },
                        shownMethod,
                        Modifier.fillMaxWidth(),
                    ) { method = it }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
        items(shown, key = { it.mon.id }) { l ->
            MonRow(l.mon, trailing = learnedHow(l, shownMethod, m, version)) { onOpenMon(l.mon.id) }
        }
        item {
            CardBottom(
                when {
                    learners == null -> null
                    learners.isEmpty() -> "Ninguno lo aprende en este juego (salvo en eventos, que aquí no salen)."
                    else -> null
                },
            )
        }
    }
}

/** Lo de la derecha de quien lo aprende: el nivel, la MT... */
private fun learnedHow(l: MoveLearner, method: LearnMethod?, m: Move, version: Int?): String? = when (method) {
    LearnMethod.LEVEL -> l.learner.levels.distinct().joinToString(", ") { "Nv. $it" }
    LearnMethod.MACHINE -> version?.let { m.machine(it) }
    LearnMethod.LIGHT_BALL -> "Bola Luminosa"
    LearnMethod.EGG -> if (LearnMethod.LIGHT_BALL in l.learner.methods) "Bola Luminosa" else null
    else -> null
}

/**
 * Cuándo se puede tener en el juego: lo antes posible por cada forma de
 * aprenderlo (subiendo de nivel, MT/MO, tutor, huevo), con quién y dónde.
 * Tocar una forma abre la ficha de ese Pokémon.
 */
@Composable
private fun InGameCard(gameName: String, singleUseTms: Boolean, access: MoveAccess?, loading: Boolean, onOpenMon: (Int) -> Unit) {
    val best = access?.best
    Section(
        "En $gameName",
        subtitle = when {
            access == null || access.always -> null
            best == null || best.phase == Phase.NONE -> "No se consigue en el juego"
            else -> "Como pronto: ${best.label.replaceFirstChar { it.lowercase() }}"
        },
    ) {
        when {
            access == null -> Text(
                if (loading) "Calculando…" else "",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            access.always -> Text("Lo usa cualquier Pokémon que se quede sin PP.", style = MaterialTheme.typography.bodyMedium)
            access.routes.isEmpty() -> Text(
                "Ningún Pokémon de este juego lo aprende (sin contar eventos ni lo traído de otro juego).",
                style = MaterialTheme.typography.bodyMedium,
            )
            else -> {
                LearnWay.entries.mapNotNull { access.routes[it] }.forEachIndexed { i, r ->
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    RouteRow(r) { onOpenMon(r.mon.id) }
                }
                Spacer(Modifier.height(6.dp))
                val singleTm = singleUseTms && access.routes[LearnWay.MACHINE]?.source?.key?.startsWith("MT") == true
                Text(
                    "Lo antes posible de cada forma: el Pokémon es el primero que se tiene que lo aprenda así; " +
                        "las medallas cuentan también la MT, el tutor o la guardería. Sin eventos ni nada traído de otro juego." +
                        (if (singleTm) " En este juego la MT se gasta al usarla (las MO, no)." else ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RouteRow(r: MoveRoute, onClick: () -> Unit) {
    val title = when (r.way) {
        LearnWay.LEVEL -> "Subiendo de nivel"
        LearnWay.MACHINE -> r.source?.key ?: "MT/MO"
        LearnWay.TUTOR -> "Tutor"
        LearnWay.EGG -> "Huevo"
    }
    val main = when (r.way) {
        LearnWay.LEVEL -> r.mon.displayName + (r.level?.let { if (it <= 1) ", desde que lo tienes" else ", al nivel $it" } ?: ", al cambiar de forma")
        LearnWay.MACHINE, LearnWay.TUTOR -> r.source?.where ?: r.mon.displayName
        LearnWay.EGG -> r.mon.displayName + (r.father?.let { ", con un padre ${it.displayName} que lo sepa" } ?: ", de una madre con la Bola Luminosa")
    }
    val detail = when (r.way) {
        LearnWay.MACHINE, LearnWay.TUTOR -> "Lo aprende ${r.mon.displayName}, entre otros"
        else -> null
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PokeImage(Sprites.icon(r.mon.id, r.mon.gen), Modifier.size(36.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            Text(main, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            detail?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(8.dp))
        AccessTag(r.access)
    }
}

/** Lo que hace falta para explicar cómo lo aprende un Pokémon concreto. */
private class LearnerInfo(
    val mon: Mon,
    /** Sus formas de tenerlo (vacío: no lo aprende; null: aún sin leer). */
    val routes: List<MonRoute>?,
    val breeding: Breeding,
    val dayCare: String?,
    val gameName: String?,
    val versionName: String?,
)

/**
 * Cómo lo aprende el Pokémon elegido en "Lo aprende" (o el de la ficha de la
 * que se viene), explicado (suyo, 0.10.0: "que quede claro cómo lo aprende"):
 * cada forma con lo que hace falta (el nivel, la MT y dónde está, la madre y
 * el padre de la cría y cómo lo sabe él...) y, con juego, cuándo; tocar el
 * padre o la preevolución abre su ficha.
 */
@Composable
private fun LearnerCard(info: LearnerInfo, onOpenMon: (Int) -> Unit) {
    val routes = info.routes
    val mon = info.mon
    val best = routes?.firstOrNull()?.access
    Section(
        "Cómo lo aprende ${mon.displayName}",
        subtitle = when {
            routes == null -> "Cargando…"
            routes.isEmpty() -> "No lo aprende" + (info.versionName?.let { " en $it" } ?: "")
            info.gameName == null -> info.versionName?.let { "En $it" }
            best == null -> "En ${info.gameName}"
            best.obtainable -> "En ${info.gameName} · como pronto: ${best.label.replaceFirstChar { it.lowercase() }}"
            best.phase == Phase.TRADE -> "En ${info.gameName}, solo intercambiando"
            else -> "En ${info.gameName}, solo trayendo algo de otro juego"
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PokeImage(Sprites.icon(mon.id, mon.gen), Modifier.size(40.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    routes == null -> ""
                    routes.isEmpty() -> "Ni subiendo de nivel, ni con MT/MO, tutor o cría, ni antes de evolucionar (sin contar eventos)."
                    routes.size == 1 -> "De una forma:"
                    else -> "De ${routes.size} formas (la que antes se tiene, primero):"
                },
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        routes.orEmpty().forEachIndexed { i, r ->
            Spacer(Modifier.height(8.dp))
            if (i > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(Modifier.height(8.dp))
            }
            val (title, lines) = r.explain(mon, info.breeding, info.dayCare)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                r.access?.let { AccessTag(it) }
            }
            lines.forEach { line ->
                Spacer(Modifier.height(3.dp))
                Text(line, style = MaterialTheme.typography.bodyMedium)
            }
            // Con quién: el padre de la cría o la preevolución (tocar abre su ficha).
            val who = when (r.way) {
                MonLearnWay.EGG -> r.father
                MonLearnWay.PREVO -> r.via
                else -> null
            }
            if (who != null) {
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f))
                        .clickable { onOpenMon(who.id) }
                        .padding(start = 4.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PokeImage(Sprites.icon(who.id, who.gen), Modifier.size(32.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        (if (r.way == MonLearnWay.EGG) "Padre: " else "Antes: ") + who.displayName +
                            (if (r.way == MonLearnWay.EGG && r.fatherHow?.bredMale == true) ", criándolo" else ""),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val whoAccess = if (r.way == MonLearnWay.EGG) r.fatherHow?.access else Access.of(who.availability).takeIf { r.access != null }
                    whoAccess?.let {
                        Spacer(Modifier.width(8.dp))
                        AccessTag(it)
                    }
                }
            }
            // Los demás padres posibles (0.19.2: la ficha decía Cottonee y el plan de cría, Sunkern).
            if (r.way == MonLearnWay.EGG && r.fathers.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "También lo saben:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    r.fathers.forEach { (f, how) ->
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f))
                                .clickable { onOpenMon(f.id) }
                                .padding(start = 2.dp, end = 8.dp, top = 1.dp, bottom = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PokeImage(Sprites.icon(f.id, f.gen), Modifier.size(26.dp))
                            Spacer(Modifier.width(2.dp))
                            Text(
                                f.displayName + when (how.way) {
                                    LearnWay.LEVEL -> how.level?.takeIf { it > 1 }?.let { " · Nv. $it" } ?: ""
                                    LearnWay.MACHINE -> how.source?.key?.let { " · $it" } ?: ""
                                    LearnWay.TUTOR -> " · tutor"
                                    LearnWay.EGG -> " · por cría"
                                },
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Spacer(Modifier.width(6.dp))
                            AccessTag(how.access)
                        }
                    }
                }
            }
        }
    }
}

/** Cuándo, en una etiqueta: las medallas o la fase, en su color. */
@Composable
private fun AccessTag(a: Access) {
    val text = when (a.phase) {
        Phase.PRE -> when (val b = a.badges ?: 0) {
            0 -> "Ya"
            1 -> "1 medalla"
            else -> "$b medallas"
        }
        Phase.POST -> "Post"
        Phase.TRADE -> "Interc."
        Phase.NONE -> "No está"
    }
    SmallTag(text, phaseColor(a.phase))
}

/** Quién es: su tipo y categoría sobre el color del tipo, y sus números en grande. */
@Composable
private fun MoveHeader(m: Move, version: Int?) {
    val color = typeColor(m.type.key)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .background(Brush.linearGradient(listOf(color.copy(alpha = 0.30f), color.copy(alpha = 0.08f)))),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TypeIcon(m.type, 56.dp, Modifier.clip(CircleShape).typeLink(m.type))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TypeBadge(m.type)
                        Spacer(Modifier.width(10.dp))
                        CategoryLabel(m.category)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Desde la Gen ${m.originGen}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        version?.let { m.machine(it) }?.let { mt ->
                            Spacer(Modifier.width(8.dp))
                            SmallTag(mt, MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Tile(
                    "Potencia", numberOrDash(m.power),
                    when {
                        m.fixedDamage != null -> "daño fijo"
                        m.power == null && m.damaging -> "variable"
                        else -> null
                    },
                )
                Tile(
                    "Precisión", m.accuracy?.let { "$it%" } ?: "—",
                    if (m.accuracy == null && m.category != MoveCategory.STATUS) "no falla" else null,
                )
                Tile("PP", numberOrDash(m.pp), m.maxPp?.let { "máx. $it" })
                Tile("Prioridad", priorityText(m.priority).ifEmpty { "0" }, null)
                m.chance?.let { ch -> Tile("Efecto", "${if (m.chanceUpTo) "≤" else ""}$ch%", null) }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Tile(label: String, value: String, note: String?) {
    Column(
        Modifier
            .weight(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleLarge.tabular(), fontWeight = FontWeight.Bold, maxLines = 1)
        Text(
            note ?: " ",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Qué hace: la descripción de los juegos, cómo funciona con todo detalle en
 * la generación del contexto (suyo, 0.8.0: "Quiero toda la información
 * relacionada con su efecto en sus fichas") y sus características.
 */
@Composable
private fun WhatItDoes(m: Move, d: Dex, links: HowLinks) {
    Section("Qué hace") {
        Text(m.description, style = MaterialTheme.typography.bodyLarge)
        m.how?.let { how ->
            Spacer(Modifier.height(14.dp))
            Overline("Cómo funciona · Gen ${m.gen}")
            Spacer(Modifier.height(6.dp))
            // Ordenado (suyo, 0.11.0): la idea, las tablas, los apartados; cifras en negrita y enlaces.
            val blocks = remember(d, m.id, m.gen, how) { HowText.of(d, m.gen).parse(how, m.id) }
            HowView(blocks, d, m.gen, links)
        }
        val features = m.features()
        val target = m.target?.labelIn(m.gen)
        if (features.isNotEmpty() || target != null) {
            Spacer(Modifier.height(14.dp))
            Overline("Características")
            Spacer(Modifier.height(2.dp))
            target?.let { Bullet("A quién: ${it.replaceFirstChar { c -> c.lowercase() }}") }
            features.forEach { Bullet(it) }
        }
    }
}

/** Un rótulo pequeño en versalitas, en el color de la app, encima de un bloque de texto. */
@Composable
private fun Overline(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** Lo que causa o de lo que depende (la parálisis, tocar el suelo...), explicado para esta generación. */
@Composable
private fun ConceptsCard(concepts: List<Pair<String, String>>, gen: Int, d: Dex, links: HowLinks) {
    val how = remember(d, gen) { HowText.of(d, gen) }
    Section("Conceptos", subtitle = "Cómo funcionan en la Gen $gen") {
        concepts.forEachIndexed { i, (name, text) ->
            Spacer(Modifier.height(if (i == 0) 10.dp else 16.dp))
            Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            HowView(remember(how, text) { how.parse(text) }, d, gen, links)
        }
    }
}

/** Cómo funciona en las demás generaciones, por tramos (lo de la del contexto está en "Qué hace"). */
@Composable
private fun ElsewhereCard(notes: List<NoteJson>, m: Move, d: Dex, links: HowLinks) {
    Section("En otras generaciones", subtitle = "Cómo funciona en cada una (en esta, arriba)") {
        notes.forEachIndexed { i, n ->
            Spacer(Modifier.height(if (i == 0) 10.dp else 16.dp))
            SmallTag(n.gens, MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(6.dp))
            // Con los nombres y estados de la última generación del tramo.
            val blocks = remember(d, n) { HowText.of(d, n.to).parse(n.text, m.id) }
            HowView(blocks, d, n.to, links)
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Row(Modifier.padding(vertical = 2.dp)) {
        Text("•", Modifier.width(14.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Un tramo de generaciones con los mismos números. */
private data class MoveSpan(val from: Int, val to: Int, val v: MoveVariantJson) {
    val label: String get() = if (from == to) "Gen $from" else "Gen $from–$to"
    fun key(): List<Any?> = listOf(v.t, v.c, v.p, v.a, v.pp, v.pr, v.ch)
}

/** Sus datos por tramos, juntando los seguidos que son iguales en lo que se enseña. */
private fun spans(m: Move): List<MoveSpan> {
    val out = ArrayList<MoveSpan>()
    for (v in m.json.variants) {
        val last = out.lastOrNull()
        val span = MoveSpan(v.g[0], v.g[1], v)
        if (last != null && last.key() == span.key()) out[out.lastIndex] = last.copy(to = v.g[1]) else out += span
    }
    return out
}

/** Cómo eran sus números en cada tramo de generaciones; lo que cambia, resaltado. */
@Composable
private fun ChangesCard(m: Move, spans: List<MoveSpan>, d: Dex) {
    Section("Cambios entre generaciones", subtitle = "Lo que cambia, resaltado (el resto de la ficha es de la Gen ${m.gen})") {
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        val cell = 40.dp
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            listOf("Tipo", "Cat.", "Pot.", "Prec.", "PP", "Prio.", "Ef.").forEach {
                Text(it, Modifier.width(cell), style = MaterialTheme.typography.labelSmall, color = muted, textAlign = TextAlign.End)
            }
        }
        spans.forEachIndexed { i, span ->
            val prev = spans.getOrNull(i - 1)?.v
            val v = span.v
            val current = m.gen in span.from..span.to
            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    span.label,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                    color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
                Box(Modifier.width(cell), contentAlignment = Alignment.CenterEnd) {
                    val changed = prev != null && prev.t != v.t
                    Box(
                        if (changed) Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(1.5.dp) else Modifier,
                    ) { TypeTag(d.typeOrUnknown(v.t), scale = 0.9f) }
                }
                Box(Modifier.width(cell), contentAlignment = Alignment.CenterEnd) {
                    val changed = prev != null && prev.c != v.c
                    Box(
                        if (changed) Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(1.5.dp) else Modifier,
                    ) { CategoryIcon(MoveCategory.of(v.c), 16.dp) }
                }
                ChangeNum(numberOrDash(v.p), prev != null && prev.p != v.p, cell)
                ChangeNum(numberOrDash(v.a), prev != null && prev.a != v.a, cell)
                ChangeNum(numberOrDash(v.pp), prev != null && prev.pp != v.pp, cell)
                ChangeNum(priorityText(v.pr).ifEmpty { "0" }, prev != null && prev.pr != v.pr, cell)
                ChangeNum(v.ch?.let { "$it%" } ?: "—", prev != null && prev.ch != v.ch, cell)
            }
        }
        if (spans.any { it.v.c == "var" }) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Hasta la Gen 3, la categoría la da el tipo: físicos Normal, Lucha, Volador, Veneno, Tierra, Roca, Bicho, " +
                    "Fantasma y Acero; especiales los demás. Este, según el tipo que tome.",
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
        }
    }
}

@Composable
private fun ChangeNum(text: String, changed: Boolean, width: androidx.compose.ui.unit.Dp) {
    Text(
        text,
        Modifier.width(width),
        style = MaterialTheme.typography.bodyMedium.tabular(),
        fontWeight = if (changed) FontWeight.Bold else FontWeight.Normal,
        color = when {
            changed -> MaterialTheme.colorScheme.primary
            text == "—" -> MaterialTheme.colorScheme.outline
            else -> MaterialTheme.colorScheme.onSurface
        },
        textAlign = TextAlign.End,
    )
}

/** Sus MT y MO en cada juego (hasta la generación del contexto), juntando los que la tienen igual. */
@Composable
private fun MachinesCard(m: Move, d: Dex) {
    val byLabel = d.versions.filter { it.gen <= m.gen }
        .mapNotNull { v -> m.json.mt[v.id]?.let { it to v } }
        .groupBy({ it.first }, { it.second })
    if (byLabel.isEmpty()) return
    Section("MT y MO") {
        byLabel.entries.forEachIndexed { i, (label, versions) ->
            if (i > 0) Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    label,
                    Modifier.width(56.dp),
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(versions.joinToString(", ") { it.n }, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
