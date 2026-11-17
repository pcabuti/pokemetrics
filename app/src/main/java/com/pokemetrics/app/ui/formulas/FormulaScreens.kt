@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.formulas

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.Formula
import com.pokemetrics.app.model.FormulaExample
import com.pokemetrics.app.model.FormulaFn
import com.pokemetrics.app.model.FormulaRef
import com.pokemetrics.app.model.FormulaResult
import com.pokemetrics.app.model.FormulaStats
import com.pokemetrics.app.model.FormulaVar
import com.pokemetrics.app.model.MAX_GEN
import com.pokemetrics.app.model.Metric
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.SortKey
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.StatFormula
import com.pokemetrics.app.model.ValueRange
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.components.FieldLabel
import com.pokemetrics.app.ui.components.Pill
import com.pokemetrics.app.ui.components.PokeImage
import com.pokemetrics.app.ui.components.Section
import com.pokemetrics.app.ui.components.Segmented
import com.pokemetrics.app.ui.theme.tabular

// Tus fórmulas (suyo, 0.19.0: "combinar varios stats, y que lleguen mínimo a
// tanto, o ordenar por suma de stats, o incluso que yo pueda poner una fórmula
// matemática para ordenar... cosas más guays"): la lista de las tuyas y el
// editor, con el teclado de stats, lo que falla en palabras al momento, lo que
// da con los Pokémon de aquí y cómo usarla en la lista (columna, orden, filtro).

/** El verde de "se entiende" (el rojo de la app sería un fallo). */
private val OkGreen = Color(0xFF3A9F55)

