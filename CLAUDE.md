# CLAUDE.md — Pokemetrics

Notas para Claude. En la nube no hay memoria entre sesiones: esto ES la
memoria. Al final de cada ronda, pon al día "Ahora mismo", el historial y el
banco de ideas.

## La app

- **Pokemetrics**: "mi herramienta para jugar cualquier Pokémon" (suya). Una
  app donde consultar todo lo que necesite, en el formato que necesite.
  Paquete `com.pokemetrics.app` (no puede cambiar nunca: sería otra app).
- Acotada a la **generación 5** (los juegos que tiene: Verde Hoja, Zafiro,
  Perla, SoulSilver y Blanco). 649 especies + 24 formas con stats propios.
- **Contexto** (en Ajustes, desde la 0.18.0): un JUEGO (Pokémon Blanco o Pokémon Perla)
  o NINGUNO, y entonces una GENERACIÓN (1-5). Todo se resuelve en ese
  contexto: tipos, stats (Gen 1: un solo Especial), habilidades (desde la 3;
  ocultas desde la 5), tabla de tipos (la 1 es distinta; hasta la 5, Acero
  resiste Fantasma y Siniestro), evoluciones (p. ej. Pichu no existe en la 1;
  Magnezone: Monte Corona en la 4, Cueva Electrorroca en la 5; Feebas: belleza
  hasta la 4, Escama Bella en la 5). Con juego: disponibilidad y Pokédex
  regional. La partida: inicial (y en Blanco, fósil) elegidos, cada juego lo
  suyo (`GameContext.picks`); los otros pasan a "solo intercambiando".
