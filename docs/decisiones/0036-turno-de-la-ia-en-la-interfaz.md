# 0036. Turno de la IA en la interfaz: cálculo por fase fuera del hilo y reproducción al ritmo de las animaciones

- **Estado:** Aceptada
- **Fecha:** 2026-12-08

> **Nota (2026-12-31):** las duraciones de la tirada de dados ya no son las de abajo; las fija
> [DESIGN.md, «Movimiento»](../diseno/DESIGN.md#movimiento). Un combate de la IA espera ahora la tirada entera,
> con las repeticiones de un empate, y después el tiempo de lectura; con «Reducir movimiento» del sistema, solo la
> lectura.

## Contexto

La IA de `core` juega fases completas sobre el motor ([0030](0030-jugador-ia-como-interfaz.md)), pero la
pantalla de partida no la llamaba: las fases de los bandos de la IA se cerraban a mano con el botón de fase,
sin jugar nada. Hacía falta que la partida avanzase sola por esas fases sin bloquear la interfaz, que las
jugadas se vieran en el tablero según el nivel de animación de los ajustes, y que una partida guardada a mitad
del turno de la IA se retomase sin cambiar lo que la IA juega.

## Decisión

- **Quién juega.** La IA juega toda fase de un bando que no está entre los de la persona del dispositivo
  (`GameSession.yourSides`), mientras la partida no ha terminado, con
  `HeuristicAi(AiProfiles.byIdOrDefault(aiProfileId))`. No hay ramas por bando: el mismo criterio sirve para
  el hotseat, donde los bandos de las personas serán varios.
- **Cálculo por fase fuera del hilo.** `AiTurnDriver` (paquete `ui.game.ai`) llama a `AiPlayer.playPhase` en
  `Dispatchers.Default` y aplica sus acciones al `PlayLog` con el motor, también fuera del hilo. Calcula fase a
  fase, no el turno entero: cada fase se muestra y se guarda en cuanto está. Encadena fases mientras el bando
  activo sea de la IA, y para si una fase no hace avanzar la partida (entonces vuelve el botón de fase).
- **Reproducción.** Las acciones de la fase se entregan una a una al log de la pantalla; cada una se queda en
  pantalla lo que dice `AiPacing` según el nivel de animación: un movimiento 120 ms por hex (máx. 600 ms), un
  combate los 600 ms de los dados más 600 ms para leer el resultado, una ficha colocada 120 ms; «Rápidas» a la
  mitad y «Ninguna» aplica la fase de una vez. El mapa resalta origen, camino y destino de cada movimiento, y
  los hexes atacados de cada combate. «Ir al final del turno» pasa a «Ninguna» el resto del turno; el menú de
  partida y el reglamento abierto sobre el tablero pausan la reproducción. El ritmo nunca cambia qué acciones
  se aplican, solo cuándo.
- **Capa «Turno de la IA».** Mientras juega la IA, el panel muestra el bando, la fase, el progreso «k de n» y
  las jugadas del turno (fichas colocadas, fichas movidas y las líneas del registro de partida), y el pie el
  aviso de solo lectura y «Ir al final del turno» en lugar del botón de fase. La barra lleva un indicador de
  actividad junto al bando.
- **Guardar en el límite de fase.** El guardado automático por fin de fase no cambia. Guardar o salir desde el
  menú mientras juega la IA guarda el log del inicio de su fase en curso (`AiTurnDriver.phaseStart`). Como la
  IA es determinista, al Continuar juega esa fase con las mismas acciones. El formato de partida guardada no
  cambia.
- **Colocación.** El despliegue inicial y los refuerzos de los bandos de la IA son fases como las demás: las
  juega el driver con la IA. Sustituye al enganche `AiPlacement` de [0035](0035-colocacion-de-fichas-en-la-interfaz.md),
  que desplegaba esos bandos con el despliegue automático, para que haya una sola vía por la que juega la IA.
- **Web.** En Wasm no hay hilos: `Dispatchers.Default` corre en el hilo principal, y el cálculo de una fase lo
  bloquea entero. La interfaz cede entre fases y entre acciones mostradas, pero no dentro del cálculo de una
  fase: `AiPlayer.playPhase` es síncrono y ceder dentro exigiría hacer `suspend` la IA de `core`. Medido en
  Chrome con la API Long Tasks, build de desarrollo de `webApp`, Europa 1939, reglamento Avanzado, nivel
  Difícil, seis turnos con la IA en dos bandos, portátil Apple M3 Pro: el tramo más largo con el hilo
  principal bloqueado fue de 125 ms (tres por encima de 100 ms, ninguno por encima de 200 ms). Si en móvil o
  con escenarios mayores pasara de unos 200 ms, el paso siguiente es llevar el cálculo a un Web Worker.

## Alternativas consideradas

- `AiTurn.playTurn` de una vez: el mismo resultado, pero sin mostrar ni guardar nada hasta el final del turno.
- Construir el log con el estado que devuelve la IA sin reaplicar sus acciones: el registro de partida necesita
  los eventos de cada acción y `AiPhase` los da todos juntos. Reaplicar con el motor es barato frente al cálculo
  y deja una sola forma de construir el log.
- Guardar a mitad de una fase reproducida: la partida sería válida, pero al retomarla la IA jugaría una fase ya
  empezada, con acciones distintas de las que habría jugado.
- Ceder dentro del cálculo con una IA `suspend`: cambia la interfaz de `AiPlayer` y el código de la heurística
  para un problema que solo tiene la web; un Web Worker lo resuelve sin tocar `core`.
- Deslizar las fichas por su camino: el tablero no anima fichas; el resaltado paso a paso basta para seguir las
  jugadas.

## Consecuencias

- Una partida contra la IA avanza sola hasta la siguiente fase de una persona.
- El código de la IA en la interfaz vive en su propio paquete; `GameScreen`, `PlayableBoard` y `HudBar` solo
  ganan un parámetro o un efecto.
- En web la pantalla queda sin responder mientras se calcula una fase: hoy, como mucho unos 125 ms en un
  portátil.
