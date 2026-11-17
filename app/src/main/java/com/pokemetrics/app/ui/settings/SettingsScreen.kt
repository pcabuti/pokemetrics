package com.pokemetrics.app.ui.settings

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.GameContext
import com.pokemetrics.app.model.MAX_GEN
import com.pokemetrics.app.model.Progress
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.Caption
import com.pokemetrics.app.ui.components.MedalTrack
import com.pokemetrics.app.ui.components.Pills
import com.pokemetrics.app.ui.components.Section
import com.pokemetrics.app.ui.list.ImagesDialog

/**
 * Ajustes (suyo, 0.18.0: "una sección de ajustes, donde poder mover cosas para
 * descargar de botones las pantallas. Por ejemplo seleccionar el juego en el que
 * estoy, o el inicial, es algo que hago una vez cada mucho"): lo que se toca
 * poco. Tu partida (a qué juegas o qué generación, el inicial, el fósil y tus
 * medallas), las columnas de la lista, las imágenes sin conexión y la versión.
 * Se abre con el ⚙ de arriba de cada sección.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: DexViewModel, onBack: () -> Unit, onColumns: () -> Unit, onFormulas: () -> Unit = {}) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val badges by vm.badges.collectAsStateWithLifecycle()
    val version by vm.version.collectAsStateWithLifecycle()
    val formulas by vm.formulas.collectAsStateWithLifecycle()
    var showImages by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val appVersion = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ajustes") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver") }
                },
            )
        },
    ) { padding ->
        val d = dex
        if (d == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "partida") {
                Section("Tu partida", subtitle = "Todo en la app es de este juego (o generación): tipos, stats, dónde sale cada uno…") {
                    ContextPicker(d, ctx, onChange = vm::setContext)
                    // Sin juego: de qué juego de la generación son lo que se aprende y las MT.
                    val choices = d.versionChoices(ctx)
                    if (ctx.game == null && choices.size > 1) {
                        Caption("Movimientos y MT de")
                        Pills(
                            options = choices,
                            selected = { it.id == version },
                            label = { it.n },
                            onToggle = { vm.setVersion(ctx.effectiveGen(d), it.id) },
                        )
                    }
                    val gameKey = ctx.game
                    val game = gameKey?.let { d.games[it] }
                    if (gameKey != null && game != null) {
                        val progress = badges[gameKey]
                        Caption("Tus medallas")
                        MedalTrack(progress, Progress.FINISHED, onSelect = { vm.setBadges(gameKey, it) })
                        Text(
                            when (progress) {
                                null -> "Sin decir: las zonas y los planes de cría cuentan con todo."
                                Progress.FINISHED -> "Historia acabada: todo, también lo de la Pokédex Nacional."
                                else -> "${Progress.label(progress)}: las zonas y los planes de cría, solo con lo que ya tienes."
                            },
                            Modifier.padding(top = 6.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item(key = "lista") {
                Section("La lista de Pokémon") {
                    LinkRow("Columnas", "Cuáles se ven y en qué orden", onColumns)
                    LinkRow(
                        if (formulas.isEmpty()) "Tus fórmulas" else "Tus fórmulas (${formulas.size})",
                        "Cuentas con los stats para ordenar, filtrar y como columna",
                        onFormulas,
                    )
                }
            }
            item(key = "imagenes") {
                Section("Imágenes") {
                    LinkRow("Imágenes sin conexión", "Bajarlas de una vez para verlas sin internet") { showImages = true }
                }
            }
            item(key = "version") {
                Text(
                    "Pokemetrics" + (appVersion?.let { " $it" } ?: ""),
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
    if (showImages) {
        val d = dex
        if (d != null) {
            val download by vm.download.collectAsStateWithLifecycle()
            ImagesDialog(
                contextLabel = ctx.label(d),
                state = download,
                onDownload = vm::downloadImages,
                onCancel = vm::cancelDownload,
                onDismiss = { showImages = false },
            )
        }
    }
}

/**
 * A qué juegas (o qué generación, sin juego) y, en un juego, tu inicial y tu
 * fósil: los que no elegiste pasan a "solo intercambiando". Cada juego recuerda
 * lo suyo.
 */
@Composable
internal fun ContextPicker(dex: Dex, ctx: GameContext, onChange: (GameContext) -> Unit) {
    dex.games.forEach { (key, game) ->
        ContextOption(
            title = game.n,
            subtitle = "Gen ${game.gen} · dónde y cuándo sale cada uno",
            selected = ctx.game == key,
        ) { onChange(ctx.copy(game = key)) }
    }
    ContextOption(
        title = "Ningún juego en concreto",
        subtitle = "Una generación: cómo eran entonces los Pokémon",
        selected = ctx.game == null,
    ) { onChange(ctx.copy(game = null)) }

    val game = ctx.game?.let { dex.games[it] }
    if (game == null) {
        Caption("Generación")
        Pills(
            options = (1..MAX_GEN).toList(),
            selected = { it == ctx.gen },
            label = { "Gen $it" },
            onToggle = { onChange(ctx.copy(gen = it)) },
        )
    } else {
        fun name(key: String) = dex.species.values.firstOrNull { it.n.lowercase() == key }?.n ?: key
        Caption("Tu inicial")
        Pills(
            options = listOf<String?>(null) + game.starters,
            selected = { it == ctx.starter },
            label = { it?.let(::name) ?: "Sin decir" },
            onToggle = { onChange(ctx.withPick(GameContext.STARTER, it)) },
        )
        if (game.fossils.isNotEmpty()) {
            Caption("Tu fósil")
            Pills(
                options = listOf<String?>(null) + game.fossils,
                selected = { it == ctx.fossil },
                label = { it?.let(::name) ?: "Sin decir" },
                onToggle = { onChange(ctx.withPick(GameContext.FOSSIL, it)) },
            )
        }
        Text(
            "Si lo dices, los que no elegiste pasan a «solo intercambiando», con sus evoluciones.",
            Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ContextOption(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Una fila que lleva a otra pantalla (o abre algo), con su explicación corta. */
@Composable
private fun LinkRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
