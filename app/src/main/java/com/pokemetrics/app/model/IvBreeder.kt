package com.pokemetrics.app.model

import kotlin.random.Random

/**
 * La cría de IVs (0.17.0), resuelta del todo: el tiempo esperado hasta la
 * cría que buscas desde cada pareja posible de padres, y lo que conviene
 * hacer con cada cría (quedártela en lugar de la madre o del padre, o
 * soltarla) y dónde poner la Piedra Eterna y el objeto recio.
 *
 * Es un problema de decisión de Markov: el estado es lo que tiene cada padre
 * (qué stats valen, bits de [IvProblem.stats]; si su naturaleza vale, solo si
 * se usa la Piedra Eterna) y si cada padre es ya una cría (cambia la
 * probabilidad de huevo: misma especie). Cada huevo cuesta su tiempo y da una
 * cría al azar (IV heredados por [BreedRules.inheritance], los demás al azar;
 * sexo; naturaleza); si es la buscada (y sale con la habilidad), se acaba; si
 * no, se elige lo mejor: seguir igual o cambiar un padre (lo que deje menos
 * tiempo por delante, contando el cambio). La ecuación de cada estado,
 * v = c + Σ w·min(v, b), se resuelve exacta; los estados se recorren de mejor
 * a peor hasta que nada cambia (Gauss-Seidel). Las crías solo pueden hacer
 * "mejor" el estado (un padre que ya es cría lo sigue siendo), así que se
 * resuelve por capas: primero con los dos padres crías, luego con uno, luego
 * los de partida.
 */
class IvProblem(
    val rules: BreedRules,
    /** Los stats con condición (0..5), en orden. */
    val stats: IntArray,
    /** Por stat de [stats]: la probabilidad de que un IV al azar valga (los que pides de 32). */
    val q: DoubleArray,
    /** La probabilidad de que la cría sea hembra (0 si no tiene sexo o es solo macho). */
    val femaleChance: Double,
    val genderless: Boolean,
    /** El sexo que quieres ('M', 'F') o null. */
    val wantGender: Char?,
    /** De cada 25 naturalezas, las que valen / 25 (1: cualquiera). */
    val natureRate: Double,
    /** Si se usa la Piedra Eterna (la tienes). */
    val everstone: Boolean,
    /** Los objetos recios que tienes, por stat (0..5): solo en Blanco. */
    val powerStats: Set<Int>,
    /** La probabilidad de que salga con la habilidad que quieres. */
    val abilityChance: Double,
    /** Segundos por huevo según la probabilidad de huevo de la pareja (producir, eclosionar, recoger). */
    val eggSeconds: (Double) -> Double,
    /** Segundos para saber los IV de una cría que puede servir (con el juez, o mirándola). */
    val checkSeconds: Double,
    /** Segundos para cambiar un padre en la guardería. */
    val swapSeconds: Double,
    /**
     * Los stats (bits de [stats]) que dice el juez (los de 31, si ya está): se miran todos de una vez por
     * [checkSeconds]. Los demás hay que verlos subiendo la cría de nivel (0.21.0, suyo: "tener un IV fuera de 31
     * dificulta su detección; los de 31 te los dice el juez, pero los otros no"). Por defecto, todos al juez.
     */
    val judgeMask: Int = (1 shl stats.size) - 1,
    /** Por stat de [stats], lo que cuesta verlo subiendo la cría de nivel (si no lo dice el juez). */
    val levelSeconds: DoubleArray = DoubleArray(stats.size),
    /**
     * Lo mínimo que tiene que ahorrar una cría para quedársela (0.21.2, [IvSolver.worth]): al menos esto, y al menos
     * esta parte de lo que queda. La política se calcula ya con este listón (0.21.4).
     */
    val minGainSeconds: Double = IvSolver.MIN_GAIN_SECONDS,
    val minGainShare: Double = IvSolver.MIN_GAIN_SHARE,
) {
    val k: Int = stats.size
    val masks: Int = 1 shl k
    val full: Int = masks - 1

    /** Lo que cuesta subir una cría para ver los stats [mask] (el nivel del que más pide: se ven todos al pasar). */
    fun levelCost(mask: Int): Double {
        var c = 0.0
        for (j in 0 until k) if ((mask shr j) and 1 == 1 && levelSeconds[j] > c) c = levelSeconds[j]
        return c
    }

    /** Se sigue la naturaleza de cada padre (solo con Piedra Eterna y si la naturaleza importa). */
    val trackNature: Boolean = everstone && natureRate < 1.0
    val natStates: Int = if (trackNature) 4 else 1
}

/** Qué es cada padre: hembra, macho, Ditto o sin sexo; su especie y si es de otro entrenador. */
enum class SlotKind { FEMALE, MALE, DITTO, GENDERLESS }

data class SlotInfo(val kind: SlotKind, val species: Int, val otherOt: Boolean)

/**
 * [cancelled] (0.21.6): si lo que se calcula ya no hace falta (has vuelto a cambiar algo), se para en la siguiente
 * vuelta ([java.util.concurrent.CancellationException]) en lugar de acabar un cálculo de minutos que se tira.
 */
class IvSolver(val p: IvProblem, private val eggSpecies: Int, private val cancelled: () -> Boolean = { false }) {
    companion object {
        /** Basta con una diezmilésima: son estimaciones de horas. */
        private const val TOLERANCE = 1e-5
        /**
         * Las vueltas eligiendo qué crías se quedan; si no cuadra antes, la política se queda fija y se cuenta. Con 6
         * (0.21.6; antes 15) la mejora paso a paso de después llega a lo mismo o algo mejor, en mucho menos tiempo.
         */
        private const val GREEDY_SWEEPS = 6
        /** Una acción de [Layer.act] aún sin decidir. */
        private const val UNSET: Byte = -2
        /** Lo que tiene que ahorrar como poco cualquier cambio (segundos): uno igual al que hay no se cambia. */
        private const val SAME = 0.5

        /** Lo mínimo que tiene que ahorrar una cría para que compense cambiarla por un padre ([worth]). */
        const val MIN_GAIN_SECONDS = 60.0
        const val MIN_GAIN_SHARE = 0.005

    }

