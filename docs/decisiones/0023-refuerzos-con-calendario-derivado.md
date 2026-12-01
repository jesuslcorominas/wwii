# 0023. Despliegue y refuerzos con un calendario derivado del setup

- **Estado:** Aceptada
- **Fecha:** 2026-12-01

## Contexto

El despliegue inicial (turno 0) y la tabla de refuerzos (#15) son los que meten las fichas en el tablero.
El setup ya dice qué fichas despliega cada nación, cuántas recibe en cada turno y qué especiales del
Avanzado mueven o añaden fichas ([0013](0013-despliegue-y-refuerzos-como-dato.md)). El estado inicial deja
cada ficha del despliegue en `PendingDeployment` y el resto en `Reserve`
([0014](0014-estado-de-partida-y-reglamento-enchufable.md)). Falta decidir dónde se puede colocar cada ficha,
qué pasa con lo que no se coloca, quién coloca a los neutrales y cómo se recuerda que una bonificación ya
se cobró.

En la misma ola, retiradas (#12) y victoria (#17) tocan el motor y el formato de la partida. Victoria cuenta
las fichas por su ubicación.

## Decisión

- **Calendario derivado, sin estado nuevo.** `ReinforcementSchedule` asigna a cada ficha de la reserva su
  llegada a partir del setup y de los especiales activos. Para cada nación y tipo, en el orden del catálogo
  (el mismo que da ids al estado inicial), van primero las del despliegue aplazado, luego la tabla base turno
  a turno y por último las bonificaciones por ciudad en el orden del setup. Las que sobran no llegan nunca.
  Cada bonificación tiene sus propias fichas, así que está cobrada cuando esas fichas han salido de la
  reserva. `GameState` no cambia y el formato de la partida sigue en la versión 6.
- **Sin ubicaciones nuevas.** Un refuerzo está disponible mientras esté en `Reserve` y le toque en esta fase.
  El que no se coloca, o el de despliegue que no tiene ningún hex legal, pasa a `Eliminated`, como cualquier
  ficha fuera de la partida.
- **Colocación en un solo sitio.** `Placement` calcula los hexes legales de una ficha a partir del mapa, del
  dueño de las ciudades y del estado del territorio, que se lee de `Conquest` sin cambiarlo. `Reinforcements`
  aplica `PlaceCounter` y los cierres de las fases `deployment` y `reinforcements`. `StandardRuleset` llama a
  `Reinforcements` antes de su cierre de fase habitual.
- **Neutrales por el motor.** Los neutrales no tienen bando que juegue. Al cerrar el despliegue del último
  bando, el motor coloca sus fichas siempre igual: las terrestres repartidas por sus ciudades en orden de id,
  las aéreas por sus aeropuertos y las navales por su costa.
- **Aplazamiento antes de empezar.** `Ruleset.deploysAtStart` tiene valor por defecto. `StandardRuleset` lo
  niega a las naciones que un especial activo aplaza, y `GameEngine.start` deja sus fichas en la reserva.
- **Especiales genéricos.** El cambio de bando y las bonificaciones leen su nación, su bando y su condición
  de los datos del especial. Ningún nombre de nación ni de ciudad aparece en el código.
- **Voluntarios aplazados.** Un voluntario lucha por otro bando que su nación, y hoy el bando de una ficha
  sale siempre de su nación. El efecto `Volunteers` no se aplica: la nación despliega esas fichas. Queda para
  una issue aparte.

Las reglas de juego (dónde se coloca, qué se pierde, quién recibe) son decisiones de diseño del juego; esta
ADR solo fija cómo se modelan.

## Alternativas consideradas

- **Una ubicación `PendingReinforcement`:** la interfaz vería de un vistazo qué hay que colocar, pero cambia el
  formato de la partida y lo que cuenta la victoria. La misma información sale de
  `Reinforcements.available`.
- **Guardar las bonificaciones cobradas en el estado:** duplica lo que ya dicen las ubicaciones y obliga a subir
  el formato.
- **Hexes fijos para los neutrales en el setup:** cambia el formato del setup para algo que el motor puede
  decidir solo.
- **Bando por ficha para los voluntarios:** toca movimiento, combate y conquista, que se están cambiando en la
  misma ola.

## Consecuencias

- El orden de ids del catálogo pasa a ser parte del contrato: reordenar las fichas de una nación cambia qué
  ficha llega en cada turno. El estado inicial ya dependía de ese orden.
- Un reequilibrio que cambie la tabla de refuerzos cambia el calendario de las partidas guardadas. Ya pasaba
  con el despliegue: una partida guardada se juega con los mismos datos.
- Los turnos después del último, cuando la partida sigue, no tienen refuerzos.
- `Placement.reinforcementHexes` recorre todos los territorios y consulta su estado en cada llamada. Si la IA
  lo pide demasiado a menudo, se puede guardar en `GameContext` el reparto de ciudades por territorio.
