package com.pokemetrics.app.model

import kotlin.math.max

enum class MetricGroup(val label: String) {
    BASICS("Básicos"),
    STATS("Stats base"),
    TYPES("Tipos"),
    BODY("Físico"),
    EVOLUTION("Evolución"),
    TRAINING("Entrenamiento y cría"),
    GAME("En el juego"),
}

/**
 * Todo lo que se puede medir de un Pokémon: sirve para ordenar la lista y,
 * los que tienen [rangeable], para filtrar por un rango.
 */
enum class Metric(
    val label: String,
    /** Lo que se escribe bajo el valor, en la columna de la derecha de la lista. */
    val short: String,
    val group: MetricGroup,
    /** De mayor a menor al elegirla (los stats, sí; el número, no). */
    val descByDefault: Boolean,
    val rangeable: Boolean = false,
    val needsGame: Boolean = false,
    val minGen: Int = 1,
) {
    NATIONAL("Número de la Pokédex Nacional", "Nº", MetricGroup.BASICS, false),
    REGIONAL("Número de la Pokédex regional", "Reg.", MetricGroup.BASICS, false, needsGame = true),
    NAME("Nombre", "", MetricGroup.BASICS, false),
    TYPE("Tipo", "", MetricGroup.BASICS, false),
    GENERATION("Generación en la que apareció", "Gen", MetricGroup.BASICS, false),

    TOTAL("Total de stats", "Total", MetricGroup.STATS, true, rangeable = true),
    HP("PS", "PS", MetricGroup.STATS, true, rangeable = true),
    ATTACK("Ataque", "At", MetricGroup.STATS, true, rangeable = true),
    DEFENSE("Defensa", "Df", MetricGroup.STATS, true, rangeable = true),
    SP_ATTACK("Ataque Especial", "AtE", MetricGroup.STATS, true, rangeable = true),
    SP_DEFENSE("Defensa Especial", "DfE", MetricGroup.STATS, true, rangeable = true, minGen = 2),
    SPEED("Velocidad", "Vel", MetricGroup.STATS, true, rangeable = true),
    BEST_ATTACK("Mejor ataque (el mayor de At y AtE)", "Mejor", MetricGroup.STATS, true, rangeable = true),
    PHYSICAL_BULK("Aguante físico (PS × Defensa)", "PS×Df", MetricGroup.STATS, true),
    SPECIAL_BULK("Aguante especial (PS × Def. Especial)", "PS×DfE", MetricGroup.STATS, true),

    WEAKNESSES("Número de debilidades", "Debil.", MetricGroup.TYPES, false, rangeable = true),
    WEAK_X4("Debilidades dobles (×4)", "×4", MetricGroup.TYPES, false),
    RESISTANCES("Resistencias e inmunidades", "Resist.", MetricGroup.TYPES, true, rangeable = true),
    IMMUNITIES("Inmunidades", "Inmun.", MetricGroup.TYPES, true),

    WEIGHT("Peso", "kg", MetricGroup.BODY, true, rangeable = true),
    HEIGHT("Altura", "m", MetricGroup.BODY, true, rangeable = true),

    STAGE("Etapa evolutiva", "Etapa", MetricGroup.EVOLUTION, false),
    EVOLUTION_LEVEL("Nivel al que se evoluciona hasta él", "Nv.", MetricGroup.EVOLUTION, false),
    EVOLVES_AT("Nivel al que evoluciona", "Evol.", MetricGroup.EVOLUTION, false),
    EVOLUTIONS_LEFT("Evoluciones que le quedan", "Evos", MetricGroup.EVOLUTION, true),

    CAPTURE_RATE("Ratio de captura (más alto, más fácil)", "Captura", MetricGroup.TRAINING, true, rangeable = true),
    EV_YIELD("EVs que da al derrotarlo", "EVs", MetricGroup.TRAINING, true, minGen = 3),
    EGG_CYCLES("Ciclos para eclosionar el huevo", "Ciclos", MetricGroup.TRAINING, false, minGen = 2),
    BASE_FRIENDSHIP("Amistad base", "Amistad", MetricGroup.TRAINING, true, minGen = 2),
    GROWTH("Experiencia para llegar al nivel 100", "Exp.", MetricGroup.TRAINING, false),
    MALE_RATE("Proporción de machos", "%♂", MetricGroup.TRAINING, true, minGen = 2),

    AVAILABILITY("Cuándo se consigue en la aventura", "", MetricGroup.GAME, false, needsGame = true),
    OBTAIN_LEVEL("Nivel más bajo al que se consigue", "Nv.", MetricGroup.GAME, false, needsGame = true);

    fun availableIn(gen: Int, hasGame: Boolean): Boolean = gen >= minGen && (!needsGame || hasGame)

    /** El nombre en la generación [gen]: en la 1, el Ataque Especial es el Especial. */
    fun labelIn(gen: Int): String = when {
        gen != 1 -> label
        this == SP_ATTACK -> "Especial"
        this == SPECIAL_BULK -> "Aguante especial (PS × Especial)"
        else -> label
    }

    fun shortIn(gen: Int): String = when {
        gen != 1 -> short
        this == SP_ATTACK -> "Esp"
        this == SPECIAL_BULK -> "PS×Esp"
        else -> short
    }

    /** El valor para ordenar y filtrar (null: no tiene, va al final). */
    fun value(m: Mon): Double? = when (this) {
        NATIONAL -> m.number + if (m.isForm) 0.5 else 0.0
        REGIONAL -> m.regional?.toDouble()
        NAME -> null
        TYPE -> (m.types[0].index * 100 + (m.types.getOrNull(1)?.index ?: -1) + 1).toDouble()
        GENERATION -> m.originGen.toDouble()
        TOTAL -> m.total.toDouble()
        HP -> m.hp.toDouble()
        ATTACK -> m.attack.toDouble()
        DEFENSE -> m.defense.toDouble()
        SP_ATTACK -> m.spAttack.toDouble()
        SP_DEFENSE -> m.spDefense.toDouble()
        SPEED -> m.speed.toDouble()
        BEST_ATTACK -> max(m.attack, m.spAttack).toDouble()
        PHYSICAL_BULK -> (m.hp * m.defense).toDouble()
        SPECIAL_BULK -> (m.hp * m.spDefense).toDouble()
        WEAKNESSES -> m.weaknessCount.toDouble()
        WEAK_X4 -> m.weak4.size.toDouble()
        RESISTANCES -> m.resistanceCount.toDouble()
        IMMUNITIES -> m.immune.size.toDouble()
        WEIGHT -> m.entry.w.toDouble()
        HEIGHT -> m.entry.h.toDouble()
        STAGE -> m.stage.toDouble()
        EVOLUTION_LEVEL -> m.incoming.mapNotNull { it.level }.minOrNull()?.toDouble()
        EVOLVES_AT -> m.evolutions.mapNotNull { it.level }.minOrNull()?.toDouble()
        EVOLUTIONS_LEFT -> m.evolutionsLeft.toDouble()
        CAPTURE_RATE -> m.speciesEntry.cr.toDouble()
        EV_YIELD -> m.evs?.sum()?.toDouble()
        EGG_CYCLES -> if (m.gen >= 2) m.speciesEntry.hc.toDouble() else null
        BASE_FRIENDSHIP -> if (m.gen >= 2) m.speciesEntry.bh.toDouble() else null
        GROWTH -> growthExperience(m.speciesEntry.grw)?.toDouble()
        MALE_RATE -> maleRate(m.genderRate)
        AVAILABILITY -> m.availability?.let { it.phase.ordinal * 10_000.0 + (it.order ?: 9_999) }
        OBTAIN_LEVEL -> m.availability?.takeIf { it.obtainable }?.level?.toDouble()
    }

    companion object {
        /** La métrica de cada stat, en el orden de [Mon.stats]. */
        val STATS = listOf(HP, ATTACK, DEFENSE, SP_ATTACK, SP_DEFENSE, SPEED)
    }
}

