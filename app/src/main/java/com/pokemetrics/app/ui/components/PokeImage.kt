package com.pokemetrics.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import java.io.IOException

/**
 * Una imagen de Pokémon, de la primera dirección de [urls] que exista (si una
 * no está, prueba la siguiente). [pixelated]: los sprites de los juegos se
 * amplían sin suavizar, píxel a píxel, como se veían en la consola.
 */
@Composable
fun PokeImage(
    urls: List<String>,
    modifier: Modifier = Modifier,
    pixelated: Boolean = true,
    contentDescription: String? = null,
) {
    var index by remember(urls) { mutableIntStateOf(0) }
    if (index >= urls.size) {
        Box(modifier)
        return
    }
    AsyncImage(
        model = urls[index],
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = ContentScale.Fit,
        filterQuality = if (pixelated) FilterQuality.None else FilterQuality.Medium,
        onError = { error ->
            // Sin conexión no se salta a la siguiente: la de ahora es la buena.
            if (error.result.throwable !is IOException) index++
        },
    )
}
