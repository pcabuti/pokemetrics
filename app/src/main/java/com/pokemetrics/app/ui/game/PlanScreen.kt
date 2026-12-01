@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pokemetrics.app.ui.game

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pokemetrics.app.model.AskAnswer
import com.pokemetrics.app.model.BreedDetail
import com.pokemetrics.app.model.ChildJudge
import com.pokemetrics.app.model.ChildVerdict
import com.pokemetrics.app.model.NewChild
import com.pokemetrics.app.model.VerdictKind
import com.pokemetrics.app.model.UsefulChild
import com.pokemetrics.app.model.SureIv
import com.pokemetrics.app.model.RecipeStage
import com.pokemetrics.app.model.RecipeParent
import com.pokemetrics.app.model.StatRead
import com.pokemetrics.app.model.ChildSeen
import com.pokemetrics.app.model.Characteristic
import com.pokemetrics.app.model.JudgeSaid
import com.pokemetrics.app.model.IvDeduce
import com.pokemetrics.app.model.BreedItems
import com.pokemetrics.app.model.BreedIv
import com.pokemetrics.app.model.BreedParent
import com.pokemetrics.app.model.BreedPlan
import com.pokemetrics.app.model.BreedPlanner
import com.pokemetrics.app.model.BreedRules
import com.pokemetrics.app.model.BreedTarget
import com.pokemetrics.app.model.BreedTimes
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.GameContext
import com.pokemetrics.app.model.IvRange
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.MonLearnWay
import com.pokemetrics.app.model.MonRoute
import com.pokemetrics.app.model.Nature
import com.pokemetrics.app.model.PlanAsk
import com.pokemetrics.app.model.PlanOption
import com.pokemetrics.app.model.PlanStep
import com.pokemetrics.app.model.StepLook
import com.pokemetrics.app.model.Progress
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.StepKind
import com.pokemetrics.app.model.TextSearch
import com.pokemetrics.app.ui.DexViewModel
import com.pokemetrics.app.ui.builds.MonSearch
import com.pokemetrics.app.ui.builds.NatureGrid
import com.pokemetrics.app.ui.builds.NumberField
import com.pokemetrics.app.ui.builds.OptionalNumberField
import com.pokemetrics.app.ui.components.FieldLabel
import com.pokemetrics.app.ui.components.MedalTrack
import com.pokemetrics.app.ui.components.Pill
import com.pokemetrics.app.ui.components.PokeImage
import com.pokemetrics.app.ui.components.Section
import com.pokemetrics.app.ui.components.TitleAction
import com.pokemetrics.app.ui.components.Segmented
import com.pokemetrics.app.ui.theme.tabular
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val STATS = listOf("PS", "At", "Df", "AtE", "DfE", "Vel")


/**
 * La página de un plan de cría (0.17.0): lo que quieres (Pokémon, sexo,
 * naturalezas que te valen, habilidad, IV con lo que te conformas y
 * movimientos), lo que tienes (medallas, objetos, tus Pokémon) y el plan: el
 * tiempo esperado, los pasos en orden con su probabilidad y su tiempo, qué
 * crías quedarse, las otras formas, lo que te cuesta cada condición y lo que
 * se supone que tardas en cada cosa. Cada paso se marca hecho apuntando lo
 * conseguido en Tus Pokémon: el plan se rehace con ello.
 */
@Composable
fun PlanScreen(
    vm: DexViewModel,
    id: Long,
    onBack: () -> Unit,
    onOpenZone: (Int) -> Unit,
    onOpenMon: (Int) -> Unit,
) {
    val dex by vm.dex.collectAsStateWithLifecycle()
    val ctx by vm.context.collectAsStateWithLifecycle()
    val mons by vm.mons.collectAsStateWithLifecycle()
    val plans by vm.plans.collectAsStateWithLifecycle()
    val result by vm.planResult.collectAsStateWithLifecycle()
    val busy by vm.planBusy.collectAsStateWithLifecycle()
    val items by vm.breedItems.collectAsStateWithLifecycle()
    val badges by vm.badges.collectAsStateWithLifecycle()
    val times by vm.breedTimes.collectAsStateWithLifecycle()
    val learnerRoutes by vm.learnerRoutes.collectAsStateWithLifecycle()
    val candies by vm.rareCandies.collectAsStateWithLifecycle()
    val builds by vm.builds.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf<AddPrefill?>(null) }
    // "Cría nueva" (0.18.2): la especie que nace.
    var judging by remember { mutableStateOf<Int?>(null) }

    DisposableEffect(id) {
        vm.openPlan(id)
        onDispose { vm.openPlan(null) }
    }
    val spec = plans.firstOrNull { it.id == id }
    val d = dex
    val byId = remember(mons) { mons.associateBy { it.id } }
    val target = spec?.target
    val mon = target?.let { byId[it.mon] }
    val plan = result?.takeIf { it.first == id }?.second
    val game = ctx.game
    val update: ((BreedTarget) -> BreedTarget) -> Unit = { change -> vm.updatePlan(id, change) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás") }
                },
                title = {
                    Column {
                        Text(
                            mon?.displayName ?: "Plan",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (d != null) {
                            Text(
                                "Plan de cría · ${ctx.label(d)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Más") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Borrar el plan") }, onClick = {
                                menu = false
                                vm.deletePlan(id)
                                onBack()
                            })
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (d == null || mons.isEmpty() || spec == null || target == null) {
            Box(
                Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                if (spec == null && d != null) Text("Este plan ya no existe.") else CircularProgressIndicator()
            }
            return@Scaffold
        }
        // Lo que puede tener el Pokémon (para elegir movimientos): se calcula aparte.
        val routes by produceState<Map<Int, List<MonRoute>>?>(null, mon?.id, learnerRoutes) {
            val r = learnerRoutes
            val m = mon
            value = if (r == null || m == null) null else withContext(Dispatchers.Default) { r(m.id) }
        }
        val gen = mon?.gen ?: 5
        // Contestar lo que falta saber de lo tuyo (arriba del plan o en el paso que sobraría): se apunta en Tus
        // Pokémon y el plan se rehace.
        val answerAsk: (PlanAsk, AskAnswer) -> Unit = { ask, answer ->
            vm.updateBuild(ask.buildId) { b ->
                when {
                    answer.gender != null -> b.copy(gender = answer.gender)
                    answer.ability != null -> b.copy(ability = answer.ability)
                    else -> b
                }
            }
        }
        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "quieres") {
                TargetCard(target, mon, mons, d, routes, gen, update)
            }
            item(key = "tienes") {
                HaveCard(
                    game = game,
                    gameName = ctx.label(d),
                    items = game?.let { items[it] }.orEmpty(),
                    badges = game?.let { badges[it] },
                    gen = gen,
                    onBadges = { step -> game?.let { vm.setBadges(it, step) } },
                    onItem = { key -> game?.let { vm.toggleBreedItem(it, key) } },
                    onAdd = { adding = AddPrefill(null, null, emptyList()) },
                    candies = game?.let { candies[it] },
                    onCandies = { n -> game?.let { vm.setRareCandies(it, n) } },
                    owned = builds.filter { it.mine }.mapNotNull { b ->
                        val m = byId[b.mon] ?: return@mapNotNull null
                        b.id to ((b.nick ?: m.name) + when (b.gender) {
                            'F' -> " ♀"
                            'M' -> " ♂"
                            else -> ""
                        })
                    },
                    daycare = target.daycare,
                    onDaycare = { ids -> update { it.copy(daycare = ids) } },
                )
            }
            // Lo que falta saber de lo tuyo (0.18.1): se contesta aquí mismo y el plan (debajo) se rehace.
            if (plan != null && plan.asks.isNotEmpty()) {
                item(key = "preguntas") { AsksCard(plan.asks, answerAsk) }
            }
            item(key = "plan") { PlanHeader(plan, busy) }
            // Mientras se recalcula, lo de antes del cambio, en gris (0.21.6).
            val fade = Modifier.alpha(if (busy && plan != null) 0.4f else 1f)
            val best = plan?.best
            if (best != null) {
                itemsIndexed(best.steps, key = { i, s -> "paso$i-${s.title}" }) { i, s ->
                    Box(fade) {
                    StepCard(
                        n = i + 1,
                        step = s,
                        option = best,
                        onZone = s.zone?.let { z -> { onOpenZone(z) } },
                        onMon = s.mon?.let { m -> { onOpenMon(m) } },
                        onDone = (if (s.kind == StepKind.BREED && plan?.judge != null) ({ judging = s.mon ?: mon?.id }) else null)
                            ?: doneAction(s, target, mon, plan) { prefill -> adding = prefill }
                            ?: if (s.kind == StepKind.ITEM && game != null) ({ vm.toggleBreedItem(game, BreedItems.EVERSTONE) }) else null
                            ?: teachDone(s, vm),
                        doneLabel = when (s.kind) {
                            StepKind.ITEM -> "Ya la tengo"
                            StepKind.BREED -> if (plan?.judge != null) "Cría nueva" else "Apuntar una cría buena"
                            StepKind.TEACH -> "Ya lo sabe"
                            else -> "Ya lo tengo"
                        },
                        onAnswer = answerAsk,
                    )
                    }
                }
            }
            // La receta, fase a fase (0.21.0).
            val recipe = best?.breed
            if (recipe != null && recipe.recipe.isNotEmpty()) {
                item(key = "receta") { Box(fade) { RecipeCard(recipe) } }
            }
            if (plan != null && plan.unused.isNotEmpty()) {
                item(key = "no-usado") { Box(fade) { UnusedCard(plan.unused) } }
            }
            if (plan != null && plan.later.isNotEmpty()) {
                item(key = "despues") { Box(fade) { LaterCard(plan.later, (best?.steps?.size ?: 0) + 1) } }
            }
            if (plan != null && plan.others.isNotEmpty()) {
                item(key = "otras") { Box(fade) { OthersCard(best, plan.others) } }
            }
            if (plan != null && plan.costs.isNotEmpty() && best != null) {
                item(key = "cuesta") { Box(fade) { CostsCard(best.seconds, plan) } }
            }
            if (plan != null && plan.notes.isNotEmpty()) {
                item(key = "notas") { Box(fade) { NotesCard(plan.notes) } }
            }
            item(key = "tardas") { TimesCard(times, vm::setBreedTimes) }
            item(key = "como") { HowCard(gen) }
        }
    }

    val judge = plan?.judge
    val childMon = judging?.let { c -> mons.firstOrNull { it.id == c } }
    val judged = target
    if (judge != null && childMon != null && judged != null) {
        NewChildDialog(
            child = childMon,
            target = judged,
            judge = judge,
            useful = plan?.best?.breed?.useful.orEmpty(),
            sure = plan?.best?.breed?.usefulSure,
            hasJudge = game == GameContext.WHITE,
            candies = game?.let { candies[it] },
            onCandies = { n -> game?.let { vm.setRareCandies(it, n) } },
            onDismiss = { judging = null },
            onKeep = { c, removeOld, verdict ->
                val g = when (childMon.genderRate) {
                    0 -> 'M'
                    8 -> 'F'
                    -1 -> null
                    else -> c.gender
                }
                val newId = vm.addChild(
                    mon = childMon.id,
                    gender = g,
                    nature = c.nature,
                    ability = c.ability ?: childMon.abilities.filter { !it.hidden }.map { it.id }.distinct().singleOrNull(),
                    ranges = verdict.ivRanges,
                    moves = plan?.eggMoves.orEmpty(),
                    removeId = if (removeOld) verdict.replaces else null,
                )
                // Si ocupa el sitio de uno de la guardería, ahora está ella.
                val out = verdict.replaces
                if (verdict.kind == VerdictKind.KEEP && out != null && out in judged.daycare) {
                    update { t -> t.copy(daycare = t.daycare.map { d -> if (d == out) newId else d }) }
                }
                judging = null
            },
        )
    }

    adding?.let { pre ->
        AddMineDialog(
            prefill = pre,
            mons = mons,
            eggMoves = d?.let { dx -> plan?.eggMoves.orEmpty().map { it to dx.moveName(it) } }.orEmpty(),
            onDismiss = { adding = null },
            onSave = { a ->
                a.mon?.let { m -> vm.addMine(m, a.gender, a.nature, a.ability, a.ivs, a.moves, a.otherOt) }
                adding = null
            },
        )
    }
}

