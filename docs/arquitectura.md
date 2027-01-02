# Arquitectura

Visión técnica del proyecto: cómo se reparte el código, qué principios sigue el motor y dónde encajan
los servicios externos. Las decisiones que justifican cada punto están en el
[registro de decisiones](decisiones/README.md).

> Estado: los módulos y sus dependencias existen tal como se describen aquí. En `core` ya están el
> mapa, el catálogo de naciones, el despliegue y los refuerzos, el estado de partida y el motor, el
> reglamento configurable, la secuencia de turnos, la diplomacia, el movimiento, el combate, la
> conquista y el transporte naval y aéreo, con los datos de Europa en `data/` y el formato de guardado
> de partidas (`GameJson`). En `ui` están el tablero y las partidas guardadas en el dispositivo. Faltan
> el almacenamiento online y el resto de la interfaz del juego: este documento se completa a medida
> que entran.

## Módulos

```
               ┌──────────────┐
               │     core     │  Motor del juego. Kotlin puro (commonMain)
               └──────▲───────┘
                      │
               ┌──────┴───────┐      ┌──────────────┐
               │      ui      │─────▶│   services   │  Interfaces de servicios externos
               └──────▲───────┘      └──────────────┘  e implementación local
       ┌──────────┬───┴──────┬───────────┐
  androidApp   iosApp    desktopApp    webApp     Lanzadores por plataforma
```

| Módulo | Qué contiene | Targets |
|---|---|---|
| `core` | Motor del juego: modelo, mapa hexagonal, reglamentos, combate, refuerzos, victoria, IA y serialización de partidas | JVM, Android, iOS (arm64 y simulador), Wasm |
| `online` | Partida online: interfaces de la partida y de la cuenta, replay y veredicto, las clases que llevan la lista, la sala y la partida, y un repositorio y una cuenta en memoria para pantallas y tests ([Contrato](online.md)). Todavía no lo usa ningún módulo | JVM, Android, iOS (arm64 y simulador), Wasm |
| `services` | Interfaces de los servicios externos (errores, analítica y configuración remota) y su implementación local, sin dependencias ([Firebase](firebase.md)) | JVM, Android, iOS (arm64 y simulador), Wasm |
| `ui` | Tablero, pantallas y menús en Compose Multiplatform. En iOS se compila como el framework estático `MesaDeMandoUi` | JVM, Android, iOS (arm64 y simulador), Wasm |
| `androidApp` | `Activity` que muestra la interfaz de `ui` | Android |
| `iosApp` | Proyecto Xcode con SwiftUI que embebe el framework `MesaDeMandoUi`. No es un módulo de Gradle | iOS |
| `desktopApp` | Ventana de escritorio con Compose for Desktop. Se empaqueta como dmg, msi y deb ([Publicación](publicacion.md)) | JVM |
| `webApp` | Página web que carga la interfaz compilada a Wasm | Wasm |
| `mapeditor` | Editor del mapa: herramienta interna de escritorio para digitalizar el mapa. No se distribuye ([Editor del mapa](editor-mapa.md)) | JVM |

Reglas de dependencia:

- `core` no depende de ningún otro módulo ni de Compose, Firebase, AndroidX o APIs de plataforma.
- `ui` depende de `core` y de `services`. Los lanzadores dependen de `ui` y no contienen lógica del juego.
- `online` depende de `core`, de las corrutinas y de kotlinx.serialization, y no conoce Firebase; `core` no lo conoce.
- `services` no depende de ningún otro módulo ni de librerías externas; `core` no lo conoce.
- `mapeditor` depende solo de `core` (modelo, validación y JSON del mapa), nunca de `ui`.
- El código va en `commonMain` siempre que sea posible.

Ver [0001. Kotlin Multiplatform y Compose Multiplatform](decisiones/0001-kotlin-multiplatform-y-compose.md).

## Motor (`core`)

### Puro y determinista

El motor es una función de estado y acción:

```
estado inicial + reglamento + semilla
        │
        ▼
  acción 1 ──▶ motor valida y aplica ──▶ estado 1
  acción 2 ──▶ motor valida y aplica ──▶ estado 2
  ...
```

- **Estado inmutable.** Cada acción válida produce un estado nuevo y nunca se modifica el anterior.
- **Acciones.** Toda jugada, sea de un humano o de la IA, es una acción que el motor valida antes de
  aplicarla. Una acción ilegal se rechaza.
