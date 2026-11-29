package com.pokemetrics.app.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Guarda y recupera el contexto y los filtros (en texto JSON). Si algo no se
 * entiende (una versión vieja, un valor que ya no existe), se ignora ese
 * trozo y se sigue: nunca falla.
 */
object StateCodec {

    fun encode(ctx: GameContext): String = buildJsonObject {
        put("game", ctx.game)
        put("gen", ctx.gen)
        putJsonObject("picks") {
            ctx.picks.forEach { (game, kinds) -> putJsonObject(game) { kinds.forEach { (k, v) -> put(k, v) } } }
        }
    }.toString()

    fun decodeContext(text: String?): GameContext {
        val o = parse(text) ?: return GameContext()
        val d = GameContext()
        val picks = (o["picks"] as? JsonObject)?.mapNotNull { (game, kinds) ->
            val m = (kinds as? JsonObject)?.mapNotNull { (k, v) ->
                (v as? JsonPrimitive)?.takeIf { it.isString }?.let { k to it.content }
            }?.toMap().orEmpty()
            if (m.isEmpty()) null else game to m
        }?.toMap()
            // Antes de la 0.14.0 solo había Blanco: su inicial y su fósil iban sueltos.
            ?: listOfNotNull(
                o.string("starter")?.let { GameContext.STARTER to it },
                o.string("fossil")?.let { GameContext.FOSSIL to it },
            ).toMap().takeIf { it.isNotEmpty() }?.let { mapOf(GameContext.WHITE to it) }.orEmpty()
        return GameContext(
            game = if (o.containsKey("game")) o.string("game") else d.game,
            gen = o.int("gen")?.coerceIn(1, MAX_GEN) ?: d.gen,
            picks = picks,
        )
    }

    // Un Pick se guarda en dos listas: lo pedido con su nombre de siempre ("types") y
    // lo excluido con "Not" detrás ("typesNot"): lo guardado antes de la 0.7.0 se lee igual.
    // Los de sí o no, como "yes"/"no" en una clave nueva (antes eran interruptores).

    fun encode(q: Query): String = buildJsonObject {
        put("sort", q.sort.name)
        put("sortFormula", q.sortFormula)
        put("descending", q.descending)
        put("showForms", q.showForms)
        pickEnums("phases", q.phases)
        tri("regionalState", q.regional)
        put("progress", q.progress)
        pickStrings("types", q.types)
        put("typesAll", q.typesAll)
        put("typeCount", q.typeCount)
        pickInts("gens", q.gens)
        pickInts("stages", q.stages)
        pickEnums("evoStates", q.evoStates)
        pickEnums("evolvesBy", q.evolvesBy)
        pickEnums("reachedBy", q.reachedBy)
        put("ranges", JsonObject(q.ranges.entries.associate { (m, b) -> m.name to ints(listOf(b.min, b.max)) }))
        // Tus fórmulas: [número, mínimo o null, máximo o null].
        put(
            "formulaRanges",
            JsonArray(
                q.formulaRanges.entries.filter { !it.value.isEmpty }.map { (id, r) ->
                    JsonArray(listOf(JsonPrimitive(id), JsonPrimitive(r.min), JsonPrimitive(r.max)))
                },
            ),
        )
        pickEnums("styles", q.styles)
        pickStrings("weakTo", q.weakTo)
        pickStrings("resists", q.resists)
        pickStrings("immuneTo", q.immuneTo)
        tri("x4", q.x4)
        pickInts("abilities", q.abilities)
        put("abilityWay", q.abilityWay.name)
        pickInts("moves", q.moves)
        put("movesInGame", q.movesInGame)
        pickStrings("eggGroups", q.eggGroups)
        pickEnums("genders", q.genders)
        pickEnums("categories", q.categories)
        pickInts("evStats", q.evStats)
        pickStrings("growth", q.growth)
        pickStrings("colors", q.colors)
    }.toString()

    /**
     * Un [Query] para llevar en una ruta (0.18.4: la copia de la lista que se abre
     * desde la cobertura del build): su JSON en Base64 de URL, sin nada que haya
     * que escapar. Lo que no se entienda, un [Query] vacío.
     */
    fun encodeRoute(q: Query): String =
        java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(encode(q).toByteArray(Charsets.UTF_8))

