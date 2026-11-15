package com.pokemetrics.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

// Lo de arriba de las listas (Pokémon, movimientos, habilidades): de qué
// contexto se habla y el buscador.

/** De qué juego o generación se habla (tocar para cambiarlo) y cuántos Pokémon salen. */
@Composable
fun ContextTitle(label: String, count: String?, filtered: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Cambiar de juego o generación")
        }
        if (count != null) {
            Text(
                count,
                style = MaterialTheme.typography.labelMedium,
                color = if (filtered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (filtered) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

/**
 * El buscador de arriba (suyo, 0.16.4: "no se guarda el texto en las barras de
 * búsqueda... al dar enter se borra... si me salgo sin enter, se borra igual. Y
 * nunca se levanta el teclado de antemano").
 *
 * - El texto vive AQUÍ, al momento, y de aquí va hacia fuera ([onChange]). Si el
 *   campo enseñara lo que vuelve del ViewModel (un fotograma tarde), el teclado
 *   vería su texto "deshecho" y algunos (el de Samsung) lo borraban al acabar la
 *   palabra: al dar a buscar o al salir del campo. Lo de fuera solo manda cuando
 *   cambia por otro lado (Quitar todos, ir a la lista con un filtro...).
 * - Al abrirlo vacío (con la lupa), el teclado sale solo; al volver a él con texto
 *   (de una ficha, por ejemplo), no.
 * - TOCARLO OTRA VEZ LO LIMPIA (suyo, 0.16.5: "siempre que doy a buscar, sale
 *   limpio... al clicar se tiene que limpiar"): cada búsqueda empieza de cero.
 *   Al esconderse el teclado (buscar, atrás, desplazar la lista, su propia tecla)
 *   el campo suelta el foco; el siguiente toque lo coge y, si había texto, lo
 *   borra (y la lista vuelve a salir entera mientras escribe).
 * - SIN TECLADO, EL CAMPO SE VE VACÍO (suyo, 0.17.3: "borra siempre la
 *   visualización del texto de las barras de búsqueda... tú buscas o no, pero
 *   nunca se ve si hay algo escrito al cerrar el teclado"): lo buscado sigue
 *   filtrando (la lista dice cuántos salen), pero el campo solo enseña el texto
 *   mientras se escribe. Con el teclado ya ido, el campo no tiene sesión de
 *   teclado: cambiar lo que enseña no lo deshace nadie.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchField(text: String, placeholder: String = "Nombre o número", onDone: () -> Unit, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var field by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    // Lo que ha salido de aquí y aún puede volver de fuera (no es un cambio de fuera).
    var mine by remember { mutableStateOf(setOf(text)) }
    LaunchedEffect(text) {
        if (text in mine) {
            // Ya ha vuelto lo último: lo de antes ya no puede llegar.
            if (text == field.text) mine = setOf(text)
        } else {
            field = TextFieldValue(text, TextRange(text.length))
            mine = setOf(text)
        }
    }
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    // Teclado que se va con el campo enfocado: suelta el foco, para que el
    // próximo toque sea uno nuevo (y limpie).
    val imeVisible = WindowInsets.isImeVisible
    var imeWasVisible by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) {
        if (imeWasVisible && !imeVisible && focused) focusManager.clearFocus()
        imeWasVisible = imeVisible
    }
    val openedEmpty = remember { text.isEmpty() }
    LaunchedEffect(Unit) {
        if (openedEmpty) {
            // Un momento para que el campo esté puesto y la ventana tenga el foco.
            withFrameNanos { }
            delay(80)
            focus.requestFocus()
            keyboard?.show()
        }
    }
    fun change(v: String) {
        mine = mine + v
        onChange(v)
    }
    TextField(
        // Sin el foco (sin teclado), vacío a la vista; lo buscado sigue en [field] y filtrando.
        value = if (focused) field else TextFieldValue(""),
        onValueChange = { v ->
            val changed = v.text != field.text
            field = v
            if (changed) change(v.text)
        },
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focus)
            .onFocusChanged { st ->
                if (st.isFocused && !focused && field.text.isNotEmpty()) {
                    field = TextFieldValue("")
                    change("")
                }
                focused = st.isFocused
            },
        placeholder = { Text(placeholder) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            keyboard?.hide()
            focusManager.clearFocus()
            onDone()
        }),
        trailingIcon = {
            if (focused && field.text.isNotEmpty()) {
                IconButton(onClick = {
                    field = TextFieldValue("")
                    change("")
                    focus.requestFocus()
                    keyboard?.show()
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

/**
 * Atrás mientras se busca: con el teclado fuera, solo lo esconde (el texto se
 * queda); sin teclado, cierra la búsqueda ([onClose]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchBackHandler(enabled: Boolean, onClose: () -> Unit) {
    val imeVisible = WindowInsets.isImeVisible
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    BackHandler(enabled = enabled) {
        if (imeVisible) {
            keyboard?.hide()
            focusManager.clearFocus()
        } else onClose()
    }
}
