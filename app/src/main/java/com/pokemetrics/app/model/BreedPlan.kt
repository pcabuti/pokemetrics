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
    /**
     * Los dos tuyos que tienes ahora en la guardería (sus builds; 0.21.0, suyo: "tengo dos Ferroseed... en la
     * guarde... me acaba de decir que lo tire"): el plan cría con ellos y juzga las crías contra ellos.
     */
    val daycare: List<Long> = emptyList(),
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
    /** Dar un Caramelo Raro a una cría para ver sus stats (0.21.0). */
    val candySeconds: Int = 3,
    /**
     * Mirar una cría en el Metro Batalla (0.21.4, suyo: "puedo ver los stats de un Pokémon a nivel 50 usando el metro
     * batalla de truco"): allí todos están a nivel 50; llevarla en el equipo, subir al tren, ver sus stats y reiniciar.
     */
    val subwaySeconds: Int = 120,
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
    /**
     * Sin [ivs] exactos, lo que se sabe de cada uno (0.18.2: de una cría, "vale" o "no vale" lo que pides): entre
     * qué valores está; 0..31 si no se sabe.
     */
    val ivRanges: List<IntRange>? = null,
)

/** Los objetos que cuentan para la cría (claves de objeto). */
object BreedItems {
    const val EVERSTONE = "everstone"

    /** Para el Recordador de Movimientos: un padre atrapado que ya no sabe el movimiento huevo (0.19.2). */
    const val HEART_SCALE = "heart-scale"

    /** Los objetos recios, por stat (en el orden de los stats). */
    val POWER = listOf("power-weight", "power-bracer", "power-belt", "power-lens", "power-band", "power-anklet")

    val NAMES = mapOf(
        EVERSTONE to "Piedra Eterna",
        HEART_SCALE to "Escama Corazón",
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
    /** Uno tuyo al que se le enseña algo ([moves]): "Ya lo sabe" se los apunta. */
    val buildId: Long? = null,
    val moves: List<Int> = emptyList(),
    /** Al atrapar un padre: con cuál quedarse (0.19.2). */
    val look: StepLook? = null,
    /**
     * Lo que hay que saber antes de hacer el paso, arriba y resaltado (0.19.3: "tengo un Ferroseed con Drenadoras y
     * me sigue diciendo que capture un Sunkern"): por qué uno tuyo no sirve aquí, o la pregunta que lo haría sobrar
     * ([ask], con sus respuestas en el mismo paso).
     */
    val alert: String? = null,
    val ask: PlanAsk? = null,
)

/**
 * Qué buscar al atrapar un padre (0.19.2: "como mínimo el primer Ferroseed debería tener alguno de los IV que
 * quiero... que fuera más concreto con lo que buscamos"): con cuál quedarse, cuántos lo cumplen y lo que se gana.
 * Sale de lo que tarda la cría desde cada salvaje posible: se queda con los que la acortan más de lo que cuesta
 * seguir atrapando (la regla que menos tarda en total).
 */
data class StepLook(
    /** "Quédatela si cumple una:", "Quédatela solo si:" o "Vale la primera que salga". */
    val title: String,
    /** Las condiciones ("Es Plácida", "Tiene PS 31"...); vacío si vale cualquiera. */
    val items: List<String>,
    /** Las cuentas: cuántos cumplen y cuánto se atrapa, lo que ahorra, de qué depende. */
    val notes: List<String>,
) {
    val any: Boolean get() = items.isEmpty()
}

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
    /** Los dos de la guardería, cada uno con lo que aporta (0.18.1: "las dos fichas de los dos Pokémon a criar"). */
    val parents: List<BreedParent> = emptyList(),
    /** La guardería. */
    val where: String = "",
    /** Pasos para que nazca y si es con Cuerpo Llama. */
    val hatchSteps: Int = 0,
    val flameBody: Boolean = false,
    /** Lo que nace ("Tympole"). */
    val hatches: String = "",
    /** Lo que no va en las fichas: dónde va la piedra si aún no se sabe, cómo conseguir un recio, lo que falta saber. */
    val notes: List<String> = emptyList(),
    /** Qué crías te sirven, de cada huevo (0.20.0): la buena, en lugar de quién, y las que no; cada una, cuánto sale. */
    val useful: List<UsefulChild> = emptyList(),
    /** Lo que tienen todas las crías de [useful] (el stat del recio). */
    val usefulSure: SureIv? = null,
    /** Si lo de [useful] es de media (sin saber los IV de algún padre): de quién falta saberlo. */
    val usefulNote: String? = null,
    /** Lo que se puede mirar nada más nacer: la característica y los stats a nivel 1. */
    val atBirth: List<String> = emptyList(),
    /** La receta, fase a fase (0.21.0): el camino más probable de los padres hasta la buena. */
    val recipe: List<RecipeStage> = emptyList(),
    /** Cómo se heredan los IV y por qué ese orden, para leer la receta. */
    val recipeIntro: List<String> = emptyList(),
)

