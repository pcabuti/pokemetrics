@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.types

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.Coverage
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.Hit
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.PokeType
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.Suggestion
import com.pokemetrics.app.model.best
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.hitColor
import com.pokemetrics.app.ui.components.hitLabel
import com.pokemetrics.app.ui.components.FieldLabel
import com.pokemetrics.app.ui.components.PokeImage
import com.pokemetrics.app.ui.components.Section
import com.pokemetrics.app.ui.components.TypeBadge
import com.pokemetrics.app.ui.components.TypeBadges
import com.pokemetrics.app.ui.components.TypeIcon
import com.pokemetrics.app.ui.components.Segmented
import com.pokemetrics.app.ui.components.typeLink
import com.pokemetrics.app.ui.list.ContextSheet
import com.pokemetrics.app.ui.theme.onTypeColor
import com.pokemetrics.app.ui.theme.tabular
import com.pokemetrics.app.ui.theme.typeColor

/**
 * La calculadora de tipos, en dos modos (arriba, para cambiar):
 * - Cobertura: marcas los tipos de tus ataques y dice a qué le das
 *   superefectivo, normal, poco o nada (contra cada tipo y contra los Pokémon
 *   de verdad, con sus dos tipos), quién te para y qué tipo te conviene añadir.
 * - Defensa (0.9.0, suyo): marcas uno o dos tipos y dice qué le hace cada tipo
 *   de ataque, con qué tipo combinarlo, qué Pokémon son así (y qué habilidad
 *   suya lo cambia) y cómo era en la otra tabla de tipos ([DefenseContent]).
 */
@Composable
fun TypesScreen(vm: DexViewModel, onOpen: (Int) -> Unit, onShowInList: (List<String>) -> Unit) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val selected by vm.coverage.collectAsStateWithLifecycle()
    val defense by vm.defense.collectAsStateWithLifecycle()
    val defenseMode by vm.defenseMode.collectAsStateWithLifecycle()
    var showContext by remember { mutableStateOf(false) }
    val d = dex

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = d != null) { showContext = true }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        ) {
                            Text("Tipos", style = MaterialTheme.typography.titleLarge)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (d != null) "Calculadora de tipos · tabla de la Gen ${ctx.effectiveGen(d)}" else "Calculadora de tipos",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(
                                    Icons.Filled.ArrowDropDown,
                                    contentDescription = "Cambiar de generación",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    actions = {
                        if (!defenseMode && selected.isNotEmpty()) TextButton(onClick = { vm.setCoverage(emptySet()) }) { Text("Borrar") }
                        if (defenseMode && defense.isNotEmpty()) TextButton(onClick = { vm.setDefense(emptyList()) }) { Text("Borrar") }
                    },
                )
                Segmented(
                    listOf(false to "Cobertura", true to "Defensa"),
                    defenseMode,
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
                ) { vm.setDefenseMode(it) }
            }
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
        if (defenseMode) {
            DefenseContent(
                d = d,
                gen = gen,
                mons = mons,
                selected = defense,
                padding = padding,
                onToggle = vm::toggleDefense,
                onOpen = onOpen,
                onShowInList = onShowInList,
            )
            return@Scaffold
        }
        // En la Gen 1 no hay Siniestro ni Acero: si estaban marcados, no cuentan.
        val attackers = remember(selected, gen) { selected.filter { k -> d.typesIn(gen).any { it.key == k } }.toSet() }
        val species = remember(mons) { mons.filter { !it.isForm } }
        val coverage = remember(d, gen, attackers) { Coverage(d, gen, attackers) }
        val suggestions = remember(coverage, species) { coverage.suggestions(species) }

        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                AttackersCard(coverage.types, attackers) { k ->
                    vm.setCoverage(if (k in selected) selected - k else selected + k)
                }
            }
            if (attackers.isNotEmpty()) {
                item { AgainstTypesCard(coverage) }
            }
            item {
                NextTypeCard(suggestions, empty = attackers.isEmpty()) { k -> vm.setCoverage(selected + k) }
            }
            if (attackers.isNotEmpty()) {
                item { AgainstPokemonCard(d, gen, coverage, species, onOpen) }
            }
        }
    }

    if (showContext && d != null) {
        ContextSheet(dex = d, ctx = ctx, onChange = vm::setContext, onDismiss = { showContext = false })
    }
}


private fun times(x: Int): String = when (x) {
    0 -> "×0"
    25 -> "×¼"
    50 -> "×½"
    100 -> "×1"
    200 -> "×2"
    400 -> "×4"
    else -> "×${x / 100.0}"
}

// ---- Tus ataques