    private val k = p.k
    private val K = p.masks
    private val NN = p.natStates
    private val size = K * K * NN

    private val babyF = SlotInfo(if (p.genderless) SlotKind.GENDERLESS else SlotKind.FEMALE, eggSpecies, false)
    private val babyM = SlotInfo(SlotKind.MALE, eggSpecies, false)

    /** Las capas ya resueltas, por (padre F, padre M). */
    private val layers = HashMap<Pair<SlotInfo, SlotInfo>, Layer>()

    // Las distribuciones de la cría (máscara de stats que valen), por asignación del objeto recio.
    private val distCache = HashMap<Int, DoubleArray>()
    /** [dist] por recio (+1: -1 es ninguno), sin buscar en el mapa en cada cuenta. */
    private val distFast = arrayOfNulls<DoubleArray>(13)
    /** Lo que cuesta subir de nivel para ver cada máscara de stats ([IvProblem.levelCost]). */
    private val levelCosts = DoubleArray(K) { p.levelCost(it) }

    /** Una asignación de objetos: la Piedra Eterna en F (0), en M (1) o ninguna (-1); el recio (stat, padre) o ninguno. */
    data class Items(val everstone: Int, val powerStat: Int, val powerSlot: Int) {
        val power: Int get() = if (powerStat < 0) -1 else powerStat * 2 + powerSlot
    }

    inner class Layer(val f: SlotInfo, val m: SlotInfo) {
        /** Lo que se tarda (segundos esperados) desde cada estado, siguiendo la política. */
        val v = DoubleArray(size) { Double.MAX_VALUE }
        /** Lo mismo ([v]): lo que de verdad se tarda (desde la 0.21.5 no hay otro valor que decida). */
        val r: DoubleArray get() = v
        /**
         * La política (0.21.5): qué hacer con cada cría en cada estado, por (sexo, naturaleza buena, máscara) ([outcome]):
         * -1 dejarla, 0 en lugar de F, 1 en lugar de M ([UNSET]: aún no se sabe). Ver [greedy]. Lo que se sube de
         * nivel para mirarlo sale también de aquí: la cría que, con lo que aún no se ve bueno, se quedaría.
         */
        val act = ByteArray(size * 6 * K) { UNSET }
        /** La mejor asignación de objetos de cada estado, ya calculada (-1: aún no). */
        val items = IntArray(size) { -1 }
        val sameSpecies = f.kind != SlotKind.DITTO && m.kind != SlotKind.DITTO && f.species == m.species
        val differentOt = f.otherOt || m.otherOt
        val eggChance = p.rules.eggChance(sameSpecies, differentOt)
        /** Lo que cuesta cada huevo con esta pareja (una vez por capa, no en cada cuenta). */
        val eggCost = p.eggSeconds(eggChance)
        val fReplaceable = f.kind == SlotKind.FEMALE || f.kind == SlotKind.DITTO || f.kind == SlotKind.GENDERLESS
        val mReplaceable = (m.kind == SlotKind.MALE || m.kind == SlotKind.DITTO) && !p.genderless

        /** Las capas a las que se pasa al cambiar F o M por una cría. */
        var afterF: Layer? = null
        var afterM: Layer? = null
    }

    private fun idx(mf: Int, mm: Int, nat: Int) = (mf * K + mm) * NN + nat

    /** El sitio de una cría (sexo [g], naturaleza buena [cn], máscara [cm]) de un estado [i] en [Layer.act]. */
    private fun outcome(i: Int, g: Int, cn: Int, cm: Int) = i * 6 * K + (g * 2 + cn) * K + cm

    /** La capa (resuelta) de estos padres. */
    fun layer(f: SlotInfo, m: SlotInfo): Layer {
        layers[f to m]?.let { return it }
        val l = Layer(f, m)
        val isBabyF = f == babyF
        val isBabyM = m == babyM
        if (l.fReplaceable && !(isBabyF)) l.afterF = layer(babyF, m)
        if (l.fReplaceable && isBabyF) l.afterF = l
        if (l.mReplaceable && !isBabyM) l.afterM = layer(f, babyM)
        if (l.mReplaceable && isBabyM) l.afterM = l
        // Ditto sustituido por una hembra cría: F pasa a ser cría; si F es Ditto y M Ditto no puede ser.
        solve(l)
        layers[f to m] = l
        return l
    }

    private fun bitsOf(mask: Int): Int = Integer.bitCount(mask)

    /** La distribución de la máscara de la cría para cada pareja de máscaras, con el recio [power] (-1: ninguno). */
    private fun dist(power: Int): DoubleArray {
        if (power + 1 in distFast.indices) distFast[power + 1]?.let { return it }
        val d = distSlow(power)
        if (power + 1 in distFast.indices) distFast[power + 1] = d
        return d
    }