- PERLA (suyo, 0.14.0: "Añade todo lo que tenemos para Pokémon Blanco, pues
  para Pokémon Perla. Es decir, dale cobertura a Pokémon Perla también"):
  segundo juego del contexto, Gen 4, con lo mismo que Blanco: disponibilidad
  (antes/después de la Liga, solo intercambiando —de Diamante, evolución por
  intercambio, inicial no elegido— o no está), la Pokédex de Sinnoh, las
  medallas, dónde están MT/MO y tutores, la Guardería de Pueblo Sosiego y todo
  lo que cuelga de ahí (filtros, "Med.", "Cómo lo aprende", "Sin
  intercambios", cobertura con un Pokémon, builds). De Claude: la ranura de
  GBA (con Rubí, Zafiro, Esmeralda, Rojo Fuego o Verde Hoja en la DS, tras la
  Nacional) se enseña aparte en la ficha ("Con un juego de GBA en la ranura")
  pero NO cuenta para la fase (hace falta otro juego, como el Parque Compi);
  en la ficha del movimiento, que la MT se gasta (Gen 4); en Perla, "no está"
  dice de dónde podría venir (`GameJson.noneNote`); Platino y HG/SS cuentan
  como "otro juego", no como intercambio (la pareja es Diamante).
  En la ficha (los dos juegos), "Lo más pronto que lo tienes" dice también
  con cuántas medallas.
- LA LISTA ES UNA TABLA (suyo, 0.3.0: "quiero las columnas de stats limpias
  una encima de la otra... permite editar las columnas visibles"): una línea
  por Pokémon; a la izquierda, fijo, icono, nombre y número (y la forma); a la
  derecha, las columnas que él elige, cada una de su ancho, cifras a la
  derecha con cifras de ancho fijo. Nada más en la fila que estorbe al bajar la
  vista por una columna. Si no caben, se deslizan a los lados todas a la vez
  (lo fijo se queda); si sobra sitio, se reparte. Tocar una cabecera ordena
  por ella (otra vez, al revés); si se ordena por algo que no está, su columna
  sale al final, de paso (cabecera en cursiva). Cosas pequeñas sin miedo:
  "tengo buena vista".
- TUS FÓRMULAS (suyo, 0.19.0: "alguna forma de poder filtrar stats de forma
  más inteligente. Rollo, combinar varios stats, y que lleguen mínimo a
  tanto, o ordenar por suma de stats, o incluso que yo pueda poner una
  fórmula matemática para ordenar... cosas más guays"): `model/Formula.kt`.
  Una fórmula (`StatFormula`: número, nombre corto = cabecera de su columna,
  texto) es una cuenta con los datos de cada Pokémon: variables
  (`FormulaVar`: PS, At, Df, AtE, DfE, Vel, Total —en la Gen 1, AtE y DfE
  son el Especial y Total lo cuenta una vez— y Peso, Altura, Captura,
  Debilidades, Resistencias, EVs, Etapa, Gen; sin mayúsculas ni acentos y
  con nombres largos: "ataque especial"), + − × ÷ ^, paréntesis,
  comparaciones (dan 1 o 0: "(At ≥ 100) + (Vel ≥ 100)" cuenta cuántos
  llegan), decimales con coma o punto y funciones (`FormulaFn`: máx, mín,
  suma, media, raíz, abs, redondear, si). Lo que no se puede (dividir entre
  0, los EVs antes de la Gen 3) no da nada ("—", al final al ordenar, fuera
  al filtrar). Los fallos, en palabras y señalados (`FormulaError`: "No sé
  qué es «Velo». ¿Querías decir «Vel»?", "Falta una operación entre «2» y
  «At»", "Falta cerrar este paréntesis"...). Se usa: para ORDENAR
  (`Query.sortFormula`, que manda sobre `sort`; `SortKey`), como COLUMNA
  (`ListLayout.columns` es de `ColumnRef`: `ListColumn` o `FormulaRef`;
  `TableCol` es lo que dibuja la tabla, `FormulaColumn` la de una fórmula;
  al ponerla, tras los tipos, a la vista) y para FILTRAR
  (`Query.formulaRanges`: `ValueRange` con mínimo y/o máximo). `FormulaBook`
  (en el ViewModel, `formulaBook`): las fórmulas leídas y medidas con los
  Pokémon del contexto (de cuánto a cuánto entre las especies, si son
  enteros, el puesto de cada valor). Se crean y cambian en su editor
  (`formula/{id}`, -1 nueva; `ui/formulas/FormulaScreens.kt`): el texto con
  un teclado de stats, cuentas, funciones y otros datos (`FormulaKeys`), lo
  que falla al momento, "Qué es cada cosa", ejemplos de un toque
  (`FormulaExample`), el nombre; "Con los Pokémon de aquí" (`FormulaStats`:
  histograma con lo que entra en el filtro en color, mínimo, mediana y
  máximo, los 5 que más y los 5 que menos) y "En la lista" (como columna,
  ordenar por ella y en qué sentido, "Que dé" desde/hasta con la barra y
  las cifras, "Salen N de M"). Todo se guarda al salir (con un fallo,
  pregunta). Desde: Ajustes ("Tus fórmulas", `formulas`), la hoja de ordenar
  (primero, con el lápiz y "Nueva fórmula"), los filtros (Stats base → Tus
  fórmulas: cada una como los rangos de los stats, con lápiz) y Columnas
  ("Tus fórmulas"). De Claude: en la ficha del Pokémon, bajo el Total, lo
  que da en cada una y su puesto ("232 · puesto 18 de 649"); la barra
  rápida dice su valor; los números de las fórmulas no se repiten nunca
  (`KEY_FORMULA_LAST`); al borrar una, se van su columna, su filtro y el
  orden por ella.
- LA BARRA DE ARRIBA Y EL BUSCADOR (suyo, 0.18.0, tras tres rondas de
  arreglos del campo de búsqueda: "Plantéalo diferente, ponme un botón arriba
  que es el buscador, al pulsar la barra de arriba se cambia a modo buscador,
  siempre limpio. Tanto si buscas como si sales, se quita la barra buscador y
  vuelve la barra normal"): `SectionTopBar` en `ui/components/TopBits.kt`, la
  misma en las cinco secciones: el nombre de la sección y debajo cuántos salen
  y en qué juego (en color si hay algo filtrado); a la derecha la lupa, lo
  suyo (ordenar, filtros, Borrar) y ⚙ Ajustes. La lupa (`TopSearch`,
  `rememberTopSearch`) vuelve la barra entera un campo VACÍO (lo buscado antes
  se quita) con el teclado fuera (un fotograma y 80 ms después); lo escrito
  filtra al momento. BUSCAR (la lupa del teclado, o arrastrar la lista: un
  `DragInteraction.Start` de su `interactionSource`, no `isScrollInProgress`,
  que también salta con los `scrollToItem`): vuelve la barra normal y lo
  buscado se queda como la primera ficha de los filtros («pika», con lupa:
  `SearchChip`; tocarla lo quita; "Quitar todos" también). SALIR (la flecha,
  atrás o esconder el teclado: `isImeVisible` de visto a no visto): vuelve la
  barra sin nada buscado. El texto vive solo en el campo y de ahí sale (de
  fuera nunca vuelve: el teclado de Samsung borraba lo que veía deshecho, la
  0.16.4). Los cuatro buscadores: Pokémon, Movimientos, Habilidades y Zonas
  (en Partida, solo en su pestaña: al cambiar de pestaña se va). Tipos no
  tiene lupa. Historia de antes (0.16.4-0.17.3, sustituida): el campo fijo
  arriba que guardaba el texto, se limpiaba al tocarlo y sin teclado se veía
  vacío.
- AJUSTES (suyo, 0.18.0: "Crea una sección de ajustes, donde poder mover
  cosas para descargar de botones las pantallas. Por ejemplo seleccionar el
  juego en el que estoy, o el inicial, es algo que hago una vez cada mucho...
  no hace falta que media barra de arriba esté reservada por un botón que no
  voy a usar casi nunca. Muévelo a ajustes si fuera. Pues intenta darle una
  limpieza de cara a toda la app"): `settings` (`ui/settings/SettingsScreen.kt`),
  con el ⚙ de arriba de cada sección; se abre encima, sin la barra de abajo.
  "Tu partida" (`ContextPicker`): el juego o "Ningún juego en concreto" con su
  generación, el inicial y el fósil; de Claude, sin juego, "Movimientos y MT
  de" (el juego de referencia de la generación, `vm.setVersion`; sigue
  pudiéndose cambiar en las fichas) y, con juego, "Tus medallas" (las mismas
  que las de las zonas). "La lista de Pokémon": Columnas. "Imágenes": las
  imágenes sin conexión. Abajo, la versión. Fuera de las barras: el título que
  abría el juego (en la lista, Movimientos, Habilidades y Partida; el
  subtítulo de Tipos) y el ⋮ de la lista (Columnas e imágenes: las columnas
  siguen también en el icono de la cabecera de la tabla). Los textos que
  decían "elige el juego arriba" dicen ahora "en Ajustes". LA LIMPIEZA (de
  Claude, lo que pedía "limpiar un poco la interfaz"): en las zonas, las
  medallas en una línea que se abre (`BadgesLine`: "Tus medallas: 5 de 8");
  subtítulos cortos en Partida (Tus Pokémon, Builds, Planes de cría; lo de
  "también desde un build" solo sin planes); en las fichas, "6 de 649" sin
  "desliza para pasar"; en Tipos, la ayuda de la rejilla en una línea.
- FASES Y POKÉDEX REGIONAL (suyo, 0.16.5: "¿«durante la aventura» y «tras la
  historia» son el mismo invertido?... ¿en qué se diferencia «en la Pokédex
  regional» de «durante la aventura»?... acláralos en la app"): cada Pokémon
  está en UNA fase, la primera en que se tiene (los de la aventura siguen ahí
  después, pero no salen en "Tras la historia"); la Pokédex regional dice de
  dónde es, no cuándo. Ni en Blanco ni en Perla sale nada de fuera antes de la
  Nacional (Bulbapedia, StrategyWiki). En los filtros (En el juego): textos de
  ayuda y, de Claude, la tabla "Cuándo y de dónde" (`PhaseTable`,
  `PhaseSplit`: fases × de la región / de fuera, con cuántos; tocar una
  casilla pone esos dos filtros, `toggleCell`) y cuándo acaba la historia
  (`GameJson.story`). En la ficha, a los de fuera de después: "no es de la
  Pokédex de Teselia...".
- AYUDANTE DE CRÍA (suyo, 0.17.0: "Un ayudante de construcción de Pokémon.
  Yo le paso exactamente el Pokémon que quiero, sus IV, si me conformo con
  algún valor o no... habilidades, naturalezas y movimientos. Y el juego tiene
  que ser capaz de calcular la vía más rápida posible para conseguirlo,
  teniendo en cuenta TODOS los factores... probabilidades de cada paso...
  tiempos de acciones... el orden... Pokémon intermedios... algún objeto o
  Pokémon de apoyo acorta tiempos. Además, debo poder decirle mis avances...
  Cúrratelo"): Partida → "Criar" (`GameTab.PLANS`), planes guardados
  (`BreedPlanSpec`, `StateCodec.encodePlans`) y su página (`plan/{id}`,
  `ui/game/PlanScreen.kt`). Lo que quieres (`BreedTarget`): Pokémon, sexo,
  naturalezas que valen (varias), habilidad, IV por stat como rango (`IvRange`:
  de y a, desde la 0.21.0; antes, botones —, 31, ≥30, ≥25, ≥20, 0) y movimientos. Lo que tienes: medallas, objetos
  (Piedra Eterna y recios, por juego: `breedItems`) y Tus Pokémon (con sexo,
  "IV de verdad" y "de otro entrenador": campos nuevos de `Build`, tarjeta
  "Para criar" en su página). El plan (`model/BreedPlanner.kt`): pasos en
  orden con su tiempo esperado y probabilidades (dónde atrapar cada padre, con
  qué % y cuántos combates y bolas; Piedra Eterna de Roggenrola; Cuerpo Llama
  si compensa; el padre de los movimientos huevo y lo que tarda en
  aprenderlos), la cría de IVs RESUELTA (ver abajo) con qué crías quedarse y
  dónde poner la piedra y el recio, después (evolucionar, enseñar), otras
  formas, "lo que te cuesta cada cosa" y las suposiciones de tiempo
  (`BreedTimes`, editables). Avances: "Ya lo tengo" en cada paso apunta lo
  conseguido en Tus Pokémon y el plan se rehace; si ya tienes uno que cumple,
  "¡Ya lo tienes!". De Claude: atraparlo tal cual como otra forma; "Para
  criar"; Gran Encanto/Sincronía delante; esperar a más medallas solo si
  ahorra más de la mitad; "Plan para conseguirlo" desde un build.
  APUNTAR LO QUE TIENES (suyo, 0.17.1: "marco que ya tengo un Litwick, pero no
  me sale el check... ¿cómo marco que ya tengo un Pokémon con un movimiento
  huevo?"): el cuadro "Apuntar uno tuyo" (`AddMineForm`, aparte para las
  capturas) pide la habilidad (desde "Ya lo tengo", ya puesta la que hacía
  falta: `PlanStep.ability`) y los movimientos huevo del plan que sabe (las
  crías del plan, ya marcados). Una habilidad sin decir NO es la primera de
  la especie: es desconocida (salvo si solo puede tener una), y no cuenta
  para Cuerpo Llama, Sincronía, Gran Encanto ni la que pides; en la página
  de uno tuyo, entonces, ninguna marcada. Lo tuyo que el plan usa sale con
  ✓ (los padres, el de Cuerpo Llama y la Piedra Eterna). Los demás
  movimientos, en su página (Ataques); un padre de movimientos huevo tiene
  que estar apuntado como macho.
  MÁS LISTO CON LO TUYO (suyo, 0.18.1: "si le marco que tengo un Pokémon ya
  con el movimiento huevo aprendido, tiene que eliminarme de los pasos todo
  el tema del otro Pokémon para el movimiento"; "que no me diga de pillar un
  Tympole si ya le estoy diciendo que tengo un Seismitoad, a no ser que se
  requiera el Tympole para un movimiento de nivel... quiero que sea realmente
  más inteligente"): lo que faltaba era casi siempre el SEXO (sin él, uno
  tuyo no contaba y solo salía una nota abajo). Ahora `BreedPlan.asks`
  (`PlanAsk`, `askMissing`): "¿Tu Seismitoad es macho o hembra?" con lo que
  cambia, arriba del plan ("Para contar con lo tuyo", `AsksCard`), y un toque
  lo apunta en Tus Pokémon (`vm.updateBuild`) y el plan se rehace; igual la
  habilidad de uno que puede tener Cuerpo Llama o Sincronía (con la
  naturaleza buena). De Claude: un macho tuyo que puede APRENDER el
  movimiento huevo (nivel, MT, tutor: `fatherHow` de su especie) es el padre
  con un paso "Enséñale..." y "Ya lo sabe" (`teachOwnedFather`,
  `PlanStep.buildId/moves`); una hembra tuya que lo sabe no lo pasa (Gen 4-5:
  solo el padre; se dice en el paso del padre y en el formulario); el papel
  en los pasos de lo que se atrapa ("Es la madre: tu Seismitoad es macho");
  "Lo tuyo que no usa el plan" (`BreedPlan.unused`, `explainUnused`: con
  cuánto tardarías con él y por qué: "no es Mansa", "no sé sus IV", "no sabe
  Bomba Fango y no lo puede aprender"); "ya lo tienes" ya no vale si un
  movimiento que pides solo lo aprende una etapa anterior (`stillLearnable`:
  Infierno lo aprende Lampent y no Chandelure), y se dice. OBJETOS RECIOS
  (suyo, 0.18.1: "no me dice de poner un objeto recio a uno... cuando este no
  requiere de otro objeto y sí tiene un IV que quiero"): sin saberlo todo
  (IV o naturaleza de alguno), el recio no salía; ahora `chooseItems`: el
  cálculo si se saben los IV de los dos; si no (suyo, 0.18.2, con una cría
  hembra Mansa con AtE 31 y un padre Mansa: "me dice que ponga la Piedra
  Eterna a la hembra, cuando lo ideal sería el objeto recio a la hembra que
  aporta los IV y la Piedra Eterna al padre, así los dos pueden aportar...
  hay que pulir muchísimo más la inteligencia"), `evaluateItems` prueba cada
  reparto (piedra en quien seguro tiene la naturaleza; recio en quien puede
  tener bueno el stat) y se queda el que menos tarda DE MEDIA sobre lo que no
  se sabe (`IvSolver.valueWith`); con demasiado sin saber, las reglas. Si la
  piedra no rinde ahora, se dice para cuándo. Solo uno (Bulbapedia: con dos, vale uno al
  azar). Sin ninguno de lo que pides: "16 PB en el Metro Batalla" (Serebii).
  LA FICHA DE LA CRÍA (suyo, 0.18.1: "es una parrafada difícil de ver,
  entender y leer. Yo pondría las dos fichas de los dos Pokémon a criar, que
  se vea bien qué es importante de cada uno, qué aporta cada lado, su objeto"):
  `BreedDetail.parents` (`BreedParent`, `parentCard`) y `BreedBody`: los dos
  lado a lado (papel, tuyo o por conseguir, naturaleza ✓, sus IV de lo que
  pides resaltados si valen y "?" si no se saben, "Lleva:" y para qué, lo que
  aporta: los movimientos huevo), las cifras de los huevos (%, pasos, tiempo),
  las notas (dónde va la piedra si aún no se sabe, qué falta saber) y qué
  crías quedarse.
  CRÍA NUEVA (suyo, 0.18.2: "Añade botón de «cría nueva» y que me diga si
  descartarla o no. Si la descarto, que no me la meta en «Mis Pokémon""):
  en el paso de la cría, "Cría nueva" (`NewChildDialog`, el formulario
  aparte en `NewChildForm` para las capturas): sexo, naturaleza (si pides),
  habilidad (si pides) y, por stat que pides, "? / Vale / No vale"; debajo,
  lo que dice el plan al momento (`BreedPlan.judge`: `ChildJudge`, el
  `Judge` del planner con los padres de la mejor forma y su cálculo):
  "¡Es la buena!", "Quédatela en lugar de la madre (tu Palpitoad)" (con lo
  que queda antes y después), "Descártala" o, con "?", "Mira su PS (≥ 30)"
  y qué hacer en cada caso ("Si vale AtE: quédatela...; si no:
  descártala"). Lo que no se sabe de los padres se promedia
  (`IvSolver.actionValues`). "Descartar" no apunta nada; "Quedármela"
  la pone en Tus Pokémon (`vm.addChild`) con lo marcado como lo que se sabe
  de sus IV (`Build.ivLow/ivHigh`: "vale" es el rango que pides; "no vale",
  lo de fuera; en el plan, `OwnedMon.ivRanges` → probabilidad de que valga
  cada stat, `goodProbs`, `Parent.probs`) y, si sustituye a uno tuyo y lo
  pides, ese sale de Tus Pokémon. En su página ("Para criar"), "De cuando
  nació: PS ≥ 30 · Df 31". Y en "Apuntar uno tuyo", los IV que no sabes se
  dejan en "?" (`OptionalNumberField`; antes había que poner un número y él
  ponía 0): se guardan como lo que se sabe (`ivLow/ivHigh`).
  LA CRÍA DE IVs (`model/IvBreeder.kt`): proceso de decisión de Markov
  resuelto exacto: estado = qué stats valen en cada padre (bits) + naturaleza
  buena de cada uno (con piedra) + si cada padre ya es una cría (capas: la
  probabilidad de huevo cambia); v = c + Σ w·min(v, b) por estado, de mejor a
  peor (Gauss-Seidel), y simulación de la política para la mitad y los 9 de
  cada 10. Comprobado a mano (un stat, la piedra) y contra la simulación
  (`IvBreederTest`). Conclusión que importa: en Blanco, 6×31 es imposible
  en la práctica (con padres perfectos, 1 de 32 768 huevos).
  QUÉ BUSCAR AL ATRAPAR (suyo, 0.19.2: "me dice capturar un Ferroseed, pero
  no me dice que deba tener buenos IV o naturaleza... como mínimo el primer
  Ferroseed debería tener alguno de los IV que quiero... que fuera más
  concreto con lo que buscamos"): cada padre salvaje (`Parent.wild`: `Wild`,
  lo que cuesta cada uno que se atrapa) se escoge con una regla de PARADA
  ÓPTIMA (`stop`): con lo que tarda la cría desde cada estado (máscara de
  IV buenos × naturaleza buena, del `IvSolver`), se queda con los que menos
  dejan, tantos como compense (cada uno que se suelta cuesta otra captura y
  mirarle los IV si su naturaleza no lo decide ya). Las dos reglas de una
  pareja, una contando con la otra (`select`, se repite 3 veces; no depende
  de lo que salga en el otro: al apuntarlo en Tus Pokémon se rehace). El
  padre escogido lleva su `dist` (lo que se sabe de él: manda en el cálculo,
  el juez de las crías, los objetos y la simulación: `states`). El paso
  lleva `PlanStep.look` (`StepLook`, el recuadro de la página: "Quédatela si
  cumple una:" con fichas —"Naturaleza Plácida", "PS 31"—, cuántos cumplen y
  cuánto se atrapa, lo que se ahorra, "cuando apuntes X, se ajusta"). Si
  ahorra menos de 5 min o del 3 %, "Vale la primera que salga" y dice lo que
  ahorraría escoger ("Quedarte solo una con PS 31, Df 31 o DfE 31 ahorraría ≈
  4 min: no compensa atrapar tantos"). La conclusión, para él: con tres IV y
  naturaleza, buscar un Ferroseed bueno casi no ahorra; con solo Df 31,
  escoger un Sunkern con Df 31 (1 de cada 32) ahorra una hora. Uno tuyo que
  cuesta casi lo mismo (5 min o el 3 %) se usa antes que atrapar otro; si no,
  "Lo tuyo que no usa el plan" dice qué le falta ("no tiene ninguno de los IV
  que pides"). Sincronía va como otra forma de atrapar (la mitad salen con la
  naturaleza); ya no hay formas "con la naturaleza buena" aparte.
  EL PADRE DE LA FICHA Y EL DEL PLAN (suyo, 0.19.2: "la app me dice que
  Drenadoras lo aprende con un Cottonee, pero la sección de crianza me dice
  que con Sunkern... ¿qué pasa?"): la ficha dice el que ANTES se tiene; el
  plan, el que MENOS TARDA con tus medallas. Ahora se dice en los dos: la
  ficha (`MonRoute.fathers`, "También lo saben:" con su cuándo; y que el plan
  elige el que menos tarda) y el paso del padre (`whyFather`: por qué él, los
  siguientes con lo que tardarías de más, y por qué no el de la ficha). Y era
  un fallo: el Cottonee de Blanco solo llega del intercambio de Ciudad
  Esmalte, HEMBRA (`Breeding.onlySex`, ver "Los datos"): de padre, solo
  criando un macho. Al atrapar un padre, si a su nivel ya sabe el movimiento
  (`WildMoves`: los cuatro últimos de su nivel) no hace falta nada ("Atrápalo
  de nivel 39 o menos": el Stunfisk que él atrapó con Bomba Fango); si no, el
  Recordador de Movimientos (Ciudad Loza / Ciudad Pradera) con una Escama
  Corazón (en "Lo que tienes"; sin ella, 20 min de conseguirla). Arreglado de
  paso: con Ditto, el macho tiene que ser de la familia (salía "un Ditto +
  un Sunkern" para criar Ferroseed).
  LO TUYO QUE SABE EL MOVIMIENTO HUEVO, EN EL PASO (suyo, 0.19.3: "le tengo
  puesto que tengo un Ferroseed con Drenadoras, y me sigue diciendo que
  capture un Sunkern con Drenadoras. Algo está mal"): no estaba mal (si es
  hembra no lo pasa: Gen 5, solo el padre; sin sexo apuntado, el plan no
  cuenta con él), pero el porqué quedaba escondido (una línea al final del
  paso, o la pregunta arriba del plan). Ahora va ARRIBA del paso del padre,
  resaltado (`PlanStep.alert`, `StepAlert`): la hembra, por qué no vale y
  que los machos que nazcan ya lo sabrán; sin sexo, "¿Tu Ferroseed es
  macho?" con Macho/Hembra en el mismo paso (`PlanStep.ask`): un toque y el
  plan se rehace (macho: el paso desaparece).
  QUÉ CRÍAS TE SIRVEN Y LO QUE VES AL NACER (suyo, 0.20.0: "no sé qué es lo
  que espera la app. Me gustaría que al menos me diera todo lo que puede salir
  que nos sirva... darme los stats a nivel 1 que me puedan descartar o no, que
  deba subirlo de nivel para comprobar sus stats, o si mandarla al juez"; a
  media ronda: "poder simplemente poner los stats, naturaleza y sexo y la app
  ya me diga si debo investigar más" y "que contemple cuántos caramelos raros
  tengo, para poder hacer soft reset"). En el paso de la cría, "Qué crías te
  sirven" (`BreedDetail.useful`, `UsefulChild`; `Judge.useful`): cada cría
  posible (sexo × naturaleza buena × qué stats valen) con su probabilidad por
  huevo (`IvSolver.maskChance`, `genderChance`; los objetos del paso:
  `Planner.choices`; de media sobre lo que no se sabe de los padres,
  `usefulNote`) y qué hacer con ella (`Judge.best`): "¡La buena!", "Hembra, en
  lugar de la madre" con lo mínimo en fichas ("Df 31" o "Plácida"), "Las
  demás: descártalas"; cada una "6,3 % · 1 de cada 16". Debajo, "Para
  descartar nada más nacer" (`atBirth`): la característica (solo pueden tener
  un 31 las de resto 1) y los stats a nivel 1 que descartan (con la naturaleza
  que pides, si es una). "Cría nueva" (`NewChildForm`): arriba "Te sirve si
  es"; sexo, naturaleza (siempre: con ella se leen los stats), habilidad; "Sus
  stats" (nivel, de primeras 1, y el valor de cada stat que pides), la
  característica (`CharacteristicPicker`: las 30, por stat, con sus IV) y, en
  Blanco, lo que dice el juez (`JudgeInput`: a quién nombra, «bueno» 0-15 /
  «bastante bueno» 16-25 / «fantástico» 26-30 / «inmejorable» 31 y el
  potencial, la suma). El plan lo deduce (`model/IvDeduce.kt`, `ChildSeen`,
  `Characteristic`, `JudgeSaid`): los IV posibles de cada stat (`possible`:
  fórmula de `StatCalc` sin EVs; la característica = el IV más alto y su resto
  mod 5; el juez = los que empatan en lo más alto, su tramo y la suma), y por
  stat "Vale"/"No vale" solo (`ReadChip`, `StatRead`) o "?" con qué mirar ("Su
  Df a nivel 1: con 6, no vale"). Lo que falta, en "Cómo saberlo"
  (`ChildVerdict.checks`): la característica; el juez de la Estación Engranaje
  (`judgeTells`: si lo diría seguro, con qué palabras); subirla de nivel sin
  combatir (`levelToTell`, `tellsAt`: a qué nivel se lee cada stat y con qué
  valor vale; Caramelos Raros o pasos de guardería, `IvDeduce.experience`).
  Con los Caramelos Raros que tienes (`vm.rareCandies`, por juego, en "Lo que
  tienes" y en el cuadro: `CandiesRow`): guardar, subirla, mirar y reiniciar
  sin guardar (L + R + Start + Select), a qué nivel llegas, qué se ve ahí y lo
  que falta; si llegas a todo, va lo primero. Lo que no cuadra: "Algo no
  cuadra". Al quedártela, lo que dicen sus stats (de cuánto a cuánto) va a sus
  IV en Tus Pokémon (`childRanges` con `reads`). Ferroseed Plácida, por
  ejemplo: Df 31 se ve a nivel 8 (24 o más), PS a nivel 11 (34), DfE a 34 (74).
  LO QUE CUESTA MIRAR CADA IV Y LA RECETA (suyo, 0.21.0: "si le pongo un IV a
  0 como requisito entre varios IV, que sea capaz de concluir que es el último
  IV que se le debe añadir a la receta, ya que tener un IV fuera de 31
  dificulta su detección. Los de 31 te los dice el juez, pero los otros no.
  Entiendo que conseguir varios IVs se trata de ir metiendo esos IVs en los 2
  padres, y objeto recio al nuevo IV a meter, y esperar que salga uno con
  todos del sexo opuesto... hasta 3 (los máximos heredables)... Quiero que
  esté todo contemplado. Y sea más claro en cómo se hará"). En el cálculo
  (`IvProblem.judgeMask`, `levelSeconds`, `levelCost`; `IvSolver.toCheck`,
  `certainMask`, `checkCost`): los stats que dice el juez (los de 31, en
  Blanco tras los créditos: `judgeNow`, `judgeReads`) se miran de una vez
  (`checkSeconds`); los demás, subiendo la cría al nivel al que se leen
  (`levelRead`: con tus Caramelos Raros, guardar y reiniciar, `candySeconds`;
  sin bastantes, la guardería) y SOLO si, con lo que dijo el juez, aún puede
  servir (dentro del punto fijo: depende de lo que queda por delante); lo que
  pasa seguro con un recio (de quien lo tiene bueno) no se mira. Así el
  cálculo pone el recio en el IV que cuesta mirar o lo deja para cuando lo
  demás ya está. Los Caramelos Raros entran en el plan (`PlanInput.candies`).
  "Cómo se hará, fase a fase" (`RecipeCard`, `BreedDetail.recipe`,
  `RecipeStage`, `RecipeParent`; `Judge.recipe`): desde lo más probable de
  cada padre, cada fase con los dos padres en fichas, lo que llevan (los
  objetos mejores en ese estado), cuántos huevos y cuánto, lo más probable
  ("Una hembra Plácida con PS 31 → nueva madre (44 % de las veces)") y, al
  abrirla, qué crías sirven y cómo mirarlas (pasa seguro con el recio / con el
  juez / subiéndola a nivel N); se sigue lo más probable hasta la buena.
  Arriba, cómo se heredan los IV en el juego (`recipeIntro`: 3 de los padres,
  el recio fuerza uno, los otros al azar; con más de 3, los dos padres con
  todos; en Perla, el reparto de la Gen 4 y sin recios) y por qué el orden.
  LOS DE LA GUARDERÍA (suyo, 0.21.0, a media ronda: "tengo dos Ferroseed con
  DfE 31 en la guarde, el macho con Drenadoras... ha salido una cría con At 31
  y me dice que la tire si no tiene la Vel 0... ¿Ditto de Vel 0? No sé de
  dónde sacas eso"): era un fallo de verdad. El plan elegía la pareja más
  rápida (un Ditto con Vel 0 por atrapar) y «Cría nueva» juzgaba sus crías
  contra ESA pareja, no contra la suya. Ahora `BreedTarget.daycare` (los dos
  builds que tiene dejados; "En la guardería ahora" en «Lo que tienes»): el
  plan cría con ellos (`daycarePair`, sobre `keep`), juzga contra ellos, y si
  otra pareja es más rápida lo dice en una nota ("con X tardarías ≈ 1 h
  menos"); si no pueden criarlo, dice por qué. Al quedarse una cría en lugar
  de uno de la guardería, ocupa su sitio en la lista sola. El veredicto dice
  siempre contra qué pareja (`ChildVerdict.against`: "Con los de la
  guardería: ..." / "Con la pareja del plan: ..."). En la receta, lo que no es
  tuyo lleva "(por conseguir)". De paso: "en lugar del padre" (no "de el").
  LO QUE TIENEN TODAS Y LA TABLA DE LAS QUE SIRVEN (suyo, 0.21.1: "¿por qué no
  me contempla un padre Grosero con DfE 31 y At 31? ¿O uno con PS y Df?... no me
  gusta esa forma de mostrar... algo más visual: se asume DfE porque la madre
  lleva el recio; con naturaleza favorable, las combinaciones que sirven, y luego
  sin naturaleza... y que muestre todas las opciones que mejoran de verdad"). No
  era un fallo del cálculo: con el Brazal Recio en su madre (At 31), TODAS las
  crías tienen At 31, así que un Grosero con At y DfE es lo mismo que su padre;
  y "PS · At" quería decir "con PS basta" (un macho con PS, o con Df, ya sirve).
  Ahora: lo que tienen todas (`SureIv`, `BreedDetail.usefulSure`,
  `RecipeStage.sure`, `Judge.sureMask`: el `certainMask` del recio en todos los
  estados posibles de los padres) va arriba en una línea ("✓ At 31: lo tienen
  todas... por eso no sale abajo ni cuenta como mejora") y sale de las filas; en
  lugar de cada padre, una tabla (`UsefulTable`): columnas = los stats que pides
  (sin el seguro), por naturaleza (`UsefulBlock`: la buena, "Otra naturaleza", o
  "Cualquier naturaleza" si da igual) una fila por combinación mínima, con su %;
  "Nada más: con eso basta"; "Basta con una fila; con más, también vale". Todas
  las filas (antes, 4 y "u otras"). Comprobado en `whatServesWithThePowerItem`:
  cada combinación posible de cada sexo y naturaleza, la tabla dice lo mismo que
  «Cría nueva». De Claude: en «Cría nueva», el stat del recio se da por bueno
  sin marcarlo ("Seguro con el Brazal Recio de la madre"); al descartar una que
  no aporta, el porqué ("Lo que tiene (Grosera y DfE 31) ya lo tiene el padre
  (tu Ferroseed). Su At 31 no cuenta: lo tienen todas las crías, por el Brazal
  Recio..."; "que además es Grosera" si ella no lo es); lo mismo en cada fase
  de la receta.
  LO QUE CASI NO CAMBIA NADA (suyo, 0.21.2, con un Grosero nuevo con At y Df y
  la Banda Recia en la madre: "¿por qué me dice que es buena una hembra con DfE
  y Df? ¿No sería lo mismo que lo que tengo ahora, pero intercambiando ataque por
  defensa?"). Tenía razón en la práctica: el cálculo veía 1 min de 43 h (4 con
  Grosera), por tener el Brazal Recio para el At y nada para el Df. Ahora una
  cría solo se queda si compensa de verdad (`IvSolver.worth`: ahorra al menos
  el 0,5 % de lo que queda y no menos de 1 min; `MIN_GAIN_SHARE`,
  `MIN_GAIN_SECONDS`): en `decide` (receta, reglas), en el juez de las crías
  (`Judge.best(strict)`) y en la tabla; el valor exacto y la simulación siguen
  con el mejor cambio aunque sea de poco (`decide(strict = false)`), así
  cuadran entre sí. Las que mejoran de poco salen en "Las demás: descártalas"
  con una nota (`UsefulChild.note`: cuántos huevos, "menos de ≈ 13 min de ≈ 43
  h"). Al descartarla, el porqué (`nearlyWhy`, `swapText`): "En la madre (tu
  Ferroseed) cambiarías At 31 por Df 31: entre los dos padres seguiríais
  teniendo lo mismo (...), solo repartido de otra forma. Casi da igual:
  acabarías ≈ 1 min antes, de ≈ 43 h"; también cuando no gana nada ("Con ella
  no acabarías antes"); "Le sumaría Df 31, pero el padre ya lo tiene"; "Solo le
  daría la naturaleza Grosera, que así casi no cuenta".
  LO QUE SE GUARDA DE UNA CRÍA Y SUS IV DE UN VISTAZO (suyo, 0.21.3: "las
  crías que pongo en «Cría nueva», cuando se añaden a mis Pokémon, no se les
  pasa bien toda la info, los IV, márgenes... quiero algo muy visual que me
  diga los IV que tiene a 31 y la naturaleza desde la ficha, sin tener que
  entrar"). Lo que fallaba: solo se guardaban los stats que pide el plan, a
  nivel 5, y en su página, Stats enseñaba IV 31 de relleno (y "Sus IV son los
  de verdad" los tomaba como buenos). Ahora el juez da `ChildVerdict.ivRanges`
  (`Judge.ivRanges`: los seis, con lo que dicen sus stats, la característica y
  el juez, lo marcado y el del recio) y se guarda eso (`Build.childIvs`: los
  exactos como sus IV; los seis exactos, de verdad), a nivel 1. «Cría nueva»
  enseña "Si te la quedas, se apunta así" con las mismas casillas. Las
  casillas (`ui/game/IvBits.kt`: `IvCells`, `IvChip`, `NatureChip`;
  `Build.ivKnowledge`, `Build.ivText`): una por stat, los 31 llenos de color
  (verde), tramos en gris ("≤ 17", "12-30"), "?" si nada; lo que sube y baja
  la naturaleza en la cabecera (rojo +, azul −). En Tus Pokémon, en cada fila
  (con la naturaleza en una ficha; los EVs, solo si los entrena); en su
  página, en Para criar ("De cuando nació") y en Stats (en lugar de los 31;
  "Poner los de verdad" pasa los exactos). Lo prueba `whatIsSavedOfAChild`.
  LOS IV COMO RANGO (suyo, 0.21.0, a media ronda: "en los IV que quiero,
  dame un rango, o sea que ponga yo el rango más que ir poniendo botones"):
  en «Lo que quieres», cada stat con "de" y "a" (`IvRow`: dos
  `OptionalNumberField`, 0-31 es da igual), la barra de 0 a 31 con lo que
  vale y "7 de 32"; hasta que cuadran (de ≤ a), no cambia el plan.
  EL LISTÓN, CONTADO DE VERDAD (suyo, 0.21.4, con su Grosera At/Df/DfE 31 y
  un Sunkern Vel 0 con la Franja Recia: "para mejorar el macho (el Sunkern) me
  pide unas barbaridades... con que salga con un IV a 31 de la madre, la Vel
  del recio y sea macho Grosero ya sería suficiente"). Tenía razón: el listón
  de la 0.21.2 se aplicaba DESPUÉS, contra un valor que contaba con cambios de
  poco que luego no se hacían (con el Sunkern, el cálculo se cambiaba por el
  primer macho Ferroseed; así cada uno ahorraba "solo 5 min" y la tabla
  pedía tres 31). Ahora la política se calcula YA con el listón
  (`IvSolver.pen`: cada cambio cuenta además lo mínimo que tiene que ahorrar;
  `Layer.v`, lo que decide) y lo que se tarda de verdad siguiendo esa
  política aparte (`evaluate`, `evalReal`, `Layer.r`; `value` y
  `actionValue` dan esto, `real = false` lo otro; `worth(stay, v)` es
  `pen(v) < stay` con lo que decide; `Judge.best` decide con uno y dice el
  otro; la simulación sigue la misma política y cuadra). Con esto, en su
  caso: macho Plácido/Grosero con PS o con Df ya sirve; con At no (la madre
  lo tiene y el Brazal Recio lo puede asegurar; el Df no tiene recio). De
  Claude: "Con dos Ferroseed los huevos salen al 50 % (ahora, al 20 %)"
  (`Judge.eggRateNote`) en la fila y al quedárselo; "(≈ N menos)"; "al padre"
  (no "a el": `toWho`). Lo prueba `theSunkernIsABridge`. (Cambiado en la
  0.21.5: el listón ya no se suma a lo que queda; ver "LO QUE DE VERDAD AHORRA
  CADA CRÍA".)
  PEDIR MENOS NUNCA TARDA MÁS (suyo, 0.21.4: "si le bajo los requisitos de
  31 de defensa especial a 30-31, me dice que tardo como 3 veces más...
  como muchísimo puedo quedarme igual"): en Blanco tras los créditos, por cada
  stat pedido con el 31 y algo más que el juez no dice (`narrowable`), se
  prueba también a ir solo a por el 31 (`narrowed`; todos juntos y, si son
  varios, cada uno) y se queda lo que menos tarda (si ahorra lo del listón).
  Si gana eso, arriba del paso de la cría (`alert`): "El plan va solo a por
  DfE 31 (pides DfE ≥ 30): los 31 te los dice el juez... Así acabas ≈ 15 h
  antes (≈ 136 h; contando el 30, ≈ 151 h). Si una sale con todo lo demás y
  el juez no nombra su DfE, súbela a nivel 50 antes de soltarla" (`levelFor`).
  El plan devuelve la petición suya (`target`). Lo prueba `askingLessIsNeverSlower`.
  Con el Metro Batalla (abajo) casi nunca hace falta: el 30 se ve allí.
  EL METRO BATALLA, A NIVEL 50 (suyo, 0.21.4: "puedo ver los stats de un
  Pokémon a nivel 50 usando el metro batalla de truco"): otra forma de mirar
  una cría (`subwayNow`: Blanco, desde Ciudad Mayólica, 3 medallas;
  `subwayTells`: si a nivel 50 se ve el stat; `BreedTimes.subwaySeconds`, 120
  s de primeras, "Mirarla en el Metro Batalla" en Lo que tardas;
  `LevelRead.subway`): `levelRead` lo elige si cuesta menos que subirla. En
  la receta ("DfE: llevándola al Metro Batalla, donde está a nivel 50"), en
  «Cría nueva» (`subwayCheck`: "Llévala al Metro Batalla (Ciudad Mayólica),
  donde está a nivel 50, y mira sus stats: con DfE 116 o más, vale"; delante
  si ve todo lo que falta; si el juez mira los 31 y él el resto, seguidos:
  "Su DfE, en el Metro Batalla...: con 116 o más, vale") y en la nota de ir solo a por el 31 (si es lo que
  menos cuesta). A nivel 50 un 30 y un 31 dan el mismo stat (y un 0 y un 1),
  salvo que los EVs de ese stat entre 4 den impar (252, 4): ahí el 31 da 1
  punto más. Por eso un 31 o un 0 exactos no se ven allí, y "≥ 30" sí. Con
  su Ferrothorn: DfE ≥ 30 ≈ 89 h (DfE 31, ≈ 136 h); Vel 0-1 ≈ 88 h; todo ≥ 30
  y Vel 0-1, ≈ 48 h.
  LO QUE DE VERDAD AHORRA CADA CRÍA (suyo, 0.21.5, con su guardería: madre
  "speed 2" Grosera Df 31 · DfE 30 · Vel 2 con la Piedra Eterna, padre Alocado
  At/Df/DfE 31 con el Brazal Recio: "¿cómo es que una hembra con ataque,
  defensa y velocidad sería una mejora?... ¿al padre le basta con ataque y
  PS?... uno igual que el actual pero Grosero no me lo cuenta como mejor... ¿tan
  difícil es hacer este sistema bien? son deterministas"; y "muéstrame
  también el IV que se saca con objeto recio, aunque esté siempre"). Tenía
  razón en lo de fondo: el listón de la 0.21.4 (sumado a lo que queda en cada
  paso) se acumulaba y hacía parecer más corto un camino con menos cambios por
  delante; la hembra At/Df/Vel ahorraba de verdad ≈ 10 min y salía como
  mejora. Ahora (`IvSolver.solve`): la política se guarda por cría
  (`Layer.act`: sexo × naturaleza × máscara → dejar / en lugar de F / de M;
  también las que en ese estado no pueden salir, porque el juez de las crías
  la consulta con otros objetos o padres a medias), y `Layer.v` es SIEMPRE lo
  que de verdad se tarda siguiéndola (ya no hay `pen` acumulado ni `Layer.r`
  aparte). Tres partes: (1) `evalState` con greedy: de la cría que menos deja a
  la que más, se queda si deja menos que lo de ahora con las ya elegidas (las
  que son MEJORES EN TODO, `dominates`: lo que tienen entre los dos y lo que
  tienen los dos, igual o más, naturaleza incluida, y huevos igual o más a
  menudo, sin listón; las que cambian unas cosas por otras, con el listón,
  `decisionValue`), [GREEDY_SWEEPS] vueltas; (2) con la política fija, lo que
  se tarda (`evaluate`) y mejorarla paso a paso (`improve`: los objetos de
  cada estado, añadir lo que ahorra, quitar lo que ya no) hasta que no cambia;
  (3) `dropHarmful`: fuera todo cambio que, con lo de verdad, no acaba antes.
  Lo de subir de nivel una cría, también de la política (si con lo que no se
  ve se quedaría). Así cuadran la cifra, lo que se hace, la receta y la
  simulación (antes la receta repetía la misma fase). Ojo con el redondeo: con
  nada que acabe (peso 1 + 1e-15), "sin acabar" (MAX), no dividir. Con lo
  suyo (≈ 50 h): la hembra At/Df/Vel, descártala (≈ 10 min: "solo repartido
  de otra forma"); con también la DfE, ≈ 1 h; un macho con PS (y el At del
  recio), ≈ 25 min con cualquier naturaleza (trae el PS que no tiene nadie; Df
  y DfE los sigue teniendo la madre); uno igual que el padre pero Grosero, sí
  (mejor en todo), aunque solo ahorra ≈ 3 min (la piedra ya está en la madre).
  Y el Sunkern: un macho Ferroseed con solo At y la Vel del recio ya vale (como
  él decía). En la tabla (`UsefulTable`): la columna del stat del recio, con
  "✓31" recuadrado en todas las filas (`UsefulColumn.sure`; "Con ✓, lo tienen
  todas") y bajo cada fila por qué (`UsefulBlock.whys`, `rowWhy`: "Trae PS 31,
  que no tiene ninguno · Df 31 y DfE ≥ 30, los sigue teniendo la madre · ≈ 25
  min menos"). De Claude: lo que ahorra, de 5 en 5 min desde 10 min
  (`fmtSaving`: 23 y 24 min eran lo mismo) y lo que queda en horas con un
  decimal (`fmtHours`: "de ≈ 50,3 h a ≈ 49,9 h", no "2 días a 2 días"), y
  todo lo que tarda, en horas hasta 100 h (`fmtSeconds`). Lo prueba
  `whatReallyServesInHisDaycare`.
  LO QUE TARDA EL CÁLCULO (suyo, 0.21.6, con su Ferrothorn: PS 31, At/Df/DfE
  29-31, Vel 0-2, Plácida/Grosera: "lleva 10 minutos calculando... a veces
  sale primero un número de horas, pero sigue calculando, y luego reactualiza...
  no hace falta que recalcule cada vez que entro en la sección. Si todo sigue
  igual, que mantenga los cálculos"). Lo que pasaba: (1) con tres stats
  "29-31" son cinco planes (el suyo y cuatro yendo a por el 31: "PEDIR MENOS
  NUNCA TARDA MÁS") más el que gana, entero: 54 capas, 84 s en el ordenador;
  (2) cada número que escribía ("2" antes de "29") lanzaba otro cálculo y el
  viejo no se paraba (`mapLatest` esperaba a que acabara); (3) al entrar se
  calculaba antes de tener lo que aprende cada uno (`gameMoves`) y luego otra
  vez: el primer número no era el bueno; (4) al salir más de 5 s, se perdía.
  Ahora: en el cálculo (`IvSolver`), lo de cada cría que no depende de los
  objetos se hace una vez por estado (`prepare`, `prepareFixed`), 6 vueltas
  de elegir (`GREEDY_SWEEPS`, antes 15: la mejora de después llega a lo mismo
  o mejor), las que están en el límite no entran y salen en cada vuelta
  (entrar pide `SAME`; salir, no ahorrar nada), entre vuelta y vuelta menos
  precisión (la última, precisa), sin crear objetos en cada cuenta
  (`levelCosts`, `distFast`, `Layer.eggCost`, `optionsOf`); el plan y sus
  variantes, cada uno en su hilo (`runAll`, los núcleos menos uno), y la que
  gana reaprovecha sus cálculos (`Planner.solvers`). Con su plan: 84 s → 17 s
  en un hilo (≈ 5 s con cinco); el resultado, el mismo (≈ 30,3 h). En la app
  (`DexViewModel.planResult`): espera a tener los datos (`PlanReq.Loading`),
  lo que no cambia nada del plan no lo rehace (`PlanKey`, `distinctUntilChanged`:
  tocar los EVs de un build, otro plan), un cambio tuyo espera 700 ms a que
  acabes de escribir, el cálculo viejo se para en cuanto cambias algo
  (`PlanInput.cancelled`, `copyWith`: `IvSolver` lanza
  `CancellationException`; lo prueba `aPlanNoLongerNeededStops`) y los últimos
  3 planes se guardan (`planCache`: volver a uno sin cambiar nada, al momento;
  pocos, porque cada uno guarda su cálculo para «Cría nueva»). Mientras
  recalcula (`PlanHeader`): "Recalculando con lo que has cambiado… 12 s", el
  número de antes en gris ("de media, antes del cambio") y lo de debajo
  también (captura 209). No se guarda entre arranques de la app (si Android la
  cierra, se calcula otra vez).
  LO QUE SOLO SE CONSIGUE UNA VEZ (suyo, 0.21.7: "quiero criar a Volcarona, y
  la app me dice que no encuentra cómo conseguir los padres... ¿no te dan un
  Volcarona a nivel alto, y su larva en un huevo? ¿No puedo criar con eso? ¿O
  con un Ditto?"): los padres salían solo de las zonas (lo que se repite) y de
  Tus Pokémon; Larvesta (huevo de regalo, Ruta 18) y Volcarona (Castillo
  Ancestral, Nv. 70, tras la historia) no están en ninguna zona. Ahora, si de
  la familia no se atrapa ninguno, `oneOffParents` (`OneOffWay`: huevo de
  regalo, regalo, encuentro único, intercambio del juego, fósil; de
  `av.<juego>.how`, sin la ranura GBA): con su sitio, la nota de los datos,
  cuándo se llega, ≈ 3 min de ir (`ONE_OFF_TRIP`) y, el huevo, lo que tarda en
  nacer. El sexo: fijo (intercambio de sexo fijo, especies de un sexo), o del
  encuentro único escogido reiniciando (`RESET_SECONDS` por intento: "si no
  sale hembra, reinicia sin guardar... unas 2 veces"), o al azar (el huevo, el
  regalo, el fósil): con un Ditto vale lo que salga (`Parent.anySex`, del lado
  del sexo más probable: "el plan cuenta con que es macho (lo más probable);
  si sale hembra, apúntalo y se ajusta"; el encuentro único también, sin
  reiniciar); con otra pareja, solo si sale del
  que hace falta (`Parent.onlyIf`, va detrás: `Combo.conditional`), con un
  aviso arriba del paso ("Solo si sale hembra (50 % de las veces). Si sale
  macho, apúntalo...: el plan buscará otra pareja"). Lo mismo no hace de madre
  y de padre a la vez (`Parent.source`). Si ya tienes uno de esa especie, no se
  vuelve a pedir. Con lo suyo: "el Volcarona (Castillo Ancestral) + un Ditto"
  (≈ 6 h con Cuerpo Llama), luego el huevo de Larvesta + un Ditto (≈ 20 min
  más: nacer). De Claude: (1) EN PERLA, EL POKÉRADAR: tras la Nacional, las
  tablas que cambian con él cuentan para atrapar (`ZoneView.radar`, ", con el
  Pokéradar" en el paso); sin él no había ningún Ditto en Perla (nada sin sexo
  se podía criar: Bronzor...); (2) POR QUÉ NO HAY PADRES (`noParentsWhy`), en
  vez de "No encuentro...": la familia no está en el juego; solo en el Bosque
  Blanco (según quién viva), apariciones masivas, árboles de miel, la Zona
  Safari, el Jardín Trofeo (uno al día), las casillas de Feebas, la ranura GBA
  (y que el plan aún no cuenta con eso); solo en otra estación (Blanco: "solo
  sale en invierno (abril, agosto y diciembre), y este mes es otoño");
  o un bebé que solo se consigue una vez y no cría hasta evolucionar (Riolu,
  Munchlax). Siempre: "si tienes uno de su familia, apúntalo". Comprobado con
  todas las especies de Blanco y Perla: ya ningún "No encuentro". Y (3) EN EL
  CÁLCULO, al mirar las capturas: una cría IGUAL en todo al padre al que
  sustituye ya no cuenta como "mejor en todo" (`dominates` pide algo de
  verdad mejor; salía "Hembra, en lugar de la madre: nada más... ≈ 1 s menos"
  y la receta iba por ahí), y un cambio que cambia unas cosas por otras sale de
  la política si ya no pasa el listón (`improve` mira `decisionValue`: antes
  entraba cuando lo de ahora aún era más alto y se quedaba). En su guardería
  de `whatServesWithThePowerItem`, con otra naturaleza ya no sirve un macho con
  PS o Df y la Vel (≈ 8 min de ≈ 48,7 h, menos del listón). Lo prueban
  `aVolcaronaFromTheGiftEgg` y `dittoInPearlAndWhyThereAreNoParents`;
  capturas 210 y 211.
- MOVERSE (de Claude, 0.3.1): la barra de arriba de las secciones con
  buscador (Pokémon, Movimientos, Habilidades, Partida) se ve SIEMPRE (suyo,
  0.18.5: "la barra de arriba siempre es visible en los menús que esa barra
  tenga un buscador"; antes se escondía al bajar); la barra rápida de la derecha (sale al desplazarse) lleva a
  cualquier punto, con una bombolla de lo que se ordena; en la ficha se pasa
  al anterior/siguiente de la lista deslizando (con "N de M" arriba) y, al
  volver, la lista enseña y resalta el último que miraste. Las pantallas
  entran y salen con el eje horizontal de Material (y el gesto de atrás de
  Android). Dos toques rápidos nunca navegan dos veces (`isActive`).
- SECCIONES (abajo, barra propia de 64 dp, `SectionBar` en `AppNavHost`):
  Pokémon (la lista), Movimientos, Habilidades (0.5.0), Tipos (suyo, 0.4.0:
  "Calculadora de tipus. Hi hauran totes les ajudes pertinents als tipus") y
  Partida (0.16.0; antes Builds, 0.13.0: dentro, "Mis Pokémon | Zonas"). Las
  demás pantallas (fichas, filtros, columnas, la página de un build o de una
  zona y sus selectores) se abren encima, sin la barra. Herramientas nuevas: o
  una pestaña dentro de la suya (Tipos tendrá más; Partida también), o una
  sección nueva abajo (con 5 ya no caben más nombres: 6 no entran en 411 dp).
  Cada una con la misma barra de arriba (`SectionTopBar`, con ⚙ Ajustes: ver
  "LA BARRA DE ARRIBA Y EL BUSCADOR"); lo que se toca poco, a Ajustes.
- MOVIMIENTOS Y HABILIDADES (suyo, 0.5.0: "Vamos a añadir la totalidad de las
  habilidades (hasta gen 5), y la totalidad de los movimientos hasta gen 5
  también. Que tengan su propia página"): los 559 movimientos y las 164
  habilidades, por generación (ver "Los datos"). Movimientos: una tabla como
  la de los Pokémon (nombre fijo; tipo, categoría, potencia, precisión, PP,
  prioridad y MT del juego de referencia; ordenar tocando la cabecera;
  filtros de tipo, categoría y "solo MT/MO"). Su ficha (`move/{id}`, se pasa
  deslizando): números en grande, qué hace (descripción y características:
  contacto, sonido, golpes, absorbe, retroceso, a quién...), cambios entre
  generaciones (tabla, lo que cambia resaltado), MT/MO por juego y quién lo
  aprende (por nivel, MT/MO, huevo, tutor; "Ver en la lista" pone el filtro
  Aprende). Habilidades: lista con descripción y cuántos la tienen; su ficha
  (`ability/{id}`): qué hace, lo que cambia en la Gen 3-4 si es el contexto, y
  quién la tiene (normal / oculta). En la ficha del Pokémon, sus habilidades
  con lo que hacen (tocar abre su ficha) y sus movimientos (tabla corta por
  forma de aprender). En los filtros, "Movimientos → Aprende todos estos".
- FILTROS DE MOVIMIENTOS (suyo, 0.6.0: "Permíteme filtrar también la lista de
  movimientos... sé creativo con los filtros, p. ej. movimientos que pueden
  cambiar de potencia según ciertas circunstancias, y agrupar esas
  circunstancias para poder filtrar también. Filtrar por efectividad a tipo,
  PP, y filtros de accesibilidad igual que los Pokémon, solo después de
  historia, etc."): su pantalla (`moveFilters`, icono en la barra de la tabla)
  como la de los Pokémon, en secciones (`MoveFilterGroup`): En el juego
  (medallas, quitar post/intercambio/no está), Cómo se aprende (nivel, MT/MO,
  huevo, tutor), Tipo y categoría (rejilla con/sin), Eficacia contra uno o dos
  tipos (superefectivo, normal, poco eficaz, no le afecta; la tabla enseña
  entonces la columna "Efic."), Números (potencia, precisión, PP, prioridad,
  probabilidad del efecto; "no fallan nunca"), Potencia que cambia (16
  circunstancias en dos grupos: del usuario/rival y del combate; daño que no
  sale de la potencia; tipo que cambia), Efectos (estados, cambios de stats
  hacia dónde y cuáles, otros), Características (todas a la vez), habilidades
  que lo potencian (Experto, Puño Férreo, Audaz, Encadenado, Dicha), a quién
  va, y Generación. ATAQUES SIMPLES (suyo, 0.18.5: "un filtro de ataques
  simples, es decir, ataques sin efectos secundarios, y/o de potencia
  fija"): sección tras Tipo y categoría con "Solo el golpe" (`Move.onlyDamage`:
  hace daño y nada más; ni efecto, ni absorber, ni retroceso, ni cargar,
  descansar o debilitarse, ni lo que Showdown hace aparte: `SIDE_EFFECTS`,
  sacado de su código de las Gen 1-5 —robar o quitar objetos, romper
  pantallas, bloquearse, fallar si...—; la prioridad, los críticos y varios
  golpes sí) y "Potencia fija" (`Move.fixedPower`: sin nada que la cambie
  salvo lo de dónde está el rival —Terremoto y Surf sí—, ni de 2 a 5 golpes,
  ni daño fijo ni fulminantes); tachados, solo entre los que hacen daño; con
  cuántos hay. Los dos juntos: 78 en la Gen 5. Tachados (0.18.6), todos los
  demás, también los de estado (antes, solo de los que hacen daño: no daban
  el total). También en el selector de
  movimientos del build, donde todos los filtros pasan a con/sin ("Hacen
  daño", "Solo el golpe", "Potencia fija", "Sin intercambios").
  Dentro de una sección, lo marcado suma (o); entre
  secciones, todo (y); las características, todas. Los puestos, en fichas
  sobre la tabla. Con juego, la columna "Med." (medallas para tenerlo).
- LO APRENDE UN POKÉMON (suyo, 0.7.0: "déjame filtrar movimientos por
  aprendibles por un Pokémon, con filtros para cada forma: por nivel, por
  huevo, o lo que sea"): sección de los filtros de movimientos
  (`LearnerFilter`): se busca el Pokémon; "Lo aprende / No lo aprende" y, si lo
  aprende, cómo (con/sin, con cuántos de cada): nivel, MT/MO, huevo, tutor y
  "Antes de evolucionar" (de Claude, del banco: lo que solo aprenden sus
  preevoluciones). `Learning.waysOf`: los movimientos huevo de la especie de
  la que nace cuentan como suyos (Garchomp: los de Gible; también en su ficha
  y en el filtro "Aprende" de los Pokémon, que cuenta además lo de antes de
  evolucionar). En la ficha del Pokémon, "Filtrarlos" en sus movimientos abre
  la sección Movimientos con este filtro.
- CÓMO FUNCIONA CADA MOVIMIENTO (suyo, 0.8.0: "Tienes que mejorar las
  explicaciones de los movimientos... Mucho... Púas tiene muchísimos detalles
  de cómo funciona y no hay ni uno en la ficha. Quiero toda la información
  relacionada con su efecto en sus fichas"): en "Qué hace", bajo el texto del
  juego, "Cómo funciona · Gen N" con todo detalle (capas, fracciones,
  redondeos, quién se libra, qué lo quita, con qué falla...), y sus
  características. De Claude: la tarjeta "Conceptos" (los estados que causa o
  de los que depende y "Tocar el suelo", explicados para la generación:
  `MECHANICS`) y "En otras generaciones" (cómo funciona en las demás, por
  tramos). Ver "Los datos".
- FILTROS DE HABILIDADES (suyo, 0.8.0: "Añade filtro también como con los
  movimientos, para las habilidades"): icono en la barra de la lista de
  habilidades, pantalla `abilityFilters` como la de los movimientos, fichas de
  lo puesto sobre la lista (`model/AbilityQuery.kt`). Secciones: En el juego
  (medallas, "Se consigue en el juego", cuándo: lo antes que se consigue un
  Pokémon que la tenga como habilidad NORMAL; las ocultas no cuentan, en
  Blanco solo del Dream World o eventos; Modo Daruma, por su forma), Quién la
  tiene (como normal / oculta, de qué tipos, cuántos, de una sola familia),
  Qué hace (30 opciones curadas en tres grupos: qué hace, clima, cuándo
  actúa; al marcar, la lista de las que entran) y Generación.
- LA OCULTA EN EL FILTRO DE HABILIDADES DE LOS POKÉMON (suyo, 0.19.0, pedido
  mientras se hacía: "al seleccionar que aprenda una habilidad como filtro
  en pokémons, debo poder poner si permito o no oculta o solo oculta"):
  bajo "Con alguna de estas", "La oculta": Normal u oculta / Solo normal /
  Solo oculta (`Query.abilityWay`, `AbilityWay`). Vale para las pedidas y
  las tachadas (con las mismas: un filtro y su contrario siguen dando el
  total). Solo en la Gen 5 (antes no hay ocultas: ni sale ni filtra); su
  ficha, solo con alguna habilidad elegida. En Blanco, la nota de que la
  oculta solo llega del Dream World o de eventos.
- CÓMO FUNCIONA CADA HABILIDAD (suyo, 0.15.0: "A las habilidades les pasa lo
  mismo que les pasaba a la descripción del efecto de los movimientos. Es muy
  escueto y falta información. Asegúrate que todos los números salen... Todo
  lo que hacen realmente"): en su ficha (`ability/{id}`), bajo el texto del
  juego, "Cómo funciona · Gen N" con todo detalle (ver "Los datos"),
  ordenado y con enlaces como el de los movimientos (`HowText`/`HowView`;
  tocar un movimiento o habilidad nombrados abre su ficha). De Claude: "Fuera
  de combate" (lo que hace con los salvajes, al criar, al acabar el combate:
  Sincronía 50 %, Recogida 10 %, Recogemiel 5-50 %...; en la Gen 3, casi todo
  solo en Esmeralda), "Conceptos" (los estados que causa o de los que libra,
  tocar el suelo) y "En otras generaciones" (por tramos). En la ficha del
  Pokémon, cada habilidad con su "Cómo funciona" de la generación (4 líneas;
  tocar abre la ficha entera).
- PARTIDA (0.16.0): la sección de tu partida, con dos pestañas (`GameTab`,
  se guarda): MIS POKÉMON y ZONAS. De Claude: juntar ahí los builds (un
  "mío" es un build con `mine`: la misma página) y las zonas, para no pasar de
  5 secciones.
  - MIS POKÉMON Y CONTADOR DE EVs (suyo, 0.16.0: "zona de mis Pokémon y
    contador de EV"): arriba "Tus Pokémon" y debajo "Builds". EN FILAS (suyo,
    0.18.2: "con 5 Pokémon ya me ocupa dos pantallas de móvil, imposible
    tener todo ahí"): cada sección es una tarjeta con su número ("Tus Pokémon
    · 6") y una fila por Pokémon (`MineRow`, `BuildRow`, `RowShell`): icono,
    mote y sexo, lo que lleva en una línea y, los tuyos, sus EVs en una barra
    de colores (`EvStrip`, sobre 510 o sobre su objetivo) con "64/510" o
    "faltan N"; los builds, sus ataques en una línea. El buscador para
    añadir, solo al tocar "Añadir"/"Nuevo" (o si no hay ninguno). ⋮: duplicar, pasar a builds / "es mío",
    borrar con deshacer. En su página (`build/{id}`, la del build), la tarjeta
    "EVs" (`ui/game/EvTrainingCard.kt`): los seis con la raya de 252; "Dónde
    entrena" (una zona: sus Pokémon salen como botones con "+2 At" ya con su
    objeto y el Pokérus y el % de ahora); otro Pokémon cualquiera; vitaminas,
    plumas (Gen 5) y bayas; Pokérus; deshacer lo último (`Build.evLog`).
    EL OBJETIVO (de Claude, 0.16.1, del banco): `Build.evGoal`, los EVs a los
    que va (a mano o copiados de un build suyo de la misma familia:
    `EvTraining.goalSources`; un Scraggy va a un build de Scrafty). La raya de
    cada stat pasa a ser la suya ("137/252", ✓ al llegar, en rojo lo que
    sobra), el aviso al llegar (del último paso: `EvTraining.reached`), lo que
    falta y lo que sobra (con la baya que lo quita) y, en los botones de la
    zona, quién le va bien (borde de su color) y quién le sobra ("te pasas",
    "no lo quieres", en rojo: `EvTraining.fit`; de Claude, 0.16.3: los que le
    van bien, primero, `fitRank`; y lo mismo en las vitaminas, plumas y bayas,
    `itemFit`: una baya va bien si quita lo que sobra; las malas, tachadas). En la lista, las columnitas
    hasta su objetivo y "faltan N". El formulario (`EvGoalForm`) va aparte
    del diálogo para verlo en las capturas.
    Reglas (`EvTraining`, Bulbapedia "Effort values"/"Vitamin"): Brazal Firme
    ×2; objeto recio +4 a su stat (desde la Gen 4); el Pokérus dobla todo
    (también lo del objeto); 255 por stat y 510 en total, en el orden de los
    stats; vitaminas +10 solo hasta 100; plumas +1 hasta 255; bayas −10 (Gen
    3-4: con más de 110, a 100). La IV: él prefiere mandarme capturas (ver "El
    usuario"), no hay calculadora.
  - ZONAS (suyo, 0.16.0: "de cada juego... todas las apariciones de todos los
    Pokémon en todas las rutas y sitios. Luego, saber todas estas rutas y
    sitios a partir de cuándo son accesibles... una buscadora de zonas de
    entreno de la hostia... tengo X medallas, quiero un sitio con un 80 % de
    aparición de Pokémon de únicamente EV de ataque y el 20 % de vel... mucho
    fine tuning"): `model/Zones.kt`. Cada sitio (o parte: "Monte Corona ·
    planta 2") y cada forma (caminando, hierba oscura, manchas, Surf, cañas,
    árboles de miel), con su tabla según la estación (Blanco) o el momento del
    día (Perla), la Nacional, la ranura GBA, el Pokéradar, la aparición masiva
    o el del día del Jardín Trofeo (`ZoneCond`, `ZoneScenario`, `ZoneTable`).
    Lista (`ZonesList`): "Tus medallas" (por juego, `DexViewModel.badges`;
    solo los sitios a los que llegas, con Surf, cañas...), las zonas con la
    barra de lo que dan de EVs (color de cada stat, `evColor`), "Lo que
    buscas: N %" y quién sale con su % y sus EVs; buscar por sitio o Pokémon.
    Si algo cambia según la estación o la hora, una fila por cada tabla
    distinta ("salvo en invierno", "de noche"). Filtros (`zoneFilters`,
    `ZoneFilterGroup`): qué EVs quieres (con: algo da solo eso; tachado: nadie
    da nada de eso), afinar (por stat, % de "solo ese stat"; % de "solo lo
    que pides"), cuándo juegas (Blanco: la estación de este mes por defecto,
    o una, o todas; Perla: mañana, día, noche o todos; y tras la Nacional, la
    ranura GBA, el Pokéradar y la aparición masiva), cómo (formas, con y
    sin), los salvajes (niveles, que salga o no un Pokémon). Los EVs (0.18.6):
    con, que alguien de la zona dé algo de ese stat; tachado, que nadie (antes,
    con era "alguien da solo eso" y no sumaban el total); lo de "solo eso", en
    Afinar y en el orden. "Se puede entrenar" (`ZoneQuery.trainable`, en Dónde
    y cómo): sin la Zona Safari ni los árboles de miel; antes iba escondido en
    los EVs, ahora es una ficha más que se pone sola al pedir EVs
    (`forTraining`) y se quita (lo guardado de antes con EVs la trae puesta).
    Solo sale en Perla (en Blanco se entrena en todas; salvo si quedó puesto). Orden: lo que
    buscas, EVs por combate, aventura, nivel. Sin la Zona Safari ni árboles
    de miel al buscar EVs. La página de una zona (`zone/{index}`): el momento
    (estación u hora, y en Perla la Nacional, GBA...), cada forma con su
    tabla, la leyenda de EVs y "Entrenar aquí" (elige uno de tus Pokémon). De
    Claude: la ficha del Pokémon dice en cuántos sitios sale y "Cuánto sale"
    abre las zonas con él filtrado; elegir zona desde el contador
    (`buildZone/{id}`); EVs por combate de media.
- CÓMO LO APRENDE ESE POKÉMON (suyo, 0.10.0, tras preguntar por la Drenadoras
  de Ferrothorn y la Barrera de Musharna: "añadiría un lo aprende, o lo
  aprende sin intercambios... que quede claro cuando pongo como filtro un
  Pokémon que lo aprende cómo lo aprende"): `model/MonLearn.kt` (`MonRoute`,
  `MonLearn.routesOf`): por Pokémon y movimiento, cada forma (nivel, MT/MO y
  dónde, tutor, huevo con la especie que nace, el padre y cómo lo sabe él,
  antes de evolucionar con la preevolución) y, con juego, cuándo
  (`GameMoves` de `MoveAccessCalc.computeAll`: la mejor cría por movimiento
  y cómo lo sabe cada padre; también padres que NO están en el juego, fase
  NONE, para decir "Glaceon: solo trayéndolo de otro"). En "Lo aprende un
  Pokémon": "Sin intercambios" con/sin (`LearnerFilter.inGame`); con él
  elegido, la columna "Cómo" de la tabla (forma arriba, padre o preevolución
  debajo; se ordena por ella: `MoveSort.HOW`) y "Med." y los filtros de fase
  son los de ÉL; la ficha del movimiento (`move/{id}?mon=`) abre con "Cómo lo
  aprende X" explicado (se abre así desde la tabla y desde la ficha del
  Pokémon); en la ficha del Pokémon, bajo cada movimiento huevo, el padre en
  Blanco. En la lista de Pokémon, "Aprende... Sin intercambios" (`Query.movesInGame`).
  Desde la 0.19.2, en el huevo, los demás padres posibles (`MonRoute.fathers`,
  "También lo saben:", sin su familia ni la del elegido) y, si el padre solo
  llega hembra, "criándolo" (`MoveRoute.bredMale`).
- CUÁNDO SE TIENE UN MOVIMIENTO EN EL JUEGO (`model/MoveAccess.kt`, de Claude,
  0.6.0; Perla desde la 0.14.0): con quién lo aprende (su `availability`) y cómo: nivel (o forma de
  Rotom), MT/MO o tutor (y dónde están: `games.<juego>.msrc`), o huevo (una
  hembra de su familia, un padre de un grupo huevo compatible que lo sepa
  —también por cadenas de cría— y la guardería; en las Gen 4 y 5 los movimientos
  huevo solo los pasa el padre; Nidoran♂ y Volbeat nacen de Nidoran♀ e
  Illumise). Lo antes posible por cada forma (`MoveRoute`) y en total. Sin
  eventos ni nada traído de otro juego; Forcejeo, siempre. En la ficha del
  movimiento, la tarjeta "En Pokémon Blanco/Perla".
- JUEGO DE REFERENCIA (para lo que se aprende y las MT): con juego, el suyo
  (Blanco → Negro y Blanco; Perla → Diamante y Perla); sin juego, el último de la generación (Amarillo,
  Cristal, Rojo Fuego/Verde Hoja, HeartGold/SoulSilver, Negro 2/Blanco 2) o
  el que se elija en las fichas (se guarda por generación). El filtro Aprende
  sin juego vale en cualquier juego de la generación. Sin eventos: PokeAPI no
  los tiene.
- TIPOS → COBERTURA (suyo, 0.4.0: "jo marco un o varis tipus, i la app em diu
  els tipus que tindré superefectivitat, ... normal, ... menys efectivitat o
  immunitat. La app m'ha de recomanar el següent tipus que més millora el
  coverage. O varis tipus si milloren igual"): `model/Coverage.kt`. Contra
  cada tipo, el mejor multiplicador de tus tipos; contra los Pokémon del
  contexto (sus dos tipos multiplicados; sin habilidades), cuántos en cada
  grupo y "Te paran" (los que no reciben ni normal; inmunes primero, luego
  por total). Recomendación: más tipos nuevos en superefectivo, luego menos
  tipos resistiendo, luego más Pokémon con superefectivo; "mejoran igual" =
  empate en las dos primeras (salen todos juntos). Tabla de tipos de la
  generación del contexto (la Gen 1, la suya).
- COBERTURA CON UN POKÉMON (suyo, 0.11.0: "permíteme poner un filtro de
  Pokémon, y que solo se me habiliten los tipos en los que el Pokémon tiene un
  ataque que de alguna forma haga daño. Me da igual si quita 1 PS... y
  permíteme deseleccionar un tipo, por si quiero evitar que la recomendación
  me diga ese tipo"): tarjeta "Con un Pokémon" arriba de Cobertura (buscar,
  Cambiar, Quitar); `MonAttacks` (`model/Coverage.kt`): por tipo, sus ataques
  de daño (de `MonLearn`, el más potente primero). De Claude: NO cuentan los de
  daño fijo, fulminantes ni sin tipo (el tipo no les cambia el daño); Poder
  Oculto aparte ("Con Poder Oculto": todos menos Normal); con juego, "Sin
  intercambios". Los tipos sin ataques, apagados; al elegir Pokémon se quita lo
  marcado que no puede usar. La rejilla es de tres estados (marcar / tachar =
  no recomendar / nada: `coverageOut`); "Qué tipo añadir" solo entre los suyos
  y sin tachados, con el ataque con que lo haría; "Con qué ataca X" bajo la
  rejilla. Se guarda: `coverageMon`, `coverageInGame`, `coverageHp`.
- TIPOS DOBLES (suyo, 0.12.0, pedido para después de la 0.11.0: "empieza
  automáticamente otra, contemplando dobles tipos en la calculadora de
  tipos"): en Cobertura, "Tipos solos | Combinaciones" (`CoverageScope`, se
  guarda; por defecto, Combinaciones). Con combinaciones (`TypeCombo`: uno o
  dos tipos, en el orden de la tabla: "Tierra/Agua"), "Contra cada
  combinación": las que tienen los Pokémon del contexto (con cuántos) o
  "Todas las posibles" (153; 120 en la Gen 1), por grupos, ×4 y ×¼ marcados,
  las largas plegadas; tocar una la abre en Defensa. "Qué tipo añadir" cuenta
  combinaciones (`Suggestion.byCombos`, `newSuperCombos`). De Claude: en la
  página de cada tipo, "Contra dos tipos" (las combinaciones de los Pokémon
  que reciben ×4 y ×¼, `TypeFacts.comboAttack`).
- EXPLICACIONES LEGIBLES (suyo, 0.11.0: "has pegado una parrafada de
  campeonato. Usa tablas, negritas, links... ordena los párrafos, organiza"):
  `model/HowText.kt` ordena cada texto de "Cómo funciona" (y Conceptos y "En
  otras generaciones") sin cambiar el texto: la idea principal; tablas sacadas
  de las cifras del propio texto (peso, Azote/Inversión con los PS que quedan,
  capas de Púas, Trampa Rocas, clima de Meteorobola y Luz Lunar, Presente,
  Magnitud, Reserva/Tragar, Carta Vencedora, Bola Voltio, Golpe Calor...);
  listas de 5+ movimientos como fichas (Metrónomo, Ayuda, Sonámbulo...);
  apartados Detalles / Quién se libra / Cuánto dura y cómo se quita / Cuándo
  falla; cifras en negrita; enlaces a movimientos, habilidades, tipos (solo
  tras "tipo") y estados (que se explican en un cuadro). `ui/moves/HowView.kt`
  lo dibuja. Si una frase no encaja, se queda como estaba (probado: ningún
  texto pierde frases).
- TIPOS → DEFENSA (suyo, 0.9.0: "Tienes que añadir el modo defensa también en
  los tipos. Ahora solo hay modo cobertura"): arriba de la sección, "Cobertura
  | Defensa" (se guarda). Defensa (`ui/types/DefenseContent.kt`,
  `model/TypeFacts.kt`: `Defense`): marcas uno o dos tipos (con un tercero, el
  primero se va); qué le hace cada tipo (×4... ×0, sin habilidades). De
  Claude: sin nada marcado, los tipos solos de menos a más debilidades; con
  uno, con qué tipo combinarlo (menos debilidades, luego más resistencias e
  inmunidades; lo que gana y pierde y cuántos Pokémon son así); los Pokémon
  que son justo así (con la habilidad suya que lo cambia: Levitación, Sebo...;
  "Ver en la lista") y lo que cambia en la otra tabla de tipos.
- LA PÁGINA DE CADA TIPO (suyo, 0.9.0: "si le doy a un tipo me tiene que
  llevar a una página del tipo. Sus debilidades, fortalezas, etc. (cuando no
  sea un botón)"): `type/{key}` (`ui/types/TypeScreen.kt`, `TypeFacts`): al
  atacar, al defender ("Combinarlo" lo lleva al modo defensa), lo que lo hace
  distinto (`TypeLore`: clima, estados, tocar el suelo, Fantasma/Normal/Lucha,
  la categoría por tipo hasta la Gen 3...), habilidades que tienen que ver
  (tocables), lo que cambia en la otra tabla (Gen 1 / Gen 2-5) y cuántos
  Pokémon y movimientos hay (con "Ver en la lista"). Se abre tocando cualquier
  etiqueta de tipo (`TypeBadge`, `LocalTypeLink` que pone `AppNavHost`) salvo
  las que van dentro de algo que ya se toca (filas que abren un Pokémon,
  sugerencias, botones: `link = false`); en las tablas, la fila abre su ficha.
- ICONOS Y COLORES DE TIPO (suyo, 0.4.0: "utilitza colors o icones tretes
  d'alguna web de pokemon per als tipus"): los iconos de los juegos de ahora
  recreados por partywhale/pokemon-type-icons (MIT; SVG de
  `raw.githubusercontent.com/partywhale/pokemon-type-icons/main/icons/<tipo>.svg`),
  cargados al verlos y guardados (como los sprites; no van en el APK; Coil
  SVG). Sus colores son los de los tipos en toda la app (`typeColor`), texto
  blanco o casi negro según el contraste (`onTypeColor`). `TypeIcon` pinta
  siempre el círculo de color y encima el símbolo cuando llega.
- BUILDS (suyo, 0.13.0, pedido para después de la 0.12.0: "una nueva
  sección que es el build de un Pokémon. Poder seleccionar un Pokémon. Sus IV
  y/o EV si quiero, su nivel si quiero, sus movimientos y objetos. De momento
  lo usaré más que para stats, para visualizar los 4 movimientos, qué
  potencia final tienen según si es superefectivo, normal o poco eficaz (y
  STAB si aplica, etc.) y poder aplicar o no un factor basado en su ataque vs
  ataque especial. Y ver coberturas"). En Partida → Mis Pokémon (desde la
  0.16.0; antes, su propia sección), "Builds" lista los guardados (el último,
  primero; ⋮ Duplicar / Es mío / Borrar con Deshacer) y "Nuevo build" buscando
  el Pokémon. La página (`build/{id}`): Pokémon
  (Cambiar), habilidad (y "Contar…" lo que hace solo a veces: Mar Llamas con
  pocos PS, Agallas, Poder Arena...), objeto; ATAQUES: tabla con ×4 ×2 ×1 ×½
  ×¼ de potencia final (= potencia × golpes × STAB × objeto × habilidad; la
  línea de debajo dice de dónde sale cada cosa y cómo lo aprende) y el
  interruptor "Contar su Ataque y su At. Esp." (el lado más flojo ×
  su stat / el más alto); STATS: nivel (de primeras 50, el de la Metro
  Batalla), naturaleza (rejilla 5×5 de los juegos), IV y EV (nunca más de 510)
  y lo que sale; COBERTURA: por tipo (o combinación de los Pokémon de aquí, de
  la que peor llevas a la que mejor), lo que le quita cada ataque, con el
  color de la eficacia; y "Le paran". Elegir movimiento (`buildMove/{id}/{slot}`:
  los que aprende o todos, con su potencia final en este build, los más
  fuertes primero; "Sin intercambios"), objeto (`buildItem/{id}`: los que
  le mejoran algún ataque primero, con lo que gana cada uno; luego los que
  cambian la potencia, con lo que hacen) y Pokémon (`buildMon/{id}`). En la
  ficha de cada Pokémon, la llave de arriba hace un build con él.
  Se resuelve en el contexto de cada momento: lo que no existe en él se avisa
  y no cuenta. Gen 1-2: DV 15 sin experiencia de stats (aún no se eligen).
  `model/Build.kt` (`Build`, `Nature`, `StatCalc`, `HiddenPower`),
  `model/BuildCalc.kt` (`BuildCalc.of` → `BuildView`, `BuildAttack`,
  `Factor`); se guardan en `builds` (`StateCodec.encodeBuilds`).
- POTENCIA QUE NO ES UNA SOLA EN EL BUILD (suyo, 0.13.1: "aplica un criterio
  específico pensado para cada grupo de casos. Hierba Lazo... quiero ver el
  multiplicador por STAB + eficacia, y por otro lado una potencia media"):
  `BuildCalc.variants` (fórmulas de Showdown por generación). Cada ataque
  tiene una línea principal (`PowerLine`, la que cuenta en la cobertura),
  otras (`extra`) y los casos (`PowerShare`, en fichas bajo el ataque); si
  depende del rival o del azar, además la línea "Multiplicador" (STAB,
  objeto, habilidad y eficacia: ×6 ×3 ×1,5...). Por grupos: peso del rival
  (Patada Baja, Hierba Lazo) y de los dos (Cuerpo Pesado, Golpe Calor):
  media contra los Pokémon de aquí y cuántos en cada tramo; velocidad (Giro
  Bola, Bola Voltio): la suya frente a la de los de aquí al mismo nivel con
  IV 31 sin EV ni naturaleza; sus PS (Azote/Inversión: tabla, 48avos y 64avos
  en la Gen 4; Estallido/Salpicar: llena y a la mitad); PS del rival
  (Agarrón/Estrujón 121 en la Gen 4, 120 en la 5; Salmuera); se dobla con un
  estado (Fachada, Infortunio, Carga Tóxica, Estímulo, Espabila) o según el
  turno (Vendetta, Desquite, Alud, Buena Baza, Represalia, Persecución): la
  normal y la doble; sube al repetirlo (Rodar, Bola Hielo, Corte Furia, Eco
  Voz, Escupir, As Oculto): la primera y a tope; subidas (Poder Reserva,
  Castigo); azar (Magnitud 71 de media; Presente 52 contando que cura);
  clima (Meteorobola con cada clima, su tipo y su STAB; Rayo Solar a la
  mitad); Acróbata con objeto (sin él, el doble); Paliza (Gen 5). Experto
  cuenta en cada cifra solo si esa potencia es 60 o menos. Lo de dónde está
  el rival (Excavar, Buceo, Vuelo, Reducción), como nota concreta. Con el
  interruptor de Ataque/At. Esp., el lado fuerte también lo dice (×1).
  ELEGIR EL CASO (suyo, 0.17.2: "Cambio el approach, debe permitir cambiar o
  settear el ataque. Por ejemplo en Hierba Lazo debería poder seleccionar
  cuál de todas sus potencias mostrar en ese momento. O en Vendetta,
  seleccionar si quiero que se le aplique el bonus de atacar segundo"): cada
  grupo de arriba da sus casos (`PowerOption`: potencia, lo que la
  multiplica, el tipo si cambia, qué parte de los de aquí) como fichas bajo el
  ataque (`OptionsView`); el elegido (`Build.cases`, uno por hueco; cambiar el
  movimiento lo vuelve a null) es la línea principal: la tabla, la
  cobertura, "Mejor" y la estadística. De primeras, lo de antes (la media,
  lo normal, la 1.ª vez; Azote, ninguno: no cuenta hasta elegirlo); tocar el
  elegido otra vez vuelve al de primeras. De Claude: la media se queda como
  un caso más; Meteorobola con un clima golpea con su tipo (y la cobertura
  es la de ese tipo); lo de dónde está el rival (Terremoto contra Excavar...)
  también se elige; Giro Bola por cuántas veces es más rápido el rival.
  En la cobertura del build, la columna "Mejor" (suyo, 0.13.1: "el valor más
  alto que recibe de los ataques cada tipo"; tocarla ordena los tipos de lo
  que peor llevas a lo que mejor) y, en cada fila, el ataque que lo da,
  recuadrado en el color de su eficacia (suyo, 0.16.1: "no solo poner el
  mejor sino resaltar el que es"; si empatan, todos; si ninguno hace nada,
  ninguno). ORDENAR LAS FILAS (suyo, 0.16.2: "un selector que me ordena las
  filas de los tipos, de mejor a menor daño"): "Tipos/Pokémon | Más daño |
  Menos daño" sobre la tabla (`RowOrder`, uno por modo; tipos: la tabla de
  primeras; combinaciones: menos daño, como antes), por lo que les quita el
  mejor ataque y, si empatan, por la suma de todos (`sortRows`); tocar
  "Mejor" también lo cambia. TOCAR UNA FILA (suyo, 0.16.3: "si clico en la
  zona del doble tipo, me lleve a la sección de Pokémon con el filtro de ese
  doble tipo"): en Combinaciones, la lista con justo esos tipos (puro, si es
  uno); en Tipos solos, de Claude, los que tienen ese tipo
  (`AppNavHost.showTypes`; lo usa también "Ver en la lista" del modo
  defensa). LA COPIA DE LA LISTA (suyo, 0.18.4: "que sea una «copia» de la
  sección, pero no la sección en sí, que pueda volver a donde estaba pulsando
  atrás... y no modifique lo que tenía en la sección de Pokémon"): se abre
  encima `listCopy/{q}` (`ListCopyScreen` en `ui/list/ListScreen.kt`; su
  `Query` en la ruta, `StateCodec.encodeRoute`: JSON en Base64 de URL), sin
  la barra de abajo: la misma tabla con las columnas de la sección (sin el
  botón de editarlas), su orden de primeras, y sus propios filtros (fichas
  que se quitan) y orden, que no tocan los de la sección; título por los
  tipos ("Tierra/Agua", "Solo Agua", "Con tipo Agua"). Las fichas que se
  abren desde ella pasan por los suyos (`vm.pageThrough`/`takePages`; la ficha
  guarda sus páginas con `rememberSaveable`). De Claude: también "Ver en la
  lista" del modo defensa. EN EL JUEGO (suyo, 0.18.4: "añade filtro de «en
  el juego» cuando está puesto el modo combinaciones de tipo en
  cobertura"): con juego y Combinaciones, `CoverageGameFilter`
  (`ui/builds/CoverageGame.kt`) bajo "En combate": plegado en una línea con
  lo puesto ("En Pokémon Blanco: Se consigue en el juego · Con 5
  medallas"), abierto como la sección "En el juego" de los filtros (medallas,
  se consigue, cuándo, Pokédex regional; sin la tabla). Cuenta en las
  combinaciones, la barra, la estadística y la copia que se abre al tocar
  una. Se guarda (`vm.buildGame`, `Query.gameOnly`). ESTADÍSTICA (suyo, 0.16.2: "debajo de la
  tabla... la media, el total, la desviación, etc."): `model/BuildStats.kt`
  (`ColumnStats`, `BuildView.coverageStats`), en filas alineadas con las
  columnas de la tabla: media, total, mínimo, cuartiles, mediana, máximo,
  desviación típica (de la población), coeficiente de variación y cuántos
  reciben ×2, ×1, ×½ y ×0; en negrita el mejor ataque de cada fila. De
  Claude: "Por tipo/combinación" (cada fila cuenta igual; las combinaciones,
  todas, también las plegadas) o "Por Pokémon" (cada uno de aquí una vez).
  FILTRAR POR TIPO (suyo, 0.17.2: "en la cobertura de builds si pongo
  combinaciones de tipo, pon arriba dos bolas de tipos, donde yo pueda clicar
  y poner tipos para filtrar por ellos"): `TypeBalls` sobre la tabla (solo en
  Combinaciones): tocar una bola abre debajo la rejilla de tipos (otra vez el
  mismo, la vacía); con uno, las combinaciones que lo tienen; con dos, esa
  (aunque ningún Pokémon de aquí la tenga: "Ningún Pokémon de aquí es así").
  De Claude: la estadística de debajo, también de lo filtrado (por
  combinación y por Pokémon); "Quitar". El estado, en la pantalla
  (`rememberSaveable`), no se guarda entre sesiones.
  CONTRA TUS RIVALES (suyo, 0.19.1: "en la sección de build, en cobertura
  poder en cambio seleccionar un pokémon defensor, y entonces al daño final
  aparte del factor de ataque vs ataque especial del atacante, también
  habría un factor de def vs special def del defensor"): tercer modo de la
  cobertura, "Pokémon" (`BuildScope.FOES`; `BuildScope` es el de la
  cobertura del build: Tipos solos / Combinaciones / Pokémon). Los rivales
  se eligen buscándolos (también formas) y se guardan con el build
  (`Build.foes`); una fila por rival (icono, nombre y sus defensas), la
  misma tabla ("Mejor", ordenar, la estadística "Por rival"). Cada rival
  (`Foe`): su Defensa y Def. Esp. al nivel del build, con IV 31, sin EVs ni
  naturaleza (Gen 1-2: DV 15), como en la velocidad. "Contar su Defensa y su
  Def. Esp." (`vm.buildFoeStats`, de primeras sí): como el del Ataque y el
  At. Esp., contra la más baja ×1 y contra la otra × la baja / esa
  (`BuildAttack.foeFactor`, `hitsDefense`: los físicos y Psicocarga,
  Psicorrayo y Sable Místico van contra la Defensa; con arena, Gen 4+, la
  Def. Esp. de los Roca ×1,5 para los dos lados: `Foe.sides`,
  `spDefenseIn`); sin contarlas, sus tipos y la arena como siempre
  (`Target`: tipos o rival). Debajo, a quién le baja qué lado ("Ferrothorn:
  lo físico ×0,9"). De Claude: sin rivales, "Añadir los 8 que más le
  paran"; tocar uno abre su ficha.
  VELOCIDAD (de Claude, 0.16.2, del banco: "a quién adelanta"): tarjeta tras
  Stats (`SpeedTiers`): la suya frente a los de aquí al mismo nivel (sin su
  especie), con los otros sin EVs ni naturaleza y a tope (Gen 1-2: DV 15),
  barra de a cuántos adelanta / empata / le adelantan, la escalera de al lado
  (3 por encima, los que empatan y 3 por debajo; tocar abre su ficha), de
  cuánto a cuánto puede ir la suya y, desde la Gen 4, Espacio Raro.
  EN COMBATE (suyo, 0.18.3: "En la build, para ver las coberturas, debo
  poder settear cosas que cambien algo de los ataques que tengo, por ejemplo
  si algún ataque es de tipo agua, tiene que haber el switch de lloviendo o
  no"): `BattleBar` (`ui/builds/BattleBar.kt`) arriba de Ataques Y arriba de
  Cobertura (lo mismo en los dos: se cambia donde se mira). Solo sale lo que
  cambia algo de ESE build (`BuildView.setup`, `BattleSetup`, de
  `BuildCalc.setupOf`), y debajo, lo que hace lo puesto ("Lluvia: Surf ×1,5 ·
  Lanzallamas ×½ · Nado Rápido: Velocidad ×2"); "Quitar". Se guarda en el
  build (`Build.weather`, `battle`, `atkStage`, `spaStage`). Todo comprobado
  con el código de Showdown por generación (`model/Battle.kt`): el clima
  (`Weather`, Gen 2+, granizo 3+): lluvia Agua ×1,5 y Fuego ×½, sol al revés;
  Meteorobola, su tipo y 100 (sus fichas SON el clima: elegir una lo pone en
  todo el build, `BuildAttack.weatherCases`); Rayo Solar a la mitad con
  lluvia (Gen 2) o lluvia, arena o granizo (3+), con sol sin cargar; Trueno y
  Vendaval con lluvia no fallan, con sol 50 %; Ventisca con granizo (4+); con
  arena (4+) los Roca reciben los especiales ×⅔ en la cobertura (Def. Esp.
  ×1,5; Psicocarga y compañía no, van contra la Defensa:
  `BuildAttack.defenderFactor`, `against(times, defender)`); el de su
  habilidad de primeras (Llovizna, Sequía, Chorro Arena, Nevada; "none" lo
  quita) y Aclimatación/Bucle Aire lo anulan; Poder Solar, Poder Arena y Don
  Floral (Cherrim) van con el clima (ya no son "Contar…"); Predicción cambia
  el tipo de Castform (su STAB). Lo demás (`BattleCond`): Gravedad (4+: Tierra
  da a los Volador; Vuelo, Bote, Patada Salto... fallan; precisión ×5/3),
  "Tras Profecía/Rastreo" (Normal y Lucha a los Fantasma) y "Tras Gran Ojo"
  (Psíquico a los Siniestro), "Tras Carga" (eléctrico ×2): estos tres solo
  con el movimiento en el build; Reflejo y Pantalla de Luz del rival (×½; en
  dobles ×⅔; Demolición los rompe, Allanamiento los salta). De Claude: sus
  subidas de Ataque y At. Esp. de −6 a +6 (Intimidación, Danza Espada...;
  Gen 1-2, las bajadas en %; Juego Sucio no); la Velocidad en combate
  (`BuildView.speed`): Nado Rápido, Clorofila e Ímpetu Arena ×2 con su clima,
  Pañuelo Elección ×1,5, Bola Férrea, Brazal Firme y los recios ×½.
- Kotlin + Jetpack Compose (Material 3), una sola actividad con Navigation
  Compose: lista (`list`), movimientos (`moves`), habilidades (`abilities`),
  tipos (`types`), builds (`builds`), filtros (`filters`), columnas
  (`columns`), fichas (`detail/{id}`, `move/{id}`, `ability/{id}`), un build
  (`build/{id}` y sus selectores). minSdk 26, targetSdk 35. Sin
  base de datos: los datos van en `app/src/main/assets/pokedex.json` y
  `learnsets.txt` (solo lectura; el segundo se lee aparte, después) y el
  estado (contexto, filtros, columnas, cobertura, filtros de movimientos y
  juego elegido por generación) en SharedPreferences (`StateCodec`, que nunca
  falla con datos viejos).
- En castellano de España (nombres oficiales: tipos, habilidades, lugares de
  Teselia, objetos). Paleta propia: rojo Pokédex sobre grises cálidos; sigue el
  modo oscuro del sistema; sin Material You. Los colores de tipo, los de sus
  iconos (ver "ICONOS Y COLORES DE TIPO").
- IMÁGENES (suyo, 0.2.0: "Mete en la app imágenes de los pokemon... Si
  encuentras imágenes de varios tamaños, así dependiendo de dónde se tenga que
  enseñar tendremos opciones más ajustadas"): NO van dentro del APK (no se
  copia el arte de Nintendo en la app): se cargan del repositorio público de
  sprites de PokeAPI (`raw.githubusercontent.com/PokeAPI/sprites`) al verlas y
  se guardan en el móvil (Coil, `PokemetricsApp`: disco en `noBackupFilesDir`,
  sin caducidad). `model/Sprites.kt` da, por generación, listas de direcciones
  por preferencia (si una no existe, la siguiente; comprobado que TODAS las
  entradas tienen imagen en cada generación): icono de menú 32 px (lista,
  familia, formas), sprite del juego de la generación (Amarillo, Cristal,
  Rubí/Zafiro, Diamante/Perla, Negro/Blanco; 56-96 px, ampliado píxel a píxel),
  animado de Negro/Blanco (GIF) y arte oficial 475 px; variocolor desde la
  Gen 2. "Imágenes sin conexión" (en Ajustes) baja de una vez las del
  contexto.

## El usuario y cómo trabajar con él

- Escribe en castellano (con algún catalanismo) o en catalán: responde en la
  lengua de su mensaje. Código y nombres en inglés; comentarios y textos de la
  app, siempre en castellano.
- Es el mismo de `pcabuti/notic` y `pcabuti/moduler`; el flujo es el mismo:
  - Dirección creativa para Claude: "Te dejo el diseño up to you
    completamente... Yo solo te diré lo que necesito, tú interpretas,
    diseñas e implementas". Decide el diseño y la UX y explícalo después; no
    le hagas elegir estilos. Avisa si una petición no cuadra.
  - Él solo prueba: instala cada APK en el móvil y devuelve una lista de
    cambios; cada lista es una versión nueva.
  - La entrega es el APK publicado (lo hace el robot de GitHub) y un informe
    corto: punto por punto de su lista, marcando lo que has decidido tú.
  - Sin jerga: nada de "CI"; "el robot de GitHub", "el APK ya está publicado".
  - Cada ronda trae también algo nuevo (del banco de ideas, marcado como tuyo).
  - Calidad y atención al detalle antes que cantidad. "Será una app súper
    completa, versátil y útil, ten eso en mente cuando la vayamos construyendo."
  - Nada prefabricado que limite: Material 3 es el punto de partida; si una
  pieza de serie no hace lo que hace falta, se hace una propia.
- PENSAR EN GRANDE (suyo, 0.3.0): "plantéalo todo pensando en que habrá
  muchísima funcionalidad". Cada pieza, para crecer: los datos nuevos
  (movimientos, partida...) entran como columnas (`ListColumn`), métricas
  (`Metric`, para ordenar y filtrar) y secciones de la ficha; las herramientas
  nuevas (equipos, calculadora, comparar), como secciones de la barra de
  abajo o pestañas dentro de una sección (ver "SECCIONES").
- FILTROS CON Y SIN (suyo, 0.7.0: "acostúmbrate a que los filtros, todos los
  que tenga sentido, puedan ser deseleccionados, o sea que puedo filtrar por
  ese filtro, o por la ausencia de ese"): REGLA PARA TODO FILTRO NUEVO. Las
  opciones son `Pick<T>` (`model/Pick.kt`: `yes` pedidas, `no` excluidas;
  un toque pide, otro excluye —tachada, en rojo—, otro quita: `cycle`); los
  de sí o no, `Boolean?` (null da igual). En pantalla: `TriPill`, `TriPills`,
  `TriToggleRow`, la rejilla de tipos (`Mark`), y `TriLegend` arriba de las
  pantallas de filtros. Se guardan en dos listas ("x" y "xNot"), así lo viejo
  se lee igual. Lo que no tiene sentido así: rangos, medallas, tipos de la
  eficacia, cuántos tipos, incluir formas.
  UN FILTRO Y SU CONTRARIO DAN SIEMPRE EL TOTAL (suyo, 0.18.6: "Un filtro i
  su inverso SIEMPRE debe dar el total. De no ser así, es que el filtro está
  mal pensado, o que en verdad son varios filtros"): tachado es TODO lo demás,
  sin recortes escondidos (los de estado entran en "Solo el golpe" tachado);
  lo que no tiene el dato (un movimiento de estado en la eficacia, uno sin
  EVs sabidos) no es de ninguna opción: con, fuera; tachado, dentro. Si un
  filtro llevaba otro dentro, se separa en dos (en las zonas, "Se puede
  entrenar" salió de los EVs). Donde un filtro no existe (su sección no sale:
  habilidades en la Gen 1-2, cría en la 1, a quién va hasta la 3, lo del
  juego sin juego), no filtra. Lo prueba `FilterComplementTest` con cada
  opción de los filtros de Pokémon, movimientos (y "Lo aprende un Pokémon"),
  habilidades y zonas, en Blanco, Perla y cada generación.
- TODO FILTRO EN POSITIVO (suyo, 0.8.0: "se me hace raro deseleccionar algo
  negativo... prefiero habilitar un filtro de 'conseguibles en el juego' que
  deshabilitar un 'no conseguibles'. Todo en positivo"): cada opción dice lo
  que se pide ("Se consigue en el juego", "Acierta siempre", "Atraviesa
  Protección", "Atrapa al rival", "Etapa final", "Solitario", "Sexo
  desconocido", "Lo aprende"); lo negativo sale solo al tacharla. Las fases:
  "Se consigue en el juego" (con = sin `Phase.NONE`; tachado = solo esos, y
  "Cuándo" se esconde) y "Cuándo" con las otras tres (`WHEN_PHASES`,
  `obtainable`, `cycleObtainable`, `cyclePhase` en `Query.kt`). "Lo aprende un
  Pokémon": `learns` con, tachado o sin marcar (elegido pero sin filtrar).
- Juega a Pokémon Blanco (Metro Batalla, cría, EVs): la precisión de los datos
  importa más que la cantidad. Nunca un dato inventado: si no está claro, se
  busca y se contrasta.
- IVs (suyo, 0.16.0): "sobre la calculadora prefiero pasarte capturas, que me
  es más rápido": los IV se los calculo yo cuando me manda capturas; la app no
  lleva calculadora de IV.

## Flujo: nube, GitHub y móvil

- Repo `github.com/pcabuti/pokemetrics` (privado), rama principal `master`.
- Trabajas en tu rama de sesión (`claude/...`): al cerrar una ronda, commit y
  `git push -u origin <rama>` (antes, `git fetch origin master && git rebase
  origin/master` si master ya existe).
- El workflow **APK** (`.github/workflows/apk.yml`), en cada push a master o a
  una rama de sesión: pasa las pruebas, compila el APK de release, comprueba
  la clave (huella `CERT_SHA256`), publica la release `v<versión>` con UN APK,
  `Pokemetrics-<versión>.apk` (si existía, la rehace), y lleva master hasta tu
  commit. La última: <https://github.com/pcabuti/pokemetrics/releases/latest>.
- Comprueba que el robot ha acabado bien. Si falla, arréglalo antes de dar la
  ronda por entregada.
- **Clave de firma**: NUNCA en el repo (`*.keystore` en .gitignore). Es el
  secreto de Actions `POKEMETRICS_KEYSTORE_BASE64`: una clave solo para
  Pokemetrics (EC P-256; alias `androiddebugkey`, contraseña `android`), hecha
  el 2026-11-12; él guarda la copia. El robot la deja en
  `$RUNNER_TEMP/pokemetrics.keystore`, comprueba su huella y pasa la ruta a
  Gradle (`POKEMETRICS_KEYSTORE`, configuración `pokemetrics`). La primera
  vez el robot no la veía (vacía): tuvo que volver a crearla en Settings →
  Secrets and variables → Actions → Repository secrets. Si vuelve a pasar,
  esa es la primera sospecha.
- **Versión** MAYOR.MENOR.ARREGLO (`app/build.gradle.kts`): MENOR sube con una
  función grande nueva; ARREGLO, cada entrega de las de siempre. Cada entrega:
  `versionName` nueva y `versionCode` +1 SIEMPRE.

## Verificar

- **MIRAR LAS PANTALLAS ANTES DE ENTREGAR** (lección de la 0.3.1: diseñada a
  ciegas, la pantalla de filtros salió "vomitada" y él lo vio a la primera).
  El robot dibuja las pantallas con Robolectric (`src/testDebug/.../capturas/
  CapturasTest.kt`: claro, oscuro, letra grande 1,3, pantallas altas de 2400
  dp para verlas enteras, filtros puestos, secciones abiertas a toques) y deja
  los PNG en la rama `capturas` (sin historia). Para verlos:
  `git fetch origin +refs/heads/capturas:refs/remotes/origin/capturas && git archive origin/capturas | tar -x -C <carpeta>`
  y abrirlos con Read (las altas, partidas en dos con PIL). Cada pantalla nueva
  o cambiada, con su captura; no se entrega nada sin haberlo visto.
  Detalles: la captura de Compose (`captureToImage`) se queda esperando un
  fotograma: se usa `PixelCopy` con el bucle principal en marcha; el modo
  noche y la letra van en `@Config` (calificadores en orden: tamaño, `night`,
  densidad); las imágenes de internet a veces llegan y a veces no (los GIF,
  no).
- Lo de serie de Material que se ve "de serie" (azul pizarra de
  `secondaryContainer` en fichas elegidas, marcas en las barras, 48 dp de
  alto en las fichas) no va: piezas propias en `ui/components/Controls.kt`
  (`Pill`, `Pills`, `ToggleRow`, `Segmented`, `TypeGrid`, `MedalTrack`,
  `RemovableChip`, `RangeBar`, `FieldLabel`).
- Letra grande del sistema: todo lo que lleva texto en la tabla crece con ella
  (`TableSizes`); comprobarlo en la captura de letra grande.

- Aquí no se puede bajar nada de Maven (ni Google ni Maven Central): Android y
  Compose solo los compila el robot. Revisa el código Compose con cuidado
  (imports, opt-ins, que la lambda final sea el último parámetro...).
- El núcleo (`data/` y `model/`, Kotlin puro) SÍ se compila y se prueba aquí
  (todas las clases `*Test`, aunque haya varias en un fichero):
  `tools/verify_core.sh` usa el Kotlin, kotlinx.serialization y JUnit que trae
  la instalación de Gradle (`/opt/gradle-8.14.3/lib`). Por eso los datos se
  leen del árbol JSON a mano (`DexJson.parse`), sin el plugin del compilador.
- Las pruebas (`app/src/test`) leen el mismo `pokedex.json` del APK: datos
  (649 especies, tramos de generaciones completos), resolución por
  generación (Pichu, Especial, tipos de Magnemite, tablas de tipos,
  Magnezone/Milotic), disponibilidad en Blanco (Zekrom/Reshiram, Gothita,
  Venomoth, inicial/fósil elegidos), filtros, orden, búsqueda, guardado y
  columnas (cada columna rellena en cada contexto; Eevee, Gloom, Onix...).

## Los datos (`tools/build_data.py`)

- `python3 tools/build_data.py <carpeta CSV de PokeAPI> <carpeta Showdown> app/src/main/assets/pokedex.json`
  (los CSV: `raw.githubusercontent.com/PokeAPI/pokeapi/master/data/v2/csv/*.csv`;
  la de Showdown, los `sd_moves_<gen>.json` de `tools/showdown_moves.js`, con
  `npm i pokemon-showdown`, una generación por proceso). Escribe también
  `learnsets.txt` al lado.
- Por generación con los `*_past` de PokeAPI (su `generation_id` es la ÚLTIMA
  generación con ese valor). Contrastado con Pokémon Showdown
  (`tools/check_showdown.js`, una generación por proceso): 1.969 de 1.973
  comprobaciones iguales; lo distinto, corregido a mano (`fix_stats`,
  `fix_abilities`): Cryogonal (Gen 5: At 50 / Df 30), Koffing y Weezing (sin
  Hedor oculta hasta la 7), Darmanitan Daruma (solo Modo Daruma).
- **Disponibilidad en Blanco** (`availability`), por especie: `pre` (durante la
  aventura), `post` (solo tras la historia), `trade` (solo intercambiando: de
  Negro, evolución por intercambio, el inicial/fósil no elegido, Landorus) o
  `none` (no está: Poké Transfer o evento). Encuentros de PokeAPI (versión 18)
  + lo curado: Bosque Blanco, apariciones masivas, eventos (Victini, Zorua,
  Zoroark, Keldeo, Meloetta, Genesect), Thundurus errante tras la 8.ª medalla.
  Reglas: sin Pokédex Nacional (tras la historia) no sale nada de fuera de
  Teselia; la Supercaña (única caña) es de después; el Surf llega en el Monte
  Tuerca (orden 240), y con él la hierba oscura de la Ruta 1 (la mitad oeste,
  por el agua: `SURF_ONLY`; hasta la 0.16.0 contaba desde el principio y
  Scraggy salía "sin medallas"); la hierba oscura del Solar de los Sueños y el fondo del
  Castillo Ancestral, después. Luego evolución (por intercambio → `trade`) y
  cría (bebés de incienso y los sin sexo, con Ditto → después).
  Contrastado con la lista de Thonky (Venomoth: Thonky se equivoca; está en la
  hierba oscura del Solar, como dicen Bulbapedia y Serebii), Bulbapedia,
  WikiDex (nombres en castellano) y Serebii.
- **Movimientos** (0.5.0): nombres y descripción de PokeAPI; los números por
  generación (potencia, precisión, PP, prioridad) cruzando PokeAPI y Showdown
  (`pokemon-showdown` de npm, `Dex.mod('genN')`; NO @pkmn/dex, que hereda mal
  lo que un mod borra): si no coinciden, vale el que lo fija para esa
  generación (el registro de cambios de PokeAPI o el mod de Showdown); a
  PokeAPI le faltan cambios de la Gen 9 (PP de Recuperación, Descanso...),
  Resplandor 70 y prioridades viejas (Protección +3 hasta la 4, Velocidad
  Extrema y Sorpresa +1, Remolino/Rugido 0 en la Gen 1); a Showdown, los 40 PP
  de Telépata hasta la 4. A mano (`MOVE_FIX`): Poder Oculto y Castigo, sin
  potencia fija. Tipo, de PokeAPI ("???" para Maldición en la 2-4); categoría,
  objetivo (desde la 3), efecto secundario y características, de Showdown;
  hasta la Gen 3 la categoría va por tipo (Poder Oculto 2-3 y Meteorobola 3,
  "según el tipo"); Cháchara: hasta 31 % (Gen 4) / 10 % (Gen 5). Las
  descripciones en castellano empiezan en X/Y: comparadas las inglesas de
  Negro/Blanco y X/Y, en 11 se ha quitado lo de la Gen 6 (`DESC_GEN5`).
  MT/MO por juego (`machines.csv`).
- **Para los filtros de movimientos** (0.6.0), por generación: efectos (`ef`:
  estados, "up:/sdown:" los suyos, "down:/fup:" los del rival, clima, campo,
  trampas...; de Showdown, `move_effects`), por qué cambia la potencia (`vp`,
  `VARIABLE_POWER` curado de Bulbapedia, desde qué generación; más los que
  Showdown marca con "minimize"), daño que no sale de la potencia (`fd`), tipo
  que cambia (`vt`), sin inmunidades (`ii`: Showdown; no Premonición en la 5) y
  sin tipo (`nt`, `TYPELESS`: Premonición y Deseo Oculto hasta la 4, Paliza
  2-4, Forcejeo desde la 2). Eficacia (`Effectiveness`): daño fijo y
  fulminantes, ×1 salvo inmunes; en la Gen 1 Sísmico, Tinieblas, Bomba Sónica,
  Superdiente, Contraataque, Venganza, Atadura y Constricción dan también a
  los inmunes (Bulbapedia).
- **Dónde se consigue cada MT/MO y tutor en Blanco** (`WHITE_TM`,
  `WHITE_TUTOR`, `games.white.msrc`): sitio en castellano (WikiDex), fase y
  orden de la aventura. Terremoto (MT26) y Comesueños (MT85), tras la Liga;
  Bola Sombra (MT30) volviendo antes de la 8.ª medalla; las tres de la
  Profesora Encina (MT10, 17, 54) según los vistos ("las guías no
  coinciden": Bulbapedia 25/60/115, Serebii 30/60/100; se toma lo más
  tardío); la MT95 necesita la Cápsula Candado (no se consigue en Blanco).
  Guardería: Ruta 3 (orden 60).
- **Cómo funciona** (0.8.0, `how` de cada movimiento: [[desde, hasta, texto]]):
  los `desc` de Pokémon Showdown por generación (MIT; `tools/showdown_moves.js`
  los saca; Poder Oculto, solo el general, no los de cada tipo) traducidos A
  MANO en `tools/move_mechanics_es.json` (646 textos; clave: 12 primeros del
  SHA-1 del inglés; si Showdown cambia uno, la construcción para y hay que
  traducirlo). Convenciones: "el usuario"/"el objetivo", "Sube/Baja N
  nivel(es)", "N % de probabilidades de...", "redondeando hacia abajo / al más
  cercano (en caso de empate, hacia abajo)", el clima como "con lluvia / sol
  intenso / tormenta de arena / granizo", nombres oficiales (glosario de
  PokeAPI en/es: ojo, Inner Focus es Fuerza Mental). A mano (`HOW_FIX`):
  Salpicadura, Remolino/Rugido en la Gen 1 (salvajes), Poder Oculto en la Gen 2
  (DV, 31-70); añadido (`HOW_EXTRA`): Muro Mágico en Púas y Trampa Rocas.
  Conceptos (`MECHANICS`, en `mechanics` del JSON; `nb` de cada variante):
  parálisis, quemadura, veneno, veneno grave, sueño, congelación, confusión,
  retroceder y tocar el suelo, por generación, comprobados en el código de
  Showdown (conditions y mods/genN; en la Gen 1-2 el efecto secundario no
  afecta a los del tipo del ataque) y, fuera de combate, Bulbapedia (veneno:
  hasta la Gen 3 debilita, en la 4 se cura a 1 PS, en la 5 no hace nada; el
  grave pasa a normal al acabar el combate en la 1-2 y la 5, en la 3-4 no).
- **Qué hace cada habilidad** (0.8.0, `ef` de cada habilidad: {clave: desde
  qué generación}): `ABILITY_EFFECTS`, curado a mano para las 164 (la
  construcción para si falta una), con lo que cambió (Pararrayos y Colector:
  inmunidad y At. Esp. desde la Gen 5, antes solo atraían en los dobles; Hedor
  hace retroceder desde la 5). Sin nada en combate: Iluminación, Fuga, Metal
  Pesado y Metal Liviano.
- **Habilidades**: descripción de X/Y igual (3 corregidas, `ABILITY_DESC_GEN5`)
  y notas de lo que cambió en la Gen 5 para contextos 3-4 (`ABILITY_NOTES`:
  Hedor, Robustez, Pararrayos, Colector, Más/Menos, Piel Tosca).
- **Cómo funciona cada habilidad** (0.15.0, `how` de cada habilidad:
  [[desde, hasta, texto]], Gen 3-5): los `desc` de Pokémon Showdown por
  generación (`tools/showdown_abilities.js` → `sd_abilities_<gen>.json` en la
  carpeta de Showdown, una generación por proceso) traducidos A MANO en
  `tools/ability_mechanics_es.json` (220 textos; clave: 12 primeros del SHA-1
  del inglés; si falta uno, la construcción para), con las convenciones de los
  movimientos. A mano (`ABILITY_HOW_FIX`): Fuga (Bulbapedia: huye siempre de
  los salvajes, aunque esté atrapado) y las que Showdown despacha con "No
  competitive use" (Recogida y Hedor en la 3-4, Iluminación, Recogemiel: "En
  combate no hace nada"). Fuera de combate (`field`, `ABILITY_FIELD`, curado
  de Bulbapedia; en la Gen 3, solo Esmeralda salvo Recogida, Hedor,
  Iluminación e Inmunidad). Conceptos (`mk`: {clave de `mechanics`: desde
  qué generación}, `ABILITY_MECH`). Probado que ningún texto pierde frases al
  ordenarlo (`HowTextTest`) y que las 164 tienen texto en cada generación
  (`AbilityHowTest`).
- **Zonas** (0.16.0, `zones` del JSON: por juego, [{n, s, o, ms: [{m, o, r:
  [[pid, %, nv1, nv2, "cond"]], p: [huecos del día]}]}], `zones_of`): de los
  encuentros de PokeAPI (Blanco 18, Perla 13), sin lo que no se repite
  (estáticos, regalos, intercambios, errantes, las casillas de Feebas). Cada
  fila, con sus condiciones como fichas "tipo:valor" (s estación, t momento,
  n Nacional, g ranura GBA, r Pokéradar, w aparición masiva, k el del día del
  Jardín Trofeo, h grupo del árbol de miel); los huecos del día (Gran
  Pantano, Jardín Trofeo), aparte. La construcción comprueba que en cada
  combinación cada tabla suma 100 % (o 0: en invierno, Ciudad Teja, Ruta 8,
  Pantano Teja y la hierba oscura de la entrada de la Torre Duodraco no
  tienen). Las partes de un sitio con todo igual, juntas ("sótanos 1 a 3");
  las que no tienen nombre, por sus niveles ("interior (Nv. 37-40)").
  Nombres de las partes, a mano (`ZONE_AREA_ES`): Castillo Ancestral A
  1F-S1, B S2-S5 (tras la Torre Duodraco, 7 medallas: orden 265, Gamer
  Guides), C S6 y laberinto, D el fondo (Bulbapedia, Serebii, veekun). Desde
  cuándo: el orden de la disponibilidad (`LOC`, `PEARL_LOC`, `PEARL_AREA`) y
  lo que pide cada forma (Surf, cañas, Miel, la Supercaña tras la historia).
  Contrastado: Blanco/Negro con las tablas de huecos de shinyfinder (17 de 17
  iguales, con estaciones y niveles); Perla con pokebip (Surf de todas las
  rutas; Ruta 210 por la mañana, de día y de noche). Bosque Blanco (no está
  en PokeAPI): los de la disponibilidad, como "según quién viva". Las
  apariciones masivas de Blanco, como nota (no se sabe el %). EVs que da cada
  uno: los de PokeAPI por generación; en Blanco, Watchog da 1 de Ataque (2
  en Negro 2/Blanco 2, Serebii): `games.white.evs` (`GameJson.evFix`).
  Estaciones de Blanco (Bulbapedia, Serebii, pokemondb): primavera enero, mayo
  y septiembre; verano febrero, junio y octubre; otoño marzo, julio y
  noviembre; invierno abril, agosto y diciembre. Perla (Bulbapedia): mañana
  4:00-9:59, día 10:00-19:59, noche 20:00-3:59.
- **Qué aprende cada uno** (`learnsets.txt`): de `pokemon_moves.csv`, por
  juego (los 12 de las Gen 1-5, sin Colosseum/XD ni Stadium); formas: L nivel,
  M MT/MO, E huevo, B huevo con Bola Luminosa, T tutor, F al cambiar de forma
  (Rotom). Contrastado con los learnsets de Showdown por generación: en la 5,
  idénticos (salvo cómo agrupa las formas); en las demás, solo diferencias
  explicables (tutores de XD, formas de Deoxys, el Head Smash de Nosepass que
  está en los datos de HG/SS aunque no se pueda criar).
  Dudas suyas ya comprobadas: Ferroseed tiene Drenadoras como movimiento
  huevo YA en Negro/Blanco (no solo desde Negro 2/Blanco 2): PokeAPI
  (black-white), Serebii (padres "in Black & White": Snivy, Cottonee...) y
  pokemondb; en Blanco, padre Snivy/Servine/Serperior (Nv. 19/20, grupos Campo
  y Planta) o Cottonee (el del intercambio de Ciudad Esmalte es HEMBRA, según
  Serebii: hay que criar un macho; la app trata la especie, no el ejemplar).
  Barrera de Munna/Musharna: su único padre en Negro/Blanco es Glaceon (Nv.
  78; en Diamante/Perla no la aprende, desde Platino sí), y en Blanco no hay
  Eevee ni Glaceon: solo con Poké Transfer o intercambio (Serebii, pokemondb).
- **Objetos** (0.13.0, para el build; `items` del JSON): los de cada
  generación (Gen 2-5) según Showdown (`tools/showdown_items.js` →
  `sd_items_<gen>.json`; sin Poké Balls, fósiles, tesoros ni piedras), con su
  nombre de PokeAPI (Gen 2: Lazo Rosa y Cintalunares, de WikiDex; las bayas
  de la Gen 2 no tienen nombre en PokeAPI y no salen). Lo que hacen con la
  potencia, CURADO en `ITEM_POWER` (por generación: los de tipo ×1,1 en la
  Gen 2-3 y ×1,2 desde la 4; Incienso Marino ×1,05 en la 3; en la Gen 2 el
  Colmillo de Dragón no hace nada y la Escama Dragón sí; gemas ×1,5 en la 5;
  Bola Luminosa: At. Esp. ×2 hasta la 3, también Ataque desde la 4...) y
  COMPROBADO con el código de Showdown al construir (si no cuadra, para).
  También la potencia de Lanzamiento, Don Natural de las bayas y el tipo de
  las tablas y los discos. Los movimientos llevan `sf` (efecto secundario,
  Gen 5: lo que potencia Potencia Bruta). Las descripciones de los objetos en
  castellano empiezan en X/Y: no se enseñan (solo lo que hacen con la
  potencia, en palabras de la app).
- **Orden de la aventura** (`ord`): cada lugar tiene su número (`LOC` en
  Blanco, `PEARL_LOC`/`PEARL_AREA` en Perla); el progreso por medallas
  (`Progress` en `Query.kt`) corta en 50, 80, 100, 150, 190, 230, 250, 284 y
  310 (de 0 a 8 medallas) EN TODOS LOS JUEGOS: los lugares de cada juego se
  numeran dentro de esos tramos (tras la historia, 400 o más; +500 si algo de
  antes solo vale después).
- **Cuándo acaba la historia** (0.16.5, `games.<juego>.story` y `region`):
  Blanco, al vencer a N y a Ghechis; al salir de casa, Carrasco Encina da la
  Nacional (WikiDex, Bulbapedia). Perla, al ser Campeón; la Nacional, con los
  150 primeros de Sinnoh vistos (Manaphy no cuenta), del Profesor Oak en el
  laboratorio de Serbal, Pueblo Arena (Bulbapedia, WikiDex).
- **Intercambios de sexo fijo** (0.19.2, `Breeding.TRADE_SEX`, en Kotlin: son
  dos): en Blanco, el Cottonee "Fluffee" de Ciudad Esmalte es HEMBRA (Modesta,
  ya sabe Drenadoras) y el Munchlax "Gorge" de Pueblo Arenisca es MACHO
  (Serebii, "In-Game Trades"); con su familia si no sale de otra forma
  (Whimsicott, Snorlax). De padre, un macho de Cottonee solo criándolo
  (guardería, con un macho de su grupo huevo o Ditto: `maleAccess`). En Perla
  ningún intercambio es la única forma.
- **Lo que sabe un salvaje** (0.19.2, `WildMoves` en `BreedRules.kt`): Gen
  3-5, los cuatro últimos movimientos que habría aprendido subiendo hasta su
  nivel (Bulbapedia). El Recordador de Movimientos pide una Escama Corazón en
  Ciudad Loza (Blanco) y Ciudad Pradera (Perla) (WikiDex); en Blanco, una
  mujer de Ciudad Fayenza da una al día y los Luvdisc llevan una el 50 %
  (Bulbapedia).
- **Lo que dice de los IV lo que se ve** (0.20.0, `model/IvDeduce.kt`):
  características de Diamante/Perla y Negro/Blanco (Bulbapedia,
  "Characteristic": el stat del IV más alto, empates por el PID, y su resto
  mod 5; los textos en castellano de la Gen 4-5); el juez de Blanco
  (Bulbapedia "Stats judge"; Smogon, "B/W Tips and Tricks"): Estación
  Engranaje tras los créditos, nombra todos los stats empatados en lo más alto,
  ese IV en 0-15 / 16-25 / 26-30 / 31 y la suma en 0-90 / 91-120 / 121-150 /
  151-186; las palabras, de WikiDex ("Ciudad Mayólica", Negro 2/Blanco 2): «Es
  ~ en ese aspecto» con bueno, bastante bueno, fantástico, inmejorable, y el
  potencial no está nada mal, superior a la media, excelente, extraordinario.
  La guardería da 1 de experiencia por paso, no da EVs y, con cuatro
  movimientos, al aprender uno olvida el primero (Bulbapedia, "Pokémon Day
  Care"); la experiencia por nivel, las fórmulas de Bulbapedia
  ("Experience"), el nivel 1 en 0.
- **El Metro Batalla** (0.21.4): todos a nivel 50, también los de menos
  (Bulbapedia, "Battle Subway"); las líneas normales, desde que se llega a
  Ciudad Mayólica (Smogon, "Battle Subway Article"); 3 Pokémon en los trenes
  simples, de especies distintas (una cría cada vez). Stat a nivel 50 =
  ⌊(2·base + IV + ⌊EV/4⌋)/2⌋ + 5 (y la naturaleza): IV pares e impares
  vecinos dan lo mismo si ⌊EV/4⌋ es par.
- **Reglas de la cría y la captura** (0.17.0, `model/BreedRules.kt`): IV
  heredados según PokéFinder (EggGenerator5/4: en Blanco 3 stats DISTINTOS,
  cada uno de un padre al azar; con recio, ese + 2; en DPPt el fallo de
  Smogon: 1.ª de 6, 2.ª sin PS, 3.ª sin PS ni Df, repetibles); Perla sin
  recios (desde HG/SS, Bulbapedia); Piedra Eterna 50 % (Perla: madre o Ditto;
  Blanco: cualquiera; Bulbapedia "Everstone", que da también Roggenrola y
  Boldore 50 %, Graveler 5 %; Perla, Geodude/Graveler 5 %); huevos cada 256
  pasos al 70/50/20 %; ciclos de 255 (Gen 4, uno de más) o 257 pasos (Gen 5),
  Cuerpo Llama la mitad (Bulbapedia "Egg cycle"); umbrales de sexo del PID;
  captura de The Cave of Dragonflies (Gen III/IV y Gen V, sin críticas);
  Sincronía 50 %, Gran Encanto 2/3; el Juez de IV en Blanco tras los créditos
  (Estación Engranaje), en Perla no hay. Bici: 8 pasos/s supuestos (medido
  por jugadores de 8 a 16-18).
- **Perla** (0.14.0): `availability()` es la misma función para los dos
  juegos (registros, generación, Pokédex regional, iniciales, fósiles, fase
  del incienso). Encuentros de PokeAPI (versión 13; Diamante, 12, para lo que
  se trae intercambiando) leídos por `dp_records`: el Pokéradar, las
  apariciones masivas, la Supercaña (Zona Combate) y todo lo de
  "story-progress-national-dex" van tras la historia (la Nacional); los días
  del Gran Pantano y del Jardín Trofeo, como nota; árboles de miel (la Miel,
  en Pueblo Aromaflor); la ranura GBA, `extra` (se enseña, no cuenta; se
  quita donde no cambia el Pokémon); el Surf fuera de combate con la 5.ª
  medalla (Fantina, que en Diamante y Perla es la 5.ª); Caña Vieja (Ciudad
  Jubileo) y Buena (Ruta 209). Curado: Giratina (no está en PokeAPI: Cueva
  Retorno, tras la historia), los fósiles (Coraza solo en Perla, desde el Kit
  Explorador de Ciudad Vetusta; los antiguos, con la Nacional), eventos fuera
  (Darkrai, Shaymin, Arceus, Manaphy), Regigigas fuera (hacen falta los Regi),
  las formas (las de Rotom llegan en Platino). Contrastado con la lista de
  altissimo1 (qué traer de Diamante, de Platino, de la ranura o de otros
  juegos): todo cuadra (`PearlTest`); Steelix sí sale salvaje (Isla Hierro).
  Nombres de lugares: WikiDex (los de España).
- **MT/MO y tutores en Perla** (`PEARL_TM`, `PEARL_TUTOR`, `move_sources`):
  la lista de Diamante y Perla de pokemondb/dittobase (la de Bulbapedia; la
  vieja de Serebii falla, p. ej. la MT42 es de la Zona Sobrevivir), con los
  requisitos de MO de altissimo1; si hay varias formas, la de antes primero
  ("también..."): Centro Comercial de Rocavelo (₽), Casino (fichas), Parque
  Batalla (PB, tras la historia), el coleccionista de partes de la Ruta 212.
  Si no está claro cuándo se llega a la del suelo (MT24, MT38), cuenta la de
  la tienda o el casino; en la duda, lo más tardío. La construcción comprueba
  que los tutores del juego son justo los curados (Cometa Draco, Ruta 210 con
  Treparrocas; los definitivos de los iniciales, Ruta 228).

## Mapa del código (`app/src/main/java/com/pokemetrics/app/`)

- `data/DexJson.kt`: el fichero de datos y su lectura (también movimientos,
  habilidades y juegos). `data/Learnsets.kt`: `learnsets.txt` (`Learnset`,
  `LearnMethod`, `Learner`).
- `model/HowText.kt`: las explicaciones en bloques (`HowBlock`: Lead, Points,
  Table, Names; `HowSpan`: negrita y enlaces `HowLink`); `HowText.of(dex, gen)`.
  `ui/moves/HowView.kt`: cómo se dibujan (y el cuadro de los estados).
- `model/MonLearn.kt`: `MonRoute` (una forma de que un Pokémon tenga un
  movimiento: corto para la tabla, `explain` para la ficha) y `MonLearn`
  (`routesOf`, `waysOf`, `admitted`). `MoveAccess.kt`: además `GameMoves` y
  `Breeding` (familias, madres, padres).
- `model/`: `Dex` (los datos, la tabla de tipos), `GameContext`, `Mon` (un
  Pokémon en un contexto) y `Resolver` (de los datos a los `Mon`; también sus
  evoluciones y las que le quedan), `Metric` (todo lo medible: ordenar y
  rangos), `Query` (búsqueda, orden y filtros; `Progress` con las medallas,
  `TextSearch`), `QueryChips` (los filtros puestos, como fichas que se quitan),
  `Columns` (`ListColumn`: cada columna posible, su cabecera, ancho, cómo se
  dibuja y qué enseña; `ListLayout`: las elegidas y en qué orden;
  `ColumnPreset`: juegos de un toque; `EvoText`: evoluciones en corto),
  `StateCodec` (guardar y recuperar), `Moves` (`Move`: un movimiento en una
  generación; `MoveCategory`, `MoveTarget`, `MoveTrait`, `MoveQuery`/`MoveSort`),
  `Learning` (lo que aprende uno, quién aprende algo, quién tiene una
  habilidad; `MoveIndex` para el filtro Aprende), `MoveFilters` (las piezas
  de los filtros de movimientos: `PowerCase`, `FixedDamage`, `MoveEffect`,
  `StatDir`/`StatKey`, `MoveFeature`, `AbilityBoost`, `TargetGroup`,
  `MoveStat`, `LearnWay`, `MonLearnWay`; `Effectiveness`), `Pick` (los filtros
  con/sin y `Mark`), `MoveQuery` (`MoveQuery`, `LearnerFilter`,
  `MoveSort`, `MoveEnv`: el juego de referencia, cómo se aprende cada uno y
  cuándo se tiene; `MoveFilterGroup` y sus fichas), `MoveAccess` (`Access`,
  `MoveRoute`, `MoveAccessCalc`), `AbilityQuery` (`AbilityEffect`,
  `AbilitySlot`, `AbilityIndex`/`AbilityInfo`: quién tiene cada habilidad y
  cuándo se consigue; `AbilityFilterGroup` y sus fichas), `TypeFacts`
  (`Defense`, `Partner`, `TypeFacts`, `TypeLore`: lo curado de cada tipo y
  las habilidades que cambian lo que le hace un tipo, `timesText`).
- `ui/DexViewModel`: el estado de toda la app (un solo ViewModel).
- `ui/list/`: la lista (`ListScreen`: barra, resumen y fichas de filtros),
  `Table` (la tabla: cabeceras que ordenan, filas, una celda por tipo de dato;
  el deslizamiento lateral es UN `ScrollState` para todas las filas, movido por
  un `scrollable` sobre toda la tabla), `Sheets` (ordenar), `ImagesDialog` (se abre
  desde Ajustes).
- `ui/columns/`: el editor de columnas: juegos de un toque, el orden (se
  arrastra por ≡; hecho a mano, filas de alto fijo) y el catálogo por grupos.
- `ui/filters/`: los filtros, en secciones plegadas (`FilterGroup` en
  `QueryChips`; cada ficha de `activeFilters` sabe su sección): cada una con
  su icono, su título y, debajo, lo que tiene puesto en palabras (o "Sin
  filtrar"), "Quitar" y la flecha; abierta, sus controles compactos: los
  tipos en UNA rejilla (un toque con, otro sin, otro nada), las debilidades
  en otra con "Débil a / Resiste / Inmune a", las medallas como tira, los
  rangos plegados en filas que se abren de una en una. Aplicados al momento.
- `ui/detail/`: la ficha, en un `HorizontalPager` sobre la lista de cuando se
  abrió: la cabecera (imagen sobre el degradado de sus tipos, selector propio
  Sprite/Animado/Arte y ✦ variocolor), stats, cambios entre generaciones,
  debilidades (una fila por multiplicador: ×4 ×2 ×½ ×¼ ×0), habilidades,
  familia evolutiva, en el juego, formas y datos.
- `ui/moves/`: `MovesScreen` (la tabla de movimientos; los filtros puestos en
  fichas; columnas "Efic." y "Med." cuando tocan), `MoveFiltersScreen` (sus
  filtros, con `FilterSection` y `SwitchRow` de `ui/filters/`) y
  `MoveDetailScreen` (con la tarjeta "En Pokémon Blanco"). `ui/abilities/`: `AbilitiesScreen` (con las fichas de
  los filtros), `AbilityFiltersScreen` y `AbilityDetailScreen`. `ui/detail/MovesCard`: los movimientos en la ficha.
- `ui/types/`: la sección Tipos: `TypesScreen` (los dos modos; la cobertura:
  tus ataques en una rejilla, contra cada tipo, qué tipo añadir, contra los
  Pokémon y quién te para), `DefenseContent` (el modo defensa), `TypeScreen`
  (la página de un tipo) y `TypeBits` (filas por multiplicador, colores de
  ataque y defensa). Lo marcado se guarda (`DexViewModel.coverage`,
  `defense`, `defenseMode`).
- `ui/components/`: piezas comunes (tipos, fases, secciones con acción en el
  título, fichas; `PokeImage`: una imagen de una lista de direcciones, píxel a
  píxel; `FastScroller`: la barra rápida, hecha a mano; `TopBits`: la barra de
  las secciones con su buscador y la ficha de lo buscado; `MoveBits`: icono de categoría dibujado, `TypeTag`;
  `Cards`: tarjeta partida para listas largas en LazyColumn y `MonRow`).
  `ui/theme/`: colores y tema.
- `ui/game/`: la sección Partida (`GameScreen`: las pestañas, `ZonesList`,
  Mis Pokémon con `MineCard` y `EvColumns`), `ZoneBits` (`ZoneCard`,
  `EvMixBar`, `AccessBadge`), `ZoneScreen` (la página de una zona),
  `ZoneFiltersScreen`, `ZonePickerScreen` (dónde entrena uno tuyo) y
  `EvTrainingCard` (el contador, en la página del build). `model/Zones.kt`:
  `ZoneMethod`, `Season`, `DayTime`, `GbaGame`, `ZoneScenario`, `ZoneTable`,
  `ZoneEvs`, `ZoneView`, `Zones`, `ZoneQuery`, `ZoneFilterGroup`. En
  `model/Build.kt`, además, `EvStep`, `ZoneRef` y `EvTraining`.
- Cría (0.17.0): `model/BreedRules.kt` (reglas por juego), `model/IvBreeder.kt`
  (`IvProblem`, `IvSolver`: la cría de IVs y su simulación), `model/BreedPlan.kt`
  (`BreedTarget`, `IvRange`, `BreedTimes`, `OwnedMon`, `BreedItems`, `PlanStep`,
  `PlanOption`, `BreedPlan`) y `model/BreedPlanner.kt` (`PlanInput`,
  `BreedPlanner.plan`); en el ViewModel, `plans`, `breedItems`, `breedTimes`,
  `planResult` (el plan abierto, en segundo plano) y `addMine`.
  `ui/game/PlanScreen.kt` (la página y `AddMineDialog`; `LookBox`, qué buscar).
  0.19.2: `StepLook` (qué buscar), `WildMoves`; en el planner, `Wild`,
  `Rule`, `stop`, `select`, `applyRule`, `conditions`, `states`, `whyFather`.
  0.21.0: `IvProblem.judgeMask/levelSeconds`, `IvSolver.checkCost`; en el
  planner, `LevelRead`, `levelRead`, `judgeNow`, `Judge.recipe`, `groups`,
  `recipeIntro`; en `PlanScreen.kt`, `RecipeCard`, `RecipeStageView`.
  0.21.1: `SureIv`, `UsefulBlock`, `UsefulColumn`; en el planner,
  `Judge.sureMask/usefulSure/sureIv/sureWith`, `groups` por naturaleza; en
  `PlanScreen.kt`, `SureLine`, `UsefulTable`. 0.21.2: `IvSolver.worth`,
  `decide(strict)`, `Judge.best(strict)`, `nearlyWhy`, `swapText`,
  `UsefulChild.note`. 0.21.3: `ChildVerdict.ivRanges`, `Judge.ivRanges`,
  `Build.childIvs/ivKnowledge/ivText`; `ui/game/IvBits.kt`. 0.21.4:
  `IvSolver.pen/evaluate/evalReal`, `Layer.r`, `IvProblem.minGainSeconds/
  minGainShare`; `BreedPlanner.plan` con `narrowable`/`narrowed`/`hours`;
  `Judge.eggRateNote`, `toWho`, `Planner.levelFor`; el Metro Batalla:
  `subwayNow`, `subwayTells`, `subwayCheck`, `LevelRead.subway`,
  `BreedTimes.subwaySeconds`, `SUBWAY_LEVEL`/`SUBWAY_BADGES`. 0.21.5:
  `Layer.act`, `outcome`, `dominates`, `decisionValue`, `evalState(greedy)`,
  `improve`, `evaluate`, `dropHarmful`, `GREEDY_SWEEPS`, `SAME` (sin
  `Layer.r` ni `evalReal`); `Judge.best` vota por la política en cada estado
  posible de los padres; `rowWhy`, `UsefulColumn.sure`, `UsefulBlock.whys`,
  `fmtSaving`, `fmtHours`. 0.21.6: `IvSolver.prepare/prepareFixed/optionsOf/
  checkCancel`, `levelCosts`, `distFast`, `Layer.eggCost`; `BreedPlanner.runAll`,
  `Planner.solvers`, `PlanInput.cancelled/copyWith`; en el ViewModel, `PlanKey`,
  `PlanReq`, `planRequest`, `planInput`, `planCache`, `planShown`. 0.21.7:
  `OneOffWay`, `oneOffParents`, `Parent.anySex/onlyIf/source`,
  `Combo.conditional`, `noParentsWhy`, `outOfSeason`; `ZoneView.radar`.
  0.20.0: `model/IvDeduce.kt` (`Characteristic`, `JudgeSaid`, `ChildSeen`,
  `LevelCheck`, `IvDeduce`); en el planner, `Judge.useful`, `read`, `checks`,
  `levelCheck`, `usefulNote`, `atBirth`; en `PlanScreen.kt`, `UsefulRow`,
  `ReadChip`, `CharacteristicPicker`, `JudgeInput`, `CandiesRow`.
- Fórmulas (0.19.0): `model/Formula.kt` (`StatFormula`, `FormulaVar`,
  `FormulaFn`, `Formula.compile`/`format`, `CompiledFormula`,
  `FormulaError`, `FormulaBook`, `FormulaInfo`, `FormulaColumn`,
  `ValueRange`, `FormulaStats`, `FormulaExample`); en `model/Columns.kt`,
  `SortKey`, `ColumnRef`, `FormulaRef`, `TableCol`. `ui/formulas/`:
  `FormulaScreens.kt` (la lista y el editor) y `FormulaBits.kt`
  (`FormulaRangeControl`, `DecimalField`, `FormulaHistogram`,
  `FormulaKeys`).
- `ui/settings/SettingsScreen.kt`: Ajustes (`ContextPicker`: juego o
  generación, inicial y fósil).
- `model/Battle.kt` (0.18.3): `Weather`, `BattleCond`, `Stages`, `BattleSetup`.
  `ui/builds/BattleBar.kt`: "En combate".
- `ui/builds/`: `BuildsScreen` (solo `BuildCard`), `BuildScreen` (la página: tabla de
  ataques, stats, `NatureGrid`, velocidad, cobertura con su estadística, "Le paran"), `BuildPickers`
  (elegir movimiento, objeto y Pokémon), `BuildBits` (`MonSearch`,
  `NumberField`, `itemEffect`). Ojo: `ui/builds`, no `ui/build` (el
  .gitignore ignora toda carpeta `build/`).
- `PokemetricsApp`: el cargador de imágenes (Coil 2, con GIF).

## Ahora mismo

- Versión **0.21.7** (`versionCode` 72; se publicó antes como 71 y se rehízo
  tras mirar las capturas: el de cualquier sexo, del lado del más probable; una
  cría igual al padre ya no es "mejor en todo"; el listón también al salir;
  "del Castillo Ancestral", "de la Ruta 18"; ARREGLO). Su pregunta (en catalán y
  castellano): el plan de Volcarona decía "No encuentro cómo conseguir los
  padres"; si podía criar con el Volcarona de nivel alto, el huevo de Larvesta
  o un Ditto (ver "LO QUE SOLO SE CONSIGUE UNA VEZ"). Sí: los tres; el plan no
  contaba con lo que se consigue una vez. De Claude: el sexo (escogerlo
  reiniciando, o con Ditto da igual), el Pokéradar en Perla (Ditto), y por qué
  no hay padres cuando no los hay. Espera que la pruebe.
- Versión **0.21.6** (`versionCode` 70; se publicó antes como 68 y 69 y se
  rehízo tras mirar las capturas: la de "Recalculando…" salía ya calculada,
  ahora con lo que pedía él, que tarda lo bastante; y en gris todo lo de antes
  del cambio en la cabecera, no solo el número; ARREGLO). Su queja (en castellano,
  con captura de lo que pide de su Ferrothorn): el plan tardaba 10 min, el
  número cambiaba al rato y se recalculaba al volver a entrar (ver "LO QUE
  TARDA EL CÁLCULO"). De Claude: cuánto lleva calculando, lo de antes del
  cambio en gris, esperar a que acabe de escribir, lo que no cambia el plan
  no lo rehace. El repo: él lo vuelve a privado cuando se reinicien los
  minutos de GitHub (el 1 de diciembre). Espera que la pruebe.
- Versión **0.21.5** (`versionCode` 67; se publicó antes como 66 y se rehízo
  tras mirar las capturas: lo que tarda, en horas hasta 100 h, "≈ 50 h" y no
  "2 días de juego", igual que lo de cada cría; ARREGLO). Sus preguntas (en
  castellano, con capturas de su guardería): por qué una hembra At/Df/Vel
  era mejora, por qué un macho con At y PS bastaba, por qué uno igual que su
  padre pero Grosero no; "¿tan difícil es hacer este sistema bien?"; y la
  columna del recio aunque esté siempre (ver "LO QUE DE VERDAD AHORRA CADA
  CRÍA"). Se le reconoce: el listón estaba mal pensado (se acumulaba); ahora
  la política se guarda y se cuenta de verdad. De Claude: el porqué bajo cada
  fila, lo que ahorra de 5 en 5 min, lo que queda en horas. El repo sigue
  PÚBLICO (vuelve a privado él cuando se reinicien los minutos, el 1 de
  diciembre). Espera que la pruebe.
- Versión **0.21.4** (`versionCode` 65; se publicó antes como 64 y se rehízo
  tras mirar las capturas: el juez y el Metro Batalla, cada uno lo suyo y
  seguidos; la receta dice qué se ve en el Metro Batalla y qué solo
  subiéndola; "20 %" sin partir; ARREGLO). Sus dos cosas (en
  castellano, con capturas de su plan de Ferrothorn: Grosera At/Df/DfE 31 +
  Sunkern Vel 0 con la Franja Recia): que la tabla pedía tres 31 para
  cambiar al Sunkern (ver "EL LISTÓN, CONTADO DE VERDAD": era un fallo) y
  que pedir DfE 30-31 tardaba mucho más que DfE 31 (ver "PEDIR MENOS NUNCA
  TARDA MÁS"); a media ronda, mirar las crías en el Metro Batalla, donde
  están a nivel 50 (ver "EL METRO BATALLA, A NIVEL 50"). Le confirmé lo del Sunkern: la Vel 0 es lo más difícil (no
  la dice el juez, y al azar 1 de 32), y con él y la Franja la tienen todas;
  enseguida se cambia por un macho Ferroseed (huevos al 50 %). De Claude:
  lo de los huevos dicho en la tabla, "(≈ N menos)", "al padre"; que a nivel
  50 un 30 y un 31 (y un 0 y un 1) dan lo mismo salvo con EVs impares entre
  4, y lo que ahorraría pedir así. El robot no arrancó (se acabaron los
  minutos gratis de GitHub del mes: ~1.200 min de Pokemetrics en noviembre,
  más Notic y el logbook); él puso el repo PÚBLICO hasta que se reinicien
  (el 1 de diciembre) y luego lo vuelve a privado. Espera que la pruebe.
- Versión **0.21.3** (`versionCode` 63; ARREGLO). Su queja (en castellano):
  las crías de «Cría nueva» no se guardaban bien en Tus Pokémon (IV,
  márgenes), y quiere ver sus 31 y su naturaleza desde la fila, sin entrar
  (ver "LO QUE SE GUARDA DE UNA CRÍA Y SUS IV DE UN VISTAZO"). De Claude: los
  seis IV (también los que no pide el plan, por el juez y la característica),
  nivel 1, el "Si te la quedas, se apunta así", las casillas también en su
  página, Stats sin 31 de relleno, los EVs de la fila solo si entrena.
  Espera que la pruebe.
- Versión **0.21.2** (`versionCode` 62; ARREGLO). Su pregunta (en castellano,
  con captura): por qué le valía una hembra con Df y DfE si es lo mismo que su
  madre cambiando At por Df (ver "LO QUE CASI NO CAMBIA NADA"). Se le explicó:
  casi es lo mismo (1 min de 43 h), y la app ya no lo da por bueno. De Claude:
  el umbral de lo que compensa, la nota de las que casi no cambian nada, el
  porqué al descartar (cambiar uno por otro, sumar lo que el otro ya tiene, la
  naturaleza que casi no cuenta). Espera que la pruebe.
- Versión **0.21.1** (`versionCode` 61; se publicó antes como 60 y se rehízo
  tras mirar las capturas: la naturaleza al lado de todas sus filas, que van
  seguidas; ARREGLO). Su queja (en castellano, con
  captura de su guardería: Huraña At+DfE con el Brazal Recio, Grosero DfE con
  la Piedra Eterna y Drenadoras): por qué no le valía un Grosero con At y DfE,
  ni uno con PS y Df, y que la lista de lo que sirve fuera más visual (ver "LO
  QUE TIENEN TODAS Y LA TABLA DE LAS QUE SIRVEN"). Se le explicó: el At lo
  tienen todas por el recio (ese macho = su padre); PS o Df sueltos ya sirven.
  De Claude: el At seguro sin marcar en «Cría nueva», el porqué al descartar,
  la tabla también en la receta y en «Cría nueva». Espera que la pruebe.
- Versión **0.21.0** (`versionCode` 59; se publicó antes como 58 y se rehízo
  con lo de la guardería y los IV como rango, pedidos mientras, y tras mirar
  las capturas: "lo más probable: un macho", "Ningún IV", "(por conseguir)";
  MENOR: lo que cuesta mirar cada IV y la receta). Pedida tras publicar la
  0.20.0, para después (ver "LO QUE CUESTA MIRAR CADA IV Y LA RECETA", "LOS
  DE LA GUARDERÍA" y "LOS IV COMO RANGO"). De Claude: el recio en el IV difícil
  de mirar (más que dejarlo al final, cuando se puede), subir solo las crías
  que aún pueden servir tras el juez, sin el juez todo se sube, sin caramelos
  la guardería, los Caramelos Raros en el cálculo, cómo se heredan los IV
  explicado, cada fase con lo que sirve y cómo mirarlo, el tiempo de cada
  caramelo en "Lo que tardas"; arreglado: la Escama Corazón no se guardaba.
  Espera que la pruebe.
- Versión **0.20.0** (`versionCode` 57; se publicó antes como 56 y se rehízo
  tras mirar las capturas: "de el padre", la nota de "A tener en cuenta" que
  ahora lleva a «Cría nueva»; MENOR: qué crías sirven y leer los IV de lo que
  se ve). Su petición (en castellano): no sabía qué esperaba la
  app al apuntar una cría; que dijera todo lo que sirve y los stats a nivel 1
  que descartan, si subirla de nivel o llevarla al juez; a media ronda, solo
  poner stats, naturaleza y sexo y que diga qué hacer, y contar sus Caramelos
  Raros para subirla y reiniciar (ver "QUÉ CRÍAS TE SIRVEN Y LO QUE VES AL
  NACER"). De Claude: cada cuántos huevos sale cada cría que sirve, la
  característica y lo que dice el juez como datos que se cruzan, a qué nivel
  se lee cada stat, el juez antes si ya está, la DfE que a tu alcance ya
  descarta en parte, "Algo no cuadra", los IV deducidos a Tus Pokémon.
  Espera que la pruebe.
- Versión **0.19.3** (`versionCode` 55; ARREGLO). Su queja (en castellano):
  con su Ferroseed con Drenadoras apuntado, el plan seguía pidiendo un
  Sunkern (ver "LO TUYO QUE SABE EL MOVIMIENTO HUEVO, EN EL PASO"). De
  Claude: la pregunta del sexo dentro del paso, y que las crías macho ya lo
  sabrán. Espera que diga si su Ferroseed es hembra o no tenía el sexo.
- Versión **0.19.2** (`versionCode` 54; se publicó antes como 53 y se rehízo
  tras mirar las capturas: "Padre: Cottonee, criándolo", el padre escogido
  con su Df 31 en la ficha de la cría, la línea del Recordador más corta;
  ARREGLO). Sus dos cosas (en
  castellano), criando un Ferrothorn con Drenadoras: la ficha decía Cottonee
  y el plan Sunkern (ver "EL PADRE DE LA FICHA Y EL DEL PLAN": criterios
  distintos y, además, el Cottonee de Blanco es hembra); y qué buscar en el
  Ferroseed que se atrapa (ver "QUÉ BUSCAR AL ATRAPAR"). De Claude: la regla
  de parada óptima con lo que ahorra (y, si no compensa, lo que ahorraría),
  "También lo saben" en la ficha, por qué ese padre en el plan, si el salvaje
  ya sabe el movimiento a su nivel, el Recordador y la Escama Corazón en "Lo
  que tienes", lo tuyo antes que atrapar otro si cuesta casi lo mismo; y el
  arreglo de Ditto con un macho de otra especie. Espera que la pruebe.
- Versión **0.19.1** (`versionCode` 52; se publicó antes como 51 y se rehízo
  tras mirar las capturas: la columna del rival, más ancha, para que quepa
  "Df 151 · DfE 136"; ARREGLO). Le propuse un cálculo de
  daño de verdad y eligió algo más simple: en la cobertura del build, elegir
  Pokémon defensores y que cuente su Defensa frente a su Def. Esp. (ver
  "CONTRA TUS RIVALES"). De Claude: varios rivales a la vez, guardados con
  el build; IV 31 al nivel del build; la arena en sus defensas; Psicocarga
  contra la Defensa; "los que más le paran" de un toque. Espera que la
  pruebe.
- Versión **0.19.0** (`versionCode` 50; se publicó antes como 48 y 49 y se
  rehízo tras mirar las capturas —el ✓ en verde, no en rojo de fallo; la
  fórmula nueva como columna tras los tipos, a la vista; de cuánto a cuánto,
  entre las especies en todas partes— y al añadir lo de la oculta; MENOR:
  tus fórmulas). Su petición (en castellano): filtrar stats de forma más
  inteligente, combinar varios con un mínimo, ordenar por una suma o por
  una fórmula suya (ver "TUS FÓRMULAS"); a media ronda, la oculta en el
  filtro de habilidades (ver "LA OCULTA EN EL FILTRO..."). De Claude: el teclado de stats, los fallos en palabras con
  "¿querías decir...?", la vista previa con histograma y los que más y
  menos, "Salen N de M", los ejemplos, las comparaciones y "si", y el puesto
  en la ficha de cada Pokémon. Espera que la pruebe.
- Versión **0.18.6** (`versionCode` 47; se publicó antes como 46 y se rehízo
  tras mirar las capturas: "Se puede entrenar" solo en Perla; ARREGLO). Su queja (en castellano):
  "Solo el golpe" y su inverso no daban el total; "un filtro y su inverso
  SIEMPRE debe dar el total". Hecho para toda la app (ver "UN FILTRO Y SU
  CONTRARIO" en "FILTROS CON Y SIN"): Solo el golpe, Potencia fija y Acierta
  siempre (tachados, también los de estado), la eficacia (los de estado,
  tachados entran), los mismos en el selector del build y "Sin
  intercambios" allí; las zonas (los EVs y "Se puede entrenar" aparte). De
  Claude: la prueba con todas las opciones de todos los filtros en todos los
  contextos, que lo vigila a partir de ahora. Espera que la pruebe.
- Versión **0.18.5** (`versionCode` 45; ARREGLO). Su lista (en castellano),
  pedida mientras se hacía la 0.18.4: un filtro de ataques simples (sin
  efectos secundarios y/o de potencia fija; ver "ATAQUES SIMPLES") y la barra
  de arriba siempre visible donde hay buscador (ver "MOVERSE"). De Claude: los
  dos filtros también en el selector de movimientos del build, todos con/sin
  allí; cuántos hay de cada. Espera que la pruebe.
- Versión **0.18.4** (`versionCode` 44; ARREGLO). Su lista (en castellano):
  la lista que se abre desde la cobertura del build, una copia encima que
  vuelve atrás y no toca la sección (ver "LA COPIA DE LA LISTA"); y "En el
  juego" en la cobertura por combinaciones (ver "EN EL JUEGO"). De Claude: la
  copia con su orden y sus fichas que se quitan, las fichas abiertas desde
  ella pasan por los suyos, también desde el modo defensa; el filtro plegado
  con lo puesto en una línea, también en la barra, la estadística y la
  copia. Espera que la pruebe.
- Versión **0.18.3** (`versionCode` 43; se publicó antes como 42 y se rehízo
  tras mirar las capturas: lo que hace cada cosa, en una frase que sigue
  debajo desde el principio; ARREGLO). Su petición (en
  castellano): en el build, poner lo del combate que cambie sus ataques, como
  la lluvia con un ataque de Agua, para ver la cobertura (ver "EN COMBATE").
  De Claude: solo lo que cambia algo de ese build; en Ataques y en Cobertura;
  Gravedad, Profecía, Gran Ojo, Carga, las pantallas del rival; sus subidas;
  la Velocidad con Nado Rápido (su Seismitoad) y el Pañuelo; el clima de su
  habilidad de primeras; Meteorobola elige el clima. Espera que la pruebe.
- Versión **0.18.2** (`versionCode` 41; se publicó antes como 39 y 40 y se
  rehízo tras mirar las capturas: en las filas, uno tuyo sin habilidad dicha
  no enseña la primera; "Descártala" dice si el padre al que sustituiría es
  el único con un stat bueno; ARREGLO). Su lista (en castellano):
  "Cría nueva" que diga si descartarla o no, sin meterla en Mis Pokémon al
  descartarla (ver "CRÍA NUEVA"), y Mis Pokémon que quepa (ver "EN
  FILAS"). A media ronda, los objetos de la cría mal repartidos (ver
  "OBJETOS RECIOS"). De Claude: "Mira su PS" con qué hacer en cada caso, lo
  que queda antes y después, quitar al padre sustituido, lo marcado de la
  cría como lo que se sabe de sus IV, los IV en "?" al apuntar uno tuyo, las
  filas de los builds. Espera que la pruebe.
- Versión **0.18.1** (`versionCode` 38; se publicó antes como 37 y se rehízo
  tras mirar las capturas: las preguntas antes del plan, "Cauta (no vale)",
  lo que no usa el plan solo con lo que tardarías de más; ARREGLO). Su lista (en castellano):
  el plan de cría más listo con lo tuyo (su Tympole con Bomba Fango, su
  Seismitoad), el objeto recio que no salía y la ficha de la cría en dos
  fichas (ver "MÁS LISTO CON LO TUYO" y "LA FICHA DE LA CRÍA"). De Claude:
  las preguntas de un toque, el padre al que se le enseña, "Lo tuyo que no
  usa el plan", lo de la preevolución, los 16 PB. Espera que la pruebe.
- Versión **0.18.0** (`versionCode` 36; se publicó antes como 35 y se rehízo
  tras mirar las capturas: la rueda de Ajustes en línea, más ligera; las
  opciones de juego en una línea; MENOR: la barra de arriba nueva y Ajustes). Su petición (en castellano): el buscador como botón que cambia la
  barra, siempre limpio, y que vuelva la barra normal al buscar o salir; una
  sección de Ajustes para lo que se toca poco (el juego, el inicial); una
  limpieza de toda la interfaz (ver "LA BARRA DE ARRIBA Y EL BUSCADOR" y
  "AJUSTES"). De Claude: lo buscado como ficha bajo la barra, arrastrar la
  lista también busca, las medallas y el juego de las MT en Ajustes, las
  medallas de las zonas en una línea, subtítulos más cortos. Espera que la
  pruebe.
- Versión **0.17.3** (`versionCode` 34; ARREGLO). Su petición (en
  castellano): que el texto de los buscadores no se vea al cerrar el teclado
  (ver "LOS BUSCADORES DE ARRIBA"). De Claude: lo buscado sigue filtrando
  (no se pierden los resultados). Espera que la pruebe.
- Versión **0.17.2** (`versionCode` 33; ARREGLO). Su petición (en
  castellano): elegir el caso de los ataques de potencia variable en el build
  (ver "ELEGIR EL CASO"); a media ronda, las dos bolas de tipo para filtrar
  la cobertura por combinaciones (ver "FILTRAR POR TIPO"; se rehízo como
  `versionCode` 33). De Claude: la media como un caso, Meteorobola con su
  tipo, Terremoto contra Excavar y compañía, la estadística de lo filtrado,
  el título de los pasos sin icono en su sitio. Espera que la pruebe.
- Versión **0.17.1** (`versionCode` 31; ARREGLO). Su lista (en castellano):
  el ✓ del Litwick que no salía y cómo apuntar uno con un movimiento huevo
  (ver "APUNTAR LO QUE TIENES"). De Claude: la Piedra Eterna con ✓, la
  habilidad desconocida en su página. Espera que la pruebe.
- Versión **0.17.0** (`versionCode` 30; se publicó antes como 29 y se rehízo
  tras mirar las capturas: "en lugar del padre", "At bueno", lo que cuesta
  cada cosa en positivo, las otras formas "sin Cuerpo Llama", las capturas
  "con una Ultra Ball", la app ya no dice que calcula IV; MENOR: el ayudante
  de cría). Su petición (en castellano), ver "AYUDANTE DE CRÍA". Espera que la
  pruebe.
- Versión **0.16.5** (`versionCode` 28; ARREGLO). Su pregunta (en castellano):
  qué diferencia hay entre "Durante la aventura", "Tras la historia" y "En la
  Pokédex regional", y que quede claro en la app (ver "FASES Y POKÉDEX
  REGIONAL"); y, a media ronda, que el buscador se limpie al tocarlo (ver "LOS
  BUSCADORES DE ARRIBA"). De Claude: la tabla "Cuándo y de dónde" con casillas
  que filtran, cuándo acaba la historia en cada juego y la nota en la ficha de
  los de fuera. Espera que la pruebe.
- Versión **0.16.4** (`versionCode` 27; ARREGLO). Su lista (en castellano):
  los buscadores (ver "LOS BUSCADORES DE ARRIBA"). Se entrega con la 0.16.3,
  que no llegó a contarse. De Claude: atrás con el teclado fuera solo lo
  esconde; la ✕ deja el teclado puesto para escribir otra cosa. Espera que la
  pruebe.
- Versión **0.16.3** (`versionCode` 26; se publicó antes como 25 y se rehízo
  tras mirar las capturas: las vitaminas que le sobran, tachadas en gris, no
  en rojo, que se confundía con los PS; ARREGLO). Su petición (en
  castellano): tocar una combinación de la cobertura del build lleva a la
  lista con sus Pokémon (ver "BUILDS"). De Claude: en Tipos solos, a los que
  tienen ese tipo; la lista sin los demás filtros (también desde Defensa); y
  del banco, con objetivo de EVs, los botones de la zona ordenados (los que le
  van bien, primero) y las vitaminas, plumas y bayas marcadas. Espera que la
  pruebe.
- Versión **0.16.2** (`versionCode` 24; se publicó antes como 23 y se rehízo
  tras mirar las capturas: los totales por Pokémon no cabían, ahora en miles;
  "<1 %" en la velocidad; ARREGLO). Su lista (en castellano):
  la estadística debajo de la cobertura del build (media, total,
  desviación...) y, a media ronda, ordenar las filas de más a menos daño
  (ver "BUILDS"). De Claude: "Por Pokémon" en la estadística, cuartiles y
  coeficiente de variación, y la velocidad frente a los de aquí (del banco).
  Espera que la pruebe.
- Versión **0.16.1** (`versionCode` 22; ARREGLO). Su petición (en
  castellano): en la cobertura del build, "no solo poner el mejor sino
  resaltar el que es": el ataque que da lo de "Mejor", recuadrado en cada
  fila. De Claude (del banco): el objetivo de EVs de los tuyos (ver
  "PARTIDA"). Espera que la pruebe.
- Versión **0.16.0** (`versionCode` 21; se publicó antes como 20 y se rehízo
  tras mirar las capturas; MENOR: la sección Partida con Mis
  Pokémon y las zonas). Su lista (en castellano): la calculadora de IV no
  (prefiere mandarme capturas); "zona de Mis Pokémon y contador de EV" (ver
  "PARTIDA"); y lo grande, todas las apariciones de Blanco y Perla por sitio,
  desde cuándo se llega, y el buscador de zonas de entreno con mucho ajuste.
  De Claude: juntar builds y Mis Pokémon en Partida; los botones del
  contador con lo que suma cada uno; vitaminas, plumas y bayas; la estación
  de este mes por defecto; una fila por tabla distinta; EVs por combate;
  "Cuánto sale" en la ficha del Pokémon; Watchog en Blanco (1 de Ataque).
  Arreglado al mirar las capturas: la hierba oscura de la Ruta 1 necesita
  Surf (Scraggy pasa de 0 a 3 medallas); la mezcla de EVs junta 1 y 2 del
  mismo stat ("100 % solo Ataque", no "61 % solo Ataque · 39 % solo
  Ataque"); el nombre de la zona arriba y la parte debajo; "1 EV".
  Espera que la pruebe.
- Versión **0.15.0** (`versionCode` 19; MENOR: cómo funciona cada
  habilidad). Pedida a media ronda de la 0.14.0, para justo después en otra
  release. Ver "CÓMO FUNCIONA CADA HABILIDAD". De Claude: "Fuera de combate",
  "Conceptos", "En otras generaciones" y el texto detallado también en la
  ficha del Pokémon. Espera que la pruebe.
- Versión **0.14.0** (`versionCode` 18; MENOR: Pokémon Perla). Ver "PERLA".
  Espera que la pruebe.

- Versión **0.13.1** (`versionCode` 17; ARREGLO). Su lista (en castellano):
  la potencia de los ataques que no son "tan simples", con un criterio por
  grupo (ver "POTENCIA QUE NO ES UNA SOLA EN EL BUILD"); la columna "Mejor"
  en la cobertura del build; y su duda de por qué Ida y Vuelta no cambiaba
  con el factor Ataque/At. Esp. (no es un error: es el lado fuerte, ×1;
  ahora lo dice). De Claude: los casos en fichas con cuántos Pokémon de aquí
  caen en cada uno, Meteorobola con su tipo en cada clima, Experto en cada
  cifra, ordenar por "Mejor". Espera que la pruebe.
- Versión **0.13.0** (`versionCode` 16; MENOR: la sección Builds). Ver
  "BUILDS". Empezada sola tras publicar la 0.12.0, como pidió. De Claude: la
  lista de builds guardados (duplicar, borrar con deshacer), la tabla de
  ataques con ×4 y ×¼, de dónde sale cada número, cómo lo aprende (o que no),
  lo que la habilidad hace a veces como interruptor, Poder Oculto según los
  IV, Acróbata/Lanzamiento/Don Natural/Sentencia según el objeto, la rejilla
  de naturalezas, el nivel 50 de primeras, la cobertura con la potencia de
  cada ataque contra cada tipo o combinación, "Le paran", los objetos que le
  mejoran sus ataques primero y la llave de la ficha del Pokémon; arreglado:
  Technician se llama Experto (en el filtro de movimientos ponía "Técnico").
  Espera que la pruebe.
- Versión **0.12.0** (`versionCode` 15; MENOR: tipos dobles en la
  calculadora). Ver "TIPOS DOBLES". Empezada sola tras publicar la 0.11.0,
  como pidió. De Claude: "Contra dos tipos" en la página de cada tipo, tocar
  una combinación abre Defensa, las tablas de las explicaciones con columnas
  a la medida. Espera que la pruebe.
- Versión **0.11.0** (`versionCode` 14; MENOR: la cobertura con un Pokémon y
  las explicaciones legibles). Su lista (en castellano): ver "COBERTURA CON UN
  POKÉMON" y "EXPLICACIONES LEGIBLES". De Claude: lo de daño fijo no cuenta,
  Poder Oculto aparte, "Sin intercambios", el ataque de cada tipo, los estados
  explicados al tocarlos. Pidió que, al publicarla, empiece SOLO la siguiente:
  "contemplando dobles tipos en la calculadora de tipos" (0.12.0).
- Versión **0.10.0** (`versionCode` 13; MENOR: cómo lo aprende cada Pokémon).
  Sus preguntas (en castellano): Ferrothorn y Drenadoras en Blanco (sí se
  puede: Snivy de padre) y Musharna y Barrera (solo con un Glaceon de fuera);
  su lista: "un lo aprende, o lo aprende sin intercambios... que quede claro
  cómo lo aprende" (ver "CÓMO LO APRENDE ESE POKÉMON"). De Claude: la columna
  "Cómo" con el padre, "Med." del Pokémon elegido, la ficha del movimiento
  con la explicación, el padre en la ficha del Pokémon, "Sin intercambios"
  también en la lista de Pokémon y ordenar por "Cómo". Espera que la pruebe.
  Desde esta ronda, el informe lleva SIEMPRE el enlace de descarga directa
  del APK (suyo: "¿ya no me das links de descarga?"):
  `https://github.com/pcabuti/pokemetrics/releases/download/v<versión>/Pokemetrics-<versión>.apk`.
- Versión **0.9.0** (`versionCode` 12; MENOR: el modo defensa y la página de
  cada tipo). Su lista (en castellano): el modo defensa en Tipos (ver "TIPOS →
  DEFENSA") y la página de cada tipo al tocarlo (ver "LA PÁGINA DE CADA
  TIPO"). De Claude: para empezar, los tipos solos ordenados; con qué tipo
  combinarlo; los Pokémon así con la habilidad que lo cambia; lo que cambia en
  la otra tabla; en la página, lo que lo hace distinto por generación, sus
  habilidades y "Combinarlo". Espera que la pruebe.
- Versión **0.8.0** (`versionCode` 11; se publicó antes como 10 y se rehízo al
  ampliar la ronda; MENOR: cómo funciona cada movimiento). Su lista (en
  castellano): las explicaciones de los movimientos, "toda la información
  relacionada con su efecto" (ver "CÓMO FUNCIONA CADA MOVIMIENTO"), y, a media
  ronda, todos los filtros en positivo (ver "TODO FILTRO EN POSITIVO") y los
  filtros de las habilidades (ver "FILTROS DE HABILIDADES"). De Claude: "Conceptos" (los estados y tocar el suelo,
  por generación), "En otras generaciones", Muro Mágico en las trampas, los
  textos curados (Salpicadura, Remolino y Rugido en la Gen 1, Poder Oculto en
  la 2) y "Lo aprende" que se puede dejar sin marcar. Espera que la pruebe.
- Versión **0.7.0** (`versionCode` 9; MENOR: los filtros con/sin en toda la
  app). Su lista (en castellano): filtrar movimientos por los que aprende un
  Pokémon, por cada forma (ver "LO APRENDE UN POKÉMON"), y que todo filtro se
  pueda pedir o excluir (ver "FILTROS CON Y SIN"). De Claude: "Antes de
  evolucionar" (del banco), los movimientos huevo heredados en la ficha y en
  el filtro Aprende, "Filtrarlos" desde la ficha, cuántos de cada forma, la
  leyenda de los tres estados arriba de los filtros, las fases del juego como
  opciones con/sin (ahora se puede pedir "solo tras la historia") y quitar
  "No hace contacto" (es "Hace contacto" tachado). Espera que la pruebe.
- Versión **0.6.0** (`versionCode` 8; MENOR: filtros de movimientos). Su
  petición (en castellano), ver "FILTROS DE MOVIMIENTOS". De Claude: las
  circunstancias agrupadas en dos (del usuario o el rival / del combate), con
  la lista de movimientos de cada una al marcarla; la columna de eficacia y
  ordenar por ella; cuándo se tiene cada movimiento en Blanco (nivel, MT y
  dónde, tutor, cría con padre) para el filtro de medallas, la columna "Med."
  y la tarjeta de la ficha; las habilidades que lo potencian; a quién va;
  "no fallan nunca". El "Solo MT/MO" de antes pasa a "Cómo se aprende"
  (se recupera lo guardado). Espera que la pruebe.
- Versión **0.5.0** (`versionCode` 7; MENOR: movimientos y habilidades). Su
  petición (en castellano): "iteración de base de datos... la totalidad de las
  habilidades (hasta gen 5), y la totalidad de los movimientos hasta gen 5
  también. Que tengan su propia página" (ver "MOVIMIENTOS Y HABILIDADES" y
  "Los datos"). De Claude: dos secciones nuevas abajo; ficha de movimiento con
  cambios por generación, MT/MO por juego y quién lo aprende; habilidades
  descritas y tocables en la ficha del Pokémon; sus movimientos en la ficha;
  filtro Aprende (del banco) y "Ver en la lista"; juego a elegir sin juego en
  el contexto. Espera que la pruebe.
- Versión **0.4.0** (`versionCode` 6; MENOR: la sección Tipos). Su petición
  (en catalán): la calculadora de tipos, de momento la cobertura (ver
  "TIPOS → COBERTURA") con iconos y colores de tipo de una web (ver "ICONOS Y
  COLORES"). De Claude: la barra de secciones abajo (Pokémon, Tipos); con qué
  tipo tuyo das cada superefectivo; contra los Pokémon reales y "Te paran"
  (toca uno y abre su ficha); "Para empezar" sin nada marcado; lo normal en
  discreto; los iconos también en la ficha y en la rejilla de los filtros.
  Espera que la pruebe.
- Versión **0.3.2** (`versionCode` 5; ARREGLO). Su queja tras la 0.3.1 (en
  catalán, con capturas de los filtros): "¿te parece cuidado, bonito y
  entendible esto? Cúrratelo de verdad. Organiza bien las cosas, que parece
  que estén vomitadas". Era cierto: seis rejillas de 17 tipos, fichas
  enormes con huecos. Hecho: las capturas del robot (ver "Verificar"), los
  filtros de cero (ver el mapa), y repasado todo con capturas: la tabla con
  letra grande (se cortaban las cifras), el recuento de la lista bajo el
  juego (sin franja vacía), fichas de filtros propias, en la ficha la tabla
  de cambios entre generaciones (junta las iguales, resalta lo que cambia) y
  la barra de arriba con nombre y posición. Espera que la pruebe.
- Versión **0.3.1** (`versionCode` 4; ARREGLO). Su petición (en catalán): "Fes
  una iteració únicament de UI/UX. Currat-ho." Todo de Claude: ver "MOVERSE"
  arriba; además, en la lista, cuántos salen (de cuántos) y los filtros en
  una sola línea (el orden ya lo dicen las cabeceras), el teclado se aparta
  al buscar o desplazarse, estado vacío con icono; en la ficha, la cabecera
  nueva y las debilidades por multiplicador, los stats y el total alineados;
  en los filtros, el índice y "Quitar (n)" por sección. Espera que la pruebe.
- Versión **0.3.0** (`versionCode` 3; MENOR: las columnas, un sistema nuevo).
  Su petición: "las columnas de stats limpias una encima de la otra" (antes el
  nombre, los tipos y la fase iban encima de los stats en cada fila) y "permite
  editar las columnas visibles" (p. ej. solo Ataque; o evoluciones, EVs,
  subida de nivel). Hecho: la tabla (ver "LA LISTA ES UNA TABLA") y el editor
  (icono de columnas en la cabecera, o ⋮ → Columnas de la lista). 38 columnas
  en 8 grupos. De Claude: ordenar tocando la cabecera; juegos de un toque
  (Stats, Combate, Entrenar, Evolución, Cría, En la partida); filas a rayas;
  columna de lo que se ordena teñida; "Débil a" (los tipos en tres letras, ×4
  con borde); "Med." (medallas que hacen falta en Blanco); "Etapa" 2/3;
  "Evos" (evoluciones que le quedan; así entendí su "cantidad de
  evoluciones"); barritas de color de los stats, que se pueden apagar. Nuevas
  métricas: nivel al que evoluciona, evoluciones que le quedan, % de machos.
  Espera que la pruebe.
- Versión **0.2.0** (`versionCode` 2; MENOR: las imágenes, un sistema nuevo).
  Su petición: imágenes de los Pokémon, de varios tamaños según dónde (ver
  "IMÁGENES" arriba). En la lista, el icono de menú sobre el número; en la
  ficha, en grande, con fichas para elegir: sprite del juego de la
  generación, animado (Gen 5), arte oficial y variocolor; iconos también en la
  familia evolutiva y en las formas. De Claude: "Imágenes sin conexión" (⋮).
  Pidió WikiDex como fuente: se usó PokeAPI (mismas imágenes de los juegos,
  ordenadas por juego y tamaño, con direcciones fijas). Espera que la pruebe.
- Versión **0.1.0** (`versionCode` 1), la primera. Su petición: el listado de
  todos los Pokémon hasta la Gen 5 con stats base y muchos filtros y
  ordenaciones; contexto de Pokémon Blanco o sin juego (con generación);
  "de momento" sin movimientos. Espera que la pruebe y diga.

## Banco de ideas

Toda idea que salga, suya o tuya, va aquí; se quita si la rechaza o se hace.

- FÓRMULAS, lo que falta: usarlas también en los movimientos (potencia ×
  precisión, PP...) y en los builds (stats de verdad a nivel 50 con sus IV y
  EV: "Vel con Pañuelo"); variables de lo que aprende ("sabe Terremoto") y
  de los tipos (cuántos le hacen ×2 de un tipo); ordenar por dos (empates);
  compartir una fórmula en un texto; "puesto" también en la lista.
- AJUSTES, lo que podría ir ahí: el modo claro u oscuro a mano; qué imagen se
  ve en las fichas (sprite, animado o arte) para todos; los tiempos de la cría
  (`BreedTimes`) por defecto; copia de seguridad de Tus Pokémon, builds y
  planes (exportar e importar en un fichero).

- CRÍA, lo que falta (de la 0.17.0): varios movimientos huevo de padres
  distintos (cadenas combinadas; ahora: un padre que los sepa todos, o uno
  con una cadena de una cría); Poder Oculto de un tipo como objetivo (sus IV
  pares/impares); variocolor (Masuda); ganar los PB de los objetos recios
  (tiempo en el Metro Batalla); la habilidad oculta de una hembra del Dream
  World; Ojo Compuesto para la Piedra Eterna; legendarios y estáticos
  (reiniciar); la tasa de encuentros de cada zona (ahora, un tiempo por
  combate); Nidoran y
  Volbeat (la cría sale de dos especies); bebés con incienso; Tus Pokémon por
  juego (ahora cuentan todos en el juego del contexto).

- METRO BATALLA (de Claude, propuesto en la 0.18.2, él aún no ha elegido):
  los rivales de verdad. Cada entrenador saca 3 (individuales) de una lista
  fija de su clase, con objeto, ataques, naturaleza y EVs (Bulbapedia "List
  of Battle Subway Trainers"); los Jefes (Fero), siempre el mismo equipo.
  Elegir al que te sale y ver sus posibles con el daño en los dos sentidos
  contra tus builds (% de PS, golpes); y qué sets de todo el metro le ponen
  en apuros a tu equipo. También propuestos: equipos de 3 (debilidades y
  cobertura juntas), copia de seguridad, los combates de la historia
  (líderes, Alto Mando, N y Ghechis) contra tu equipo.
- BUILDS, lo que falta: el daño de verdad contra un Pokémon concreto (sus
  stats, su habilidad, % de PS que quita, golpes para debilitarlo; con los
  rivales de la 0.19.1 ya hay dónde ponerlo); los rivales con sus EVs,
  naturaleza o su habilidad (Levitación, Absorbe Agua, Sebo...), o un build
  tuyo como rival;
  equipos de builds (3 o 6, para la Metro Batalla) con sus debilidades y su
  cobertura juntas; DV y experiencia de stats en la Gen 1-2; comparar dos
  builds; en la velocidad, Viento Afín, Impulso y sus subidas de Velocidad.
  En combate, lo que no está: Chapoteo Lodo e Hidrochorro, Ayuda (dobles), la
  quemadura, Fijar Blanco/Foco Energía, el clima que pone el rival en la
  Velocidad de él.
- Las descripciones de los objetos (en castellano solo desde X/Y: habría que
  contrastarlas como las de los movimientos).

- Efectos de los movimientos fuera de combate (MO, Teletransporte, Excavar
  como Cuerda Huida, Dulce Aroma, Ovocuración/Batido para dar PS...) y lo de
  Ladrón/Antojo con los objetos de los salvajes.

- Los otros "Ver en la lista" (ficha del movimiento, de la habilidad, página
  de cada tipo) siguen poniendo el filtro en la sección: podrían abrir una
  copia como la de la cobertura (0.18.4).
- MOVIMIENTOS, lo que falta (suyo): columna y filtro "nº de MO que aprende",
  ordenar por ello; columnas de movimientos en la lista (aprende X: sí/no).
- Movimientos de evento (PokeAPI no los tiene; Showdown sí, "S").
- Cadenas de cría enteras en la explicación (ahora: el padre y cómo lo sabe
  él; si lo hereda, de quién, pero no la cadena completa).
- CRÍA, de la 0.21.7: reiniciar el encuentro único también por la naturaleza
  y los IV (no solo el sexo; con Sincronía delante); "atraparlo tal cual" de un
  encuentro único (ahora, solo de las zonas); contar con las apariciones
  masivas de hoy, los árboles de miel, la Zona Safari (Gran Pantano), el Jardín
  Trofeo y la ranura GBA; evolucionar el bebé que solo se consigue una vez
  (Riolu, Munchlax) dentro del plan; avisar de que la primera Larvesta que nace
  ya tiene Cuerpo Llama (la madre o el padre, en la guardería, no la ayudan).
- CRÍA, de la 0.21.5-0.21.6: guardar los planes calculados en el móvil (para
  que sobrevivan a que Android cierre la app; ahora solo mientras está
  abierta); sin la pareja "sin Piedra Eterna" cuando la tienes (siempre es
  más lenta: ≈ 15 % menos de cálculo, pero sale en «Otras formas»); lo que
  cuesta cada cosa en paralelo; una barra de progreso de verdad; en la
  receta, el porqué de cada fase como en la tabla; avisar cuando lo que pide
  casi no cambia nada en lo que tarda.
- CRÍA, de la 0.21.4: en «Lo que quieres», avisar de que a nivel 50 un 30 y
  un 31 dan lo mismo (con los EVs que vaya a tener) y proponer el rango;
  juntar varias crías en un viaje al Metro Batalla; contar en el cálculo el 30 aparte del 31 (padres con
  30 de verdad, y mirar el 30 solo de las que serían la buena, como dice la
  nota); el tiempo del plan en el móvil (ahora se calcula dos o tres veces
  si hay stats "30-31").
- CRÍA, de la 0.21.0: leer los IV de un salvaje a su nivel (se atrapan
  altos: muchos se ven sin subirlos) en "qué buscar al atrapar"; la receta con
  otras ramas (no solo lo más probable); mirar con los stats a nivel 1 antes
  del juez (descarta gratis) en el cálculo.
- CRÍA, de la 0.20.0: el tipo de su Poder Oculto como otra pista (dice la
  paridad de los IV; quién lo dice en Blanco, por comprobar);
  todos los stats (no solo los que pides) para afinar la característica y el
  juez; recordar lo apuntado de una cría al cerrar el cuadro; los EVs si ya ha
  combatido (con el contador).
- CRÍA, de la 0.19.2: que el plan cuente también criar un padre macho de uno
  que solo llega hembra (el Cottonee de Ciudad Esmalte con un Audino macho);
  las reglas de los dos salvajes que dependan de lo que salga en el primero
  (ahora, al apuntarlo, se rehace); escoger también al criar el padre de una
  cadena; ver el juez de "Cría nueva" al apuntar un salvaje ("¿esta vale?");
  el nivel del salvaje para saber si sabe el movimiento (ahora, el más bajo
  de su zona).
- En la ficha del Pokémon, también lo que aprende antes de evolucionar (como
  pestaña de sus movimientos).
- "Lo aprende" con varios Pokémon (un equipo: lo que aprende alguno / todos).
- Los tutores de Negro 2/Blanco 2 (con su sitio), si llega ese juego.
- Filtros de movimientos guardados con nombre ("mis coberturas"), y la
  eficacia contra un Pokémon concreto (con su habilidad: Levitación...).
- En la ficha del Pokémon, filtrar sus movimientos con los mismos filtros.
- Más juegos de contexto: Verde Hoja, Zafiro, SoulSilver (los suyos).
- Poké Transfer: qué se puede traer de sus juegos de la Gen 4 a Blanco; y el
  Parque Compi, de los de GBA a Perla.
- Perla: elegir si cuentan Platino y HG/SS (o la ranura GBA) como
  intercambio; el Subsuelo (qué sale en cada sitio, las partes para la Ruta
  212); dónde está cada incienso.
- Habilidades: ordenar la lista (por cuántos la tienen, por medallas) y la
  columna "Med."; en la ficha de la habilidad, sus "qué hace" como fichas que
  abren la lista filtrada.
- Comparar dos o tres Pokémon lado a lado.
- Equipos: guardar equipos y ver sus debilidades en conjunto.
- Favoritos / marcar los que ya tiene en su partida (más allá de Mis Pokémon).
- Imágenes: el sprite de espaldas y las diferencias de hembra; elegir qué se
  ve en la lista (icono o sprite) y su tamaño.
- Vistas guardadas con nombre (sus propios juegos de columnas, además de los
  de un toque), y que cada vista recuerde su orden y filtros.
- Elegir el ancho de las columnas de texto (Dónde, Habilidades...).
- Capturas también de las hojas (ordenar, juego): salen en otra ventana y
  PixelCopy de la actividad no las ve.
- Mantener una fila de la lista: vista rápida del Pokémon sin abrir la ficha.
- Recordar en la ficha qué imagen prefiere (sprite, animado o arte) para todos.
- TIPOS, más herramientas (él: "hi hauran totes les ajudes pertinents"): la
  tabla de tipos entera, cobertura de un equipo (debilidades compartidas),
  cobertura con un Pokémon concreto (sus tipos de ataque probables), en el
  modo defensa elegir los tipos de un Pokémon buscándolo, tener en cuenta
  habilidades en la cobertura (Levitación, Absorbe Agua...), excluir Pokémon
  por debajo de un total de stats en "Te paran".
- ZONAS, lo que falta: lo que dan las manchas además de Pokémon (plumas en
  las sombras de los puentes, gemas y piedras en el polvo); las apariciones
  masivas de Blanco con su %; cada árbol de miel; las casillas de Feebas;
  las zonas de Verde Hoja, Zafiro y SoulSilver cuando lleguen esos juegos;
  un mapa de cada región.
- MIS POKÉMON, lo que falta: las casillas de IV también en los padres de la
  ficha de la cría y en "En la guardería ahora"; guardar los stats que vio al
  nacer (para volver a leerlos al subirla); el Repartir Experiencia en el contador; sus IV
  (que me manda en capturas) guardados con fecha; el nivel que sube al
  combatir.

## Historial

- 0.1.0 — la primera: lista de los 649 (+ formas) con stats, contexto de juego
  (Pokémon Blanco) o generación, filtros, ordenaciones y ficha.
- 0.2.0 — imágenes: iconos en la lista, sprite/animado/arte oficial/variocolor
  en la ficha; imágenes sin conexión.
- 0.3.0 — la lista como tabla de columnas limpias; elegir y ordenar columnas
  (38, por grupos, juegos de un toque); ordenar tocando la cabecera.
- 0.3.1 — solo interfaz: barra rápida, ficha deslizable con cabecera de color,
  volver resaltando el último, filtros con índice, transiciones.
- 0.3.2 — los filtros rehechos (secciones plegadas con resumen, una rejilla de
  tipos, controles propios), la tabla con letra grande, cambios entre
  generaciones en tabla; capturas de pantalla del robot para revisar.
- 0.4.0 — sección Tipos con la calculadora de cobertura (y qué tipo añadir);
  barra de secciones abajo; iconos y colores de tipo de los juegos de ahora.
- 0.5.0 — movimientos y habilidades (559 y 164 hasta la Gen 5) con su tabla,
  su ficha y quién los aprende/tiene; los movimientos y habilidades en la
  ficha del Pokémon; filtro Aprende.
- 0.6.0 — filtros de movimientos: eficacia contra tipos, potencia que cambia
  (agrupada), efectos, números, características, habilidades que los
  potencian, cómo se aprenden y cuándo se tienen en Blanco (medallas; ficha
  "En Pokémon Blanco").
- 0.7.0 — filtros con/sin en toda la app (pedir o excluir cada opción); filtrar
  movimientos por los que aprende un Pokémon y cómo (también antes de
  evolucionar); movimientos huevo heredados por las evoluciones.
- 0.8.0 — cómo funciona cada movimiento, con todo detalle y por generación
  (Showdown, traducido); conceptos (estados, tocar el suelo); en otras
  generaciones; todos los filtros en positivo; filtros de las habilidades.
- 0.9.0 — modo defensa en Tipos (qué le hace cada tipo, con qué combinarlo, los
  Pokémon así); la página de cada tipo, que se abre tocando cualquier tipo.
- 0.10.0 — cómo aprende cada Pokémon cada movimiento en Blanco (columna "Cómo",
  ficha del movimiento explicada, padre de los movimientos huevo); "Sin
  intercambios" en "Lo aprende un Pokémon" y en "Aprende" de la lista.
- 0.11.0 — cobertura con un Pokémon (solo sus tipos de ataque) y tipos tachados
  que no se recomiendan; las explicaciones de los movimientos ordenadas, con
  tablas, negritas y enlaces.
- 0.12.0 — tipos dobles en la cobertura (contra cada combinación, las de los
  Pokémon o todas; recomendación contando combinaciones); "Contra dos tipos"
  en la página de cada tipo.
- 0.13.0 — sección Builds: Pokémon con habilidad, objeto, nivel, naturaleza,
  IV y EV; sus 4 ataques con la potencia final (×4 … ×¼, STAB, objeto,
  habilidad, Ataque/At. Esp.); cobertura por tipo o combinación y quién le
  para. Objetos de la Gen 2-5 en los datos.
- 0.13.1 — en el build, la potencia que no es una sola, por grupos de casos
  (media contra los de aquí, multiplicador, la normal y la doble, a tope, la
  tabla de PS...); la columna "Mejor" en su cobertura.
- 0.14.0 — Pokémon Perla como segundo juego: disponibilidad, Pokédex de
  Sinnoh, medallas, MT/MO y tutores, guardería, inicial; la ranura GBA aparte.
- 0.15.0 — cómo funciona cada habilidad, con todo detalle y por generación
  (Showdown, traducido); lo que hacen fuera de combate; conceptos; en otras
  generaciones; el detalle también en la ficha del Pokémon.
- 0.16.0 — la sección Partida: Mis Pokémon con su contador de EVs (y los
  builds); las zonas de Blanco y Perla (todo lo que sale en cada sitio, por
  estación u hora, desde cuándo se llega) y el buscador de zonas de entreno.
- 0.16.1 — en la cobertura del build, el mejor ataque de cada fila,
  recuadrado; el objetivo de EVs de los tuyos (aviso al llegar, quién le
  sobra).
- 0.16.2 — la estadística de la cobertura del build (media, total, cuartiles,
  desviación, por fila o por Pokémon); ordenar sus filas por daño; la
  velocidad frente a los de aquí.
- 0.16.3 — tocar una combinación de la cobertura del build abre la lista con
  sus Pokémon; con objetivo de EVs, los que le van bien primero y las
  vitaminas, plumas y bayas marcadas.
- 0.16.4 — los buscadores guardan el texto (no se borra al buscar ni al salir
  del campo) y el teclado sale solo al abrirlos.
- 0.16.5 — los filtros de fase y de Pokédex regional explicados (la tabla
  "Cuándo y de dónde", cuándo acaba la historia); el buscador se limpia al
  tocarlo.
- 0.17.0 — el ayudante de cría (Partida → Criar): lo que quieres y lo que
  tienes, y el plan más rápido paso a paso (capturas, Piedra Eterna, Cuerpo
  Llama, padre de los movimientos huevo, la cría de IVs resuelta con qué crías
  quedarse), con lo que cuesta cada condición.
- 0.17.1 — al apuntar uno tuyo, su habilidad y los movimientos huevo que sabe;
  lo tuyo que usa el plan (Cuerpo Llama, Piedra Eterna), con su ✓.
- 0.17.2 — en el build, el caso de cada ataque de potencia variable se elige
  (el peso del rival, atacar segundo, el clima, el turno...) y es el que
  cuenta en la tabla y la cobertura; filtrar las combinaciones de la
  cobertura con dos bolas de tipo.
- 0.17.3 — los buscadores, sin teclado, se ven vacíos (lo buscado sigue
  filtrando).
- 0.18.0 — la barra de arriba nueva en las cinco secciones: la lupa la vuelve
  un buscador limpio y lo buscado queda en una ficha; Ajustes (el juego o la
  generación, el inicial y el fósil, las medallas, las columnas, las
  imágenes); una limpieza de textos y de las medallas de las zonas.
- 0.18.1 — el plan de cría pregunta lo que falta de lo tuyo (sexo,
  habilidad) y lo usa mejor (padre al que enseñar, lo que no usa y por qué);
  el objeto recio siempre dicho; la cría en dos fichas, una por padre.
- 0.18.2 — "Cría nueva": apuntas lo que ves al nacer y el plan dice si
  quedártela (en lugar de quién), si es la buena o qué mirar; los objetos de
  la cría repartidos de verdad (el recio en quien aporta el IV, la piedra en
  el otro); Mis Pokémon en filas compactas.
- 0.18.3 — en el build, "En combate": el clima (y lo que hace a cada ataque),
  Gravedad, Profecía, Carga, las pantallas del rival y sus subidas, solo lo
  que cambia algo; la tabla, la cobertura y la velocidad lo cuentan.
- 0.18.4 — tocar una combinación de la cobertura del build abre una copia de
  la lista encima (atrás vuelve; la sección no cambia); "En el juego" en la
  cobertura por combinaciones.
- 0.18.5 — filtros de ataques simples (solo el golpe, potencia fija), también
  al elegir un movimiento del build; la barra de arriba ya no se esconde.
- 0.18.6 — todo filtro y su contrario dan el total (tachado es todo lo demás);
  en las zonas, "Se puede entrenar" aparte de los EVs; una prueba que lo
  comprueba con todos los filtros.
- 0.19.0 — tus fórmulas: cuentas con los stats (At + Vel, máx(At, AtE) +
  Vel...) para ordenar la lista, como columna y para filtrar (que lleguen a
  tanto); editor con teclado de stats, fallos en palabras y vista previa;
  en la ficha, lo que da cada una y el puesto. La habilidad pedida en los
  filtros: con la oculta, solo normal o solo oculta.
- 0.19.1 — en la cobertura del build, "Pokémon": tus rivales, cada uno una
  fila, con su Defensa y su Def. Esp. (la más baja ×1, la otra × la baja / esa).
- 0.19.2 — el plan de cría dice qué buscar al atrapar cada padre (con cuál
  quedarse, cuántos cumplen, lo que ahorra) y por qué ese padre; la ficha,
  los demás padres posibles; el Cottonee de Blanco es hembra (de padre,
  criándolo); si el salvaje ya sabe el movimiento a su nivel, o el Recordador.
- 0.19.3 — el paso del padre dice arriba por qué tu Ferroseed que sabe
  Drenadoras no vale (hembra: solo pasa el padre) o pregunta si es macho.
- 0.21.7 — el plan de cría cuenta con lo que se consigue una vez (el huevo de
  Larvesta, el Volcarona del Castillo Ancestral, regalos, intercambios,
  fósiles) y, en Perla, con el Pokéradar (Ditto); si no hay padres, dice por
  qué.
- 0.21.6 — el plan de cría, mucho más rápido (≈ 5 veces en un hilo, y en
  varios a la vez); se para si cambias algo, espera a que acabes de escribir,
  no recalcula al volver si nada ha cambiado y dice qué es de antes del cambio.
- 0.21.5 — la cría decide con lo que de verdad ahorra cada cría (mejor en
  todo, sí; cambiar unas cosas por otras, solo si compensa); la tabla enseña
  el IV del recio en cada fila y por qué sirve cada una.
- 0.21.4 — la política de la cría se calcula ya con el listón (el padre de
  otra especie se cambia con poco: los huevos salen más a menudo); pedir un
  stat "30-31" nunca tarda más que "31" (si compensa, va a por el 31 y lo dice);
  las crías se pueden mirar en el Metro Batalla, a nivel 50.
- 0.21.3 — las crías se guardan con todo lo que se sabe de sus seis IV (a
  nivel 1); sus IV y su naturaleza, de un vistazo en Tus Pokémon, en su
  página y al apuntarla.
- 0.21.2 — una cría solo se queda si compensa de verdad (0,5 % de lo que
  queda); las que casi no cambian nada, dichas; al descartar, si solo reparte
  lo mismo de otra forma.
- 0.21.1 — "Qué crías te sirven" como tabla: lo que tienen todas por el recio,
  arriba y fuera; por naturaleza, cada combinación que basta, todas; al
  descartar una cría, por qué; el stat del recio, ya bueno en «Cría nueva».
- 0.21.0 — la cría cuenta lo que cuesta mirar cada IV (los 31, el juez; los
  demás, subiendo la cría; lo del recio, seguro) y "Cómo se hará, fase a
  fase": los padres, los objetos, lo más probable y cómo mirar las crías;
  "En la guardería ahora": el plan cría y juzga con los tuyos; los IV que
  quieres, como rango.
- 0.20.0 — "Qué crías te sirven" en el paso de la cría (la buena, en lugar de
  quién, cada cuántos huevos); "Cría nueva" lee los IV de sus stats, su
  característica y lo que dice el juez, y dice cómo saber lo que falta (subirla
  con tus Caramelos Raros y reiniciar, o el juez).