- **Aleatoriedad con semilla.** Las tiradas de dados salen de un generador con semilla inyectada.
  Nunca `Random` sin semilla ni la hora del sistema.
- **Replay.** Una partida se guarda como estado inicial, reglamento, semilla y lista de acciones.
  Reproducir la lista da siempre el mismo estado final, en cualquier plataforma. Es la base de guardar
  y cargar, de deshacer y de validar las partidas online.

Ver [0002. Motor del juego en Kotlin puro y determinista](decisiones/0002-motor-puro-y-determinista.md).

La IA (`core/.../ai`) es un jugador más: juega cada fase con acciones que aplica el motor y devuelve esas
acciones, así que el replay no la necesita. Ver [Jugador IA](ia.md) y
[0030. Jugador IA como interfaz que juega fases sobre el motor](decisiones/0030-jugador-ia-como-interfaz.md).

### Mapa

- Mapa hexagonal con coordenadas axiales (paquete `core/.../map`). `core` no conoce la orientación
  del hex ni los píxeles.
- Terreno, ríos (por lado de hexágono), estrechos, ciudades y territorios son datos, no código. La
  costa se deduce del terreno.
- El mapa agrupa los territorios por nación. El bando de cada nación no está en el mapa: lo aportan el
  catálogo de naciones o el estado de la partida.
- Se carga desde JSON con `MapJson.decode`, que valida el mapa entero. El motor y el juego solo
  usan `HexMap`; `MapDraft` (un mapa sin validar) es solo para el editor del mapa.

Modelo, formato JSON y reglas de validación en [Mapa: modelo y formato JSON](formato-mapa.md). Ver
[0009. Modelo del mapa hexagonal](decisiones/0009-modelo-del-mapa-hexagonal.md).

### Catálogo de naciones

- Paquete `core/.../catalog`: naciones, rol (principal, aliado menor o neutral), bando inicial y
  número de fichas por tipo (tierra, naval y aérea). Las fichas no llevan factores: los pone el
  reglamento.
- Es un dato, no un objeto global. Se carga desde JSON con `CatalogJson.decode` y aporta al mapa el
  bando inicial con `sideOf`.
- `CatalogMapValidator` comprueba que un catálogo y un mapa encajan.
- Los datos reales viven en `data/` (en la raíz del repo). `core` no los lee: recibe el texto. Los
  tests JVM validan los ficheros reales.

Modelo, formato y validación en [Catálogo de naciones: modelo y formato JSON](formato-catalogo.md).
Ver [0011. Catálogo de naciones como dato](decisiones/0011-catalogo-de-naciones-como-dato.md).

### Despliegue y refuerzos

- Paquete `core/.../setup`: despliegue inicial por nación y territorio, refuerzos por turno y
  refuerzos especiales opcionales con id estable. Depende de `catalog` y `map`; ellos no dependen de él.
- Se carga desde JSON con `SetupJson.decode(texto, catálogo)`, que valida contra el catálogo: ninguna
  nación usa más fichas de las que tiene, ni con todos los especiales activos.
- `SetupMapValidator` comprueba que el despliegue encaja con un mapa (territorios, costa, aeropuertos)
  y que las ciudades que citan los especiales existen en él (`UnknownCity`).
- Qué especiales activa cada reglamento y cómo se evalúan sus condiciones es cosa del motor de reglas.

Modelo y formato en [Despliegue y refuerzos](formato-despliegue.md), cifras en
[Diseño de la tabla de refuerzos](diseno-refuerzos.md). Ver
[0013. Despliegue y refuerzos como dato](decisiones/0013-despliegue-y-refuerzos-como-dato.md).

### Estado de partida y motor

- Paquete `core/.../game`: `GameState` inmutable (posición, ubicación de cada ficha, dueño de cada
  ciudad, bando y guerra de cada nación, semilla y generador), acciones selladas (`GameAction`) y
  `GameEngine` con `start`, `apply` y `replay`. Depende de `map`, `catalog`, `setup`, `nation` y `ruleset`.
- `apply` devuelve `Applied` (estado nuevo y eventos) o `Rejected` (motivo tipado), nunca excepciones.
- El reglamento se enchufa con la interfaz `Ruleset`: el motor hace los chequeos comunes y avanza la
  fase con su `TurnSequence`; el resto lo resuelve el reglamento.
- Dados con un SplitMix64 propio (`GameRng`, `Dice`), igual en todas las plataformas.
- `GameJson` guarda el estado y la partida (estado inicial + acciones) con `formatVersion`.