    private fun distSlow(power: Int): DoubleArray = distCache.getOrPut(power) {
        // En doble precisión: con probabilidades de éxito muy pequeñas, un error de redondeo pesa mucho.
        val out = DoubleArray(K * K * K)
        val powerStat = if (power < 0) -1 else power / 2
        val powerSlot = if (power < 0) -1 else power % 2
        val sets = p.rules.inheritance(powerStat.takeIf { it >= 0 })
        val probs = DoubleArray(k)
        val buf = DoubleArray(K)
        val tmp = DoubleArray(K)
        for (mf in 0 until K) for (mm in 0 until K) {
            val base = (mf * K + mm) * K
            for (set in sets) {
                for (j in 0 until k) {
                    val s = p.stats[j]
                    val bf = (mf shr j) and 1
                    val bm = (mm shr j) and 1
                    probs[j] = when {
                        s == powerStat -> (if (powerSlot == 0) bf else bm).toDouble()
                        (set.bits shr s) and 1 == 1 -> (bf + bm) / 2.0
                        else -> p.q[j]
                    }
                }
                // El producto de los bits independientes.
                buf.fill(0.0)
                buf[0] = 1.0
                var n = 1
                for (j in 0 until k) {
                    val pr = probs[j]
                    for (x in 0 until n) {
                        tmp[x] = buf[x] * (1 - pr)
                        tmp[x or (1 shl j)] = buf[x] * pr
                    }
                    n = n shl 1
                    for (x in 0 until n) buf[x] = tmp[x]
                }
                val w = set.weight
                for (x in 0 until K) out[base + x] += buf[x] * w
            }
        }
        out
    }

    /** Las asignaciones de objetos que tienen sentido en un estado. */
    fun itemsFor(l: Layer, mf: Int, mm: Int, nat: Int): List<Items> {
        val ever = ArrayList<Int>()
        ever += -1
        if (p.trackNature) {
            val nf = (nat shr 1) and 1
            val nm = nat and 1
            if (nf == 1 && everstoneOk(l.f)) ever += 0
            if (nm == 1 && everstoneOk(l.m)) ever += 1
        }
        val out = ArrayList<Items>()
        for (e in ever) {
            out += Items(e, -1, -1)
            if (!p.rules.powerItems) continue
            for (s in p.powerStats) {
                val j = p.stats.indexOf(s)
                if (j < 0) continue
                if (e != 0 && (mf shr j) and 1 == 1) out += Items(e, s, 0)
                if (e != 1 && (mm shr j) and 1 == 1) out += Items(e, s, 1)
            }
        }
        // Sin seguir la naturaleza, la piedra la lleva el que tenga la buena (se cuenta en natureOk).
        return out
    }

    private fun everstoneOk(s: SlotInfo): Boolean =
        p.rules.everstoneOnMale || s.kind == SlotKind.FEMALE || s.kind == SlotKind.DITTO

    /** La probabilidad de que la naturaleza de la cría valga, con la piedra en [everstone]. */
    fun natureOk(everstone: Int): Double =
        if (p.natureRate >= 1.0) 1.0
        else if (everstone >= 0) p.rules.everstoneChance + (1 - p.rules.everstoneChance) * p.natureRate
        else p.natureRate

    // Las salidas de un huevo: la máscara, el sexo (0 hembra / 1 macho / 2 sin sexo) y si la naturaleza vale.
    private val genders: DoubleArray = when {
        p.genderless -> doubleArrayOf(0.0, 0.0, 1.0)
        else -> doubleArrayOf(p.femaleChance, 1 - p.femaleChance, 0.0)
    }

    private fun genderOk(g: Int): Boolean = when (p.wantGender) {
        'F' -> g == 0
        'M' -> g == 1
        else -> true
    }

    /**
     * Lo que se gana al cambiar: el valor de quedarse la cría como madre (F) o padre (M); MAX si no se puede. Con
     * [real], lo que de verdad se tarda ([Layer.r]); sin él, lo que decide ([Layer.v]).
     */
    private fun replaceValue(l: Layer, g: Int, mf: Int, mm: Int, nat: Int, cm: Int, cn: Int, slot: Int, real: Boolean = false): Double {
        if (slot == 0) {
            val to = l.afterF ?: return Double.MAX_VALUE
            if (!((g == 0 && l.f.kind != SlotKind.GENDERLESS) || (g == 2 && l.f.kind == SlotKind.GENDERLESS))) return Double.MAX_VALUE
            val nm = nat and 1
            val newNat = if (p.trackNature) (cn shl 1) or nm else 0
            val v = (if (real) to.r else to.v)[idx(cm, mm, newNat)]
            return if (v == Double.MAX_VALUE) v else v + p.swapSeconds
        }
        val to = l.afterM ?: return Double.MAX_VALUE
        if (g != 1) return Double.MAX_VALUE
        val nf = (nat shr 1) and 1
        val newNat = if (p.trackNature) (nf shl 1) or cn else 0
        val v = (if (real) to.r else to.v)[idx(mf, cm, newNat)]
        return if (v == Double.MAX_VALUE) v else v + p.swapSeconds
    }

    /**
     * Un cambio que deja [b] por delante, con el listón de lo que tiene que ahorrar (0.21.4): se hace si esto queda
     * por debajo de lo que hay. Así la política no se queda esperando cambios de poco que luego no se harían: el padre
     * de otra especie (huevos al 20 %) se cambia por la primera cría que lo iguale (huevos al 50 %), que ahorra de verdad.
     */
    fun pen(b: Double): Double =
        if (b >= Double.MAX_VALUE / 2) Double.MAX_VALUE else b + maxOf(p.minGainSeconds, p.minGainShare * b)

    /**
     * Si con la cría en ese sitio la pareja no pierde nada (0.21.5): lo que tienen entre los dos (cada stat bueno y la
     * naturaleza buena) y lo que tienen los dos, igual o más, y los huevos igual o más a menudo. Así no le hace falta el
     * listón: es mejor en todo (un Ferroseed en lugar del Sunkern, un padre igual pero Grosero). Lo demás es un
     * cambio de unas cosas por otras (lo que tiene la madre por lo que no tiene, un IV que trae por dos que pierde) y
     * tiene que ahorrar el listón para quedarse ([pen]).
     */
    private fun dominates(l: Layer, mf: Int, mm: Int, nat: Int, cm: Int, cn: Int, slot: Int): Boolean {
        val to = (if (slot == 0) l.afterF else l.afterM) ?: return false
        if (to.eggChance < l.eggChance - 1e-12) return false
        val nb = 1 shl 30
        val nf = if (p.trackNature && (nat shr 1) and 1 == 1) nb else 0
        val nm = if (p.trackNature && nat and 1 == 1) nb else 0
        val nc = if (p.trackNature && cn == 1) nb else 0
        val f0 = mf or nf
        val m0 = mm or nm
        val f1 = if (slot == 0) cm or nc else f0
        val m1 = if (slot == 1) cm or nc else m0
        val u0 = f0 or m0
        val i0 = f0 and m0
        val u1 = f1 or m1
        val i1 = f1 and m1
        if (u1 and u0 != u0 || i1 and i0 != i0) return false
        // Mejor en algo de verdad (0.21.7): una igual en todo no es "mejor en todo" (salía "Hembra, en lugar de la
        // madre: nada más... ≈ 1 s menos", lo que se queda por redondeo).
        return u1 != u0 || i1 != i0 || to.eggChance > l.eggChance + 1e-12
    }

