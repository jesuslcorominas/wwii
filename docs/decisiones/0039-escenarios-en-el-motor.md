# 0039. Escenarios en el motor: zona jugable recortada en el contexto, secuencia por escenario y condiciones de ciudades que sustituyen

- **Estado:** Aceptada
- **Fecha:** 2026-12-20

## Contexto

El formato del setup ya describe escenarios ([formato del despliegue](../formato-despliegue.md#escenario)):
turno inicial y final, región por territorios, naciones activas, estado inicial de ciudades y naciones, y
condiciones de ciudades propias. Faltaba que el motor los jugase sin tocar cada regla y sin cambiar la
campaña, que tiene que dar exactamente el mismo estado y el mismo replay. Los escenarios son datos: nada del
código puede saber qué nación, bando o ciudad juega cada uno.

## Decisión

- **Todo pasa por el contexto.** `GameContext` calcula una vez lo que depende del escenario y las reglas lo
  leen de ahí: `map` (la zona jugable), `fullMap`, `turnSequence`, `playingSides` y `cityVictory`. Sin campos
  de escenario, cada uno es lo que era: el mismo mapa, la misma secuencia y los mismos bandos.
- **Zona jugable como mapa propio.** `ScenarioMap.crop` construye, con `HexMap.build`, un mapa con la tierra
  de los territorios de la región, el mar y los lagos vecinos, los ríos con los dos hexes dentro y los
  estrechos con las dos orillas dentro. Conserva el id del mapa completo, así que el estado y las partidas
  guardadas no cambian. El setup y el reglamento se validan contra el mapa completo.
- **Secuencia por escenario.** `Ruleset.turnSequenceFor(setup, catalog)` da la secuencia de la partida. Por
  defecto es `turnSequence`. `StandardRuleset` devuelve un `ScheduledTurnSequence` con `firstTurn` y los
  bandos que juegan. Los turnos conservan la numeración de la campaña, así que el orden de turno, el
  calendario y las entradas en guerra no cambian. Las firmas de `TurnSequence` tampoco.
- **Bandos que juegan.** Los del orden de turno con alguna nación activa por su bando inicial, calculados una
  vez. En una regla de iniciativa solo tiran ellos, y las coaliciones de la victoria solo los agrupan a ellos.
- **Naciones inactivas fuera del juego.** Sus fichas empiezan en `CounterLocation.Eliminated`, que ya
  significa «fuera del juego». Nada las devuelve ni las cuenta, no generan eventos (y por eso no salen como
  bajas) y sus entradas en guerra no se aplican. Sus territorios no pueden estar en la zona jugable
  (`InactiveNationTerritory`): un escenario que deja fuera naciones del mapa declara una región sin ellos.
- **Estado inicial.** Las ciudades de la zona tienen el dueño del escenario o el de su territorio. Una nación
  con estado en el escenario empieza con él. Sin él, empieza con su bando del catálogo y en guerra si el
  reglamento la pone en guerra al empezar o si su entrada programada es anterior al primer turno: esas
  entradas se dan por resueltas y no se disparan.
- **Victoria.** Las condiciones de ciudades del escenario sustituyen a las del reglamento, también para la IA
  y para las ciudades objetivo. La rendición, la aniquilación y la superioridad no cambian.
- **Reglas contra un escenario.** Las entradas en guerra y los tramos del orden de turno posteriores al último
  turno solo se señalan en un setup con forma de campaña. Un escenario cubre una parte de la campaña, y lo que
  el reglamento programa después simplemente no llega.

## Alternativas consideradas

- Filtrar la región en cada regla (alcance, colocación, retirada, transporte, IA): muchos puntos de cambio y
  fácil olvidar uno. El recorte en el contexto lo cubre todo a la vez.
- Pasar el primer turno y los bandos como parámetros de `TurnSequence`: cambia una firma que usan el motor, la
  interfaz y muchos tests.
- Una ubicación nueva para las fichas inactivas: obliga a subir el formato de partida guardada con migración,
  sin ganancia frente a `Eliminated`.
- Quitar las comprobaciones de turnos del validador de reglas para todo setup: la campaña se quedaría sin esa
  protección.

## Consecuencias

- La campaña se juega igual: con su setup, `map` es `fullMap` y la secuencia es la del reglamento.
- Una regla nueva debe leer `context.map`, `context.turnSequence` y `context.cityVictory`, no
  `ruleset.turnSequence` ni las condiciones del reglamento.
- Un reglamento que delega en otro (`by`) y sobrescribe `turnSequence` tiene que sobrescribir también
  `turnSequenceFor`.
- La interfaz dibuja `context.map`: hasta que muestre la región sobre el mapa completo, el tablero de un
  escenario con región enseña solo la zona jugable.
- Un bando que no tenga ninguna nación activa al empezar no juega en todo el escenario, aunque una nación
  activa pudiera pasarse a él después.
