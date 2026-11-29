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

class IvSolver(val p: IvProblem, private val eggSpecies: Int) {
    companion object {
        /** Basta con una diezmilésima: son estimaciones de horas. */
        private const val TOLERANCE = 1e-5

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

    /** Una asignación de objetos: la Piedra Eterna en F (0), en M (1) o ninguna (-1); el recio (stat, padre) o ninguno. */
    data class Items(val everstone: Int, val powerStat: Int, val powerSlot: Int) {
        val power: Int get() = if (powerStat < 0) -1 else powerStat * 2 + powerSlot
    }

    inner class Layer(val f: SlotInfo, val m: SlotInfo) {
        /**
         * Lo que decide (0.21.4): cada cambio cuenta además lo mínimo que tiene que ahorrar ([pen]); así una cría solo
         * se queda si compensa contando con lo que de verdad se hará después (no con cambios de poco que no se harán).
         */
        val v = DoubleArray(size) { Double.MAX_VALUE }
        /** Lo que de verdad se tarda (segundos esperados) siguiendo esa política: sin el listón. */
        val r = DoubleArray(size) { Double.MAX_VALUE }
        /** La mejor asignación de objetos de cada estado, ya calculada (-1: aún no). */
        val items = IntArray(size) { -1 }
        val sameSpecies = f.kind != SlotKind.DITTO && m.kind != SlotKind.DITTO && f.species == m.species
        val differentOt = f.otherOt || m.otherOt
        val eggChance = p.rules.eggChance(sameSpecies, differentOt)
        val fReplaceable = f.kind == SlotKind.FEMALE || f.kind == SlotKind.DITTO || f.kind == SlotKind.GENDERLESS
        val mReplaceable = (m.kind == SlotKind.MALE || m.kind == SlotKind.DITTO) && !p.genderless

        /** Las capas a las que se pasa al cambiar F o M por una cría. */
        var afterF: Layer? = null
        var afterM: Layer? = null
    }

    private fun idx(mf: Int, mm: Int, nat: Int) = (mf * K + mm) * NN + nat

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
        evaluate(l)
        layers[f to m] = l
        return l
    }

    private fun bitsOf(mask: Int): Int = Integer.bitCount(mask)

    /** La distribución de la máscara de la cría para cada pareja de máscaras, con el recio [power] (-1: ninguno). */
    private fun dist(power: Int): DoubleArray = distCache.getOrPut(power) {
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

    // Buffers de un estado.
    private val ws = DoubleArray(K * 6)
    private val bs = DoubleArray(K * 6)
    // Lo de subir de nivel las crías (0.21.0): el peso de cada salida que se mira, y si con lo que no se ve aún
    // (lo bueno de lo que hay que subirla para ver) serviría: su mejor cambio y si sería la buena.
    private val lw = DoubleArray(K * 6)
    private val lb = DoubleArray(K * 6)
    private val lf = BooleanArray(K * 6)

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
        if (canF) b = minOf(b, replaceValue(l, g, mf, mm, nat, cm, if (p.trackNature) cn else 0, 0))
        if (canM) b = minOf(b, replaceValue(l, g, mf, mm, nat, cm, if (p.trackNature) cn else 0, 1))
        return b
    }