    /** Lo que decide quedarse la cría en ese sitio: lo que queda con ella y, si no es mejor en todo, el listón. */
    private fun decisionValue(l: Layer, g: Int, mf: Int, mm: Int, nat: Int, cm: Int, cn: Int, slot: Int): Double {
        val b = replaceValue(l, g, mf, mm, nat, cm, cn, slot)
        return if (b >= Double.MAX_VALUE / 2 || dominates(l, mf, mm, nat, cm, cn, slot)) b else pen(b)
    }

    // Buffers de un estado.
    private val bs = DoubleArray(K * 6)
    private val br = DoubleArray(K * 6)
    private val keys = LongArray(K * 6)
    /** Los stats (bits) que la cría tiene seguro, sin mirarlos: el del recio, si quien lo lleva lo tiene bueno. */
    fun certainMask(items: Items, mf: Int, mm: Int): Int {
        if (items.powerStat < 0) return 0
        val j = p.stats.indexOf(items.powerStat)
        if (j < 0) return 0
        val holder = if (items.powerSlot == 0) mf else mm
        return if ((holder shr j) and 1 == 1) 1 shl j else 0
    }

    /** Lo que hay que mirar de cada cría: [0] los stats que dice el juez, [1] los que hay que subirla para ver. */
    fun toCheck(items: Items, mf: Int, mm: Int): IntArray {
        val unc = p.full and certainMask(items, mf, mm).inv()
        return intArrayOf(unc and p.judgeMask, unc and p.judgeMask.inv())
    }

    /** La mejor salida de quedarse una cría [cm] en un estado (MAX si no puede ocupar ningún sitio). */
    private fun bestReplace(l: Layer, g: Int, mf: Int, mm: Int, nat: Int, cm: Int, cn: Int, canF: Boolean, canM: Boolean): Double {
        var b = Double.MAX_VALUE
        var real = Double.MAX_VALUE
        val c = if (p.trackNature) cn else 0
        var slot = -1
        if (canF) {
            val d = decisionValue(l, g, mf, mm, nat, cm, c, 0)
            if (d < b) {
                b = d
                real = replaceValue(l, g, mf, mm, nat, cm, c, 0)
                slot = 0
            }
        }
        if (canM) {
            val d = decisionValue(l, g, mf, mm, nat, cm, c, 1)
            if (d < b) {
                b = d
                real = replaceValue(l, g, mf, mm, nat, cm, c, 1)
                slot = 1
            }
        }
        lastReal = real
        lastSlot = slot
        return b
    }

    /** Lo de verdad y el sitio del último [bestReplace] (sin el listón). */
    private var lastReal = Double.MAX_VALUE
    private var lastSlot = -1

    // Lo que decide [greedy] en el estado que mira (una por cría) y lo del mejor reparto de objetos.
    private val tmpAct = ByteArray(6 * K)
    private val bestAct = ByteArray(6 * K)
    private val slots = ByteArray(K * 6)
    private val outs = IntArray(K * 6)
    /** El peso de cada cría (por su sitio en [Layer.act] dentro del estado) con los objetos que se miran. */
    private val wOut = DoubleArray(K * 6)
    /** Cuántas crías ha dejado [prepare] en [bs]/[br]/[slots]/[outs]/[keys] (ya ordenadas). */
    private var prepN = 0
    /** Con la política fija, lo que se tarda tras quedarse cada cría del estado ([prepareFixed]). */
    private val fixB = DoubleArray(K * 6)

    /** Lo de [prepare], con la política fija: lo que se tarda tras cada cría que se queda, para todos los objetos. */
    private fun prepareFixed(l: Layer, i: Int, mf: Int, mm: Int, nat: Int) {
        for (g in 0 until 3) for (cn in 0..1) for (cm in 0 until K) {
            val a = l.act[outcome(i, g, cn, cm)].toInt()
            fixB[(g * 2 + cn) * K + cm] = if (a < 0 || genders[g] <= 0.0) Double.MAX_VALUE
            else replaceValue(l, g, mf, mm, nat, cm, if (p.trackNature) cn else 0, a)
        }
    }

    /**
     * Lo de cada cría que no depende de los objetos (0.21.6): dónde iría y lo que se tarda desde allí, y en qué orden
     * se miran. Se hace una vez por estado y vuelta, y sirve para todos los repartos de objetos (antes se repetía con
     * cada uno: el cálculo de su plan de Ferroseed tardaba 10 min en el móvil).
     */
    private fun prepare(l: Layer, mf: Int, mm: Int, nat: Int) {
        var n = 0
        for (g in 0 until 3) {
            if (genders[g] <= 0.0) continue
            val canF = l.afterF != null && ((g == 0 && l.f.kind != SlotKind.GENDERLESS) || (g == 2 && l.f.kind == SlotKind.GENDERLESS))
            val canM = l.afterM != null && g == 1
            for (cn in 0..1) {
                for (cm in 0 until K) {
                    val bd = bestReplace(l, g, mf, mm, nat, cm, cn, canF, canM)
                    if (bd >= Double.MAX_VALUE / 2) continue
                    bs[n] = bd
                    br[n] = lastReal
                    slots[n] = lastSlot.toByte()
                    outs[n] = (g * 2 + cn) * K + cm
                    // Para ordenarlas por lo que decide sin crear listas: sus bits (positivos, en orden) y el índice.
                    keys[n] = (java.lang.Double.doubleToRawLongBits(bd) and 0x3FFL.inv()) or n.toLong()
                    n++
                }
            }
        }
        java.util.Arrays.sort(keys, 0, n)
        prepN = n
    }

