package com.pokemetrics.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.pokemetrics.app.model.Phase

fun typeColor(key: String): Color = when (key) {
    "normal" -> Color(0xFFA8A77A)
    "fighting" -> Color(0xFFC22E28)
    "flying" -> Color(0xFF8F7BE0)
    "poison" -> Color(0xFFA33EA1)
    "ground" -> Color(0xFFE2BF65)
    "rock" -> Color(0xFFB6A136)
    "bug" -> Color(0xFFA6B91A)
    "ghost" -> Color(0xFF735797)
    "steel" -> Color(0xFFB7B7CE)
    "fire" -> Color(0xFFEE8130)
    "water" -> Color(0xFF6390F0)
    "grass" -> Color(0xFF7AC74C)
    "electric" -> Color(0xFFF7D02C)
    "psychic" -> Color(0xFFF95587)
    "ice" -> Color(0xFF96D9D6)
    "dragon" -> Color(0xFF6F35FC)
    "dark" -> Color(0xFF705746)
    else -> Color(0xFF68A090)
}

/** Texto legible encima del color de un tipo. */
fun onTypeColor(key: String): Color =
    if (typeColor(key).luminance() > 0.34f) Color(0xFF1D1B1A) else Color.White

/** De rojo (bajo) a verde azulado (muy alto), como en las tablas de stats de siempre. */
fun statColor(v: Int): Color = when {
    v < 40 -> Color(0xFFE5534B)
    v < 60 -> Color(0xFFF08A3C)
    v < 80 -> Color(0xFFE2B52C)
    v < 100 -> Color(0xFF9CCB3B)
    v < 120 -> Color(0xFF3FB360)
    else -> Color(0xFF26A69A)
}

/** El color de cada multiplicador de daño (×100): rojo lo que le duele, verde lo que aguanta. */
fun effectColor(times: Int): Color = when {
    times >= 400 -> Color(0xFFD63D35)
    times >= 200 -> Color(0xFFE8812F)
    times == 0 -> Color(0xFF8A8280)
    times <= 25 -> Color(0xFF1F9488)
    else -> Color(0xFF3A9F55)
}

fun phaseColor(p: Phase): Color = when (p) {
    Phase.PRE -> Color(0xFF2F8A70)
    Phase.POST -> Color(0xFFC77A00)
    Phase.TRADE -> Color(0xFF3A74C0)
    Phase.NONE -> Color(0xFF8A8280)
}
