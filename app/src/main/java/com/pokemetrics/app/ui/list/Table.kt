@file:OptIn(ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.list

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pokemetrics.app.model.Cell
import com.pokemetrics.app.model.CellKind
import com.pokemetrics.app.model.ListColumn
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.Metric
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.Phase
import com.pokemetrics.app.model.ShownColumn
import com.pokemetrics.app.model.SortKey
import com.pokemetrics.app.model.TableCol
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.TypeDot
import com.pokemetrics.app.model.abbr
import com.pokemetrics.app.model.formShort
import com.pokemetrics.app.ui.components.PokeImage
import com.pokemetrics.app.ui.theme.onTypeColor
import com.pokemetrics.app.ui.theme.phaseColor
import com.pokemetrics.app.ui.theme.statColor
import com.pokemetrics.app.ui.theme.tabular
import com.pokemetrics.app.ui.theme.typeColor

// La lista es una tabla: a la izquierda, fijo, quién es (icono, nombre y
// número); a la derecha, las columnas elegidas, cada una de su ancho y en una
// sola línea por Pokémon, para comparar bajando la vista. Si no caben, se
// deslizan a los lados (todas a la vez, con la cabecera) y lo fijo se queda.

private val HeaderHeight = 30.dp
private val LeadStart = 6.dp
private val IconSize = 30.dp
private val LeadGap = 4.dp
private val BoundaryWidth = 1.dp
private val TableEnd = 8.dp

/**
 * Las medidas de la tabla según el tamaño de letra del sistema ([scale]): con
 * la letra grande, todo lo que lleva texto crece con ella (si no, las cifras
 * se cortan: "10(" en vez de "100").
 */
@Immutable
class TableSizes(fontScale: Float) {
    val scale: Float = fontScale.coerceAtLeast(1f)
    val name: Dp = 84.dp * scale
    val row: Dp = 40.dp * (1f + (scale - 1f) * 0.8f)
    /** Lo que ocupa la parte fija de la izquierda. */
    val lead: Dp = LeadStart + IconSize + LeadGap + name + LeadGap + BoundaryWidth
}

/** Una columna tal como se dibuja: con su ancho ya repartido. */
@Immutable
data class TableColumn(
    val column: TableCol,
    val width: Dp,
    /** Es por la que se ordena (se tiñe). */
    val sorted: Boolean,
    /** Está solo porque se ordena por ella (no se eligió). */
    val extra: Boolean,
)

/**
 * Los anchos de las columnas en [available] de pantalla: si sobra sitio, se
 * reparte entre todas (las cifras siguen alineadas a la derecha de cada una).
 */
fun tableColumns(shown: List<ShownColumn>, sort: SortKey, available: Dp, sizes: TableSizes): List<TableColumn> {
    val sum = shown.sumOf { it.column.width } * sizes.scale
    // 1 dp de margen por columna: al redondear a píxeles, que no sobre ni uno
    // (si sobrara, la tabla se deslizaría un pelo sin motivo).
    val room = (available - sizes.lead - TableEnd).value - shown.size
    val stretch = if (sum > 0f && room > sum) room / sum else 1f
    return shown.map { s ->
        TableColumn(s.column, (s.column.width * sizes.scale * stretch).dp, s.column.sortKey == sort, s.extra)
    }
}

/** Cuánto ocupa la tabla entera (para saber si cabe sin deslizar). */
fun tableWidth(columns: List<TableCol>, sizes: TableSizes): Dp =
    sizes.lead + (columns.sumOf { it.width } * sizes.scale).dp + TableEnd

private fun TableCol.alignEnd(): Boolean = kind == CellKind.NUMBER || kind == CellKind.STAT

/**
 * La raya entre lo fijo y lo que se desliza: solo se ve cuando ya se ha
 * deslizado. Mira el deslizamiento al dibujar (no al componer): así, al
 * deslizar, las filas no se rehacen a cada fotograma.
 */
@Composable
private fun Boundary(scroll: ScrollState) {
    val color = MaterialTheme.colorScheme.outlineVariant
    Box(
        Modifier
            .width(BoundaryWidth)
            .fillMaxHeight()
            .drawBehind { if (scroll.value > 0) drawRect(color) },
    )
}

private val headerStyle: TextStyle
    @Composable get() = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp)