    fun decodeRoute(text: String?): Query = decodeQuery(
        text?.let { runCatching { String(java.util.Base64.getUrlDecoder().decode(it), Charsets.UTF_8) }.getOrNull() },
    )

    fun decodeQuery(text: String?): Query {
        val o = parse(text) ?: return Query()
        val d = Query()
        // Hasta la 0.6.0: interruptores para quitar fases, "solo regional", un estado y un estilo.
        val oldNo = buildSet {
            if (o.bool("hidePost") == true) add(Phase.POST)
            if (o.bool("hideTrade") == true) add(Phase.TRADE)
            if (o.bool("hideMissing") == true) add(Phase.NONE)
        }
        val phases = o.pickEnums<Phase>("phases").let { Pick(it.yes, it.no + oldNo).normalized() }
        return Query(
            sort = o.enumOf("sort", d.sort),
            sortFormula = o.int("sortFormula"),
            descending = o.bool("descending") ?: d.descending,
            showForms = o.bool("showForms") ?: d.showForms,
            phases = phases,
            regional = o.tri("regionalState") ?: if (o.bool("onlyRegional") == true) true else null,
            progress = o.int("progress")?.coerceIn(0, Progress.FINISHED),
            types = o.pickStrings("types"),
            typesAll = o.bool("typesAll") ?: d.typesAll,
            typeCount = o.int("typeCount")?.takeIf { it == 1 || it == 2 },
            gens = o.pickInts("gens"),
            stages = o.pickInts("stages"),
            evoStates = o.pickEnums<EvoState>("evoStates").let { p ->
                o.enumOrNull<EvoState>("evoState")?.let { Pick(p.yes + it, p.no) } ?: p
            },
            evolvesBy = o.pickEnums("evolvesBy"),
            reachedBy = o.pickEnums("reachedBy"),
            ranges = (o["ranges"] as? JsonObject)?.entries?.mapNotNull { (k, v) ->
                val m = Metric.entries.firstOrNull { it.name == k } ?: return@mapNotNull null
                val pair = runCatching { v.jsonArray.mapNotNull { it.jsonPrimitive.intOrNull } }.getOrNull()
                if (pair == null || pair.size != 2) null else m to Bounds(pair[0], pair[1])
            }?.toMap().orEmpty(),
            formulaRanges = o.list("formulaRanges").mapNotNull { el ->
                val a = el as? JsonArray ?: return@mapNotNull null
                val id = (a.getOrNull(0) as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
                val min = (a.getOrNull(1) as? JsonPrimitive)?.doubleOrNull
                val max = (a.getOrNull(2) as? JsonPrimitive)?.doubleOrNull
                ValueRange(min, max).takeIf { !it.isEmpty }?.let { id to it }
            }.toMap(),
            styles = o.pickEnums<AttackStyle>("styles").let { p ->
                o.enumOrNull<AttackStyle>("style")?.let { Pick(p.yes + it, p.no) } ?: p
            },
            weakTo = o.pickStrings("weakTo"),
            resists = o.pickStrings("resists"),
            immuneTo = o.pickStrings("immuneTo"),
            x4 = o.tri("x4") ?: if (o.bool("hasX4") == true) true else null,
            abilities = o.pickInts("abilities"),
            abilityWay = o.enumOf("abilityWay", AbilityWay.ANY),
            moves = o.pickInts("moves"),
            movesInGame = o.bool("movesInGame"),
            eggGroups = o.pickStrings("eggGroups"),
            genders = o.pickEnums("genders"),
            categories = o.pickEnums("categories"),
            evStats = o.pickInts("evStats").filter { it in 0..5 },
            growth = o.pickStrings("growth"),
            colors = o.pickStrings("colors"),
        )
    }

    /** Tus fórmulas (0.19.0): número, nombre y lo que calcula. */
    fun encodeFormulas(list: List<StatFormula>): String = JsonArray(
        list.map { f ->
            buildJsonObject {
                put("id", f.id)
                put("name", f.name)
                put("text", f.text)
            }
        },
    ).toString()

    fun decodeFormulas(text: String?): List<StatFormula> {
        val list = runCatching { text?.let { Json.parseToJsonElement(it) as? JsonArray } }.getOrNull() ?: return emptyList()
        return list.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = o.int("id") ?: return@mapNotNull null
            val t = o.string("text")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            StatFormula(id, o.string("name")?.takeIf { it.isNotBlank() } ?: StatFormula.defaultName(t), t)
        }.distinctBy { it.id }
    }

