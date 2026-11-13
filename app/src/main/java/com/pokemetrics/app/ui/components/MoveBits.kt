package com.pokemetrics.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pokemetrics.app.model.Hit
import com.pokemetrics.app.model.MoveCategory
import com.pokemetrics.app.model.PokeType
import com.pokemetrics.app.model.abbr
import com.pokemetrics.app.ui.theme.PhysicalColor
import com.pokemetrics.app.ui.theme.SpecialColor
import com.pokemetrics.app.ui.theme.StatusColor
import com.pokemetrics.app.ui.theme.onTypeColor
import com.pokemetrics.app.ui.theme.typeColor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun categoryColor(c: MoveCategory): Color = when (c) {
    MoveCategory.PHYSICAL -> PhysicalColor
    MoveCategory.SPECIAL -> SpecialColor
    MoveCategory.STATUS, MoveCategory.BY_TYPE -> StatusColor
}

/**
 * El icono de la categoría, dibujado (como el de los juegos, en sencillo):
 * físico, una explosión; especial, ondas; estado, un círculo partido. Los que
 * van según su tipo (hasta la Gen 3), mitad y mitad.
 */
@Composable
fun CategoryIcon(category: MoveCategory, size: Dp, modifier: Modifier = Modifier) {
    Canvas(
        modifier
            .size(size)
            .clip(RoundedCornerShape(percent = 24)),
    ) {
        val r = this.size.minDimension / 2f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        when (category) {
            MoveCategory.BY_TYPE -> {
                drawRect(SpecialColor)
                val half = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(this@Canvas.size.width, 0f)
                    lineTo(0f, this@Canvas.size.height)
                    close()
                }
                drawPath(half, PhysicalColor)
            }
            else -> drawRect(categoryColor(category))
        }
        val white = Color.White
        when (category) {
            MoveCategory.PHYSICAL -> {
                // Una estrella de 8 puntas.
                val star = Path()
                val points = 16
                for (i in 0 until points) {
                    val a = -PI / 2 + i * 2 * PI / points
                    val rr = if (i % 2 == 0) r * 0.78f else r * 0.36f
                    val x = c.x + (rr * cos(a)).toFloat()
                    val y = c.y + (rr * sin(a)).toFloat()
                    if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
                }
                star.close()
                drawPath(star, white)
            }
            MoveCategory.SPECIAL -> {
                drawCircle(white, radius = r * 0.62f, center = c, style = Stroke(width = r * 0.16f))
                drawCircle(white, radius = r * 0.30f, center = c, style = Stroke(width = r * 0.16f))
                drawCircle(white, radius = r * 0.08f, center = c)
            }
            MoveCategory.STATUS -> {
                drawCircle(white, radius = r * 0.62f, center = c, style = Stroke(width = r * 0.16f))
                drawArc(
                    white, startAngle = 90f, sweepAngle = 180f, useCenter = true,
                    topLeft = Offset(c.x - r * 0.62f, c.y - r * 0.62f),
                    size = androidx.compose.ui.geometry.Size(r * 1.24f, r * 1.24f),
                )
            }
            MoveCategory.BY_TYPE -> {
                drawCircle(white, radius = r * 0.16f, center = c)
            }
        }
    }
}

/** La categoría con su nombre: el icono y "Físico", "Especial"... */
@Composable
fun CategoryLabel(category: MoveCategory, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        CategoryIcon(category, 18.dp)
        Spacer(Modifier.width(5.dp))
        Text(category.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

/** Un tipo en pequeño: tres letras sobre su color (para las tablas). */
@Composable
fun TypeTag(type: PokeType, modifier: Modifier = Modifier, scale: Float = 1f) {
    Box(
        modifier
            .width(30.dp * scale)
            .height(15.dp * scale)
            .clip(RoundedCornerShape(3.dp))
            .background(typeColor(type.key)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            type.abbr,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.sp, letterSpacing = 0.sp),
            color = onTypeColor(type.key),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** La prioridad como se escribe: +1, −3 (vacío si es 0). */
fun priorityText(p: Int): String = when {
    p > 0 -> "+$p"
    p < 0 -> "−${-p}"
    else -> ""
}

/** Un número de un movimiento, o una raya si no tiene. */
fun numberOrDash(v: Int?): String = v?.toString() ?: "—"

/** Una etiqueta pequeña con borde, para "oculta", "MT24"... */
@Composable
fun SmallTag(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(
            text,
            color = color,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

// ---- Eficacia de un ataque (al revés que en la defensa: aquí, superefectivo es bueno)

@Composable
fun hitColor(hit: Hit): Color = when (hit) {
    Hit.SUPER -> Color(0xFF3A9F55)
    Hit.NEUTRAL -> MaterialTheme.colorScheme.outline
    Hit.RESISTED -> Color(0xFFE8812F)
    Hit.IMMUNE -> Color(0xFFD63D35)
}

fun hitLabel(hit: Hit): String = when (hit) {
    Hit.SUPER -> "Superefectivo"
    Hit.NEUTRAL -> "Normal"
    Hit.RESISTED -> "Poco eficaz"
    Hit.IMMUNE -> "No le afecta"
}
