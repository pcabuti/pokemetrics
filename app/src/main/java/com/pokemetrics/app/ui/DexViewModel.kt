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
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.GameContext
import com.pokemetrics.app.model.ListLayout
import com.pokemetrics.app.model.Metric
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.Query
import com.pokemetrics.app.model.Resolver
import com.pokemetrics.app.model.Sprites
import com.pokemetrics.app.model.StateCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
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

    /** La lista: filtrada, buscada y ordenada. */
    val results: StateFlow<List<Mon>> = combine(mons, _query) { m, q -> q.apply(m) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val text = getApplication<Application>().assets.open("pokedex.json").bufferedReader().use { it.readText() }
            _dex.value = Dex.parse(text)
        }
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
     * Ordenar por [metric] (al tocar una cabecera): si ya se ordenaba por ella,
     * se da la vuelta; si no, en su sentido natural (los stats, de mayor a menor).
     */
    fun sortBy(metric: Metric) {
        updateQuery {
            if (it.sort == metric) it.copy(descending = !it.descending)
            else it.copy(sort = metric, descending = metric.descByDefault)
        }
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
    }
}