/**
 * Una fase de la receta (0.21.0, suyo: "entiendo que conseguir varios IVs se trata de ir metiendo esos IVs en los 2
 * padres, y objeto recio al nuevo IV a meter, y esperar que salga uno con todos del sexo opuesto... Quiero que esté
 * todo contemplado, y sea más claro en cómo se hará"): los dos padres como están, lo que llevan, qué crías sirven
 * (con cada cuántos huevos), lo más probable que pase y cómo mirar las crías.
 */
data class RecipeStage(
    val mother: RecipeParent,
    val father: RecipeParent,
    /** "Piedra Eterna en la madre · Franja Recia en el padre". */
    val items: String?,
    /** Huevos y tiempo de esta fase, de media. */
    val eggs: Double,
    val seconds: Double,
    /** Las crías que hacen avanzar (la buena y en lugar de quién), con lo que salen. */
    val wants: List<UsefulChild>,
    /** Lo más probable: "Una hembra con PS 31 · Df 31: será la madre"; null si lo más probable es la buena. */
    val likely: String?,
    /** Cómo mirar las crías de esta fase: el juez, subirlas de nivel, lo que pasa seguro. */
    val checks: List<String>,
    /** Acaba con la buena. */
    val final: Boolean,
    /** Lo que tienen todas las crías de esta fase (el stat del recio). */
    val sure: SureIv? = null,
)

/** Un padre en una fase: su papel ("Madre"), quién es ("tu Ferroseed", "una cría") y lo que tiene en fichas. */
data class RecipeParent(val role: String, val who: String, val chips: List<String>)

/**
 * Las crías que te sirven (0.20.0, suyo: "me gustaría que al menos me diera todo lo que puede salir que nos sirva, o
 * sea cualquier cosa con lo que pueda mejorar mi estado actual"): la buena, las que mejoran a un padre y las demás;
 * cada cuántos huevos. Desde la 0.21.1 (suyo: "no me gusta esa forma de mostrar... algo más visual: se asume DfE
 * porque la madre lleva el recio; con naturaleza favorable, las combinaciones de IVs que pueden servir, y luego sin
 * naturaleza"), las que mejoran a un padre van por naturaleza ([blocks]), cada una con sus filas de lo mínimo que
 * tiene que tener, en columnas ([columns]); lo que tienen todas ([SureIv]) no sale.
 */
data class UsefulChild(
    val kind: VerdictKind,
    val title: String,
    /** "Hembra", "Macho" (en lugar de quién va, por su sexo). */
    val lead: String?,
    /** La probabilidad de cada huevo. */
    val chance: Double,
    /** La buena: lo que tiene, en fichas. */
    val chips: List<String> = emptyList(),
    /** Las que mejoran a un padre: con la naturaleza buena, con otra (o con cualquiera). */
    val blocks: List<UsefulBlock> = emptyList(),
    /** Las columnas de las filas de [blocks]: los stats que pides, sin el que tienen todas. */
    val columns: List<UsefulColumn> = emptyList(),
    /** Una nota debajo del título (las que se descartan: también las que casi no cambian nada). */
    val note: String? = null,
)

/** Una columna de "qué crías te sirven": el stat ("Vel") y lo que pides de él ("≤ 4"). */
data class UsefulColumn(
    val name: String,
    val want: String,
    /**
     * El del recio (0.21.5, suyo: "muéstrame también el IV que se saca con objeto recio, aunque esté siempre, si no
     * visualmente me lía"): lo tienen todas las crías; sale en cada fila, como seguro, y no cuenta para elegir.
     */
    val sure: Boolean = false,
)

/**
 * Las que sirven con una naturaleza: [nature] "Plácida o Grosera", "Otra naturaleza", "Cualquier naturaleza" (null si
 * la naturaleza no cuenta); cada fila, las columnas que tiene que tener como mínimo (con más, también vale; vacía:
 * con la naturaleza basta).
 */
data class UsefulBlock(
    val nature: String?,
    val natureGood: Boolean,
    val chance: Double,
    val rows: List<List<Int>>,
    /**
     * Por qué cada fila (0.21.5, suyo: "muchas veces no entiendo qué pasa"): cómo queda la pareja con ella ("Trae PS 31,
     * que no tiene ninguno · Df 31 y DfE ≥ 30, los sigue teniendo la madre · ≈ 24 min menos"); null si no hay qué decir.
     */
    val whys: List<String?> = emptyList(),
)

/**
 * Lo que tienen todas las crías sin mirarlo (0.21.1): el stat del recio, si quien lo lleva lo tiene bueno. [chip]
 * "At 31"; [text], por qué y que por eso no cuenta como mejora.
 */
data class SureIv(val chip: String, val text: String)

