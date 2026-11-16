package com.pokemetrics.app.ui.builds

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pokemetrics.app.data.ItemJson
import com.pokemetrics.app.model.BuildCalc
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.TextSearch
import com.pokemetrics.app.ui.components.PokeImage
import com.pokemetrics.app.ui.components.TypeBadges
import kotlin.math.roundToInt

/** La potencia final como se enseña: entera (o una raya). */
internal fun powerText(x: Double?): String = x?.roundToInt()?.toString() ?: "—"

/** Un multiplicador: "×1,5". */
internal fun timesText(x: Double): String = "×" + BuildCalc.decimal(x)

/** Los colores de los juegos para lo que sube y baja la naturaleza. */
internal val NatureUp = Color(0xFFE0524A)
internal val NatureDown = Color(0xFF4A86E8)

/**
 * Lo que hace un objeto con la potencia en una generación, en palabras
 * ("×1,2 a los de tipo Acero y Dragón (solo Dialga)"); null si no hace nada
 * con ella.
 */
internal fun itemEffect(item: ItemJson, gen: Int, dex: Dex): String? {
    val power = item.power.filter { gen in it }
    if (power.isEmpty()) return null
    val parts = ArrayList<String>()
    // Los de tipo, juntos por multiplicador (las esferas dan a dos tipos).
    power.filter { it.kind == "type" }.groupBy { it.times }.forEach { (x, list) ->
        val names = list.mapNotNull { p -> p.arg?.let { dex.type(it).name } }
        parts += "${timesText(x / 100.0)} a los de tipo ${names.joinToString(" y ")}"
    }
    for (p in power) {
        val x = timesText(p.times / 100.0)
        when (p.kind) {
            "gem" -> parts += "$x al primer ataque de tipo ${p.arg?.let { dex.type(it).name }} (se gasta)"
            "phys" -> parts += "$x a los físicos"
            "spec" -> parts += "$x a los especiales"
            "atk" -> parts += "Ataque $x"
            "spa" -> parts += "At. Esp. $x"
            "all" -> parts += "$x a sus ataques"
            "dmg" -> parts += "$x al daño"
            "se" -> parts += "$x a los superefectivos"
        }
    }
    var text = parts.joinToString(" · ")
    ITEM_NOTES[item.k]?.let { text += " · $it" }
    if (item.users.isNotEmpty()) {
        text += " (solo " + item.users.mapNotNull { dex.species[it]?.n }.joinToString(" y ") + ")"
    }
    return text
}

/** Lo que hay que saber además de los números. */
private val ITEM_NOTES = mapOf(
    "choice-band" to "solo puede usar el primer movimiento que elija",
    "choice-specs" to "solo puede usar el primer movimiento que elija",
    "life-orb" to "pierde un 10 % de sus PS cada vez que hace daño",
)

/**
 * Buscar un Pokémon por nombre o número (los que empiezan así, primero) y
 * elegirlo de la lista que sale.
 */
@Composable
internal fun MonSearch(mons: List<Mon>, placeholder: String = "Nombre o número", max: Int = 8, onPick: (Mon) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        singleLine = true,
    )
    val needle = TextSearch.normalize(text)
    if (needle.isEmpty()) return
    val number = text.trim().toIntOrNull()
    val found = mons.filter { TextSearch.matches(it, needle, number) }
        .sortedBy { if (TextSearch.normalize(it.displayName).startsWith(needle)) 0 else 1 }
        .take(max)
    Spacer(Modifier.height(6.dp))
    if (found.isEmpty()) {
        Text("Ninguno se llama así.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    found.forEach { m ->
        MonPickRow(m) {
            text = ""
            onPick(m)
        }
    }
}

/** Un Pokémon para elegir: su icono, su nombre, su número y sus tipos. */
@Composable
internal fun MonPickRow(m: Mon, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PokeImage(Sprites.icon(m.id, m.gen), Modifier.size(32.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                m.displayName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("Nº ${m.number}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TypeBadges(m.types, compact = true, link = false)
    }
}

/**
 * Un número que se escribe (IV, EV, nivel): pequeño, con borde, centrado y
 * con teclado numérico. Lo que se sale de [range] se queda en el borde; al
 * dejarlo vacío y salir, vuelve a lo que había.
 */
@Composable
/** Como [NumberField], pero puede quedar vacío ("?": no se sabe). */
@Composable
internal fun OptionalNumberField(value: Int?, range: IntRange, modifier: Modifier = Modifier, onChange: (Int?) -> Unit) {
    var text by remember(value) { mutableStateOf(value?.toString() ?: "") }
    val shape = RoundedCornerShape(8.dp)
    BasicTextField(
        value = text,
        onValueChange = { t ->
            val digits = t.filter(Char::isDigit).take(range.last.toString().length)
            text = digits
            onChange(digits.toIntOrNull()?.coerceIn(range))
        },
        modifier = modifier
            .height(30.dp)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .onFocusChanged { if (!it.isFocused) text = value?.toString() ?: "" },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
            fontFeatureSettings = "tnum",
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (text.isEmpty()) Text("?", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                inner()
            }
        },
    )
}

@Composable
internal fun NumberField(value: Int, range: IntRange, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    val shape = RoundedCornerShape(8.dp)
    BasicTextField(
        value = text,
        onValueChange = { t ->
            val digits = t.filter(Char::isDigit).take(range.last.toString().length)
            text = digits
            digits.toIntOrNull()?.let { onChange(it.coerceIn(range)) }
        },
        modifier = modifier
            .height(30.dp)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .onFocusChanged { if (!it.isFocused) text = value.toString() },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
            fontFeatureSettings = "tnum",
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { inner() }
        },
    )
}
