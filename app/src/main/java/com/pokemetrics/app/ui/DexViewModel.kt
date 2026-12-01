package com.pokemetrics.app.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.ImageLoader
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.pokemetrics.app.data.AbilityJson
import com.pokemetrics.app.data.Learnsets
import com.pokemetrics.app.model.AbilityIndex
import com.pokemetrics.app.model.AbilityInfo
import com.pokemetrics.app.model.AbilityQuery
import com.pokemetrics.app.model.Build
import com.pokemetrics.app.model.BreedPlan
import com.pokemetrics.app.model.BreedPlanSpec
import com.pokemetrics.app.model.BreedPlanner
import com.pokemetrics.app.model.BreedTarget
import com.pokemetrics.app.model.BreedTimes
import com.pokemetrics.app.model.IvRange
import com.pokemetrics.app.model.Nature
import com.pokemetrics.app.model.OwnedMon
import com.pokemetrics.app.model.PlanInput
import com.pokemetrics.app.model.EvTraining
import com.pokemetrics.app.model.ZoneRef
import com.pokemetrics.app.model.ZoneState
import com.pokemetrics.app.model.Zones
import com.pokemetrics.app.model.ZoneQuery
import com.pokemetrics.app.ui.game.GameTab
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.GameContext
import com.pokemetrics.app.model.CoverageScope
import com.pokemetrics.app.model.BuildScope
import com.pokemetrics.app.model.GameMoves
import com.pokemetrics.app.model.Learning
import com.pokemetrics.app.model.Move
import com.pokemetrics.app.model.MoveIndex
import com.pokemetrics.app.model.LearnWay
import com.pokemetrics.app.model.MoveAccess
import com.pokemetrics.app.model.MoveAccessCalc
import com.pokemetrics.app.model.MoveEnv
import com.pokemetrics.app.model.MonAttacks
import com.pokemetrics.app.model.MonLearn
import com.pokemetrics.app.model.MonLearnWay
import com.pokemetrics.app.model.MonRoute
import com.pokemetrics.app.model.MoveQuery
import com.pokemetrics.app.model.way
import com.pokemetrics.app.model.MoveSort
import com.pokemetrics.app.model.TextSearch
import com.pokemetrics.app.model.ListLayout
import com.pokemetrics.app.model.Metric
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.Query
import com.pokemetrics.app.model.Resolver
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.StateCodec
import com.pokemetrics.app.model.FormulaBook
import com.pokemetrics.app.model.SortKey
import com.pokemetrics.app.model.StatFormula
import com.pokemetrics.app.model.TypedAttack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

/** Lo que se puede dejar bajado para ver las imágenes sin conexión. */
enum class ImagePack(val label: String, val detail: String) {
    SMALL("Iconos y sprites", "Los de la lista y la ficha, y los iconos de los tipos. Menos de 2 MB."),
    BIG("Animados y arte oficial", "Para verlos en grande. Unos 130 MB: mejor con wifi."),
}

data class DownloadState(val pack: ImagePack, val done: Int, val total: Int, val running: Boolean)

/**
 * El estado de toda la app: los datos (se leen una vez), el contexto (juego o
 * generación) y la consulta de la lista (búsqueda, orden y filtros). El
 * contexto y la consulta se guardan al momento: al volver, todo sigue igual.
 */
class DexViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("pokemetrics", Context.MODE_PRIVATE)

    private val _dex = MutableStateFlow<Dex?>(null)
    val dex: StateFlow<Dex?> = _dex.asStateFlow()

    private val _context = MutableStateFlow(StateCodec.decodeContext(prefs.getString(KEY_CONTEXT, null)))
    val context: StateFlow<GameContext> = _context.asStateFlow()

    // La búsqueda no se guarda: al abrir la app, la lista empieza sin texto.
    private val _query = MutableStateFlow(StateCodec.decodeQuery(prefs.getString(KEY_QUERY, null)))
    val query: StateFlow<Query> = _query.asStateFlow()

    /** Qué columnas tiene la lista, en qué orden, y si los stats llevan barrita. */
    private val _layout = MutableStateFlow(StateCodec.decodeLayout(prefs.getString(KEY_LAYOUT, null)))
    val layout: StateFlow<ListLayout> = _layout.asStateFlow()

    /** Los Pokémon tal como son en el contexto elegido. */
    val mons: StateFlow<List<Mon>> = combine(_dex.filterNotNull(), _context) { d, c -> Resolver.resolve(d, c) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Tus fórmulas (0.19.0): para ordenar, filtrar y como columnas. */
    private val _formulas = MutableStateFlow(StateCodec.decodeFormulas(prefs.getString(KEY_FORMULAS, null)))
    val formulas: StateFlow<List<StatFormula>> = _formulas.asStateFlow()

    /** Tus fórmulas, leídas y medidas con los Pokémon del contexto (de cuánto a cuánto dan...). */
    val formulaBook: StateFlow<FormulaBook> = combine(_formulas, mons) { f, m -> FormulaBook.of(f, m) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, FormulaBook.EMPTY)

    /**
     * Guarda una fórmula (nueva si [id] es null; sin nombre, el de la fórmula)
     * y devuelve su número. Los números no se repiten nunca, ni de las borradas.
     */
    fun saveFormula(id: Int?, name: String, text: String): Int {
        val list = _formulas.value
        val newId = id ?: (maxOf(list.maxOfOrNull { it.id } ?: 0, prefs.getInt(KEY_FORMULA_LAST, 0)) + 1)
        val f = StatFormula(newId, name.trim().ifEmpty { StatFormula.defaultName(text) }, text.trim())
        val next = if (list.any { it.id == newId }) list.map { if (it.id == newId) f else it } else list + f
        _formulas.value = next
        prefs.edit()
            .putString(KEY_FORMULAS, StateCodec.encodeFormulas(next))
            .putInt(KEY_FORMULA_LAST, maxOf(newId, prefs.getInt(KEY_FORMULA_LAST, 0)))
            .apply()
        return newId
    }

    /** Borra una fórmula y lo que la usaba: su columna, su rango y ordenar por ella. */
    fun deleteFormula(id: Int) {
        val next = _formulas.value.filter { it.id != id }
        _formulas.value = next
        prefs.edit().putString(KEY_FORMULAS, StateCodec.encodeFormulas(next)).apply()
        updateQuery { it.withoutFormula(id) }
        updateLayout { it.withoutFormula(id) }
    }

    /**
     * Lo que aprende cada Pokémon en cada juego: es grande, se lee aparte y
     * después de los datos (la app no lo espera para arrancar).
     */
    private val _learnsets = MutableStateFlow<Learnsets?>(null)
    val learnsets: StateFlow<Learnsets?> = _learnsets.asStateFlow()

    /** Lo que puede aprender cada uno en el contexto (para el filtro "Aprende"). */
    private val learnIndex: StateFlow<MoveIndex?> =
        combine(_dex.filterNotNull(), _context, _learnsets, mons) { d, c, ls, ms ->
            if (ls == null || ms.isEmpty()) null else Learning.index(ls, listVersions(d, c), ms)
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)


    init {
        viewModelScope.launch(Dispatchers.IO) {
            val assets = getApplication<Application>().assets
            val text = assets.open("pokedex.json").bufferedReader().use { it.readText() }
            _dex.value = Dex.parse(text)
            val learn = assets.open("learnsets.txt").bufferedReader().use { it.readText() }
            _learnsets.value = Learnsets.parse(learn)
        }
    }

    // ---- Juego de referencia (lo que se aprende y las MT)

    /** El juego elegido en cada generación (sin juego en el contexto), si no es el de siempre. */
    private val _versions = MutableStateFlow(StateCodec.decodeVersions(prefs.getString(KEY_VERSIONS, null)))

    /**
     * El juego en que se miran lo que se aprende y las MT: con juego, el suyo;
     * sin juego, el elegido para esa generación (o el último de ella).
     */
    val version: StateFlow<Int?> = combine(_dex.filterNotNull(), _context, _versions) { d, c, chosen ->
        val choices = d.versionChoices(c).map { it.id }
        chosen[c.effectiveGen(d)]?.takeIf { c.game == null && it in choices } ?: d.defaultVersion(c)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setVersion(gen: Int, version: Int) {
        val v = _versions.value + (gen to version)
        _versions.value = v
        prefs.edit().putString(KEY_VERSIONS, StateCodec.encodeVersions(v)).apply()
    }

    /** Los juegos que cuentan para el filtro "Aprende": con juego, el suyo; sin juego, todos los de la generación. */
    private fun listVersions(d: Dex, c: GameContext): List<Int> {
        val own = c.game?.let { d.games[it]?.vg }?.takeIf { it > 0 }
        return if (own != null) listOf(own) else d.versionsIn(c.effectiveGen(d)).map { it.id }
    }

    // ---- Movimientos

    private val _moveQuery = MutableStateFlow(StateCodec.decodeMoveQuery(prefs.getString(KEY_MOVE_QUERY, null)))
    val moveQuery: StateFlow<MoveQuery> = _moveQuery.asStateFlow()

    /** Los movimientos que existen en el contexto, tal como son en él. */
    val moves: StateFlow<List<Move>> = combine(_dex.filterNotNull(), _context) { d, c -> d.movesIn(c.effectiveGen(d)) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Cómo se aprende cada movimiento en el juego de referencia (para el filtro "Cómo se aprende"). */
    private val moveWays: StateFlow<Map<Int, Set<LearnWay>>?> = combine(_learnsets, version) { ls, v ->
        if (ls == null || v == null) null
        else ls.methodsByMove(v).mapValues { (_, methods) -> methods.map { it.way }.toSet() }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Con juego (Pokémon Blanco): cuándo se puede tener cada movimiento y cómo
     * (con quién, la MT, el tutor o la cría). Sin juego, null.
     */
    val gameMoves: StateFlow<GameMoves?> = combine(_dex.filterNotNull(), _context, mons, _learnsets) { d, c, ms, ls ->
        val game = c.game?.let { d.games[it] }
        if (game == null || ls == null || ms.isEmpty()) null else MoveAccessCalc.computeAll(ls, game, ms)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val moveAccess: StateFlow<Map<Int, MoveAccess>?> = gameMoves.map { it?.access }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Cómo tiene cada movimiento un Pokémon (por su id), en el juego de
     * referencia: para el filtro "Lo aprende", la columna "Cómo" y las fichas.
     * Con juego, también cuándo y con quién (en cuanto está calculado; antes, sin ello).
     */
    val learnerRoutes: StateFlow<((Int) -> Map<Int, List<MonRoute>>?)?> =
        combine(_dex.filterNotNull(), _learnsets, version, mons, gameMoves) { d, ls, v, ms, g ->
            if (ls == null || v == null || ms.isEmpty()) {
                null
            } else {
                val byId = ms.associateBy { it.id }
                val species = ms.filter { !it.isForm }.associateBy { it.number }
                val cache = HashMap<Int, Map<Int, List<MonRoute>>>()
                val index: (Int) -> Map<Int, List<MonRoute>>? = { id ->
                    byId[id]?.let { mon -> synchronized(cache) { cache.getOrPut(id) { MonLearn.routesOf(mon, species, ls, v, d, g) } } }
                }
                index
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Con juego, lo que puede tener cada uno con lo que hay en el juego, sin
     * intercambios (para "Aprende… sin intercambios" de la lista).
     */
    private val learnInGame: StateFlow<MoveIndex?> = combine(learnerRoutes, gameMoves) { routes, g ->
        if (routes == null || g == null) {
            null
        } else {
            val cache = HashMap<Int, Set<Int>>()
            MoveIndex { m ->
                synchronized(cache) { cache[m.id] } ?: routes(m.id).orEmpty()
                    .filterValues { l -> l.any { it.inGame } }.keys
                    .also { k -> synchronized(cache) { cache[m.id] = k } }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** La lista: filtrada, buscada y ordenada. */
    val results: StateFlow<List<Mon>> = combine(mons, _query, learnIndex, learnInGame, formulaBook) { m, q, li, ig, book ->
        q.apply(m, li, ig, book)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Para el filtro "Lo aprende": las formas en que tiene cada movimiento un Pokémon (por su id). */
    private val learnerWays: StateFlow<((Int) -> Map<Int, Set<MonLearnWay>>?)?> = learnerRoutes.map { routes ->
        routes?.let { r ->
            val cache = HashMap<Int, Map<Int, Set<MonLearnWay>>>()
            val index: (Int) -> Map<Int, Set<MonLearnWay>>? = { id ->
                synchronized(cache) { cache[id] } ?: r(id)?.let(MonLearn::waysOf)?.also { w -> synchronized(cache) { cache[id] = w } }
            }
            index
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Todo lo que hace falta para filtrar y ordenar los movimientos. */
    val moveEnv: StateFlow<MoveEnv?> = combine(
        _dex.filterNotNull(), version, moveWays, moveAccess, combine(learnerWays, learnerRoutes) { w, r -> w to r },
    ) { d, v, w, a, (lw, lr) ->
        MoveEnv(d, v, w, a, lw, lr)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val moveResults: StateFlow<List<Move>> = combine(moves, _moveQuery, moveEnv) { ms, q, env ->
        if (env == null) emptyList() else q.apply(ms, env)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun updateMoveQuery(change: (MoveQuery) -> MoveQuery) {
        val q = change(_moveQuery.value)
        _moveQuery.value = q
        prefs.edit().putString(KEY_MOVE_QUERY, StateCodec.encode(q)).apply()
    }

    /** Como [sortBy], en la tabla de movimientos. */
    fun sortMovesBy(sort: MoveSort) {
        updateMoveQuery {
            if (it.sort == sort) it.copy(descending = !it.descending)
            else it.copy(sort = sort, descending = MoveQuery.startsDescending(sort))
        }
    }

    private val _lastMove = MutableStateFlow<Int?>(null)
    val lastMove: StateFlow<Int?> = _lastMove.asStateFlow()
    fun openedMove(id: Int) {
        _lastMove.value = id
    }
    fun clearLastMove() {
        _lastMove.value = null
    }

    // ---- Habilidades

    private val _abilitySearch = MutableStateFlow("")
    val abilitySearch: StateFlow<String> = _abilitySearch.asStateFlow()
    fun setAbilitySearch(s: String) {
        _abilitySearch.value = s
    }

    private val _abilityQuery = MutableStateFlow(StateCodec.decodeAbilityQuery(prefs.getString(KEY_ABILITY_QUERY, null)))
    val abilityQuery: StateFlow<AbilityQuery> = _abilityQuery.asStateFlow()

    fun updateAbilityQuery(change: (AbilityQuery) -> AbilityQuery) {
        val q = change(_abilityQuery.value)
        _abilityQuery.value = q
        prefs.edit().putString(KEY_ABILITY_QUERY, StateCodec.encode(q)).apply()
    }

    /** Cada habilidad del contexto: quién la tiene, qué hace y, con juego, cuándo se consigue. */
    val abilityIndex: StateFlow<Map<Int, AbilityInfo>> = combine(_dex.filterNotNull(), _context, mons) { d, c, ms ->
        if (ms.isEmpty()) emptyMap() else AbilityIndex.build(d, c.effectiveGen(d), ms, c.game != null)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Las habilidades del contexto (ninguna antes de la Gen 3), por nombre, buscadas y filtradas. */
    val abilityResults: StateFlow<List<AbilityJson>> =
        combine(_dex.filterNotNull(), _context, _abilitySearch, _abilityQuery, abilityIndex) { d, c, s, q, index ->
            val needle = TextSearch.normalize(s)
            val found = d.abilitiesIn(c.effectiveGen(d)).filter { a ->
                needle.isEmpty() || needle.split(' ').all { it in TextSearch.normalize(a.n) }
            }
            if (index.isEmpty()) found else q.apply(found, index)
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _lastAbility = MutableStateFlow<Int?>(null)
    val lastAbility: StateFlow<Int?> = _lastAbility.asStateFlow()
    fun openedAbility(id: Int) {
        _lastAbility.value = id
    }
    fun clearLastAbility() {
        _lastAbility.value = null
    }

    fun setContext(c: GameContext) {
        _context.value = c
        prefs.edit().putString(KEY_CONTEXT, StateCodec.encode(c)).apply()
        // Si el orden elegido no existe en el nuevo contexto (p. ej. la Pokédex
        // regional sin juego), se vuelve al número nacional.
        val d = _dex.value ?: return
        val q = _query.value
        if (!q.sort.availableIn(c.effectiveGen(d), c.game != null)) {
            updateQuery { it.copy(sort = Metric.NATIONAL, descending = false) }
        }
    }

    fun updateQuery(change: (Query) -> Query) {
        val q = change(_query.value)
        _query.value = q
        prefs.edit().putString(KEY_QUERY, StateCodec.encode(q)).apply()
    }

    /** Los tipos de ataque marcados en la calculadora de cobertura (se guardan). */
    private val _coverage = MutableStateFlow(
        prefs.getString(KEY_COVERAGE, null).orEmpty().split(',').filter { it.isNotBlank() }.toSet(),
    )
    val coverage: StateFlow<Set<String>> = _coverage.asStateFlow()

    fun setCoverage(types: Set<String>) {
        _coverage.value = types
        prefs.edit().putString(KEY_COVERAGE, types.joinToString(",")).apply()
    }

    /** Los tipos que no quiere que se le recomienden (tachados en la rejilla; se guardan). */
    private val _coverageOut = MutableStateFlow(
        prefs.getString(KEY_COVERAGE_OUT, null).orEmpty().split(',').filter { it.isNotBlank() }.toSet(),
    )
    val coverageOut: StateFlow<Set<String>> = _coverageOut.asStateFlow()

    private fun setCoverageOut(types: Set<String>) {
        _coverageOut.value = types
        prefs.edit().putString(KEY_COVERAGE_OUT, types.joinToString(",")).apply()
    }

    /** Un toque lo marca (lo tienes), otro lo tacha (que no te lo recomiende), otro lo quita. */
    fun cycleCoverage(key: String) {
        val on = _coverage.value
        val out = _coverageOut.value
        when (key) {
            in on -> {
                setCoverage(on - key)
                setCoverageOut(out + key)
            }
            in out -> setCoverageOut(out - key)
            else -> setCoverage(on + key)
        }
    }

    fun clearCoverage() {
        setCoverage(emptySet())
        setCoverageOut(emptySet())
    }

    /**
     * El Pokémon de la cobertura (suyo, 0.11.0: "permíteme poner un filtro de
     * Pokémon, y que solo se me habiliten los tipos en los que el Pokémon tiene
     * un ataque que haga daño"), y cómo se cuentan sus ataques.
     */
    private val _coverageMon = MutableStateFlow(prefs.getInt(KEY_COVERAGE_MON, -1).takeIf { it >= 0 })
    val coverageMon: StateFlow<Int?> = _coverageMon.asStateFlow()
    private val _coverageInGame = MutableStateFlow(prefs.getBoolean(KEY_COVERAGE_IN_GAME, false))
    val coverageInGame: StateFlow<Boolean> = _coverageInGame.asStateFlow()
    private val _coverageHiddenPower = MutableStateFlow(prefs.getBoolean(KEY_COVERAGE_HP, false))
    val coverageHiddenPower: StateFlow<Boolean> = _coverageHiddenPower.asStateFlow()

    /** Por tipo, los ataques de daño del Pokémon de la cobertura (null: sin Pokémon o aún sin saber). */
    val coverageAttacks: StateFlow<Map<String, List<TypedAttack>>?> = combine(
        combine(_coverageMon, _coverageInGame, _coverageHiddenPower) { m, ig, hp -> Triple(m, ig, hp) },
        learnerRoutes,
        _dex,
        _context,
    ) { (mon, inGame, hp), routes, d, c ->
        if (mon == null || routes == null || d == null) {
            null
        } else {
            routes(mon)?.let { r -> MonAttacks.of(r, d, c.effectiveGen(d), inGameOnly = inGame && c.game != null, hiddenPower = hp) }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Contra qué se mide la cobertura (suyo, 0.12.0: "contemplando dobles
     * tipos"): tipos solos o combinaciones; y, con combinaciones, si solo las
     * que tienen los Pokémon del contexto o todas las posibles.
     */
    private val _coverageScope = MutableStateFlow(
        CoverageScope.entries.firstOrNull { it.name == prefs.getString(KEY_COVERAGE_SCOPE, null) } ?: CoverageScope.COMBOS,
    )
    val coverageScope: StateFlow<CoverageScope> = _coverageScope.asStateFlow()
    private val _coverageAllCombos = MutableStateFlow(prefs.getBoolean(KEY_COVERAGE_ALL_COMBOS, false))
    val coverageAllCombos: StateFlow<Boolean> = _coverageAllCombos.asStateFlow()

    fun setCoverageScope(scope: CoverageScope) {
        _coverageScope.value = scope
        prefs.edit().putString(KEY_COVERAGE_SCOPE, scope.name).apply()
    }

    fun setCoverageAllCombos(on: Boolean) {
        _coverageAllCombos.value = on
        prefs.edit().putBoolean(KEY_COVERAGE_ALL_COMBOS, on).apply()
    }

    /** Elegir el Pokémon de la cobertura: lo marcado que él no puede usar se quita. */
    fun setCoverageMon(id: Int?) {
        _coverageMon.value = id
        prefs.edit().putInt(KEY_COVERAGE_MON, id ?: -1).apply()
        pruneCoverage()
    }

    fun setCoverageInGame(on: Boolean) {
        _coverageInGame.value = on
        prefs.edit().putBoolean(KEY_COVERAGE_IN_GAME, on).apply()
        pruneCoverage()
    }

    fun setCoverageHiddenPower(on: Boolean) {
        _coverageHiddenPower.value = on
        prefs.edit().putBoolean(KEY_COVERAGE_HP, on).apply()
        pruneCoverage()
    }

    private fun pruneCoverage() {
        val mon = _coverageMon.value ?: return
        val d = _dex.value ?: return
        val routes = learnerRoutes.value?.invoke(mon) ?: return
        val c = _context.value
        val usable = MonAttacks.of(
            routes, d, c.effectiveGen(d),
            inGameOnly = _coverageInGame.value && c.game != null,
            hiddenPower = _coverageHiddenPower.value,
        ).keys
        val on = _coverage.value
        if (!usable.containsAll(on)) setCoverage(on.filter { it in usable }.toSet())
    }

    /** Los tipos marcados en el modo defensa (uno o dos, en el orden en que se marcaron; se guardan). */
    private val _defense = MutableStateFlow(
        prefs.getString(KEY_DEFENSE, null).orEmpty().split(',').filter { it.isNotBlank() }.take(2),
    )
    val defense: StateFlow<List<String>> = _defense.asStateFlow()

    /** Toca un tipo del modo defensa: lo quita si estaba; si no, lo añade (con dos, el más antiguo se va). */
    fun toggleDefense(type: String) {
        val cur = _defense.value
        setDefense(if (type in cur) cur - type else (cur + type).takeLast(2))
    }

    fun setDefense(types: List<String>) {
        _defense.value = types
        prefs.edit().putString(KEY_DEFENSE, types.joinToString(",")).apply()
    }

    // ---- Builds (suyo, 0.13.0: "el build de un Pokémon")

    /** Los builds guardados, el último creado primero. */
    private val _builds = MutableStateFlow(StateCodec.decodeBuilds(prefs.getString(KEY_BUILDS, null)))
    val builds: StateFlow<List<Build>> = _builds.asStateFlow()

    private fun saveBuilds(list: List<Build>) {
        _builds.value = list
        prefs.edit().putString(KEY_BUILDS, StateCodec.encodeBuilds(list)).apply()
    }

    private fun freshBuildId(): Long {
        var id = System.currentTimeMillis()
        while (_builds.value.any { it.id == id }) id++
        return id
    }

    /** Un build nuevo con este Pokémon (el primero de la lista); su id. */
    fun newBuild(mon: Int): Long {
        val id = freshBuildId()
        saveBuilds(listOf(Build(id = id, mon = mon)) + _builds.value)
        return id
    }

    fun updateBuild(id: Long, change: (Build) -> Build) {
        saveBuilds(_builds.value.map { if (it.id == id) change(it) else it })
    }

    /** Otro Pokémon para el build: la habilidad vuelve a la suya; lo demás se queda (lo que no aprenda, se avisa). */
    fun setBuildMon(id: Long, mon: Int) = updateBuild(id) { it.copy(mon = mon, ability = null, situational = false) }

    /** Una copia justo debajo; su id. */
    fun duplicateBuild(id: Long): Long? {
        val list = _builds.value
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return null
        val copy = list[i].copy(id = freshBuildId())
        saveBuilds(list.toMutableList().also { it.add(i + 1, copy) })
        return copy.id
    }

    /** Lo borra; devuelve dónde estaba (para deshacerlo). */
    fun deleteBuild(id: Long): Pair<Build, Int>? {
        val list = _builds.value
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return null
        saveBuilds(list.filterIndexed { j, _ -> j != i })
        return list[i] to i
    }

    fun restoreBuild(b: Build, index: Int) {
        if (_builds.value.any { it.id == b.id }) return
        saveBuilds(_builds.value.toMutableList().also { it.add(index.coerceIn(0, it.size), b) })
    }

    // ---- Mis Pokémon y su contador de EVs (0.16.0)

    /** Uno de tu partida (el primero de la lista); su id. De primeras, al nivel 5 (lo cambias). */
    fun newMine(mon: Int): Long {
        val id = freshBuildId()
        saveBuilds(listOf(Build(id = id, mon = mon, mine = true, level = 5)) + _builds.value)
        return id
    }

    fun setMine(id: Long, mine: Boolean) = updateBuild(id) { it.copy(mine = mine) }

    /** Ha derrotado a [defeated]: le suma sus EVs (con su objeto y el Pokérus). */
    fun trainBattle(id: Long, defeated: Mon) {
        val y = defeated.evs ?: return
        updateBuild(id) { b ->
            val gain = EvTraining.battle(y, b.item, b.pokerus, defeated.gen)
            EvTraining.apply(b, EvTraining.capped(b.evs, gain), defeated.displayName)
        }
    }

    /** Ha usado una vitamina, una pluma o una baya en el stat [stat]. */
    fun trainItem(id: Long, kind: EvTraining.Kind, stat: Int, gen: Int) {
        updateBuild(id) { b -> EvTraining.apply(b, EvTraining.item(b.evs, kind, stat, gen), EvTraining.itemName(kind, stat)) }
    }

    fun undoEvs(id: Long) = updateBuild(id) { EvTraining.undo(it) }

    fun setTrainZone(id: Long, zone: ZoneRef?) = updateBuild(id) { it.copy(trainZone = zone?.encode()) }

    /** Los EVs a los que va (null: sin objetivo). */
    fun setEvGoal(id: Long, goal: List<Int>?) = updateBuild(id) { it.copy(evGoal = goal?.takeIf(EvTraining::goalValid)) }

    // ---- Zonas (0.16.0): lo que sale en cada sitio y el buscador de zonas de entreno

    /** La parte de la sección Partida que se ve (Mis Pokémon o Zonas): se guarda. */
    private val _gameTab = MutableStateFlow(
        GameTab.entries.firstOrNull { it.name == prefs.getString(KEY_GAME_TAB, null) } ?: GameTab.MINE,
    )
    val gameTab: StateFlow<GameTab> = _gameTab.asStateFlow()

    fun setGameTab(tab: GameTab) {
        _gameTab.value = tab
        prefs.edit().putString(KEY_GAME_TAB, tab.name).apply()
    }

    /** Las zonas donde sale un Pokémon (desde su ficha): el filtro puesto y la pestaña de las zonas. */
    fun showZonesOf(mon: Int) {
        updateZoneQuery { it.copy(mon = mon, monIn = true) }
        setGameTab(GameTab.ZONES)
    }

    /** Las medallas de cada partida, por juego: hasta dónde llega el buscador de zonas. */
    private val _badges = MutableStateFlow(StateCodec.decodeBadges(prefs.getString(KEY_BADGES, null)))
    val badges: StateFlow<Map<String, Int>> = _badges.asStateFlow()

    fun setBadges(game: String, step: Int?) {
        val m = if (step == null) _badges.value - game else _badges.value + (game to step)
        _badges.value = m
        prefs.edit().putString(KEY_BADGES, StateCodec.encodeBadges(m)).apply()
    }

    // Los Caramelos Raros que tienes, por juego (0.20.0, suyo: "que contemple cuántos caramelos raros tengo, para
    // poder hacer soft reset usando caramelos y ver mejor sus IV").
    private val _rareCandies = MutableStateFlow(StateCodec.decodeCounts(prefs.getString(KEY_RARE_CANDIES, null)))
    val rareCandies: StateFlow<Map<String, Int>> = _rareCandies.asStateFlow()

    fun setRareCandies(game: String, n: Int?) {
        val m = if (n == null) _rareCandies.value - game else _rareCandies.value + (game to n)
        _rareCandies.value = m
        prefs.edit().putString(KEY_RARE_CANDIES, StateCodec.encodeCounts(m)).apply()
    }

    private val _zoneQuery = MutableStateFlow(StateCodec.decodeZoneQuery(prefs.getString(KEY_ZONE_QUERY, null)))
    val zoneQuery: StateFlow<ZoneQuery> = _zoneQuery.asStateFlow()

    fun updateZoneQuery(change: (ZoneQuery) -> ZoneQuery) {
        val q = change(_zoneQuery.value)
        _zoneQuery.value = q
        prefs.edit().putString(KEY_ZONE_QUERY, StateCodec.encode(q)).apply()
    }

    /** Las zonas del juego del contexto: todas (en el momento elegido) y las que entran en los filtros. */
    val zones: StateFlow<ZoneState?> = combine(_dex.filterNotNull(), _context, mons, _zoneQuery, _badges) { d, c, ms, q, b ->
        val game = c.game?.takeIf { d.zones(it).isNotEmpty() } ?: return@combine null
        if (ms.isEmpty()) return@combine null
        val isWhite = game == GameContext.WHITE
        val byId = ms.associateBy { it.id }
        val progress = b[game]
        val moments = q.moments(isWhite, java.time.LocalDate.now().monthValue)
        val all = Zones.views(d.zones(game), isWhite, moments, q.scenario(progress)) { byId[it]?.evs }
        val reachable = all.filter { Zones.reachable(it.order, progress) }
        ZoneState(
            game = game,
            isWhite = isWhite,
            progress = progress,
            moments = moments,
            total = reachable.size,
            results = q.apply(all, progress) { byId[it]?.displayName ?: "" },
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // ---- El ayudante de cría (0.17.0): planes para conseguir un Pokémon exacto

    /** Los planes guardados, el último creado primero. */
    private val _plans = MutableStateFlow(StateCodec.decodePlans(prefs.getString(KEY_PLANS, null)))
    val plans: StateFlow<List<BreedPlanSpec>> = _plans.asStateFlow()

    private fun savePlans(list: List<BreedPlanSpec>) {
        _plans.value = list
        prefs.edit().putString(KEY_PLANS, StateCodec.encodePlans(list)).apply()
    }

    private fun freshPlanId(): Long {
        var id = System.currentTimeMillis()
        while (_plans.value.any { it.id == id }) id++
        return id
    }

    /** Un plan nuevo para este Pokémon (sin condiciones aún); su id. */
    fun newPlan(mon: Int): Long {
        val id = freshPlanId()
        savePlans(listOf(BreedPlanSpec(id, BreedTarget(mon))) + _plans.value)
        return id
    }

    /**
     * Un plan para conseguir lo de un build: su Pokémon, naturaleza, habilidad,
     * movimientos y sus IV (31 o 0, justos; los demás, "de ahí para arriba").
     */
    fun newPlanFromBuild(buildId: Long): Long? {
        val b = _builds.value.firstOrNull { it.id == buildId } ?: return null
        val ivs = b.ivs.map { iv ->
            when (iv) {
                Build.MAX_IV -> IvRange.PERFECT
                0 -> IvRange.ZERO
                else -> IvRange(iv, Build.MAX_IV)
            }
        }
        val id = freshPlanId()
        val target = BreedTarget(
            mon = b.mon,
            natures = setOfNotNull(b.nature),
            ability = b.ability,
            ivs = ivs,
            moves = b.moves.filterNotNull().distinct(),
        )
        savePlans(listOf(BreedPlanSpec(id, target)) + _plans.value)
        return id
    }

    fun updatePlan(id: Long, change: (BreedTarget) -> BreedTarget) {
        savePlans(_plans.value.map { if (it.id == id) it.copy(target = change(it.target)) else it })
    }

    fun deletePlan(id: Long): Pair<BreedPlanSpec, Int>? {
        val list = _plans.value
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return null
        savePlans(list.filterIndexed { j, _ -> j != i })
        return list[i] to i
    }

    fun restorePlan(p: BreedPlanSpec, index: Int) {
        if (_plans.value.any { it.id == p.id }) return
        savePlans(_plans.value.toMutableList().also { it.add(index.coerceIn(0, it.size), p) })
    }

    /** Los objetos para criar que tienes, por juego (la Piedra Eterna, los recios). */
    private val _breedItems = MutableStateFlow(StateCodec.decodeBreedItems(prefs.getString(KEY_BREED_ITEMS, null)))
    val breedItems: StateFlow<Map<String, Set<String>>> = _breedItems.asStateFlow()

    fun toggleBreedItem(game: String, key: String) {
        val cur = _breedItems.value[game].orEmpty()
        val next = if (key in cur) cur - key else cur + key
        val m = if (next.isEmpty()) _breedItems.value - game else _breedItems.value + (game to next)
        _breedItems.value = m
        prefs.edit().putString(KEY_BREED_ITEMS, StateCodec.encodeBreedItems(m)).apply()
    }

    /** Lo que tardas en cada cosa (las suposiciones del plan). */
    private val _breedTimes = MutableStateFlow(StateCodec.decodeBreedTimes(prefs.getString(KEY_BREED_TIMES, null)))
    val breedTimes: StateFlow<BreedTimes> = _breedTimes.asStateFlow()

    fun setBreedTimes(t: BreedTimes) {
        _breedTimes.value = t
        prefs.edit().putString(KEY_BREED_TIMES, StateCodec.encodeBreedTimes(t)).apply()
    }

    /**
     * Uno tuyo conseguido siguiendo el plan ("Ya lo tengo"): a Tus Pokémon con
     * lo que se sabe de él; el plan lo cuenta al momento. Su id.
     */
    fun addMine(mon: Int, gender: Char?, nature: Nature?, ability: Int?, ivs: List<Int?>?, moves: List<Int>, otherOt: Boolean): Long {
        val id = freshBuildId()
        // Unos sí y otros no (0.18.2): los sabidos, como lo que se sabe de cada uno; los demás, de 0 a 31.
        val partial = ivs != null && ivs.size == 6 && ivs.any { it == null } && ivs.any { it != null }
        val exact = ivs?.takeIf { l -> l.size == 6 && l.all { it != null } }?.map { it!! }
        val b = Build(
            id = id,
            mon = mon,
            mine = true,
            level = 5,
            gender = gender,
            nature = nature,
            ability = ability,
            ivs = exact ?: Build(id = id, mon = mon).ivs,
            ivsKnown = exact != null,
            ivLow = if (partial) ivs!!.map { it ?: 0 } else null,
            ivHigh = if (partial) ivs!!.map { it ?: Build.MAX_IV } else null,
            moves = moves.take(4) + List(4 - moves.take(4).size) { null },
            otherOt = otherOt,
        )
        saveBuilds(listOf(b) + _builds.value)
        return id
    }

    /**
     * Una cría que te quedas (0.18.2, "Cría nueva"): a Tus Pokémon, con lo que se sabe de sus IV de lo que pide el
     * plan (entre qué valores) y los movimientos huevo; si sustituye a uno tuyo y lo pides, ese sale de Tus Pokémon.
     */
    fun addChild(
        mon: Int,
        gender: Char?,
        nature: Nature?,
        ability: Int?,
        ranges: Map<Int, IntRange>,
        moves: List<Int>,
        removeId: Long?,
    ): Long {
        val id = addMine(mon, gender, nature, ability, null, moves, false)
        // Recién nacida (0.21.3: antes, a nivel 5) y con todo lo que se sabe de sus seis IV: los exactos, como sus
        // IV (y si se saben los seis, son los de verdad); los demás, entre qué valores.
        val (ivs, low, high) = Build.childIvs(ranges)
        updateBuild(id) {
            it.copy(level = 1, ivs = ivs, ivsKnown = low == null && ranges.isNotEmpty(), ivLow = low, ivHigh = high)
        }
        removeId?.let { deleteBuild(it) }
        return id
    }

    /** El plan que se mira (el de su página). */
    private val _openPlan = MutableStateFlow<Long?>(null)

    fun openPlan(id: Long?) {
        _openPlan.value = id
    }

    private val _planBusy = MutableStateFlow(false)

    /** Se está calculando el plan (tras un cambio). */
    val planBusy: StateFlow<Boolean> = _planBusy.asStateFlow()

    private class PlanArgs(
        val dex: Dex,
        val ctx: GameContext,
        val mons: List<Mon>,
        val ls: Learnsets?,
        val gm: GameMoves?,
        val builds: List<Build>,
        val spec: BreedPlanSpec?,
        val items: Map<String, Set<String>>,
        val badges: Map<String, Int>,
        val times: BreedTimes,
        val candies: Map<String, Int>,
    )

    /**
     * Lo que decide un plan (0.21.6): con todo esto igual, lo ya calculado vale. Lo de los datos (Pokémon, lo que
     * aprenden, la cría) cuenta por ser los mismos objetos; lo tuyo, por lo que el plan usa de cada uno.
     */
    private data class PlanKey(
        val dex: Dex,
        val game: String,
        val mons: List<Mon>,
        val ls: Learnsets,
        val gm: GameMoves,
        val target: BreedTarget,
        val owned: List<OwnedMon>,
        val items: Set<String>,
        val badges: Int?,
        val times: BreedTimes,
        val candies: Int?,
        val month: Int,
    )

    /**
     * Los últimos planes calculados (0.21.6, suyo: "no hace falta que recalcule cada vez que entro en la sección. Si
     * todo sigue igual, que mantenga los cálculos"): al volver a uno sin cambiar nada, sale al momento. Pocos, porque
     * cada uno guarda su cálculo de la cría (para «Cría nueva»), que ocupa.
     */
    private val planCache = object : LinkedHashMap<PlanKey, BreedPlan>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<PlanKey, BreedPlan>?): Boolean = size > 3
    }

    /** El plan que se está enseñando (para saber si un cambio es tuyo, en esta pantalla, o de entrar en ella). */
    @Volatile private var planShown: Long? = null

    /** Qué hay que hacer con el plan abierto: nada, avisar de que no hay juego, esperar a los datos o calcularlo. */
    private sealed interface PlanReq {
        object None : PlanReq
        data class NoGame(val spec: BreedPlanSpec) : PlanReq
        data class Loading(val id: Long) : PlanReq
        class Ready(val id: Long, val key: PlanKey, val input: PlanInput) : PlanReq {
            // Dos iguales (lo mismo de todo lo que cuenta) no vuelven a empezar el cálculo.
            override fun equals(other: Any?) = other is Ready && other.id == id && other.key == key
            override fun hashCode() = 31 * id.hashCode() + key.hashCode()
        }
    }

    private fun planRequest(a: PlanArgs): PlanReq {
        val spec = a.spec ?: return PlanReq.None
        if (a.ctx.game?.let { a.dex.games[it] } == null) return PlanReq.NoGame(spec)
        // Aún cargando lo que aprende cada uno y cómo se cría en el juego: se espera (antes se calculaba con lo que
        // hubiera y luego otra vez, y el número del plan cambiaba al rato).
        val input = planInput(a, spec) ?: return PlanReq.Loading(spec.id)
        val key = PlanKey(a.dex, input.gameKey, a.mons, a.ls!!, a.gm!!, spec.target, input.owned,
            input.items, input.badges, input.times, input.candies, input.month)
        return PlanReq.Ready(spec.id, key, input)
    }

    /** El plan abierto, calculado (con su id); se recalcula al cambiar algo (lo que quieres, lo que tienes...). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val planResult: StateFlow<Pair<Long, BreedPlan>?> = combine(
        combine(_dex.filterNotNull(), _context, mons) { d, c, ms -> Triple(d, c, ms) },
        combine(_learnsets, gameMoves, _builds) { ls, g, b -> Triple(ls, g, b) },
        combine(_plans, _openPlan) { ps, id -> id?.let { i -> ps.firstOrNull { it.id == i } } },
        combine(_breedItems, _badges, _breedTimes, _rareCandies) { it, b, t, rc -> Pair(Triple(it, b, t), rc) },
    ) { a, b, spec, c -> PlanArgs(a.first, a.second, a.third, b.first, b.second, b.third, spec, c.first.first, c.first.second, c.first.third, c.second) }
        .map { planRequest(it) }
        // Lo que no cambia nada del plan (tocar los EVs de un build, otro plan guardado...) no lo rehace.
        .distinctUntilChanged()
        .transformLatest { req ->
            when (req) {
                PlanReq.None -> {
                    planShown = null
                    _planBusy.value = false
                    emit(null)
                }
                is PlanReq.NoGame -> {
                    planShown = req.spec.id
                    _planBusy.value = false
                    emit(req.spec.id to noGamePlan(req.spec))
                }
                is PlanReq.Loading -> {
                    _planBusy.value = true
                }
                is PlanReq.Ready -> {
                    val cached = synchronized(planCache) { planCache[req.key] }
                    if (cached != null) {
                        _planBusy.value = false
                        planShown = req.id
                        emit(req.id to cached)
                        return@transformLatest
                    }
                    _planBusy.value = true
                    try {
                        // Un cambio tuyo en esta pantalla (escribir un IV, tocar una naturaleza): se espera a que
                        // acabes, para no calcular cada número a medias ("2" antes de "29").
                        if (planShown == req.id) delay(700)
                        val job = currentCoroutineContext()[Job]
                        val plan = BreedPlanner.plan(req.input.copyWith { job?.isActive == false })
                        synchronized(planCache) { planCache[req.key] = plan }
                        planShown = req.id
                        emit(req.id to plan)
                    } finally {
                        _planBusy.value = false
                    }
                }
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun noGamePlan(spec: BreedPlanSpec) = BreedPlan(spec.target, null, emptyList(), emptyList(), emptyList(),
        listOf("El plan es de un juego: elige Pokémon Blanco o Pokémon Perla en Ajustes."), emptyList())

    /** Lo que el plan necesita; null si aún falta algo por cargar (o no hay juego). */
    private fun planInput(a: PlanArgs, spec: BreedPlanSpec): PlanInput? {
        val gameKey = a.ctx.game ?: return null
        val game = a.dex.games[gameKey] ?: return null
        if (a.mons.isEmpty() || a.ls == null || a.gm == null) return null
        val byId = a.mons.associateBy { it.id }
        val owned = a.builds.filter { it.mine }.mapNotNull { b ->
            val m = byId[b.mon] ?: return@mapNotNull null
            OwnedMon(
                buildId = b.id,
                mon = m,
                label = b.nick ?: m.name,
                gender = b.gender ?: when (m.genderRate) {
                    -1 -> 'N'
                    0 -> 'M'
                    8 -> 'F'
                    else -> null
                },
                nature = b.nature,
                // Sin decir: la suya si solo puede tener una; si no, no la sabemos (no la primera).
                ability = b.ability ?: m.abilities.filter { !it.hidden }.map { it.id }.distinct().singleOrNull(),
                ivs = if (b.ivsKnown) b.ivs else null,
                moves = b.moves.filterNotNull().toSet(),
                otherOt = b.otherOt,
                ivRanges = if (!b.ivsKnown && b.ivLow != null && b.ivHigh != null) (0 until 6).map { b.ivLow[it]..b.ivHigh[it] } else null,
            )
        }
        return PlanInput(
            dex = a.dex,
            gameKey = gameKey,
            game = game,
            mons = a.mons,
            learnsets = a.ls,
            gameMoves = a.gm,
            target = spec.target,
            owned = owned,
            items = a.items[gameKey].orEmpty(),
            badges = a.badges[gameKey],
            times = a.times,
            month = java.time.LocalDate.now().monthValue,
            candies = a.candies[gameKey],
        )
    }

    /** Contar el Ataque y el Ataque Especial en la potencia final (se guarda). */
    private val _buildStatFactor = MutableStateFlow(prefs.getBoolean(KEY_BUILD_STAT_FACTOR, false))
    val buildStatFactor: StateFlow<Boolean> = _buildStatFactor.asStateFlow()

    fun setBuildStatFactor(on: Boolean) {
        _buildStatFactor.value = on
        prefs.edit().putBoolean(KEY_BUILD_STAT_FACTOR, on).apply()
    }

    /** La cobertura del build, contra tipos solos, combinaciones o (0.19.1) sus rivales (se guarda). */
    private val _buildScope = MutableStateFlow(
        BuildScope.entries.firstOrNull { it.name == prefs.getString(KEY_BUILD_SCOPE, null) } ?: BuildScope.TYPES,
    )
    val buildScope: StateFlow<BuildScope> = _buildScope.asStateFlow()

    fun setBuildScope(scope: BuildScope) {
        _buildScope.value = scope
        prefs.edit().putString(KEY_BUILD_SCOPE, scope.name).apply()
    }

    /** Contra sus rivales, contar su Defensa y su Def. Esp. (0.19.1; de primeras, sí; se guarda). */
    private val _buildFoeStats = MutableStateFlow(prefs.getBoolean(KEY_BUILD_FOE_STATS, true))
    val buildFoeStats: StateFlow<Boolean> = _buildFoeStats.asStateFlow()

    fun setBuildFoeStats(on: Boolean) {
        _buildFoeStats.value = on
        prefs.edit().putBoolean(KEY_BUILD_FOE_STATS, on).apply()
    }

    /**
     * En la cobertura del build por combinaciones, "En el juego" (suyo, 0.18.4):
     * qué Pokémon de aquí cuentan (se consiguen, cuándo, con tus medallas, de la
     * Pokédex regional). Solo lo del juego de un [Query]; se guarda.
     */
    private val _buildGame = MutableStateFlow(StateCodec.decodeQuery(prefs.getString(KEY_BUILD_GAME, null)).gameOnly())
    val buildGame: StateFlow<Query> = _buildGame.asStateFlow()

    fun setBuildGame(q: Query) {
        val g = q.gameOnly()
        _buildGame.value = g
        prefs.edit().putString(KEY_BUILD_GAME, StateCodec.encode(g)).apply()
    }

    /**
     * Las páginas de la próxima ficha que se abra (0.18.4): la de una copia de la
     * lista pasa por los suyos, no por los de la sección. Se toma una vez.
     */
    private var pendingPages: List<Int>? = null

    fun pageThrough(ids: List<Int>) {
        pendingPages = ids
    }

    fun takePages(id: Int): List<Int>? = pendingPages?.takeIf { id in it }.also { pendingPages = null }

    /** El modo de la sección Tipos: cobertura (false) o defensa (true). Se guarda. */
    private val _defenseMode = MutableStateFlow(prefs.getBoolean(KEY_DEFENSE_MODE, false))
    val defenseMode: StateFlow<Boolean> = _defenseMode.asStateFlow()

    fun setDefenseMode(on: Boolean) {
        _defenseMode.value = on
        prefs.edit().putBoolean(KEY_DEFENSE_MODE, on).apply()
    }

    /**
     * El último Pokémon que se ha mirado en la ficha (también pasando de uno a
     * otro): al volver, la lista lo enseña y lo resalta un momento.
     */
    private val _lastOpened = MutableStateFlow<Int?>(null)
    val lastOpened: StateFlow<Int?> = _lastOpened.asStateFlow()

    fun opened(id: Int) {
        _lastOpened.value = id
    }

    fun clearLastOpened() {
        _lastOpened.value = null
    }

    /**
     * Ordenar por [key] (al tocar una cabecera): si ya se ordenaba por ella,
     * se da la vuelta; si no, en su sentido natural (los stats y tus
     * fórmulas, de mayor a menor).
     */
    fun sortBy(key: SortKey) {
        updateQuery { it.toggledSort(key) }
    }

    fun updateLayout(change: (ListLayout) -> ListLayout) {
        val l = change(_layout.value)
        _layout.value = l
        prefs.edit().putString(KEY_LAYOUT, StateCodec.encode(l)).apply()
    }

    private val _download = MutableStateFlow<DownloadState?>(null)
    val download: StateFlow<DownloadState?> = _download.asStateFlow()
    private var downloadJob: Job? = null

    /**
     * Baja de una vez las imágenes de todos los Pokémon del contexto (las que
     * ya estén guardadas no se vuelven a bajar) para verlas sin conexión.
     */
    fun downloadImages(pack: ImagePack) {
        if (downloadJob?.isActive == true) return
        val d = _dex.value ?: return
        val gen = _context.value.effectiveGen(d)
        val chains: List<List<String>> = mons.value.flatMap { m ->
            when (pack) {
                ImagePack.SMALL -> listOf(Sprites.icon(m.id, gen), Sprites.game(m.id, gen))
                ImagePack.BIG -> buildList {
                    if (Sprites.hasAnimated(gen)) add(Sprites.game(m.id, gen, animated = true))
                    add(Sprites.artwork(m.id))
                }
            }
        } + if (pack == ImagePack.SMALL) d.typesIn(gen).map { listOf(Sprites.typeIcon(it.key)) } else emptyList()
        _download.value = DownloadState(pack, 0, chains.size, true)
        downloadJob = viewModelScope.launch(Dispatchers.IO) {
            val loader = getApplication<Application>().imageLoader
            val gate = Semaphore(6)
            val done = AtomicInteger()
            coroutineScope {
                chains.forEach { urls ->
                    launch {
                        gate.withPermit { fetchFirst(loader, urls) }
                        val n = done.incrementAndGet()
                        _download.update { it?.copy(done = n) }
                    }
                }
            }
            _download.update { it?.copy(running = false) }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        _download.update { it?.copy(running = false) }
    }

    /** La primera de las direcciones que exista, guardada en el móvil. */
    private suspend fun fetchFirst(loader: ImageLoader, urls: List<String>): Boolean {
        val app = getApplication<Application>()
        for (url in urls) {
            val request = ImageRequest.Builder(app)
                .data(url)
                .size(32)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .build()
            when (val result = loader.execute(request)) {
                is SuccessResult -> return true
                is ErrorResult -> if (result.throwable is IOException) return false
            }
        }
        return false
    }

    private companion object {
        const val KEY_CONTEXT = "context"
        const val KEY_QUERY = "query"
        const val KEY_LAYOUT = "layout"
        const val KEY_COVERAGE = "coverage"
        const val KEY_COVERAGE_OUT = "coverageOut"
        const val KEY_COVERAGE_MON = "coverageMon"
        const val KEY_COVERAGE_IN_GAME = "coverageInGame"
        const val KEY_COVERAGE_HP = "coverageHp"
        const val KEY_COVERAGE_SCOPE = "coverageScope"
        const val KEY_COVERAGE_ALL_COMBOS = "coverageAllCombos"
        const val KEY_DEFENSE = "defense"
        const val KEY_DEFENSE_MODE = "defenseMode"
        const val KEY_VERSIONS = "versions"
        const val KEY_MOVE_QUERY = "moveQuery"
        const val KEY_ABILITY_QUERY = "abilityQuery"
        const val KEY_BUILDS = "builds"
        const val KEY_BADGES = "badges"
        const val KEY_RARE_CANDIES = "rareCandies"
        const val KEY_ZONE_QUERY = "zoneQuery"
        const val KEY_GAME_TAB = "gameTab"
        const val KEY_PLANS = "plans"
        const val KEY_BREED_ITEMS = "breedItems"
        const val KEY_BREED_TIMES = "breedTimes"
        const val KEY_BUILD_STAT_FACTOR = "buildStatFactor"
        const val KEY_BUILD_SCOPE = "buildScope"
        const val KEY_BUILD_FOE_STATS = "buildFoeStats"
        const val KEY_BUILD_GAME = "buildGame"
        const val KEY_FORMULAS = "formulas"
        const val KEY_FORMULA_LAST = "formulaLast"
    }
}
