@file:OptIn(ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pokemetrics.app.model.Mark
import com.pokemetrics.app.model.PokeType
import com.pokemetrics.app.ui.theme.onTypeColor
import com.pokemetrics.app.ui.theme.typeColor
import kotlin.math.abs

// Controles propios, compactos: los de serie ocupan 48 dp de alto aunque se
// vean de 32 (para el dedo), y en un formulario largo eso son huecos enormes.
// Estos miden lo que se ve y siguen siendo fáciles de tocar.

private val PillHeight = 32.dp

/** Una opción que se marca o no (marcada: en el color de la app). [dot]: un punto de color delante. */
@Composable
fun Pill(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    dot: Color? = null,
    onClick: () -> Unit,
) = TriPill(text, if (selected) Mark.ON else Mark.OFF, modifier, dot, onClick)

/**
 * Una opción de un filtro con/sin: sin marcar, pedida (en el color de la app)
 * o excluida (con borde rojo, tachada y una ✕ delante). Un toque la pide,
 * otro la excluye, otro la quita (eso lo decide quien la usa).
 */
@Composable
fun TriPill(
    text: String,
    mark: Mark,
    modifier: Modifier = Modifier,
    dot: Color? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(PillHeight / 2)
    Row(
        modifier
            .height(PillHeight)
            .defaultMinSize(minWidth = PillHeight)
            .clip(shape)
            .then(
                when (mark) {
                    Mark.ON -> Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                    Mark.OFF -> Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    Mark.OUT -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.error, shape)
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (mark == Mark.OUT) {
            Icon(
                Icons.Filled.Close,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.width(4.dp))
        } else if (dot != null) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dot)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), CircleShape),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (mark == Mark.OFF) FontWeight.Normal else FontWeight.SemiBold,
            color = when (mark) {
                Mark.ON -> MaterialTheme.colorScheme.onPrimaryContainer
                Mark.OFF -> MaterialTheme.colorScheme.onSurface
                Mark.OUT -> MaterialTheme.colorScheme.error
            },
            textDecoration = if (mark == Mark.OUT) TextDecoration.LineThrough else null,
            maxLines = 1,
        )
    }
}

/** Varias opciones en fichas compactas, en tantas filas como hagan falta. */
@Composable
fun <T> Pills(
    options: List<T>,
    selected: (T) -> Boolean,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    dot: ((T) -> Color)? = null,
    onToggle: (T) -> Unit,
) = TriPills(options, { if (selected(it)) Mark.ON else Mark.OFF }, label, modifier, dot, onToggle)

/** Como [Pills], con opciones de filtro con/sin ([Mark]). */
@Composable
fun <T> TriPills(
    options: List<T>,
    mark: (T) -> Mark,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    dot: ((T) -> Color)? = null,
    onTap: (T) -> Unit,
) {
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { o ->
            TriPill(label(o), mark(o), dot = dot?.invoke(o)) { onTap(o) }
        }
    }
}

