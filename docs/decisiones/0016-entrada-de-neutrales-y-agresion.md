# 0016. Tabla de entrada de neutrales en el catálogo y agresión como operación del motor

- **Estado:** Aceptada
- **Fecha:** 2026-11-29

## Contexto

La entrada en guerra (#16) necesita dos cosas que la [0015](0015-reglamento-como-configuracion-guardada.md)
no fijaba. Primero, dónde vive la tabla que dice a qué bando pasa cada neutral según el bando que lo
agrede. Segundo, cómo se produce una agresión, si el movimiento y el combate (#10, #11) todavía no
existen y cualquier regla futura que mueva o ataque tiene que poder provocarla.

## Decisión

- **La tabla de neutrales va en el catálogo.** Cada nación neutral lleva `joinsWhenAttacked`: el bando
  al que pasa para cada bando agresor. `CatalogValidator` exige una fila por bando beligerante y que el
  destino no sea neutral ni aliado del agresor. `CatalogJson` sube a `formatVersion` 2.
- **Criterio:** la tabla es igual en los dos reglamentos en que se inspiran los presets, así que es
  dato del teatro, como el bando inicial de cada nación. Si un teatro necesitara una tabla distinta por
  preset, iría a un bloque de `RulesConfig` y se guardaría con la partida.
- **La agresión es una operación del motor, no una `GameAction`.** `Diplomacy.aggression` (nación contra
  nación) y `Diplomacy.entry` (nación que entra en un hex) son funciones puras que devuelven
  `ActionResult`. Las llaman las reglas que mueven y atacan, que rechazan su acción con el mismo motivo o
  encadenan el estado y los eventos. Ningún jugador declara la guerra a mano.
- **La entrada programada es automática.** Al empezar el turno `earliestTurn`, la nación entra en guerra
  sola, desde `StandardRuleset.onPhaseEnd`. Equivale a «puede atacar desde ese turno» y no necesita
  estado nuevo: basta el `NationStatus` que ya había.
- **Occidentales y URSS son aliados** (`Side.isAlliedWith`): no pueden agredirse. El enum `Side` ya es
  fijo, así que la relación vive junto a él.
- EEUU entra por el bloque `WAR_ENTRY` (turno 8, sin entrada por ataque), igual que la URSS: queda
  guardado con la partida y se cambia por bloque.

## Alternativas consideradas

- Tabla en `RulesConfig.warEntry`: se guardaría con la partida, pero quedaría duplicada en cada preset
  sin cambiar, y obligaría a subir el formato de reglas y el de partida.
- `GameAction.DeclareWar`: permitiría entrar en guerra sin agresión, que no es una regla del juego.
- Un gancho nuevo `Ruleset.onTurnStart`: más explícito, pero cambia la interfaz que también toca la
  secuencia de turno (#9); `onPhaseEnd` con `turnSequence.next` basta.
- Deducir la entrada de EEUU de su primer refuerzo en el setup: sería implícito, y la entrada dejaría de
  ser configuración del reglamento.

## Consecuencias

- Las partidas guardadas no cambian de formato: la diplomacia solo cambia `NationStatus`.
- El replay depende del catálogo por su id, como ya dependía del mapa y del setup. Si la tabla de un
  catálogo cambia, cambia el resultado de las partidas viejas con ese catálogo.
- #10 y #11 tienen que llamar a `Diplomacy.entry` y a `Diplomacy.aggression` al mover y al atacar.
- Un catálogo nuevo tiene que dar su tabla a cada neutral; si no, no carga.
