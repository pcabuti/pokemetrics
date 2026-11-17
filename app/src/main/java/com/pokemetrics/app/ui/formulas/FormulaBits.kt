@file:OptIn(ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.formulas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pokemetrics.app.model.Formula
import com.pokemetrics.app.model.FormulaBin
import com.pokemetrics.app.model.FormulaFn
import com.pokemetrics.app.model.FormulaVar
import com.pokemetrics.app.model.ValueRange
import com.pokemetrics.app.ui.components.RangeBar
import com.pokemetrics.app.ui.theme.tabular
import kotlin.math.abs
import kotlin.math.pow

// Las piezas de tus fórmulas (0.19.0) que se usan en varios sitios: el rango de
// lo que tiene que dar (en el editor y en los filtros), su campo de cifras, el
// histograma y el teclado para escribirlas.

/** [v] redondeado a [decimals] decimales. */
internal fun roundTo(v: Double, decimals: Int): Double {
    val scale = 10.0.pow(decimals)
    return Math.round(v * scale) / scale
}

/** Una cifra para escribirla en un campo: sin puntos de miles ("12345", "1,25"). */
internal fun plainNumber(v: Double): String {
    if (abs(v - Math.round(v)) < 1e-9) return Math.round(v).toString()
    return roundTo(v, 2).toString().replace('.', ',').trimEnd('0').trimEnd(',')
}

/**
 * Una cifra que se escribe (con decimales y signo), pequeña y centrada. Vacío
 * es "sin límite" (sale [placeholder] en gris). Lo que viene de fuera (la
 * barra) se pone; lo que se está escribiendo ("1,") no se toca.
 */
@Composable
fun DecimalField(value: Double?, placeholder: String, modifier: Modifier = Modifier, onChange: (Double?) -> Unit) {
    var text by remember { mutableStateOf(value?.let(::plainNumber) ?: "") }
    LaunchedEffect(value) {
        val parsed = text.replace(',', '.').toDoubleOrNull()
        if (parsed != value) text = value?.let(::plainNumber) ?: ""
    }
    val shape = RoundedCornerShape(8.dp)
    BasicTextField(
        value = text,
        onValueChange = { t ->
            val clean = t.filter { it.isDigit() || it == ',' || it == '.' || it == '-' }.take(10)
            text = clean
            if (clean.isEmpty()) onChange(null) else clean.replace(',', '.').toDoubleOrNull()?.let(onChange)
        },
        modifier = modifier
            .height(34.dp)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
            fontFeatureSettings = "tnum",
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (text.isEmpty()) {
                    Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.outline)
                }
                inner()
            }
        },
    )
}

/**
 * De cuánto a cuánto tiene que dar una fórmula: la barra sobre lo que da con
 * los Pokémon de aquí ([lo] a [hi]) y, debajo, las dos cifras para ponerlas
 * justas ("que llegue a 200"). Una punta en su extremo es "sin límite".
 */
