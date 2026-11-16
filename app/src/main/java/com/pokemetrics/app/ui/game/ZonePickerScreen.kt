@file:OptIn(ExperimentalMaterial3Api::class)

package com.pokemetrics.app.ui.game

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.ZoneRef
import com.pokemetrics.app.model.activeFilters
import com.pokemetrics.app.ui.DexViewModel

/**
 * Elegir dónde entrena uno de tus Pokémon: la misma lista de zonas, con sus
 * filtros (qué EVs quieres...); tocar una la elige y vuelve.
 */
@Composable
fun ZonePickerScreen(vm: DexViewModel, buildId: Long, onBack: () -> Unit, onFilters: () -> Unit) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val zones by vm.zones.collectAsStateWithLifecycle()
    val query by vm.zoneQuery.collectAsStateWithLifecycle()
    val builds by vm.builds.collectAsStateWithLifecycle()
    val d = dex
    val z = zones
    val byId = remember(mons) { mons.associateBy { it.id } }
    val build = builds.firstOrNull { it.id == buildId }
    val name = build?.let { b -> b.nick ?: byId[b.mon]?.displayName } ?: "tu Pokémon"
    val chips = if (z != null) query.activeFilters(z.isWhite) { id -> byId[id]?.displayName ?: "?" } else emptyList()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás") }
                },
                title = {
                    Column {
                        Text("Dónde entrena $name", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (z != null) {
                            Text(
                                "${z.results.size} de ${z.total} zonas · toca una para elegirla",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    if (z != null) {
                        IconButton(onClick = onFilters) {
                            BadgedBox(badge = { if (chips.isNotEmpty()) Badge { Text(chips.size.toString()) } }) {
                                Icon(Icons.Filled.FilterList, contentDescription = "Filtros de las zonas")
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            when {
                d == null || mons.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                z == null -> Text(
                    "Las zonas son de un juego: elige Pokémon Blanco o Perla en Ajustes.",
                    Modifier.padding(24.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
                else -> ZonesList(
                    state = z,
                    gameName = ctx.label(d),
                    query = query,
                    chips = chips,
                    byId = byId,
                    gen = ctx.effectiveGen(d),
                    onBadges = { vm.setBadges(z.game, it) },
                    onRemoveChip = { f -> vm.updateZoneQuery(f.remove) },
                    onOpen = { v ->
                        vm.setTrainZone(buildId, ZoneRef(z.game, v.zone.title, v.method.key))
                        onBack()
                    },
                    searched = query.text.takeIf { it.isNotBlank() },
                    onClearSearch = { vm.updateZoneQuery { it.copy(text = "") } },
                )
            }
        }
    }
}
