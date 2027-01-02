# Estado de partida y motor

Cómo representa `core` una partida, cómo aplica las acciones, de dónde salen los dados y cómo se guarda
una partida para rehacerla. El código está en
`core/src/commonMain/kotlin/com/jesuslcorominas/mesademando/core/game/`. Las decisiones de fondo están en
[0014. Estado de partida, acciones y reglamento enchufable](decisiones/0014-estado-de-partida-y-reglamento-enchufable.md)
y, para la secuencia de turno, en
[0017. Orden de turno en el estado](decisiones/0017-orden-de-turno-en-el-estado.md). El movimiento
vive en `core/.../movement` (ver [Movimiento](#movimiento-coremovement) y la
[ADR 0018](decisiones/0018-alcance-de-movimiento-con-grafo-precalculado.md)) y el combate en
`core/.../combat` (ver [Combate](#combate-corecombat) y la
[ADR 0019](decisiones/0019-sistema-de-combate-como-estrategia.md)). El fin de partida vive en
`core/.../victory` (ver [Victoria](#victoria-corevictory) y la
[ADR 0024](decisiones/0024-victoria-al-final-de-cada-turno.md)).

## Qué hace `core/.../game` y qué no

| `core/.../game` | Fuera de este paquete |
|---|---|
| Estado inmutable, acciones, `GameEngine.apply` y `replay` | Las reglas de cada aspecto del juego: el movimiento vive en `core/.../movement`, el combate en `core/.../combat`, el transporte en `core/.../transport`, la diplomacia en `core/.../diplomacy`, la conquista en `core/.../conquest`, el despliegue y los refuerzos en `core/.../reinforcement` y las condiciones de victoria en `core/.../victory` |
| Chequeos comunes a cualquier reglamento y avance de fase | Qué es legal en cada reglamento: lo decide la implementación de `Ruleset` |
| RNG con semilla y tiradas registradas | Mostrar las tiradas (`ui`) |
| Formato JSON del estado y de la partida guardada | Leer y escribir ficheros o Firestore |

## Una partida

```
GameContext (mapa, catálogo, setup, reglamento) + semilla
        │  GameEngine.start
        ▼
  estado inicial ──▶ apply(acción 1) ──▶ estado 1 ──▶ apply(acción 2) ──▶ …
```

Partida = estado inicial (que lleva la semilla) + lista de acciones. `GameEngine.replay` aplica la
lista en orden y devuelve el estado final o la primera acción rechazada, con su índice y su motivo.

## Contexto

`GameContext(map, catalog, setup, ruleset)` reúne lo que no cambia durante la partida. También guarda,
construido la primera vez que se pide, el grafo del mapa para el movimiento (`movementGraph`). Al crearlo se
comprueba que el setup es del catálogo y encaja con el mapa (`SetupMapValidator`); si no, lanza
`IllegalArgumentException`, porque es un error de configuración y no una regla. El estado guarda los
ids de los cuatro, y `apply` rechaza un estado de otro contexto (`ContextMismatch`).

El contexto también calcula una vez lo que depende del escenario del setup, y las reglas lo leen de ahí
([ADR 0039](decisiones/0039-escenarios-en-el-motor.md)):

| Miembro | Qué es |
|---|---|
| `fullMap` | El mapa recibido. Contra él se validan el setup y el reglamento |
| `map` | El mapa en el que se juega: la zona jugable de la región (`ScenarioMap.crop`), con el id del completo. Sin región es `fullMap`. Movimiento, retirada, transporte, colocación, conquista, victoria e IA leen este, así que nada sale de la zona |
| `turnSequence` | La secuencia de la partida: `ruleset.turnSequenceFor(setup, catalog)` |
| `playingSides` | Bandos que juegan: los beligerantes o, con lista de naciones, los que tienen alguna nación activa por su bando inicial |
| `cityVictory` | Condiciones de ciudades: las del escenario, que sustituyen a las del reglamento, o las del reglamento |

## Estado (`GameState`)

| Campo | Qué es |
|---|---|
| `mapId`, `catalogId`, `setupId`, `rulesetId` | Con qué datos y qué implementación del reglamento se juega |
| `rules` | Valores de las reglas (`RulesConfig`), enteros; ver [Reglamento configurable](reglamento.md) |
| `seed` | Semilla con la que empezó la partida (identifica la partida) |
| `rng` | Estado actual del generador (`RngState`) |
| `position` | `TurnPosition(turn, side, phase)`: turno (0 es el despliegue), bando activo y fase |
| `turnOrder` | Orden en que juegan los bandos el turno actual, decidido al empezarlo (por iniciativa, si toca) |
| `counters` | Dónde está cada ficha del catálogo (`CounterLocation`) |
| `cityOwners` | Nación que controla cada ciudad, por `CityId` |
| `nations` | `NationStatus(side, atWar)` de cada nación: su bando actual y si está en guerra |
| `movement` | `MovementLog`: fichas que ya movieron este turno y, de las que acabaron en zona de control enemiga, los hexes enemigos con los que tienen que combatir. Se vacía al cerrar la fase `end` del bando |
| `combat` | `CombatLog`: fichas que ya combatieron (atacando o defendiendo) en el turno del bando activo y el avance tras combate abierto (`pendingAdvance`), si lo hay. Se vacía al cerrar la fase `end` del bando; el avance, ya al cerrar la fase `combat` |
| `result` | `GameResult` con el que acabó la partida, o `null` mientras se juega (ver [Victoria](#victoria-corevictory)). `isOver` dice si ya tiene resultado |

Las fases (`PhaseId`) las define el reglamento. El bando de una nación sale del estado (`sideOf`), no
del catálogo, porque cambia durante la partida.

Ubicaciones de una ficha:

| `CounterLocation` | Significado |
|---|---|
| `OnMap(hex)` | En el tablero |
| `PendingDeployment(territory)` | Del despliegue inicial, esperando a que su bando la coloque en un hex del territorio |
| `Reserve` | Todavía fuera de juego: un refuerzo futuro |
| `Aboard(carrier)` | Transportada por otra ficha |
| `Eliminated` | Fuera de la partida para siempre |

Consultas: `locationOf`, `countersAt(hex)`, `countersAboard`, `countersIn`, `sideOf`, `isAtWar`,
`ownerOf(city)` y `controllerOf(city)`. Las listas de fichas salen ordenadas por id. Para cambiar el
estado se usan `withCounter`, `withCityOwner` y `withNation`, que devuelven un estado nuevo.

### Cómo crece el estado

Las reglas que vienen (#9-#17) añaden lo que necesiten (producción, suministro, bonificaciones
cobradas…) como campos tipados nuevos de `GameState`, con valor por defecto,
su DTO en `GameJson` y su test de ida y vuelta. El reglamento también va tipado (`rules`, un
`RulesConfig` completo, ver [Reglamento configurable](reglamento.md)), no como un saco genérico: cualquiera
(motor, IA, interfaz) lee el estado sin conocer el reglamento que lo escribió. Como ya hay
partidas guardadas en los dispositivos, cambiar el formato exige subir `formatVersion` y decidir si la
versión anterior se migra o se rechaza con su motivo. Ver la
[ADR 0014](decisiones/0014-estado-de-partida-y-reglamento-enchufable.md) y la
[ADR 0034](decisiones/0034-formato-de-partida-guardada.md).

### Estado inicial

`GameEngine.start(seed)`:

- Recorre el catálogo por nación y tipo. Las primeras fichas de cada tipo van, en el orden del
  despliegue del setup, a `PendingDeployment` en su territorio; el resto queda en `Reserve`. Las fichas
  de un tipo son iguales, así que el reparto de ids es arbitrario pero siempre el mismo.
- Las fichas de las naciones que el escenario deja fuera (`setup.isActive`) empiezan en `Eliminated`. Nada
  las devuelve ni las cuenta, y no generan eventos, así que tampoco salen como bajas.
- Cada ciudad de la zona jugable es del dueño que da el escenario (`initialCityOwners`) o, si no lo da, de la
  nación del territorio de su hex. Las ciudades de fuera de la región no tienen dueño.
- Cada nación empieza con el bando y el estado de guerra del escenario (`initialStatus`). Si no los da,
  empieza en su bando del catálogo y en guerra si el reglamento lo dice (`Ruleset.atWarAtStart`; por
  defecto, las que no son neutrales ni de entrada tardía) o si su entrada programada es anterior al primer
  turno del escenario.
- La posición y el orden son los de `context.turnSequence.first()` (el despliegue, sin dados) y el
  generador empieza en la semilla.
- Una nación cuyo despliegue aplaza el reglamento (`Ruleset.deploysAtStart`, por defecto ninguna) no
  despliega: todas sus fichas empiezan en `Reserve`. Los demás especiales del Avanzado se aplican al jugar
  (ver [Despliegue y refuerzos](#despliegue-y-refuerzos-corereinforcement)).

## Acciones (`GameAction`)

Cada acción lleva el bando que la emite (`side`).

| Acción | Qué pide |
|---|---|
| `EndPhase(side)` | Cerrar la fase actual |
| `LoseTurn(side)` | Perder lo que queda del turno, en cualquier fase: se coloca lo pendiente, no se mueve ni se ataca y el turno se cierra |
| `PlaceCounter(side, counter, hex)` | Colocar una ficha del despliegue o un refuerzo |
| `MoveCounter(side, counter, path)` | Mover una ficha por una ruta de hexes (sin el de salida) |
| `DeclareCombat(side, targets, attackers)` | Atacar las fichas de unos hexes con unas fichas, declaradas antes de tirar |
| `Embark(side, counter, carrier, path)` | Llevar una ficha terrestre por tierra por `path` (vacía si ya está junto al transporte) y subirla a un transporte |
| `Disembark(side, counter, hex)` | Bajar una ficha transportada a un hex vecino de su transporte |
| `AdvanceAfterCombat(side, counter, hex)` | Avanzar con un atacante vencedor al hex que el combate dejó vacío |

## Aplicar una acción

`GameEngine.apply(state, action)` devuelve `ActionResult`:

- `Applied(state, events)`: el estado nuevo y lo que pasó, en orden.
- `Rejected(reason)`: la acción es ilegal y el estado no cambia. Nunca hay excepciones para las reglas.

Pasos:

1. **Chequeos comunes** (`EngineRejection`): contexto correcto (mapa, catálogo, setup, reglamento y
   configuración de las reglas), partida sin terminar (`GameOver`, con el resultado: una partida
   terminada no acepta ninguna acción, no gasta dados y no cambia), posición posible en la secuencia del reglamento (`InvalidPosition`,
   ver abajo), `side` es el bando activo, las fichas
   existen y son del bando que actúa, los hexes están en el mapa, la ruta, los objetivos y la lista de
   atacantes no están vacíos, los objetivos no repiten hexes (`NoTargets`, `RepeatedHex`) y nada repite
   fichas.
2. **`EndPhase`**: el motor pide a `turnSequence.next` lo que sigue; si la posición no tiene nada detrás,
   rechaza con `NoNextPhase` sin ejecutar el gancho. Si no, llama a `Ruleset.onPhaseEnd` con ese paso y emite
   `PhaseEnded`. Si el gancho dejó un resultado en el estado, la partida acaba: la posición se queda en la
   fase cerrada y se emite `GameEnded`. Si no, y sigue otra fase o bando del mismo turno, pasa a esa
   posición. Si empieza un turno, llama a `turnSequence.startTurn` con los mismos dados (la iniciativa se
   tira después de los efectos de fin), guarda el orden nuevo en `turnOrder` y emite `TurnStarted`.
   Termina con `PhaseStarted`. Si lo que sigue es el fin de la campaña (`TurnStep.CampaignOver`) y nadie
   ha ganado, la partida acaba en empate (`GameResult.Drawn` con `CAMPAIGN_OVER`) y se emite `GameEnded`.
3. **`LoseTurn`**: hasta que cambia el bando activo o el número de turno, o acaba la partida, el motor coloca lo
   que ofrece `Ruleset.placements` (`AutoPlacement`), quita lo que impediría cerrar (`withoutObligations`) y
   cierra la fase como en el paso 2. Ver [Turno perdido](#turno-perdido).
4. **El resto de acciones**: `Ruleset.resolve`. Por defecto, `NotSupported`.
5. El motor guarda en el estado nuevo el generador tal como quedó y, si hubo tiradas, añade el evento
   `DiceRolled`.

Los eventos y los motivos de rechazo no se guardan: un replay los vuelve a producir.

**Copias al entrar.** `GameState` y las acciones son `data class` con listas y mapas, así que quien los
construye puede quedarse una referencia mutable. El motor no se fía: `apply` trabaja sobre una copia
propia de las colecciones del estado (orden de turno, ubicaciones, dueños, naciones y registros) y de la
acción (rutas, objetivos y atacantes), `start` construye las suyas y `GameJson` decodifica a colecciones
nuevas. Cambiar después la lista o el mapa de quien llama no altera el estado ni los eventos que devolvió
el motor (`EngineCopiesTest`). Ver la [ADR 0027](decisiones/0027-topes-y-copias-en-los-datos.md).

### Turno perdido

Cierra solo el turno de quien ha dejado pasar el plazo en una [partida online](online.md#5-plazo-y-turno-perdido).
El motor no sabe de plazos: aplica la acción del bando activo, venga de donde venga.

- **Lo jugado se queda.** Puede llegar a mitad de turno. Nada se mueve, las fichas a bordo siguen a bordo y un
  avance abierto se cierra sin avanzar.
- **Colocación.** `AutoPlacement.placeActive` coloca cada ficha ofrecida, por id, en el hex ofrecido con menos
  fichas, el primero si hay empate. Es la misma del despliegue automático de la interfaz. Una ficha sin hex
  legal se pierde, como al cerrar la fase a mano.
- **Ataques obligatorios.** Se perdonan. Es la única diferencia con colocar y cerrar cada fase a mano.
- **Fin de la partida.** Conquista y victoria se comprueban como siempre, así que la partida puede acabar en un
  turno perdido, y ganarla quien lo pierde. No se tira la iniciativa del turno siguiente.
- **Iniciativa.** Si empieza un turno, se tira con los dados del estado. Si el mismo bando juega el primero, ese
  turno nuevo no se pierde.
- Si el reglamento rechaza cerrar una fase, se rechaza la acción entera.

## El reglamento (`Ruleset`)

Punto de extensión del motor. Clásico y Avanzado son la misma implementación, `StandardRuleset`, con
distinta configuración (`RulesConfig`); cada regla que difiere entre ellos lee esa configuración, nunca
un `if (classic)` del motor. Valores, presets y opciones en [Reglamento configurable](reglamento.md).

| Miembro | Para qué |
|---|---|
| `id` | Qué implementación es (`standard`). Lo guarda el estado |
| `config` | Valores de las reglas. `GameContext` comprueba que encajan con los datos, `start` los copia a `GameState.rules` y `apply` rechaza un estado con otros (`RulesMismatch`, con las partes que difieren) |
| `turnSequence` | Orden de turnos, bandos y fases de la campaña (`TurnSequence`, ver abajo) |
| `turnSequenceFor(setup, catalog)` | La secuencia de una partida de ese setup. Por defecto, `turnSequence`. `StandardRuleset` devuelve la misma para la campaña y, para un escenario, la que empieza en su primer turno y solo juegan sus bandos. Un reglamento que delega en otro (`by`) y sobrescribe `turnSequence` tiene que sobrescribir también esta |
| `atWarAtStart(nation)` | Quién está en guerra al empezar |
| `deploysAtStart(setup, nation)` | Si la nación despliega al empezar o el reglamento aplaza su despliegue. Por defecto, sí |
| `onPhaseEnd(context, state, step, dice)` | Lo que pasa al cerrar una fase. `step` es lo que viene después (`TurnStep`), que el motor ya ha calculado para saber si la fase se puede cerrar: el reglamento lo recibe en lugar de volver a pedírselo a `turnSequence` |
| `actionsIn(fase)` | Qué tipos de acción, además de `EndPhase` y `LoseTurn`, admite la fase. Es una consulta para los jugadores (la interfaz, la IA), que así no comparan ids de fase; la legalidad de cada acción sigue siendo de `resolve`. Por defecto, ninguno |
| `resolve(context, state, action, dice)` | Aplicar las acciones que no son `EndPhase` ni `LoseTurn` |
| `withoutObligations(state)` | El estado sin lo que el bando activo debe hacer, aparte de colocar, para cerrar la fase; lo usa `LoseTurn`. Por defecto, el mismo; en `StandardRuleset`, sin los ataques a los que obligan las zonas de control |
| `closesItself(fase)` | Si en esa fase nadie actúa, de modo que la interfaz la cierra en cuanto empieza (con `EndPhase`, así que queda en la partida guardada). Por defecto ninguna; en `StandardRuleset`, la de fin |

`Rejection` y `GameEvent` son interfaces abiertas: cada reglamento añade sus motivos y eventos.

`StandardRuleset` resuelve `PlaceCounter` en las fases `deployment` y `reinforcements` con
[`Reinforcements`](#despliegue-y-refuerzos-corereinforcement), `MoveCounter`, `Embark` y `Disembark` en la
fase `movement` con `Transport` (que delega el movimiento en `Movement.resolve`), y `DeclareCombat` y
`AdvanceAfterCombat` con `Combat.resolve` y `Combat.advance` en la fase `combat`. Al cerrar `deployment` o
`reinforcements`, antes que nada, aplica el cierre de los refuerzos. No cierra la fase `combat` mientras
quede una obligación de zona de control (`Combat.closePhase`) y, al cerrarla, cierra el avance que quedara
abierto. Al cerrar la fase `end` aplica la [conquista](#conquista-coreconquest) y después vacía
`GameState.movement`, `GameState.combat` y `GameState.transport`. Si el bando es el último del turno,
comprueba después las condiciones de [victoria](#victoria-corevictory).

## Movimiento (`core/.../movement`)

Reglas y valores de cada preset en [Reglamento configurable](reglamento.md#movimiento-y-zona-de-control).

| Función | Qué hace |
|---|---|
| `Movement.reachable(contexto, estado, ficha)` | `Reach` de la ficha: hexes donde puede acabar (`destinations`, con coste mínimo y si la deja en zona de control enemiga) y `pathTo(hex)`, la ruta más barata. `null` si no está en el tablero o ya movió |
| `Movement.reachableForSide(contexto, estado, bando)` | Lo mismo para todas las fichas del bando que pueden mover, por id, calculando una sola vez la ocupación y las zonas de control |
| `Movement.explain(contexto, estado, ficha, hex)` | Por qué la ficha no puede acabar en `hex` (`MovementRejection`: ya movió, terreno, territorio, ocupado, `TooFar` con el coste de la ruta más barata o `Unreachable` si ninguna ruta llega), o `null` exactamente cuando `hex` es un destino de `reachable`. Mismo tablero y misma búsqueda (ADR 0037) |
| `Movement.resolve(contexto, estado, acción, faseDeMovimiento)` | Valida y aplica una `MoveCounter` |
| `Belligerence.withoutNewWars()` | La misma beligerancia, pero sin entrar en territorio de naciones fuera de la guerra: con ella, el alcance da rutas que no meten a nadie en la guerra. Solo para consultas; la acción se valida con la del reglamento |

- **Puro y sin fase.** El alcance no mira la fase: la interfaz y la IA pueden planificar en cualquier
  momento. `resolve` exige la fase de movimiento.
- **Las mismas reglas.** El alcance y la validación usan las mismas funciones de paso: toda ruta de
  `pathTo` se acepta, con el coste que anuncia el alcance, y ningún hex fuera del alcance se acepta.
- **Guerra y territorios** se consultan a `Belligerence` (`areEnemies`, `mayEnterTerritoryOf`,
  `enter`). La implementación es `DiplomaticBelligerence`, sobre la [diplomacia](#diplomacia):
  enemigas son las naciones en guerra de bandos no aliados (`isAlliedWith`). Se entra siempre en el
  territorio propio o aliado y en el de otra nación solo si `Diplomacy.aggression` lo permite. Entrar
  en un hex es `Diplomacy.entry`, que puede meter en la guerra a un neutral o a la URSS; sus eventos
  `NationEnteredWar` se encadenan tras los del movimiento.
- **Al aplicar** la ficha pasa al último hex, entra en `movement.moved` y, si acaba en zona de control
  enemiga, en `movement.mustAttack` con los hexes de las fichas enemigas vecinas. Después se aplica,
  en el orden de la ruta, la entrada en cada hex de tierra (`Belligerence.enter`).

| Evento (`MovementEvent`) | Cuándo |
|---|---|
| `CounterMoved(ficha, desde, ruta, coste)` | Siempre, el primero |
| `ZoneOfControlEntered(ficha, hex, hexesEnemigos)` | La ficha acaba en zona de control enemiga y tiene que combatir |

| Rechazo (`MovementRejection`) | Cuándo |
|---|---|
| `NotMovementPhase` | Fuera de la fase de movimiento |
| `NotOnMap` | La ficha no está en el tablero (reserva, embarcada, eliminada…) |
| `AlreadyMoved` | La ficha ya movió este turno |
| `NotAdjacent`, `RepeatedHex` | Ruta rota, que repite un hex o vuelve al de salida |
| `WrongTerrain` | Terrestre fuera de tierra, naval fuera del mar, o cualquiera que acaba en un lago |
| `ForbiddenTerritory` | Territorio en el que la nación de la ficha no puede entrar |
| `Blocked` | Hex con fichas que no se pueden atravesar |
| `StoppedByZoneOfControl` | La ruta sigue después de un hex con zona de control enemiga |
| `DestinationOccupied` | El último hex no está vacío |
| `TooFar` | El coste supera el factor de movimiento |

**Puente en estrechos.** Si el reglamento tiene `transport.straitBridge`, una terrestre pasa de una
orilla de un estrecho a la otra cuando en el estrecho hay una naval de su bando con cruces libres este
turno. En la ruta, la otra orilla va justo después de la primera. Es un paso más de `MovementBoard`
(`bridgeCost`), así que el alcance y la validación lo tratan igual. `MapGraph` guarda las orillas de
cada estrecho (`bridgesFrom`). Si varios estrechos unen las mismas orillas, vale cualquiera con puente
abierto y cuenta el cruce el primero en el orden del mapa (`openStrait`). Sin puente abierto, las dos
orillas no son vecinas (`NotAdjacent`, como antes). Al aplicar, cada cruce suma uno en `transport.bridgeCrossings` de esa naval
y emite `TransportEvent.StraitCrossed` tras `CounterMoved`.

## Combate (`core/.../combat`)

Reglas y valores de cada preset en [Reglamento configurable](reglamento.md#combate). Decisiones en la
[ADR 0019](decisiones/0019-sistema-de-combate-como-estrategia.md).

| Función | Qué hace |
|---|---|
| `Combat.resolve(contexto, estado, acción, faseDeCombate, dados)` | Valida y aplica una `DeclareCombat` |
| `Combat.preview(contexto, estado, acción)` | `CombatPreview.Illegal(motivo)` o `CombatPreview.Legal(combate, probabilidades, eventos)`, sin tirar ni mirar la fase. Los eventos son los de la agresión, que van antes de los dados (`NationEnteredWar`) |
| `Combat.openObligations(contexto, estado)` | Las obligaciones de zona de control abiertas, por id de ficha: cada ficha obligada que sigue en el tablero y no ha combatido, con sus objetivos abiertos |
| `Combat.closePhase(contexto, estado)` | Por qué no se puede cerrar la fase de combate (`UnfulfilledObligation` de la primera obligación abierta), o `null` |
| `Combat.advance(contexto, estado, acción, faseDeCombate)` | Valida y aplica un `AdvanceAfterCombat`, sin tirar dados |
| `CombatResolvers.of(combat).odds(combate)` | Las probabilidades de un `Battle` ya montado |

- **Antes de tirar.** `BattleSetup` comprueba la acción entera y monta un `Battle`: tipo
  (`SURFACE`, `AIR`, `COMBINED`), atacantes y defensores como `Fighter` con su factor, su suma a la
  tirada y su factor ante una tirada de eliminación. Cada `Fighter` lleva sus causas en `modifiers`
  (`CombatModifier`: montaña, río, ataque combinado), y `Fighter.of` saca de ellas esos tres valores. La
  agresión se aplica también antes de tirar. Un rechazo no toca el generador.
- **Sistema como estrategia.** `CombatResolvers.of(config.combat)` elige `ScaledDieResolver` o
  `UnitRollsResolver`. Cada uno dice quién puede combatir junto, resuelve con un `FaceSource` (en
  partida, los `Dice` del estado) y calcula las probabilidades exactas.
- **Al aplicar**, los atacantes y defensores entran en `combat.fought` y las perdedoras que caen pasan a
  `CounterLocation.Eliminated`. Con `loser = retreat`, `Retreat` mueve a las perdedoras que quedan
  (y a las propias que fallan el chequeo) con los dados del estado, y si gana el atacante el combate deja
  abierto el avance (`PendingAdvance`: hexes vaciados y atacantes supervivientes). Reglas en
  [Retirada y avance](reglamento.md#retirada-y-avance-12).
- **Probabilidades** (`CombatOdds`): `attackerWins`, `defenderWins`, `noEffect`, y `attackerLosses[n]` y
  `defenderLosses[n]`, la probabilidad de que caigan exactamente n fichas de cada bando, con sus
  medias (`expectedAttackerLosses`, `expectedDefenderLosses`).

| Evento | Cuándo |
|---|---|
| `DiplomacyEvent.NationEnteredWar` | Primero, si el ataque mete a una nación en la guerra |
| `CombatEvent.CombatResolved(tipo, atacantes, defensores, rondas, ganador, tiradasDeBajas)` | Siempre. Cada ronda lleva el resultado de cada bando y la cara del dado de cada resultado; hay más de una si el empate se repite. Sin ganador, el combate no tuvo efecto |
| `CombatEvent.CounterEliminated(ficha, hex)` | Uno por ficha eliminada, en el orden en que caen. Si llevaba carga, le sigue `TransportEvent.CargoLost` |
| `CombatEvent.CounterRetreated(ficha, desde, hasta)` | Una perdedora (o una propia que falla el chequeo) se retira. Las que no tienen salida dan `CounterEliminated` |
| `CombatEvent.StandCheck(ficha, cara, aguanta)` | Chequeo de una ficha propia que atravesó una retirada, justo después de esa retirada y en el orden del camino |
| `CombatEvent.CounterAdvanced(ficha, desde, hasta)` | Un atacante vencedor avanza; si entra en un neutral, le preceden los eventos de la diplomacia |

| Rechazo (`CombatRejection`) | Cuándo |
|---|---|
| `NotCombatPhase` | Fuera de la fase de combate |
| `NotOnMap` | Un atacante no está en el tablero |
| `AlreadyFought` | Un atacante o un defensor ya combatió este turno |
| `EmptyTarget` | Un hex objetivo sin fichas |
| `MixedTypes` | Aire y superficie mezclados fuera de un ataque combinado |
| `CombinedAgainstMountain` | Ataque combinado contra un defensor en montaña, si las reglas no lo dejan |
| `TooManyCounters` | Más fichas por bando que el máximo del sistema |
| `NotAdjacent`, `NoAttackerNextTo` | Fichas que no están al lado según el sistema |
| `MixedDefenderSides` | Defensores de bandos distintos tras la agresión |
| `ObligationIgnored` | El combate deja fuera objetivos que una ficha detenida por zona de control tiene que atacar |
| `UnfulfilledObligation` | Al cerrar la fase de combate, una ficha obligada no ha atacado |
| `NoAdvanceOpen` | Un avance sin opción abierta: ningún combate la dejó o ya caducó |
| `NotAnAdvancer`, `NotAnAdvanceHex` | La ficha no es un atacante superviviente del combate, o el hex no es un objetivo vaciado, o ya se usó |
| `NotAdjacent`, `WrongTerrain` | En un avance, el hex no es vecino de la ficha o no es de su terreno |

Los rechazos de la diplomacia (`AggressorNotAtWar`, `NotAnEnemy`, `CannotBeAttacked`) llegan tal cual.

## Transporte (`core/.../transport`)

Reglas y valores de cada preset en [Reglamento configurable](reglamento.md#transporte). Ver la
[ADR 0020](decisiones/0020-transporte-con-las-reglas-de-paso-del-movimiento.md).

| Función | Qué hace |
|---|---|
| `Transport.embark(contexto, estado, acción, faseDeMovimiento)` | Valida y aplica un `Embark` |
| `Transport.disembark(contexto, estado, acción, faseDeMovimiento)` | Valida y aplica un `Disembark` |
| `Transport.resolveMove(contexto, estado, acción, faseDeMovimiento)` | `MoveCounter`: un avión con carga tiene que acabar en un aeropuerto controlado; lo demás es `Movement.resolve` |
| `Transport.reachable(contexto, estado, ficha)` | El alcance de `Movement.reachable` con la regla del aéreo con carga: solo aeropuertos que controla su bando. Toda ruta suya se acepta como `MoveCounter`, y ningún otro hex |
| `Transport.eliminateWithCargo(estado, ficha)` | Elimina la ficha y todo lo que lleva a bordo. El combate la llama en cada eliminación |
| `Transport.boardingOptions(contexto, estado, ficha)` | Transportes a los que puede subir ahora, cada uno con la ruta más barata por tierra hasta él |
| `Transport.landingOptions(contexto, estado, ficha)` | Hexes donde puede bajar ahora |
| `Transport.capacityOf(reglas, tipo)` | Fichas terrestres que lleva una ficha de ese tipo |
| `Airfields.isControlledBy(contexto, estado, hex, bando)` | Si el hex es un aeropuerto que controla el bando |

- **Carga.** Una ficha a bordo está en `Aboard(carrier)`: no está en el tablero, así que no mueve, no
  combate, no ocupa hex, no tiene zona de control ni entra en territorios hasta que baja. Viaja con su
  transporte.
- **Subir.** La ruta de `Embark` se valida con las mismas funciones que `MoveCounter` (`Movement.walk`)
  y se aplica igual, entradas en territorios incluidas (`Movement.travel`). La carga queda movida y lo
  gastado (ruta y subida) queda en `transport.spent`.
- **Bajar.** El hex tiene que admitir el final de un movimiento terrestre (`endIssue`: vacío, tierra, un
  territorio en el que puede entrar). La entrada pasa por `Belligerence.enter` y, si el hex está en
  zona de control enemiga, la carga entra en `movement.mustAttack`. Carga y transporte quedan movidos.
- **Las opciones** de `boardingOptions` y `landingOptions` se aceptan siempre como acción, y ninguna
  otra.

| Evento (`TransportEvent`) | Cuándo |
|---|---|
| `Embarked(ficha, transporte, desde, ruta, coste)` | La ficha subió; `coste` es lo que gastó (ruta y subida, o todo el factor) |
| `Disembarked(ficha, transporte, hex)` | La ficha bajó; le sigue `ZoneOfControlEntered` si toca, y los eventos de la diplomacia |
| `StraitCrossed(ficha, naval, estrecho, desde, hasta)` | Una terrestre cruzó un estrecho por el puente |
| `CargoLost(transporte, carga)` | `eliminateWithCargo` eliminó un transporte con carga |

| Rechazo (`TransportRejection`) | Cuándo |
|---|---|
| `NotMovementPhase` | Fuera de la fase de movimiento |
| `NotCargo`, `NotCarrier` | La carga no es terrestre, o el transporte no es naval ni aéreo |
| `NotOnMap`, `AlreadyMoved` | La carga o el transporte no están en el tablero, o la carga ya movió |
| `CarrierFull` | El transporte ya lleva su capacidad |
| `NotNextToCarrier` | La carga no acaba junto al transporte, o el hex de bajada no es vecino suyo |
| `NotAtControlledAirport` | Un avión carga o descarga fuera de un aeropuerto de su bando, o acaba con carga fuera de uno |
| `StoppedByZoneOfControl` | La ruta hasta el transporte acaba en zona de control enemiga |
| `MustStartNextToCarrier` | Con `whole_movement`, la carga no puede mover por tierra antes de subir |
| `NotEnoughMovement` | Subir o bajar cuesta más de lo que le queda |
| `NotAboard` | La ficha que baja no está a bordo |
| `CannotLand` | El hex no es tierra, está ocupado o es de un territorio en el que no puede entrar |

## Secuencia de turno (`TurnSequence`)

| Función | Qué hace |
|---|---|
| `first()` | Posición y orden del despliegue (`TurnStart`). Sin dados |
| `next(posición, orden, últimoTurno)` | Pura: `TurnStep.Within(posición)` para otra fase u otro bando del mismo turno, `TurnStep.NewTurn(turno)` al acabar el turno y `TurnStep.CampaignOver` al acabar la última fase del último turno. Nunca lanza: con una posición imposible devuelve `null` |
| `startTurn(turno, ordenAnterior, dados)` | Decide el orden del turno y su primera posición. En un turno de iniciativa tira con `Dice` y devuelve las tiradas |
| `check(posición, orden, últimoTurno)` | Por qué la posición no puede darse (`PositionIssue`), o `null` |
| `phasesOf(turno)` | Fases que juega cada bando en ese turno, en orden: la del despliegue en el turno 0 y las del turno en los demás. Pura; la usa la barra de la partida |

En el turno 0 cada bando coloca su despliegue en `deploymentPhase`; del primer turno (`firstTurn`, 1 en la
campaña) al último (`setup.lastTurn`), cada bando del orden juega todas sus fases seguidas. Los turnos
conservan la numeración de la campaña: un escenario que empieza en el 3 pasa del despliegue al turno 3, y el
despliegue sigue el orden del tramo de ese turno. `ScheduledTurnSequence` admite también `sides`: solo esos
bandos juegan, cada tramo conserva su orden sin los demás y en un tramo de iniciativa solo tiran ellos. `PhasedTurnSequence` reúne ese
recorrido; `FixedTurnSequence(sides, phases, deploymentPhase)` lo usa con un orden fijo y
`ScheduledTurnSequence` (la de `StandardRuleset`) con el orden por tramos de la configuración, tirando
la iniciativa en los tramos que la piden. Con `keepPlaying` (`StandardRuleset` lo activa con
`victory.afterLastTurn = KEEP_PLAYING`), tras el último turno no llega `CampaignOver` sino el turno
siguiente, sin tope: los turnos de más siguen la regla del último tramo y `check` los admite. Fases y orden de cada preset en
[Reglamento configurable](reglamento.md#orden-de-turno-y-fases).

**Posiciones imposibles.** Un estado puede llegar corrupto o manipulado (partida guardada, Firestore).
Antes de cualquier acción, el motor pasa `check` y rechaza con `EngineRejection.InvalidPosition`:

| `PositionIssue` | Cuándo |
|---|---|
| `TurnOutOfRange` | Turno negativo, anterior al primero del escenario (salvo el despliegue), o mayor que `setup.lastTurn` si la partida no sigue tras el último turno |
| `OrderDoesNotFitTurn` | Orden con bandos repetidos, o que no es el del tramo (fijo: exactamente sus bandos; iniciativa: cualquier orden de sus bandos; despliegue: el orden de referencia del turno 1) |
| `SideNotInOrder` | El bando activo no juega en ese orden |
| `PhaseNotInTurn` | Fase que no es la del despliegue en el turno 0, o que no es del turno en los demás |

**Un jugador con varios bandos.** `PlayerSeats(Map<PlayerId, Set<Side>>)` dice qué bandos lleva cada
jugador (un bando, un jugador como mucho; los neutrales no se juegan). La secuencia nunca junta bandos:
quien lleva los Aliados y la URSS juega cada uno en su momento y manda las acciones con el bando activo
(`activePlayer(state)`). Se guarda con la partida (`SavedGame.seats`, ver [Formato JSON](#formato-json)).

**Entrada en guerra al cambiar de turno.** `StandardRuleset.onPhaseEnd` mira qué viene
(`turnSequence.next`): si es `TurnStep.NewTurn`, llama a `Diplomacy.startOfTurn` y las naciones con
entrada retrasada que tocan entran en guerra. Sus eventos van antes de `PhaseEnded`, `TurnStarted` y
`PhaseStarted`, y antes de la tirada de iniciativa del turno nuevo.

## Diplomacia

`core/.../diplomacy/Diplomacy` decide quién está en guerra y con qué bando. Son funciones puras sobre el
estado que llaman las reglas; no hay ninguna acción para declarar la guerra: entra quien es agredido o
quien llega a su turno. Las decisiones están en la
[ADR 0016](decisiones/0016-entrada-de-neutrales-y-agresion.md) y los valores en
[Reglamento configurable](reglamento.md#entrada-en-guerra-16).

| Función | Qué hace |
|---|---|
| `aggression(context, state, agresor, objetivo)` | El agresor ataca al objetivo. Devuelve `ActionResult`: la regla que la llama (combate) rechaza su acción con el mismo motivo o encadena el estado y los eventos |
| `entry(context, state, agresor, hex)` | Una ficha del agresor entra en un hex. En el mar o en territorio propio o aliado no pasa nada; si no, es una agresión contra la nación del territorio. La llamará el movimiento |
| `startOfTurn(context, state, turno)` | Mete en guerra, por orden de id, a las naciones con entrada retrasada que tocan. Las entradas anteriores al primer turno del escenario ya están resueltas en el estado inicial y no se disparan, y las naciones inactivas nunca entran. Lo llama `StandardRuleset.onPhaseEnd` |
| `canAttack(state, nación)` | Solo puede atacar una nación en guerra |
| `alliedTerritories(context, state, nación)` | Territorios de las naciones del bando actual de la nación: donde refuerza EEUU, que no está en el mapa |

Resultado de una agresión:

| Caso | Resultado |
|---|---|
| Alguna nación no está en la partida | `DiplomacyRejection.UnknownNation` |
| El agresor no está en guerra (un neutral, la URSS antes de entrar) | `AggressorNotAtWar` |
| Son del mismo bando o de bandos aliados (Occidentales y URSS) | `NotAnEnemy` |
| El objetivo es neutral | Pasa al bando de su fila del catálogo para el bando del agresor, en guerra |
| El objetivo está fuera de la guerra y su entrada es `unlessAttacked` | Entra en guerra en su bando |
| El objetivo está fuera de la guerra y su entrada no lo permite | `CannotBeAttacked` |
| El objetivo ya está en guerra | Sin cambios ni eventos |

Cada entrada emite `DiplomacyEvent.NationEnteredWar(nación, bando, causa)`, con causa
`WarEntryCause.Scheduled(turno)` o `WarEntryCause.Attacked(agresor)`. Es lo que leerá el resumen de
turno de la interfaz. Los bandos aliados los define `Side.isAlliedWith` (paquete `nation`).

La diplomacia no añade campos al estado: cambia el `NationStatus` de cada nación, que ya guardaba bando
y guerra, así que el formato de la partida no cambia.

## Conquista (`core/.../conquest`)

Reglas y diferencias entre presets en [Reglamento configurable](reglamento.md#conquista-14); decisiones
de fondo en la [ADR 0021](decisiones/0021-conquista-derivada-de-las-ciudades.md).

| Función | Qué hace |
|---|---|
| `Conquest.endOfTurn(context, state)` | Cierra el turno del bando activo: toma de ciudades (ocupación y, si la regla lo pide, cerco), conquista, rendición y liberación, con sus eventos. Lo llama `StandardRuleset.onPhaseEnd` en la fase `end` |
| `Conquest.statusOf(context, state, territorio)` | `TerritoryStatus`: `FREE`, `INVADED` o `CONQUERED` |
| `Conquest.isConquered(context, state, nación)` | Si todos sus territorios con ciudades están conquistados. Lo leen los refuerzos |
| `Conquest.citiesBySide(state)` | Ciudades que controla cada bando ahora, en una pasada por `cityOwners` |
| `Conquest.cityCount(state, bando, ciudades)` | Cuántas de `ciudades` (todas, si se omite) controla el bando. La victoria (#17) le pasará las ciudades objetivo |

- **Sin estado nuevo.** El estado de cada territorio y nación se deduce de `cityOwners`, que ya se
  guarda. `GameState` y el formato JSON no cambian.
- **Un solo sitio.** Las ciudades solo cambian de manos en `endOfTurn`. Las transiciones (conquistado,
  liberado) salen de comparar el estado antes y después de esa llamada.
- **Rendición.** Las fichas que se rinden pasan a `CounterLocation.Eliminated`: no vuelven aunque el
  territorio se libere. Solo se rinden las terrestres de la nación del territorio que están en sus
  hexes (`OnMap`). Las embarcadas no.
- **Enemigo** es `DiplomaticBelligerence.areEnemies`, la misma definición que la zona de control. No hay
  camino para tomar una ciudad neutral sin agresión: el neutral tiene que estar ya en guerra, y solo
  entra por `Diplomacy`.

| Evento (`ConquestEvent`), en este orden | Cuándo |
|---|---|
| `CityCaptured(ciudad, de, a)` | Por cada ciudad que cambia de manos, por id |
| `TerritoryConquered(territorio, nación)` | El territorio pasa a conquistado, por id de territorio |
| `CountersSurrendered(territorio, fichas)` | Justo después del anterior, si había fichas que rendir |
| `TerritoryLiberated(territorio, nación)` | Un territorio conquistado recupera una ciudad |
| `NationConquered(nación)`, `NationLiberated(nación)` | La nación queda conquistada del todo o deja de estarlo, por id de nación |

Van antes de `NationEnteredWar` del turno nuevo, de `PhaseEnded` y de `TurnStarted`.

## Victoria (`core/.../victory`)

Condiciones y presets en [Reglamento configurable](reglamento.md#victoria-y-fin-de-partida-17);
decisiones de fondo en la [ADR 0024](decisiones/0024-victoria-al-final-de-cada-turno.md).

| Función | Qué hace |
|---|---|
| `Victory.endOfTurn(context, state)` | Comprueba las condiciones al final del turno y guarda el resultado, si lo hay. Lo llama `StandardRuleset.onPhaseEnd` al cerrar la fase `end` del último bando del turno, después de la conquista |
| `Victory.judge(context, state)` | El resultado que dan las condiciones ahora, o `null` |
| `Victory.coalitions(context)` | Los bandos que juegan, agrupados por alianza. `coalitions()` agrupa todos los beligerantes |
| `Victory.countersInPlay(context, state, bandos)` | Fichas en el tablero o transportadas de las naciones de esos bandos |
| `Victory.hasCountersToCome(context, state, bandos)` | Si les quedan fichas por llegar: esperando al despliegue, o en la reserva con llegada por turno posterior al actual y no después del último, de una nación no conquistada |
| `Victory.hasSurrendered(context, state, bandos)` | Si están conquistadas todas sus naciones mayores con territorio con ciudades |
| `Victory.objectiveCities(context, state)` | Ciudades que miden el peso de cada bando: las de la condición de mayoría de la partida (`context.cityVictory`) o, sin ella, todas |
| `Victory.explain(context, state)` | `VictoryDetail` de una partida acabada: los nombres y las cifras de lo que la decidió, del estado final. En unas tablas, cómo quedó cada coalición, o qué condición cumplieron a la vez y con qué cifras |
| `Victory.surrenderGoals(map, catalog, setup)` | Las potencias que tienen que caer para que se rinda cada coalición, las mismas que cuenta `hasSurrendered`; sin las coaliciones que no se rinden nunca |
| `VictoryGoals.of(context)` | Lo que hace falta para ganar la partida, como datos: potencias que rinden a cada coalición, proporción de fichas, ciudades clave, metas del final por coalición, último turno y qué pasa después ([ADR 0048](decisiones/0048-como-se-gana-desde-las-condiciones.md)) |
| `Victory.breakdown(context, state, bandos)` | `SideShare(bando, ciudades objetivo, fichas en juego)` de cada bando ganador |

| `GameResult` | Campos |
|---|---|
| `Won(sides, reason, turn)` | Bandos ganadores (los dos aliados juntos) y `VictoryReason`: `SURRENDER`, `ANNIHILATION`, `FORCE_RATIO`, `HOLD_ALL_CITIES`, `HOLD_CITIES_AT_END` |
| `Drawn(turn, reason)` | `DrawReason`: `CAMPAIGN_OVER` (último turno sin ganador) o `SIMULTANEOUS_VICTORY` |

- **Guardado.** El resultado es un campo del estado porque el motor necesita saber que la partida acabó
  para rechazar las acciones. El desglose no se guarda: se deduce del estado final.
- **Eventos.** `EngineEvent.GameEnded(resultado)` después de `PhaseEnded`, en lugar de `TurnStarted`.
- **Rechazo.** `EngineRejection.GameOver(resultado)` para cualquier acción posterior, antes de los demás
  chequeos salvo el contexto.

## Despliegue y refuerzos (`core/.../reinforcement`)

Reglas en [Reglamento configurable](reglamento.md#despliegue-y-refuerzos-15); decisiones de fondo en la
[ADR 0023](decisiones/0023-refuerzos-con-calendario-derivado.md).

| Función | Qué hace |
|---|---|
| `Reinforcements.place(context, state, acción, fase de despliegue, fase de refuerzos)` | Aplica `PlaceCounter`. Lo llama `StandardRuleset.resolve` |
| `Reinforcements.available(context, state)` | Refuerzos que el bando activo puede colocar ahora, por id. Para la interfaz y la IA |
| `Reinforcements.closeDeployment(context, state)` | Cierre del despliegue del bando activo y, tras el último bando, colocación de los neutrales |
| `Reinforcements.closeReinforcements(context, state)` | Cierre de la fase de refuerzos: pérdidas y cambios de bando de los especiales |
| `Placement.deploymentHexes(context, state, territorio, tipo, bando)` | Hexes legales de una ficha del despliegue, ordenados |
| `Placement.reinforcementHexes(context, state, tipo, bando)` | Hexes legales de un refuerzo del bando, ordenados |
| `ReinforcementSchedule.of(catálogo, setup, especiales)` | Llegada de cada ficha de la reserva (`Arrival.OnTurn(turno)` u `OnCondition(condición)`). `GameContext.reinforcementSchedule` lo calcula una vez por partida |

- **Sin estado nuevo.** La llegada de cada ficha se deriva del setup y de los especiales activos, en el
  orden de ids del catálogo: primero el despliegue aplazado, luego la tabla base y por último las
  bonificaciones. Una bonificación está cobrada cuando sus fichas han salido de `Reserve`. `GameState` y
  el formato JSON no cambian.
- **Pérdidas.** Un refuerzo que no se coloca, el que llega por turno a una nación conquistada o una ficha del
  despliegue sin ningún hex legal pasa a `CounterLocation.Eliminated`. Las bonificaciones por ciudad de una
  nación conquistada esperan: su condición puede volver a cumplirse cuando se libere. Las fichas que no llegan
  nunca (bonificaciones de especiales apagados) se quedan en `Reserve`.
- **Enganche.** `StandardRuleset.onPhaseEnd` cierra primero el despliegue o los refuerzos y después hace
  el cierre de fase de siempre (combate, conquista, registros, victoria, entrada en guerra).

| Evento (`ReinforcementEvent`) | Cuándo |
|---|---|
| `CounterPlaced(ficha, hex)` | Al colocar una ficha, también las de los neutrales que coloca el motor |
| `ReinforcementsLost(fichas)` | Al cerrar la fase, por las fichas que pasan a eliminadas |
| `NationJoinedSide(nación, bando, especial)` | Un especial de cambio de bando mete a un neutral en la guerra |

| Rechazo (`ReinforcementRejection`) | Cuándo |
|---|---|
| `NotPlacementPhase` | `PlaceCounter` fuera de las fases de despliegue y de refuerzos |
| `NotPlaceable` | La ficha no espera ahora: no está pendiente de despliegue o no le toca como refuerzo |
| `IllegalHex` | El hex no es legal para la ficha |
| `DeploymentNotFinished` | Se cierra el despliegue con fichas pendientes que todavía tienen hex legal |

## Dados (`GameRng`, `Dice`)

- `GameRng` es SplitMix64: un `Long` de estado (`RngState`), solo aritmética entera de 64 bits, así que
  la misma semilla da los mismos números en JVM, iOS y Wasm. Sus funciones son puras: devuelven el valor
  y el estado siguiente.
- `nextInt(bound)` descarta las tiradas que sesgarían el resultado, así que todos los valores son
  igual de probables.
- `Dice` envuelve el generador durante una acción: `roll(caras)` tira un dado y lo anota;
  `nextInt(bound)` da un número sin anotarlo (desempates, barajar). No sale nunca de un `apply`.
- `SeedMix.seedOf(mitades)` saca la semilla de una partida entre varios jugadores: cada uno pone una mitad de 32
  cifras hexadecimales y ninguno elige el resultado solo. La fórmula está en
  [Partida online](online.md#6-dados). Usa `Sha256`, escrito en el motor para que dé lo mismo en todas las
  plataformas sin una librería.
- No hay otra fuente de aleatoriedad: nada de `kotlin.random` ni de la hora del sistema.

## Formato JSON

`GameJson.encodeState` / `decodeState` para un estado y `encodeSavedGame` / `decodeSavedGame` para una
partida guardada. La codificación es estable (listas ordenadas por id) y las claves desconocidas se
rechazan. Un documento de una versión que no se lee o mal formado lanza `InvalidGameDocumentException`
con la lista de problemas; decodificar no comprueba las reglas, eso lo hace el replay.
`readSavedGame` lee una partida guardada sin lanzar: devuelve `SavedGameReading.Read` (con
`migratedFrom` si venía de una versión anterior) o `SavedGameReading.Unreadable` con los problemas.
`encodeActions` / `decodeActions` son para una lista de acciones suelta, como la de un envío de la partida online:
el mismo texto que en `actions`, sin número de versión.

`SavedGame` es el estado inicial, las acciones y, si se conocen, los asientos (`seats`, `PlayerSeats`) y el
perfil de la IA (`aiProfile`). El replay no usa ninguno de los dos: la IA juega con acciones normales.
Cómo guarda la interfaz las partidas en cada plataforma está en la
[ADR 0034](decisiones/0034-formato-de-partida-guardada.md).

Partida guardada:

```json
{
  "formatVersion": 10,
  "initial": {
    "map": "europe-1939",
    "catalog": "europe-1939",
    "setup": "europe-1939",
    "ruleset": "standard",
    "rules": { "movement": { … }, "combat": { … }, … },
    "seed": "1939",
    "rng": "1939",
    "turn": 0,
    "side": "axis",
    "phase": "deployment",
    "turnOrder": ["axis", "ussr", "western_allies"],
    "counters": [
      { "id": "DEU-L01", "location": { "type": "pending_deployment", "territory": "DEU" } },
      { "id": "DEU-L13", "location": { "type": "reserve" } }
    ],
    "cities": [ { "city": "berlin", "nation": "DEU" } ],
    "nations": [ { "nation": "DEU", "side": "axis", "atWar": true } ]
  },
  "actions": [
    { "type": "place_counter", "side": "axis", "counter": "DEU-L01", "hex": { "q": 20, "r": 18 } },
    { "type": "end_phase", "side": "axis" }
  ],
  "seats": [
    { "player": "ai", "sides": ["western_allies", "ussr"] },
    { "player": "local", "sides": ["axis"] }
  ],
  "aiProfile": "normal"
}
```

Un estado suelto es `{ "formatVersion": 10, "state": { … } }`, con los mismos campos que `initial`.

| Clave | Valores |
|---|---|
| `rules` | Configuración completa del reglamento; formato en [Reglamento configurable](reglamento.md#formato-json) |
| `seed`, `rng` | Entero de 64 bits como texto decimal (JavaScript y Firestore solo guardan 53 bits) |
| `side` | `axis`, `western_allies`, `ussr`, `neutral` |
| `turn`, `turnOrder` | `turn` no puede ser negativo; `turnOrder` no puede estar vacío, repetir bandos ni tener `neutral`. Que encajen con el reglamento lo comprueba el motor (`InvalidPosition`) |
| `moved`, `mustAttack` | Registro de movimiento del turno (`GameState.movement`); se omiten si están vacíos. `moved` es una lista de ids sin repetir; `mustAttack` es `[{ "counter": id, "targets": [hex, …] }]`, con objetivos no vacíos y solo de fichas que están en `moved` |
| `fought` | Fichas que ya combatieron en el turno (`GameState.combat`), lista de ids sin repetir; se omite si está vacía |
| `pendingAdvance` | Avance tras combate abierto: `{ "hexes": [hex, …], "counters": [id, …] }` en el orden del combate, sin repetir, no vacías y con fichas que están en `fought`; se omite si no hay |
| `transportSpent`, `bridgeCrossings` | Registro de transporte del turno (`GameState.transport`); se omiten si están vacíos. Listas `[{ "counter": id, "amount": n }]` sin ids repetidos ni cantidades negativas |
| `result` | Se omite mientras se juega. `{ "type": "won", "sides": [bando, …], "reason": …, "turn": n }`, con `reason` `surrender`, `annihilation`, `force_ratio`, `hold_all_cities` o `hold_cities_at_end`, bandos sin repetir ni `neutral`; o `{ "type": "drawn", "reason": "campaign_over" \| "simultaneous_victory", "turn": n }`. `turn` es al menos 1 y coincide con el de la posición: la partida acaba en la fase que la cerró |
| `location.type` | `on_map` (`hex`), `pending_deployment` (`territory`), `reserve`, `aboard` (`carrier`), `eliminated` |
| `seats` | Opcional. Bandos de cada jugador, ordenados por id de jugador; cada bando con un jugador como mucho, sin `neutral` ni listas vacías |
| `aiProfile` | Opcional. Id del perfil de la IA (`easy`, `normal`, `hard`…), no vacío |
| `actions[].type` | `end_phase`, `lose_turn`, `place_counter` (`counter`, `hex`), `move_counter` (`counter`, `path`), `declare_combat` (`targets`, `attackers`), `embark` (`counter`, `carrier`, `path`, que se omite si está vacía), `disembark` (`counter`, `hex`), `advance_after_combat` (`counter`, `hex`) |

Si el formato cambia, sube `GameJson.FORMAT_VERSION`. La versión 2 añadió `rules`, la 3, `turnOrder`, la 4,
`moved` y `mustAttack`, la 5, `fought` y la lista `targets` de `declare_combat`, la 6, `transportSpent`,
`bridgeCrossings`, `embark.path` y `disembark`, la 7, `result`, la 8, `pendingAdvance` y
`advance_after_combat`, la 9, `seats` y `aiProfile` en la partida guardada, y la 10, `lose_turn`. Las versiones
8 (sin asientos ni perfil) y 9 se siguen leyendo; los documentos de las versiones 1 a 7 se rechazan sin migración (ver
[Reglamento configurable](reglamento.md#versiones-anteriores-del-formato)).

## Tests

- `jvmTest/.../reinforcement/Europe1939ReinforcementTest`: con los datos reales y los dos presets, colocación
  legal e ilegal en el despliegue (tierra, aire y mar) y en los refuerzos (territorio libre, invadido,
  aliado, conquistado por el bando, enemigo y neutral; hex con fichas de otro bando), cierre del despliegue
  con fichas pendientes o sin hex, neutrales colocados por el motor e inmóviles, refuerzos perdidos, nación
  conquistada y liberada, EEUU, la URSS fuera de la guerra, bonificación por ciudad, aplazamiento, cambio
  de bando, turnos después del último y replay byte a byte del despliegue.
- Los tests que recorren la partida desde el turno 0 sin probar el despliegue colocan antes las fichas con
  `withDeploymentPlaced` / `startPlaced` (`commonTest/.../game/Deployments.kt`).
- `commonTest/.../game`: RNG (valores de referencia de SplitMix64, rango, reparto), estado, secuencia
  fija, estado inicial, cada rechazo del motor, replay y JSON. Usan `TestRuleset`, un reglamento
  inventado solo para los tests, sobre el mapa, catálogo y setup pequeños de los tests.
- `commonTest/.../game/LoseTurnTest`: el turno perdido frente a cerrarlo a mano en cada fase, ataques
  obligatorios, avance abierto, fin de partida, iniciativa y turno doble, fichas sin hex y un resultado literal
  igual en todas las plataformas. `AutoPlacementTest` prueba la colocación.
- `jvmTest/.../game/Europe1939LoseTurnTest`: el turno perdido antes de cada acción de partidas enteras de los
  escenarios, y partidas donde un bando o todos lo pierden siempre.
- `jvmTest/.../game/Europe1939GameTest`: estado inicial con los datos reales de `data/` (todas las
  fichas ubicadas, despliegue por territorio, 278 ciudades con dueño) e ida y vuelta por JSON.
- `jvmTest/.../game/Europe1939ReplayTest`: los tres bandos colocan todo su despliegue real y cierran su
  fase; la partida guardada y el estado final se comparan byte a byte tras pasar por JSON.
- `commonTest/.../game/TurnSequenceEngineTest`: orden del despliegue en el estado, `TurnStarted` con la
  iniciativa tirada con los dados del estado, campaña entera rehecha por JSON, la semilla decide la
  iniciativa, y cada `PositionIssue` rechazado para cualquier acción, también desde un JSON con fase
  inventada. `FixedTurnSequenceTest` y `StandardRulesetTest` prueban la secuencia por separado
  (`TurnWalk.kt` la recorre como el motor) y `PlayerSeatsTest`, los asientos.
- `commonTest/.../victory`: cada condición de victoria al final del turno, la prioridad (condiciones
  distintas a la vez y la misma a la vez), que no se evalúa a mitad de turno ni en el despliegue, la
  conquista del último turno antes de la victoria, el empate y «seguir jugando», el desglose aliado
  (`VictoryTest`) y el resultado en JSON y en replay (`VictoryJsonTest`). `AfterLastTurnSequenceTest`
  prueba la secuencia tras el último turno con orden fijo e iniciativa.
- `jvmTest/.../victory/Europe1939VictoryTest`: con los datos reales y los dos presets, las mayores leídas
  del catálogo, la rendición de cada coalición, la proporción de fichas, las ciudades clave y las metas de
  ciudades objetivo, el empate por defecto y los turnos 19 y 20 con «seguir jugando».
- `jvmTest/.../game/Europe1939TurnSequenceTest`: los 18 turnos reales con los dos presets (orden de cada
  bloque del Avanzado, desempate contra el turno anterior, replay por JSON), un jugador con Aliados y
  URSS, y el calendario.
- `commonTest/.../diplomacy`: cada caso de la agresión y de la entrada por hex, la entrada programada
  y los territorios aliados sobre un mundo pequeño propio (`DiplomacyWorld`); la entrada al cambiar de
  turno a través del motor y en replay (`WarEntryEngineTest`).
- `jvmTest/.../diplomacy/Europe1939DiplomacyTest`: con los datos reales y los dos presets, cada neutral
  agredido por cada bando, la URSS y EEUU entrando en su turno, la URSS invadida antes de tiempo o
  intentando atacar, y el ataque a Polonia y Yugoslavia.
- `commonTest/.../movement/MovementTest`: sobre un tablero inventado (`MovementWorld`), coste de río y
  de montaña con los dos modos, terreno de cada tipo, lagos y estrechos, paso sobre fichas con los dos
  modos y sobre aviones, zonas de control terrestres y navales (costa y estrecho), salir de una zona de
  control, aviones y neutrales sin zona de control, nación fuera de la guerra, una vez por turno, fase,
  rutas rotas, vaciado al cerrar el turno. Dos propiedades: toda ruta del alcance se acepta con su
  coste, y recorriendo todas las rutas simples de hasta 5 hexes se aceptan exactamente los destinos del
  alcance, con el mismo coste mínimo.
- `commonTest/.../movement/MovementSupportTest`: `MapGraph`, `DiplomaticBelligerence`, la entrada
  en territorios en el orden de la ruta, el sobrevuelo con la diplomacia real (aterrizar en un
  neutral lo mete en la guerra, sobrevolarlo no), el registro de movimiento en el JSON y el replay de
  una partida con movimientos.
- `jvmTest/.../movement/Europe1939MovementTest`: río, montaña, los 8 estrechos y la costa del mapa real
  con los dos presets, y la medición del alcance de cada bando con todas las fichas en el tablero
  (mediana < 20 ms en JVM, ver la [ADR 0018](decisiones/0018-alcance-de-movimiento-con-grafo-precalculado.md)).
- `commonTest/.../conquest/ConquestTest`: sobre un tablero inventado (`ConquestWorld`, con metrópoli,
  colonia, isla de una ciudad y posesión sin ciudades), la toma por ocupación con las dos reglas y el
  cerco solo con `occupied_or_encircled` (costa, defensor propio o aliado, vecino libre, ciudad sin
  vecinos de tierra). También que solo cuenta el bando activo y que una ficha aliada no toma, el neutral
  que solo se toma tras la agresión, la liberación hacia la nación del territorio y el enemigo que se
  queda la ciudad. Por último, la rendición selectiva, la nación conquistada y liberada, la reconquista
  con nueva rendición y las consultas. `ConquestEngineTest`: a través del motor, el orden de los eventos
  frente a `PhaseEnded` y `TurnStarted`, otras fases sin efecto, el JSON y el replay.
- `jvmTest/.../conquest/Europe1939ConquestTest`: con los datos reales y los dos presets, Francia cae sola
  y sus colonias siguen, Francia queda conquistada con su última colonia y una ficha británica la
  libera, y Libia y Albania se conquistan aparte de Italia. Además, Tirana como territorio de una
  ciudad, el cerco de Le Havre solo con el Clásico, el empate al cercar Cagliari, que Ajaccio no se
  puede cercar y que todo territorio real tiene ciudades.
- `commonTest/.../combat/CombatResolverTest`: los dos sistemas con caras fijadas (gana, pierde, empate
  repetido o sin efecto, mejor resultado, bajas en orden declarado, perdedor eliminado o que se queda,
  combinado con caída doble, sumas y límites de fichas y adyacencia).
- `commonTest/.../combat/CombatOddsTest`: probabilidades calculadas a mano y comparadas con una
  simulación con semilla de 40 000 combates por caso, con los dos sistemas, varios contra varios, el
  combinado y sumas.
- `commonTest/.../combat/CombatTest`: a través del motor, sobre el tablero de `MovementWorld`, con los
  dos sistemas: fase, objetivos, una vez por turno, dos contra dos y sin límite, barcos contra costa,
  aire, combinado (y contra montaña), montaña y río, agresión a un neutral y a la URSS, aliados y
  bandos mezclados, rechazo sin tirar, bajas en orden, perdedor que se retira (atacante o defensor),
  Clásico sin retiradas, obligaciones `choose_one` y `all_engaged`, vista previa, JSON y replay.
- `commonTest/.../combat/RetreatTest`: la retirada sola con chequeos fijados: al hex opuesto, desempate
  por zona de control y por dirección, esquina y cerco que eliminan, transporte que cae con su carga o
  se la lleva, barcos por mar y aviones fuera de los lagos, neutral que no se pisa, a través de propias
  con chequeo que aguanta, que falla o que elimina, sin chequeos, y orden declarado.
- `commonTest/.../combat/AdvanceTest`: a través del motor, avance al hex vaciado sin tirar, opción que
  caduca con otro combate o al cerrar la fase, rechazos que no cambian nada, una vez por turno tras
  avanzar o retirarse, varios avances, barco que no avanza a tierra, sin avance si gana el defensor o
  la regla no lo deja, JSON y replay.
- `jvmTest/.../combat/Europe1939CombatTest`: un combate de cada tipo con el mapa y los presets reales,
  una montaña real y Suiza entrando en la guerra.
- `jvmTest/.../combat/Europe1939RetreatTest`: con el mapa y el Avanzado reales, una esquina de Marruecos,
  la costa de Bretaña (terrestre y flota con carga), un cerco, chequeos encadenados que eliminan contra
  la costa, la frontera suiza como única salida y un avance a París que la toma al cerrar el turno; con
  el Clásico real, el perdedor sigue cayendo siempre.
- Una acción rechazada no consume el generador, aunque el reglamento haya tirado dados antes de
  rechazarla. Lo garantiza el tipo: `Rejected` no lleva estado y el motor no guarda generador fuera del
  estado (cada `apply` tira con unos `Dice` nuevos sobre `state.rng`). `GameEngineApplyTest` comprueba lo
  segundo: tras un rechazo que tiró dados, el mismo motor da en la acción siguiente el mismo resultado que
  un motor nuevo que no vio el rechazo.