/** Experiencia hasta el nivel 100 de cada ritmo de crecimiento. */
fun growthExperience(key: String): Int? = when (key) {
    "slow-then-very-fast" -> 600_000
    "fast" -> 800_000
    "medium" -> 1_000_000
    "medium-slow" -> 1_059_860
    "slow" -> 1_250_000
    "fast-then-very-slow" -> 1_640_000
    else -> null
}

/** Porcentaje de machos (null: sin sexo) a partir de los octavos de hembra. */
fun maleRate(genderRate: Int): Double? = if (genderRate < 0) null else (8 - genderRate) * 12.5

/** 87.5 → "87,5"; 50.0 → "50". */
fun percent(v: Double): String =
    if (v % 1.0 == 0.0) v.toLong().toString() else v.toString().replace('.', ',')

/** 69 → "6,9" (los pesos y alturas vienen en décimas). */
fun decimal(tenths: Int): String = "${tenths / 10},${tenths % 10}"

/** 1250000 → "1.250.000". */
fun formatInt(n: Long): String {
    val s = kotlin.math.abs(n).toString()
    val out = StringBuilder()
    for ((i, c) in s.withIndex()) {
        if (i > 0 && (s.length - i) % 3 == 0) out.append('.')
        out.append(c)
    }
    return (if (n < 0) "-" else "") + out
}
