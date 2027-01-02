# 0020. Transporte con las reglas de paso del movimiento

- **Estado:** Aceptada
- **Fecha:** 2026-11-30

## Contexto

El transporte (#13) lleva fichas terrestres por mar y por aire, y en el Avanzado deja cruzar estrechos
por un puente naval. Lo que cambia entre presets es dato del bloque `transport`: capacidad, coste de
subir y bajar (`points` o `whole_movement`) y puente (`straitBridge`). Hay tres riesgos:

- Que el camino hasta el transporte y el cruce por el puente tengan reglas de paso propias, distintas
  de las del movimiento (ADR 0018).
- Que el coste de subir y bajar se resuelva con ramas por preset.
- Que un transporte suelte carga a mitad de recorrido y siga moviendo.

Además, el combate (#11) elimina fichas y la carga de un transporte eliminado tiene que caer con él.

## Decisión

- **Paquete propio.** `core/.../transport` tiene `Transport` (`embark`, `disembark`, `resolveMove`,
  `eliminateWithCargo`, `boardingOptions`, `landingOptions`), `Airfields`, `TransportLog`,
  `TransportEvent` y `TransportRejection`. `StandardRuleset` solo delega.
- **Embarque y desembarque como acciones.** `Embark(ficha, transporte, ruta)` lleva la ruta por tierra
  hasta el transporte, así que andar y subir son una sola acción de la ficha. `Disembark(ficha, hex)` la
  baja junto al transporte. La carga queda en `Aboard`, fuera del tablero: el movimiento, la zona de
  control y el combate ya la ignoran sin cambios.
- **Las reglas de paso del movimiento.** La ruta de `Embark` se valida con `Movement.walk` y se aplica
  con `Movement.travel`, las mismas funciones que `MoveCounter`. El hex donde se baja se comprueba con
  `MovementBoard.endIssue`. El puente es un paso más de `MovementBoard` (`bridgeCost`): `MapGraph` guarda
  las orillas de cada estrecho y la búsqueda de alcance y la validación recorren ese enlace además de los
  seis vecinos. En la ruta, la otra orilla va justo tras la primera. Sin puente abierto, las orillas no
  son vecinas y el movimiento sin puentes no cambia.
- **El coste como dato.** `points(b, l)`: ruta + `b` ≤ factor para subir, y lo gastado este turno + `l`
  ≤ factor para bajar. `whole_movement`: la ficha sube desde parada y puede bajar cuando sea, porque el
  viaje es su turno. Lo gastado al subir queda en `TransportLog.spent`, que se vacía con el turno.
- **Sin movimiento fraccionado.** Bajar carga marca el transporte como movido. La carga que baja queda
  movida.
- **Avión con carga.** `resolveMove` envuelve `Movement.resolve` y solo añade que el avión con carga
  acabe en un aeropuerto de su bando (`Airfields`).
- **Eliminación por llamada.** `Transport.eliminateWithCargo(estado, ficha)` elimina la ficha y su carga
  y emite `CargoLost`. El combate la llama en cada eliminación, también para fichas sin carga.
- **Estado y formato.** `GameState.transport` (`TransportLog`: lo gastado al subir y los cruces de cada
  puente en el turno) se vacía al cerrar la fase `end`. `GameJson` sube a la versión 6 con ese registro,
  `embark.path` y `disembark`.

## Alternativas consideradas

- **Una acción compuesta «subir, viajar y bajar».** No deja que la carga espere a bordo entre turnos ni
  aprovecha `Embark` y `Aboard`, que ya estaban en el estado.
- **Guardar lo gastado en el registro de movimiento.** Mezclaría dos registros y obligaría a cambiar el
  formato del movimiento por una regla de transporte.
- **El puente como paso por el hex del estrecho.** La terrestre tendría que «estar» en el mar, el alcance
  tendría que recordar por qué orilla entró y una zona de control sobre el estrecho cortaría el cruce,
  aunque el cruce no se detiene en él.
- **Un bus de eventos para la eliminación.** El motor no tiene oyentes. Añadirlos solo para esto sería
  un mecanismo más grande que el problema.

## Consecuencias

- El puente vale a la vez para `MoveCounter`, para la ruta de `Embark` y para el alcance de la interfaz
  y la IA.
- Toda eliminación de fichas fuera del transporte tiene que pasar por `eliminateWithCargo`. Si no, deja
  carga a bordo de una ficha eliminada.
- Las opciones (`boardingOptions`, `landingOptions`) se aceptan siempre como acción, porque usan las
  mismas comprobaciones que `embark` y `disembark`.
- La entrada conjunta de transporte y carga como refuerzo es de la colocación de refuerzos (#15).
