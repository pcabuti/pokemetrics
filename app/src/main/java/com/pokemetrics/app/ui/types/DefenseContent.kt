@file:OptIn(ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.types

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.pokemetrics.app.model.Defense
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.Partner
import com.pokemetrics.app.model.PokeType
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.TypeLore
import com.pokemetrics.app.model.timesText
import com.pokemetrics.app.ui.components.FieldLabel
import com.pokemetrics.app.ui.components.PokeImage
import com.pokemetrics.app.ui.components.Section
import com.pokemetrics.app.ui.components.TypeBadge
import com.pokemetrics.app.ui.components.TypeBadges
import com.pokemetrics.app.ui.components.TypeIcon
import com.pokemetrics.app.ui.components.TitleAction
import com.pokemetrics.app.ui.theme.tabular

/**
 * El modo defensa (0.9.0, suyo: "Tienes que añadir el modo defensa también en
 * los tipos"): marcas uno o dos tipos (los de un Pokémon) y dice qué le hace
 * cada tipo de ataque. De Claude: con qué tipo combinarlo, los Pokémon que son
 * así (con la habilidad suya que lo cambia: Levitación, Absorbe Agua...) y lo
 * que cambia en la otra tabla de tipos.
 */
@Composable
internal fun DefenseContent(
    d: Dex,
    gen: Int,
    mons: List<Mon>,
    selected: List<String>,
    padding: PaddingValues,
    onToggle: (String) -> Unit,
    onOpen: (Int) -> Unit,
    onShowInList: (List<String>) -> Unit,
) {
    val types = remember(d, gen) { d.typesIn(gen) }
    // En la Gen 1 no hay Siniestro ni Acero: si estaban marcados, no cuentan.
    val defenders = remember(selected, types) { selected.mapNotNull { k -> types.firstOrNull { it.key == k } } }
    val defense = remember(d, gen, defenders) { Defense(d, gen, defenders) }
    val holders = remember(defense, mons) { defense.pokemon(mons) }

    LazyColumn(
        Modifier
            .padding(padding)
            .fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { DefendersCard(types, defenders) { onToggle(it) } }
        if (defenders.isEmpty()) {
            item { BestSinglesCard(d, gen, types, mons) { onToggle(it) } }
            return@LazyColumn
        }
        item { TakesCard(defense) }
        if (defenders.size == 1) {
            item { PartnersCard(defense.partners(mons)) { onToggle(it) } }
        }
        item { HoldersCard(d, gen, defense, holders, onOpen) { onShowInList(defenders.map { it.key }) } }
        val other = if (gen == 1) 2 else 1
        val otherTypes = d.typesIn(other).map { it.key }.toSet()
        if (defenders.all { it.key in otherTypes }) {
            item { DefenseDiffCard(d, gen, other, defense) }
        }
    }
}

// ---- Tus tipos

@Composable
private fun DefendersCard(types: List<PokeType>, defenders: List<PokeType>, onToggle: (String) -> Unit) {
    Section(
        "Tus tipos",
        subtitle = when (defenders.size) {
            0 -> "Marca uno o dos tipos (los de un Pokémon)"
            1 -> "${defenders[0].name} · marca otro para combinarlo"
            else -> "${defenders[0].name} y ${defenders[1].name} · con un tercero, el primero se quita"
        },
    ) {
        Spacer(Modifier.height(10.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = 6.dp
            val columns = ((maxWidth + gap) / (100.dp + gap)).toInt().coerceIn(2, 6)
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                types.chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        row.forEach { t -> AttackerTile(t, defenders.any { it.key == t.key }, Modifier.weight(1f)) { onToggle(t.key) } }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

// ---- Para empezar: los mejores tipos solos

@Composable
private fun BestSinglesCard(d: Dex, gen: Int, types: List<PokeType>, mons: List<Mon>, onAdd: (String) -> Unit) {
    val ranked = remember(d, gen, mons) {
        types.map { t -> Defense(d, gen, listOf(t)) }.sortedWith(
            compareBy<Defense> { it.weak.size }
                .thenByDescending { it.resisted.size + it.immune.size }
                .thenBy { it.defenders[0].index },
        )
    }
    Section("Para empezar", subtitle = "Los tipos solos, de menos a más debilidades") {
        Spacer(Modifier.height(6.dp))
        ranked.forEachIndexed { i, def ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            val t = def.defenders[0]
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clickable { onAdd(t.key) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TypeIcon(t, 28.dp)
                Spacer(Modifier.width(10.dp))
                Text(t.name, Modifier.width(84.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    countsText(def.weak.size, def.resisted.size, def.immune.size),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
        }
    }
}

private fun countsText(weak: Int, resisted: Int, immune: Int): String = buildString {
    append(if (weak == 1) "1 debilidad" else "$weak debilidades")
    append(" · ")
    append(if (resisted == 1) "1 resistencia" else "$resisted resistencias")
    if (immune > 0) append(" · ").append(if (immune == 1) "1 inmunidad" else "$immune inmunidades")
}

// ---- Qué le hace cada tipo

@Composable
private fun TakesCard(def: Defense) {
    Section("Qué le hace cada tipo", subtitle = "Con la tabla de la Gen ${def.gen}, sin contar habilidades (abajo, las que lo cambian)") {
        Spacer(Modifier.height(10.dp))
        DefenseBar(def)
        Text(
            countsText(def.weak.size, def.resisted.size, def.immune.size),
            Modifier.padding(top = 6.dp, bottom = 12.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MultiplierRows(def.groups, ::defenseLabel) { defenseColor(it) }
    }
}

/** Una franja con un trozo por grupo (débil, normal, resiste, inmune), de su tamaño. */
@Composable
private fun DefenseBar(def: Defense) {
    val parts = listOf(
        200 to def.weak.size,
        100 to def.attackers.size - def.weak.size - def.resisted.size - def.immune.size,
        50 to def.resisted.size,
        0 to def.immune.size,
    ).filter { it.second > 0 }
    val total = parts.sumOf { it.second }.coerceAtLeast(1)
    Row(
        Modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        parts.forEach { (x, n) ->
            Box(
                Modifier
                    .weight(n.toFloat() / total)
                    .fillMaxHeight()
                    .background(defenseColor(x)),
            )
        }
    }
}

// ---- Con qué tipo combinarlo

@Composable
private fun PartnersCard(partners: List<Partner>, onAdd: (String) -> Unit) {
    if (partners.isEmpty()) return
    val top = partners.first()
    val best = partners.takeWhile { it.sameAs(top) }
    Section(
        "Con qué tipo combinarlo",
        subtitle = if (best.size > 1) "Estos ${best.size} dejan menos debilidades (igual de buenos)" else "El que deja menos debilidades",
    ) {
        Spacer(Modifier.height(6.dp))
        best.forEachIndexed { i, p ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            PartnerRow(p, full = true) { onAdd(p.type.key) }
        }
        val others = partners.drop(best.size).take(5)
        if (others.isNotEmpty()) {
            FieldLabel("Después")
            others.forEach { p -> PartnerRow(p, full = false) { onAdd(p.type.key) } }
        }
    }
}

@Composable
private fun PartnerRow(p: Partner, full: Boolean, onAdd: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onAdd)
            .padding(vertical = if (full) 10.dp else 6.dp),
        verticalAlignment = if (full) Alignment.Top else Alignment.CenterVertically,
    ) {
        TypeIcon(p.type, if (full) 40.dp else 28.dp)
        Spacer(Modifier.width(if (full) 12.dp else 10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                p.type.name,
                style = if (full) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                fontWeight = if (full) FontWeight.Bold else FontWeight.SemiBold,
            )
            Text(
                countsText(p.weak, p.resisted, p.immune),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (full) {
                if (p.lost.isNotEmpty()) {
                    Text(
                        "Deja de ser débil a",
                        Modifier.padding(top = 6.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = defenseColor(50),
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        p.lost.forEach { TypeBadge(it, compact = true, link = false) }
                    }
                }
                if (p.gained.isNotEmpty()) {
                    Text(
                        "Nuevas debilidades",
                        Modifier.padding(top = 6.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = defenseColor(200),
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        p.gained.forEach { TypeBadge(it, compact = true, link = false) }
                    }
                }
            }
            Text(
                when (p.pokemon) {
                    0 -> "Ningún Pokémon es así"
                    1 -> "1 Pokémon es así"
                    else -> "${p.pokemon} Pokémon son así"
                },
                Modifier.padding(top = if (full) 4.dp else 0.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        if (full) AddButton(onAdd)
    }
}

// ---- Los Pokémon que son así

@Composable
private fun HoldersCard(
    d: Dex,
    gen: Int,
    def: Defense,
    holders: List<Mon>,
    onOpen: (Int) -> Unit,
    onShowInList: () -> Unit,
) {
    var all by rememberSaveable(def.defenders.map { it.key }.joinToString()) { mutableStateOf(false) }
    Section(
        "Pokémon así",
        subtitle = when (holders.size) {
            0 -> "Ninguno de la Gen $gen tiene justo estos tipos"
            1 -> "1 de la Gen $gen; abajo, la habilidad que lo cambia, si la tiene"
            else -> "${holders.size} de la Gen $gen; con cada uno, la habilidad que lo cambia, si la tiene"
        },
        action = { if (holders.isNotEmpty()) TitleAction("Ver en la lista", onShowInList) },
    ) {
        if (holders.isEmpty()) return@Section
        Spacer(Modifier.height(6.dp))
        val shown = if (all) holders else holders.take(HOLDERS_SHORT)
        shown.forEach { m -> HolderRow(d, gen, def, m) { onOpen(m.id) } }
        if (holders.size > HOLDERS_SHORT) {
            TextButton(onClick = { all = !all }) { Text(if (all) "Ver menos" else "Ver los ${holders.size}") }
        }
    }
}

private const val HOLDERS_SHORT = 8

/** Un Pokémon y, debajo, lo que cambian sus habilidades de lo que le hacen ("Levitación · Tierra ×0"). */
@Composable
private fun HolderRow(d: Dex, gen: Int, def: Defense, m: Mon, onClick: () -> Unit) {
    val changes = m.abilities.mapNotNull { a ->
        val key = d.ability(a.id)?.k ?: return@mapNotNull null
        val effects = TypeLore.defensive(key, gen)
        if (effects.isEmpty()) return@mapNotNull null
        val what = effects.joinToString(" · ") { e ->
            if (e.type.isEmpty()) e.text.trimEnd('.')
            else {
                val type = d.typeOrUnknown(e.type)
                val now = def.times[e.type] ?: 100
                val after = (now * (e.factor ?: 1.0)).toInt()
                "${type.name} ${timesText(after)} (en vez de ${timesText(now)})"
            }
        }
        "${a.name}${if (a.hidden) " (oculta)" else ""}: $what"
    }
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.displayName, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Spacer(Modifier.width(8.dp))
                TypeBadges(m.types, compact = true, link = false)
            }
            changes.forEach { c ->
                Text(
                    c,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Text(
            "${m.total}",
            Modifier.padding(start = 8.dp),
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---- En la otra tabla

@Composable
private fun DefenseDiffCard(d: Dex, gen: Int, other: Int, def: Defense) {
    val there = remember(d, other, def) {
        Defense(d, other, def.defenders.map { k -> d.typesIn(other).first { it.key == k.key } })
    }
    val common = def.attackers.filter { a -> there.times.containsKey(a.key) }
    val diffs = common.filter { def.times[it.key] != there.times[it.key] }
    Section("En otras generaciones", subtitle = "Lo que cambia con la tabla de la ${chartName(other)}") {
        Spacer(Modifier.height(6.dp))
        if (diffs.isEmpty()) {
            Text("Nada: le afectan igual los tipos de las dos tablas.", style = MaterialTheme.typography.bodyMedium)
        }
        diffs.forEach { a ->
            DiffRow(
                com.pokemetrics.app.model.ChartDiff(a, def.times.getValue(a.key), there.times.getValue(a.key)),
                chartName(other),
            ) { defenseColor(it) }
        }
        val missing = (if (gen == 1) there.attackers else def.attackers).filter { a -> d.typesIn(1).none { it.key == a.key } }
        if (missing.isNotEmpty()) {
            Text(
                "Acero y Siniestro no existen en la Gen 1.",
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
