# 0030. Jugador IA como interfaz que juega fases sobre el motor

- **Estado:** Aceptada
- **Fecha:** 2026-12-05

## Contexto

El MVP (M2) necesita un rival que juegue cualquier bando con cualquier reglamento (#25). La primera IA
es una heurística sencilla; más adelante se querrá otra mejor (búsqueda en árbol, MCTS u otra). Las
partidas se guardan y se validan por replay ([ADR 0002](0002-motor-puro-y-determinista.md)), así que la
IA no puede introducir estado ni azar que el replay no conozca. La interfaz elegirá la dificultad como un
dato de la configuración de partida, y una partida en línea con bandos libres (#26, #45) también la usará.

## Decisión

- **Interfaz.** `AiPlayer.playPhase(contexto, estado): AiPhase` juega la fase actual del bando activo.
  `AiPhase` lleva las acciones aplicadas, en orden y terminadas en `EndPhase`, sus eventos y el estado
  resultante. `AiTurn.playTurn` encadena las fases del mismo bando. Cualquier IA futura implementa la misma
  interfaz.
- **Solo acciones.** La IA aplica cada acción que elige con `GameEngine.apply`, como la de un humano, y ve
  el resultado (los dados de un combate) antes de decidir la siguiente. Nunca construye ni cambia un estado
  por su cuenta. Lo que se guarda son sus acciones: el replay no llama a la IA.
- **A prueba de fallos.** Una acción rechazada no se guarda y la IA sigue. Si el motor no deja cerrar la fase
  (despliegue pendiente, combate obligado por zona de control), la IA lo cumple y vuelve a cerrar. Un tope de
  acciones por fase garantiza que la fase acaba.
- **Determinismo.** Mismo contexto, estado y perfil dan las mismas acciones en cualquier plataforma. El azar
  del nivel Fácil sale de un generador propio sembrado con la semilla, el bando, el turno y la fase
  (`AiRandom`, SplitMix64 de `GameRng`), sin leer ni avanzar el generador de la partida: los dados son los
  mismos juegue el nivel que juegue.
- **Dificultad como datos.** `AiProfile` es un `data class` de umbrales, pesos y presupuesto. Los niveles
  predefinidos (`easy`, `normal`, `hard`) tienen id estable en `AiProfiles`; `byId` devuelve `null` con un id
  desconocido y `byIdOrDefault` el nivel por defecto, sin excepciones. La configuración de partida guarda el id.
- **Presupuesto en trabajo, no en reloj.** El tiempo de un turno se acota con topes deterministas (candidatos
  por ficha, grupos de atacantes por objetivo, planes de ataque por fase, acciones por fase). El tiempo se
  mide en los tests.
- **Datos, no código.** La heurística no nombra naciones, ciudades, bandos ni reglamentos: los aliados salen
  de `Side.isAlliedWith`, la guerra y el bando de `GameState`, la entrada programada de `RulesConfig.warEntry`,
  el bando al que pasa un neutral de `Nation.joinsWhenAttacked` y las ciudades objetivo de
  `RulesConfig.cityVictory`. Reconoce las fases de `StandardRuleset`; en otra fase solo cierra.
- **Sin cambios en el motor.** La IA usa las consultas públicas e `internal` de `core`. `GameState`,
  `StandardRuleset` y el formato de `GameJson` no cambian.

## Alternativas consideradas

- `nextAction(estado)` de una en una: recalcularía la evaluación del tablero en cada acción o tendría que
  guardar un plan dentro de la IA. Jugar la fase entera evalúa una vez y ve los dados antes de avanzar.
- Planificar el turno entero sin aplicar nada: no puede decidir el avance tras combate ni reaccionar a un
  combate perdido.
- Presupuesto por reloj: dos máquinas jugarían partidas distintas con el mismo estado.
- Dificultad como enum: ata la IA a la interfaz y obliga a tocar código para cada nivel.
- Azar con `GameState.rng`: cambiaría los dados de la partida según el nivel, fuera de las acciones.

## Consecuencias

- Una IA mejor se enchufa implementando `AiPlayer`, sin tocar el motor ni la interfaz.
- La pantalla «Turno de la IA» puede mostrar las acciones y los eventos de `AiPhase` uno a uno.
- La IA solo conoce las fases de `StandardRuleset`: otro reglamento con otras fases necesitará enseñárselas.
- Los topes del presupuesto son lo que limita el tiempo. Si un teatro más grande lo exige, se ajustan en el
  perfil, no en el código.