/** Lo que el plan saca de un stat de la cría con lo que apuntas (0.20.0). */
data class StatRead(
    /** Si vale (true), no (false) o no se sabe (null), contando lo marcado a mano. */
    val good: Boolean?,
    /** Si sale de lo que ves (no de lo marcado a mano). */
    val deduced: Boolean,
    /** Los IV que puede tener: "18-31". */
    val possible: String?,
    /** Qué mirar si aún no se sabe: "A nivel 1, Df 6 no vale". */
    val hint: String?,
    /** De cuánto a cuánto puede ser su IV con lo que ves (null: no se ha visto nada de él). */
    val min: Int? = null,
    val max: Int? = null,
)

/** Uno de los dos de la guardería, para su ficha: su papel, lo que es y lo que aporta a las crías. */
data class BreedParent(
    /** "Madre", "Padre", "Ditto" o "Pareja" (sin sexo). */
    val role: String,
    /** "Tu Palpitoad", "Un Tympole". */
    val name: String,
    val mon: Int?,
    /** Tuyo (si no, por conseguir en los pasos de antes). */
    val mine: Boolean,
    /** Su naturaleza ("Cauta", "Mansa") y si es la que quieres; null: no se sabe (o da igual). */
    val nature: String?,
    val natureGood: Boolean?,
    /** Por cada stat que pides, su IV (null: no se sabe) y si vale. */
    val ivs: List<BreedIv>,
    /** Lo que lleva ("Piedra Eterna", "Lente Recia") y para qué. */
    val item: String?,
    val itemWhy: String?,
    /** Lo demás que aporta: los movimientos huevo, ser de otro entrenador... */
    val brings: List<String>,
)

/** Un IV de lo que pides en la ficha: "31", "≥ 30", "?"; [good] null si no se sabe si vale. */
data class BreedIv(val stat: String, val text: String, val good: Boolean?)

/** Una cría recién nacida, como la apuntas (0.18.2: "Cría nueva"): por stat que pides, vale, no vale o null. */
data class NewChild(
    val gender: Char?,
    val nature: Nature?,
    val ability: Int?,
    val good: Map<Int, Boolean>,
    /** Lo que ves en su ficha (0.20.0): sus stats a un nivel, la característica y lo que dice el juez. */
    val seen: ChildSeen = ChildSeen(),
    /** Los Caramelos Raros que tienes (null: no lo has dicho): para subirla, mirar y reiniciar sin gastarlos. */
    val candies: Int? = null,
)

/** Qué hacer con una cría. */
enum class VerdictKind { FINAL, KEEP, DISCARD, DEPENDS, NEED_INFO }

/** Lo que dice el plan de una cría: qué hacer, por qué y, si se queda en lugar de uno tuyo, cuál. */
data class ChildVerdict(
    val kind: VerdictKind,
    val title: String,
    val lines: List<String> = emptyList(),
    /** Contra qué pareja se juzga ("la madre (tu Ferroseed) y el padre (tu Ferroseed)"). */
    val against: String? = null,
    /** El tuyo al que sustituye (su build), si es tuyo. */
    val replaces: Long? = null,
    val replacedName: String? = null,
    /** Por stat que pides, lo que se sabe de él (0.20.0). */
    val reads: Map<Int, StatRead> = emptyMap(),
    /** Cómo saber lo que falta: la característica, subirla de nivel, el juez. */
    val checks: List<String> = emptyList(),
    /**
     * Lo que se sabe de cada uno de sus seis IV (0.21.3, suyo: "las crías que pongo en «Cría nueva», cuando se
     * añaden a mis Pokémon, no se les pasa bien toda la info, los IV, márgenes"): lo que dicen sus stats, la
     * característica y el juez, lo marcado a mano y el stat del recio; solo los que no son 0-31. Es lo que se guarda
     * al quedársela.
     */
    val ivRanges: Map<Int, IntRange> = emptyMap(),
)

/** El juez de las crías del plan: con los padres de la cría de ahora (0.18.2). */
fun interface ChildJudge {
    fun verdict(child: NewChild): ChildVerdict
}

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

/**
 * Un dato de uno tuyo que falta y cambia el plan (0.18.1: "tiene que ser más
 * inteligente"): su sexo o su habilidad. Se contesta con un toque y el plan se
 * rehace.
 */
data class PlanAsk(
    /** El de Tus Pokémon (su build). */
    val buildId: Long,
    val mon: Int,
    val question: String,
    /** Qué cambia según la respuesta. */
    val why: String,
    val answers: List<AskAnswer>,
)

/** Una respuesta: el sexo o la habilidad que se apunta. */
data class AskAnswer(val label: String, val gender: Char? = null, val ability: Int? = null)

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
    /** Lo que falta saber de lo tuyo para contar con ello. */
    val asks: List<PlanAsk> = emptyList(),
    /** Lo tuyo que el plan no usa, y por qué. */
    val unused: List<String> = emptyList(),
    /** Para "Cría nueva": qué hacer con cada cría (si el plan es criar). */
    val judge: ChildJudge? = null,
) {
    val feasible: Boolean get() = best != null
}