    /**
     * Lo que se tarda desde un estado [i] con unos objetos (0.21.5). Con [greedy], eligiendo qué crías se quedan
     * (y lo deja en [tmpAct]); sin él, con lo que ya dice [Layer.act].
     *
     * Las crías que mejoran en todo se quedan si acaban antes; las que cambian unas cosas por otras, solo si ahorran
     * además el listón ([pen]). Se eligen de la mejor a la peor, cada una comparada con lo que se tarda sin ella y sin
     * las peores (lo de verdad, sin listón: [lastReal]), y una elegida no se quita: así una clase de crías que salen a
     * menudo (cualquier macho Ferroseed en lugar del Sunkern) cuenta por lo que ahorra entera, no por lo poco que
     * ahorra cada una frente a esperar a la siguiente; y un cambio de unas cosas por otras que casi no ahorra, no.
     * Antes (0.21.4) el listón se sumaba también a lo que queda, y un camino con menos cambios por delante parecía
     * más corto sin serlo (una hembra que ahorraba 8 min de verdad salía como mejora).
     *
     * Lo de subir de nivel una cría: si con lo que aún no se ve bueno se quedaría según [Layer.act] (sin saberlo aún, sí).
     */
    private fun evalState(l: Layer, i: Int, mf: Int, mm: Int, nat: Int, items: Items, greedy: Boolean, prepped: Boolean = false): Double {
        val d = dist(items.power)
        val base = (mf * K + mm) * K
        val pn = natureOk(items.everstone)
        val unc = p.full and certainMask(items, mf, mm).inv()
        val judgeU = unc and p.judgeMask
        val judgeC = if (judgeU != 0) p.checkSeconds else 0.0
        val nU = unc and p.judgeMask.inv()
        val levelC = if (nU != 0) levelCosts[nU] else 0.0
        val act = l.act
        var pCand = 0.0
        var c = l.eggCost
        var weight = 0.0
        var low = 0.0
        var incl = 0.0
        if (greedy) tmpAct.fill(-1)
        for (g in 0 until 3) {
            val pg = genders[g]
            if (pg <= 0.0) continue
            for (cn in 0..1) {
                val pnat = maxOf(0.0, if (cn == 1) pn else 1 - pn)
                val canF = l.afterF != null && ((g == 0 && l.f.kind != SlotKind.GENDERLESS) || (g == 2 && l.f.kind == SlotKind.GENDERLESS))
                val canM = l.afterM != null && g == 1
                val eligible = genderOk(g) && cn == 1
                val cand = canF || canM || eligible
                if (cand) pCand += pg * pnat
                for (cm in 0 until K) {
                    // También las que aquí no pueden salir (peso 0): la política dice qué hacer con todas, por si salen
                    // con otros objetos o de padres que no se conocen del todo (el juez de las crías la consulta).
                    var w = pg * pnat * d[base + cm]
                    if (w <= 0.0 && !greedy) continue
                    if (w > 0.0 && cand && levelC > 0) {
                        // Solo se sube de nivel la que, con lo que aún no se ve bueno, serviría (lo del juez ya se sabe).
                        val opt = cm or nU
                        val need = judgeU == 0 || (eligible && opt == p.full) || act[outcome(i, g, cn, opt)] != (-1).toByte()
                        if (need) c += w * levelC
                    }
                    if (eligible && cm == p.full) w *= (1 - p.abilityChance)
                    weight += w
                    if (greedy) {
                        wOut[(g * 2 + cn) * K + cm] = w
                    } else {
                        if (w <= 0.0) continue
                        val a = act[outcome(i, g, cn, cm)].toInt()
                        if (a < 0) continue
                        val b = if (prepped) fixB[(g * 2 + cn) * K + cm] else replaceValue(l, g, mf, mm, nat, cm, if (p.trackNature) cn else 0, a)
                        if (b >= Double.MAX_VALUE / 2) continue
                        low += w * b
                        incl += w
                    }
                }
            }
        }
        c += pCand * judgeC
        if (!greedy) return if (weight - incl >= 1.0 - 1e-12) Double.MAX_VALUE else (c + low) / (1 - (weight - incl))
        // Lo de cada cría ya está en [prepare] (ordenado); aquí solo su peso con estos objetos.
        // r = c + Σ (las que se quedan) w·b + Σ (las demás y las que no sirven) w·r.
        var r = if (weight >= 1.0 - 1e-12) Double.MAX_VALUE else c / (1 - weight)
        for (t in 0 until prepN) {
            val j = (keys[t] and 0x3FFL).toInt()
            if (bs[j] >= r - SAME) break
            val w = wOut[outs[j]]
            low += w * br[j]
            incl += w
            // Sin nada que acabe (una que no cambia nada, de peso 0, con todo lo demás que se queda igual), no se acaba.
            r = if (weight - incl >= 1.0 - 1e-12) Double.MAX_VALUE else (c + low) / (1 - (weight - incl))
            tmpAct[outs[j]] = slots[j]
        }
        return r
    }