    fun encode(l: ListLayout): String = buildJsonObject {
        // En orden: es el de las columnas en la lista.
        put(
            "columns",
            JsonArray(
                l.columns.map { c ->
                    when (c) {
                        is ListColumn -> JsonPrimitive(c.name)
                        // Tus fórmulas, por su número (0.19.0).
                        is FormulaRef -> JsonPrimitive("f:${c.id}")
                    }
                },
            ),
        )
        put("bars", l.bars)
    }.toString()

    fun decodeLayout(text: String?): ListLayout {
        val o = parse(text) ?: return ListLayout()
        val d = ListLayout()
        val columns = (o["columns"] as? JsonArray)?.let { list ->
            list.mapNotNull { el ->
                val name = (el as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                if (name.startsWith("f:")) name.removePrefix("f:").toIntOrNull()?.let { FormulaRef(it) }
                else ListColumn.entries.firstOrNull { it.name == name }
            }.distinct()
        }
        return ListLayout(columns = columns ?: d.columns, bars = o.bool("bars") ?: d.bars)
    }

    fun encode(q: MoveQuery): String = buildJsonObject {
        put("sort", q.sort.name)
        put("descending", q.descending)
        put("progress", q.progress)
        pickEnums("phases", q.phases)
        pickEnums("ways", q.ways)
        q.learner?.let { l ->
            put(
                "learner",
                buildJsonObject {
                    put("mon", l.mon)
                    put("learns", l.learns)
                    pickEnums("ways", l.ways)
                    put("inGame", l.inGame)
                },
            )
        }
        pickStrings("types", q.types)
        pickEnums("categories", q.categories)
        // En orden: "contra Agua/Tierra".
        put("against", JsonArray(q.against.map { JsonPrimitive(it) }))
        pickEnums("hits", q.hits)
        put("ranges", JsonObject(q.ranges.entries.associate { (m, b) -> m.name to ints(listOf(b.min, b.max)) }))
        tri("neverMissesState", q.neverMisses)
        tri("onlyDamage", q.onlyDamage)
        tri("fixedPower", q.fixedPower)
        pickEnums("powerCases", q.powerCases)
        pickEnums("fixedDamage", q.fixedDamage)
        tri("variableTypeState", q.variableType)
        pickEnums("effects", q.effects)
        pickEnums("statDirs", q.statDirs)
        pickEnums("stats", q.stats)
        pickEnums("features", q.features)
        pickEnums("boosts", q.boosts)
        pickEnums("targets", q.targets)
        pickInts("gens", q.gens)
    }.toString()

    fun decodeMoveQuery(text: String?): MoveQuery {
        val o = parse(text) ?: return MoveQuery()
        val d = MoveQuery()
        // Hasta la 0.5.0, "Solo MT/MO" era un interruptor aparte; en la 0.6.0, quitar fases eran
        // interruptores, "No hace contacto" una característica y los de sí o no, solo "sí".
        val ways = o.pickEnums<LearnWay>("ways").let {
            if (o.bool("onlyMachines") == true) Pick(it.yes + LearnWay.MACHINE, it.no) else it
        }
        val oldNo = buildSet {
            if (o.bool("hidePost") == true) add(Phase.POST)
            if (o.bool("hideTrade") == true) add(Phase.TRADE)
            if (o.bool("hideMissing") == true) add(Phase.NONE)
        }
        val features = o.pickEnums<MoveFeature>("features").let {
            if ("NO_CONTACT" in o.stringSet("features")) Pick(it.yes - MoveFeature.CONTACT, it.no + MoveFeature.CONTACT) else it
        }
        val learner = (o["learner"] as? JsonObject)?.let { l ->
            // "learns" nulo: elegido, pero sin filtrar (desde la 0.8.0); sin la clave, lo aprende.
            l.int("mon")?.let {
                LearnerFilter(it, if ("learns" in l) l.bool("learns") else true, l.pickEnums("ways"), inGame = l.bool("inGame"))
            }
        }
        return MoveQuery(
            sort = o.enumOf("sort", d.sort),
            descending = o.bool("descending") ?: d.descending,
            progress = o.int("progress")?.coerceIn(0, Progress.FINISHED),
            phases = o.pickEnums<Phase>("phases").let { Pick(it.yes, it.no + oldNo).normalized() },
            ways = ways,
            learner = learner,
            types = o.pickStrings("types"),
            categories = o.pickEnums("categories"),
            against = o.list("against").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.distinct().take(2),
            hits = o.pickEnums("hits"),
            ranges = (o["ranges"] as? JsonObject)?.entries?.mapNotNull { (k, v) ->
                val m = MoveStat.entries.firstOrNull { it.name == k } ?: return@mapNotNull null
                val pair = runCatching { v.jsonArray.mapNotNull { it.jsonPrimitive.intOrNull } }.getOrNull()
                if (pair == null || pair.size != 2) null else m to Bounds(pair[0], pair[1])
            }?.toMap().orEmpty(),
            neverMisses = o.tri("neverMissesState") ?: if (o.bool("neverMisses") == true) true else null,
            onlyDamage = o.tri("onlyDamage"),
            fixedPower = o.tri("fixedPower"),
            powerCases = o.pickEnums("powerCases"),
            fixedDamage = o.pickEnums("fixedDamage"),
            variableType = o.tri("variableTypeState") ?: if (o.bool("variableType") == true) true else null,
            effects = o.pickEnums("effects"),
            statDirs = o.pickEnums("statDirs"),
            stats = o.pickEnums("stats"),
            features = features,
            boosts = o.pickEnums("boosts"),
            targets = o.pickEnums("targets"),
            gens = o.pickInts("gens").filter { it in 1..MAX_GEN },
        )
    }

    fun encode(q: AbilityQuery): String = buildJsonObject {
        put("progress", q.progress)
        pickEnums("phases", q.phases)
        pickEnums("slots", q.slots)
        pickStrings("types", q.types)
        q.count?.let { put("count", ints(listOf(it.min, it.max))) }
        tri("oneFamilyState", q.oneFamily)
        pickStrings("effects", Pick(q.effects.yes.map { it.key }.toSet(), q.effects.no.map { it.key }.toSet()))
        pickInts("gens", q.gens)
    }.toString()

    fun decodeAbilityQuery(text: String?): AbilityQuery {
        val o = parse(text) ?: return AbilityQuery()
        val effects = o.pickStrings("effects")
        return AbilityQuery(
            progress = o.int("progress")?.coerceIn(0, Progress.FINISHED),
            phases = o.pickEnums<Phase>("phases").normalized(),
            slots = o.pickEnums("slots"),
            types = o.pickStrings("types"),
            count = o.list("count").mapNotNull { (it as? JsonPrimitive)?.intOrNull }.takeIf { it.size == 2 }?.let { Bounds(it[0], it[1]) },
            oneFamily = o.tri("oneFamilyState"),
            effects = Pick(
                effects.yes.mapNotNull(AbilityEffect::of).toSet(),
                effects.no.mapNotNull(AbilityEffect::of).toSet(),
            ),
            gens = o.pickInts("gens").filter { it in 3..MAX_GEN },
        )
    }

    /** Las medallas de cada partida, por juego ({"white": 5}). */
    fun encodeBadges(map: Map<String, Int>): String =
        JsonObject(map.entries.associate { (g, b) -> g to JsonPrimitive(b) }).toString()

    fun decodeBadges(text: String?): Map<String, Int> {
        val o = parse(text) ?: return emptyMap()
        return o.entries.mapNotNull { (g, v) -> (v as? JsonPrimitive)?.intOrNull?.takeIf { it in 0..Progress.FINISHED }?.let { g to it } }.toMap()
    }

    /** Los Caramelos Raros que tienes, por juego (0.20.0). */
    fun encodeCounts(map: Map<String, Int>): String =
        JsonObject(map.entries.associate { (g, n) -> g to JsonPrimitive(n) }).toString()

    fun decodeCounts(text: String?): Map<String, Int> {
        val o = parse(text) ?: return emptyMap()
        return o.entries.mapNotNull { (g, v) -> (v as? JsonPrimitive)?.intOrNull?.takeIf { it in 0..999 }?.let { g to it } }.toMap()
    }

    fun encode(q: ZoneQuery): String = buildJsonObject {
        put("text", q.text)
        pickStrings("methods", Pick(q.methods.yes.map { it.key }.toSet(), q.methods.no.map { it.key }.toSet()))
        put("season", q.season ?: "all")
        put("time", q.time)
        put("gba", q.gba.key)
        put("radar", q.radar)
        put("swarm", q.swarm)
        pickInts("evs", q.evs)
        putJsonObject("only") { q.only.forEach { (s, b) -> put(s.toString(), ints(listOf(b.min, b.max))) } }
        q.useful?.let { put("useful", ints(listOf(it.min, it.max))) }
        q.levels?.let { put("levels", ints(listOf(it.min, it.max))) }
        put("mon", q.mon)
        tri("monIn", q.monIn)
        tri("trainable", q.trainable)
        // Desde la 0.18.6, "Se puede entrenar" se guarda aparte (antes iba con los EVs).
        put("trainableV", true)
        put("sort", q.sort.name)
        put("desc", q.desc)
    }.toString()

    fun decodeZoneQuery(text: String?): ZoneQuery {
        val o = parse(text) ?: return ZoneQuery()
        val d = ZoneQuery()
        val methods = o.pickStrings("methods")
        fun bounds(el: JsonElement?): Bounds? = (el as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.intOrNull }
            ?.takeIf { it.size == 2 && it[0] in 0..100 && it[1] in it[0]..100 }?.let { Bounds(it[0], it[1]) }
        return ZoneQuery(
            text = o.string("text") ?: "",
            methods = Pick(methods.yes.mapNotNull(ZoneMethod::of).toSet(), methods.no.mapNotNull(ZoneMethod::of).toSet()),
            season = when (val s = o.string("season")) {
                null -> d.season
                "all" -> null
                ZoneQuery.NOW -> ZoneQuery.NOW
                else -> Season.of(s)?.key ?: d.season
            },
            time = DayTime.of(o.string("time"))?.key,
            gba = GbaGame.of(o.string("gba")),
            radar = o.bool("radar") ?: false,
            swarm = o.bool("swarm") ?: false,
            evs = o.pickInts("evs").filter { it in 0..5 },
            only = (o["only"] as? JsonObject)?.mapNotNull { (k, v) ->
                val s = k.toIntOrNull()?.takeIf { it in 0..5 } ?: return@mapNotNull null
                bounds(v)?.let { s to it }
            }?.toMap().orEmpty(),
            useful = bounds(o["useful"]),
            levels = (o["levels"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.intOrNull }
                ?.takeIf { it.size == 2 && it[0] in 1..100 && it[1] in it[0]..100 }?.let { Bounds(it[0], it[1]) },
            mon = o.int("mon"),
            monIn = o.tri("monIn"),
            trainable = o.tri("trainable")
                ?: if (o["trainableV"] == null && (o.list("evs").isNotEmpty() || o.list("evsNot").isNotEmpty())) true else null,
            sort = o.enumOf("sort", d.sort),
            desc = o.bool("desc") ?: false,
        )
    }

    /** El juego elegido para ver lo que se aprende, por generación ({"4": 10}). */
    fun encodeVersions(map: Map<Int, Int>): String =
        JsonObject(map.entries.associate { (g, v) -> g.toString() to JsonPrimitive(v) }).toString()

    fun decodeVersions(text: String?): Map<Int, Int> {
        val o = parse(text) ?: return emptyMap()
        return o.entries.mapNotNull { (k, v) ->
            val g = k.toIntOrNull()?.takeIf { it in 1..MAX_GEN } ?: return@mapNotNull null
            val vg = (v as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            g to vg
        }.toMap()
    }

    // ---- Los builds (0.13.0): una lista; si uno no se entiende, se salta (los demás, intactos).

    fun encodeBuilds(list: List<Build>): String = JsonArray(
        list.map { b ->
            buildJsonObject {
                put("id", b.id)
                put("mon", b.mon)
                put("moves", JsonArray(b.moves.map { m -> m?.let { JsonPrimitive(it) } ?: JsonNull }))
                put("item", b.item)
                put("ability", b.ability)
                put("level", b.level)
                put("nature", b.nature?.key)
                put("ivs", ints(b.ivs))
                put("evs", ints(b.evs))
                put("situational", b.situational)
                put("mine", b.mine)
                put("nick", b.nick)
                put("pokerus", b.pokerus)
                put("trainZone", b.trainZone)
                put("evLog", JsonArray(b.evLog.map { st -> buildJsonObject { put("d", ints(st.delta)); put("l", st.label) } }))
                b.evGoal?.let { put("evGoal", ints(it)) }
                b.gender?.let { put("gender", it.toString()) }
                if (b.ivsKnown) put("ivsKnown", true)
                if (b.otherOt) put("otherOt", true)
                b.ivLow?.let { put("ivLo", ints(it)) }
                b.ivHigh?.let { put("ivHi", ints(it)) }
                if (b.cases.any { it != null }) put("cases", JsonArray(b.cases.map { k -> k?.let { JsonPrimitive(it) } ?: JsonNull }))
                b.weather?.let { put("weather", it) }
                if (b.battle.isNotEmpty()) put("battle", JsonArray(b.battle.sorted().map { JsonPrimitive(it) }))
                if (b.atkStage != 0) put("atkStage", b.atkStage)
                if (b.spaStage != 0) put("spaStage", b.spaStage)
                if (b.foes.isNotEmpty()) put("foes", ints(b.foes))
            }
        },
    ).toString()

    fun decodeBuilds(text: String?): List<Build> {
        val arr = text?.let { runCatching { Json.parseToJsonElement(it) as? JsonArray }.getOrNull() } ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = o.prim("id")?.longOrNull ?: return@mapNotNull null
            val mon = o.int("mon") ?: return@mapNotNull null
            val d = Build(id = id, mon = mon)
            val moves = o.list("moves").map { (it as? JsonPrimitive)?.intOrNull }.take(4)
            val ivs = o.list("ivs").mapNotNull { (it as? JsonPrimitive)?.intOrNull }
            val evs = o.list("evs").mapNotNull { (it as? JsonPrimitive)?.intOrNull }
            val cases = o.list("cases").map { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }.take(4)
            Build(
                id = id,
                mon = mon,
                moves = moves + List(4 - moves.size) { null },
                item = o.string("item"),
                ability = o.int("ability"),
                level = o.int("level")?.takeIf { it in 1..100 } ?: d.level,
                nature = Nature.of(o.string("nature")),
                ivs = ivs.takeIf { l -> l.size == 6 && l.all { it in 0..Build.MAX_IV } } ?: d.ivs,
                evs = evs.takeIf { l -> l.size == 6 && l.all { it in 0..Build.MAX_EV } } ?: d.evs,
                situational = o.bool("situational") ?: false,
                mine = o.bool("mine") ?: false,
                nick = o.string("nick")?.takeIf { it.isNotBlank() },
                pokerus = o.bool("pokerus") ?: false,
                trainZone = o.string("trainZone"),
                evLog = o.list("evLog").mapNotNull { st ->
                    val x = st as? JsonObject ?: return@mapNotNull null
                    val dl = x.list("d").mapNotNull { (it as? JsonPrimitive)?.intOrNull }.takeIf { it.size == 6 }
                    dl?.let { EvStep(it, x.string("l") ?: "") }
                }.takeLast(EvTraining.LOG_SIZE),
                evGoal = o.list("evGoal").mapNotNull { (it as? JsonPrimitive)?.intOrNull }.takeIf(EvTraining::goalValid),
                gender = o.string("gender")?.firstOrNull()?.takeIf { it == 'M' || it == 'F' },
                ivsKnown = o.bool("ivsKnown") ?: false,
                otherOt = o.bool("otherOt") ?: false,
                ivLow = o.list("ivLo").mapNotNull { (it as? JsonPrimitive)?.intOrNull }.takeIf { l -> l.size == 6 && l.all { it in 0..Build.MAX_IV } },
                ivHigh = o.list("ivHi").mapNotNull { (it as? JsonPrimitive)?.intOrNull }.takeIf { l -> l.size == 6 && l.all { it in 0..Build.MAX_IV } },
                cases = cases + List(4 - cases.size) { null },
                weather = o.string("weather")?.takeIf { it == Weather.NONE || Weather.of(it) != null },
                battle = o.list("battle").mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
                    .filter { BattleCond.of(it) != null }.toSet(),
                atkStage = o.int("atkStage")?.coerceIn(-Stages.MAX, Stages.MAX) ?: 0,
                spaStage = o.int("spaStage")?.coerceIn(-Stages.MAX, Stages.MAX) ?: 0,
                foes = o.list("foes").mapNotNull { (it as? JsonPrimitive)?.intOrNull }.distinct(),
            )
        }.distinctBy { it.id }
    }

    // ---- El ayudante de cría (0.17.0)

    fun encodePlans(list: List<BreedPlanSpec>): String = JsonArray(
        list.map { p ->
            val t = p.target
            buildJsonObject {
                put("id", p.id)
                put("mon", t.mon)
                t.gender?.let { put("gender", it.toString()) }
                put("natures", strings(t.natures.map { it.key }))
                t.ability?.let { put("ability", it) }
                put("ivMin", ints(t.ivs.map { it.min }))
                put("ivMax", ints(t.ivs.map { it.max }))
                put("moves", ints(t.moves))
                if (t.daycare.isNotEmpty()) put("daycare", JsonArray(t.daycare.map { JsonPrimitive(it) }))
            }
        },
    ).toString()

    fun decodePlans(text: String?): List<BreedPlanSpec> {
        val arr = text?.let { runCatching { Json.parseToJsonElement(it) as? JsonArray }.getOrNull() } ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = o.prim("id")?.longOrNull ?: return@mapNotNull null
            val mon = o.int("mon") ?: return@mapNotNull null
            val mins = o.list("ivMin").mapNotNull { (it as? JsonPrimitive)?.intOrNull }
            val maxs = o.list("ivMax").mapNotNull { (it as? JsonPrimitive)?.intOrNull }
            val ivs = if (mins.size == 6 && maxs.size == 6) List(6) { IvRange(mins[it].coerceIn(0, 31), maxs[it].coerceIn(0, 31)) }
            else List(6) { IvRange.ANY }
            BreedPlanSpec(
                id,
                BreedTarget(
                    mon = mon,
                    gender = o.string("gender")?.firstOrNull()?.takeIf { it == 'M' || it == 'F' },
                    natures = o.stringSet("natures").mapNotNull { Nature.of(it) }.toSet(),
                    ability = o.int("ability"),
                    ivs = ivs,
                    moves = o.list("moves").mapNotNull { (it as? JsonPrimitive)?.intOrNull }.distinct().take(4),
                    daycare = o.list("daycare").mapNotNull { (it as? JsonPrimitive)?.longOrNull }.distinct().take(2),
                ),
            )
        }.distinctBy { it.id }
    }

    /** Los objetos para criar, por juego. */
    fun encodeBreedItems(m: Map<String, Set<String>>): String =
        buildJsonObject { for ((k, v) in m) put(k, strings(v.sorted())) }.toString()

    fun decodeBreedItems(text: String?): Map<String, Set<String>> {
        val o = text?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: return emptyMap()
        return o.keys.associateWith { k -> o.stringSet(k).filter { it == BreedItems.EVERSTONE || it == BreedItems.HEART_SCALE || it in BreedItems.POWER }.toSet() }
            .filterValues { it.isNotEmpty() }
    }

    fun encodeBreedTimes(t: BreedTimes): String = buildJsonObject {
        put("bike", t.bikeStepsPerSecond)
        put("encounter", t.encounterSeconds)
        put("catch", t.catchSeconds)
        put("ball", t.ballSeconds)
        put("egg", t.eggSeconds)
        put("check", t.checkSeconds)
        put("swap", t.swapSeconds)
        put("level", t.levelSeconds)
        put("candy", t.candySeconds)
        put("subway", t.subwaySeconds)
    }.toString()

    fun decodeBreedTimes(text: String?): BreedTimes {
        val o = text?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: return BreedTimes.DEFAULT
        val d = BreedTimes.DEFAULT
        fun sec(key: String, def: Int) = o.int(key)?.takeIf { it in 0..3600 } ?: def
        return BreedTimes(
            bikeStepsPerSecond = o.prim("bike")?.doubleOrNull?.takeIf { it in 1.0..60.0 } ?: d.bikeStepsPerSecond,
            encounterSeconds = sec("encounter", d.encounterSeconds),
            catchSeconds = sec("catch", d.catchSeconds),
            ballSeconds = sec("ball", d.ballSeconds),
            eggSeconds = sec("egg", d.eggSeconds),
            checkSeconds = sec("check", d.checkSeconds),
            swapSeconds = sec("swap", d.swapSeconds),
            levelSeconds = sec("level", d.levelSeconds),
            candySeconds = sec("candy", d.candySeconds),
            subwaySeconds = sec("subway", d.subwaySeconds),
        )
    }

    private fun JsonObjectBuilder.pickStrings(key: String, p: Pick<String>) {
        put(key, strings(p.yes))
        put(key + "Not", strings(p.no))
    }

    private fun JsonObjectBuilder.pickInts(key: String, p: Pick<Int>) {
        put(key, ints(p.yes.sorted()))
        put(key + "Not", ints(p.no.sorted()))
    }

    private fun <E : Enum<E>> JsonObjectBuilder.pickEnums(key: String, p: Pick<E>) {
        put(key, strings(p.yes.map { it.name }))
        put(key + "Not", strings(p.no.map { it.name }))
    }

    private fun JsonObjectBuilder.tri(key: String, v: Boolean?) {
        put(key, v?.let { if (it) "yes" else "no" })
    }

    private fun JsonObject.tri(key: String): Boolean? = when (string(key)) {
        "yes" -> true
        "no" -> false
        else -> null
    }

    private fun JsonObject.pickStrings(key: String): Pick<String> = Pick(stringSet(key), stringSet(key + "Not"))
    private fun JsonObject.pickInts(key: String): Pick<Int> = Pick(intSet(key), intSet(key + "Not"))
    private inline fun <reified E : Enum<E>> JsonObject.pickEnums(key: String): Pick<E> = Pick(enumSet(key), enumSet(key + "Not"))

    private fun parse(text: String?): JsonObject? =
        text?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }

