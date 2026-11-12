package com.pokemetrics.app.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pokemetrics.app.model.Dex
import com.pokemetrics.app.model.GameContext
import com.pokemetrics.app.model.Metric
import com.pokemetrics.app.model.Mon
import com.pokemetrics.app.model.Query
import com.pokemetrics.app.model.Resolver
import com.pokemetrics.app.model.StateCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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

    private companion object {
        const val KEY_CONTEXT = "context"
        const val KEY_QUERY = "query"
    }
}
