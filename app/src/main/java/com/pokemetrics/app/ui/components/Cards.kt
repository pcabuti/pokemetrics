package com.pokemetrics.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.formShort
import com.pokemetrics.app.ui.theme.tabular

// Una tarjeta como [Section] pero partida en trozos, para listas largas dentro
// de una LazyColumn (cada fila es un elemento y solo se dibujan las que se ven):
// arriba [CardTop] con el título y lo que haga falta, luego [CardRow] una a una
// y abajo [CardBottom]. Juntas parecen una sola tarjeta.

private val Radius = 16.dp

@Composable
fun CardTop(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = Radius, topEnd = Radius))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (action != null) Box(Modifier.height(24.dp), contentAlignment = Alignment.CenterEnd) { action() }
        }
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        content()
    }
}

@Composable
fun CardRow(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * Una acción en el título de una tarjeta ("Ver en la lista"): solo el texto,
 * en el color de la app, sin los 40 dp de alto de un botón (que no caben).
 */
@Composable
fun TitleAction(text: String, onClick: () -> Unit) {
    Text(
        text,
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
    )
}

/** El final de la tarjeta (con [text] si hace falta decir algo, p. ej. que está vacía). */
@Composable
fun CardBottom(text: String? = null) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = Radius, bottomEnd = Radius))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(start = 16.dp, end = 16.dp, top = if (text != null) 4.dp else 0.dp, bottom = 12.dp),
    ) {
        if (text != null) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Un Pokémon en una fila (quién aprende un movimiento, quién tiene una
 * habilidad): icono, nombre (y forma), tipos y, a la derecha, [trailing].
 */
@Composable
fun MonRow(m: Mon, trailing: String?, onClick: () -> Unit) {
    CardRow(onClick = onClick) {
        PokeImage(Sprites.icon(m.id, m.gen), Modifier.size(32.dp))
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text(
                m.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                buildString {
                    append(m.number.toString().padStart(3, '0'))
                    m.formShort()?.let { append(" · ").append(it) }
                },
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TypeBadges(m.types, compact = true, link = false)
        if (trailing != null) {
            Text(
                trailing,
                Modifier
                    .padding(start = 8.dp)
                    .width(72.dp),
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )
        }
    }
}
