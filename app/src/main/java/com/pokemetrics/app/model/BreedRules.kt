package com.pokemetrics.app.model

import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Las reglas de la cría y de la captura de cada juego (0.17.0, para el
 * ayudante de cría: [BreedPlanner]). Blanco es la Gen 5 y Perla la Gen 4.
 * Contrastado:
 *
 * - IV heredados: el código de PokéFinder (Admiral-Fish/PokeFinder, que
 *   reproduce el generador de números del juego), EggGenerator5 y
 *   EggGenerator4. En Blanco se heredan TRES stats distintos, cada uno de un
 *   padre al azar (si sale uno ya heredado, se vuelve a tirar); con un objeto
 *   recio, ese stat viene del que lo lleva y luego dos más (si lo llevan los
 *   dos, uno de ellos al azar). En Diamante/Perla/Platino hay un fallo: el
 *   primero, entre los seis; el segundo, entre todos menos los PS; el
 *   tercero, entre todos menos PS y Defensa; se pueden repetir (el último
 *   manda), así que se heredan menos (Smogon, "Breeding Guide"). Perla no
 *   tiene objetos recios en la cría (desde HeartGold/SoulSilver: Bulbapedia,
 *   "Power Anklet"; Serebii).
 * - Piedra Eterna (Bulbapedia, "Everstone"): 50 %. En Perla solo si la lleva
 *   la hembra o Ditto; en Blanco, cualquiera de los dos.
 * - Habilidad: en las dos, la del PID (mitad y mitad entre las dos normales);
 *   en Blanco, una hembra con la oculta la pasa el 60 % (sin Ditto).
 * - Huevos: cada 256 pasos, 70 % (misma especie y distinto entrenador), 50 %
 *   (misma especie o distinto entrenador) o 20 % (Serebii, Bulbapedia).
 * - Eclosión (Bulbapedia, "Egg cycle"): ciclos de 255 pasos (Gen 4) o 257
 *   (Gen 5); en la Gen 4 se anda un ciclo de más; con Cuerpo Llama o Escudo
 *   Magma en el equipo, cada ciclo cuenta doble.
 * - Sexo: el byte bajo del PID frente al umbral de la especie (31, 63, 127,
 *   191 o 225 de 256).
 * - Captura (The Cave of Dragonflies, "Gen III/IV" y "Gen V Capture
 *   Mechanics"): Gen 4, cuatro sacudidas de (Y/65536) con
 *   Y = 1048560/√√(16711680/X); Gen 5, tres con Y = 65536/√√(255/X) (sin
 *   contar las capturas críticas, que solo la hacen más fácil).
 */
class BreedRules private constructor(val gen: Int) {

    /** Pasos de cada ciclo de huevo. */
    val stepsPerCycle: Int get() = if (gen >= 5) 257 else 255

    /** Cada cuántos pasos mira la guardería si hay huevo. */
    val stepsPerEggCheck: Int get() = 256

    /** Los pasos para que nazca un huevo de [cycles] ciclos. */
    fun hatchSteps(cycles: Int, flameBody: Boolean): Int {
        val c = if (flameBody) (cycles + 1) / 2 else cycles
        return (if (gen >= 5) c else c + 1) * stepsPerCycle
    }

    /** La probabilidad de que haya huevo en cada comprobación (cada 256 pasos). */
    fun eggChance(sameSpecies: Boolean, differentOt: Boolean): Double = when {
        sameSpecies && differentOt -> 0.70
        sameSpecies || differentOt -> 0.50
        else -> 0.20
    }

    /** La Piedra Eterna pasa la naturaleza la mitad de las veces. */
    val everstoneChance: Double get() = 0.5

    /** Si la Piedra Eterna vale en el padre (el macho). En Perla, solo la hembra o Ditto. */
    val everstoneOnMale: Boolean get() = gen >= 5

    /** Si los objetos recios pasan su IV. */
    val powerItems: Boolean get() = gen >= 5

    /** La probabilidad de que la cría sea hembra (por el ratio de la especie: [Mon.genderRate]). */
    fun femaleChance(genderRate: Int): Double = when (genderRate) {
        -1, 0 -> 0.0
        8 -> 1.0
        1 -> 31 / 256.0
        2 -> 63 / 256.0
        4 -> 127 / 256.0
        6 -> 191 / 256.0
        7 -> 225 / 256.0
        else -> genderRate / 8.0
    }

    /**
     * Cómo se heredan los IV: una mezcla de "estos stats (bits, en el orden de
     * los stats) vienen de un padre al azar", cada caso con su peso (suman 1).
     * [power]: el stat del objeto recio (ese viene del que lo lleva y no está
     * en los conjuntos).
     */
    fun inheritance(power: Int? = null): List<Inherit> = if (gen >= 5) {
        if (power == null) combos(6, 3, emptySet()) else combos(6, 2, setOf(power))
    } else {
        DPPT
    }

    /**
     * La probabilidad de capturarlo con una bola de [ball] (Ultra Ball: 2) a 1
     * PS y sin estado, con su ratio de captura [rate] (de 3 a 255).
     */
    fun catchChance(rate: Int, ball: Double = 2.0, status: Double = 1.0, maxHp: Int = 100): Double {
        val h = 1
        if (gen >= 5) {
            val x = (3.0 * maxHp - 2.0 * h) * rate * ball / (3.0 * maxHp) * status
            if (x >= 255) return 1.0
            val y = floor(65536 / sqrt(sqrt(255 / x)))
            return (y / 65536).pow(3)
        }
        var x = floor((3.0 * maxHp - 2.0 * h) * floor(rate * ball) / (3.0 * maxHp))
        x = floor(x * status).coerceAtLeast(1.0)
        if (x >= 255) return 1.0
        val y = floor(1048560 / sqrt(sqrt(16711680 / x)))
        return (y / 65536).pow(4)
    }

    companion object {
        fun of(gen: Int): BreedRules = if (gen >= 5) GEN5 else GEN4

        private val GEN5 = BreedRules(5)
        private val GEN4 = BreedRules(4)

        /** Los conjuntos de [size] stats distintos de [n] (sin los de [exclude]), todos igual de probables. */
        private fun combos(n: Int, size: Int, exclude: Set<Int>): List<Inherit> {
            val pool = (0 until n).filter { it !in exclude }
            val out = ArrayList<Int>()
            fun rec(start: Int, left: Int, bits: Int) {
                if (left == 0) {
                    out += bits
                    return
                }
                for (i in start until pool.size) rec(i + 1, left - 1, bits or (1 shl pool[i]))
            }
            rec(0, size, 0)
            return out.map { Inherit(it, 1.0 / out.size) }
        }

        /**
         * Diamante/Perla/Platino: tres tiradas, la primera entre los seis, la
         * segunda sin los PS y la tercera sin PS ni Defensa (las repetidas
         * cuentan una vez: el último padre manda, y es igual de al azar).
         */
        private val DPPT: List<Inherit> = run {
            val hp = 0
            val def = 2
            val all = (0 until 6).toList()
            val second = all - hp
            val third = all - hp - def
            val counts = HashMap<Int, Int>()
            for (a in all) for (b in second) for (c in third) {
                val bits = (1 shl a) or (1 shl b) or (1 shl c)
                counts[bits] = (counts[bits] ?: 0) + 1
            }
            val total = all.size * second.size * third.size
            counts.map { (bits, n) -> Inherit(bits, n.toDouble() / total) }
        }
    }
}

/** Unos stats (bits en el orden de los stats) que la cría hereda de un padre al azar, con su peso. */
data class Inherit(val bits: Int, val weight: Double)

/**
 * Lo que sabe un Pokémon salvaje (Gen 3-5): los cuatro últimos movimientos que habría aprendido subiendo de nivel
 * hasta el suyo (Bulbapedia, "Wild Pokémon"; si ya lo sabía, no se repite). 0.19.2: si un padre atrapado ya sabe el
 * movimiento huevo, no hace falta el Recordador de Movimientos.
 */
object WildMoves {
    /** Lo que sabe a [level], de [levelUp] (en el orden del juego). */
    fun at(levelUp: List<com.pokemetrics.app.data.LevelMove>, level: Int): List<Int> {
        val known = ArrayList<Int>()
        for (lm in levelUp) {
            if (lm.level > level || lm.move in known) continue
            if (known.size == 4) known.removeAt(0)
            known += lm.move
        }
        return known
    }

    /** El nivel más alto entre [from] y [to] al que aún sabe [move] (null si a [from] ya no lo sabe). */
    fun knowsUntil(levelUp: List<com.pokemetrics.app.data.LevelMove>, move: Int, from: Int, to: Int): Int? {
        if (move !in at(levelUp, from)) return null
        var lv = from
        while (lv < to && move in at(levelUp, lv + 1)) lv++
        return lv
    }
}
