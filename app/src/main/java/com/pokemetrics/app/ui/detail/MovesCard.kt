@file:OptIn(ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pokemetrics.app.data.LearnMethod
import com.pokemetrics.app.data.Learnsets
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.GameContext
import com.pokemetrics.app.model.LearnedMove
import com.pokemetrics.app.model.Learning
import com.pokemetrics.app.model.LearnWay
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.MonLearnWay
import com.pokemetrics.app.model.MonRoute
import com.pokemetrics.app.model.Phase
import com.pokemetrics.app.ui.components.CategoryIcon
import com.pokemetrics.app.ui.components.Pill
import com.pokemetrics.app.ui.components.Section
import com.pokemetrics.app.ui.components.Segmented
import com.pokemetrics.app.ui.components.TitleAction
import com.pokemetrics.app.ui.components.TypeTag
import com.pokemetrics.app.ui.components.numberOrDash
import com.pokemetrics.app.ui.theme.phaseColor
import com.pokemetrics.app.ui.theme.tabular

/**
 * Lo que la ficha necesita para los movimientos: los datos (si ya están), el
 * juego elegido, los Pokémon del contexto por número (para sus
 * preevoluciones) y, si se puede, ver sus movimientos en la sección
 * Movimientos con el filtro "Lo aprende" puesto ([onShowAll]).
 */
class MovesInput(
    val learnsets: Learnsets?,
    val version: Int?,
    val species: Map<Int, Mon> = emptyMap(),
    val onShowAll: ((Int) -> Unit)? = null,
    /** Cómo tiene cada movimiento cada Pokémon (por su id): con juego, el padre de cada movimiento huevo. */
    val routes: ((Int) -> Map<Int, List<MonRoute>>?)? = null,
    val onVersion: (Int) -> Unit,
)

private val LeadWidth = 38.dp
private val TypeWidth = 34.dp
private val CatWidth = 24.dp
private val PowWidth = 32.dp
private val AccWidth = 34.dp
private val PpWidth = 26.dp

/**
 * Lo que aprende en el juego del contexto (sin juego, en el que se elija de la
 * generación): subiendo de nivel, con MT/MO, por huevo y con tutores, en una
 * tabla corta. Tocar uno abre su ficha.
 */
@Composable
fun MovesCard(
    m: Mon,
    d: Dex,
    ctx: GameContext,
    input: MovesInput,
    onOpenMove: (Int) -> Unit,
    /** La pestaña con la que se abre (si no, la primera). */
    initial: LearnMethod? = null,
) {
    val version = input.version
    val choices = remember(d, ctx) { d.versionChoices(ctx) }
    val learnsets = input.learnsets
    val moves = remember(learnsets, m.id, version, input.species) {
        if (learnsets == null || version == null) null
        else Learning.movesOf(d, learnsets, m.id, version, Learning.prevos(m, input.species))
    }
    // El huevo con Bola Luminosa (Placaje Eléctrico de Pichu) va con los demás huevos.
    val groups: Map<LearnMethod, List<LearnedMove>> = remember(moves) {
        val out = LinkedHashMap<LearnMethod, List<LearnedMove>>()
        moves?.byMethod?.forEach { (meth, list) ->
            val key = if (meth == LearnMethod.LIGHT_BALL) LearnMethod.EGG else meth
            out[key] = out[key].orEmpty() + list
        }
        LearnMethod.entries.mapNotNull { k -> out[k]?.let { k to it } }.toMap()
    }
    var method by rememberSaveable(m.id) { mutableStateOf(initial) }
    val shown = method?.takeIf { it in groups } ?: groups.keys.firstOrNull()
    // Con juego, en los movimientos huevo: quién se lo pasa (suyo, 0.10.0: que quede claro cómo lo aprende).
    val routes = remember(input.routes, m.id) { input.routes?.invoke(m.id) }
    val versionName = version?.let { d.version(it)?.n }

    Section(
        "Movimientos",
        subtitle = when {
            versionName == null -> null
            moves == null && learnsets != null -> "No está en $versionName"
            moves == null -> "En $versionName"
            else -> "En $versionName · ${moves.count} en total (sin contar eventos)"
        },
        action = input.onShowAll?.let { show -> @Composable { TitleAction("Filtrarlos") { show(m.id) } } },
    ) {
        if (choices.size > 1 && version != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                choices.forEach { v -> Pill(v.n, selected = v.id == version) { input.onVersion(v.id) } }
            }
            Spacer(Modifier.height(10.dp))
        }
        when {
            learnsets == null -> Text("Cargando…", style = MaterialTheme.typography.bodyMedium)
            moves == null -> Text(
                "En ese juego no hay datos de este Pokémon: no está en él.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> {
                if (groups.size > 1) {
                    Segmented(
                        groups.map { (k, v) -> k to "${k.short} ${v.size}" },
                        shown,
                        Modifier.fillMaxWidth(),
                    ) { method = it }
                    Spacer(Modifier.height(8.dp))
                }
                val list = shown?.let { groups[it] }.orEmpty()
                val lead = when (shown) {
                    LearnMethod.LEVEL -> "Nv."
                    LearnMethod.MACHINE -> "MT"
                    else -> null
                }
                HeaderRow(lead)
                val egg = shown == LearnMethod.EGG
                list.forEachIndexed { i, lm ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    val route = if (egg) routes?.get(lm.move.id)?.firstOrNull { it.way == MonLearnWay.EGG && it.access != null } else null
                    MoveLine(lm, lead != null, route) { onOpenMove(lm.move.id) }
                }
                if (egg && routes != null && list.isNotEmpty() && ctx.game != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Debajo de cada uno, el padre que se lo pasa en ${d.games[ctx.game]?.n ?: "el juego"} (el que antes se tiene). " +
                            "Toca el movimiento para verlo explicado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private val small = 10.sp

@Composable
private fun HeaderRow(lead: String?) {
    val style = MaterialTheme.typography.labelSmall.copy(fontSize = small)
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (lead != null) Text(lead, Modifier.width(LeadWidth), style = style, color = color)
        Text("Movimiento", Modifier.weight(1f), style = style, color = color)
        Text("Tipo", Modifier.width(TypeWidth), style = style, color = color)
        Text("", Modifier.width(CatWidth))
        Cell("Pot.", PowWidth, style, color)
        Cell("Prec.", AccWidth, style, color)
        Cell("PP", PpWidth, style, color)
    }
}

@Composable
private fun Cell(text: String, width: Dp, style: androidx.compose.ui.text.TextStyle, color: androidx.compose.ui.graphics.Color) {
    Text(text, Modifier.width(width), style = style, color = color, textAlign = TextAlign.End, maxLines = 1, softWrap = false)
}

/** Quién le pasa el movimiento huevo, en pocas palabras: "♂ Snivy, Nv. 19", o que no hay padre en el juego. */
private fun fatherText(r: MonRoute): String {
    val f = r.father ?: return if (r.lightBall) "Madre con Bola Luminosa" else "Ningún padre en el juego lo sabe"
    val how = r.fatherHow?.let { h ->
        when (h.way) {
            LearnWay.LEVEL -> h.level?.let { "Nv. $it" }
            LearnWay.MACHINE -> h.source?.key
            LearnWay.TUTOR -> "tutor"
            LearnWay.EGG -> "por cría"
        }
    }
    val where = when (r.fatherHow?.access?.phase) {
        Phase.TRADE -> " · por intercambio"
        Phase.NONE -> " · no está"
        // Solo llega hembra (el Cottonee de Ciudad Esmalte): el macho, criándolo (0.19.2).
        else -> if (r.fatherHow?.bredMale == true) " · criándolo" else ""
    }
    return "♂ ${f.name}" + (how?.let { ", $it" } ?: "") + where
}

@Composable
private fun MoveLine(lm: LearnedMove, withLead: Boolean, route: MonRoute?, onClick: () -> Unit) {
    val mv = lm.move
    val numStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp).tabular()
    Row(
        Modifier
            .fillMaxWidth()
            .height(if (route != null) 42.dp else 34.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (withLead) {
            Text(
                when (lm.method) {
                    LearnMethod.LEVEL -> lm.level?.toString().orEmpty()
                    LearnMethod.MACHINE -> lm.machine.orEmpty()
                    else -> ""
                },
                Modifier.width(LeadWidth),
                style = numStyle,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                mv.name + if (lm.method == LearnMethod.LIGHT_BALL) " (Bola Luminosa)" else "",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            route?.let { r ->
                val off = !r.inGame
                Text(
                    fatherText(r),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = if (off) phaseColor(r.access?.phase ?: Phase.NONE) else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(Modifier.width(TypeWidth), contentAlignment = Alignment.CenterStart) { TypeTag(mv.type) }
        Box(Modifier.width(CatWidth), contentAlignment = Alignment.CenterStart) { CategoryIcon(mv.category, 16.dp) }
        val muted = MaterialTheme.colorScheme.outline
        val normal = MaterialTheme.colorScheme.onSurface
        Text(numberOrDash(mv.power), Modifier.width(PowWidth), style = numStyle, textAlign = TextAlign.End, color = if (mv.power == null) muted else normal)
        Text(numberOrDash(mv.accuracy), Modifier.width(AccWidth), style = numStyle, textAlign = TextAlign.End, color = if (mv.accuracy == null) muted else normal)
        Text(numberOrDash(mv.pp), Modifier.width(PpWidth), style = numStyle, textAlign = TextAlign.End)
    }
}