/** Elegir una entre pocas, como un interruptor de varias posiciones. */
@Composable
fun <T> Segmented(
    options: List<Pair<T, String>>,
    selected: T,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit,
) {
    Row(
        modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(3.dp),
    ) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(15.dp))
                    .background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable { onSelect(value) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    Modifier.padding(horizontal = 6.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Los tipos en una rejilla de casillas iguales (columnas según el ancho), con
 * su color: se ven todos de un vistazo y ocupan poco.
 */
@Composable
fun TypeGrid(
    types: List<PokeType>,
    mark: (PokeType) -> Mark,
    modifier: Modifier = Modifier,
    onTap: (PokeType) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gap = 6.dp
        val columns = ((maxWidth + gap) / (72.dp + gap)).toInt().coerceIn(3, 6)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            types.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { t -> TypeCell(t, mark(t), Modifier.weight(1f)) { onTap(t) } }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun TypeCell(type: PokeType, mark: Mark, modifier: Modifier, onClick: () -> Unit) {
    val color = typeColor(type.key)
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier
            .height(32.dp)
            .clip(shape)
            .then(
                when (mark) {
                    Mark.ON -> Modifier.background(color)
                    Mark.OFF -> Modifier
                        .background(color.copy(alpha = 0.16f))
                        .border(1.dp, color.copy(alpha = 0.45f), shape)
                    Mark.OUT -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.error, shape)
                },
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (mark != Mark.OUT) {
                TypeIcon(type, 18.dp)
                Spacer(Modifier.width(4.dp))
            }
            TypeCellText(type, mark)
        }
    }
}

@Composable
private fun TypeCellText(type: PokeType, mark: Mark) {
    Text(
        (if (mark == Mark.OUT) "✕ " else "") + type.name,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (mark == Mark.OFF) FontWeight.Medium else FontWeight.Bold,
        color = when (mark) {
            Mark.ON -> onTypeColor(type.key)
            Mark.OFF -> MaterialTheme.colorScheme.onSurface
            Mark.OUT -> MaterialTheme.colorScheme.error
        },
        textDecoration = if (mark == Mark.OUT) TextDecoration.LineThrough else null,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Un rótulo pequeño encima de un grupo de opciones, dentro de una sección. */
@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier, hint: String? = null) {
    Column(modifier.padding(top = 14.dp, bottom = 8.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
        )
        if (hint != null) {
            Text(
                hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            )
        }
    }
}

/**
 * Varias opciones del mismo ancho en una fila, cada una se marca o no (como
 * [Pill], pero alineadas: para conjuntos cortos y fijos, como los stats).
 */
@Composable
fun <T> ToggleRow(
    options: List<Pair<T, String>>,
    selected: (T) -> Boolean,
    modifier: Modifier = Modifier,
    onToggle: (T) -> Unit,
) = TriToggleRow(options, { if (selected(it)) Mark.ON else Mark.OFF }, modifier, onToggle)

/** Como [ToggleRow], con opciones de filtro con/sin ([Mark]). */
@Composable
fun <T> TriToggleRow(
    options: List<Pair<T, String>>,
    mark: (T) -> Mark,
    modifier: Modifier = Modifier,
    onTap: (T) -> Unit,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (value, label) ->
            val m = mark(value)
            val shape = RoundedCornerShape(10.dp)
            Box(
                Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(shape)
                    .then(
                        when (m) {
                            Mark.ON -> Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                            Mark.OFF -> Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                            Mark.OUT -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.error, shape)
                        },
                    )
                    .clickable { onTap(value) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    Modifier.padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (m == Mark.OFF) FontWeight.Normal else FontWeight.SemiBold,
                    color = when (m) {
                        Mark.ON -> MaterialTheme.colorScheme.onPrimaryContainer
                        Mark.OFF -> MaterialTheme.colorScheme.onSurface
                        Mark.OUT -> MaterialTheme.colorScheme.error
                    },
                    textDecoration = if (m == Mark.OUT) TextDecoration.LineThrough else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Cómo funcionan los filtros con/sin, en una línea, arriba de las pantallas
 * de filtros: con un ejemplo de cada estado.
 */
@Composable
fun TriLegend(modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            "En cada opción: un toque la pide, otro la excluye, otro la quita.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TriPill("Da igual", Mark.OFF) {}
            TriPill("Con esto", Mark.ON) {}
            TriPill("Sin esto", Mark.OUT) {}
        }
    }
}

/**
 * Cuántas medallas tienes, como una tira de progreso: de 0 a 8 y "Fin"
 * (historia acabada). Las anteriores a la elegida se tiñen; tocar la elegida
 * otra vez la quita (sin límite).
 */
@Composable
fun MedalTrack(selected: Int?, finished: Int, modifier: Modifier = Modifier, onSelect: (Int?) -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        (0..finished).forEach { step ->
            val isSelected = step == selected
            val reached = selected != null && step < selected
            Box(
                Modifier
                    .weight(if (step == finished) 1.5f else 1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        when {
                            isSelected -> MaterialTheme.colorScheme.primary
                            reached -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                    )
                    .clickable { onSelect(if (isSelected) null else step) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (step == finished) "Fin" else step.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = when {
                        isSelected -> MaterialTheme.colorScheme.onPrimary
                        reached -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

/** Un filtro puesto: tocarlo lo quita (la ✕ lo dice). */
@Composable
fun RemovableChip(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, onRemove: () -> Unit) {
    Row(
        modifier
            .height(PillHeight)
            .clip(RoundedCornerShape(PillHeight / 2))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onRemove)
            .padding(start = if (icon != null) 8.dp else 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.Filled.Close,
            contentDescription = "Quitar",
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

/**
 * Una barra con dos extremos para acotar un rango (de 0 a 1). Hecha a mano: la
 * de serie lleva marcas y colores que aquí sobran. Se arrastra el extremo más
 * cercano al dedo; un toque lleva allí el más cercano. Deslizar en vertical
 * sigue moviendo la pantalla.
 */
@Composable
fun RangeBar(
    value: ClosedFloatingPointRange<Float>,
    onChange: (ClosedFloatingPointRange<Float>) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val ring = MaterialTheme.colorScheme.surface
    Canvas(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .pointerInput(Unit) {
                val r = ThumbRadius.toPx()
                fun fraction(x: Float): Float = ((x - r) / (size.width - 2 * r)).coerceIn(0f, 1f)
                fun move(which: Int, x: Float) {
                    val f = fraction(x)
                    val v = current
                    change(
                        if (which == 0) f.coerceAtMost(v.endInclusive)..v.endInclusive
                        else v.start..f.coerceAtLeast(v.start),
                    )
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val f = fraction(down.position.x)
                    val v = current
                    val toStart = abs(f - v.start)
                    val toEnd = abs(f - v.endInclusive)
                    var which = when {
                        toStart < toEnd -> 0
                        toEnd < toStart -> 1
                        else -> if (f < v.start) 0 else 1
                    }
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { c, _ -> c.consume() }
                    if (drag != null) {
                        // Los dos extremos juntos: se mueve el que va hacia donde va el dedo.
                        if (v.start == v.endInclusive) which = if (drag.position.x < down.position.x) 0 else 1
                        move(which, drag.position.x)
                        horizontalDrag(drag.id) { c ->
                            move(which, c.position.x)
                            c.consume()
                        }
                        done()
                    } else if (currentEvent.changes.any { it.changedToUp() }) {
                        move(which, down.position.x)
                        done()
                    }
                }
            },
    ) {
        val r = ThumbRadius.toPx()
        val w = size.width - 2 * r
        val cy = size.height / 2
        val h = 6.dp.toPx()
        drawRoundRect(track, Offset(r, cy - h / 2), Size(w, h), CornerRadius(h / 2))
        val x1 = r + w * value.start
        val x2 = r + w * value.endInclusive
        drawRoundRect(primary, Offset(x1, cy - h / 2), Size(x2 - x1, h), CornerRadius(h / 2))
        for (x in listOf(x1, x2)) {
            drawCircle(ring, r, Offset(x, cy))
            drawCircle(primary, r - 3.dp.toPx(), Offset(x, cy))
        }
    }
}

private val ThumbRadius = 11.dp
