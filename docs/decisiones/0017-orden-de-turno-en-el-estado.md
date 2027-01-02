# 0017. Orden de turno en el estado e iniciativa al empezar el turno

- **Estado:** Aceptada
- **Fecha:** 2026-11-29

## Contexto

La [0014](0014-estado-de-partida-y-reglamento-enchufable.md) dejó una `TurnSequence` pura:
`next(posición, últimoTurno)` decidía la fase siguiente sin dados. La [0015](0015-reglamento-como-configuracion-guardada.md)
trajo tramos de orden por iniciativa (el Avanzado tira la iniciativa en los turnos 8-12 y deshace los
empates con el orden inverso al del turno anterior), pero sin tirada: la secuencia no recibía dados ni
sabía en qué orden se había jugado el turno anterior. Además, `next` usaba `require`, así que un estado
cargado con una fase o un bando imposibles hacía lanzar una excepción al motor (#64), cuando las reglas
nunca deben lanzar.

## Decisión

- **El orden del turno vive en el estado.** `GameState.turnOrder` es el orden en que juegan los bandos el
  turno actual. Lo fija `GameEngine.start` (el orden del despliegue) y lo cambia el motor al empezar
  cada turno. Viaja en el JSON de la partida (`turnOrder`, `formatVersion` 3).
- **Recorrer es puro; empezar un turno puede tirar dados.** `TurnSequence` queda en cuatro funciones:
  `first()` (posición y orden del despliegue), `next(posición, orden, últimoTurno)` (siguiente fase o
  bando del mismo turno, `TurnStep.NewTurn` o `null` al acabar), `startTurn(turno, ordenAnterior, dados)`
  (decide el orden del turno nuevo y su primera posición) y `check(posición, orden, últimoTurno)`.
- **Orden de los pasos al cerrar una fase.** El motor llama a `next`; si es `null`, rechaza con
  `NoNextPhase` sin ejecutar el gancho. Después, `onPhaseEnd`, y si empieza un turno, `startTurn` con
  los mismos dados de la acción. Los efectos de final de turno van así antes que la tirada del turno
  siguiente, y la tirada queda en el replay y en `DiceRolled`. El motor emite `TurnStarted(turno, orden,
  tiradas)`.
- **La iniciativa es datos y una función pura.** `TurnOrderRule.Initiative` lleva su dado (`faces`, 1 a 6
  en Europa 1939) y `InitiativeOrder.resolve(tiradas, ordenAnterior, desempate)` convierte las tiradas
  en el orden; se prueba con tiradas fijadas.
- **Una posición imposible es un rechazo.** Antes de aplicar cualquier acción, el motor comprueba la
  posición con `check` (turno fuera de la campaña, orden que no corresponde al tramo, bando fuera del
  orden, fase que no es de ese turno) y la rechaza con `EngineRejection.InvalidPosition`. `next` no
  lanza nunca: con una posición que `check` no acepta devuelve `null`. `GameJson` rechaza al leer un
  turno negativo y un orden vacío, repetido o con neutrales.

## Alternativas descartadas

- Tirar la iniciativa en `onPhaseEnd` sin tocar `TurnSequence`: el reglamento tendría que recalcular a
  mano el bando siguiente y la secuencia seguiría sin conocer el orden real del turno.
- Dar dados a `next`: obligaría a tirar antes del gancho de fin de fase, o a ejecutar el gancho antes de
  saber si queda alguna fase.
- Guardar solo las tiradas y recalcular el orden: el desempate necesita el orden del turno anterior, que
  a su vez depende de sus tiradas; guardar el orden es más simple y se lee sin conocer el reglamento.

## Consecuencias

- Las partidas de `formatVersion` 2 se rechazan sin migración, como permite la 0014 mientras no haya
  partidas en producción.
- Toda `TurnSequence` nueva implementa `check`, y el motor nunca le pasa a `next` una posición sin
  comprobar. `PhasedTurnSequence` reúne el recorrido común de las dos que hay.
- «Seguir jugando» tras el último turno (#17) se conectará en `next` y `check`: ver
  [Reglamento configurable](../reglamento.md).