    /** El valor de un estado con unas asignaciones; también rellena [ws] y [bs] (devuelve cuántas salidas). */
    private fun evalState(l: Layer, mf: Int, mm: Int, nat: Int, items: Items, start: Double): Double {
        val d = dist(items.power)
        val base = (mf * K + mm) * K
        val pn = natureOk(items.everstone)
        val check = toCheck(items, mf, mm)
        val judgeC = if (check[0] != 0) p.checkSeconds else 0.0
        val nU = check[1]
        val levelC = if (nU != 0) p.levelCost(nU) else 0.0
        var n = 0
        var nl = 0
        var pCand = 0.0
        for (g in 0 until 3) {
            val pg = genders[g]
            if (pg <= 0.0) continue
            for (cn in 0..1) {
                val pnat = if (cn == 1) pn else 1 - pn
                if (pnat <= 0.0) continue
                val canF = l.afterF != null && ((g == 0 && l.f.kind != SlotKind.GENDERLESS) || (g == 2 && l.f.kind == SlotKind.GENDERLESS))
                val canM = l.afterM != null && g == 1
                val eligible = genderOk(g) && cn == 1
                val cand = canF || canM || eligible
                if (cand) pCand += pg * pnat
                for (cm in 0 until K) {
                    val pm = d[base + cm]
                    if (pm <= 0.0) continue
                    var w = pg * pnat * pm
                    if (cand && levelC > 0) {
                        // Solo se sube de nivel la que, con lo que aún no se ve bueno, serviría (lo del juez ya se sabe).
                        val opt = cm or nU
                        lw[nl] = w
                        lf[nl] = check[0] == 0 || (eligible && opt == p.full)
                        lb[nl] = if (lf[nl]) 0.0 else pen(bestReplace(l, g, mf, mm, nat, opt, cn, canF, canM))
                        nl++
                    }
                    if (eligible && cm == p.full) w *= (1 - p.abilityChance)
                    ws[n] = w
                    bs[n] = pen(bestReplace(l, g, mf, mm, nat, cm, cn, canF, canM))
                    n++
                }
            }
        }
        val c0 = p.eggSeconds(l.eggChance) + pCand * judgeC
        // Lo de subirlas de nivel depende de lo que quede por delante (v): las que servirían.
        fun cost(v: Double): Double {
            if (nl == 0) return c0
            var c = c0
            for (i in 0 until nl) if (lf[i] || lb[i] < v) c += lw[i] * levelC
            return c
        }
        // v = c + Σ w·min(v, b), con v desconocido: se itera desde arriba (desde [start] o, sin él, desde
        // el valor con todos los cambios posibles), y baja hasta el punto fijo en pocos pasos.
        var v = start
        if (v == Double.MAX_VALUE) {
            var never = 0.0
            var low = 0.0
            for (i in 0 until n) {
                if (bs[i] == Double.MAX_VALUE) never += ws[i] else low += ws[i] * bs[i]
            }
            if (never >= 1.0 - 1e-15) return Double.MAX_VALUE
            v = (cost(Double.MAX_VALUE) + low) / (1 - never)
        }
        repeat(40) {
            var low = 0.0
            var high = 0.0
            for (i in 0 until n) {
                if (bs[i] < v) low += ws[i] * bs[i] else high += ws[i]
            }
            val nv = if (high >= 1.0) Double.MAX_VALUE else (cost(v) + low) / (1 - high)
            if (nv == Double.MAX_VALUE) return nv
            if (kotlin.math.abs(nv - v) <= 1e-9 * v) return nv
            v = nv
        }
        return v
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
            val v = l.v[idx(mf, mm, n)]
            val need = check[0] == 0 || (eligible && opt == p.full) || pen(bestReplace(l, g, mf, mm, n, opt, cn, canF, canM)) < v
            if (need) c += p.levelCost(check[1])
        }
        return c
    }

    private fun solve(l: Layer) {
        // De mejor a peor: los padres con más stats que valen, primero.
        val order = (0 until size).sortedByDescending { i ->
            val nat = i % NN
            val pair = i / NN
            bitsOf(pair / K) + bitsOf(pair % K) + Integer.bitCount(nat) * 0.5
        }
        var sweeps = 0
        while (sweeps++ < 80) {
            var change = 0.0
            for (i in order) {
                val nat = i % NN
                val pair = i / NN
                val mf = pair / K
                val mm = pair % K
                var best = Double.MAX_VALUE
                for (items in itemsFor(l, mf, mm, nat)) {
                    val v = evalState(l, mf, mm, nat, items, minOf(l.v[i], best))
                    if (v < best) best = v
                }
                val old = l.v[i]
                if (old == Double.MAX_VALUE || best < old) {
                    val rel = if (old == Double.MAX_VALUE) 1.0 else (old - best) / old
                    if (rel > change) change = rel
                    l.v[i] = best
                }
            }
            if (change < TOLERANCE) break
        }
        lastSweeps = sweeps
    }

    /**
     * Lo que de verdad se tarda siguiendo la política de [solve] (0.21.4): las mismas decisiones (objetos, qué crías se
     * quedan, cuáles se suben de nivel), sin el listón. Se parte de lo que decide (que es más) y baja hasta el punto fijo.
     */
    private fun evaluate(l: Layer) {
        val order = (0 until size).sortedByDescending { i ->
            val nat = i % NN
            val pair = i / NN
            bitsOf(pair / K) + bitsOf(pair % K) + Integer.bitCount(nat) * 0.5
        }
        for (i in 0 until size) l.r[i] = l.v[i]
        var sweeps = 0
        while (sweeps++ < 80) {
            var change = 0.0
            for (i in order) {
                if (l.v[i] == Double.MAX_VALUE) continue
                val nat = i % NN
                val pair = i / NN
                val mf = pair / K
                val mm = pair % K
                val r = evalReal(l, mf, mm, nat, bestItems(l, mf, mm, nat))
                val old = l.r[i]
                if (r < old) {
                    val rel = (old - r) / old
                    if (rel > change) change = rel
                    l.r[i] = r
                }
            }
            if (change < TOLERANCE) break
        }
    }

    /** Lo de [evaluate] en un estado: v = c + Σ (cambios) w·(lo de verdad del cambio) + Σ (sin cambio) w·v. */
    private fun evalReal(l: Layer, mf: Int, mm: Int, nat: Int, items: Items): Double {
        val vPen = l.v[idx(mf, mm, nat)]
        val d = dist(items.power)
        val base = (mf * K + mm) * K
        val pn = natureOk(items.everstone)
        val check = toCheck(items, mf, mm)
        val judgeC = if (check[0] != 0) p.checkSeconds else 0.0
        val nU = check[1]
        val levelC = if (nU != 0) p.levelCost(nU) else 0.0
        var c = p.eggSeconds(l.eggChance)
        var swaps = 0.0
        var stay = 0.0
        for (g in 0 until 3) {
            val pg = genders[g]
            if (pg <= 0.0) continue
            for (cn in 0..1) {
                val pnat = if (cn == 1) pn else 1 - pn
                if (pnat <= 0.0) continue
                val canF = l.afterF != null && ((g == 0 && l.f.kind != SlotKind.GENDERLESS) || (g == 2 && l.f.kind == SlotKind.GENDERLESS))
                val canM = l.afterM != null && g == 1
                val eligible = genderOk(g) && cn == 1
                val cand = canF || canM || eligible
                if (cand) c += pg * pnat * judgeC
                val c2 = if (p.trackNature) cn else 0
                for (cm in 0 until K) {
                    val pm = d[base + cm]
                    if (pm <= 0.0) continue
                    var w = pg * pnat * pm
                    if (cand && levelC > 0) {
                        val opt = cm or nU
                        val need = check[0] == 0 || (eligible && opt == p.full) || pen(bestReplace(l, g, mf, mm, nat, opt, cn, canF, canM)) < vPen
                        if (need) c += w * levelC
                    }
                    if (eligible && cm == p.full) w *= (1 - p.abilityChance)
                    if (w <= 0.0) continue
                    val f = if (canF) replaceValue(l, g, mf, mm, nat, cm, c2, 0) else Double.MAX_VALUE
                    val m = if (canM) replaceValue(l, g, mf, mm, nat, cm, c2, 1) else Double.MAX_VALUE
                    val slot = if (f <= m) 0 else 1
                    if (pen(minOf(f, m)) < vPen) swaps += w * replaceValue(l, g, mf, mm, nat, cm, c2, slot, real = true)
                    else stay += w
                }
            }
        }
        return if (stay >= 1.0 - 1e-15) Double.MAX_VALUE else (c + swaps) / (1 - stay)
    }

    /** Las vueltas de la última capa (para las pruebas). */
    var lastSweeps = 0
        private set

    /** El valor (segundos esperados de verdad, siguiendo la política) de un estado. */
    fun value(l: Layer, mf: Int, mm: Int, nat: Int): Double = l.r[idx(mf, mm, if (p.trackNature) nat else 0)]

    /** La mejor asignación de objetos en un estado. */
    fun bestItems(l: Layer, mf: Int, mm: Int, nat: Int): Items {
        val n = if (p.trackNature) nat else 0
        val i = idx(mf, mm, n)
        val cached = l.items[i]
        if (cached >= 0) return Items(cached / 1000 - 1, (cached % 1000) / 2 - 1, (cached % 1000) % 2)
        val target = l.v[i]
        var best: Items? = null
        var bestV = Double.MAX_VALUE
        for (items in itemsFor(l, mf, mm, n)) {
            val v = evalState(l, mf, mm, n, items, target)
            if (v < bestV - 1e-9) {
                bestV = v
                best = items
            }
        }
        val out = best ?: Items(-1, -1, -1)
        l.items[i] = (out.everstone + 1) * 1000 + (out.powerStat + 1) * 2 + maxOf(out.powerSlot, 0)
        return out
    }

    /**
     * Si cambiar a un padre por una cría compensa de verdad (0.21.1, suyo: "¿no me quedo exactamente igual?"): con ella
     * se acaba al menos el 0,5 % antes de lo que queda y no menos de 1 min; menos, casi da igual (lo mismo repartido
     * de otra forma, una naturaleza que casi no cuenta) y no vale el lío del cambio. Con lo que decide ([Layer.v]):
     * [stay] y [v], de [actionValue] con real = false.
     */
    fun worth(stay: Double, v: Double): Boolean = v < Double.MAX_VALUE / 2 && pen(v) < stay

    /**
     * Qué hacer con una cría (máscara [cm], sexo [g], naturaleza buena [cn]): 0 cambiar F, 1 cambiar M, -1 nada. Con
     * [strict], solo si compensa ([worth]); sin él, el mejor cambio aunque sea de poco (el que cuenta el valor exacto).
     */
    fun decide(l: Layer, mf: Int, mm: Int, nat: Int, g: Int, cm: Int, cn: Int, strict: Boolean = true): Int {
        val n = if (p.trackNature) nat else 0
        val c = if (p.trackNature) cn else 0
        val real = !strict
        val stay = (if (real) l.r else l.v)[idx(mf, mm, n)]
        val f = replaceValue(l, g, mf, mm, n, cm, c, 0, real)
        val m = replaceValue(l, g, mf, mm, n, cm, c, 1, real)
        val b = minOf(f, m)
        if (b >= Double.MAX_VALUE / 2 || (if (strict) pen(b) >= stay else b >= stay)) return -1
        return if (f <= m) 0 else 1
    }

    /**
     * Lo que queda (segundos esperados) en un estado si los padres llevan [items] mientras estén así (0.18.2: para
     * elegir los objetos sin saberlo todo de los padres, de media sobre lo que no se sabe). La piedra, solo en quien
     * tenga la naturaleza buena en [nat].
     */
    fun valueWith(l: Layer, mf: Int, mm: Int, nat: Int, items: Items): Double {
        val n = if (p.trackNature) nat else 0
        return evalState(l, mf, mm, n, items, Double.MAX_VALUE)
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
     * verdad se tarda; sin él, lo que decide (para [worth]).
     */
    fun actionValue(l: Layer, mf: Int, mm: Int, nat: Int, g: Int, cm: Int, cn: Int, which: Int, real: Boolean = true): Double {
        val n = if (p.trackNature) nat else 0
        val c = if (p.trackNature) cn else 0
        return when (which) {
            0 -> (if (real) l.r else l.v)[idx(mf, mm, n)]
            1 -> replaceValue(l, g, mf, mm, n, cm, c, 0, real)
            else -> replaceValue(l, g, mf, mm, n, cm, c, 1, real)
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
