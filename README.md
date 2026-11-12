# Pokemetrics

Mi herramienta para jugar a Pokémon (Android): todos los Pokémon hasta la 5.ª
generación, con sus datos tal como eran en cada generación, y mucho filtro y
mucha ordenación. Con el juego elegido (de momento, Pokémon Blanco), también
dónde y cuándo se consigue cada uno.

- **Descargar la última versión:** <https://github.com/pcabuti/pokemetrics/releases/latest>
  (el APK; se instala encima del anterior).
- Hecha con Kotlin y Jetpack Compose. Los datos van dentro de la app
  (`app/src/main/assets/pokedex.json`), sin internet.
- Los datos salen de [PokeAPI](https://github.com/PokeAPI/pokeapi) con
  `tools/build_data.py`, comprobados con Pokémon Showdown (`tools/check_showdown.js`)
  y con guías de Blanco/Negro.
- Cada push compila y publica el APK solo (`.github/workflows/apk.yml`).
