package com.pokemetrics.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.pokemetrics.app.model.Phase

/**
 * El color de cada tipo: el de los iconos de tipo de los juegos de ahora
 * (Diamante Brillante, Escarlata...), tal como los recrea partywhale
 * (`Sprites.typeIcon`), para que el icono y su color vayan a juego.
 */
fun typeColor(key: String): Color = when (key) {
    "normal" -> Color(0xFF828282)
    "fighting" -> Color(0xFFE49021)
    "flying" -> Color(0xFF74AAD0)
    "poison" -> Color(0xFF9354CB)
    "ground" -> Color(0xFFA4733C)
    "rock" -> Color(0xFFA9A481)
    "bug" -> Color(0xFF9F9F28)
    "ghost" -> Color(0xFF6F4570)
    "steel" -> Color(0xFF74B0CB)
    "fire" -> Color(0xFFE4613E)
    "water" -> Color(0xFF3099E1)
    "grass" -> Color(0xFF439837)
    "electric" -> Color(0xFFDFBC28)
    "psychic" -> Color(0xFFE96C8C)
    "ice" -> Color(0xFF47C8C8)
    "dragon" -> Color(0xFF576FBC)
    "dark" -> Color(0xFF4F4747)
    "fairy" -> Color(0xFFE18CE1)
    "unknown" -> Color(0xFF68A090) // "???": Maldición en las Gen 2-4
    else -> Color(0xFF828282)
}

/**
 * El texto encima del color de un tipo: blanco (como en los juegos) si se lee
 * bien (contraste de 3 o más, con la letra en negrita); si no, casi negro.
 */
fun onTypeColor(key: String): Color = when (key) {
    "fighting", "flying", "rock", "bug", "steel", "electric", "ice", "fairy" -> Color(0xFF1D1B1A)
    else -> Color.White
}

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

/** Los colores de las categorías de movimiento, como sus iconos en los juegos. */
val PhysicalColor = Color(0xFFE0603A)
val SpecialColor = Color(0xFF4E72D8)
val StatusColor = Color(0xFF8C8580)

/**
 * El color de cada stat en lo de los EVs (zonas, contador): los de siempre de
 * las webs de Pokémon (PS rojo, Ataque naranja, Defensa amarillo, At. Esp.
 * azul, Def. Esp. verde, Velocidad rosa), algo más vivos para verse en los dos modos.
 */
fun evColor(stat: Int): Color = when (stat) {
    0 -> Color(0xFFE5534B)
    1 -> Color(0xFFF08A3C)
    2 -> Color(0xFFE2B52C)
    3 -> Color(0xFF5B8DEF)
    4 -> Color(0xFF4CAF6A)
    else -> Color(0xFFE86BA0)
}

/** Los que dan EVs de varios stats. */
val EvMixedColor = Color(0xFF9C8FA8)