private fun arrow(descending: Boolean) = if (descending) "↓" else "↑"

/** Las cabeceras: tocar una ordena por ella (otra vez, al revés). */
@Composable
fun TableHeader(
    columns: List<TableColumn>,
    sizes: TableSizes,
    gen: Int,
    sort: SortKey,
    descending: Boolean,
    scroll: ScrollState,
    onSort: (SortKey) -> Unit,
    /** null: sin el botón de las columnas (en una copia de la lista, las columnas son las de la sección). */
    onEditColumns: (() -> Unit)?,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(HeaderHeight * sizes.scale)
            .background(MaterialTheme.colorScheme.surface),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(LeadStart))
        if (onEditColumns == null) {
            Spacer(Modifier.size(IconSize))
        } else {
            Box(
                Modifier
                    .size(IconSize)
                    .clip(CircleShape)
                    .clickable(onClick = onEditColumns),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.ViewColumn,
                    contentDescription = "Elegir las columnas",
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Spacer(Modifier.width(LeadGap))
        Row(Modifier.width(sizes.name).fillMaxHeight()) {
            val regional = SortKey.ByMetric(Metric.REGIONAL)
            val byNumber = sort == SortKey.ByMetric(Metric.NATIONAL) || sort == regional
            LeadLabel(
                if (sort == regional) "Reg." else "Nº",
                sorted = byNumber,
                descending = descending,
            ) { onSort(if (byNumber) sort else SortKey.ByMetric(Metric.NATIONAL)) }
            val byName = SortKey.ByMetric(Metric.NAME)
            LeadLabel("Nombre", sorted = sort == byName, descending = descending) { onSort(byName) }
        }
        Spacer(Modifier.width(LeadGap))
        Boundary(scroll)
        Row(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalScroll(scroll, enabled = false),
        ) {
            columns.forEach { c -> HeaderCell(c, gen, descending, onSort) }
            Spacer(Modifier.width(TableEnd))
        }
    }
}

