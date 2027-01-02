# 0024. Victoria al final de cada turno y resultado guardado en el estado

- **Estado:** Aceptada
- **Fecha:** 2026-12-01

## Contexto

La victoria (#17) decide cuándo acaba una partida y quién gana: rendición, aniquilación, superioridad en
fichas, ciudades clave y mayoría de ciudades objetivo al acabar la campaña. Los Occidentales y la URSS
ganan juntos. El reglamento no concreta qué es la rendición. Tras el último turno sin ganador, la
partida acaba en empate o sigue (`victory.afterLastTurn`), algo que se elige al crearla.

Hasta ahora el último `EndPhase` del último turno se rechazaba con `NoNextPhase`, así que la conquista
de ese cierre no llegaba a correr. «Seguir jugando» estaba en la configuración pero no tenía efecto (ver
la [ADR 0017](0017-orden-de-turno-en-el-estado.md)).

## Decisión

- **Un momento.** Las condiciones se comprueban al cerrar la fase `end` del último bando del turno,
  después de su conquista (`Victory.endOfTurn`, desde `StandardRuleset.onPhaseEnd`). Nunca a mitad de
  turno ni en el despliegue.
- **Fin de campaña como paso.** `TurnSequence.next` devuelve `TurnStep.CampaignOver` tras la última fase
  del último turno, en lugar de `null`, que queda para las posiciones imposibles. El motor ejecuta el
  gancho del reglamento también en ese paso, así que el último turno se conquista y se juzga como los
  demás. Si el gancho no deja un resultado, el motor cierra la partida en empate (`CAMPAIGN_OVER`).
- **Seguir jugando.** `PhasedTurnSequence(keepPlaying)` da `NewTurn(último + 1)` en lugar de
  `CampaignOver` y su `check` admite turnos por encima del último, sin tope. `StandardRuleset` lo activa
  con `KEEP_PLAYING`. Los turnos de más siguen la regla del último tramo, y el calendario y la entrada en
  guerra ya aceptaban cualquier turno.
- **Resultado en el estado.** `GameState.result: GameResult?` (`Won(sides, reason, turn)` o
  `Drawn(turn, reason)`). Una partida con resultado rechaza toda acción con `EngineRejection.GameOver`,
  sin gastar dados ni cambiar el estado, y la posición se queda en la fase que la cerró. El motor emite
  `EngineEvent.GameEnded`. `GameJson` pasa a la versión 7 con la clave opcional `result`, y la 6 se
  rechaza sin migración, como permite la [ADR 0014](0014-estado-de-partida-y-reglamento-enchufable.md).
- **Coaliciones derivadas.** Las coaliciones salen de `Side.isAlliedWith` (`Victory.coalitions`), no de
  una lista nueva. Gana o pierde la coalición entera, y `Won.sides` lleva todos sus bandos.
- **Rendición por datos.** Una coalición se rinde cuando están conquistadas (`Conquest.isConquered`)
  todas sus naciones de rol `major` en el catálogo que tienen algún territorio con ciudades. Ninguna
  nación se nombra en el código: otro teatro u otro catálogo definen sus mayores en sus datos. Las
  mayores sin territorio (EEUU) no cuentan.
- **Fichas en juego.** `OnMap` y `Aboard` de las naciones del bando ahora (`GameState.sideOf`), estén en
  guerra o no. `Reserve`, `PendingDeployment` y `Eliminated` no cuentan.
- **Prioridad.** Rendición, aniquilación, superioridad, ciudades clave y mayoría. Gana la condición de
  mayor prioridad que cumpla alguna coalición, aunque la otra cumpla una de menos prioridad. Solo hay
  empate (`SIMULTANEOUS_VICTORY`) si las dos cumplen esa misma condición. Todas las condiciones de
  ciudades del mismo tipo cuentan como una, para que el orden de la lista del reglamento no favorezca a
  nadie.
- **Desglose derivado.** El peso de cada aliado (ciudades objetivo y fichas en juego) es una consulta
  pura, `Victory.breakdown`, sobre el estado final. No se guarda.
- **`Conquest` no cambia.** La victoria solo lee sus consultas.

## Alternativas consideradas

- Deducir el resultado del estado en cada acción, sin guardarlo: el motor tendría que reevaluar las
  condiciones antes de cada acción, y el empate al acabar la campaña no se puede deducir de la posición
  sin ambigüedad.
- Tratar `next == null` como fin de campaña: confundiría el final con una posición imposible.
- Escribir las mayores de cada coalición en el código o en `RulesConfig`: el catálogo ya tiene el rol de
  cada nación, y duplicarlo podría contradecirlo.
- Desempatar por el orden de la lista cuando las dos coaliciones cumplen la misma condición: favorecería
  a un bando por un detalle de los datos.
- Guardar el desglose con el resultado: es derivable y obligaría a mantener dos fuentes.
- Comprobar las condiciones al cerrar el turno de cada bando: una victoria llegaría a mitad de turno,
  antes de que respondieran los demás bandos.

## Consecuencias

- Cualquier regla que corra al cerrar el turno (refuerzos, retiradas) tiene que ir antes del gancho de
  victoria en `onPhaseEnd`, para que se juzgue el estado completo del turno.
- Con «seguir jugando», las fases de los turnos de más llegan a reglas que pueden no tener datos para
  ellos (la tabla de refuerzos acaba en el último turno); cada regla decide qué hacer.
- Una acción de abandonar a voluntad no existe: si llega, será otra condición de fin con su propio motivo.
- Las partidas guardadas con la versión 6 dejan de leerse.
- La ADR 0017 anunciaba cómo se conectaría «seguir jugando»; esta la completa.