Modelo y formato en [Estado de partida y motor](motor-estado.md). Ver
[0014. Estado de partida, acciones y reglamento enchufable](decisiones/0014-estado-de-partida-y-reglamento-enchufable.md).

### Reglamento

- Paquete `core/.../ruleset`: `RulesConfig` con todas las reglas que difieren entre reglamentos, como
  datos puros y variantes selladas, agrupadas en bloques (`RuleBlock`); opciones por bloques;
  `RulesJson` para leer presets y `RulesContextValidator` para comprobarlos contra mapa, catálogo y
  setup. Depende de `catalog`, `map`, `nation` y `setup`; `game` depende de él y él no depende de
  `game`.
- Los presets son datos de cada teatro: `data/rulesets/europe-1939-classic.json` y `europe-1939-advanced.json` para Europa.
  `core` no conoce ninguno.
- `StandardRuleset(config)` en `core/.../game` es la única implementación de `Ruleset`: los presets
  son la misma lógica con distintos valores. La configuración se guarda entera con la partida.

Parámetros, valores y formato en [Reglamento configurable](reglamento.md). Ver
[0015. Reglamento como configuración guardada con la partida](decisiones/0015-reglamento-como-configuracion-guardada.md).

### Diplomacia

- Paquete `core/.../diplomacy`: quién está en guerra y con qué bando. `Diplomacy.aggression` y
  `Diplomacy.entry` son la operación «una nación agrede a otra», que llaman las reglas al mover y
  atacar; `startOfTurn` mete en guerra a las entradas retrasadas. Emite `NationEnteredWar` y rechaza
  con `DiplomacyRejection`.
- Depende de `game`, `catalog`, `map`, `nation` y `ruleset`. Desde `game` solo la usa
  `StandardRuleset`, que es la implementación concreta del reglamento: el motor (`GameEngine`) no la
  conoce.
- La tabla de qué bando toma cada neutral es dato del catálogo; las entradas retrasadas, del bloque
  `WAR_ENTRY` del reglamento.

