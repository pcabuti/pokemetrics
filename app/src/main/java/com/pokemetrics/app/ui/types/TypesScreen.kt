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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.Coverage
import com.pokemetrics.app.model.CoverageScope
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.Hit
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.PokeType
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.Suggestion
import com.pokemetrics.app.model.TextSearch
import com.pokemetrics.app.model.TypeCombo
import com.pokemetrics.app.model.TypedAttack
import com.pokemetrics.app.model.best
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.hitColor
import com.pokemetrics.app.ui.components.hitLabel
import com.pokemetrics.app.ui.components.FieldLabel
import com.pokemetrics.app.ui.components.Pill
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
    val excluded by vm.coverageOut.collectAsStateWithLifecycle()
    val monId by vm.coverageMon.collectAsStateWithLifecycle()
    val inGame by vm.coverageInGame.collectAsStateWithLifecycle()
    val hiddenPower by vm.coverageHiddenPower.collectAsStateWithLifecycle()
    val attacks by vm.coverageAttacks.collectAsStateWithLifecycle()
    val scope by vm.coverageScope.collectAsStateWithLifecycle()
    val allCombos by vm.coverageAllCombos.collectAsStateWithLifecycle()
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
                        if (!defenseMode && (selected.isNotEmpty() || excluded.isNotEmpty())) {
                            TextButton(onClick = { vm.clearCoverage() }) { Text("Borrar") }
                        }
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
        // Con un Pokémon elegido (y en el contexto), solo los tipos con los que puede hacer daño.
        val mon = remember(mons, monId) { monId?.let { id -> mons.firstOrNull { it.id == id } } }
        val usable: Map<String, List<TypedAttack>>? = if (mon != null) attacks else null
        // En la Gen 1 no hay Siniestro ni Acero: si estaban marcados, no cuentan.
        val attackers = remember(selected, gen, usable) {
            selected.filter { k -> d.typesIn(gen).any { it.key == k } && (usable == null || k in usable) }.toSet()
        }
        val species = remember(mons) { mons.filter { !it.isForm } }
        val coverage = remember(d, gen, attackers) { Coverage(d, gen, attackers) }
        // Las combinaciones (0.12.0): las de los Pokémon del contexto, o todas las posibles.
        val comboCounts = remember(species) { TypeCombo.counts(species) }
        val combos = remember(d, gen, species, allCombos) {
            if (allCombos) {
                TypeCombo.all(d, gen)
            } else {
                species.map { TypeCombo.of(it.types) }.distinctBy { it.key }
                    .sortedWith(compareBy<TypeCombo>({ it.types.size }, { it.types[0].index }, { it.types.getOrNull(1)?.index ?: -1 }))
            }
        }
        val suggestions = remember(coverage, species, usable, excluded, scope, combos) {
            coverage.suggestions(
                species,
                allowed = usable?.keys,
                excluded = excluded,
                combos = if (scope == CoverageScope.COMBOS) combos else null,
            )
        }
        val openCombo: (TypeCombo) -> Unit = { c ->
            vm.setDefense(c.types.map { it.key })
            vm.setDefenseMode(true)
        }

        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                CoverageMonCard(
                    mons = mons,
                    mon = mon,
                    missingName = monId?.takeIf { mon == null }?.let { id -> d.byId[id]?.n },
                    gameName = ctx.game?.let { d.games[it]?.n },
                    types = coverage.types,
                    attacks = usable,
                    inGame = inGame,
                    hiddenPower = hiddenPower,
                    onPick = vm::setCoverageMon,
                    onInGame = vm::setCoverageInGame,
                    onHiddenPower = vm::setCoverageHiddenPower,
                    onOpen = onOpen,
                )
            }
            item {
                AttackersCard(coverage.types, attackers, excluded, usable, mon) { k -> vm.cycleCoverage(k) }
            }
            if (attackers.isNotEmpty()) {
                item {
                    val switch: @Composable () -> Unit = { ScopeSwitch(scope, vm::setCoverageScope) }
                    if (scope == CoverageScope.TYPES) {
                        AgainstTypesCard(coverage, switch)
                    } else {
                        AgainstCombosCard(coverage, combos, comboCounts, allCombos, vm::setCoverageAllCombos, switch, openCombo)
                    }
                }
            }
            item {
                NextTypeCard(
                    suggestions,
                    empty = attackers.isEmpty(),
                    excludedCount = excluded.size,
                    attacks = usable,
                    combos = scope == CoverageScope.COMBOS,
                    // Sin nada marcado no hay tarjeta de "Contra...": el selector va aquí.
                    switch = { if (attackers.isEmpty()) ScopeSwitch(scope, vm::setCoverageScope) },
                ) { k ->
                    vm.setCoverage(selected + k)
                }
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

/**
 * Los tipos de tus ataques: una rejilla con todos. Un toque lo marca (lo
 * tienes, en su color), otro lo tacha (suyo, 0.11.0: que no te lo
 * recomiende), otro lo quita. Con un Pokémon elegido, los tipos con los que
 * no puede hacer daño salen apagados, y debajo, el ataque de cada tipo marcado.
 */
@Composable
private fun AttackersCard(
    types: List<PokeType>,
    attackers: Set<String>,
    excluded: Set<String>,
    usable: Map<String, List<TypedAttack>>?,
    mon: Mon?,
    onTap: (String) -> Unit,
) {
    val out = excluded.count { k -> types.any { it.key == k } && (usable == null || k in usable) }
    Section(
        "Tus ataques",
        subtitle = buildString {
            append(
                when {
                    attackers.isEmpty() && usable != null -> "Marca los tipos de sus movimientos"
                    attackers.isEmpty() -> "Marca los tipos de tus movimientos"
                    attackers.size == 1 -> "1 tipo"
                    else -> "${attackers.size} tipos"
                },
            )
            if (out > 0) append(" · $out que no quieres")
        },
    ) {
        Text(
            "Un toque: lo tienes. Otro: tachado, no te lo recomienda. Otro: nada.",
            Modifier.padding(top = 2.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = 6.dp
            // Casillas de 100 dp como mínimo: "Eléctrico" o "Fantasma" caben enteros.
            val columns = ((maxWidth + gap) / (100.dp + gap)).toInt().coerceIn(2, 6)
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                types.chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        row.forEach { t ->
                            val enabled = usable == null || t.key in usable
                            AttackerTile(
                                t,
                                on = t.key in attackers,
                                modifier = Modifier.weight(1f),
                                excluded = enabled && t.key in excluded,
                                enabled = enabled,
                            ) { onTap(t.key) }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        // Con un Pokémon: con qué ataque da cada tipo marcado (el más potente) y cómo lo aprende.
        if (usable != null && mon != null && attackers.isNotEmpty()) {
            FieldLabel("Con qué ataca ${mon.displayName}")
            types.filter { it.key in attackers }.forEach { t ->
                usable[t.key]?.firstOrNull()?.let { a -> AttackLine(t, a, usable.getValue(t.key).size) }
            }
        }
    }
}

/** Un tipo marcado y su mejor ataque: nombre, potencia y cómo lo aprende (y cuántos más tiene). */
@Composable
private fun AttackLine(t: PokeType, a: TypedAttack, count: Int) {
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        TypeIcon(t, 22.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            a.move.name,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            listOfNotNull(a.move.power?.toString(), a.route.short).joinToString(" · ") +
                if (count > 1) " · +${count - 1}" else "",
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Una casilla de tipo: marcada en su color; tachada con borde rojo ([excluded]);
 * apagada y sin tocar si no se puede ([enabled]: el Pokémon no tiene ataques de
 * ese tipo).
 */
@Composable
internal fun AttackerTile(
    type: PokeType,
    on: Boolean,
    modifier: Modifier,
    excluded: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .height(40.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .clip(shape)
            .then(
                when {
                    on && enabled -> Modifier.background(typeColor(type.key))
                    excluded -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.error, shape)
                    else -> Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(start = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TypeIcon(type, 24.dp)
        Spacer(Modifier.width(5.dp))
        Text(
            type.name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if ((on && enabled) || excluded) FontWeight.Bold else FontWeight.Medium,
            color = when {
                on && enabled -> onTypeColor(type.key)
                excluded -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurface
            },
            textDecoration = if (excluded) TextDecoration.LineThrough else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---- Con un Pokémon

/**
 * Con un Pokémon (suyo, 0.11.0): se busca y se elige; desde entonces solo
 * cuentan los tipos con los que puede hacer daño (cualquier ataque de daño
 * que aprenda, aunque quite poco; no los de daño fijo ni los fulminantes, a
 * los que el tipo no les cambia nada). Con juego, "Sin intercambios"; y "Con
 * Poder Oculto" (su tipo sale de los IV: todos menos Normal).
 */
@Composable
private fun CoverageMonCard(
    mons: List<Mon>,
    mon: Mon?,
    missingName: String?,
    gameName: String?,
    types: List<PokeType>,
    attacks: Map<String, List<TypedAttack>>?,
    inGame: Boolean,
    hiddenPower: Boolean,
    onPick: (Int?) -> Unit,
    onInGame: (Boolean) -> Unit,
    onHiddenPower: (Boolean) -> Unit,
    onOpen: (Int) -> Unit,
) {
    var searching by rememberSaveable { mutableStateOf(false) }
    Section(
        "Con un Pokémon",
        subtitle = when {
            mon == null && missingName != null -> "$missingName no está en este contexto: no filtra"
            mon == null -> "Opcional: solo los tipos con los que puede hacer daño"
            attacks == null -> "Mirando sus movimientos…"
            else -> "Puede hacer daño de ${attacks.size} de ${types.size} tipos"
        },
    ) {
        if (mon == null || searching) {
            var text by rememberSaveable { mutableStateOf("") }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Nombre o número") },
                singleLine = true,
            )
            val needle = TextSearch.normalize(text)
            if (needle.isNotEmpty()) {
                val number = text.trim().toIntOrNull()
                // Primero los que empiezan así (Gabite antes que Kangaskhan).
                val found = mons.filter { TextSearch.matches(it, needle, number) }
                    .sortedBy { if (TextSearch.normalize(it.displayName).startsWith(needle)) 0 else 1 }
                    .take(8)
                Spacer(Modifier.height(6.dp))
                if (found.isEmpty()) {
                    Text("Ninguno se llama así.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    found.forEach { m ->
                        PickRow(m) {
                            onPick(m.id)
                            text = ""
                            searching = false
                        }
                    }
                }
            }
            if (mon != null) {
                TextButton(onClick = { searching = false }) { Text("Cancelar") }
            } else if (missingName != null) {
                TextButton(onClick = { onPick(null) }) { Text("Quitar") }
            }
            return@Section
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onOpen(mon.id) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PokeImage(Sprites.icon(mon.id, mon.gen), Modifier.size(44.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(mon.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    TypeBadges(mon.types, compact = true, link = false)
                }
            }
            TextButton(onClick = { searching = true }) { Text("Cambiar") }
            TextButton(onClick = { onPick(null) }) { Text("Quitar") }
        }
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (gameName != null) Pill("Sin intercambios", inGame) { onInGame(!inGame) }
            Pill("Con Poder Oculto", hiddenPower) { onHiddenPower(!hiddenPower) }
        }
        Text(
            buildString {
                append("Cuenta cualquier ataque de daño que pueda aprender, aunque quite poco; no los de daño fijo ")
                append("(Sísmico, Furia Dragón…) ni los fulminantes: a esos el tipo no les cambia nada.")
                if (gameName != null) append(if (inGame) " Solo lo que se consigue en $gameName." else " Contando intercambios.")
                append(if (hiddenPower) " Poder Oculto vale para cualquier tipo menos Normal (según los IV)." else "")
            },
            Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (attacks != null) {
            val missing = types.filter { it.key !in attacks }
            if (missing.isNotEmpty()) {
                FieldLabel("Sin ataques de ${missing.size} ${if (missing.size == 1) "tipo" else "tipos"}")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    missing.forEach { SoftTypeBadge(it) }
                }
            }
        }
    }
}

/** Un Pokémon para elegir en el buscador: su icono, su nombre y su número. */
@Composable
private fun PickRow(m: Mon, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PokeImage(Sprites.icon(m.id, m.gen), Modifier.size(32.dp))
        Spacer(Modifier.width(8.dp))
        Text(m.displayName, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(
            m.number.toString(),
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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

/** Contra qué se mide: tipos solos o combinaciones (0.12.0). */
@Composable
private fun ScopeSwitch(scope: CoverageScope, onScope: (CoverageScope) -> Unit) {
    Spacer(Modifier.height(8.dp))
    Segmented(CoverageScope.entries.map { it to it.label }, scope, Modifier.fillMaxWidth()) { onScope(it) }
}

@Composable
private fun AgainstTypesCard(c: Coverage, switch: @Composable () -> Unit) {
    Section("Contra cada tipo", subtitle = "Lo mejor de tus ataques contra un Pokémon de ese tipo solo") {
        switch()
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

/**
 * Contra cada combinación (suyo, 0.12.0: "contemplando dobles tipos"): lo mejor
 * de tus ataques contra uno o dos tipos a la vez (los multiplicadores se
 * multiplican: ×4, ×¼...). Por defecto, solo las que tienen los Pokémon del
 * contexto, con cuántos son; "Todas" enseña las 153 posibles. Tocar una la
 * abre en el modo defensa.
 */
@Composable
private fun AgainstCombosCard(
    c: Coverage,
    combos: List<TypeCombo>,
    counts: Map<String, Int>,
    all: Boolean,
    onAll: (Boolean) -> Unit,
    switch: @Composable () -> Unit,
    onOpen: (TypeCombo) -> Unit,
) {
    val groups = remember(c, combos) { c.comboGroups(combos) }
    Section(
        "Contra cada combinación",
        subtitle = if (all) "Las ${combos.size} posibles de uno o dos tipos (con cuántos Pokémon las tienen)" else
            "Las ${combos.size} que tienen los Pokémon de la Gen ${c.gen} (con cuántos son)",
    ) {
        switch()
        Spacer(Modifier.height(8.dp))
        Pill("Todas las posibles", all) { onAll(!all) }
        Spacer(Modifier.height(10.dp))
        ShareBar(Hit.entries.map { it to groups.getValue(it).size })
        Hit.entries.forEach { hit ->
            val list = groups.getValue(hit)
                .sortedWith(compareByDescending<TypeCombo> { counts[it.key] ?: 0 }.thenBy { it.types.size }.thenBy { it.types[0].index })
            if (list.isEmpty()) return@forEach
            var open by rememberSaveable(hit, all) { mutableStateOf(false) }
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
                    "${list.size}",
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Cuántos Pokémon caen en el grupo.
                val pokemon = list.sumOf { counts[it.key] ?: 0 }
                Spacer(Modifier.weight(1f))
                Text(
                    "$pokemon Pokémon",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val shown = if (open || list.size <= COMBOS_SHORT) list else list.take(COMBOS_SHORT)
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                shown.forEach { combo ->
                    ComboChip(combo, counts[combo.key] ?: 0, multiplier = c.against(combo), soft = hit == Hit.NEUTRAL) { onOpen(combo) }
                }
            }
            if (list.size > COMBOS_SHORT) {
                TextButton(onClick = { open = !open }) { Text(if (open) "Ver menos" else "Ver las ${list.size}") }
            }
        }
        if (groups.getValue(Hit.RESISTED).isEmpty() && groups.getValue(Hit.IMMUNE).isEmpty()) {
            Text(
                "Ninguna combinación te resiste.",
                Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = hitColor(Hit.SUPER),
                fontWeight = FontWeight.SemiBold,
            )
        }
        Text(
            "Toca una para verla en el modo defensa.",
            Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val COMBOS_SHORT = 18

/**
 * Una combinación: sus iconos juntos, el nombre ("Agua/Tierra"), el
 * multiplicador si no es ×2 ni ×1 (×4, ×¼...) y cuántos Pokémon la tienen.
 * Las que no tiene ninguno, más apagadas.
 */
@Composable
internal fun ComboChip(c: TypeCombo, count: Int?, multiplier: Int? = null, soft: Boolean = false, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .height(30.dp)
            .alpha(if (count == 0) 0.6f else 1f)
            .clip(RoundedCornerShape(15.dp))
            .background(if (soft) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 3.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-7).dp)) {
            c.types.forEach { TypeIcon(it, 24.dp) }
        }
        Spacer(Modifier.width(5.dp))
        Text(
            c.name,
            style = MaterialTheme.typography.labelLarge,
            color = if (soft) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        if (multiplier != null && multiplier != 200 && multiplier != 100 && multiplier != 50 && multiplier != 0) {
            Spacer(Modifier.width(5.dp))
            Text(
                times(multiplier),
                style = MaterialTheme.typography.labelLarge.tabular(),
                fontWeight = FontWeight.Bold,
                color = hitColor(Hit.of(multiplier)),
            )
        }
        if (count != null && count > 0) {
            Spacer(Modifier.width(5.dp))
            Text(
                "$count",
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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
private fun NextTypeCard(
    suggestions: List<Suggestion>,
    empty: Boolean,
    excludedCount: Int,
    attacks: Map<String, List<TypedAttack>>?,
    combos: Boolean,
    switch: @Composable () -> Unit,
    onAdd: (String) -> Unit,
) {
    val best = suggestions.best()
    Section(
        if (empty) "Para empezar" else "Qué tipo añadir",
        subtitle = when {
            suggestions.isEmpty() -> null
            empty && best.size > 1 -> "Los ${best.size} tipos que más cubren solos (igual de buenos)"
            empty -> "El tipo que más cubre solo"
            best.size > 1 -> "Estos ${best.size} mejoran igual tu cobertura"
            else -> "El que más mejora tu cobertura"
        } + when {
            suggestions.isEmpty() -> ""
            attacks != null && excludedCount > 0 -> " · de los que tiene y sin los tachados"
            attacks != null -> " · de los que tiene"
            excludedCount > 0 -> " · sin los tachados"
            else -> ""
        } + if (suggestions.isNotEmpty() && combos) " · contando combinaciones" else "",
    ) {
        switch()
        if (suggestions.isEmpty()) {
            Text(
                when {
                    attacks != null -> "No le queda ningún tipo más que añadir" + if (excludedCount > 0) " (sin los tachados)." else "."
                    excludedCount > 0 -> "No queda ningún tipo sin marcar ni tachar."
                    else -> "Ya tienes todos los tipos."
                },
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            return@Section
        }
        val top = best.first()
        if (!empty && top.gained == 0 && top.unblocked.isEmpty() && top.unblockedCombos.isEmpty()) {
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
            BestSuggestion(s, attacks?.get(s.type.key)?.firstOrNull()) { onAdd(s.type.key) }
        }
        val others = suggestions.drop(best.size).take(5)
        if (others.isNotEmpty()) {
            FieldLabel("Después")
            others.forEach { s -> OtherSuggestion(s) { onAdd(s.type.key) } }
        }
    }
}

private fun gainText(s: Suggestion): String = buildString {
    if (s.byCombos) {
        // Contando combinaciones.
        append(if (s.newSuperCombos.isEmpty()) "Ninguna combinación nueva en superefectivo" else "+${s.newSuperCombos.size} combinaciones en superefectivo")
        append(" · ")
        append(
            when (s.blockedAfter) {
                0 -> "ninguna te resiste"
                1 -> "1 te resiste"
                else -> "${s.blockedAfter} te resisten"
            },
        )
        return@buildString
    }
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

/**
 * Una de las mejores: el tipo, lo que gana y a qué tipos pasa a darles
 * superefectivo; con un Pokémon, con qué ataque suyo ([attack]).
 */
@Composable
private fun BestSuggestion(s: Suggestion, attack: TypedAttack?, onAdd: () -> Unit) {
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
            attack?.let { a ->
                Text(
                    "Con " + a.move.name + (a.move.power?.let { " ($it)" } ?: "") + " · " + a.route.short,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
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
            if (s.newSuperCombos.isNotEmpty()) {
                FlowRow(
                    Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    s.newSuperCombos.take(SUGGESTION_COMBOS).forEach { ComboChip(it, null) }
                    if (s.newSuperCombos.size > SUGGESTION_COMBOS) {
                        Text(
                            "y ${s.newSuperCombos.size - SUGGESTION_COMBOS} más",
                            Modifier.padding(start = 4.dp, top = 6.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (s.unblockedCombos.isNotEmpty()) {
                Text(
                    "Dejan de resistirte: " + s.unblockedCombos.take(6).joinToString(", ") { it.name } +
                        if (s.unblockedCombos.size > 6) " y ${s.unblockedCombos.size - 6} más" else "",
                    Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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

private const val SUGGESTION_COMBOS = 10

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
