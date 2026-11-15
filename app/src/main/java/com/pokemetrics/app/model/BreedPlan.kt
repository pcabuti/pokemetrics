package com.pokemetrics.app.model

/**
 * El ayudante de cría (suyo, 0.17.0: "Yo le paso exactamente el Pokémon que
 * quiero, sus IV, si me conformo con algún valor o no... habilidades,
 * naturalezas y movimientos. Y el juego tiene que ser capaz de calcular la
 * vía más rápida posible para conseguirlo, teniendo en cuenta TODOS los
 * factores... debo poder decirle mis avances"): lo que quieres
 * ([BreedTarget]), lo que tienes (tus Pokémon, [OwnedMon], y tus objetos),
 * cuánto tardas en cada cosa ([BreedTimes]) y el plan que sale
 * ([BreedPlan], de [BreedPlanner]).
 */

/** Los IV que valen en un stat (de [min] a [max], 0-31). */
data class IvRange(val min: Int = 0, val max: Int = 31) {
    val any: Boolean get() = min <= 0 && max >= 31
    val count: Int get() = (minOf(max, 31) - maxOf(min, 0) + 1).coerceAtLeast(0)

    /** La probabilidad de que un IV al azar valga. */
    val chance: Double get() = count / 32.0

    fun accepts(iv: Int): Boolean = iv in min..max

    /** En corto: "31", "≥ 25", "≤ 1", "10-20" o "da igual". */
    val label: String
        get() = when {
            any -> "da igual"
            min == max -> "$min"
            max >= 31 -> "≥ $min"
            min <= 0 -> "≤ $max"
            else -> "$min-$max"
        }

    companion object {
        val ANY = IvRange()
        val PERFECT = IvRange(31, 31)
        val ZERO = IvRange(0, 0)
    }
}

/** Lo que quieres: el Pokémon exacto. */
data class BreedTarget(
    /** El Pokémon (su id). */
    val mon: Int,
    /** 'M', 'F' o null (da igual). */
    val gender: Char? = null,
    /** Las naturalezas que te valen (vacío: cualquiera). */
    val natures: Set<Nature> = emptySet(),
    /** La habilidad que quieres (su id) o null. */
    val ability: Int? = null,
    /** Lo que vale en cada stat, en el orden de los stats. */
    val ivs: List<IvRange> = List(6) { IvRange.ANY },
    /** Los movimientos que tiene que saber (hasta cuatro). */
    val moves: List<Int> = emptyList(),
)

/** Un plan guardado. */
data class BreedPlanSpec(val id: Long, val target: BreedTarget)

/**
 * Lo que tardas en cada cosa (suposiciones: se cambian). Por defecto, lo de
 * un jugador normal: bici a unos 8 pasos por segundo contando giros y paradas
 * (medido por jugadores: de 8 a 16-18 en línea recta).
 */
data class BreedTimes(
    val bikeStepsPerSecond: Double = 8.0,
    /** Buscar un salvaje y huir. */
    val encounterSeconds: Int = 15,
    /** Dejarlo listo para capturarlo (a 1 PS), sin contar las bolas. */
    val catchSeconds: Int = 30,
    /** Cada bola lanzada. */
    val ballSeconds: Int = 10,
    /** Cada huevo: recogerlo, verlo nacer y soltar la cría que no sirve. */
    val eggSeconds: Int = 20,
    /** Saber los IV de una cría o de un salvaje que puede servir. */
    val checkSeconds: Int = 45,
    /** Cambiar un padre en la guardería. */
    val swapSeconds: Int = 40,
    /** Subir un nivel a un padre que tiene que aprender un movimiento. */
    val levelSeconds: Int = 60,
) {
    companion object {
        val DEFAULT = BreedTimes()
    }
}

/** Uno de tus Pokémon, para el plan (sale de "Tus Pokémon"). */
data class OwnedMon(
    val buildId: Long,
    val mon: Mon,
    /** Su mote o su nombre. */
    val label: String,
    /** 'M', 'F', 'N' (sin sexo) o null (no lo sabemos). */
    val gender: Char?,
    val nature: Nature?,
    val ability: Int?,
    /** Sus IV, si los sabes. */
    val ivs: List<Int>?,
    val moves: Set<Int>,
    /** De otro entrenador (otro ID: de un intercambio o traído de otro juego). */
    val otherOt: Boolean,
)

/** Los objetos que cuentan para la cría (claves de objeto). */
object BreedItems {
    const val EVERSTONE = "everstone"

    /** Los objetos recios, por stat (en el orden de los stats). */
    val POWER = listOf("power-weight", "power-bracer", "power-belt", "power-lens", "power-band", "power-anklet")

    val NAMES = mapOf(
        EVERSTONE to "Piedra Eterna",
        "power-weight" to "Pesa Recia",
        "power-bracer" to "Brazal Recio",
        "power-belt" to "Cinto Recio",
        "power-lens" to "Lente Recia",
        "power-band" to "Banda Recia",
        "power-anklet" to "Franja Recia",
    )

    fun name(key: String): String = NAMES[key] ?: key

    /** El stat de un objeto recio (o null). */
    fun powerStat(key: String): Int? = POWER.indexOf(key).takeIf { it >= 0 }
}

/** Qué es cada paso del plan. */
enum class StepKind { HAVE, CATCH, ITEM, FATHER, CHECK, BREED, EVOLVE, TEACH, WAIT }

/** Un paso del plan, con su tiempo esperado. */
data class PlanStep(
    val kind: StepKind,
    val title: String,
    val lines: List<String> = emptyList(),
    val seconds: Double = 0.0,
    /** El Pokémon del paso (para su icono). */
    val mon: Int? = null,
    /** La zona donde se hace (su posición en las zonas del juego), para abrirla. */
    val zone: Int? = null,
    /** "Con 3 medallas", "Tras la historia": cuándo se puede. */
    val access: String? = null,
    /** La habilidad que tiene que tener lo que se consigue (Cuerpo Llama...), para apuntarlo con ella. */
    val ability: Int? = null,
)

/** Lo de la cría de IVs: cuántos huevos, cuánto tarda y qué crías quedarse. */
data class BreedDetail(
    val eggs: Double,
    val p50Seconds: Double?,
    val p90Seconds: Double?,
    val perEggSeconds: Double,
    val eggChance: Double,
    /** Dónde van la Piedra Eterna y el objeto recio. */
    val items: String?,
    /** Qué crías quedarse (si se saben los IV de los padres). */
    val rules: List<String>,
)

/** Una forma de conseguirlo, con sus pasos y su tiempo esperado. */
data class PlanOption(
    val label: String,
    val steps: List<PlanStep>,
    val seconds: Double,
    /** Se puede ya (con tus medallas). */
    val now: Boolean,
    /** Si no se puede ya, desde cuándo. */
    val access: String?,
    val breed: BreedDetail?,
)

/** Lo que cuesta una condición: el tiempo si la quitaras. */
data class CostLine(val label: String, val without: Double)

/** El plan. */
data class BreedPlan(
    val target: BreedTarget,
    val best: PlanOption?,
    val others: List<PlanOption>,
    val costs: List<CostLine>,
    val later: List<PlanStep>,
    val problems: List<String>,
    val notes: List<String>,
    /** Los movimientos que vienen en el huevo (los sabe el padre). */
    val eggMoves: List<Int> = emptyList(),
) {
    val feasible: Boolean get() = best != null
}
