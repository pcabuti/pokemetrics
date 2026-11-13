@file:OptIn(ExperimentalMaterial3Api::class)

package com.pokemetrics.app.ui.types

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.MoveCategory
import com.pokemetrics.app.model.TypeFacts
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.Section
import com.pokemetrics.app.ui.components.TypeIcon
import com.pokemetrics.app.ui.components.TitleAction
import com.pokemetrics.app.ui.theme.tabular
import com.pokemetrics.app.ui.theme.typeColor

/**
 * La página de un tipo (0.9.0, suyo: "si le doy a un tipo me tiene que llevar
 * a una página del tipo. Sus debilidades, fortalezas, etc."), en la generación
 * del contexto: a qué le da y qué le da, lo que lo hace distinto (clima,
 * estados, tocar el suelo, la categoría hasta la Gen 3...), las habilidades que
 * tienen que ver, lo que cambia en la otra tabla de tipos y cuántos Pokémon y
 * movimientos hay de él (con "Ver en la lista").
 */
@Composable
fun TypeScreen(
    vm: DexViewModel,
    key: String,
    onBack: () -> Unit,
    onOpenAbility: (Int) -> Unit,
    onShowPokemon: (String) -> Unit,
    onShowMoves: (String) -> Unit,
    onDefense: (String) -> Unit,
) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val d = dex
    val type = d?.typeOrUnknown(key)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(type?.name ?: "") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver") }
                },
            )
        },
    ) { padding ->
        if (d == null || type == null || type.index < 0 || mons.isEmpty()) {
            Box(
                Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            return@Scaffold
        }
        val gen = ctx.effectiveGen(d)
        val facts = remember(d, gen, key) { TypeFacts(d, gen, type) }
        val species = remember(mons) { mons.filter { !it.isForm } }
        val pure = species.count { m -> m.types.size == 1 && m.types[0].key == key }
        val mixed = species.count { m -> m.types.size == 2 && m.types.any { it.key == key } }
        val moves = remember(d, gen, key) { d.movesIn(gen).filter { it.type.key == key } }

        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Header(facts, pure + mixed, moves.size) }
            if (!facts.exists) {
                item {
                    Section("No existe en la Gen $gen") {
                        Text(
                            "${type.name} llegó en la Gen 2 (Oro y Plata). Cambia de generación arriba, en la lista, para verlo.",
                            Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                return@LazyColumn
            }
            item {
                Section("Al atacar", subtitle = "Lo que hacen sus ataques a cada tipo") {
                    Spacer(Modifier.height(10.dp))
                    MultiplierRows(facts.attack, ::attackLabel) { attackColor(it) }
                }
            }
            item {
                Section(
                    "Al defender",
                    subtitle = "Lo que le hace cada tipo a un Pokémon de solo este tipo",
                    action = { TitleAction("Combinarlo") { onDefense(key) } },
                ) {
                    Spacer(Modifier.height(10.dp))
                    MultiplierRows(facts.defense.groups, ::defenseLabel) { defenseColor(it) }
                }
            }
            if (facts.notes.isNotEmpty()) {
                item {
                    Section("Lo que lo hace distinto", subtitle = "En la Gen $gen") {
                        Spacer(Modifier.height(4.dp))
                        facts.notes.forEach { Bullet(it) }
                    }
                }
            }
            if (facts.abilities.isNotEmpty()) {
                item {
                    Section("Habilidades", subtitle = "Las que tienen que ver con este tipo (toca una para verla)") {
                        Spacer(Modifier.height(4.dp))
                        facts.abilities.forEachIndexed { i, ta ->
                            val a = d.abilitiesIn(gen).firstOrNull { it.k == ta.ability } ?: return@forEachIndexed
                            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onOpenAbility(a.id) }
                                    .padding(vertical = 8.dp),
                            ) {
                                Text(a.n, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                Text(ta.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            item { OtherChartCard(facts) }
            item { InDexCard(gen, pure, mixed, moves, { onShowPokemon(key) }, { onShowMoves(key) }) }
        }
    }
}

/** Su icono en grande sobre su color, el nombre y cuántos hay de él. */
@Composable
private fun Header(facts: TypeFacts, pokemon: Int, moves: Int) {
    val color = typeColor(facts.type.key)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .background(Brush.linearGradient(listOf(color.copy(alpha = 0.35f), color.copy(alpha = 0.08f)))),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            TypeIcon(facts.type, 64.dp)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(facts.type.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Tipo · tabla de la Gen ${facts.gen}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (facts.exists) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "$pokemon Pokémon · $moves movimientos",
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Row(Modifier.padding(vertical = 4.dp)) {
        Text("•", Modifier.padding(end = 8.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Lo que cambia con la otra tabla de tipos (la de la Gen 1, o la de la 2–5 si se mira la 1). */
@Composable
private fun OtherChartCard(facts: TypeFacts) {
    val other = chartName(facts.otherGen)
    Section("En otras generaciones", subtitle = "Lo que cambia con la tabla de la $other") {
        Spacer(Modifier.height(6.dp))
        if (!facts.inOther) {
            Text(
                "No existe en la Gen 1: llegó en la Gen 2.",
                style = MaterialTheme.typography.bodyMedium,
            )
            return@Section
        }
        if (facts.attackDiffs.isEmpty() && facts.defenseDiffs.isEmpty()) {
            Text("Nada: es igual en las dos tablas.", style = MaterialTheme.typography.bodyMedium)
        }
        if (facts.attackDiffs.isNotEmpty()) {
            Text("Al atacar", Modifier.padding(top = 6.dp, bottom = 2.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            facts.attackDiffs.forEach { DiffRow(it, other) { x -> attackColor(x) } }
        }
        if (facts.defenseDiffs.isNotEmpty()) {
            Text("Al defender", Modifier.padding(top = 10.dp, bottom = 2.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            facts.defenseDiffs.forEach { DiffRow(it, other) { x -> defenseColor(x) } }
        }
        Text(
            if (facts.gen == 1) "Además, desde la Gen 2 están Acero y Siniestro." else "Además, en la Gen 1 no había Acero ni Siniestro.",
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Cuántos Pokémon y movimientos hay de este tipo, con un botón para verlos en su lista. */
@Composable
private fun InDexCard(
    gen: Int,
    pure: Int,
    mixed: Int,
    moves: List<com.pokemetrics.app.model.Move>,
    onShowPokemon: () -> Unit,
    onShowMoves: () -> Unit,
) {
    Section("En la Pokédex", subtitle = "De la Gen $gen (sin contar formas)") {
        Spacer(Modifier.height(6.dp))
        CountRow("Pokémon", "${pure + mixed}", "$pure solo de este tipo · $mixed con otro", onShowPokemon)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        val byCat = MoveCategory.entries.mapNotNull { c ->
            val n = moves.count { it.category == c }
            if (n == 0) null else "$n ${c.label.lowercase()}"
        }
        CountRow("Movimientos", "${moves.size}", byCat.joinToString(" · "), onShowMoves)
    }
}

@Composable
private fun CountRow(title: String, count: String, detail: String, onShow: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                Text(count, style = MaterialTheme.typography.bodyLarge.tabular(), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            if (detail.isNotEmpty()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TextButton(onClick = onShow) { Text("Ver en la lista") }
    }
}
