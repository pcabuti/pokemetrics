package com.pokemetrics.app.model

/**
 * El clima del combate (0.18.3, suyo: "en la build, para ver las coberturas,
 * debo poder settear cosas que cambien algo de los ataques que tengo, por
 * ejemplo si algún ataque es de tipo agua, el switch de lloviendo o no").
 * Desde la Gen 2; el granizo, desde la 3. Lo que hace, comprobado con el
 * código de Pokémon Showdown por generación: con lluvia, Agua ×1,5 y Fuego
 * ×0,5 (con sol, al revés); Meteorobola (Gen 3+) pasa a [ballType] con 100;
 * Rayo Solar a la mitad con lluvia (Gen 2) o con lluvia, arena o granizo
 * (Gen 3+); con arena, los de tipo Roca reciben los especiales ×⅔ (Def. Esp.
 * ×1,5, Gen 4+).
 */
enum class Weather(val key: String, val label: String, val since: Int, /** El tipo de Meteorobola. */ val ballType: String) {
    SUN("sun", "Sol", 2, "fire"),
    RAIN("rain", "Lluvia", 2, "water"),
    SAND("sand", "Arena", 2, "rock"),
    HAIL("hail", "Granizo", 3, "ice");

    /** En una frase: "con lluvia". */
    val with: String
        get() = when (this) {
            SUN -> "con sol intenso"
            RAIN -> "con lluvia"
            SAND -> "con tormenta de arena"
            HAIL -> "con granizo"
        }

    companion object {
        /** Guardado así: sin clima aunque su habilidad lo traiga. */
        const val NONE = "none"

        fun of(key: String?): Weather? = entries.firstOrNull { it.key == key }
        fun ofBall(type: String?): Weather? = entries.firstOrNull { it.ballType == type }

        /** El que trae su habilidad al entrar (Llovizna, Sequía, Chorro Arena; Nevada, desde la Gen 4). */
        fun ofAbility(key: String?, gen: Int): Weather? = when (key) {
            "drizzle" -> RAIN.takeIf { gen >= 3 }
            "drought" -> SUN.takeIf { gen >= 3 }
            "sand-stream" -> SAND.takeIf { gen >= 3 }
            "snow-warning" -> HAIL.takeIf { gen >= 4 }
            else -> null
        }

        /** Con estas habilidades (suyas), el clima no hace nada (Gen 3+). */
        val BLOCKERS = setOf("cloud-nine", "air-lock")
    }
}

/**
 * Lo demás del combate que cambia sus ataques (0.18.3, de Claude): Gravedad
 * (Gen 4+: Tierra da a los Volador; Vuelo, Bote... fallan), Profecía o Rastreo
 * (Normal y Lucha dan a los Fantasma), Gran Ojo (Gen 4+: Psíquico da a los
 * Siniestro), Carga (Gen 3+: el siguiente eléctrico ×2) y las pantallas del
 * rival (×½; ×⅔ en dobles; Demolición las rompe antes, Allanamiento las salta).
 */
enum class BattleCond(val key: String, val since: Int) {
    GRAVITY("gravity", 4),
    FORESIGHT("foresight", 2),
    MIRACLE_EYE("miracle-eye", 4),
    CHARGE("charge", 3),
    REFLECT("reflect", 1),
    LIGHT_SCREEN("light-screen", 1);

    companion object {
        fun of(key: String): BattleCond? = entries.firstOrNull { it.key == key }

        /** Los que se usan con un movimiento suyo: sin él en el build, no cuentan. */
        val NEEDS_MOVE: Map<BattleCond, Set<String>> = mapOf(
            FORESIGHT to setOf("foresight", "odor-sleuth"),
            MIRACLE_EYE to setOf("miracle-eye"),
            CHARGE to setOf("charge"),
        )

        /** Con Gravedad no se pueden usar (Showdown, la marca "gravity"; Telequinesis y Caída Libre, de la 5). */
        val GRAVITY_BANNED = setOf("fly", "bounce", "high-jump-kick", "jump-kick", "splash", "magnet-rise", "telekinesis", "sky-drop")
    }
}

/** Los cambios de stats (Bulbapedia "Stat modifier"): +1 ×1,5, +2 ×2... −1 ×⅔; en la Gen 1-2, las bajadas en %. */
object Stages {
    const val MAX = 6

    fun times(stage: Int, gen: Int): Double = when {
        stage >= 0 -> (2 + stage) / 2.0
        gen <= 2 -> listOf(66, 50, 40, 33, 28, 25)[minOf(-stage, MAX) - 1] / 100.0
        else -> 2.0 / (2 - maxOf(stage, -MAX))
    }

    fun label(stage: Int): String = if (stage > 0) "+$stage" else "$stage"
}

/** Un interruptor del combate que se enseña: qué es y qué les hace a sus ataques. */
data class CondOption(val cond: BattleCond, val label: String, val effect: String, val on: Boolean)

/**
 * Lo que se puede poner del combate en un build (0.18.3): solo lo que cambia
 * algo de sus ataques (o de su velocidad), con qué cambia.
 */
class BattleSetup(
    /** Los climas que cambian algo (y el de ahora, aunque no cambie nada), con lo que cambian. */
    val weathers: List<Pair<Weather, String>>,
    /** El de ahora (null: ninguno). */
    val weather: Weather?,
    /** Si es el de su habilidad (no elegido): su nombre. */
    val weatherFrom: String?,
    /** Su habilidad anula el clima (Aclimatación, Bucle Aire): su nombre. */
    val weatherBlocked: String?,
    val conds: List<CondOption>,
    /** Sus subidas de Ataque y de At. Esp. (null: no tiene ataques de esa categoría). */
    val atkStage: Int?,
    val spaStage: Int?,
    /** Lo que hace lo puesto, en frases cortas. */
    val active: List<String>,
) {
    val isEmpty: Boolean get() = weathers.isEmpty() && conds.isEmpty() && atkStage == null && spaStage == null && weatherBlocked == null
}