@Composable
private fun LeadLabel(text: String, sorted: Boolean, descending: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxHeight()
            .clickable(onClick = onClick)
            .padding(end = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            if (sorted) text + arrow(descending) else text,
            style = headerStyle,
            color = if (sorted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (sorted) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun HeaderCell(c: TableColumn, gen: Int, descending: Boolean, onSort: (SortKey) -> Unit) {
    val sort = c.column.sortKey
    Box(
        Modifier
            .width(c.width)
            .fillMaxHeight()
            .background(if (c.sorted) sortedTint() else Color.Transparent)
            .clickable(enabled = sort != null) { if (sort != null) onSort(sort) }
            .padding(horizontal = 4.dp),
        contentAlignment = if (c.column.alignEnd()) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        val label = c.column.headerIn(gen)
        Text(
            if (c.sorted) label + arrow(descending) else label,
            style = headerStyle,
            color = if (c.sorted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (c.sorted) FontWeight.Bold else FontWeight.Medium,
            fontStyle = if (c.extra) FontStyle.Italic else FontStyle.Normal,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

@Composable
private fun sortedTint(): Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)

/**
 * Una fila: quién es, fijo, y sus columnas. [striped]: una sí y otra no, un
 * poco más oscura; [highlighted]: la que acabas de mirar.
 */
@Composable
fun TableRow(
    m: Mon,
    dex: Dex,
    columns: List<TableColumn>,
    sizes: TableSizes,
    number: Int,
    bars: Boolean,
    striped: Boolean,
    highlighted: Boolean,
    scroll: ScrollState,
    onClick: () -> Unit,
) {
    // El que acabas de mirar en la ficha se enciende al volver y se apaga despacio.
    val base = if (striped) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface
    val background by animateColorAsState(
        if (highlighted) MaterialTheme.colorScheme.primaryContainer else base,
        tween(if (highlighted) 150 else 900),
        label = "row",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(sizes.row)
            .drawBehind { drawRect(background) }
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(LeadStart))
        PokeImage(Sprites.icon(m.id, m.gen), Modifier.size(IconSize))
        Spacer(Modifier.width(LeadGap))
        Column(Modifier.width(sizes.name)) {
            Text(
                m.name,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 16.sp),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                buildString {
                    append(number.toString().padStart(3, '0'))
                    m.formShort()?.let { append(" · ").append(it) }
                },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp).tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(LeadGap))
        Boundary(scroll)
        Row(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalScroll(scroll, enabled = false),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            columns.forEach { c -> TableCell(m, dex, c, bars, sizes.scale) }
            Spacer(Modifier.width(TableEnd))
        }
    }
}

@Composable
private fun TableCell(m: Mon, dex: Dex, c: TableColumn, bars: Boolean, scale: Float) {
    val col = c.column
    Box(
        Modifier
            .width(c.width)
            .fillMaxHeight()
            .background(if (c.sorted) sortedTint() else Color.Transparent),
        contentAlignment = if (col.alignEnd()) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        when (col.kind) {
            CellKind.NUMBER -> NumberCell(col.cell(m, dex).text, strong = c.sorted || col == ListColumn.TOTAL)
            CellKind.STAT -> StatCell(col.stat(m) ?: 0, col.width.dp * scale, bars, strong = c.sorted)
            CellKind.TEXT -> TextCell(col.cell(m, dex))
            CellKind.TYPES -> TypesCell(col.dots(m), scale)
            CellKind.TYPE_DOTS -> TypeTagsCell(col.dots(m), scale)
            CellKind.PHASE -> PhaseCell(col.phase(m))
        }
    }
}

private val numberStyle: TextStyle
    @Composable get() = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 14.sp).tabular()

@Composable
private fun NumberCell(text: String, strong: Boolean) {
    Text(
        text,
        Modifier.padding(end = 5.dp),
        style = numberStyle,
        color = if (text == ListColumn.NONE) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
        fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal,
        maxLines = 1,
        softWrap = false,
    )
}

/** La cifra y, debajo, su barrita (del ancho de la columna sin estirar, pegada a la derecha). */
@Composable
private fun StatCell(v: Int, baseWidth: Dp, bars: Boolean, strong: Boolean) {
    Column(Modifier.padding(end = 5.dp), horizontalAlignment = Alignment.End) {
        Text(
            v.toString(),
            style = numberStyle,
            fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false,
        )
        if (bars) {
            Spacer(Modifier.height(2.dp))
            Box(
                Modifier
                    .width(baseWidth - 9.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth((v.coerceAtMost(180) / 180f).coerceAtLeast(0.05f))
                        .fillMaxHeight()
                        .background(statColor(v)),
                )
            }
        }
    }
}

@Composable
private fun TextCell(cell: Cell) {
    Column(Modifier.padding(horizontal = 4.dp)) {
        Text(
            cell.text,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 13.sp),
            color = if (cell.text == ListColumn.NONE) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
            maxLines = if (cell.sub == null) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
        cell.sub?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontStyle = FontStyle.Italic,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Los tipos, uno encima del otro, todos del mismo ancho. */
@Composable
private fun TypesCell(types: List<TypeDot>, scale: Float) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 3.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        types.forEach { t ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(14.dp * scale)
                    .clip(RoundedCornerShape(3.dp))
                    .background(typeColor(t.type.key)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    t.type.name,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.sp),
                    color = onTypeColor(t.type.key),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** Tipos en pequeño (tres letras), en dos filas como mucho; los ×4, con borde. */
@Composable
private fun TypeTagsCell(types: List<TypeDot>, scale: Float) {
    if (types.isEmpty()) {
        Text(ListColumn.NONE, Modifier.padding(start = 4.dp), style = numberStyle, color = MaterialTheme.colorScheme.outline)
        return
    }
    FlowRow(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        types.forEach { t ->
            val shape = RoundedCornerShape(3.dp)
            Box(
                Modifier
                    .width(19.dp * scale)
                    .height(13.dp * scale)
                    .clip(shape)
                    .background(typeColor(t.type.key))
                    .then(if (t.strong) Modifier.border(1.5.dp, MaterialTheme.colorScheme.onSurface, shape) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    t.type.abbr,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.5.sp, lineHeight = 9.sp, letterSpacing = 0.sp),
                    color = onTypeColor(t.type.key),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun PhaseCell(phase: Phase?) {
    Text(
        phase?.let { ListColumn.phaseText(it) } ?: ListColumn.NONE,
        Modifier.padding(horizontal = 4.dp),
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, lineHeight = 12.sp),
        color = phase?.let { phaseColor(it) } ?: MaterialTheme.colorScheme.outline,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        softWrap = false,
    )
}
