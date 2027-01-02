# Changelog

Los cambios relevantes del proyecto se recogen en este fichero.

El formato sigue [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y el proyecto usa
[versionado semántico](https://semver.org/lang/es/). La versión de la app vive en `app.versionName`
de `gradle.properties`, y cada release se publica como GitHub Release con la etiqueta `v<versión>`.

## [Sin publicar]

## [0.3.1] - 2027-01-02

### Añadido

- Obligaciones de zona de control a la vista: el panel de combate las lista una a una (ficha, nación, dónde está y
  qué puede atacar) y tocar una lleva el mapa a la ficha y propone su combate. Si no se puede pasar de fase por
  ellas, el aviso dice cuántas quedan y cuál es la primera. En el tablero, sus objetivos llevan el borde
  discontinuo, aparte del resto de objetivos.

### Cambiado

- La tirada de combate propia se ve en grande en un popup sobre el tablero (#203): los dados de cada bando bajo
  su rótulo, del mayor tamaño que cabe (hasta 96 dp; en el panel siguen a 44/36 dp), el rótulo «Tirando los
  dados…» o «Empate: se repite» y, al parar, el mismo resultado que el panel. Un toque, «Atrás» o `Esc` durante la
  tirada saltan al resultado y después lo cierran; el panel sigue mostrándolo. Con «Ninguna» o «Reducir
  movimiento» sale con los dados quietos. Los combates de la IA y la repetición del turno de los demás no lo
  abren.

### Corregido

- Tirada de combate: el mapa ya no enseña el resultado mientras ruedan los dados. Antes, la ficha eliminada
  desaparecía del mapa en cuanto empezaba la tirada; ahora las bajas, las retiradas y los cambios de dueño se ven en
  el mapa cuando los dados se paran.
- Tirada de combate: la barra superior tampoco enseña ya el resultado mientras ruedan los dados. Los contadores de
  fichas de cada bando y el resumen de objetivos cambian cuando los dados se paran, a la vez que el mapa.

## [0.3.0] - 2027-01-01

### Añadido

- Esqueleto del proyecto Kotlin Multiplatform: motor `core` en Kotlin puro, interfaz `ui` en Compose
  Multiplatform y lanzadores para Android, iOS, escritorio y web con una pantalla de prueba.
- CI en GitHub Actions: lint, tests del motor con cobertura, build de iOS y build completo en macOS en
  las PR a `develop` (check `CI Gate`), `Tests & Lint` en las PR a `main` y flujo de releases.
- Documentación base: README, guía de contribución, arquitectura, registro de decisiones (ADR),
  licencia y este CHANGELOG.
- Modelo del mapa hexagonal en `core`: coordenadas axiales, terreno, ciudades, ríos, estrechos y
  territorios por nación, con formato JSON versionado y validación completa al cargar.
- Editor del mapa (`mapeditor`), una herramienta interna de escritorio para digitalizar el mapa sobre
  una imagen de referencia local: rejilla calibrable, pintado de terreno, territorios, ciudades, ríos
  y estrechos, y problemas del validador a la vista. En `core`, `MapDraft` y `MapJson.decodeDraft` para
  guardar y abrir mapas que todavía no son válidos.
- Catálogo de naciones, bandos y fichas en `core`, con formato JSON versionado, validación y
  comprobación cruzada con el mapa. Catálogo de Europa 1939 en `data/catalogs/europe-1939.json`
  (23 naciones y 152 fichas).
- Despliegue inicial, tabla de refuerzos por turno y refuerzos especiales opcionales del reglamento
  Avanzado en `core`, con formato JSON versionado y validación contra el catálogo y el mapa. Datos
  de la campaña de Europa en `data/setup/europe-1939.json` y razonamiento de cada cifra en
  `docs/diseno-refuerzos.md`.
- Mapa de Europa y el norte de África de 1939 en `data/maps/europe-1939.json`: 42 × 49 hexes,
  39 territorios con las fronteras de 1939, 278 ciudades (con las 36 ciudades objetivo), ríos,
  montañas y 8 estrechos. Lo escribe un generador reproducible en `tools/mapgen/` a partir de
  Natural Earth, de dominio público.
- Id estable de ciudad (`City.id`) en el mapa, con validación de formato y unicidad, búsqueda con
  `HexMap.cityHex` y comprobación de las ciudades de los refuerzos especiales contra el mapa.
- Estado de partida en `core` (paquete `game`): estado inmutable, acciones como datos, motor puro que
  devuelve el estado nuevo o un rechazo tipado, punto de extensión `Ruleset` para los reglamentos,
  generador de números aleatorios propio con semilla, replay y formato JSON versionado del estado y de
  la partida guardada. El estado inicial sale del despliegue, con una fase para colocar las fichas.
- Reglamento configurable en `core` (paquete `ruleset`): todas las reglas que difieren entre
  reglamentos como datos (combate, montaña, paso sobre fichas, transporte, orden de turno, conquista,
  victoria por ciudades, refuerzos especiales y entrada en guerra), con formato JSON versionado,
  validación contra mapa, catálogo y setup, y opciones para tomar un bloque entero de otro preset o
  seguir jugando tras el último turno. Presets Clásico y Avanzado de la campaña de Europa en
  `data/rulesets/`. Todos comparten una sola implementación, `StandardRuleset`, y la configuración se
  guarda entera con la partida (formato del estado en la versión 2).
- Secuencia de turno en `core`: despliegue y, en cada turno, las fases de refuerzos, movimiento,
  combate y fin de cada bando. Orden fijo o por iniciativa (un dado por bando, empates al revés que el
  turno anterior) tirada con el generador de la partida, guardado en el estado y anunciado con un
  evento al empezar cada turno (formato del estado en la versión 3). Calendario de la campaña en el
  setup (Europa: 18 turnos de cuatro meses, de septiembre de 1939 a agosto de 1945) y asientos de
  jugador para que un jugador lleve varios bandos.
- Movimiento en `core` (paquete `movement`): factor por tipo de ficha, ríos y montaña según el
  reglamento, una ficha por hex, paso sobre fichas propias según el reglamento y nunca sobre fichas de
  otro bando, y zonas de control de las fichas terrestres y navales en guerra. Estas detienen la ficha
  y dejan un combate pendiente. Cada ficha mueve una vez por turno, en su fase de movimiento. Entrar en
  el territorio de un neutral o de la URSS antes de su turno es una agresión de la diplomacia; los
  aviones solo entran donde aterrizan. Para la interfaz y la IA, el alcance y la ruta mínima de una
  ficha o de todas las de un bando, en unos 1,5 ms con el mapa real en JVM (formato del estado en la
  versión 4).
- Paquete de diseño en `docs/diseno/`: guía visual, tokens, pantallas y componentes, mapa de
  navegación, fichas, mapa de referencia, sus generadores y una copia estática de las pantallas
  (`export/`).
- Diplomacia y entrada en guerra en `core` (paquete `diplomacy`): la URSS entra en su turno o al ser
  invadida, EEUU entra en el turno 8 y refuerza en los territorios de su bando, y cada neutral entra al
  ser agredido y pasa al bando contrario del agresor según el catálogo. Cada entrada se emite como
  evento para el resumen de turno. La agresión es una operación que llamarán el movimiento y el combate.
- Conquista en `core` (paquete `conquest`): al cerrar su turno, un bando toma las ciudades enemigas que
  ocupa con fichas terrestres y, con el cerco del reglamento Clásico, las que rodea por tierra. Cada
  territorio (metrópoli y colonias por separado) se conquista al perder todas sus ciudades, y entonces
  se rinden las fichas terrestres de su nación que están en él. Se libera al recuperar una ciudad, que
  vuelve a su nación aunque la retome un aliado. Eventos para el resumen de turno y consultas de estado
  por territorio y nación y de ciudades por bando. El formato de la partida no cambia.
- Combate en `core` (paquete `combat`): superficie contra superficie (barcos contra terrestres en la
  costa), aire contra aire y ataque combinado de una ficha de superficie y una aérea. Los dos sistemas
  del reglamento son estrategias de la configuración: dado por suma de factores con el empate repetido
  y como mucho dos contra dos, o una tirada por ficha con el empate sin efecto y tiradas de eliminación
  en el orden declarado. Montaña y río según el reglamento, cada ficha combate una vez por turno,
  atacar a un neutral o a la URSS antes de su turno los mete en la guerra y la fase de combate no se
  cierra mientras una ficha detenida por una zona de control no haya atacado. Para la interfaz y la
  IA, las probabilidades exactas de cada combate antes de declararlo (formato del estado en la
  versión 5).
- Transporte en `core` (paquete `transport`): las fichas terrestres suben a barcos y aviones (andando
  por tierra hasta ellos en el mismo gesto), viajan con ellos y bajan junto a ellos, con la capacidad y
  el coste de subir y bajar del reglamento. Los aviones solo cargan y descargan en aeropuertos que
  controla su bando. Bajar en un neutral es una agresión, y bajar en zona de control enemiga obliga a
  combatir. Un transporte no sigue moviendo tras soltar carga, y si cae el transporte cae la carga. En el
  Avanzado, un barco en un estrecho deja cruzar a dos fichas terrestres por turno. Para la interfaz y la
  IA, los transportes a los que puede subir una ficha y dónde puede bajar (formato del estado en la
  versión 6).
- Victoria y fin de partida en `core` (paquete `victory`): al final de cada turno gana la coalición
  (el Eje, o los Occidentales con la URSS) que consigue la rendición del enemigo (todas sus naciones
  mayores con territorio conquistadas), lo aniquila, le triplica en fichas en juego o, en el reglamento
  Avanzado, controla las 10 ciudades clave o, desde el último turno, 20 de las 36 ciudades objetivo. La
  victoria aliada es conjunta, con el desglose de ciudades objetivo y fichas de cada aliado. Tras el
  último turno sin ganador, empate o, si se eligió al crear la partida, se sigue jugando sin tope. El
  resultado se guarda en el estado y la partida terminada no acepta más acciones (formato del estado en
  la versión 7).
- Retirada y avance tras combate en `core` (reglamento Avanzado): las perdedoras que sobreviven, ataquen
  o defiendan, se alejan de las fichas del otro bando por su terreno, sin meter a nadie en la guerra; a
  través de fichas propias si no hay hueco, que hacen un chequeo y se retiran también si lo fallan, y
  eliminadas si no tienen salida. El atacante vencedor puede avanzar a los hexes vaciados con una acción
  aparte y opcional (formato del estado en la versión 8).
- Despliegue y refuerzos en `core` (paquete `reinforcement`): cada bando coloca su despliegue en el turno 0
  y los neutrales los coloca el motor; en cada turno, el bando coloca los refuerzos de la tabla en los
  territorios de su bando y en los que ha conquistado, con los límites de país invadido, aeropuertos y
  costa. Los refuerzos que no se colocan se pierden, una nación conquistada no recibe hasta liberarse y
  los especiales del reglamento Avanzado (aplazamiento, ciudades clave y cambio de bando) se aplican al
  jugar. El formato de la partida no cambia.
- Relieve del fondo del tablero: `tools/mapgen` reproyecta el relieve sombreado con tintes de altitud
  de Natural Earth a la rejilla del mapa y lo trocea en baldosas PNG a tres niveles de zoom, con un
  manifiesto para la interfaz (`docs/formato-relieve.md`, ADR 0025). Ocupa unos 14 MB en los recursos
  del módulo `ui`, que ahora se empaquetan también en Android.
- IA heurística en `core` (paquete `ai`, ADR 0030): juega cualquier bando con cualquier reglamento, fase a
  fase y solo con acciones del motor. Coloca refuerzos en ciudades amenazadas y frentes, mueve para defender
  ciudades, formar líneas y avanzar a objetivos, reúne fichas para atacar, usa el transporte naval básico y
  ataca solo con probabilidad favorable, prefiriendo ciudades. No invade neutrales sin motivo ni adelanta
  entradas programadas. Tres niveles (`easy`, `normal`, `hard`) como datos, determinista con la semilla y
  con un presupuesto de trabajo por fase (`docs/ia.md`). El formato de la partida no cambia.
- Tablero en Compose (`ui/.../board`): relieve en baldosas cargadas bajo demanda y, encima, tintes de
  control, rejilla, costa y fronteras por lado de hex, frente entre bandos, ríos, lagos, zonas fuera de
  juego, montañas, estrechos, ciudades con su etiqueta, resaltados y fichas provisionales. Zoom y
  desplazamiento con gestos, rueda y teclado, niveles de detalle de la vista estratégica al detalle, y
  medición de rendimiento con un recorrido fijo y un tipo de build Android `benchmark` para medir el
  release (`docs/rendimiento-tablero.md`, ADR 0028). Colores y medidas salen de los tokens de diseño,
  y el estilo por bando y tipo de ficha de un fichero de datos.
- Regla de lados en la ADR 0007: en horizontal y en dos paneles, el mapa a la izquierda y los
  controles a la derecha.
- Flujo de la app fuera del tablero en las cuatro plataformas: splash, menú principal, nueva partida,
  ajustes, créditos y fin de partida, con navegación propia y «Atrás» del sistema, por gesto o con
  `Esc`. Nueva partida ofrece las campañas y los reglamentos de los datos, las opciones sueltas por
  bloque, el final tras el último turno, el bando de cada jugador (tú o la IA) y la dificultad de la IA.
  La partida elegida se abre en el tablero, con el despliegue inicial colocado de forma automática
  mientras no hay pantalla de despliegue.
- Tema de la app desde los tokens de diseño, con Barlow Condensed e Inter embebidas (SIL OFL 1.1).
- Ajustes persistentes en cada plataforma: sonido (se aplicará cuando haya audio), animaciones, idioma
  (español o inglés, con cambio al momento), tamaño del texto del 85 al 130 % y tramas de bando.
- Movimiento de fichas en el tablero (`ui/.../board/play`). Al tocar una ficha se resaltan sus
  destinos, con borde discontinuo los que la detienen en zona de control enemiga. Al tocar un destino
  se ven la ruta y la ficha fantasma; otro toque o «Mover» confirma. Se embarca tocando un transporte
  propio, y la carga se elige en el panel para desembarcarla en la costa resaltada. «Deshacer»
  funciona dentro de la fase de movimiento (ADR 0031). Mover que mete a una nación en la guerra pide
  confirmación. Por debajo del zoom de juego un toque solo acerca la cámara. Las fichas muestran si ya
  se movieron, su carga y si deben combatir. La partida trae un botón provisional para pasar de
  fase hasta que llegue el HUD.
- En `core`, `Transport.reachable` (alcance con la regla del aéreo con carga) y
  `Belligerence.withoutNewWars()` (rutas que no meten a ninguna nación en la guerra).
- HUD de partida (`ui/.../game/hud`). La barra superior muestra el turno, los meses del calendario, el
  bando activo y quién lo juega, las fases del turno y las fichas en juego de cada bando. El botón de
  siguiente fase avisa de las fichas sin mover y cierra solas las fases en las que nadie actúa. El
  panel muestra un resumen con las ciudades objetivo y un registro de toda la partida. Al tocar un hex
  se abre su detalle, y desde el resumen se abren los objetivos. En Ajustes se puede desactivar la
  confirmación al pasar de fase (ADR 0033). Sustituye al botón provisional de fase.
- En `core`, `TurnSequence.phasesOf` (fases de cada turno) y `Ruleset.closesItself` (fases que se
  cierran solas, la de fin en el reglamento estándar).
- Combates en el tablero (`ui/.../board/play`). Al tocar un hex enemigo resaltado se propone el ataque
  con las fichas propias vecinas (las obligadas primero, hasta el máximo del reglamento); tocar fichas
  propias y otros hexes enemigos las añade o quita. El panel muestra la probabilidad del motor (ganar,
  sin efecto y perder, con barra) y las bajas esperadas, o el motivo si el combate no es legal. Una
  ficha de superficie y una aérea contra un solo defensor forman un ataque combinado. «Tirar dados»
  anima los dados según el ajuste de animaciones y muestra cada tirada, el ganador, las tiradas de
  eliminación y las fichas eliminadas y retiradas. Si el reglamento pide chequeo a las fichas propias que
  cruza una retirada, el resultado dice el dado de cada una y si aguanta, se retira o cae. Los
  porcentajes de ganar, sin efecto y perder suman siempre 100. Tras ganar con retirada se propone el
  avance, que se puede cambiar de ficha o rechazar. Las obligaciones por zona de control se cuentan en el panel y
  tocarlas propone su combate. Atacar a una nación fuera de la guerra pide confirmación. Ni un combate
  ni un avance se pueden deshacer. Los controles del combate ocupan el panel del HUD, como los del
  movimiento (ADR 0031). «Atrás» y `Esc` descartan el combate que se está preparando o el avance
  propuesto, y tras un resultado equivalen a «Continuar». Una partida guardada con un avance pendiente lo
  vuelve a proponer al cargarla.
- En `core`, `Combat.openObligations` (obligaciones de zona de control abiertas), los eventos de agresión
  en `CombatPreview.Legal`, la cara del dado de cada tirada en `CombatRound` y `Ruleset.actionsIn(fase)`
  (qué acciones admite cada fase, para que la interfaz no compare ids de fase).
- Partidas guardadas en el dispositivo, en las cuatro plataformas. La partida se guarda al empezar, al
  final de cada fase y desde el menú de partida, en una sola entrada por partida que se borra al acabar.
  El menú principal muestra «Continuar», con la última partida, y «Cargar partida», con la lista: fecha,
  campaña, bandos, turno y reglamento. Cada partida se puede borrar. Una partida dañada o de una versión
  que no se lee aparece como no cargable, con el motivo, y no cierra la app (ADR 0034).
- Menú de partida, que se abre desde el botón de la barra del HUD: «Guardar partida», con cuándo se
  guardó, y «Salir al menú principal». «Atrás» y `Esc` lo abren y lo cierran, después de quitar la
  selección del tablero si la hay.
- En `core`, `GameJson.readSavedGame`, que lee una partida guardada sin lanzar excepciones.
- En `core`, la acción `LoseTurn`, con la que el turno de un bando se cierra solo para las partidas online: coloca
  lo pendiente, no mueve ni ataca y perdona los ataques obligatorios. Aún no se usa en ninguna pantalla.
- Módulo `:online` con la base de la partida online: interfaces de la partida y de la cuenta, el replay que
  comprueba cada envío, el veredicto y un repositorio y una cuenta en memoria. En `core`, la mezcla de semillas y
  la lectura y escritura de una lista de acciones. Aún no se usa en ninguna pantalla.
- Despliegue inicial y refuerzos jugables en el tablero. En las fases de colocación, el panel del HUD
  muestra la bandeja del bando: las naciones con fichas por colocar y, de la elegida, cuántas quedan de
  cada tipo. Al elegir un tipo se resaltan los hexes donde el reglamento deja colocar la siguiente ficha, y
  tocar uno la coloca. Sin tipo elegido, tocar un hex con fichas colocadas en la fase retira la última.
  «Deshacer» quita la última colocación y «Despliegue automático» coloca lo que falta sin cerrar la fase.
  El botón de fase no cierra el despliegue mientras quede algo colocable y pide confirmación antes de
  cerrar unos refuerzos sin colocar, que se pierden. Una partida guardada a mitad de una fase de
  colocación se retoma igual, y lo colocado antes de guardar se puede retirar (ADR 0035).
- En `core`, `Ruleset.placements`: las fichas que el bando activo puede colocar y los hexes donde el motor
  acepta cada una.
- La IA juega sola sus fases en la partida, despliegue y refuerzos incluidos: calcula fuera del hilo de
  interfaz y la capa «Turno de la IA» muestra qué bando juega, en qué fase, su progreso y sus jugadas, con
  cada jugada resaltada en el mapa al ritmo del nivel de animación. «Ir al final del turno» las muestra de
  golpe, el menú de partida y el reglamento las pausan y salir a mitad del turno de la IA la retoma desde
  el inicio de su fase en curso (ADR 0036).
- Reglamento en la app, en castellano e inglés: nueve capítulos escritos a partir de la configuración de
  reglas, con sus cifras, y las diferencias entre reglamentos marcadas en cada apartado. Se abre desde el
  menú principal, con un selector de reglamento, y desde el menú de partida, sobre el tablero y con las
  reglas de esa partida (ADR 0037).
- Ayuda en el tablero. Al tocar un hex al que la ficha seleccionada no llega, el panel de movimiento dice
  por qué (terreno, territorio, hex ocupado, demasiado lejos con el coste de la ruta más barata, o sin
  ruta), y al tocar una ficha que ya movió lo dice. El panel de combate muestra bajo cada ficha lo que la
  modifica (montaña, río, ataque combinado). «Ver regla» abre el capítulo correspondiente.
- En `core`, `Movement.explain` (por qué una ficha no puede acabar en un hex, con
  `MovementRejection.Unreachable` cuando ninguna ruta llega) y `Fighter.modifiers` con `CombatModifier`
  (las causas de los valores de cada ficha en un combate).
- Multijugador local por turnos (hotseat). En «Nueva partida» cada bando va a un jugador numerado o a la
  IA, y una persona puede llevar varios bandos. Cuando el turno pasa a otra persona, «Pasa el dispositivo»
  tapa el tablero hasta que confirma. También sale al empezar o al cargar una partida hotseat. La
  asignación se guarda con la partida y la lista de guardadas la marca como hotseat (ADR 0038).
- Edición de la ruta de un movimiento por etapas: «Cambiar ruta» en la vista previa fija hexes de paso, y
  el panel avisa cuando la ruta gasta un puente de estrecho (ADR 0040).
- Revisor automático de PR con PR-Agent y Gemini (`pr-agent.yml` y `.pr_agent.toml`): orientativo y fuera de
  `CI Gate`. Revisa al abrir la PR y responde a `/review`, `/improve` y `/ask`.
- Veredicto del revisor automático: tras cada revisión, PR-Agent deja una review de tipo comentario
  con «aprobación recomendada», «cambios recomendados» o «sin resultado», y el commit revisado. Es
  consultivo y no sustituye a la aprobación del revisor obligatorio.
- Escenarios en el formato del setup (versión 2): turnos de inicio y fin, región por territorios,
  naciones activas, estado inicial de ciudades y naciones y condiciones de victoria propias, con
  validación contra el catálogo y el mapa. La campaña de Europa es un escenario sin restricciones; la
  versión 1 se sigue leyendo.
- El motor juega los escenarios: empieza en su primer turno y acaba en el último, se juega solo en la
  zona de su región, arranca con sus dueños de ciudades y el estado de sus naciones, deja fuera las
  fichas y los bandos de las naciones que no participan y gana con sus condiciones de ciudades. Escenario
  de prueba en `data/setup/prueba-frente-oeste.json`, que la IA juega entero con los dos reglamentos.
  Una región vacía se rechaza.
- Retoques del mapa: `:mapeditor` los exporta a un fichero versionado que aplica `tools/mapgen` (ADR 0041).
- Escenarios en la interfaz: el tablero enseña el mapa completo con la zona jugable destacada y la cámara la
  encuadra, y «Nueva partida» da el periodo de cada setup y solo pide jugador para los bandos que juegan.
- Instaladores de escritorio (dmg para Apple Silicon, msi y deb) generados en la CI y adjuntos a cada
  GitHub Release, sin firmar; workflow `Desktop Packages` para probarlo a mano ([Publicación](docs/publicacion.md)).
- Módulo `:services` con interfaces propias para errores, analítica y configuración remota, y una
  implementación local que es la que usa la app sin Firebase (ADR 0047, `docs/firebase.md`).
- Nombre del juego, «Mesa de Mando: WWII» (ADR 0045), con la auditoría de propiedad intelectual y el
  inventario de créditos y licencias de terceros.
- Publicación en Google Play desde la CI: cada push a `release/x.y.z` sube el bundle firmado a la beta y el
  merge en `main` pasa esa misma build a producción ([Publicación](docs/publicacion.md)).
- Créditos y licencias lista las bibliotecas que se distribuyen con la app: licencia, versión y
  plataformas, más Skia, sus componentes y el runtime Java del escritorio. El build genera el listado
  desde Gradle y comprueba que no falte nada.
- Escenarios Francia 1940, Barbarroja 1941 y Norte de África 1941-1942, con su contexto histórico en «Nueva
  partida» y una tarea de equilibrio fuera de `check` (`:core:scenarioBalance`); el escenario de prueba pasa
  a `data-test/` y deja de ofrecerse.
- Tutorial guiado en «Reglamento y tutorial»: una partida corta de Francia 1940 contra la IA con pasos que
  explican y dejan probar desplegar, mover, combatir y reforzar, enlazados con el reglamento.
- «Cómo se gana» en «Nueva partida» y en el panel de objetivos: qué da la victoria inmediata, qué cuenta al
  acabar el último turno, con la meta de cada coalición, y cuándo hay tablas o se sigue jugando. Se escribe
  desde las condiciones de victoria de la partida elegida, en español e inglés.
- Textos de la ficha de Google Play en español, política de privacidad publicada con GitHub Pages y respuestas
  propuestas para las declaraciones de contenido ([Publicación](docs/publicacion.md#ficha-y-declaraciones)).
- Enlace a la política de privacidad en Ajustes, en la app de Android.
- Nombres de naciones, territorios, ciudades, escenarios y reglamentos, y descripciones de los escenarios, en
  inglés con la app en inglés ([formato](docs/formato-nombres.md)).
- Icono de la app en Android e iOS, gráficos y capturas de la ficha de Google Play y pantalla de carga nueva en
  Android.
- Historial de la partida desde el resumen: cada turno con las fases de todos los bandos, movimientos por
  tierra, mar y aire, embarques y desembarques, combates con sus tiradas, bajas y retiradas, despliegues y
  cambios de dueño, con filtros por bando y por tipo. Tocar una línea lleva el mapa a donde pasó y la marca.
  Al volver el turno a un bando de este dispositivo, una tarjeta resume lo que han hecho los demás hasta que
  se cierra.
- Tirada de combate con dados de hueso envejecido que ruedan con volumen y se paran en la cara que salió: cubos
  en el Clásico y dados de diez caras en el Avanzado, oscuros los del atacante y claros los del defensor. Cada
  empate repetido se ve rodar, y los dados quedan a la vista con el resultado. La tirada dura 900 ms, la mitad con
  animaciones rápidas, y no rueda sin animaciones ni con «Reducir movimiento» del sistema.
- Ritmo del turno de los demás, aparte de las animaciones: normal, lento (cada jugada se queda al menos un
  segundo, también sin animaciones) y paso a paso con «Siguiente». Se elige en Ajustes y durante el turno, y es
  el mismo ajuste. Solo cambia cuándo se ve cada jugada, nunca cuáles se juegan.
- Repetición sobre el mapa del último turno de los demás desde su tarjeta, con pausa, «Siguiente», ritmo y
  cerrar. Enseña las líneas del historial de cada jugada y no toca la partida. Es igual si el otro bando es la IA
  u otra persona en el dispositivo.

### Cambiado

- La app pasa a llamarse «Mesa de Mando: WWII» (ADR 0045): `applicationId` y bundle id de iOS
  `com.jesuslcorominas.mesademando.wwii`, instalador de escritorio `MesaDeMando-WWII`, paquetes de Kotlin
  en `com.jesuslcorominas.mesademando` y textos visibles; partidas y ajustes guardados se siguen leyendo.
- El nombre bajo el icono en Android y iOS es «MdM: WWII», porque «Mesa de Mando» salía cortado.
- El formato de partida de `GameJson` pasa a la versión 9: la partida guardada lleva, opcionales, los
  asientos de los jugadores y el perfil de la IA. La versión 8 se sigue leyendo.
- El formato de partida de `GameJson` pasa a la versión 10, con la acción de turno perdido. Las versiones 8 y 9 se
  siguen leyendo.
- El despliegue automático de la partida nueva se juega con acciones del motor, así que la partida
  guardada es estado inicial más acciones desde el principio.
- La partida nueva empieza en su despliegue inicial: la persona coloca sus fichas, y los bandos que no juega
  se despliegan solos con el despliegue automático.
- Las montañas del mapa de Europa salen del relieve de Natural Earth: un hex es montaña si su relieve
  es muy abrupto, o si una cordillera lo cubre y el relieve la confirma. Pasa de 151 a 152 hexes de
  montaña (ADR 0025).
- `DeclareCombat` declara una lista de hexes objetivo (`targets`) en vez de uno.
- La última fase del último turno ya no se rechaza: se cierra con su conquista y acaba la partida.
- Los presets del reglamento llevan el teatro en el nombre y en el id:
  `data/rulesets/europe-1939-classic.json` y `europe-1939-advanced.json`.
- El formato de los presets del reglamento pasa a la versión 2: la iniciativa lleva su dado.
- El reglamento se comprueba también contra el orden de turno: un tramo fuera de la campaña o un bando
  con naciones que no juega es un error de configuración.
- El catálogo pasa a `formatVersion` 2: cada neutral dice a qué bando pasa según el bando que lo
  agrede.
- La validación del reglamento contra los datos comprueba también que la entrada en guerra cae dentro
  de la campaña, que ningún neutral tiene entrada retrasada y que toda nación de entrada tardía tiene
  su turno. El orden de las entradas retrasadas ya no hace que dos configuraciones iguales se
  comparen como distintas.
- Los tokens de diseño (`docs/diseno/tokens/tokens.json`) siguen la especificación estable DTCG
  2025.10 y la CI los valida en cada PR.
- CI: el build completo en macOS (`./gradlew build`) ya no corre en las PR ni bloquea `CI Gate`. Corre
  después de cada merge a `develop`, en `develop-build.yml`. Un merge nuevo no cancela el build en
  curso: de los que llegan mientras, solo se construye el último. Si falla, se abre una issue con la
  etiqueta `develop-build` (o se comenta en la abierta), que se cierra cuando vuelve a verde.
- Pantalla de partida: en vertical la barra superior tiene tres líneas y muestra quién juega y todas las
  fases del turno; las barras de objetivos distinguen el relleno de cada bando de la pista; el registro de
  partida es una lista perezosa y nombra el despliegue en lugar de «Turno 0»; el aviso de fichas sin mover
  solo cuenta las que pueden moverse; el de refuerzos sin colocar tiene su propio ajuste.
- Aviso de `develop` en rojo: la issue abierta se busca con la API REST de listado, sin el retraso de la
  de búsqueda; su test de tabla corre también en `CI Gate`, y el checkout del job de aviso no guarda
  credenciales.
- Un reglamento de datos sin `order` va detrás de los que lo llevan en el selector, en lugar de delante.
- Guardado en Android y escritorio: una sola implementación de ficheros para las dos plataformas.
- Primer ajuste del equilibrio de la campaña de 1939-1945: los últimos refuerzos alemanes llegan antes y
  `:core:scenarioBalance` juega también la campaña, con las tablas y la ventaja final en su informe
  ([equilibrio](docs/equilibrio-campana.md)).
- Victoria de la campaña de 1939-1945: en el Avanzado cada coalición tiene su meta de ciudades objetivo al
  acabar (Aliados 20 de 36, Eje 11) y el Clásico se gana con 9 de las 22 capitales; el equilibrio se mide con
  300 semillas y tres combinaciones de IA ([ADR 0043](docs/decisiones/0043-victoria-por-coalicion-y-medicion-con-matriz-de-ia.md)).
- IA: cuando el perdedor de un combate queda eliminado (Clásico), ataca según el intercambio esperado y no
  según una probabilidad mínima fija; con retirada juega igual. Los escenarios se miden con 300 semillas
  ([ADR 0044](docs/decisiones/0044-la-ia-decide-el-ataque-segun-el-sistema-de-combate.md)).
- Fin de partida: un titular y una frase, propios de cada campaña o escenario y distintos para quien gana y para
  quien pierde, en la portada de un periódico con su dibujo y los breves del último turno. «Más información» abre
  la regla cumplida, las cifras, las ciudades del último turno y el desglose por bando
  ([formato](docs/formato-finales.md)). La letra de la cabecera y del titular es un recorte de Playfair Display (SIL
  OFL 1.1).
- Textos de combate: el resultado de un ataque separa las bajas y los repliegues propios de los enemigos, y el
  registro nombra quién vence a quién.
- Ciudades objetivo del Avanzado con un criterio propio documentado: 33 ciudades y 8 clave, con metas de 23
  para los Aliados y 12 para el Eje ([diseño](docs/diseno-ciudades-objetivo.md)).
- Francia 1940: Alemania empieza con una ficha terrestre más y el escenario queda equilibrado en los dos
  reglamentos ([escenarios](docs/escenarios.md)). Las partidas de este escenario guardadas antes, si ya pasaron
  los refuerzos alemanes del turno 4, no se pueden cargar: la app lo avisa.
- Novedades de Google Play de la 0.2.0. [Publicación](docs/publicacion.md) explica cómo llegan a Play la
  desofuscación y los símbolos nativos, qué pasa en la primera subida a beta con la ficha sin revisar y cómo dar
  la build a la prueba interna.

### Corregido

- Con el texto grande, los nombres de bando de «Nueva partida» y las opciones de Ajustes ya no se parten a media
  palabra, y los avisos de una partida que no se puede cargar ya no usan términos internos.
- Fin de partida: los dibujos de la portada muestran los ataques en su dirección histórica, «Berlín ha capitulado»
  tiene un avance desde cada frente y la costa solo sale en los finales de Europa Occidental
  ([formato](docs/formato-finales.md)).
- Web: la partida se quedaba en el tablero al acabar con un final que tiene noticia propia; ahora sale la portada.
- Tutorial: la tarjeta del paso se pliega para dejar libre el mapa, la guía sigue en el paso
  alcanzado y se puede empezar de nuevo desde el principio.
- Un toque en el tablero usaba el estado de una composición anterior: tras pasar de fase o cambiar la partida, tocar una ficha propia abría el detalle del hex en vez de seleccionarla.
- El motor ya no lanza una excepción con un estado cargado en una posición imposible (fase o bando que
  no están en la secuencia, turno fuera de la campaña): rechaza cualquier acción con un motivo tipado.
- `CI Gate` ya no pasa en verde si falla la detección del ámbito de la PR o un job se salta sin
  motivo, y la compilación de Android, escritorio y web en Linux es obligatoria en las PR a `develop`.
- Editor del mapa: guardar ya no puede dejar a medias el fichero que había (se escribe en un temporal y
  se sustituye con un movimiento atómico), una calibración con valores no finitos ya no rompe el
  guardado, y un trazo a medias cuenta como cambio sin guardar y no pasa al mapa siguiente.
- El generador del mapa comprueba el SHA-256 de los ficheros de Natural Earth, como prometía la
  ADR 0012.
- Valores extremos en los ficheros de datos: la suma de voluntarios ya no se desborda, una entrada del
  catálogo admite como mucho 999 fichas y las coordenadas del mapa van de -2^20 a 2^20.
- Los tipos validados (mapa, catálogo, setup y piezas del reglamento) guardan copias propias de sus
  colecciones, y el motor trabaja sobre una copia del estado y de la acción (ADR 0027).
- `RulesDescription` ya no marca como cambiados los bloques que el preset base comparte con otro.
- La aniquilación no cuenta si al enemigo le quedan fichas por llegar, y la superioridad exige que el
  enemigo tenga alguna ficha en juego: un despliegue aplazado ya no hace perder en el turno 1.
- Los refuerzos de una nación conquistada se pierden al cerrar la fase en lugar de quedarse en la
  reserva para siempre.
- Una partida guardada con un resultado de otro turno que su posición se rechaza al leerla.
- El validador de tokens de diseño da un error con la ruta del token, en lugar de una traza, cuando
  una unidad, un espacio de color, un remate de trazo, un peso o un `$type` llegan como lista u
  objeto. La CI instala siempre PyYAML fijado por hash.
- Relieve del tablero: un marco que cruza el antimeridiano se rechaza en lugar de leer una ventana
  equivocada, y al quitar un nivel de la pirámide desaparece también su directorio. Un polo en una
  esquina o en un borde del marco cuenta solo para la latitud, así que la ventana ya no sale más ancha
  de lo necesario.
- IA: un plan de ataque ya no puede quedar a medias si se agota el presupuesto de acciones de la fase,
  y al cerrar la fase la IA sigue con el generador de la fase en lugar de repetir sus tiradas.
- IA: busca destinos con el alcance del transporte, así que una aérea con carga solo intenta acabar en un
  aeródromo propio.
- CI: la resolución de los plugins de Gradle con la caché vacía reintenta ante errores de red
  transitorios en lugar de fallar el job.
- Colocación: el despliegue se distingue de los refuerzos por las fichas pendientes de desplegar, y el tipo
  elegido en la bandeja ya no sobrevive a su fase ni a quedarse sin fichas, así que no bloquea el detalle del
  hex ni el primer «Atrás».
- IA en la partida: tras cerrar a mano una fase atascada sigue jugando si la siguiente también es suya, y
  un fallo al preparar una fase se avisa y deja la partida al inicio de esa fase en lugar de cerrar la
  pantalla.
- Resultado del combate: una ficha perdedora por cuyo hex se retira otra ya no sale dos veces, tampoco
  cuando se retira por el chequeo y después queda eliminada: sale solo como eliminada.
- Pantalla de partida: la pista de las barras de objetivos tiene un tono propio y borde, así que la parte
  sin dueño y la barra de un bando sin objetivos se ven sobre el panel. El recuento de fichas sin mover se
  hace fuera del hilo principal, y seleccionar una ficha calcula sus movimientos una sola vez.
- Guardado: si no se puede leer el espacio libre del disco, un fallo de escritura ya no se presenta como
  disco lleno.
- Tablero de un escenario: las etiquetas de ciudades que cruzan el límite se velan enteras o nada; los
  retoques del editor componen bien un hex reemplazado, y la CI corre los tests del generador del mapa.
- Combate: una ficha obligada por zona de control ya no puede dejar la fase sin cerrar. Con todas las zonas
  obligadas basta atacar todos los objetivos que se puedan sumar a un combate, y la obligación decae si la
  ficha no puede atacar ninguno.
- Tablero y combate: las capitales de las potencias principales se rotulan antes que las demás, ninguna
  etiqueta queda bajo los controles de zoom y una obligación propone un objetivo que la ficha puede atacar.
- Entrada en guerra: una nación que aún no está en guerra solo se mueve por su propio territorio y por el
  mar, y solo coloca refuerzos en su territorio. Sus fichas ya no ocupan territorio aliado donde nadie puede
  atacarlas. La validación de los datos avisa si a una nación sin territorio le llegan refuerzos antes de entrar.
- Reglamento de la app: dentro de un escenario con condiciones de victoria propias explica sus ciudades, no
  las del reglamento, y la rendición nombra las potencias que cuentan en esa partida.
- Listas en español: «e» en lugar de «y» delante de un nombre que empieza por «i», como «Alemania e Italia».
- Panel de objetivos: las ciudades se ordenan sin contar la tilde («Ámsterdam» va con la A), y los nombres de
  los bandos ya no se parten a media palabra con el texto grande.
- Créditos y licencias: el listado de bibliotecas ya no incluye dos BOM, que no se distribuyen, y muestra la
  versión del runtime de Skiko para escritorio.
- La partida se guarda también al salir de la app a mitad de una fase. Antes, si el sistema la cerraba en
  segundo plano, se perdía lo jugado desde el último cambio de fase.
- Panel de combate en móvil: la probabilidad de victoria se ve siempre sin desplazar. Antes, con nombres largos o un
  ataque combinado, las fichas llenaban el panel y la dejaban fuera.
- Panel de combate junto al mapa: los textos de sus botones ya no se cortan, como «Roll the dice» en inglés.
- Panel de despliegue y refuerzos: las naciones pasan de línea y se ven todas con su número de fichas. Antes, las
  que no cabían quedaban cortadas. En un móvil en horizontal, donde no hay sitio, siguen en una fila que se desplaza. La
  ayuda pasa al final del panel, para que en el móvil queden a la vista los tipos de ficha.
- Panel de despliegue y refuerzos junto al mapa: con la letra grande ya no se parten ni se cortan los tipos de ficha
  ni los botones, como «Terrestre», «Deshacer» o «Despliegue automático».
- «Nueva partida» en pantallas anchas: el título de la campaña o el escenario ya no se parte a media palabra.
- Tablero de un escenario junto al borde del mapa, como Barbarroja o Norte de África: el mapa llena la ventana en lugar
  de dejar una franja oscura a un lado. Si el mapa entero no la llena, lo que falta se reparte a los dos lados.
- Escenarios de Francia y Norte de África: con algunos tamaños de pantalla la app podía cerrarse al abrir el tablero.
- Cabecera de la partida en vertical: en un móvil estrecho el bando activo y quién lo juega ya no se cortan
  («Aliados occidentales · tu…»): si no caben a su lado, los contadores de fichas bajan a una línea propia.
- El pie del menú principal y Ajustes muestran solo el número de versión, sin «prototipo».

### Seguridad

- CI: acciones fijadas por SHA, el token del bot solo llega a jobs que no ejecutan código de la PR,
  checksum de la distribución de Gradle y validación del wrapper, permisos mínimos por workflow y
  `Tests & Lint` sin forma de saltarse en `main`.