    private fun strings(values: Collection<String>) = JsonArray(values.sorted().map { JsonPrimitive(it) })
    private fun ints(values: Collection<Int>) = JsonArray(values.map { JsonPrimitive(it) })

    private fun JsonObject.prim(key: String): JsonPrimitive? = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }
    private fun JsonObject.string(key: String): String? = prim(key)?.contentOrNull
    private fun JsonObject.int(key: String): Int? = prim(key)?.intOrNull
    private fun JsonObject.bool(key: String): Boolean? = prim(key)?.booleanOrNull
    private fun JsonObject.list(key: String): List<JsonElement> = (this[key] as? JsonArray).orEmpty()
    private fun JsonObject.stringSet(key: String): Set<String> =
        list(key).mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.toSet()
    private fun JsonObject.intSet(key: String): Set<Int> =
        list(key).mapNotNull { (it as? JsonPrimitive)?.intOrNull }.toSet()

    private inline fun <reified E : Enum<E>> JsonObject.enumOrNull(key: String): E? =
        string(key)?.let { name -> enumValues<E>().firstOrNull { it.name == name } }

    private inline fun <reified E : Enum<E>> JsonObject.enumOf(key: String, default: E): E =
        enumOrNull<E>(key) ?: default

    private inline fun <reified E : Enum<E>> JsonObject.enumSet(key: String): Set<E> =
        stringSet(key).mapNotNull { name -> enumValues<E>().firstOrNull { it.name == name } }.toSet()
}