    /**
     * Lo que cuesta mirar una cría en un estado (la que puede servir): el juez si hay stats suyos que no se saben,
     * y subirla de nivel si con lo que aún no se ve podría servir.
     */
    fun checkCost(l: Layer, mf: Int, mm: Int, nat: Int, items: Items, g: Int, cm: Int, cn: Int): Double {
        val n = if (p.trackNature) nat else 0
        val canF = l.afterF != null && ((g == 0 && l.f.kind != SlotKind.GENDERLESS) || (g == 2 && l.f.kind == SlotKind.GENDERLESS))
        val canM = l.afterM != null && g == 1
        val eligible = genderOk(g) && cn == 1
        if (!(canF || canM || eligible)) return 0.0
        val check = toCheck(items, mf, mm)
        var c = if (check[0] != 0) p.checkSeconds else 0.0
        if (check[1] != 0) {
            val opt = cm or check[1]
            val need = check[0] == 0 || (eligible && opt == p.full) || l.act[outcome(idx(mf, mm, n), g, cn, opt)] != (-1).toByte()
            if (need) c += p.levelCost(check[1])
        }
        return c
    }

    /**
     * Resuelve una capa (0.21.5). Primero se eligen a la vez qué crías se quedan y los objetos ([evalState] con
     * greedy), vuelta tras vuelta, hasta que cuadra o hasta [GREEDY_SWEEPS] (con el listón, quedarse o no una cría no
     * es continuo, y a veces dos estados se van turnando). Luego, con esa política fija, se cuenta lo que se tarda de
     * verdad, y se quita todo cambio que con eso ya no acabe antes (y se vuelve a contar): así lo que dice cada cifra y
     * lo que se hace cuadran siempre, también con la simulación.
     */
    /** Los repartos de objetos de cada estado de la capa que se resuelve (se hacen una vez; [solve] los suelta). */
    private var options: Array<List<Items>?> = emptyArray()

    private fun optionsOf(l: Layer, i: Int, mf: Int, mm: Int, nat: Int): List<Items> =
        options[i] ?: itemsFor(l, mf, mm, nat).also { options[i] = it }

    private fun checkCancel() {
        if (cancelled()) throw java.util.concurrent.CancellationException("El plan ya no hace falta")
    }

    private fun solve(l: Layer) {
        options = arrayOfNulls(size)
        try {
            solveLayer(l)
        } finally {
            options = emptyArray()
        }
    }

    private fun solveLayer(l: Layer) {
        // De mejor a peor: los padres con más stats que valen, primero.
        val order = (0 until size).sortedByDescending { i ->
            val nat = i % NN
            val pair = i / NN
            bitsOf(pair / K) + bitsOf(pair % K) + Integer.bitCount(nat) * 0.5
        }
        val block = 6 * K
        var sweeps = 0
        var settled = false
        while (sweeps++ < GREEDY_SWEEPS) {
            checkCancel()
            var change = 0.0
            var policy = false
            for (i in order) {
                val nat = i % NN
                val pair = i / NN
                val mf = pair / K
                val mm = pair % K
                var best = Double.MAX_VALUE
                var bestItems: Items? = null
                prepare(l, mf, mm, nat)
                for (items in optionsOf(l, i, mf, mm, nat)) {
                    val v = evalState(l, i, mf, mm, nat, items, true)
                    if (v < best - 1e-9) {
                        best = v
                        bestItems = items
                        System.arraycopy(tmpAct, 0, bestAct, 0, block)
                    }
                }
                val old = l.v[i]
                if (best != old) {
                    val rel = if (old == Double.MAX_VALUE || best == Double.MAX_VALUE) 1.0 else kotlin.math.abs(old - best) / best
                    if (rel > change) change = rel
                }
                l.v[i] = best
                if (bestItems != null) {
                    l.items[i] = encodeItems(bestItems)
                    val o = i * block
                    for (t in 0 until block) if (l.act[o + t] != bestAct[t]) {
                        l.act[o + t] = bestAct[t]
                        policy = true
                    }
                } else java.util.Arrays.fill(l.act, i * block, (i + 1) * block, (-1).toByte())
            }
            if (change < TOLERANCE && !policy) {
                settled = true
                break
            }
        }
        // Con la política fija: lo que se tarda; y luego mejorarla paso a paso (los objetos de cada estado, los
        // cambios que ahorran, fuera los que ya no), contando otra vez cada vez, hasta que no cambie nada.
        var rounds = 0
        while (true) {
            // Entre vuelta y vuelta basta con menos precisión; la última cuenta se hace precisa (abajo).
            if (rounds > 0 || !settled) evaluate(l, order, TOLERANCE)
            if (rounds++ >= 8 || !improve(l)) break
        }
        // Lo último: que todo cambio que queda ahorre de verdad con lo que se tarda al final.
        var clean = 0
        evaluate(l, order)
        while (clean++ < 4 && dropHarmful(l)) evaluate(l, order)
        lastSweeps = sweeps
    }

