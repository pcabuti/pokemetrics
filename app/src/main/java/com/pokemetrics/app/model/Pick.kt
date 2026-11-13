package com.pokemetrics.app.model

/**
 * Un filtro de opciones que se pueden pedir ([yes], "con") o excluir ([no],
 * "sin"). Así son todos los filtros de la app que tienen sentido así (suyo,
 * 0.7.0: "que los filtros puedan ser deseleccionados: filtrar por ese filtro
 * o por la ausencia de ese"): un toque lo pide, otro lo excluye, otro lo deja
 * como estaba ([cycle]).
 */
data class Pick<T>(val yes: Set<T> = emptySet(), val no: Set<T> = emptySet()) {
    val isEmpty: Boolean get() = yes.isEmpty() && no.isEmpty()
    val isNotEmpty: Boolean get() = !isEmpty

    fun markOf(x: T): Mark = when (x) {
        in yes -> Mark.ON
        in no -> Mark.OUT
        else -> Mark.OFF
    }

    /** Sin marcar → con → sin → sin marcar. */
    fun cycle(x: T): Pick<T> = when (x) {
        in yes -> Pick(yes - x, no + x)
        in no -> Pick(yes, no - x)
        else -> Pick(yes + x, no)
    }

    /** Con [x] pedido (o excluido, con [on] false); sin tocar los demás. */
    fun with(x: T, on: Boolean): Pick<T> = if (on) Pick(yes + x, no - x) else Pick(yes - x, no + x)

    fun without(x: T): Pick<T> = Pick(yes - x, no - x)

    /** Uno solo, [value]: alguno de los pedidos (si hay) y ninguno de los excluidos. */
    fun admits(value: T): Boolean = (yes.isEmpty() || value in yes) && value !in no

    /** Varios valores: alguno de los pedidos (si hay) y ninguno de los excluidos. */
    fun admitsAny(values: Collection<T>): Boolean =
        (yes.isEmpty() || values.any { it in yes }) && values.none { it in no }

    /** Varios valores: todos los pedidos y ninguno de los excluidos. */
    fun admitsAll(values: Collection<T>): Boolean = values.containsAll(yes) && values.none { it in no }

    /** Con una prueba por opción: alguna de las pedidas la cumple (si hay) y ninguna excluida. */
    fun anyBy(has: (T) -> Boolean): Boolean = (yes.isEmpty() || yes.any(has)) && no.none(has)

    /** Con una prueba por opción: todas las pedidas la cumplen y ninguna excluida. */
    fun allBy(has: (T) -> Boolean): Boolean = yes.all(has) && no.none(has)

    /** Solo las opciones que siguen existiendo (lo guardado puede ser de otra versión). */
    fun filter(keep: (T) -> Boolean): Pick<T> = Pick(yes.filter(keep).toSet(), no.filter(keep).toSet())

    companion object {
        fun <T> of(vararg yes: T): Pick<T> = Pick(yes.toSet())
    }
}

/** Cómo está marcada una opción de un filtro (o un tipo en la rejilla). */
enum class Mark {
    /** Sin marcar. */
    OFF,

    /** Pedida: "con". */
    ON,

    /** Excluida: "sin" (tachada). */
    OUT,
}

/** Lo mismo para un filtro de sí o no: null (da igual), true (con) o false (sin). */
fun Boolean?.cycle(): Boolean? = when (this) {
    null -> true
    true -> false
    false -> null
}

fun Boolean?.toMark(): Mark = when (this) {
    null -> Mark.OFF
    true -> Mark.ON
    false -> Mark.OUT
}

/** Si [value] pasa un filtro de sí o no. */
fun Boolean?.admits(value: Boolean): Boolean = this == null || this == value