/**
 * "Cría nueva" (suyo, 0.18.2: "añade botón de cría nueva y que me diga si descartarla o no; si la descarto, que no
 * me la meta en Mis Pokémon"): apuntas lo que ves al nacer y el plan dice qué hacer. Descartar no apunta nada;
 * quedártela la pone en Tus Pokémon (y, si sustituye a uno tuyo y lo pides, ese sale). Desde la 0.20.0 (suyo: "poder
 * simplemente poner los stats, naturaleza y sexo y la app ya me diga si debo investigar más o qué debo hacer"), con
 * sus stats, su característica y lo que dice el juez, el plan saca sus IV; y arriba, qué crías te sirven.
 */
@Composable
internal fun NewChildDialog(
    child: Mon,
    target: BreedTarget,
    judge: ChildJudge,
    useful: List<UsefulChild>,
    sure: SureIv?,
    hasJudge: Boolean,
    candies: Int?,
    onCandies: (Int?) -> Unit,
    onDismiss: () -> Unit,
    onKeep: (NewChild, Boolean, ChildVerdict) -> Unit,
) {
    var value by remember { mutableStateOf(NewChild(null, null, null, emptyMap())) }
    var removeOld by remember { mutableStateOf(false) }
    val verdict = remember(value, candies) { judge.verdict(value.copy(candies = candies)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cría nueva") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                NewChildForm(value, child, target, verdict, removeOld, { value = it }, { removeOld = it }, useful, hasJudge, candies, onCandies, sure)
            }
        },
        confirmButton = {
            TextButton(
                enabled = verdict.kind != VerdictKind.NEED_INFO,
                onClick = { onKeep(value, removeOld, verdict) },
            ) { Text(if (verdict.kind == VerdictKind.FINAL) "Apuntarla" else "Quedármela") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Descartar") } },
    )
}

/** Los nombres largos de los stats, como los dice el juez. */
private val LONG_STATS = listOf("PS", "Ataque", "Defensa", "Ataque Especial", "Defensa Especial", "Velocidad")

/** El formulario de [NewChildDialog] y lo que dice el plan, aparte para verlo en las capturas. */
@Composable
internal fun NewChildForm(
    value: NewChild,
    child: Mon,
    target: BreedTarget,
    verdict: ChildVerdict,
    removeOld: Boolean,
    onChange: (NewChild) -> Unit,
    onRemoveOld: (Boolean) -> Unit,
    useful: List<UsefulChild> = emptyList(),
    hasJudge: Boolean = false,
    candies: Int? = null,
    onCandies: ((Int?) -> Unit)? = null,
    sure: SureIv? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PokeImage(Sprites.icon(child.id, child.gen), Modifier.size(40.dp))
        Spacer(Modifier.width(8.dp))
        Text("Un ${child.name} recién nacido", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
    // Lo que se busca (0.20.0, suyo: "no sé qué es lo que espera la app").
    val serves = useful.filter { it.kind != VerdictKind.DISCARD }
    if (serves.isNotEmpty()) {
        FieldLabel("Te sirve si es")
        sure?.let { SureLine(it, Modifier.padding(bottom = 4.dp)) }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { serves.forEach { UsefulRow(it, compact = true) } }
    }
    if (child.genderRate in 1..7) {
        FieldLabel("Sexo")
        Segmented(listOf<Pair<Char?, String>>('M' to "Macho", 'F' to "Hembra"), value.gender, Modifier.fillMaxWidth()) {
            onChange(value.copy(gender = it))
        }
    }
    FieldLabel("Naturaleza", hint = value.nature?.label ?: "La de su ficha: con ella leo sus stats.")
    NatureGrid(value.nature) { n -> onChange(value.copy(nature = if (value.nature == n) null else n)) }
    val abilities = child.abilities.filter { !it.hidden }.distinctBy { it.id }
    if (target.ability != null && abilities.size > 1) {
        FieldLabel("Habilidad")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            abilities.forEach { a -> Pill(a.name, value.ability == a.id) { onChange(value.copy(ability = if (value.ability == a.id) null else a.id)) } }
        }
    }
    val wanted = target.ivs.indices.filter { !target.ivs[it].any }
    val seen = value.seen
    val setSeen: (ChildSeen) -> Unit = { onChange(value.copy(seen = it)) }
    if (wanted.isNotEmpty()) {
        FieldLabel("Sus stats", hint = "Los de su ficha, sin haber combatido. Recién nacida, a nivel 1.")
        Row(Modifier.padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Nivel", Modifier.width(76.dp), style = MaterialTheme.typography.bodyMedium)
            NumberField(seen.level, 1..100, Modifier.width(52.dp)) { setSeen(seen.copy(level = it)) }
        }
        wanted.forEach { s ->
            val read = verdict.reads[s]
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${STATS[s]} ${target.ivs[s].label}", Modifier.width(76.dp), style = MaterialTheme.typography.bodyMedium)
                OptionalNumberField(seen.stats[s], 1..999, Modifier.width(52.dp)) { v ->
                    setSeen(seen.copy(stats = if (v == null) seen.stats - s else seen.stats + (s to v)))
                }
                Spacer(Modifier.width(8.dp))
                if (read?.deduced == true && read.good != null) {
                    ReadChip(read.good, Modifier.weight(1f))
                } else {
                    Segmented(listOf<Pair<Boolean?, String>>(null to "?", true to "Vale", false to "No vale"), value.good[s], Modifier.weight(1f)) { ok ->
                        onChange(value.copy(good = if (ok == null) value.good - s else value.good + (s to ok)))
                    }
                }
            }
            val under = listOfNotNull(read?.possible, read?.hint).joinToString(" · ")
            if (under.isNotEmpty()) {
                Text(
                    under,
                    Modifier.padding(start = 76.dp, top = 2.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        FieldLabel("Característica", hint = "En su ficha, con la naturaleza. Si no la miras, déjala.")
        CharacteristicPicker(seen.characteristic) { setSeen(seen.copy(characteristic = it)) }
        if (hasJudge) JudgeInput(seen.judge ?: JudgeSaid()) { j -> setSeen(seen.copy(judge = j.takeIf { !it.empty })) }
    }
    // Lo que dice el plan.
    val (bg, fg) = when (verdict.kind) {
        VerdictKind.FINAL -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
        VerdictKind.KEEP -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        VerdictKind.DISCARD -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }
    Surface(Modifier.fillMaxWidth().padding(top = 14.dp), shape = RoundedCornerShape(12.dp), color = bg) {
        Column(Modifier.padding(12.dp)) {
            Text(verdict.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = fg)
            verdict.lines.forEach { Text(it, Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodyMedium, color = fg) }
            verdict.against?.let {
                Text(it, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.8f))
            }
        }
    }
    if (verdict.checks.isNotEmpty()) {
        Surface(Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(12.dp)) {
                Text("Cómo saberlo", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                // Los caramelos, aquí mismo: cambian lo que se puede ver subiéndola (0.20.0).
                if (onCandies != null && verdict.checks.any { "nivel" in it }) CandiesRow(candies, onCandies)
                verdict.checks.forEach { line ->
                    val sub = line.startsWith("A nivel ")
                    Text(
                        (if (sub) "– " else "• ") + line,
                        Modifier.padding(start = if (sub) 14.dp else 0.dp, top = 3.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
    // Lo que se apunta si te la quedas (0.21.3, suyo: "no se les pasa bien toda la info, los IV, márgenes"): lo
    // mismo que luego sale en su ficha de Tus Pokémon.
    if (verdict.kind != VerdictKind.NEED_INFO) {
        Surface(Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Si te la quedas, se apunta así", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    value.nature?.let { NatureChip(it) }
                }
                IvCells((0 until 6).map { verdict.ivRanges[it] ?: 0..31 }, value.nature, Modifier.padding(top = 6.dp))
                Text(
                    "En Tus Pokémon, recién nacida (nivel 1), con sus movimientos huevo.",
                    Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (verdict.replaces != null && verdict.replacedName != null && verdict.kind == VerdictKind.KEEP) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Quitar a ${verdict.replacedName} de Tus Pokémon", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(checked = removeOld, onCheckedChange = onRemoveOld)
        }
    }
}

/** Lo que dicen sus stats de un IV: "Vale" o "No vale", sin tocar (sale de lo que ves). */
@Composable
private fun ReadChip(good: Boolean, modifier: Modifier) {
    Surface(
        modifier.height(32.dp),
        shape = RoundedCornerShape(8.dp),
        color = if (good) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                if (good) "Vale" else "No vale",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (good) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** La característica de su ficha: una de las 30, por el stat más alto; con lo que dice de su IV. */
@Composable
private fun CharacteristicPicker(value: Characteristic?, onPick: (Characteristic?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Pill(value?.text ?: "Elegir", value != null) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 420.dp)) {
            if (value != null) DropdownMenuItem(text = { Text("No la sé") }, onClick = {
                open = false
                onPick(null)
            })
            for (st in 0 until 6) {
                Text(
                    "Su ${LONG_STATS[st]}, la más alta",
                    Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                for (m in 0 until 5) {
                    val c = Characteristic(st, m)
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(c.text, style = MaterialTheme.typography.bodyMedium, fontWeight = if (c == value) FontWeight.Bold else FontWeight.Normal)
                                Text(
                                    "IV ${c.values.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        onClick = {
                            open = false
                            onPick(c)
                        },
                    )
                }
            }
        }
    }
    if (value != null) {
        Text(
            "Su ${LONG_STATS[value.stat]} es el IV más alto (si empatan, uno de ellos): ${IvDeduce.joinOr(value.values.map { "$it" })}.",
            Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Lo que dice el juez de la Estación Engranaje: a qué stat nombra (todos los que empatan), cuánto y su potencial. */
@Composable
private fun JudgeInput(value: JudgeSaid, onChange: (JudgeSaid) -> Unit) {
    FieldLabel("Lo que dice el juez", hint = "Estación Engranaje, tras los créditos. Si no has ido, déjalo.")
    Text("«Su potencial radica en...»", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (st in 0 until 6) {
            Pill(STATS[st], st in value.best) {
                val best = if (st in value.best) value.best - st else value.best + st
                onChange(value.copy(best = best, tier = if (best.isEmpty()) null else value.tier))
            }
        }
    }
    if (value.best.isNotEmpty()) {
        Text("«Es ~ en ese aspecto»", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            JudgeSaid.TIERS.forEachIndexed { t, r ->
                val range = if (r.first == r.last) "${r.first}" else "${r.first}-${r.last}"
                Pill("${JudgeSaid.TIER_WORDS[t]} ($range)", value.tier == t) { onChange(value.copy(tier = if (value.tier == t) null else t)) }
            }
        }
    }
    Text("«Tiene un potencial ~» (la suma de los seis)", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        JudgeSaid.TOTALS.forEachIndexed { t, r ->
            Pill("${JudgeSaid.TOTAL_WORDS[t]} (${r.first}-${r.last})", value.total == t) { onChange(value.copy(total = if (value.total == t) null else t)) }
        }
    }
}

/** Lo que se rellena de primeras al apuntar algo conseguido. */
internal data class AddPrefill(val mon: Int?, val gender: Char?, val moves: List<Int>, val ability: Int? = null)

/** "Ya lo sabe" de enseñarle algo a uno tuyo (el padre de los movimientos huevo): se le apuntan. */
private fun teachDone(s: PlanStep, vm: DexViewModel): (() -> Unit)? {
    val id = s.buildId ?: return null
    if (s.kind != StepKind.TEACH || s.moves.isEmpty()) return null
    return {
        vm.updateBuild(id) { b ->
            val moves = b.moves.toMutableList()
            for (mv in s.moves) {
                if (mv in moves) continue
                // En un hueco libre; si no hay, en el último (los movimientos huevo son lo que cuenta aquí).
                val free = moves.indexOfFirst { it == null }
                moves[if (free >= 0) free else moves.lastIndex] = mv
            }
            b.copy(moves = moves)
        }
    }
}

/** "Ya lo tengo" de un paso: apuntar en Tus Pokémon lo atrapado o la cría (con lo que se sabe de primeras). */
private fun doneAction(s: PlanStep, target: BreedTarget, mon: Mon?, plan: BreedPlan?, open: (AddPrefill) -> Unit): (() -> Unit)? {
    val gender = when {
        "♀" in s.title -> 'F'
        "♂" in s.title -> 'M'
        else -> null
    }
    return when (s.kind) {
        StepKind.CATCH, StepKind.FATHER -> ({
            // El padre de los movimientos huevo, con ellos ya sabidos.
            val moves = if (s.kind == StepKind.FATHER) plan?.eggMoves.orEmpty() else emptyList()
            // La habilidad que hacía falta (el de Cuerpo Llama), ya puesta.
            open(AddPrefill(s.mon, gender, moves, s.ability))
        })
        // Una cría del plan: con el padre que los sabe, nace con los movimientos huevo.
        StepKind.BREED -> ({ open(AddPrefill(s.mon ?: mon?.id, null, plan?.eggMoves.orEmpty())) })
        else -> null
    }
}

// ---- Lo que quieres

@Composable
private fun TargetCard(
    target: BreedTarget,
    mon: Mon?,
    mons: List<Mon>,
    dex: Dex,
    routes: Map<Int, List<MonRoute>>?,
    gen: Int,
    update: ((BreedTarget) -> BreedTarget) -> Unit,
) {
    var changing by rememberSaveable { mutableStateOf(false) }
    var pickingMoves by remember { mutableStateOf(false) }
    Section("Lo que quieres", subtitle = "El Pokémon exacto: lo que no te importa, déjalo en «da igual»") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PokeImage(Sprites.icon(target.mon, mon?.gen ?: 5), Modifier.size(44.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                mon?.displayName ?: dex.byId[target.mon]?.n ?: "?",
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            TextButton(onClick = { changing = !changing }) { Text(if (changing) "Cancelar" else "Cambiar") }
        }
        if (changing) {
            MonSearch(mons, placeholder = "Otro Pokémon: nombre o número") { m ->
                update { it.copy(mon = m.id, ability = null, moves = emptyList()) }
                changing = false
            }
        }
        if (mon == null) {
            Text("No está en este juego.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            return@Section
        }

        // Sexo.
        val sexes = buildList<Pair<Char?, String>> {
            add(null to "Da igual")
            if (mon.genderRate in 0..7) add('M' to "Macho")
            if (mon.genderRate in 1..8) add('F' to "Hembra")
        }
        if (sexes.size > 1) {
            FieldLabel("Sexo")
            Segmented(sexes, target.gender, Modifier.fillMaxWidth()) { g -> update { it.copy(gender = g) } }
        }

        // Naturaleza.
        FieldLabel(
            "Naturaleza",
            hint = if (target.natures.isEmpty()) "Cualquiera. Toca las que te valen (varias, si te conformas con otras)."
            else "Te valen: " + target.natures.sortedBy { it.ordinal }.joinToString(", ") { it.label } + ".",
        )
        NatureGrid({ it in target.natures }, { n ->
            update { t -> t.copy(natures = if (n in t.natures) t.natures - n else t.natures + n) }
        }, note = false)
        if (target.natures.isNotEmpty()) {
            TextButton(onClick = { update { it.copy(natures = emptySet()) } }) { Text("Cualquier naturaleza") }
        }

        // Habilidad.
        val abilities = mon.abilities.distinctBy { it.id }
        if (abilities.size > 1 || abilities.any { it.hidden }) {
            FieldLabel("Habilidad")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("Da igual", target.ability == null) { update { it.copy(ability = null) } }
                abilities.forEach { a ->
                    Pill(a.name + if (a.hidden) " (oculta)" else "", target.ability == a.id) {
                        update { it.copy(ability = if (it.ability == a.id) null else a.id) }
                    }
                }
            }
        }

        // IV.
        FieldLabel("IV", hint = "De cuánto a cuánto te vale cada uno (0 – 31 es que da igual; 31 – 31, perfecto; 0 – 0, para Espacio Raro). Cada cosa que pides multiplica el tiempo: abajo ves cuánto.")
        target.ivs.forEachIndexed { s, r ->
            IvRow(STATS[s], r) { nr -> update { t -> t.copy(ivs = t.ivs.toMutableList().also { it[s] = nr }) } }
        }

        // Movimientos.
        FieldLabel(
            "Movimientos",
            hint = "Los que vienen en el huevo deciden el padre; los demás se los enseñas después.",
        )
        target.moves.forEach { mv ->
            val r = routes?.get(mv)?.firstOrNull { it.inGame }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(dex.moveName(mv), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(
                    r?.let { routeShort(it) } ?: if (routes == null) "…" else "no en este juego",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (r?.way == MonLearnWay.EGG) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (r?.way == MonLearnWay.EGG) FontWeight.SemiBold else FontWeight.Normal,
                )
                IconButton(onClick = { update { it.copy(moves = it.moves - mv) } }) {
                    Icon(Icons.Filled.Close, contentDescription = "Quitar ${dex.moveName(mv)}")
                }
            }
        }
        if (target.moves.size < 4) {
            OutlinedButton(onClick = { pickingMoves = true }, enabled = routes != null) { Text("Añadir un movimiento") }
        }
    }
    if (pickingMoves && routes != null) {
        MovePickDialog(routes, dex, target.moves, onDismiss = { pickingMoves = false }) { mv ->
            update { it.copy(moves = (it.moves + mv).distinct().take(4)) }
            pickingMoves = false
        }
    }
}

private fun routeShort(r: MonRoute): String = when (r.way) {
    MonLearnWay.EGG -> "Huevo" + (r.father?.let { " (♂ ${it.name})" } ?: "")
    MonLearnWay.LEVEL -> r.level?.let { "Nv. $it" } ?: "Forma"
    MonLearnWay.MACHINE -> r.machine ?: "MT/MO"
    MonLearnWay.TUTOR -> "Tutor"
    MonLearnWay.PREVO -> "Preev." + (r.via?.let { " ${it.name}" } ?: "")
}

/** Un stat: da igual, 31, ≥30, ≥25, ≥20 o 0 (y, si viene de un build, el suyo). */
/**
 * Un IV de lo que quieres, como rango (suyo, 0.21.0: "en los IV que quiero, dame un rango, o sea que ponga yo el
 * rango más que ir poniendo botones para 31, 30, ≥25 o 0"): "de" y "a" (0-31 es que da igual), la barra de 0 a 31
 * con lo que vale y cuántos de cada 32 IV al azar entran. Hasta que los dos números cuadran (de ≤ a), no cambia.
 */
@Composable
private fun IvRow(label: String, current: IvRange, onPick: (IvRange) -> Unit) {
    var lo by remember(current) { mutableStateOf<Int?>(current.min) }
    var hi by remember(current) { mutableStateOf<Int?>(current.max) }
    val l = lo
    val h = hi
    val valid = l != null && h != null && l <= h
    fun push() {
        val a = lo
        val b = hi
        if (a != null && b != null && a <= b) onPick(IvRange(a, b))
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            Modifier.width(40.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OptionalNumberField(l, 0..31, Modifier.width(44.dp)) {
            lo = it
            push()
        }
        Text("–", Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyMedium)
        OptionalNumberField(h, 0..31, Modifier.width(44.dp)) {
            hi = it
            push()
        }
        Spacer(Modifier.width(10.dp))
        // La barra de 0 a 31: lo que vale, en color.
        val on = if (valid) current else null
        Row(
            Modifier
                .weight(1f)
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            if (on != null && !on.any) {
                val before = on.min.toFloat()
                val width = (on.max - on.min + 1).toFloat()
                val after = (31 - on.max).toFloat()
                if (before > 0) Spacer(Modifier.weight(before))
                Box(
                    Modifier
                        .weight(width)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(5.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
                if (after > 0) Spacer(Modifier.weight(after))
            }
        }
        Text(
            when {
                !valid -> "de ≤ a"
                current.any -> "da igual"
                else -> "${current.count} de 32"
            },
            Modifier.width(64.dp),
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = when {
                !valid -> MaterialTheme.colorScheme.error
                current.any -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.primary
            },
            fontWeight = if (valid && !current.any) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

/** Elegir un movimiento de los que puede tener (con cómo lo tiene en el juego). */
@Composable
private fun MovePickDialog(
    routes: Map<Int, List<MonRoute>>,
    dex: Dex,
    chosen: List<Int>,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    val all = remember(routes) {
        routes.mapNotNull { (mv, l) -> l.firstOrNull { it.inGame }?.let { mv to it } }
            .sortedBy { dex.moveName(it.first) }
    }
    val needle = TextSearch.normalize(text)
    val shown = all.filter { (mv, _) -> mv !in chosen && (needle.isBlank() || needle in TextSearch.normalize(dex.moveName(mv))) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Añadir un movimiento") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Nombre") },
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(shown, key = { it.first }) { (mv, r) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onPick(mv) }
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(dex.moveName(mv), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                routeShort(r),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (r.way == MonLearnWay.EGG) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
    )
}

// ---- Lo que tienes

@Composable
private fun HaveCard(
    game: String?,
    gameName: String,
    items: Set<String>,
    badges: Int?,
    gen: Int,
    onBadges: (Int?) -> Unit,
    onItem: (String) -> Unit,
    onAdd: () -> Unit,
    candies: Int? = null,
    onCandies: (Int?) -> Unit = {},
    owned: List<Pair<Long, String>> = emptyList(),
    daycare: List<Long> = emptyList(),
    onDaycare: (List<Long>) -> Unit = {},
) {
    Section("Lo que tienes", subtitle = "Lo cuenta todo: tus medallas, tus objetos y Tus Pokémon (con su sexo, naturaleza e IV)") {
        if (game == null) {
            Text("Elige un juego (Blanco o Perla) en Ajustes.", style = MaterialTheme.typography.bodyMedium)
            return@Section
        }
        FieldLabel("Tus medallas en $gameName")
        MedalTrack(badges, Progress.FINISHED, onSelect = onBadges)
        Text(
            when (badges) {
                null -> "Sin decir: cuenta con todo, también lo de después de la historia."
                Progress.FINISHED -> "Historia acabada."
                else -> "${Progress.label(badges)}: lo que aún no alcanzas sale marcado."
            },
            Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FieldLabel(
            "Objetos",
            hint = if (BreedRules.of(gen).powerItems) "Los recios pasan su IV a la cría (16 PB cada uno en el Metro Batalla)."
            else "En Perla los objetos recios no pasan IV (eso llega en HeartGold/SoulSilver).",
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(BreedItems.name(BreedItems.EVERSTONE), BreedItems.EVERSTONE in items) { onItem(BreedItems.EVERSTONE) }
            // Para el Recordador de Movimientos, si el padre que se atrapa ya no sabe el movimiento huevo (0.19.2).
            Pill(BreedItems.name(BreedItems.HEART_SCALE), BreedItems.HEART_SCALE in items) { onItem(BreedItems.HEART_SCALE) }
            if (BreedRules.of(gen).powerItems) {
                BreedItems.POWER.forEachIndexed { s, key ->
                    Pill("${BreedItems.name(key)} (${STATS[s]})", key in items) { onItem(key) }
                }
            }
        }
        CandiesRow(candies, onCandies)
        // Los dos que tienes ahora en la guardería (0.21.0): el plan cría con ellos y juzga las crías contra ellos.
        if (owned.isNotEmpty()) {
            FieldLabel(
                "En la guardería ahora",
                hint = "Toca los dos que tienes dejados: el plan cría con ellos y «Cría nueva» compara cada cría con ellos.",
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                owned.forEach { (id, name) ->
                    Pill(name, id in daycare) {
                        onDaycare(if (id in daycare) daycare - id else (daycare + id).takeLast(2))
                    }
                }
            }
            if (daycare.size == 1) {
                Text(
                    "Falta el otro.",
                    Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        FieldLabel("Tus Pokémon")
        Text(
            "Los de Tus Pokémon (en Partida) cuentan solos: los que pueden ser padres (con su sexo), un Ditto, uno con Cuerpo Llama, Sincronía o Gran Encanto (con su habilidad puesta) y un macho que ya sepa los movimientos huevo (puestos en sus movimientos).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        OutlinedButton(onClick = onAdd) { Text("Apuntar uno que tengo") }
    }
}

/**
 * Los Caramelos Raros que tienes (0.20.0, suyo: "que contemple cuántos caramelos raros tengo, para poder hacer soft
 * reset usando caramelos y ver mejor sus IV"): guardando antes y reiniciando después, no se gastan.
 */
@Composable
internal fun CandiesRow(candies: Int?, onCandies: (Int?) -> Unit) {
    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Caramelos Raros", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "Para subir una cría, mirar sus stats y reiniciar sin guardar: no se gastan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        OptionalNumberField(candies, 0..999, Modifier.width(56.dp), onCandies)
    }
}

// ---- El plan

@Composable
private fun PlanHeader(plan: BreedPlan?, busy: Boolean) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(Modifier.padding(16.dp).animateContentSize()) {
            Text("El plan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
            // Mientras calcula (0.21.6): cuánto lleva, y que lo de debajo es de antes del cambio (antes salía el número
            // viejo como si fuera el bueno, y al rato cambiaba).
            var secs by remember { mutableIntStateOf(0) }
            LaunchedEffect(busy) {
                secs = 0
                while (busy) {
                    delay(1000)
                    secs++
                }
            }
            if (busy) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(
                    (if (plan == null) "Calculando la forma más rápida…" else "Recalculando con lo que has cambiado…") +
                        if (secs > 0) " $secs s" else "",
                    Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                if (plan != null) {
                    Text(
                        "Lo de abajo, en gris, es de antes del cambio.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            when {
                plan == null -> if (!busy) Text(
                    "Calculando la forma más rápida…",
                    Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                plan.problems.isNotEmpty() && plan.best == null -> plan.problems.forEach {
                    Text(it, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
                // Mientras recalcula, todo lo de antes del cambio, en gris (no solo el número).
                else -> Column(Modifier.alpha(if (busy) 0.45f else 1f)) {
                    val best = plan.best ?: return@Column
                    if (best.seconds <= 0.0) {
                        Text(
                            "¡Ya lo tienes!",
                            Modifier.padding(top = 6.dp),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        return@Column
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            "≈ " + BreedPlanner.fmtSeconds(best.seconds),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (busy) "de media, antes del cambio" else "de media",
                            Modifier.padding(bottom = 4.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    best.breed?.let { b ->
                        val extra = best.seconds - (best.steps.firstOrNull { it.kind == StepKind.BREED }?.seconds ?: 0.0)
                        val p50 = b.p50Seconds?.let { it + extra }
                        val p90 = b.p90Seconds?.let { it + extra }
                        if (p50 != null && p90 != null) {
                            Text(
                                "La mitad de las veces, en menos de ${BreedPlanner.fmtSeconds(p50)}; 9 de cada 10, en menos de ${BreedPlanner.fmtSeconds(p90)}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Text(
                            "Unos ${BreedPlanner.round(b.eggs)} huevos.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    if (!best.now) {
                        Text(
                            "Aún no: ${best.access?.lowercase() ?: "más adelante"} (lo que hace falta sale marcado).",
                            Modifier.padding(top = 4.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    plan.problems.forEach {
                        Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Text(
                        "Paso a paso, en orden:",
                        Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
}

/** Un paso: su número, su Pokémon, qué hacer, cuánto se tarda (de media) y "Ya lo tengo". */
@Composable
private fun StepCard(
    n: Int,
    step: PlanStep,
    option: PlanOption,
    onZone: (() -> Unit)?,
    onMon: (() -> Unit)?,
    onDone: (() -> Unit)?,
    doneLabel: String,
    onAnswer: (PlanAsk, AskAnswer) -> Unit = { _, _ -> },
) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(if (step.kind == StepKind.HAVE) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (step.kind == StepKind.HAVE) "✓" else n.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (step.kind == StepKind.HAVE) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary,
                    )
                }
                Spacer(Modifier.width(8.dp))
                step.mon?.let { m ->
                    PokeImage(
                        Sprites.icon(m, 5),
                        Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = onMon != null) { onMon?.invoke() },
                    )
                    Spacer(Modifier.width(6.dp))
                } ?: Spacer(Modifier.width(42.dp)) // Sin Pokémon (la Piedra Eterna): el título, en su sitio igual.
                Text(
                    step.title,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                if (step.seconds > 0) {
                    Text(
                        "≈ " + BreedPlanner.fmtSeconds(step.seconds),
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            step.access?.let {
                Text(
                    "Aún no: $it",
                    Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            // Lo tuyo que parece que sirve y no (0.19.3): por qué, o la pregunta que haría sobrar el paso.
            step.alert?.let { StepAlert(it, step.ask, onAnswer) }
            // La cría (0.18.1: "las dos fichas de los dos Pokémon a criar... lo que aporta cada lado, su objeto"):
            // los dos, lado a lado; los huevos en cifras; qué crías quedarse.
            val breed = option.breed?.takeIf { step.kind == StepKind.BREED && it.parents.size == 2 }
            if (breed != null) {
                BreedBody(breed)
            } else {
                step.lines.filter { it.isNotBlank() }.forEach { line ->
                    Text(line, Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
            step.look?.let { LookBox(it) }
            if (onZone != null || onDone != null) {
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (onZone != null) TextButton(onClick = onZone) { Text("Ver la zona") }
                    if (onDone != null) TextButton(onClick = onDone) { Text(doneLabel) }
                }
            }
        }
    }
}

/**
 * Arriba de un paso, resaltado (0.19.3: "tengo un Ferroseed con Drenadoras y me sigue diciendo que capture un
 * Sunkern"): por qué uno tuyo no sirve para él o, si falta saber su sexo, la pregunta con sus respuestas.
 */
@Composable
private fun StepAlert(text: String, ask: PlanAsk?, onAnswer: (PlanAsk, AskAnswer) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
        if (ask != null) {
            FlowRow(
                Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ask.answers.forEach { ans -> Pill(ans.label, false) { onAnswer(ask, ans) } }
            }
        }
    }
}

/**
 * Qué buscar al atrapar un padre (0.19.2: "que fuera más concreto con lo que buscamos"): con cuál quedarse, en
 * fichas, y las cuentas (cuántos cumplen, lo que ahorra). Si vale el primero, más discreto, y por qué.
 */
@Composable
private fun LookBox(look: StepLook) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (look.any) 0.3f else 0.6f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            look.title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        if (look.items.isNotEmpty()) {
            FlowRow(
                Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                look.items.forEach {
                    Text(
                        it,
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        look.notes.forEach {
            Text(
                it,
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** El cuerpo del paso de la cría: dónde, los dos padres, los huevos, lo que falta y qué crías quedarse. */
@Composable
internal fun BreedBody(b: BreedDetail) {
    Text(
        "En la ${b.where}; nacen ${b.hatches}.",
        Modifier.padding(top = 2.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        b.parents.forEach { ParentCard(it, Modifier.weight(1f)) }
    }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EggFact(BreedPlanner.pctText(b.eggChance * 100), "de huevo cada 256 pasos", Modifier.weight(1f))
        EggFact(b.hatchSteps.toString(), if (b.flameBody) "pasos para nacer (Cuerpo Llama)" else "pasos para nacer", Modifier.weight(1f))
        EggFact(BreedPlanner.fmtSeconds(b.perEggSeconds), "por huevo, de 5 en 5", Modifier.weight(1f))
    }
    b.notes.forEach { n ->
        Text("• $n", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
    }
    if (b.useful.isNotEmpty()) {
        Text(
            "Qué crías te sirven",
            Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            "De cada huevo, lo que puede salir y qué hacer con ello.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        b.usefulSure?.let { SureLine(it, Modifier.padding(top = 6.dp)) }
        Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            b.useful.forEach { UsefulRow(it) }
        }
        b.usefulNote?.let {
            Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (b.atBirth.isNotEmpty()) {
            Text(
                "Para descartar nada más nacer",
                Modifier.padding(top = 10.dp),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            b.atBirth.forEach { Text("• $it", Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium) }
            Text(
                "Con «Cría nueva», apunta sus stats y te digo el resto.",
                Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else if (b.rules.isNotEmpty()) {
        Text(
            "Qué crías quedarte",
            Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
        b.rules.forEach { r ->
            Text("• $r", Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * La receta, fase a fase (0.21.0, suyo: "entiendo que conseguir varios IVs se trata de ir metiendo esos IVs en los 2
 * padres... Quiero que esté todo contemplado, y sea más claro en cómo se hará"): cómo se heredan los IV y, fase a
 * fase, los dos padres, lo que llevan, lo más probable que salga y, al abrirla, qué crías sirven y cómo mirarlas.
 */
@Composable
internal fun RecipeCard(b: BreedDetail) {
    Section("Cómo se hará, fase a fase", subtitle = "Lo más probable: los IV se van juntando en los dos padres hasta la buena") {
        b.recipeIntro.forEach {
            Text(it, Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        var open by rememberSaveable { mutableStateOf(0) }
        b.recipe.forEachIndexed { i, st ->
            RecipeStageView(i + 1, st, open == i) { open = if (open == i) -1 else i }
        }
    }
}

@Composable
private fun RecipeStageView(n: Int, st: RecipeStage, expanded: Boolean, onToggle: () -> Unit) {
    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Surface(
            Modifier.size(26.dp),
            shape = CircleShape,
            color = if (st.final) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    "$n",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (st.final) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (st.final) "Hasta la buena" else "Fase $n",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "≈ ${BreedPlanner.round(st.eggs)} huevo${if (st.eggs < 1.5) "" else "s"} · ${BreedPlanner.fmtSeconds(st.seconds)}",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            RecipeParentRow(st.mother)
            RecipeParentRow(st.father)
            st.items?.let {
                Text("Llevan: $it", Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            }
            Text(
                st.likely?.let { "Lo más probable: ${it.replaceFirstChar { c -> c.lowercase() }}." } ?: "Lo más probable ya es la buena: sigue hasta que salga.",
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = if (st.final) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (st.final) FontWeight.SemiBold else FontWeight.Normal,
            )
            TextButton(onClick = onToggle, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp)) {
                Text(if (expanded) "Ocultar" else "Qué crías sirven y cómo mirarlas", style = MaterialTheme.typography.labelLarge)
            }
            if (expanded) {
                st.sure?.let { SureLine(it, Modifier.padding(bottom = 6.dp)) }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { st.wants.forEach { UsefulRow(it) } }
                if (st.checks.isNotEmpty()) {
                    Text("Cómo mirarlas", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    st.checks.forEach { Text("• $it", Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}

/** Un padre en una fase: "Madre · tu Ferroseed" y lo que tiene en fichas. */
@Composable
private fun RecipeParentRow(p: RecipeParent) {
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "${p.role} · ${p.who}",
            Modifier.width(132.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            p.chips.forEach { chip ->
                val good = chip != "Otra naturaleza" && chip != "Ningún IV"
                Surface(shape = RoundedCornerShape(6.dp), color = if (good) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest) {
                    Text(
                        chip,
                        Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (good) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (good) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Lo que sale de cada huevo: "1 de cada 8" debajo del %, si es poco. */
internal fun chanceLabel(p: Double): Pair<String, String?> {
    val main = BreedPlanner.pctText(p * 100)
    val sub = if (p in 1e-4..0.3) "1 de cada " + BreedPlanner.round(1 / p) else null
    return main to sub
}

/**
 * Lo que tienen todas las crías (0.21.1, suyo: "se asume DfE, porque la madre lleva el recio"): la ficha del stat y
 * por qué no sale en las filas de abajo.
 */
@Composable
internal fun SureLine(sure: SureIv, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primary) {
            Text(
                "✓ ${sure.chip}",
                Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(sure.text, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * Una cría que sirve (o las que no): qué hacer y cuánto sale. La buena, con lo que tiene; las que mejoran a un padre
 * (0.21.1, suyo: "algo más visual... con naturaleza favorable, las combinaciones de IVs que pueden servir, y luego
 * sin naturaleza"), una tabla: por naturaleza, una fila por combinación que basta, con sus stats marcados en columnas.
 */
@Composable
internal fun UsefulRow(u: UsefulChild, compact: Boolean = false) {
    val (bg, fg) = when (u.kind) {
        VerdictKind.FINAL -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
        VerdictKind.KEEP -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), color = bg) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = if (compact) 6.dp else 8.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    (u.lead?.let { "$it, " + u.title.replaceFirstChar { c -> c.lowercase() } } ?: u.title),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = fg,
                )
                if (!compact) {
                    val (main, sub) = chanceLabel(u.chance)
                    Column(horizontalAlignment = Alignment.End) {
                        Text(main, style = MaterialTheme.typography.labelLarge.tabular(), fontWeight = FontWeight.SemiBold, color = fg)
                        sub?.let { Text(it, style = MaterialTheme.typography.labelSmall.tabular(), color = fg) }
                    }
                }
            }
            if (u.chips.isNotEmpty()) {
                FlowRow(
                    Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    u.chips.forEach { chip ->
                        Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)) {
                            Text(
                                chip,
                                Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
            if (u.blocks.isNotEmpty()) UsefulTable(u, fg, compact)
            u.note?.let {
                Text(it, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall, color = fg)
            }
        }
    }
}

/** La tabla de las que mejoran a un padre: cabecera con los stats; por naturaleza, sus filas. */
@Composable
private fun UsefulTable(u: UsefulChild, fg: androidx.compose.ui.graphics.Color, compact: Boolean) {
    val labelWidth = 104.dp
    val anyNature = u.blocks.any { it.nature != null }
    Column(Modifier.padding(top = 6.dp)) {
        if (u.columns.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                if (anyNature) Spacer(Modifier.width(labelWidth))
                u.columns.forEach { col ->
                    Text(
                        col.name,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = fg.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }
        u.blocks.forEachIndexed { bi, block ->
            if (bi > 0) {
                Box(
                    Modifier.padding(vertical = 4.dp).fillMaxWidth().height(1.dp)
                        .background(fg.copy(alpha = 0.15f)),
                )
            }
            // La naturaleza a la izquierda, junto a todas sus filas: las filas, seguidas y a la misma distancia.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                if (anyNature) {
                    Column(Modifier.width(labelWidth).padding(top = 5.dp, end = 4.dp)) {
                        Text(
                            block.nature.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (block.natureGood) FontWeight.Bold else FontWeight.Normal,
                            color = fg,
                            maxLines = 2,
                        )
                        if (!compact) {
                            Text(
                                BreedPlanner.pctText(block.chance * 100),
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = fg.copy(alpha = 0.75f),
                            )
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    block.rows.forEachIndexed { ri, row ->
                        Row(Modifier.fillMaxWidth().padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (row.isEmpty() || u.columns.isEmpty()) {
                                Text(
                                    "Nada más: con eso basta",
                                    Modifier.weight(1f).padding(vertical = 3.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = fg,
                                )
                            } else {
                                u.columns.forEachIndexed { ci, col ->
                                    Box(Modifier.weight(1f).height(24.dp), contentAlignment = Alignment.Center) {
                                        if (col.sure) {
                                            // El del recio (0.21.5): en todas, como seguro.
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = androidx.compose.ui.graphics.Color.Transparent,
                                                border = androidx.compose.foundation.BorderStroke(1.dp, fg.copy(alpha = 0.55f)),
                                            ) {
                                                Text(
                                                    "✓" + col.want,
                                                    Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = fg.copy(alpha = 0.85f),
                                                    maxLines = 1,
                                                )
                                            }
                                        } else if (ci in row) {
                                            Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primary) {
                                                Text(
                                                    col.want,
                                                    Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    maxLines = 1,
                                                )
                                            }
                                        } else {
                                            Box(Modifier.size(5.dp).clip(CircleShape).background(fg.copy(alpha = 0.3f)))
                                        }
                                    }
                                }
                            }
                        }
                        // Por qué esa fila (0.21.5): cómo queda la pareja con ella.
                        block.whys.getOrNull(ri)?.let { why ->
                            Text(
                                why,
                                Modifier.padding(start = 2.dp, top = 1.dp, bottom = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = fg.copy(alpha = 0.85f),
                            )
                        }
                    }
                }
            }
        }
        Text(
            "Basta con una fila; si tiene más de lo de arriba, también vale." +
                (if (u.columns.any { it.sure }) " Con ✓, lo tienen todas (por el recio)." else ""),
            Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.labelSmall,
            color = fg.copy(alpha = 0.8f),
        )
    }
}

/** La ficha de uno de los dos: su papel, quién es, su naturaleza, sus IV de lo que pides, lo que lleva y lo que aporta. */
@Composable
private fun ParentCard(p: BreedParent, modifier: Modifier) {
    Surface(modifier, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    p.role.uppercase(),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    when {
                        !p.mine -> "por conseguir"
                        p.role == "Madre" -> "tuya"
                        else -> "tuyo"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                p.mon?.let { m ->
                    PokeImage(Sprites.icon(m, 5), Modifier.size(32.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(p.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            p.nature?.let { n ->
                Text(
                    when (p.natureGood) {
                        true -> "$n ✓"
                        false -> "$n (no vale)"
                        null -> n
                    },
                    Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (p.natureGood == true) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (p.natureGood == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
            if (p.ivs.isNotEmpty()) {
                FlowRow(
                    Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) { p.ivs.forEach { IvChip(it) } }
            }
            p.item?.let { item ->
                Text(
                    "Lleva: $item",
                    Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                p.itemWhy?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            p.brings.forEach { line ->
                Text(line, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Un IV de lo que pides: "AtE 31" resaltado si vale; apagado si no; "?" si no se sabe. */
@Composable
private fun IvChip(iv: BreedIv) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (iv.good == true) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Text(
            "${iv.stat} ${iv.text}",
            Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelMedium.tabular(),
            fontWeight = if (iv.good == true) FontWeight.Bold else FontWeight.Normal,
            color = if (iv.good == true) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Una cifra de los huevos, grande, con lo que es debajo. */
@Composable
private fun EggFact(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleMedium.tabular(), fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LaterCard(steps: List<PlanStep>, start: Int) {
    Section("Después", subtitle = "Lo que no viene en el huevo") {
        steps.forEachIndexed { i, s ->
            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                Text(
                    "${start + i}.",
                    Modifier.width(28.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(Modifier.weight(1f)) {
                    Text(s.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    (listOfNotNull(s.access?.let { "Aún no: $it" }) + s.lines).forEach {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun OthersCard(best: PlanOption?, others: List<PlanOption>) {
    Section("Otras formas", subtitle = "De la más rápida a la más lenta; lo que aún no puedes, al final") {
        others.forEach { o ->
            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(o.label.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyMedium)
                    if (!o.now) {
                        Text("Aún no: ${o.access ?: "más adelante"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text("≈ " + BreedPlanner.fmtSeconds(o.seconds), style = MaterialTheme.typography.labelLarge.tabular(), fontWeight = FontWeight.SemiBold)
                    if (best != null && best.seconds > 0) {
                        val more = o.seconds - best.seconds
                        Text(
                            if (more >= 0) "+" + BreedPlanner.fmtSeconds(more) else "−" + BreedPlanner.fmtSeconds(-more),
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Lo que te cuesta cada condición: el tiempo si no la pidieras (con la misma pareja). */
@Composable
private fun CostsCard(total: Double, plan: BreedPlan) {
    Section("Lo que te cuesta cada cosa", subtitle = "Cuánto alarga el plan cada cosa que pides; lo que más, primero") {
        val max = plan.costs.maxOfOrNull { (total - it.without).coerceAtLeast(0.0) }?.takeIf { it > 0 } ?: 1.0
        plan.costs.sortedByDescending { total - it.without }.forEach { c ->
            val save = (total - c.without).coerceAtLeast(0.0)
            Column(Modifier.padding(vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(c.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (save < 60) "casi nada" else "+" + BreedPlanner.fmtSeconds(save),
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Box(
                    Modifier
                        .padding(top = 3.dp)
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((save / max).toFloat().coerceIn(0f, 1f))
                            .height(6.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
                Text(
                    "Sin eso: ≈ " + BreedPlanner.fmtSeconds(c.without),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Lo que falta saber de lo tuyo (0.18.1): el sexo de uno de su familia o del padre que sabe los movimientos huevo,
 * la habilidad de uno que puede tener Cuerpo Llama o Sincronía. Un toque lo apunta en Tus Pokémon y el plan se rehace.
 */
@Composable
internal fun AsksCard(asks: List<PlanAsk>, onAnswer: (PlanAsk, AskAnswer) -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "Para contar con lo tuyo",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            asks.forEach { a ->
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Top) {
                    PokeImage(Sprites.icon(a.mon, 5), Modifier.size(36.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            a.question,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Text(a.why, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        FlowRow(
                            Modifier.padding(top = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            a.answers.forEach { ans -> Pill(ans.label, false) { onAnswer(a, ans) } }
                        }
                    }
                }
            }
        }
    }
}

/** Lo tuyo que el plan no usa: con cuánto tardarías con ello, o por qué no sirve (0.18.1). */
@Composable
private fun UnusedCard(lines: List<String>) {
    Section("Lo tuyo que no usa el plan") {
        lines.forEach { Text("• $it", Modifier.padding(vertical = 2.dp), style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun NotesCard(notes: List<String>) {
    Section("A tener en cuenta") {
        notes.forEach { Text("• $it", Modifier.padding(vertical = 2.dp), style = MaterialTheme.typography.bodyMedium) }
    }
}

/** Lo que tardas en cada cosa (las suposiciones): se cambian y el plan se rehace. */
@Composable
private fun TimesCard(times: BreedTimes, onChange: (BreedTimes) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Section(
        "Lo que tardas",
        subtitle = "Lo que se supone; cámbialo si tú vas más rápido o más lento",
        action = { TitleAction(if (open) "Plegar" else "Cambiar") { open = !open } },
    ) {
        if (!open) {
            Text(
                "Bici a ${times.bikeStepsPerSecond.toInt()} pasos/s · ${times.encounterSeconds} s por salvaje · ${times.checkSeconds} s por mirar unos IV…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Section
        }
        TimeRow("Pasos por segundo en bici", "Contando giros y paradas (en línea recta van más).", times.bikeStepsPerSecond.toInt(), 1..30) {
            onChange(times.copy(bikeStepsPerSecond = it.toDouble()))
        }
        TimeRow("Buscar un salvaje y huir (s)", null, times.encounterSeconds, 1..600) { onChange(times.copy(encounterSeconds = it)) }
        TimeRow("Dejarlo a punto para atraparlo (s)", "Bajarle los PS, sin contar las bolas.", times.catchSeconds, 0..600) { onChange(times.copy(catchSeconds = it)) }
        TimeRow("Cada bola (s)", null, times.ballSeconds, 1..120) { onChange(times.copy(ballSeconds = it)) }
        TimeRow("Cada huevo (s)", "Recogerlo, verlo nacer y soltar la cría que no sirve.", times.eggSeconds, 0..600) { onChange(times.copy(eggSeconds = it)) }
        TimeRow("Saber los IV de uno (s)", "Una cría o un salvaje que puede servir: el juez, o guardar y reiniciar si hay que subirla.", times.checkSeconds, 0..1800) { onChange(times.copy(checkSeconds = it)) }
        TimeRow("Cada Caramelo Raro (s)", "Para subir una cría y ver sus stats.", times.candySeconds, 0..60) { onChange(times.copy(candySeconds = it)) }
        TimeRow("Mirarla en el Metro Batalla (s)", "Allí está a nivel 50: llevarla, subir al tren, ver sus stats y reiniciar.", times.subwaySeconds, 0..1800) {
            onChange(times.copy(subwaySeconds = it))
        }
        TimeRow("Cambiar un padre (s)", null, times.swapSeconds, 0..600) { onChange(times.copy(swapSeconds = it)) }
        TimeRow("Subir un nivel (s)", "A un padre que tiene que aprender un movimiento.", times.levelSeconds, 0..1800) { onChange(times.copy(levelSeconds = it)) }
        TextButton(onClick = { onChange(BreedTimes.DEFAULT) }) { Text("Volver a lo de antes") }
    }
}

@Composable
private fun TimeRow(label: String, hint: String?, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Spacer(Modifier.width(8.dp))
        NumberField(value, range, Modifier.width(72.dp), onChange)
    }
}

/** Cómo se calcula: las reglas de la cría del juego, en corto. */
@Composable
private fun HowCard(gen: Int) {
    var open by rememberSaveable { mutableStateOf(false) }
    Section(
        "Cómo lo calculo",
        action = { TitleAction(if (open) "Plegar" else "Ver todo") { open = !open } },
    ) {
        val white = gen >= 5
        val lines = buildList {
            add(
                if (white) "IV: cada cría hereda 3 stats distintos, cada uno de un padre al azar; los otros 3, al azar (1 de 32 cada valor). Con un objeto recio, ese stat viene de quien lo lleva y luego 2 más."
                else "IV: en Perla se tiran 3 stats (el 2.º nunca los PS, el 3.º ni PS ni Defensa) y se pueden repetir: los PS y la Defensa se heredan menos. Los objetos recios no cuentan.",
            )
            add(
                if (white) "Naturaleza: con la Piedra Eterna, la del que la lleva la mitad de las veces (cualquiera de los dos)."
                else "Naturaleza: con la Piedra Eterna en la madre o en el Ditto, la suya la mitad de las veces.",
            )
            add("Habilidad: de las dos normales, mitad y mitad.")
            add("Huevos: cada 256 pasos, un 50 % (misma especie), 70 % (y de otro entrenador) o 20 % (otra especie o Ditto, del mismo entrenador).")
            add(
                "Nacer: ciclos de ${BreedRules.of(gen).stepsPerCycle} pasos" + (if (!white) " (y uno de más)" else "") +
                    "; con Cuerpo Llama o Escudo Magma en el equipo, la mitad. Van 5 huevos a la vez.",
            )
            add("Capturas: la fórmula del juego con Ultra Ball a 1 PS; las zonas, con lo que sale en cada una (la estación de este mes en Blanco, la hora que quieras en Perla).")
            add("La cría se resuelve entera: desde cada pareja de padres posible, cuánto falta de media si siempre haces lo mejor con cada cría (quedártela en lugar de la madre o del padre, o soltarla) y dónde poner la piedra y el recio. Luego, miles de partidas simuladas para la mitad y los 9 de cada 10.")
            add("Fuentes: PokéFinder (el generador del juego), Bulbapedia, Smogon, The Cave of Dragonflies, Serebii y WikiDex.")
        }
        if (!open) {
            Text(lines.first(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            return@Section
        }
        lines.forEach { Text(it, Modifier.padding(vertical = 3.dp), style = MaterialTheme.typography.bodyMedium) }
    }
}

// ---- Apuntar lo conseguido

/**
 * Apuntar uno tuyo (desde "Ya lo tengo" o "Apuntar uno que tengo"): qué es, su
 * sexo, su habilidad, su naturaleza, los movimientos huevo del plan que ya
 * sabe, sus IV si los sabes y si es de otro entrenador. Va a Tus Pokémon.
 */
@Composable
internal fun AddMineDialog(
    prefill: AddPrefill,
    mons: List<Mon>,
    eggMoves: List<Pair<Int, String>>,
    onDismiss: () -> Unit,
    onSave: (AddMine) -> Unit,
) {
    var value by remember { mutableStateOf(AddMine(prefill.mon, prefill.gender, prefill.ability, null, null, prefill.moves, false)) }
    val mon = value.mon?.let { id -> mons.firstOrNull { it.id == id } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Apuntar uno tuyo") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                AddMineForm(value, mons, eggMoves) { value = it }
            }
        },
        confirmButton = {
            TextButton(
                enabled = mon != null,
                onClick = {
                    if (mon != null) {
                        val g = when (mon.genderRate) {
                            0 -> 'M'
                            8 -> 'F'
                            -1 -> null
                            else -> value.gender
                        }
                        onSave(value.copy(gender = g))
                    }
                },
            ) { Text("Apuntar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** Lo que se apunta de uno tuyo. `ability` null: no la sabes; `ivs` null: no los sabes. */
internal data class AddMine(
    val mon: Int?,
    val gender: Char?,
    val ability: Int?,
    val nature: Nature?,
    /** Por stat, el suyo o null ("?"); la lista entera null: no sabes ninguno. */
    val ivs: List<Int?>?,
    val moves: List<Int>,
    val otherOt: Boolean,
)

/** El formulario de [AddMineDialog], aparte para verlo en las capturas. */
@Composable
internal fun AddMineForm(value: AddMine, mons: List<Mon>, eggMoves: List<Pair<Int, String>>, onChange: (AddMine) -> Unit) {
    val mon = value.mon?.let { id -> mons.firstOrNull { it.id == id } }
    if (mon == null) {
        MonSearch(mons, placeholder = "Qué Pokémon: nombre o número", max = 5) { m ->
            // Otro Pokémon: su habilidad ya no vale (salvo si solo tiene una).
            onChange(value.copy(mon = m.id, ability = m.abilities.filter { !it.hidden }.map { it.id }.distinct().singleOrNull()))
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PokeImage(Sprites.icon(mon.id, mon.gen), Modifier.size(40.dp))
            Spacer(Modifier.width(8.dp))
            Text(mon.displayName, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { onChange(value.copy(mon = null, ability = null)) }) { Text("Otro") }
        }
        if (mon.genderRate in 1..7) {
            // Con movimientos huevo, el sexo decide si sirve de padre (0.18.1).
            FieldLabel(
                "Sexo",
                hint = when {
                    value.moves.isEmpty() -> null
                    value.gender == null -> "Si es macho, es el padre: pasa los movimientos huevo."
                    value.gender == 'F' -> "Una hembra no pasa los movimientos huevo: solo el padre."
                    else -> null
                },
            )
            Segmented(listOf<Pair<Char?, String>>(null to "No sé", 'M' to "Macho", 'F' to "Hembra"), value.gender, Modifier.fillMaxWidth()) {
                onChange(value.copy(gender = it))
            }
        }
        // Habilidad: la que cuenta para Cuerpo Llama, Sincronía, Gran Encanto o la que pides.
        val abilities = mon.abilities.distinctBy { it.id }
        if (abilities.size > 1) {
            FieldLabel("Habilidad", hint = if (value.ability == null) "Toca la suya: sin ella, el plan no cuenta con su habilidad." else null)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                abilities.forEach { a ->
                    Pill(a.name + if (a.hidden) " (oculta)" else "", value.ability == a.id) {
                        onChange(value.copy(ability = if (value.ability == a.id) null else a.id))
                    }
                }
            }
        }
    }
    FieldLabel("Naturaleza", hint = value.nature?.label ?: "Toca la suya.")
    NatureGrid(value.nature) { n -> onChange(value.copy(nature = if (value.nature == n) null else n)) }
    // Los movimientos huevo del plan: si ya los sabe, puede ser el padre (o ya es lo que buscas).
    if (eggMoves.isNotEmpty()) {
        FieldLabel("Movimientos huevo que sabe", hint = "Un macho que los sepa los pasa a las crías. Los demás movimientos, en su página.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            eggMoves.forEach { (id, name) ->
                val on = id in value.moves
                Pill(name, on) { onChange(value.copy(moves = if (on) value.moves - id else value.moves + id)) }
            }
        }
    }
    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Sé sus IV", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = value.ivs != null, onCheckedChange = { on -> onChange(value.copy(ivs = if (on) List(6) { null } else null)) })
    }
    val ivs = value.ivs
    if (ivs != null) {
        // 0.18.2: los que no sepas, en blanco ("?"), no a 0 (un 0 es un IV de verdad y el plan cuenta con él).
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            STATS.forEachIndexed { s, name ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OptionalNumberField(ivs[s], 0..31, Modifier.fillMaxWidth()) { v -> onChange(value.copy(ivs = ivs.toMutableList().also { it[s] = v })) }
                }
            }
        }
        Text(
            "Los que no sepas, déjalos en «?».",
            Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Text(
            "Si no, el plan cuenta con que pueden ser cualquiera.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("De otro entrenador", style = MaterialTheme.typography.bodyLarge)
            Text(
                "De un intercambio o traído de otro juego: con él salen más huevos.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = value.otherOt, onCheckedChange = { onChange(value.copy(otherOt = it)) })
    }
}

/** El resumen de un plan en la lista: naturaleza, IV que pide y movimientos. */
internal fun planSummary(t: BreedTarget, dex: Dex): String = buildList {
    when (t.gender) {
        'M' -> add("macho")
        'F' -> add("hembra")
    }
    if (t.natures.isNotEmpty()) add(t.natures.sortedBy { it.ordinal }.joinToString("/") { it.label })
    t.ability?.let { add(dex.abilityName(it)) }
    val ivs = t.ivs.mapIndexedNotNull { i, r -> if (r.any) null else "${STATS[i]} ${r.label}" }
    if (ivs.isNotEmpty()) add(ivs.joinToString(" "))
    if (t.moves.isNotEmpty()) add(t.moves.joinToString(", ") { dex.moveName(it) })
}.joinToString(" · ").ifEmpty { "Sin condiciones aún" }

/** Que los juegos sin plan lo digan (con juego del contexto). */
internal fun planGameNote(ctx: GameContext, dex: Dex): String? =
    if (ctx.game == null) "Los planes son de un juego: elige Pokémon Blanco o Pokémon Perla en Ajustes (ahora miras ${ctx.label(dex)})." else null