    /**
     * Un paso de mejora de la política, con lo que se tarda ahora: en cada estado, el reparto de objetos que menos
     * tarda; luego cada cría, que se quede si ahorra (si cambia unas cosas por otras, además el listón) y que no se
     * quede si ya no ahorra. Devuelve si ha cambiado algo.
     */
    private fun improve(l: Layer): Boolean {
        checkCancel()
        val block = 6 * K
        var changed = false
        for (i in 0 until size) {
            if (l.v[i] >= Double.MAX_VALUE / 2) continue
            val nat = i % NN
            val pair = i / NN
            val mf = pair / K
            val mm = pair % K
            var cur = decodeItems(l.items[i])
            prepareFixed(l, i, mf, mm, nat)
            var r = evalState(l, i, mf, mm, nat, cur, false, true)
            for (items in optionsOf(l, i, mf, mm, nat)) {
                val v = evalState(l, i, mf, mm, nat, items, false, true)
                if (v < r - SAME) {
                    r = v
                    cur = items
                    l.items[i] = encodeItems(items)
                    changed = true
                }
            }
            val o = i * block
            for (t in 0 until block) {
                val cm = t % K
                val g = (t / K) / 2
                val cn = (t / K) % 2
                if (genders[g] <= 0.0) continue
                val canF = l.afterF != null && ((g == 0 && l.f.kind != SlotKind.GENDERLESS) || (g == 2 && l.f.kind == SlotKind.GENDERLESS))
                val canM = l.afterM != null && g == 1
                if (!canF && !canM) continue
                val a = l.act[o + t].toInt()
                val c = if (p.trackNature) cn else 0
                if (a >= 0) {
                    // Fuera si ya no acaba antes (con el listón, si cambia unas cosas por otras: 0.21.7; si no, una que
                    // entró cuando lo de ahora aún era más alto se quedaba aunque ya no compensara); para entrar tiene
                    // que ahorrar al menos [SAME]: así las que están en el límite no entran y salen en cada vuelta.
                    if (decisionValue(l, g, mf, mm, nat, cm, c, a) >= r) {
                        l.act[o + t] = -1
                        changed = true
                    }
                } else {
                    val bd = bestReplace(l, g, mf, mm, nat, cm, cn, canF, canM)
                    if (bd < r - SAME) {
                        l.act[o + t] = lastSlot.toByte()
                        changed = true
                    }
                }
            }
        }
        return changed
    }

    /** Fuera los cambios que, con lo que se tarda ahora, ya no acaban antes. Devuelve si ha quitado alguno. */
    private fun dropHarmful(l: Layer): Boolean {
        val block = 6 * K
        var dropped = false
        for (i in 0 until size) {
            val v = l.v[i]
            if (v >= Double.MAX_VALUE / 2) continue
            val nat = i % NN
            val pair = i / NN
            val mf = pair / K
            val mm = pair % K
            val o = i * block
            for (t in 0 until block) {
                val a = l.act[o + t].toInt()
                if (a < 0) continue
                val cm = t % K
                val g = (t / K) / 2
                val cn = (t / K) % 2
                val b = replaceValue(l, g, mf, mm, nat, cm, if (p.trackNature) cn else 0, a)
                if (b >= v) {
                    l.act[o + t] = -1
                    dropped = true
                }
            }
        }
        return dropped
    }

    /** Lo que se tarda en cada estado siguiendo [Layer.act] y [Layer.items] (fijos). */
    private fun evaluate(l: Layer, order: List<Int>, tolerance: Double = TOLERANCE * 0.1) {
        var sweeps = 0
        while (sweeps++ < 2000) {
            if (sweeps % 8 == 1) checkCancel()
            var change = 0.0
            for (i in order) {
                val nat = i % NN
                val pair = i / NN
                val mf = pair / K
                val mm = pair % K
                val code = l.items[i]
                if (code < 0) continue
                val v = evalState(l, i, mf, mm, nat, decodeItems(code), false)
                val old = l.v[i]
                if (v != old) {
                    val rel = if (old >= Double.MAX_VALUE / 2 || v >= Double.MAX_VALUE / 2) 1.0 else kotlin.math.abs(old - v) / v
                    if (rel > change) change = rel
                }
                l.v[i] = v
            }
            if (change < tolerance) break
        }
    }

    /** Los objetos de un estado en un número (para [Layer.items]; lo lee [bestItems]). */
    private fun encodeItems(it: Items): Int =
        (it.everstone + 1) * 1000 + (it.powerStat + 1) * 2 + (if (it.powerStat < 0) 0 else it.powerSlot)

    /** Las vueltas de la última capa (para las pruebas). */
    var lastSweeps = 0
        private set

    /** El valor (segundos esperados de verdad, siguiendo la política) de un estado. */
    fun value(l: Layer, mf: Int, mm: Int, nat: Int): Double = l.r[idx(mf, mm, if (p.trackNature) nat else 0)]

    /** La mejor asignación de objetos en un estado. */
    fun bestItems(l: Layer, mf: Int, mm: Int, nat: Int): Items {
        val n = if (p.trackNature) nat else 0
        val cached = l.items[idx(mf, mm, n)]
        return if (cached >= 0) decodeItems(cached) else Items(-1, -1, -1)
    }

    private fun decodeItems(code: Int): Items {
        val stat = (code % 1000) / 2 - 1
        return Items(code / 1000 - 1, stat, if (stat < 0) -1 else (code % 1000) % 2)
    }

    /**
     * Si cambiar a un padre por una cría compensa (0.21.1): lo que decide de ella ([decisionValue]: con el listón si
     * cambia unas cosas por otras) no pasa de [stay].
     */
    fun worth(stay: Double, v: Double): Boolean = v < Double.MAX_VALUE / 2 && v <= stay

    /**
     * Qué hacer con una cría (máscara [cm], sexo [g], naturaleza buena [cn]): 0 cambiar F, 1 cambiar M, -1 nada. Con
     * [strict], solo si compensa ([worth]); sin él, el mejor cambio aunque sea de poco (el que cuenta el valor exacto).
     */
    fun decide(l: Layer, mf: Int, mm: Int, nat: Int, g: Int, cm: Int, cn: Int, strict: Boolean = true): Int {
        val n = if (p.trackNature) nat else 0
        val c = if (p.trackNature) cn else 0
        // Con [strict], la política ([Layer.act]); sin él, el mejor cambio que acabe antes, aunque sea de poco.
        if (strict) {
            val a = l.act[outcome(idx(mf, mm, n), g, cn, cm)].toInt()
            return if (a < 0) -1 else a
        }
        val stay = l.v[idx(mf, mm, n)]
        val f = replaceValue(l, g, mf, mm, n, cm, c, 0, true)
        val m = replaceValue(l, g, mf, mm, n, cm, c, 1, true)
        val b = minOf(f, m)
        if (b >= Double.MAX_VALUE / 2 || b >= stay) return -1
        return if (f <= m) 0 else 1
    }