/** Los tipos de tus ataques: una rejilla con todos; los marcados, en su color. */
@Composable
private fun AttackersCard(types: List<PokeType>, attackers: Set<String>, onToggle: (String) -> Unit) {
    Section(
        "Tus ataques",
        subtitle = if (attackers.isEmpty()) "Marca los tipos de tus movimientos" else
            "${attackers.size} ${if (attackers.size == 1) "tipo" else "tipos"} · toca otra vez para quitarlo",
    ) {
        Spacer(Modifier.height(10.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = 6.dp
            // Casillas de 100 dp como mínimo: "Eléctrico" o "Fantasma" caben enteros.
            val columns = ((maxWidth + gap) / (100.dp + gap)).toInt().coerceIn(2, 6)
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                types.chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        row.forEach { t -> AttackerTile(t, t.key in attackers, Modifier.weight(1f)) { onToggle(t.key) } }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AttackerTile(type: PokeType, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .height(40.dp)
            .clip(shape)
            .background(if (on) typeColor(type.key) else MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TypeIcon(type, 24.dp)
        Spacer(Modifier.width(5.dp))
        Text(
            type.name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
            color = if (on) onTypeColor(type.key) else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---- Contra cada tipo

/** Una franja con un trozo por grupo, de su tamaño: la cobertura de un vistazo. */
@Composable
internal fun ShareBar(parts: List<Pair<Hit, Int>>, modifier: Modifier = Modifier) {
    val total = parts.sumOf { it.second }.coerceAtLeast(1)
    Row(
        modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        parts.filter { it.second > 0 }.forEach { (hit, n) ->
            Box(
                Modifier
                    .weight(n.toFloat() / total)
                    .fillMaxHeight()
                    .background(hitColor(hit)),
            )
        }
    }
}

@Composable
private fun AgainstTypesCard(c: Coverage) {
    Section("Contra cada tipo", subtitle = "Lo mejor de tus ataques contra un Pokémon de ese tipo") {
        Spacer(Modifier.height(10.dp))
        ShareBar(Hit.entries.map { it to c.groups.getValue(it).size })
        Hit.entries.forEach { hit ->
            val types = c.groups.getValue(hit)
            if (types.isEmpty()) return@forEach
            Row(Modifier.padding(top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(hitColor(hit)),
                )
                Spacer(Modifier.width(8.dp))
                Text(hitLabel(hit), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Text(
                    "${types.size}",
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                types.forEach { t ->
                    // Con más de un ataque, el superefectivo dice con cuál (o cuáles).
                    val by = if (hit == Hit.SUPER && c.attackers.size > 1) c.bestAttackers(t) else emptyList()
                    when {
                        by.isNotEmpty() -> CoveredBy(t, by)
                        // Lo normal es lo menos interesante: en discreto, para que no tape lo demás.
                        hit == Hit.NEUTRAL -> SoftTypeBadge(t)
                        else -> TypeBadge(t)
                    }
                }
            }
        }
        if (c.groups.getValue(Hit.RESISTED).isEmpty() && c.groups.getValue(Hit.IMMUNE).isEmpty()) {
            Text(
                "Ningún tipo te resiste.",
                Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = hitColor(Hit.SUPER),
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** Un tipo en discreto: su icono y el nombre, sin su color de fondo. */
@Composable
internal fun SoftTypeBadge(type: PokeType) {
    Row(
        Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .typeLink(type)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = 2.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TypeIcon(type, 24.dp)
        Spacer(Modifier.width(5.dp))
        Text(
            type.name,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** Un tipo y, a su derecha, los iconos de los tuyos que le dan superefectivo. */
@Composable
private fun CoveredBy(type: PokeType, by: List<PokeType>) {
    Row(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TypeBadge(type)
        Spacer(Modifier.width(5.dp))
        Row(horizontalArrangement = Arrangement.spacedBy((-5).dp)) {
            by.forEach { a ->
                Box(
                    Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow),
                    contentAlignment = Alignment.Center,
                ) { TypeIcon(a, 17.dp) }
            }
        }
    }
}

// ---- Qué tipo añadir

@Composable
private fun NextTypeCard(suggestions: List<Suggestion>, empty: Boolean, onAdd: (String) -> Unit) {
    val best = suggestions.best()
    Section(
        if (empty) "Para empezar" else "Qué tipo añadir",
        subtitle = when {
            suggestions.isEmpty() -> null
            empty && best.size > 1 -> "Los ${best.size} tipos que más cubren solos (igual de buenos)"
            empty -> "El tipo que más cubre solo"
            best.size > 1 -> "Estos ${best.size} mejoran igual tu cobertura"
            else -> "El que más mejora tu cobertura"
        },
    ) {
        if (suggestions.isEmpty()) {
            Text("Ya tienes todos los tipos.", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
            return@Section
        }
        val top = best.first()
        if (!empty && top.newSuper.isEmpty() && top.unblocked.isEmpty()) {
            Text(
                "Ningún tipo añade superefectivos ni quita resistencias: lo que sigue solo suma Pokémon.",
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        best.forEachIndexed { i, s ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            BestSuggestion(s) { onAdd(s.type.key) }
        }
        val others = suggestions.drop(best.size).take(5)
        if (others.isNotEmpty()) {
            FieldLabel("Después")
            others.forEach { s -> OtherSuggestion(s) { onAdd(s.type.key) } }
        }
    }
}

private fun gainText(s: Suggestion): String = buildString {
    append(if (s.newSuper.isEmpty()) "Ningún superefectivo nuevo" else "+${s.newSuper.size} superefectivo")
    append(" · ")
    append(
        when (s.blockedAfter) {
            0 -> "nadie te resiste"
            1 -> "1 tipo te resiste"
            else -> "${s.blockedAfter} tipos te resisten"
        },
    )
}

@Composable
internal fun AddButton(onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Add,
            contentDescription = "Añadir",
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

/** Una de las mejores: el tipo, lo que gana y a qué tipos pasa a darles superefectivo. */
@Composable
private fun BestSuggestion(s: Suggestion, onAdd: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onAdd)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        TypeIcon(s.type, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.type.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                gainText(s),
                style = MaterialTheme.typography.bodySmall,
                color = if (s.newSuper.isNotEmpty()) hitColor(Hit.SUPER) else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
            )
            if (s.newSuper.isNotEmpty()) {
                FlowRow(
                    Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    s.newSuper.forEach { TypeBadge(it, compact = true, link = false) }
                }
            }
            if (s.unblocked.isNotEmpty()) {
                Text(
                    "Deja de resistirte: " + s.unblocked.joinToString(", ") { it.name },
                    Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "Superefectivo contra ${s.pokemonSuper} Pokémon",
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        AddButton(onAdd)
    }
}

/** Las siguientes, en una línea. */
@Composable
private fun OtherSuggestion(s: Suggestion, onAdd: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clickable(onClick = onAdd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TypeIcon(s.type, 28.dp)
        Spacer(Modifier.width(10.dp))
        Text(s.type.name, Modifier.width(84.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Text(
            gainText(s),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
        )
        Icon(
            Icons.Filled.Add,
            contentDescription = "Añadir",
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---- Contra los Pokémon

@Composable
private fun AgainstPokemonCard(d: Dex, gen: Int, c: Coverage, species: List<Mon>, onOpen: (Int) -> Unit) {
    val counts = remember(c, species) { c.pokemon(species) }
    val walls = remember(c, species) { c.walls(species) }
    var all by rememberSaveable(c.attackers) { mutableStateOf(false) }
    Section(
        "Contra los Pokémon",
        subtitle = "Los ${species.size} de la Gen $gen, con sus dos tipos (sin contar habilidades como Levitación)",
    ) {
        Spacer(Modifier.height(10.dp))
        ShareBar(Hit.entries.map { it to counts.getValue(it) })
        Spacer(Modifier.height(8.dp))
        Hit.entries.forEach { hit ->
            val n = counts.getValue(hit)
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(hitColor(hit)),
                )
                Spacer(Modifier.width(8.dp))
                Text(hitLabel(hit), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(
                    "$n",
                    Modifier.width(48.dp),
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End,
                )
                Text(
                    percentText(n, species.size),
                    Modifier.width(52.dp),
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                )
            }
        }
        if (walls.isEmpty()) {
            Text(
                "Les llegas a todos, al menos normal.",
                Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = hitColor(Hit.SUPER),
                fontWeight = FontWeight.SemiBold,
            )
        } else {
            FieldLabel(
                "Te paran · ${walls.size}",
                hint = "Ni normal les llega: lo mejor que tienes les hace poco o nada. Los más fuertes, primero.",
            )
            val shown = if (all) walls else walls.take(WALLS_SHORT)
            shown.forEach { m -> WallRow(m, c.against(m.types)) { onOpen(m.id) } }
            if (walls.size > WALLS_SHORT) {
                TextButton(onClick = { all = !all }) { Text(if (all) "Ver menos" else "Ver los ${walls.size}") }
            }
        }
    }
}

private const val WALLS_SHORT = 8

/** "44 %"; si son pocos pero alguno, "<1 %" (un "0 %" haría pensar que no hay ninguno). */
internal fun percentText(n: Int, total: Int): String {
    if (n == 0) return "0 %"
    val p = n * 100f / total.coerceAtLeast(1)
    return if (p < 1f) "<1 %" else "${kotlin.math.round(p).toInt()} %"
}

@Composable
private fun WallRow(m: Mon, x: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PokeImage(Sprites.icon(m.id, m.gen), Modifier.size(36.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(m.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            TypeBadges(m.types, compact = true, link = false)
        }
        Text(
            times(x),
            style = MaterialTheme.typography.titleMedium.tabular(),
            fontWeight = FontWeight.Bold,
            color = hitColor(Hit.of(x)),
        )
    }
}