Ver [Estado de partida y motor](motor-estado.md#diplomacia) y
[0016. Tabla de entrada de neutrales en el catálogo y agresión como operación del motor](decisiones/0016-entrada-de-neutrales-y-agresion.md).

### Reglamentos

Cada partida se juega con el reglamento **Clásico** o el **Avanzado**. El reglamento es un objeto de
configuración y estrategia que forma parte del estado inicial. Las reglas que difieren se modelan como
opciones o estrategias de ese objeto, nunca con `if (classic)` repartidos por el motor.

Ver [0003. Reglamento configurable](decisiones/0003-reglamento-configurable.md).

### Modos de juego

- **Campaña:** 18 turnos, toda Europa y el norte de África.
- **Escenarios:** 4 a 6 turnos en una región concreta. Son datos (estado inicial, región, turnos y
  condiciones de victoria) que usan el mismo motor.

Ver [0006. Escenarios cortos como modo rápido](decisiones/0006-escenarios-como-modo-rapido.md).

## Interfaz (`ui`)

- Compose Multiplatform compartido por las cuatro plataformas.
- La interfaz muestra el estado que expone el motor y le envía acciones. No decide reglas.
- El layout se elige por tamaño de ventana, no por orientación:
  - Menús en columna estrecha, fijados en vertical en móvil.
  - Tablero en las dos orientaciones: horizontal con panel lateral como diseño principal, y vertical
    con panel inferior.

Ver [0007. Layout por tamaño de ventana](decisiones/0007-layout-por-tamano-de-ventana.md).

- Paquetes de `ui` fuera del tablero:
  - `theme`: tema oscuro de Material 3 con colores, tipografías (Barlow Condensed e Inter), radios y
    espaciados reflejados de `docs/diseno/tokens/tokens.json`.
  - `navigation`: pila de destinos propia (`Navigator`), «Atrás» dentro de un destino antes de la pila
    (`BackDispatcher`), tamaño de ventana y marco de los menús.
  - `settings`: ajustes persistentes por plataforma (`KeyValueStore`) y su aplicación a toda la interfaz
    (idioma, tamaño del texto, animaciones y tramas de bando).
  - `newgame`: campañas jugables y reglamentos compatibles salidos de los datos (`GameLibrary`), modelo de
    la pantalla de nueva partida y partida arrancada (`GameSession`).
  - `saves`: partidas guardadas. Un almacén por plataforma (`SaveStorage`: ficheros en Android, iOS y
    escritorio, `localStorage` en web), el repositorio (`SavedGames`: lista por cabeceras, guardado,
    carga con replay y errores tipados), el autoguardado (`GameSaver`), la lista y la pantalla de carga.
    La partida se guarda al empezar, al cambiar de fase, desde el menú y al salir de la app. Las escrituras,
    lecturas y borrados van de uno en uno y en orden (`SavesDispatcher`), y lo pedido se termina de escribir
    aunque la pantalla de partida ya no exista.
  - `gamedata`: lectura de `data/`, que el build copia a los recursos de Compose junto con un índice de
    ficheros generado (`files/data/index.json`).
  - `tutorial`: tutorial guiado. Definición de la partida leída de `data/tutorial/tutorial.json` y resuelta
    contra los datos (`Tutorial`), guion de pasos genéricos (`TutorialScript`), avance sobre el registro de la
    partida (`TutorialRun`) y las tarjetas de entrada y de paso. Ver
    [0042](decisiones/0042-tutorial-guiado-desde-los-datos.md).
  - `gameover`: fin de partida. Las noticias de cada setup, leídas de `data/endings/` y resueltas contra los
    datos (`Endings`), lo que se cuenta sin saber cómo se muestra (`GameOverReport`), la portada de periódico
    (`NewspaperFront`, con sus dibujos en código y su propia letra) y la ventana de «Más información». Ver [Finales de partida](formato-finales.md).
- Las opciones de nueva partida (campañas y escenarios, reglamentos, bloques, bandos y turnos) salen siempre
  de los datos. Cada setup da sus turnos y su periodo con mes y año, y solo se asigna jugador a los bandos
  que lo juegan: los del catálogo con alguna nación activa por su bando inicial (`GameSetup.playingSides`).
  El único sitio que conoce los bandos del enum `Side` es su presentación (nombre y colores).
- Los textos están en recursos de cadenas, en español (por defecto) e inglés. Los nombres de los datos salen de
  `data/` y, en otros idiomas, de `data/names/` ([Nombres por idioma](formato-nombres.md)).

Ver [0029. Navegación propia y ajustes persistentes por plataforma](decisiones/0029-navegacion-propia-y-ajustes-persistentes.md)
y [0034. Formato de partida guardada, versionado y almacén por plataforma](decisiones/0034-formato-de-partida-guardada.md).

### Tablero

- Paquete `ui/.../board`: el composable `Board` dibuja un `GameState` con su `GameContext` en un solo
  `Canvas`, con cámara propia (zoom y desplazamiento por gestos, rueda y teclado) y niveles de detalle
  por tamaño del hex.
- Fondo de relieve en baldosas ([formato](formato-relieve.md)) y capas vectoriales encima desde los
  datos. La geometría fija se precalcula; el control y el frente se derivan del estado con consultas de
  `core`.
- El build copia a los recursos de Compose los ficheros de `data/` que usa el tablero y los tokens de
  diseño. Colores y medidas salen de los tokens, y lo que va por bando y por tipo de ficha, de
  `files/board/board-style.json`.
- Un escenario con región se dibuja sobre el mapa completo (`GameContext.fullMap`). Lo que queda fuera de la
  zona jugable (`GameContext.map`) lleva encima un velo (`scenario` en `board-style.json`: color
  `map-out-of-scenario` al 72 %), que tapa también ciudades y etiquetas, y el límite se marca con el trazo
  `scenarioBoundary` (latón, 3 dp). Fuera de la zona no hay tinte de control ni selección. La cámara
  (`CameraLimits`) trabaja sobre un rectángulo del mundo, `BoardData.cameraBounds`: el relieve entero en la
  campaña y la zona jugable en un escenario. Arranca encuadrándolo en la proporción de la ventana y no se
  sale más de medio hex. Si el rectángulo cabe, se centra sin que asome nada fuera del mapa completo; si ni el mapa
  llena la ventana, se centra el mapa. En la campaña las capas del escenario quedan vacías y el tablero se ve como
  siempre.
- El destino «partida» de la navegación es el tablero con la partida que arranca Nueva partida o que
  se carga de las guardadas, con su menú de partida. La partida nueva se despliega con acciones del motor
  (`AutoDeployment`) hasta que haya pantalla de despliegue. La campaña de muestra (`SampleBoard`) solo se
  abre para medir el rendimiento.
- Paquete `ui/.../board/play`: movimiento de fichas. `PlayableBoard` une el tablero, la interacción
  (`MoveInteraction`, pura) y el panel; las opciones salen de consultas de `core` (`MoveOptions`) y la
  partida vive en `PlayLog`, que deshace dentro de la fase de movimiento rehaciendo desde su inicio. Ver
  [0031. Interacción de movimiento](decisiones/0031-interaccion-de-movimiento.md).
- Paquete `ui/.../game/hud`: el HUD de partida. Sus modelos son puros y salen de `PlayLog` y de
  consultas de `core`: la barra (`HudModel`), el avance de fase (`PhaseAdvance`), el registro
  (`EventLog`, a partir de los eventos de cada acción), el detalle de hex y los objetivos. Ver
  [0033. HUD de partida](decisiones/0033-hud-de-partida.md).

Ver [0028. Render del tablero](decisiones/0028-render-del-tablero.md) y
[Rendimiento del tablero](rendimiento-tablero.md).

El diseño de la interfaz (guía, tokens, pantallas y arte) está en [`diseno/`](diseno/HANDOFF.md).

## Datos y servicios externos

- No hay backend propio. Los servicios remotos (Auth, Firestore, Hosting, Remote Config, Crashlytics)
  serán de Firebase en su plan gratuito.
- Firebase vive solo en la capa de datos, detrás de interfaces propias (por ejemplo,
  `GameRepository`) con una implementación por plataforma. `core` no lo conoce.
- Errores, analítica y configuración remota están detrás de las interfaces del módulo `services`
  (`CrashReporter`, `Analytics`, `RemoteConfig`). Cada lanzador elige la implementación y se la pasa a
  `App`; hoy todos usan la local, que no usa la red. Las implementaciones con el SDK irán en un módulo
  aparte, para que `ui` no lo vea. Los ficheros de configuración de Firebase viven fuera del repo.
  Detalle en [Firebase](firebase.md).
- El juego local, contra la IA o en hotseat, funciona sin red.
- En el online asíncrono, la partida avanza por turnos con un plazo configurable. Si vence el plazo,
  ese bando pierde el turno. Las reglas de seguridad de Firestore y la validación por replay en cada
  cliente sustituyen al servidor. El modelo está diseñado, sin código todavía, en
  [Partida online: contrato](online.md).

Ver [0004. Sin backend propio](decisiones/0004-sin-backend-propio.md),
[0005. Online asíncrono con plazo por turno](decisiones/0005-online-asincrono-con-plazo.md),
[0047. Servicios externos detrás de interfaces en el módulo `services`](decisiones/0047-servicios-externos-en-el-modulo-services.md) y
[0051. Modelo de partida online](decisiones/0051-modelo-de-partida-online.md).

## Testing

- **`core`:** TDD con `kotlin.test` en `commonTest`, ejecutado en JVM, simulador de iOS y Wasm.
  - Sin librerías de mocking. Se construyen estados reales mínimos.
  - Las dependencias externas se sustituyen por implementaciones falsas escritas a mano.
  - La aleatoriedad se controla con una semilla fija.
- **Partidas completas:** se prueban por replay. Estado inicial, semilla y lista de acciones tienen
  que dar el estado final esperado.
- **Cobertura:** se mide sobre `core` y `online`, con Kover.
- **`online`:** tests en `commonTest` del replay, el veredicto, las clases que llevan la sala y la partida, y el repositorio en
  memoria, en JVM, simulador de iOS y Wasm. En JVM, además, partidas enteras de los escenarios reales entre dos
  clientes, con cortes de red, y envíos hostiles.
- **`ui`:** tests JVM (`:ui:jvmTest`) con los datos reales de `data/` y, donde hace falta, el escenario de
  prueba de `data-test/`: geometría, baldosas, cámara, capas
  y estilo del tablero; modelos de pantalla, navegación, ajustes, tema contra los tokens, traducciones,
  datos leídos como recursos, y guardar, listar, cargar y rehacer partidas (también dañadas o en formato
  8), con el almacén de ficheros sobre una carpeta temporal. Un test renderiza todas las pantallas fuera de pantalla y deja las
  imágenes en `ui/build/reports/screenshots/`.
- **`services`:** tests en `commonTest` de la implementación local, en JVM, simulador de iOS y Wasm.
- **Lanzadores:** sin tests propios; no tienen lógica.

Comandos en el [README](../README.md#tests-lint-y-cobertura) y normas en
[CONTRIBUTING](../CONTRIBUTING.md#tests).