    /**
     * Lo que queda (segundos esperados) en un estado si los padres llevan [items] mientras estén así (0.18.2: para
     * elegir los objetos sin saberlo todo de los padres, de media sobre lo que no se sabe). La piedra, solo en quien
     * tenga la naturaleza buena en [nat].
     */
    fun valueWith(l: Layer, mf: Int, mm: Int, nat: Int, items: Items): Double {
        val n = if (p.trackNature) nat else 0
        prepare(l, mf, mm, n)
        return evalState(l, idx(mf, mm, n), mf, mm, n, items, true)
    }

    /**
     * Lo que queda (segundos esperados) según qué se haga con una cría: [0] quedarse como está, [1] ponerla en
     * lugar de F, [2] en lugar de M (MAX si no se puede). Para juzgar una cría de verdad (0.18.2).
     */
    fun actionValues(l: Layer, mf: Int, mm: Int, nat: Int, g: Int, cm: Int, cn: Int): DoubleArray =
        DoubleArray(3) { actionValue(l, mf, mm, nat, g, cm, cn, it) }

    /**
     * La probabilidad de que la cría salga con la máscara [cm] de padres con [mf] y [mm], con el recio [power]
     * ([Items.power]; -1 ninguno). Para decir cada cuántos huevos sale cada cría que sirve (0.20.0).
     */
    fun maskChance(power: Int, mf: Int, mm: Int, cm: Int): Double = dist(power)[(mf * K + mm) * K + cm]

    /** La probabilidad de cada sexo de la cría: 0 hembra, 1 macho, 2 sin sexo. */
    fun genderChance(g: Int): Double = genders[g]

    /**
     * Lo de [actionValues] sin crear listas: [which] 0 quedarse, 1 en lugar de F, 2 en lugar de M. Con [real], lo que de
     * verdad se tarda; sin él, lo que decide (con el listón si cambia unas cosas por otras).
     */
    fun actionValue(l: Layer, mf: Int, mm: Int, nat: Int, g: Int, cm: Int, cn: Int, which: Int, real: Boolean = true): Double {
        val n = if (p.trackNature) nat else 0
        val c = if (p.trackNature) cn else 0
        return when (which) {
            0 -> (if (real) l.r else l.v)[idx(mf, mm, n)]
            1 -> if (real) replaceValue(l, g, mf, mm, n, cm, c, 0, true) else decisionValue(l, g, mf, mm, n, cm, c, 0)
            else -> if (real) replaceValue(l, g, mf, mm, n, cm, c, 1, true) else decisionValue(l, g, mf, mm, n, cm, c, 1)
        }
    }

    /** El número de huevos esperado desde un estado (siguiendo la mejor política), por simulación. */
    fun simulate(
        f: SlotInfo,
        m: SlotInfo,
        start: () -> Triple<Int, Int, Int>,
        runs: Int,
        rnd: Random,
        cap: Int = 200_000,
    ): Sim {
        val eggs = IntArray(runs)
        val secs = DoubleArray(runs)
        for (r in 0 until runs) {
            var l = layer(f, m)
            var (mf, mm, nat) = start()
            if (!p.trackNature) nat = 0
            var count = 0
            var t = 0.0
            while (count < cap) {
                count++
                val items = bestItems(l, mf, mm, nat)
                t += p.eggSeconds(l.eggChance)
                val power = items.power
                val powerStat = if (power < 0) -1 else power / 2
                val powerSlot = if (power < 0) -1 else power % 2
                // La cría.
                val sets = p.rules.inheritance(powerStat.takeIf { it >= 0 })
                var x = rnd.nextDouble()
                var set = sets.last()
                for (s in sets) {
                    x -= s.weight
                    if (x <= 0) {
                        set = s
                        break
                    }
                }
                var cm = 0
                for (j in 0 until k) {
                    val s = p.stats[j]
                    val bf = (mf shr j) and 1
                    val bm = (mm shr j) and 1
                    val bit = when {
                        s == powerStat -> if (powerSlot == 0) bf else bm
                        (set.bits shr s) and 1 == 1 -> if (rnd.nextBoolean()) bf else bm
                        else -> if (rnd.nextDouble() < p.q[j]) 1 else 0
                    }
                    cm = cm or (bit shl j)
                }
                val g = when {
                    p.genderless -> 2
                    rnd.nextDouble() < p.femaleChance -> 0
                    else -> 1
                }
                val cn = if (rnd.nextDouble() < natureOk(items.everstone)) 1 else 0
                t += checkCost(l, mf, mm, nat, items, g, cm, cn)
                if (cm == p.full && cn == 1 && genderOk(g) && rnd.nextDouble() < p.abilityChance) break
                // La política (con el listón de lo que tiene que ahorrar): la que se sigue de verdad.
                when (decide(l, mf, mm, nat, g, cm, cn)) {
                    0 -> {
                        mf = cm
                        if (p.trackNature) nat = (cn shl 1) or (nat and 1)
                        l = l.afterF!!
                        t += p.swapSeconds
                    }
                    1 -> {
                        mm = cm
                        if (p.trackNature) nat = (nat and 2) or cn
                        l = l.afterM!!
                        t += p.swapSeconds
                    }
                }
            }
            eggs[r] = count
            secs[r] = t
        }
        return Sim(eggs, secs)
    }

    class Sim(val eggs: IntArray, val seconds: DoubleArray) {
        private val sortedSecs = seconds.sortedArray()
        private val sortedEggs = eggs.sortedArray()
        fun secondsAt(q: Double): Double = sortedSecs[((sortedSecs.size - 1) * q).toInt()]
        fun eggsAt(q: Double): Int = sortedEggs[((sortedEggs.size - 1) * q).toInt()]
        val meanEggs: Double get() = eggs.average()
        val meanSeconds: Double get() = seconds.average()
    }
}
