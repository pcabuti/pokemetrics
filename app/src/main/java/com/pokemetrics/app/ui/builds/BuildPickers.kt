@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.builds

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.data.ItemJson
import com.pokemetrics.app.model.AttackKind
import com.pokemetrics.app.model.BuildAttack
import com.pokemetrics.app.model.BuildCalc
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.MonRoute
import com.pokemetrics.app.model.Move
import com.pokemetrics.app.model.MoveCategory
import com.pokemetrics.app.model.TextSearch
import com.pokemetrics.app.model.admits
import com.pokemetrics.app.model.cycle
import com.pokemetrics.app.model.toMark
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.CategoryIcon
import com.pokemetrics.app.ui.components.Segmented
import com.pokemetrics.app.ui.components.TriPill
import com.pokemetrics.app.ui.components.TypeIcon
import com.pokemetrics.app.ui.theme.tabular
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** La barra de arriba de las pantallas de elegir: volver, título, lo que se elige y, a la derecha, [actions]. */
@Composable
private fun PickerBar(title: String, subtitle: String?, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás") }
        },
        title = {
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        },
        actions = { actions() },
    )
}

@Composable
private fun Loading(padding: PaddingValues) {
    Box(
        Modifier
            .padding(padding)
            .fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) { CircularProgressIndicator() }
}

/**
 * Elegir el movimiento de un hueco: los que aprende (con cómo) o todos, con
 * la potencia final que tendrían en este build; los más fuertes, primero.
 */
@Composable
fun BuildMoveScreen(vm: DexViewModel, id: Long, slot: Int, onBack: () -> Unit) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val builds by vm.builds.collectAsStateWithLifecycle()
    val learnerRoutes by vm.learnerRoutes.collectAsStateWithLifecycle()
    val statFactor by vm.buildStatFactor.collectAsStateWithLifecycle()
    var all by rememberSaveable { mutableStateOf(false) }
    // Con y sin (un toque pide, otro excluye, otro quita), como todos los filtros.
    var damaging by rememberSaveable { mutableStateOf<Boolean?>(null) }
    // Ataques simples (suyo, 0.18.5): solo el golpe y potencia fija.
    var onlyHit by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var fixedPower by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var inGame by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var text by rememberSaveable { mutableStateOf("") }
    val d = dex
    val build = builds.firstOrNull { it.id == id }
    val mon = remember(mons, build?.mon) { build?.let { b -> mons.firstOrNull { it.id == b.mon } } }
    val current = build?.moves?.getOrNull(slot)

    Scaffold(
        topBar = {
            PickerBar("Movimiento ${slot + 1}", mon?.displayName, onBack) {
                if (current != null && build != null) {
                    TextButton(onClick = {
                        vm.updateBuild(id) { it.withMove(slot, null) }
                        onBack()
                    }) { Text("Quitar") }
                }
            }
        },
    ) { padding ->
        if (d == null || build == null || mon == null) {
            Loading(padding)
            return@Scaffold
        }
        val gen = mon.gen
        val routes by produceState<Map<Int, List<MonRoute>>?>(null, mon.id, learnerRoutes) {
            val r = learnerRoutes
            value = if (r == null) null else withContext(Dispatchers.Default) { r(mon.id) }
        }
        val game = ctx.game?.let { d.games[it]?.n }
        val field = remember(mons) { mons.filter { !it.isForm } }
        // Cada candidato con lo que haría en este build (con el objeto, la habilidad...).
        val rows = remember(d, mon, build, routes, all, statFactor, field) {
            val pool = when {
                all -> d.movesIn(gen)
                routes == null -> emptyList()
                else -> routes.orEmpty().keys.mapNotNull { d.move(it, gen) }
            }
            pool.map { m -> m to BuildCalc.attack(m, build, mon, d, statFactor, field) }
                .sortedWith(
                    compareBy<Pair<Move, BuildAttack>> { if (it.first.category == MoveCategory.STATUS) 1 else 0 }
                        .thenByDescending { it.second.power ?: -1.0 }
                        .thenBy { TextSearch.normalize(it.first.name) },
                )
        }
        val needle = TextSearch.normalize(text)
        val shown = rows.filter { (m, _) ->
            (needle.isEmpty() || needle.split(' ').all { it in TextSearch.normalize(m.name) }) &&
                // Cada filtro y su contrario dan el total (suyo, 0.18.6).
                damaging.admits(m.damaging) &&
                onlyHit.admits(m.onlyDamage) &&
                fixedPower.admits(m.fixedPower) &&
                (inGame == null || game == null || routes?.let { r -> inGame.admits(r[m.id].orEmpty().any { it.inGame }) } ?: true)
        }
        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
        ) {
            item {
                Column(Modifier.padding(bottom = 8.dp)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Buscar un movimiento") },
                        singleLine = true,
                    )
                    Spacer(Modifier.height(8.dp))
                    Segmented(
                        listOf(false to "Los que aprende", true to "Todos"),
                        all,
                        Modifier.fillMaxWidth(),
                    ) { all = it }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        TriPill("Hacen daño", damaging.toMark()) { damaging = damaging.cycle() }
                        TriPill("Solo el golpe", onlyHit.toMark()) { onlyHit = onlyHit.cycle() }
                        TriPill("Potencia fija", fixedPower.toMark()) { fixedPower = fixedPower.cycle() }
                        if (game != null) TriPill("Sin intercambios", inGame.toMark()) { inGame = inGame.cycle() }
                    }
                    Text(
                        if (routes == null && !all) "Mirando lo que aprende…"
                        else "${shown.size} movimientos · a la derecha, su potencia final contra un ×1 en este build",
                        Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(shown, key = { it.first.id }) { (m, a) ->
                val elsewhere = build.moves.withIndex().firstOrNull { (i, mid) -> mid == m.id && i != slot }?.index
                val route = routes?.get(m.id)?.firstOrNull()
                MovePickRow(
                    a = a,
                    route = route?.let { r -> listOfNotNull(r.short, r.shortDetail).joinToString(" ") }
                        ?: if (routes != null) "No lo aprende" else null,
                    learned = route != null,
                    selected = m.id == current,
                    elsewhere = elsewhere,
                ) {
                    if (elsewhere == null) {
                        vm.updateBuild(id) { it.withMove(slot, m.id) }
                        onBack()
                    }
                }
            }
        }
    }
}

