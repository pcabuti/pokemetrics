package com.pokemetrics.app.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Guarda y recupera el contexto y los filtros (en texto JSON). Si algo no se
 * entiende (una versión vieja, un valor que ya no existe), se ignora ese
 * trozo y se sigue: nunca falla.
 */
object StateCodec {

    fun encode(ctx: GameContext): String = buildJsonObject {
        put("game", ctx.game)
        put("gen", ctx.gen)
        put("starter", ctx.starter)
        put("fossil", ctx.fossil)
    }.toString()

    fun decodeContext(text: String?): GameContext {
        val o = parse(text) ?: return GameContext()
        val d = GameContext()
        return GameContext(
            game = if (o.containsKey("game")) o.string("game") else d.game,
            gen = o.int("gen")?.coerceIn(1, MAX_GEN) ?: d.gen,
            starter = o.string("starter"),
            fossil = o.string("fossil"),
        )
    }

    fun encode(q: Query): String = buildJsonObject {
        put("sort", q.sort.name)
        put("descending", q.descending)
        put("showForms", q.showForms)
        put("hidePost", q.hidePost)
        put("hideTrade", q.hideTrade)
        put("hideMissing", q.hideMissing)
        put("onlyRegional", q.onlyRegional)
        put("progress", q.progress)
        put("types", strings(q.types))
        put("typesAll", q.typesAll)
        put("typesNot", strings(q.typesNot))
        put("typeCount", q.typeCount)
        put("gens", ints(q.gens))
        put("stages", ints(q.stages))
        put("evoState", q.evoState?.name)
        put("evolvesBy", strings(q.evolvesBy.map { it.name }))
        put("reachedBy", strings(q.reachedBy.map { it.name }))
        put("ranges", JsonObject(q.ranges.entries.associate { (m, b) -> m.name to ints(listOf(b.min, b.max)) }))
        put("style", q.style?.name)
        put("weakTo", strings(q.weakTo))
        put("resists", strings(q.resists))
        put("immuneTo", strings(q.immuneTo))
        put("hasX4", q.hasX4)
        put("abilities", ints(q.abilities))
        put("moves", ints(q.moves))
        put("eggGroups", strings(q.eggGroups))
        put("genders", strings(q.genders.map { it.name }))
        put("categories", strings(q.categories.map { it.name }))
        put("evStats", ints(q.evStats))
        put("growth", strings(q.growth))
        put("colors", strings(q.colors))
    }.toString()

    fun decodeQuery(text: String?): Query {
        val o = parse(text) ?: return Query()
        val d = Query()
        return Query(
            sort = o.enumOf("sort", d.sort),
            descending = o.bool("descending") ?: d.descending,
            showForms = o.bool("showForms") ?: d.showForms,
            hidePost = o.bool("hidePost") ?: d.hidePost,
            hideTrade = o.bool("hideTrade") ?: d.hideTrade,
            hideMissing = o.bool("hideMissing") ?: d.hideMissing,
            onlyRegional = o.bool("onlyRegional") ?: d.onlyRegional,
            progress = o.int("progress")?.coerceIn(0, Progress.FINISHED),
            types = o.stringSet("types"),
            typesAll = o.bool("typesAll") ?: d.typesAll,
            typesNot = o.stringSet("typesNot"),
            typeCount = o.int("typeCount")?.takeIf { it == 1 || it == 2 },
            gens = o.intSet("gens"),
            stages = o.intSet("stages"),
            evoState = o.enumOrNull<EvoState>("evoState"),
            evolvesBy = o.enumSet<EvoCat>("evolvesBy"),
            reachedBy = o.enumSet<EvoCat>("reachedBy"),
            ranges = (o["ranges"] as? JsonObject)?.entries?.mapNotNull { (k, v) ->
                val m = Metric.entries.firstOrNull { it.name == k } ?: return@mapNotNull null
                val pair = runCatching { v.jsonArray.mapNotNull { it.jsonPrimitive.intOrNull } }.getOrNull()
                if (pair == null || pair.size != 2) null else m to Bounds(pair[0], pair[1])
            }?.toMap().orEmpty(),
            style = o.enumOrNull<AttackStyle>("style"),
            weakTo = o.stringSet("weakTo"),
            resists = o.stringSet("resists"),
            immuneTo = o.stringSet("immuneTo"),
            hasX4 = o.bool("hasX4") ?: d.hasX4,
            abilities = o.intSet("abilities"),
            moves = o.intSet("moves"),
            eggGroups = o.stringSet("eggGroups"),
            genders = o.enumSet<GenderKind>("genders"),
            categories = o.enumSet<Category>("categories"),
            evStats = o.intSet("evStats").filter { it in 0..5 }.toSet(),
            growth = o.stringSet("growth"),
            colors = o.stringSet("colors"),
        )
    }

    fun encode(l: ListLayout): String = buildJsonObject {
        // En orden: es el de las columnas en la lista.
        put("columns", JsonArray(l.columns.map { JsonPrimitive(it.name) }))
        put("bars", l.bars)
    }.toString()

    fun decodeLayout(text: String?): ListLayout {
        val o = parse(text) ?: return ListLayout()
        val d = ListLayout()
        val columns = (o["columns"] as? JsonArray)?.let { list ->
            list.mapNotNull { el ->
                val name = (el as? JsonPrimitive)?.contentOrNull
                ListColumn.entries.firstOrNull { it.name == name }
            }.distinct()
        }
        return ListLayout(columns = columns ?: d.columns, bars = o.bool("bars") ?: d.bars)
    }

    fun encode(q: MoveQuery): String = buildJsonObject {
        put("sort", q.sort.name)
        put("descending", q.descending)
        put("types", strings(q.types))
        put("categories", strings(q.categories.map { it.name }))
        put("onlyMachines", q.onlyMachines)
    }.toString()

    fun decodeMoveQuery(text: String?): MoveQuery {
        val o = parse(text) ?: return MoveQuery()
        val d = MoveQuery()
        return MoveQuery(
            sort = o.enumOf("sort", d.sort),
            descending = o.bool("descending") ?: d.descending,
            types = o.stringSet("types"),
            categories = o.enumSet<MoveCategory>("categories"),
            onlyMachines = o.bool("onlyMachines") ?: d.onlyMachines,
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