@Composable
fun FormulaRangeControl(
    lo: Double,
    hi: Double,
    decimals: Int,
    range: ValueRange,
    onChange: (ValueRange) -> Unit,
) {
    if (hi - lo < 1e-9) {
        Text(
            "Todos dan ${Formula.format(lo)}: no hay nada que acotar.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    fun pos(v: Double): Float = ((v - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f)
    fun value(p: Float): Double = roundTo(lo + (hi - lo) * p, decimals)
    var bar by remember(range, lo, hi) { mutableStateOf(pos(range.min ?: lo)..pos(range.max ?: hi)) }
    Column(Modifier.fillMaxWidth()) {
        RangeBar(
            value = bar,
            onChange = { bar = it },
            onDone = {
                val a = value(bar.start)
                val b = value(bar.endInclusive)
                onChange(ValueRange(a.takeIf { bar.start > 0.0005f && it > lo }, b.takeIf { bar.endInclusive < 0.9995f && it < hi }))
            },
        )
        Row(Modifier.fillMaxWidth()) {
            Text(Formula.format(lo), style = MaterialTheme.typography.labelSmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(Formula.format(hi), style = MaterialTheme.typography.labelSmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Desde", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            DecimalField(range.min, "—", Modifier.weight(1f)) { v -> onChange(range.copy(min = v)) }
            Spacer(Modifier.width(16.dp))
            Text("hasta", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            DecimalField(range.max, "—", Modifier.weight(1f)) { v -> onChange(range.copy(max = v)) }
        }
    }
}

/**
 * El histograma de lo que da una fórmula: cuántos Pokémon caen en cada tramo.
 * Lo que entra en [range], en el color de la app; lo de fuera, apagado.
 */
@Composable
fun FormulaHistogram(bins: List<FormulaBin>, range: ValueRange, modifier: Modifier = Modifier) {
    val on = MaterialTheme.colorScheme.primary
    val off = MaterialTheme.colorScheme.outlineVariant
    val top = bins.maxOfOrNull { it.count } ?: 0
    Canvas(
        modifier
            .fillMaxWidth()
            .height(72.dp),
    ) {
        if (bins.isEmpty() || top == 0) return@Canvas
        val gap = if (bins.size > 12) 2.dp.toPx() else 4.dp.toPx()
        val w = (size.width - gap * (bins.size - 1)) / bins.size
        bins.forEachIndexed { i, b ->
            if (b.count == 0) return@forEachIndexed
            // Al menos un poco de alto, para que se vea que hay alguno.
            val h = (size.height * b.count / top).coerceAtLeast(2.dp.toPx())
            drawRoundRect(
                color = if (range.admits(b.middle)) on else off,
                topLeft = Offset(i * (w + gap), size.height - h),
                size = Size(w, h),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
        }
    }
}

/** Una tecla del teclado de la fórmula. */
@Composable
private fun Key(text: String, modifier: Modifier = Modifier, strong: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier
            .defaultMinSize(minWidth = 40.dp)
            .height(36.dp)
            .clip(shape)
            .background(if (strong) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
            fontWeight = FontWeight.SemiBold,
            color = if (strong) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

/** Lo que pone cada tecla de las cuentas (con espacios alrededor, salvo los paréntesis y la potencia). */
private val OPERATORS = listOf("+" to " + ", "−" to " − ", "×" to " × ", "÷" to " ÷ ", "(" to "(", ")" to ")", "^" to "^", "≥" to " ≥ ", "≤" to " ≤ ")

/** Mete [token] donde está el cursor (o en lugar de lo seleccionado); [back]: cuántas letras se queda el cursor antes del final. */
internal fun TextFieldValue.insert(token: String, back: Int = 0): TextFieldValue {
    val start = selection.min
    val before = text.substring(0, start)
    val after = text.substring(selection.max)
    var ins = token
    // Sin espacios dobles; y una palabra pegada a otra cosa, separada (así se ve que falta la cuenta).
    if (before.endsWith(" ") && ins.startsWith(" ")) ins = ins.trimStart()
    if (after.startsWith(" ") && ins.endsWith(" ")) ins = ins.trimEnd()
    if (before.isNotEmpty() && (before.last().isLetterOrDigit() || before.last() == ')') && ins.first().isLetter()) ins = " $ins"
    if (before.isEmpty()) ins = ins.trimStart()
    val text = before + ins + after
    val cursor = (before.length + ins.length - back).coerceIn(0, text.length)
    return TextFieldValue(text, TextRange(cursor))
}

/** Borra lo seleccionado o la letra de antes del cursor (y el espacio que quede colgando). */
internal fun TextFieldValue.backspace(): TextFieldValue {
    if (!selection.collapsed) {
        return TextFieldValue(text.removeRange(selection.min, selection.max), TextRange(selection.min))
    }
    val at = selection.start
    if (at == 0) return this
    var from = at - 1
    // " + " se borra entero.
    if (text[from] == ' ' && from > 0 && !text[from - 1].isLetterOrDigit() && text[from - 1] != ')' && text[from - 1] != '(') {
        from--
        if (from > 0 && text[from - 1] == ' ') from--
    }
    return TextFieldValue(text.removeRange(from, at), TextRange(from))
}

/**
 * El teclado de la fórmula: los stats, las cuentas, las funciones y los otros
 * datos, a un toque (lo que se escribe a mano también vale). [onKey] recibe
 * la tecla ya hecha cambio del texto.
 */
@Composable
fun FormulaKeys(onKey: ((TextFieldValue) -> TextFieldValue) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        KeyGroup("Stats") {
            FormulaVar.entries.filter { it.stat }.forEach { v -> Key(v.key, strong = true) { onKey { it.insert(v.key) } } }
        }
        KeyGroup("Cuentas") {
            OPERATORS.forEach { (label, token) -> Key(label) { onKey { it.insert(token) } } }
            Key(",") { onKey { it.insert(", ") } }
            Key("⌫") { onKey { it.backspace() } }
        }
        KeyGroup("Funciones") {
            FormulaFn.entries.forEach { f -> Key(f.key) { onKey { it.insert(f.key + "()", back = 1) } } }
        }
        KeyGroup("Otros datos") {
            FormulaVar.entries.filter { !it.stat }.forEach { v -> Key(v.key) { onKey { it.insert(v.key) } } }
        }
    }
}

@Composable
private fun KeyGroup(title: String, keys: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            title,
            Modifier.padding(bottom = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) { keys() }
    }
}