/** Tus fórmulas: tocar una la abre; "Nueva fórmula" crea otra. */
@Composable
fun FormulasScreen(vm: DexViewModel, onBack: () -> Unit, onOpen: (Int?) -> Unit) {
    val book by vm.formulaBook.collectAsStateWithLifecycle()
    val layout by vm.layout.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Tus fórmulas") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "intro") {
                Text(
                    "Cuentas con los stats y otros datos de cada Pokémon (At + Vel, máx(At, AtE) + Vel…). " +
                        "Cada una puede ser una columna de la lista, ordenarla y filtrarla.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(book.formulas, key = { it.id }) { f ->
                val info = book.info(f.id)
                val uses = buildList {
                    if (FormulaRef(f.id) in layout.columns) add("Columna")
                    if (query.sortFormula == f.id) add(if (query.descending) "Ordena la lista ↓" else "Ordena la lista ↑")
                    query.formulaRanges[f.id]?.takeIf { !it.isEmpty }?.let { add("Filtra: ${it.text()}") }
                }
                Surface(
                    onClick = { onOpen(f.id) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(f.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            f.text,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val lo = info?.lo
                        val hi = info?.hi
                        val reach = if (lo != null && hi != null) "Da de ${Formula.format(lo)} a ${Formula.format(hi)}" else "No da nada aquí"
                        Text(
                            (listOf(reach) + uses).joinToString(" · "),
                            Modifier.padding(top = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item(key = "new") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpen(null) }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text("Nueva fórmula", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

/**
 * Crear o cambiar una fórmula ([id] null: nueva). Arriba se escribe (o se
 * toca el teclado de stats) y dice al momento qué falla; debajo, lo que da con
 * los Pokémon de aquí y cómo se usa en la lista. Todo se guarda al salir.
 */
@Composable
fun FormulaScreen(vm: DexViewModel, id: Int?, onBack: () -> Unit, onOpenMon: (Int) -> Unit) {
    val formulas by vm.formulas.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val layout by vm.layout.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val existing = remember(id) { formulas.firstOrNull { it.id == id } }

    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val t = existing?.text.orEmpty()
        mutableStateOf(TextFieldValue(t, TextRange(t.length)))
    }
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    // Cómo se usa en la lista: una nueva sale como columna y ordenándola (para verla al volver).
    var asColumn by rememberSaveable { mutableStateOf(existing == null || FormulaRef(existing.id) in layout.columns) }
    var sortHere by rememberSaveable { mutableStateOf(existing == null || query.sortFormula == existing.id) }
    var descending by rememberSaveable {
        mutableStateOf(if (existing != null && query.sortFormula == existing.id) query.descending else true)
    }
    var rangeMin by rememberSaveable { mutableStateOf(existing?.let { query.formulaRanges[it.id]?.min }) }
    var rangeMax by rememberSaveable { mutableStateOf(existing?.let { query.formulaRanges[it.id]?.max }) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }

    val result = remember(field.text) { Formula.compile(field.text) }
    val compiled = (result as? FormulaResult.Ok)?.formula
    val error = (result as? FormulaResult.Bad)?.error?.takeIf { field.text.isNotBlank() }
    val d = dex
    val gen = if (d != null) ctx.effectiveGen(d) else MAX_GEN
    val species = remember(mons) { mons.filter { !it.isForm } }
    val stats = remember(compiled, species) { compiled?.let { FormulaStats.of(it, species) } }
    val range = ValueRange(rangeMin, rangeMax)

    fun commit() {
        if (compiled == null) return
        val fid = vm.saveFormula(existing?.id, name, field.text)
        val ref = FormulaRef(fid)
        vm.updateLayout { l ->
            when {
                asColumn && ref !in l.columns -> l.toggle(ref)
                !asColumn && ref in l.columns -> l.toggle(ref)
                else -> l
            }
        }
        vm.updateQuery { q ->
            val sorted = when {
                sortHere -> q.sortedBy(SortKey.ByFormula(fid), descending)
                q.sortFormula == fid -> q.sortedBy(SortKey.ByMetric(Metric.NATIONAL), false)
                else -> q
            }
            sorted.copy(formulaRanges = if (range.isEmpty) sorted.formulaRanges - fid else sorted.formulaRanges + (fid to range))
        }
    }

    // Salir guarda; si la fórmula tiene un fallo, se pregunta antes (no se pierde sin querer).
    fun leave() {
        when {
            compiled != null -> {
                commit()
                onBack()
            }
            field.text.isBlank() || field.text.trim() == existing?.text -> onBack()
            else -> confirmLeave = true
        }
    }
    BackHandler { leave() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "Nueva fórmula" else "Tu fórmula") },
                navigationIcon = {
                    IconButton(onClick = { leave() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver") }
                },
                actions = {
                    if (existing != null) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Borrar la fórmula")
                        }
                    }
                    TextButton(
                        onClick = {
                            commit()
                            onBack()
                        },
                        enabled = compiled != null,
                    ) { Text("Guardar") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section("La fórmula", subtitle = "Con los stats y otros datos de cada Pokémon; se calcula para todos al momento.") {
                OutlinedTextField(
                    value = field,
                    onValueChange = { field = it },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                    placeholder = { Text("At + Vel", style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace)) },
                    isError = error != null,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                )
                Spacer(Modifier.height(6.dp))
                when {
                    error != null -> {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                modifier = Modifier
                                    .padding(top = 1.dp, end = 6.dp)
                                    .size(18.dp),
                                tint = MaterialTheme.colorScheme.error,
                            )
                            Column {
                                Text(error.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                                errorText(field.text, error.start, error.end)?.let {
                                    Text(it, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
                                }
                            }
                        }
                    }
                    compiled != null && stats != null -> {
                        val lo = stats.lo
                        val hi = stats.hi
                        Text(
                            buildAnnotatedString {
                                withStyle(SpanStyle(color = OkGreen, fontWeight = FontWeight.Bold)) { append("✓ ") }
                                append(
                                    if (lo != null && hi != null) "Con los Pokémon de aquí da de ${Formula.format(lo)} a ${Formula.format(hi)}."
                                    else "Se entiende, pero aquí no da nada con ninguno.",
                                )
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    else -> Text(
                        "Toca las teclas de abajo o escríbela: At + Vel, máx(At, AtE) + Vel, PS × Df / 100…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(14.dp))
                FormulaKeys { change -> field = change(field) }
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = { showHelp = !showHelp }) {
                    Text(if (showHelp) "Ocultar qué es cada cosa" else "Qué es cada cosa")
                }
                if (showHelp) FormulaHelp(gen)
                FieldLabel("Ejemplos", hint = "Un toque pone la fórmula (y su nombre, si no le has puesto uno).")
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FormulaExample.entries.forEach { ex ->
                        Pill(ex.title, selected = field.text.trim() == ex.text) {
                            field = TextFieldValue(ex.text, TextRange(ex.text.length))
                            if (name.isBlank() || FormulaExample.entries.any { it.formulaName == name }) name = ex.formulaName
                        }
                    }
                }
                FieldLabel("Nombre", hint = "Corto: es la cabecera de su columna en la lista.")
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(16) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(StatFormula.defaultName(field.text).ifEmpty { "At+Vel" }) },
                    singleLine = true,
                )
            }

            if (compiled != null && stats != null && stats.ranked.isNotEmpty()) {
                FormulaPreviewCard(stats, range, d?.let { ctx.label(it) }, onOpenMon)
            }

            if (compiled != null) {
                Section("En la lista", subtitle = "Se guarda al salir.") {
                    SwitchLine("Como columna", "A la derecha, con las demás (se cambia de sitio en Columnas)", asColumn) { asColumn = it }
                    SwitchLine("Ordenar la lista por ella", null, sortHere) { sortHere = it }
                    if (sortHere) {
                        Segmented(
                            listOf(true to "De más a menos", false to "De menos a más"),
                            descending,
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 8.dp),
                        ) { descending = it }
                    }
                    val lo = stats?.lo
                    val hi = stats?.hi
                    if (stats != null && lo != null && hi != null) {
                        FieldLabel("Que dé", hint = "Para filtrar: solo los que lleguen a tanto (o se queden por debajo). Vacío: sin límite.")
                        FormulaRangeControl(lo, hi, stats.decimals, range) { r ->
                            rangeMin = r.min
                            rangeMax = r.max
                        }
                        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (range.isEmpty) "Sin filtrar: salen los ${stats.ranked.size}."
                                else "Salen ${stats.count(range)} de ${stats.ranked.size}.",
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (range.isEmpty) FontWeight.Normal else FontWeight.SemiBold,
                                color = if (range.isEmpty) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                            )
                            if (!range.isEmpty) {
                                TextButton(onClick = {
                                    rangeMin = null
                                    rangeMax = null
                                }) { Text("Quitar") }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("¿Borrar «${existing.name}»?") },
            text = { Text("Se quitan también su columna, su filtro y el orden por ella.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.deleteFormula(existing.id)
                    onBack()
                }) { Text("Borrar") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("La fórmula tiene un fallo") },
            text = {
                Text(
                    (error?.message?.let { "$it\n\n" } ?: "") +
                        if (existing == null) "Si sales, no se guarda." else "Si sales, se queda como estaba.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    onBack()
                }) { Text("Salir") }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Seguir") } },
        )
    }
}

/** La fórmula con lo que falla resaltado (null si no se puede señalar). */
@Composable
private fun errorText(text: String, start: Int, end: Int): AnnotatedString? {
    if (start >= text.length || end <= start) return null
    val color = MaterialTheme.colorScheme.errorContainer
    val on = MaterialTheme.colorScheme.onErrorContainer
    return buildAnnotatedString {
        append(text.substring(0, start))
        withStyle(SpanStyle(background = color, color = on, fontWeight = FontWeight.Bold)) {
            append(text.substring(start, end.coerceAtMost(text.length)))
        }
        append(text.substring(end.coerceAtMost(text.length)))
    }
}

/** Una línea con interruptor (y, si hace falta, una aclaración debajo). */
@Composable
private fun SwitchLine(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * Lo que da con los Pokémon de aquí: el histograma (lo que entra en "Que dé",
 * en color), de cuánto a cuánto y la mediana, y los que más y los que menos.
 */
@Composable
private fun FormulaPreviewCard(stats: FormulaStats, range: ValueRange, where: String?, onOpenMon: (Int) -> Unit) {
    val count = stats.ranked.size + stats.missing
    Section("Con los Pokémon de aquí", subtitle = listOfNotNull("$count Pokémon", where).joinToString(" · ")) {
        FormulaHistogram(stats.bins(), range)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            val lo = stats.lo
            val hi = stats.hi
            val median = stats.median
            if (lo != null && hi != null && median != null) {
                Text("Mín. ${Formula.format(lo)}", style = MaterialTheme.typography.labelMedium.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text("Mediana ${Formula.format(median)}", style = MaterialTheme.typography.labelMedium.tabular(), fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text("Máx. ${Formula.format(hi)}", style = MaterialTheme.typography.labelMedium.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (stats.missing > 0) {
            Text(
                "${stats.missing} no dan nada (dividir entre 0, la raíz de algo negativo o datos que no hay en esta generación).",
                Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                RankTitle("Los que más")
                stats.ranked.take(5).forEach { (m, v) -> RankRow(m, v, onOpenMon) }
            }
            Column(Modifier.weight(1f)) {
                RankTitle("Los que menos")
                stats.ranked.takeLast(5).reversed().forEach { (m, v) -> RankRow(m, v, onOpenMon) }
            }
        }
    }
}

@Composable
private fun RankTitle(text: String) {
    Text(
        text,
        Modifier.padding(bottom = 2.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun RankRow(m: Mon, v: Double, onOpen: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onOpen(m.id) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PokeImage(Sprites.icon(m.id, m.gen), Modifier.size(28.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            m.name,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(Formula.format(v), style = MaterialTheme.typography.bodyMedium.tabular(), fontWeight = FontWeight.SemiBold)
    }
}

/** Qué es cada cosa del teclado (y cómo se escriben las cuentas). */
@Composable
private fun FormulaHelp(gen: Int) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        HelpLine("+ − × ÷", "sumar, restar, multiplicar y dividir; ^, elevar (Vel^2). Se puede escribir * y /.")
        HelpLine("( )", "lo de dentro, primero: (Df + DfE) / 2")
        HelpLine("> < ≥ ≤ = ≠", "da 1 si se cumple y 0 si no: (At ≥ 100) + (Vel ≥ 100) cuenta cuántos llegan")
        HelpLine("1,5 o 1.5", "decimales; entre las cosas de una función, coma y espacio: máx(At, AtE)")
        FormulaVar.entries.forEach { v ->
            HelpLine(v.key, if (gen == 1 && (v == FormulaVar.SP_ATTACK || v == FormulaVar.SP_DEFENSE)) "el Especial (Gen 1)" else v.label)
        }
        FormulaFn.entries.forEach { f -> HelpLine(f.key + "( )", f.help) }
        Text(
            "Sin mayúsculas ni acentos también vale (max, raiz), y los nombres largos (Ataque, Velocidad).",
            Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HelpLine(key: String, text: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            key,
            Modifier.width(118.dp),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            fontWeight = FontWeight.Bold,
        )
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
    }
}
