package com.pokemetrics.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay

// La barra de arriba de las secciones (Pokémon, Movimientos, Habilidades, Tipos
// y Partida): su nombre, cuántos salen y en qué juego, la lupa y los Ajustes.

/**
 * El buscador de una sección (suyo, 0.18.0: "ponme un botón arriba que es el
 * buscador, al pulsar la barra de arriba se cambia a modo buscador, siempre
 * limpio. Tanto si buscas como si sales, se quita la barra buscador y vuelve la
 * barra normal").
 *
 * - [start]: la barra pasa a ser el buscador, VACÍO (lo buscado antes se quita) y
 *   con el teclado fuera; lo que se escribe filtra al momento.
 * - [commit] (la lupa del teclado, o desplazar la lista para ver lo que sale):
 *   vuelve la barra normal y lo buscado se queda; una ficha bajo la barra lo dice
 *   y lo quita ([SearchChip]).
 * - [cancel] (la flecha, atrás o esconder el teclado): vuelve la barra normal
 *   sin nada buscado.
 *
 * El texto vive solo en el campo y de ahí sale ([type]); de fuera no vuelve
 * nunca (si el campo enseñara lo que vuelve del ViewModel, un fotograma tarde,
 * el teclado de Samsung veía su texto deshecho y lo borraba: 0.16.4).
 */
@Stable
class TopSearch internal constructor(private val query: State<(String) -> Unit>) {
    var open by mutableStateOf(false)
        private set

    fun start() {
        query.value("")
        open = true
    }

    fun commit() {
        open = false
    }

    fun cancel() {
        if (!open) return
        open = false
        query.value("")
    }

    internal fun type(text: String) = query.value(text)
}

/** Un buscador para [SectionTopBar]; [onQuery] recibe lo escrito, al momento. */
@Composable
fun rememberTopSearch(onQuery: (String) -> Unit): TopSearch {
    val q = rememberUpdatedState(onQuery)
    return remember { TopSearch(q) }
}

/**
 * La barra de una sección: su nombre y, debajo, cuántos salen y en qué juego
 * ([highlight]: en color, si hay algo filtrado). A la derecha, la lupa (si hay
 * [search]), lo propio de la sección ([actions]: ordenar, filtros...) y los
 * Ajustes. Buscando, toda la barra es el buscador.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionTopBar(
    title: String,
    subtitle: String?,
    onSettings: () -> Unit,
    highlight: Boolean = false,
    search: TopSearch? = null,
    searchHint: String = "Nombre o número",
    scrollBehavior: TopAppBarScrollBehavior? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val searching = search?.open == true
    BackHandler(enabled = searching) { search?.cancel() }
    TopAppBar(
        title = {
            if (searching && search != null) {
                SearchInput(search, searchHint)
            } else {
                Column {
                    Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        navigationIcon = {
            if (searching) {
                IconButton(onClick = { search?.cancel() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Salir sin buscar")
                }
            }
        },
        actions = {
            if (!searching) {
                if (search != null) {
                    IconButton(onClick = { search.start() }) { Icon(Icons.Filled.Search, contentDescription = "Buscar") }
                }
                actions()
                IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Ajustes") }
            }
        },
        // Del mismo color aunque haya lista por debajo.
        colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.surface),
        scrollBehavior = scrollBehavior,
    )
}

/** El campo del buscador: siempre empieza vacío y con el teclado fuera. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchInput(search: TopSearch, hint: String) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var field by remember { mutableStateOf(TextFieldValue("")) }
    LaunchedEffect(Unit) {
        // Un momento para que el campo esté puesto y la ventana tenga el foco.
        withFrameNanos { }
        delay(80)
        focus.requestFocus()
        keyboard?.show()
    }
    // Esconder el teclado (atrás, su propia tecla) es salir sin buscar.
    val imeVisible = WindowInsets.isImeVisible
    var imeSeen by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) {
        if (imeVisible) imeSeen = true else if (imeSeen) search.cancel()
    }
    DisposableEffect(Unit) { onDispose { keyboard?.hide() } }
    TextField(
        value = field,
        onValueChange = { v ->
            val changed = v.text != field.text
            field = v
            if (changed) search.type(v.text)
        },
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focus),
        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { search.commit() }),
        trailingIcon = {
            if (field.text.isNotEmpty()) {
                IconButton(onClick = {
                    field = TextFieldValue("")
                    search.type("")
                }) { Icon(Icons.Filled.Close, contentDescription = "Borrar") }
            }
        },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

/** Lo buscado, como una ficha más de las de los filtros (tocarla lo quita). */
@Composable
fun SearchChip(text: String, onRemove: () -> Unit) {
    RemovableChip("«$text»", icon = Icons.Filled.Search, onRemove = onRemove)
}
