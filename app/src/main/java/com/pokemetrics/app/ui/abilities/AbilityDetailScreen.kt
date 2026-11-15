@file:OptIn(ExperimentalMaterial3Api::class)

package com.pokemetrics.app.ui.abilities

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.data.AbilityJson
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.HowText
import com.pokemetrics.app.model.Learning
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.CardBottom
import com.pokemetrics.app.ui.components.CardTop
import com.pokemetrics.app.ui.components.MonRow
import com.pokemetrics.app.ui.components.Section
import com.pokemetrics.app.ui.components.SmallTag
import com.pokemetrics.app.ui.components.TitleAction
import com.pokemetrics.app.ui.moves.HowLinks
import com.pokemetrics.app.ui.moves.HowView
import com.pokemetrics.app.ui.theme.tabular

/**
 * La ficha de una habilidad: la descripción de los juegos, cómo funciona con
 * todo detalle en la generación del contexto (0.15.0), lo que hace fuera de
 * combate, los conceptos (estados, tocar el suelo), cómo funciona en las demás
 * generaciones y quién la tiene en el contexto, primero como habilidad normal
 * y luego como oculta.
 */
@Composable
fun AbilityDetailScreen(
    vm: DexViewModel,
    id: Int,
    onBack: () -> Unit,
    onOpenMon: (Int) -> Unit,
    onShowInList: (Int) -> Unit,
    links: HowLinks = HowLinks(),
) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val d = dex
    val ids = remember(id) {
        val list = vm.abilityResults.value.map { it.id }
        if (id in list) list else listOf(id)
    }
    val pager = rememberPagerState(initialPage = ids.indexOf(id).coerceAtLeast(0)) { ids.size }
    val currentId = ids[pager.currentPage.coerceIn(0, ids.lastIndex)]
    LaunchedEffect(currentId) { vm.openedAbility(currentId) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(d?.abilityName(currentId) ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (ids.size > 1) {
                            Text(
                                "${pager.currentPage + 1} de ${ids.size} · desliza para pasar",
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
        val gen = ctx.effectiveGen(d)
        HorizontalPager(
            state = pager,
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            beyondViewportPageCount = 1,
            key = { ids[it] },
        ) { page ->
            val a = d.ability(ids[page])
            if (a == null || a.g > gen) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Esta habilidad no existe en ${ctx.label(d)}: llegó en la Gen ${a?.g ?: "?"}.",
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                AbilityPage(a, gen, d, mons, links, onOpenMon) { onShowInList(a.id) }
            }
        }
    }
}

@Composable
private fun AbilityPage(
    a: AbilityJson,
    gen: Int,
    d: Dex,
    mons: List<Mon>,
    links: HowLinks,
    onOpenMon: (Int) -> Unit,
    onShowInList: () -> Unit,
) {
    val holders = remember(a.id, mons) { Learning.holders(a.id, mons) }
    val normal = holders.filter { !it.hidden }
    val hidden = holders.filter { it.hidden }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
    ) {
        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Psychology,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.n, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Desde la Gen ${a.g}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(a.d, style = MaterialTheme.typography.bodyLarge)
                if (gen < 5) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Es la descripción de los juegos de la Gen 5; cómo funciona en la Gen $gen, aquí debajo.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // Con todo detalle (suyo, 0.15.0: "Asegúrate que todos los números salen... Todo lo que hacen realmente").
                a.howIn(gen)?.let { how ->
                    Spacer(Modifier.height(14.dp))
                    Overline("Cómo funciona · Gen $gen")
                    Spacer(Modifier.height(6.dp))
                    val blocks = remember(d, a.id, gen, how) { HowText.of(d, gen).parse(how) }
                    HowView(blocks, d, gen, links)
                }
            }
        }
        a.fieldIn(gen)?.let { field ->
            item { Spacer(Modifier.height(12.dp)) }
            item {
                Section("Fuera de combate", subtitle = "En la Gen $gen") {
                    HowView(remember(d, gen, field) { HowText.of(d, gen).parse(field) }, d, gen, links)
                }
            }
        }
        val concepts = a.mechanics.filter { (_, since) -> since <= gen }.keys.mapNotNull { d.mechanic(it, gen) }
        if (concepts.isNotEmpty()) {
            item { Spacer(Modifier.height(12.dp)) }
            item {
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
        }
        val elsewhere = a.how.filter { gen !in it }
        if (elsewhere.isNotEmpty()) {
            item { Spacer(Modifier.height(12.dp)) }
            item {
                Section("En otras generaciones", subtitle = "Cómo funciona en cada una (en esta, arriba)") {
                    elsewhere.forEachIndexed { i, n ->
                        Spacer(Modifier.height(if (i == 0) 10.dp else 16.dp))
                        SmallTag(n.gens, MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(6.dp))
                        // Con los nombres y estados de la última generación del tramo.
                        HowView(remember(d, n) { HowText.of(d, n.to).parse(n.text) }, d, n.to, links)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
        item {
            CardTop(
                "Quién la tiene",
                subtitle = "${normal.size} como habilidad normal" + if (gen >= 5) " · ${hidden.size} como oculta" else "",
                action = { if (holders.isNotEmpty()) TitleAction("Ver en la lista", onShowInList) },
            )
        }
        items(normal, key = { "n" + it.mon.id }) { h -> MonRow(h.mon, trailing = null) { onOpenMon(h.mon.id) } }
        if (hidden.isNotEmpty()) {
            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                ) {
                    Text(
                        "Como habilidad oculta",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            items(hidden, key = { "h" + it.mon.id }) { h -> MonRow(h.mon, trailing = "oculta") { onOpenMon(h.mon.id) } }
        }
        item { CardBottom(if (holders.isEmpty()) "Ningún Pokémon la tiene en este contexto." else null) }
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