@Composable
private fun MovePickRow(a: BuildAttack, route: String?, learned: Boolean, selected: Boolean, elsewhere: Int?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
            .clickable(enabled = elsewhere == null, onClick = onClick)
            .alpha(if (elsewhere != null) 0.45f else 1f)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TypeIcon(a.type, 22.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    a.move.name,
                    Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(4.dp))
                CategoryIcon(a.category, 14.dp)
            }
            Text(
                buildList {
                    val main = a.main
                    when {
                        main == null -> a.basePower?.let { add("Pot. $it") }
                        main.approx -> add("Pot. media ≈${powerText(main.power)}")
                        a.hits != 1.0 -> add("Pot. ${powerText(main.power)} × ${BuildCalc.decimal(a.hits)} golpes")
                        else -> add("Pot. ${powerText(main.power)}")
                    }
                    if (elsewhere != null) add("Ya está en el hueco ${elsewhere + 1}")
                    else if (route != null) add(route)
                }.joinToString(" · ").ifEmpty { a.move.category.label },
                style = MaterialTheme.typography.bodySmall,
                color = if (!learned && route != null && elsewhere == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            when (a.kind) {
                AttackKind.POWER, AttackKind.VARIABLE -> a.power?.let { p -> (if (a.main?.approx == true) "≈" else "") + powerText(p) } ?: "Var."
                AttackKind.STATUS -> ""
                AttackKind.FIXED -> "Fijo"
                AttackKind.OHKO -> "KO"
                AttackKind.FAILS -> "Falla"
            },
            Modifier.width(48.dp),
            style = MaterialTheme.typography.titleMedium.tabular(),
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

/**
 * Elegir el objeto: primero los que cambian la potencia (con lo que hacen),
 * luego las bayas y lo demás; "Sin objeto", arriba.
 */
@Composable
fun BuildItemScreen(vm: DexViewModel, id: Long, onBack: () -> Unit) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val builds by vm.builds.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    val d = dex
    val build = builds.firstOrNull { it.id == id }
    val mon = remember(mons, build?.mon) { build?.let { b -> mons.firstOrNull { it.id == b.mon } } }
    val pick: (String?) -> Unit = { key ->
        vm.updateBuild(id) { it.copy(item = key) }
        onBack()
    }

    val statFactor by vm.buildStatFactor.collectAsStateWithLifecycle()

    Scaffold(topBar = { PickerBar("Objeto", mon?.displayName, onBack) }) { padding ->
        if (d == null || build == null || mon == null) {
            Loading(padding)
            return@Scaffold
        }
        val gen = mon.gen
        val needle = TextSearch.normalize(text)
        // Lo que gana cada ataque con cada objeto, frente a no llevar nada ("Terremoto 150 → 180").
        val field = remember(mons) { mons.filter { !it.isForm } }
        val gains = remember(d, mon, build, statFactor, field) {
            val bare = BuildCalc.of(build.copy(item = null), mon, d, statFactor, field).attacks
            d.itemsIn(gen).associate { item ->
                val held = BuildCalc.of(build.copy(item = item.k), mon, d, statFactor, field).attacks
                item.k to bare.indices.mapNotNull { i ->
                    val before = bare[i]?.power ?: return@mapNotNull null
                    val after = held[i]?.power ?: return@mapNotNull null
                    // Con superefectivos, la Cinta Experto: se cuenta contra un ×2.
                    val b2 = bare[i]?.against(200) ?: before
                    val a2 = held[i]?.against(200) ?: after
                    when {
                        after > before + 0.01 -> "${bare[i]!!.move.name} ${powerText(before)} → ${powerText(after)}" to after - before
                        a2 > b2 + 0.01 -> "${bare[i]!!.move.name} ${powerText(b2)} → ${powerText(a2)} contra ×2" to a2 - b2
                        else -> null
                    }
                }
            }
        }
        val groups = remember(d, gen, mon, gains) {
            val items = d.itemsIn(gen)
            // Los que mejoran algún ataque suyo, primero (los que más, antes); luego los demás que cambian la
            // potencia (los que son de otro, como la Bola Luminosa, van con lo demás); luego bayas y lo demás.
            val forMoves = items.filter { gains[it.k].orEmpty().isNotEmpty() }
                .sortedByDescending { i -> gains[i.k].orEmpty().sumOf { it.second } }
            val power = items.filter { i ->
                i !in forMoves && i.power.any { gen in it } && (i.users.isEmpty() || mon.number in i.users)
            }
            val rest = items - (forMoves + power).toSet()
            listOf(
                "Para sus ataques" to forMoves,
                "Cambian la potencia" to power,
                "Bayas" to rest.filter { it.berry },
                "Otros" to rest.filter { !it.berry },
            )
        }
        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
        ) {
            item {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    placeholder = { Text("Buscar un objeto") },
                    singleLine = true,
                )
            }
            if (needle.isEmpty()) {
                item { ItemRow("Sin objeto", null, null, build.item == null) { pick(null) } }
            }
            groups.forEach { (title, list) ->
                val found = list.filter { needle.isEmpty() || needle.split(' ').all { w -> w in TextSearch.normalize(it.n) } }
                if (found.isNotEmpty()) {
                    item(key = "h-$title") {
                        Text(
                            "$title · ${found.size}",
                            Modifier.padding(start = 8.dp, top = 16.dp, bottom = 4.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    items(found, key = { it.k }) { item ->
                        ItemRow(
                            item.n,
                            itemText(item, gen, build.moves, d),
                            gains[item.k].orEmpty().joinToString(" · ") { it.first }.ifEmpty { null },
                            build.item == item.k,
                        ) { pick(item.k) }
                    }
                }
            }
        }
    }
}

/** Lo que se dice de un objeto en la lista: lo que hace con la potencia y, si los tiene, con Lanzamiento o Don Natural. */
private fun itemText(item: ItemJson, gen: Int, moves: List<Int?>, dex: Dex): String? {
    val keys = moves.mapNotNull { id -> id?.let { dex.moveJson(it)?.k } }.toSet()
    return listOfNotNull(
        itemEffect(item, gen, dex),
        item.fling?.takeIf { "fling" in keys }?.let { "Lanzamiento: $it" },
        item.naturalGift?.takeIf { "natural-gift" in keys }?.let { (p, t) -> "Don Natural: ${dex.type(t).name}, $p" },
        item.plate?.takeIf { "judgment" in keys }?.let { "Sentencia: ${dex.type(it).name}" },
        item.drive?.takeIf { "techno-blast" in keys }?.let { "Tecno Shock: ${dex.type(it).name}" },
    ).joinToString(" · ").ifEmpty { null }
}

@Composable
private fun ItemRow(name: String, text: String?, gain: String?, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
        if (text != null) {
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (gain != null) {
            Text(gain, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Cambiar el Pokémon de un build (lo demás se queda; lo que no aprenda, se avisa). */
@Composable
fun BuildMonScreen(vm: DexViewModel, id: Long, onBack: () -> Unit) {
    val mons by vm.mons.collectAsStateWithLifecycle()
    val builds by vm.builds.collectAsStateWithLifecycle()
    val build = builds.firstOrNull { it.id == id }
    Scaffold(topBar = { PickerBar("Otro Pokémon", "Se quedan sus movimientos, objeto, nivel, naturaleza, IV y EV", onBack) }) { padding ->
        if (build == null || mons.isEmpty()) {
            Loading(padding)
            return@Scaffold
        }
        Column(
            Modifier
                .padding(padding)
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .fillMaxSize(),
        ) {
            MonSearch(mons, max = 12) { m ->
                vm.setBuildMon(id, m.id)
                onBack()
            }
        }
    }
}
