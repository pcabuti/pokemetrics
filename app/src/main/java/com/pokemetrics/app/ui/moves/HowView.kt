@file:OptIn(ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.moves

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.pokemetrics.app.model.BoldSpan
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.HowBlock
import com.pokemetrics.app.model.HowLine
import com.pokemetrics.app.model.HowLink
import com.pokemetrics.app.model.HowText
import com.pokemetrics.app.model.LinkSpan
import com.pokemetrics.app.model.PlainSpan
import com.pokemetrics.app.ui.components.LocalTypeLink
import com.pokemetrics.app.ui.theme.typeColor

/**
 * Qué hacer al tocar un enlace de una explicación: abrir un movimiento, una
 * habilidad o un tipo, o explicar un estado (eso lo hace [HowView] solo).
 */
class HowLinks(
    val onMove: (Int) -> Unit = {},
    val onAbility: (Int) -> Unit = {},
)

/**
 * Una explicación ordenada ([HowText.parse]): la idea principal, las tablas,
 * los apartados con sus puntos y las listas de movimientos como fichas; las
 * cifras en negrita y los nombres como enlaces. Los estados ("envenenado",
 * "tocar el suelo"...) se explican en un cuadro al tocarlos, con lo de la
 * generación [gen].
 */
@Composable
fun HowView(
    blocks: List<HowBlock>,
    dex: Dex,
    gen: Int,
    links: HowLinks,
    modifier: Modifier = Modifier,
) {
    var concept by remember { mutableStateOf<String?>(null) }
    val typeLink = LocalTypeLink.current
    val onLink: (HowLink) -> Unit = { l ->
        when (l) {
            is HowLink.MoveRef -> links.onMove(l.id)
            is HowLink.AbilityRef -> links.onAbility(l.id)
            is HowLink.TypeRef -> typeLink?.invoke(dex.type(l.key))
            is HowLink.ConceptRef -> concept = l.key
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocks.forEach { b ->
            when (b) {
                is HowBlock.Lead -> RichText(b.line, onLink, MaterialTheme.typography.bodyMedium)
                is HowBlock.Table -> HowTable(b, onLink)
                is HowBlock.Names -> NamesBlock(b, onLink)
                is HowBlock.Points -> PointsBlock(b, onLink)
            }
        }
    }
    concept?.let { key ->
        val c = dex.mechanic(key, gen)
        if (c == null) {
            concept = null
        } else {
            val how = remember(dex, gen) { HowText.of(dex, gen) }
            AlertDialog(
                onDismissRequest = { concept = null },
                confirmButton = { TextButton(onClick = { concept = null }) { Text("Cerrar") } },
                title = { Text(c.first) },
                text = {
                    Column {
                        Text(
                            "Gen $gen",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(6.dp))
                        // Dentro del cuadro, los enlaces a otros estados cambian lo que se explica.
                        HowView(how.parse(c.second), dex, gen, links)
                    }
                },
            )
        }
    }
}

/** Una línea con negritas y enlaces (subrayados en el color de la app). */
@Composable
fun RichText(line: HowLine, onLink: (HowLink) -> Unit, style: TextStyle, modifier: Modifier = Modifier) {
    val linkColor = MaterialTheme.colorScheme.primary
    val text = remember(line, linkColor) { annotate(line, linkColor, onLink) }
    Text(text, modifier, style = style)
}

private fun annotate(line: HowLine, linkColor: Color, onLink: (HowLink) -> Unit): AnnotatedString = buildAnnotatedString {
    for (span in line) {
        when (span) {
            is PlainSpan -> append(span.text)
            is BoldSpan -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(span.text) }
            is LinkSpan -> {
                val concept = span.target is HowLink.ConceptRef
                val style = SpanStyle(
                    color = linkColor,
                    fontWeight = if (concept) null else FontWeight.SemiBold,
                    // Los estados, con subrayado (se explican en el sitio); lo demás lleva a su página.
                    textDecoration = if (concept) TextDecoration.Underline else null,
                )
                withLink(LinkAnnotation.Clickable(span.text, TextLinkStyles(style)) { onLink(span.target) }) {
                    append(span.text)
                }
            }
        }
    }
}

@Composable
private fun PointsBlock(b: HowBlock.Points, onLink: (HowLink) -> Unit) {
    Column {
        Text(
            b.section.title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        b.items.forEach { item ->
            Row(Modifier.padding(vertical = 3.dp)) {
                Text(
                    "•",
                    Modifier.width(14.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Column(Modifier.weight(1f)) {
                    when (item) {
                        is HowBlock.Lead -> RichText(item.line, onLink, MaterialTheme.typography.bodyMedium)
                        is HowBlock.Names -> NamesBlock(item, onLink)
                        is HowBlock.Table -> HowTable(item, onLink)
                        is HowBlock.Points -> PointsBlock(item, onLink)
                    }
                }
            }
        }
    }
}

/** Una lista larga de movimientos o habilidades: lo que la presenta, las fichas (se tocan) y lo que sigue. */
@Composable
private fun NamesBlock(b: HowBlock.Names, onLink: (HowLink) -> Unit) {
    Column {
        RichText(b.lead, onLink, MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            b.items.forEach { item ->
                Text(
                    item.text,
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .clickable { onLink(item.target) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        b.tail?.let {
            Spacer(Modifier.height(6.dp))
            RichText(it, onLink, MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * Una tabla: cabecera en gris, filas a rayas, la primera columna (la
 * condición) más ancha; debajo, la nota (el redondeo...).
 */
@Composable
private fun HowTable(b: HowBlock.Table, onLink: (HowLink) -> Unit) {
    // Cada columna, del ancho de lo que lleva (una de cifras cortas no necesita media pantalla).
    val weights = remember(b) {
        b.headers.indices.map { i ->
            val longest = (listOf(b.headers[i].length) + b.rows.map { r -> r.getOrNull(i)?.sumOf { it.text.length } ?: 0 }).max()
            longest.coerceIn(5, 22).toFloat()
        }
    }
    val shape = RoundedCornerShape(10.dp)
    Column {
        b.lead?.let {
            RichText(it, onLink, MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                b.headers.forEachIndexed { i, h ->
                    Text(
                        h,
                        Modifier.weight(weights[i]),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            b.rows.forEachIndexed { r, row ->
                if (r > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            if (r % 2 == 1) MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.6f) else Color.Transparent,
                        )
                        .heightIn(min = 34.dp)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    row.forEachIndexed { i, cell ->
                        Row(Modifier.weight(weights.getOrElse(i) { 1f }), verticalAlignment = Alignment.CenterVertically) {
                            // Una celda que es un tipo: con su color al lado.
                            val type = (cell.singleOrNull() as? LinkSpan)?.target as? HowLink.TypeRef
                            if (type != null) {
                                Spacer(
                                    Modifier
                                        .width(10.dp)
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(typeColor(type.key)),
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            RichText(cell, onLink, MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        b.note?.let {
            Spacer(Modifier.height(4.dp))
            RichText(it, onLink, MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
        }
    }
}
