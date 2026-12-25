# Reglamento configurable

Qué reglas cambian entre reglamentos, qué valores tiene cada preset, cómo se combinan y cómo se guarda
el reglamento con la partida. El modelo está en
`core/src/commonMain/kotlin/com/jesuslcorominas/mesademando/core/ruleset/`, su enchufe en el motor en
`core/.../game/StandardRuleset.kt` y los presets de la campaña de Europa en
[`data/rulesets/`](../data/rulesets/). Las decisiones de fondo están en
[0003. Reglamento configurable](decisiones/0003-reglamento-configurable.md) y
[0015. Reglamento como configuración guardada con la partida](decisiones/0015-reglamento-como-configuracion-guardada.md).

## Idea

- Un reglamento es un `RulesConfig`: datos puros e inmutables que se validan al crearse.
- Hay una sola implementación del reglamento, `StandardRuleset(config)`. Clásico y Avanzado son el
  mismo código con valores distintos.
- Cada regla del motor lee la parte de `context.ruleset.config` que necesita. Ninguna pregunta qué
  preset se juega.
- Cuando una regla tiene variantes (dos sistemas de combate, dos formas de pagar la montaña…), la
  variante es un tipo sellado con sus parámetros. La regla hace un `when` exhaustivo sobre ella: si
  mañana aparece una tercera variante, el compilador señala cada regla que tiene que tratarla.
- Los presets son datos de cada teatro, como el mapa, el catálogo y el setup:
  `data/rulesets/europe-1939-classic.json` y `data/rulesets/europe-1939-advanced.json` para Europa
  1939. El nombre del fichero lleva el teatro, como `data/maps`, `data/catalogs` y `data/setup`, y el id
  del preset es el nombre del fichero (`europe-1939-classic`). `core` solo conoce el modelo; ni el motor
  ni ninguna regla depende de un preset concreto. Un preset (`RulesPreset`) es un id, un nombre para
  mostrar y su `RulesConfig`, y se carga con `RulesJson.decode`.
- Al crear un `GameContext` se comprueba con `RulesContextValidator` que la configuración encaja con
  los datos: las naciones de la entrada en guerra están en el catálogo, no son neutrales y entran dentro
  de la campaña (`earliestTurn` no pasa de `setup.lastTurn`); toda nación de entrada tardía del catálogo
  tiene su entrada; una nación que empieza fuera de la guerra solo despliega en su propio territorio; las
  ciudades de la victoria están en el mapa, los especiales que nombra la selección
  en el setup, y el orden de turno juega todos los bandos del catálogo dentro de la campaña (ver
  [Orden de turno y fases](#orden-de-turno-y-fases)). Si no, es un error de configuración
  (`IllegalArgumentException`), igual que un setup que no encaja con el mapa. Las entradas y los tramos
  posteriores al último turno solo se señalan en un setup con forma de campaña: los reglamentos son de
  campaña y un escenario cubre solo una parte (ver [Formato del despliegue](formato-despliegue.md#escenario)).

## Bloques

Las reglas se agrupan en bloques (`RuleBlock`) que solo tienen sentido juntos. Un bloque es la unidad
de las opciones sueltas: una partida puede tomar un bloque entero del otro preset, nunca un valor
suelto. Así no salen combinaciones sin equilibrar, como factores de 1 con un dado de 0 a 9.

| Bloque | Qué incluye |
|---|---|
| `COMBAT` | Factores de combate, sistema de combate, ataque combinado, bonificación por río, ataque a varias zonas de control y qué pasa con el perdedor |
| `MOUNTAIN` | Coste de movimiento y defensa en montaña |
| `PASS_OVER` | Si se puede mover a través de hexes ocupados |
| `TRANSPORT` | Capacidad naval y aérea, coste de embarque y puente naval en estrechos |
| `TURN_ORDER` | Orden de los bandos en cada turno |
| `CITY_CAPTURE` | Cuándo cuenta como tomada una ciudad enemiga |
| `CITY_VICTORY` | Condiciones de victoria extra por ciudades |
| `SPECIAL_REINFORCEMENTS` | Qué refuerzos especiales del setup están en juego |
| `WAR_ENTRY` | Naciones que empiezan fuera de la guerra y cuándo pueden entrar |

Fuera de los bloques, comunes a los dos presets: el factor de movimiento por tipo de ficha, el coste
de cruzar un río, la proporción de fichas que da la victoria y qué pasa tras el último turno.

## Parámetros y valores

Valores de los dos presets de `data/rulesets/`. T/N/A = terrestre / naval / aérea.

| Parámetro | Clásico | Avanzado |
|---|---|---|
| **Comunes** | | |
| Factor de movimiento T/N/A (`movement.factors`) | 5 / 8 / 12 | 5 / 8 / 12 |
| Coste extra al cruzar un río (`movement.riverCrossingCost`) | 1 | 1 |
| Proporción de fichas para ganar (`victory.forceRatio`) | 3 | 3 |
| Tras el último turno sin ganador (`victory.afterLastTurn`) | Empate | Empate |
| **Combate** (`COMBAT`) | | |
| Factor de combate T/N/A (`combat.factors`) | 1 / 1 / 1 | 5 / 6 / 5 |
| Sistema (`combat.system`) | `ScaledDie`: cada bando tira un dado y lo multiplica por la suma de sus factores; gana el mayor, el empate se repite y el perdedor queda eliminado | `UnitRolls`: cada ficha tira y suma su factor; gana el mejor resultado y el empate no tiene efecto; después el ganador tira una vez por ficha que combatió y cada tirada por encima del factor del perdedor le quita una ficha |
| Caras del dado | 2, 3, 3, 4, 4, 5 | 0 a 9 |
| Máximo de fichas por bando en un combate | 2, todas adyacentes entre sí | Sin límite |
| Ataque combinado: atacantes / defensor / defensor naval | 3 / 2 / 2 | 7 / 5 / 6 |
| Ataque combinado: caen los dos atacantes si fallan y la tirada de bajas es al menos | Nunca | 8 |
| Ataque combinado contra un defensor en montaña | No | No |
| Bonificación al defensor con un río entre él y todos los atacantes | 0 | +1 |
| Ficha que acaba en varias zonas de control enemigas (`multipleZones`) | Ataca a una, la que elija | Ataca a todas, salvo las que ataquen otras fichas propias |
| Perdedor (`loser`) | Eliminado | Se retira al hex más alejado de los atacantes (si no puede, eliminado); las fichas propias que atraviesa tiran contra su factor o también se retiran; el atacante puede avanzar al hex vacío |
| **Montaña** (`MOUNTAIN`), sin efecto sobre aviones | | |
| Movimiento | −1 al movimiento si la ruta entra en montaña | Cada hex de montaña cuesta 2 |
| Defensa | Factor del defensor × 2 | +1 a la tirada del defensor |
| **Paso sobre fichas** (`PASS_OVER`) | | |
| Mover a través de hexes ocupados | Nunca | A través de fichas propias de superficie, +1 por cada una; nunca a través de enemigas |
| **Transporte** (`TRANSPORT`) | | |
| Fichas terrestres por ficha naval | 1 | 2 |
| Fichas terrestres por ficha aérea | 1 | 1 |
| Coste de embarque | 1 punto al subir y 1 al bajar | Todo el movimiento del turno |
| Puente naval en un estrecho | No | Hasta 2 fichas por turno, coste 1 cada una |
| **Orden de turno** (`TURN_ORDER`) | | |
| Turnos 1-7 | Eje, URSS, Occidentales | Eje, URSS, Occidentales |
| Turnos 8-12 | Eje, URSS, Occidentales | Iniciativa con un dado de 1 a 6 (empate: orden inverso al del turno anterior) |
| Turnos 13-18 | Eje, URSS, Occidentales | URSS, Occidentales, Eje |
| **Conquista** (`CITY_CAPTURE`) | | |
| Ciudad enemiga tomada (al cerrar su turno el bando que la toma) | Con una ficha terrestre propia dentro o completamente rodeada (por tierra, si es costera) | Con una ficha terrestre propia dentro |
| **Victoria por ciudades** (`CITY_VICTORY`) | | |
| Controlar todas al final de cualquier turno | — | london, paris, moscow, berlin, rome, stalingrad, leningrad, suez, tripoli, helsinki |
| Controlar un mínimo al acabar la campaña | 9 de las 22 capitales nacionales (cualquier coalición) | Occidentales con la URSS: 20 de las 36 ciudades objetivo que lista el preset; Eje: 11 de esas mismas 36 |
| **Refuerzos especiales** (`SPECIAL_REINFORCEMENTS`) | | |
| Especiales del setup en juego | Ninguno | Todos |
| **Entrada en guerra** (`WAR_ENTRY`) | | |
| URSS (`SUN`) | Fuera de la guerra hasta el turno 5, salvo que la ataquen | Fuera de la guerra hasta el turno 6, salvo que la ataquen |
| EEUU (`USA`) | Fuera de la guerra hasta el turno 8; no se le puede atacar antes | Igual |

Las ciudades y naciones van siempre por id estable, nunca por nombre. Los especiales del setup de
Europa 1939 están en [Diseño de la tabla de refuerzos](diseno-refuerzos.md).

## Opciones sueltas

```kotlin
// Clásico con el transporte del Avanzado, y seguir jugando tras el último turno.
val classic = RulesJson.decode(classicText)      // texto de data/rulesets/europe-1939-classic.json
val advanced = RulesJson.decode(advancedText)
val config = classic.build(
    blocks = mapOf(RuleBlock.TRANSPORT to advanced),
    afterLastTurn = AfterLastTurn.KEEP_PLAYING,
)
val ruleset = StandardRuleset(config)
```

- `preset.build(blocks, afterLastTurn)` parte del preset, toma cada bloque de `blocks` del preset al
  que apunta y fija qué pasa tras el último turno (empate por defecto).
- `RulesConfig.withBlock(bloque, from)` y `withBlocks(mapa)` cambian bloques de una configuración.
- `RulesDescription.of(config, presets)` dice de dónde sale cada bloque entre los presets que se le pasen: el
  preset base (el que coincide en más bloques; el primero si empatan), los bloques que difieren del base y de
  qué preset salen (el primero que tenga ese valor, o `null` si no sale de ninguno) y la opción de fin de
  campaña. Un bloque que el base comparte con otro preset no cuenta como cambiado. Se deriva de los valores;
  no se guarda ninguna etiqueta aparte. Su `label` (`europe-1939-classic`,
  `europe-1939-classic+transport:europe-1939-advanced+keep_playing`, `europe-1939-advanced+pass_over:custom`…)
  sirve para logs; la interfaz pondrá sus propios textos.
- `RulesConfig.differencesFrom(otra)` nombra las partes que difieren (`movement`, `victory` y los
  bloques en minúsculas). El motor la usa para rechazar un estado jugado con otras reglas
  (`EngineRejection.RulesMismatch`), sin depender de ningún preset.

## Dónde consulta cada regla

Las reglas que llegan en sus issues leen estos puntos. Nada más del motor depende del preset.

| Regla (issue) | Lee |
|---|---|
| Secuencia de turno (#9) | `turnOrder.ruleFor(turno)`, `ScheduledTurnSequence` y `InitiativeOrder` (hecho) |
| Movimiento (#10) | `movement.factorOf(tipo)`, `movement.riverCrossingCost`, `mountain.movement`, `passOver` (hecho, ver [Movimiento y zona de control](#movimiento-y-zona-de-control)) |
| Combate (#11) | `combat.factorOf(tipo)`, `combat.system`, `combat.combinedAttack`, `combat.riverDefenseBonus`, `combat.multipleZones`, `combat.loser`, `mountain.defense` (hecho, ver [Combate](#combate)) |
| Retirada y avance (#12) | `combat.loser` (`winnerMayAdvance`, `friendlyStandCheck`), `combat.system.faces`, `combat.factorOf(tipo)` (hecho, ver [Retirada y avance](#retirada-y-avance-12)) |
| Transporte (#13) | `transport.navalCapacity`, `transport.airCapacity`, `transport.embarkCost`, `transport.straitBridge` (hecho, ver [Transporte](#transporte)) |
| Conquista (#14) | `cityCapture` (hecho, ver [Conquista](#conquista-14)) |
| Despliegue y refuerzos (#15) | `specials.isActive(id)`, `specials.activeSpecials(setup)` (hecho, ver [Despliegue y refuerzos](#despliegue-y-refuerzos-15)) |
| Diplomacia y entrada en guerra (#16) | `warEntry.entryOf(nación)`, `warEntry.earliestTurnOf(nación)`; la tabla de neutrales sale del catálogo |
| Victoria (#17) | `victory.forceRatio`, `victory.afterLastTurn`, `cityVictory.conditions` (hecho, ver [Victoria y fin de partida](#victoria-y-fin-de-partida-17)) |

## Orden de turno y fases

Lo implementa `ScheduledTurnSequence` a partir de `turnOrder` (ver
[Estado de partida y motor](motor-estado.md#secuencia-de-turno-turnsequence) y la
[ADR 0017](decisiones/0017-orden-de-turno-en-el-estado.md)).

- **Fases.** En el turno 0 cada bando coloca su despliegue (`deployment`), uno tras otro. Del turno 1 al
  último, cada bando juega seguidas sus cuatro fases: `reinforcements` (colocar refuerzos), `movement`,
  `combat` y `end`. Cada fase se cierra con `EndPhase`, también la de fin, a la que se engancharán los
  efectos de final del turno del bando; la interfaz puede cerrarla sola si no hay nada que hacer. Las
  reglas de cada fase llegan en sus issues.
- **Tramos.** `TurnOrder` es una lista de tramos (`TurnOrderSegment`) que empiezan en un turno de
  campaña y siguen hasta el siguiente. `ruleFor(turno)` devuelve la regla vigente; el despliegue usa el
  orden de referencia del turno 1.
- **Orden fijo** (`TurnOrderRule.Fixed(sides)`): los bandos juegan siempre en ese orden.
- **Iniciativa** (`TurnOrderRule.Initiative(sides, tieBreak, faces)`): al empezar el turno cada bando de
  `sides` tira el dado `faces` (en ese orden, con los dados del estado, así que la tirada queda en el
  replay) y juega primero el que más saca. Con `REVERSE_PREVIOUS_ORDER`, los empatados juegan al revés de
  como jugaron entre ellos el turno anterior: si el Eje jugó antes que la URSS y empatan, ahora juega
  antes la URSS; con un empate a tres, el orden anterior entero al revés. Lo calcula
  `InitiativeOrder.resolve`, una función pura.
- **Estado y eventos.** El orden decidido se guarda en `GameState.turnOrder` y el motor emite
  `TurnStarted(turno, orden, tiradas)` al empezar cada turno.
- **Calendario.** Las fechas de cada turno son del setup, no del reglamento: ver
  [Formato del despliegue](formato-despliegue.md). En Europa 1939, el turno 1 es septiembre-diciembre
  de 1939 y el 18, mayo-agosto de 1945.
- **Comprobado contra los datos** (`RulesContextValidator`): ningún tramo empieza después del último
  turno del setup (solo en un setup con forma de campaña), cada bando con naciones en el catálogo juega en todos los tramos y ningún tramo nombra
  un bando sin naciones.

### Tras el último turno (#17)

- La última fase `end` del último turno se cierra como las demás: corre la conquista del último bando y
  después se comprueba la victoria (ver [Victoria y fin de partida](#victoria-y-fin-de-partida-17)).
- Si nadie ha ganado, `victory.afterLastTurn` decide. Con `DRAW` (por defecto en los dos presets) la
  partida acaba en empate. Con `KEEP_PLAYING`, que se elige al crear la partida, empieza el turno
  siguiente (`último + 1`) y se sigue turno a turno, sin tope, hasta que alguien gane.
- Los turnos de más siguen la regla del último tramo del orden de turno (`ruleFor`), sea fija o de
  iniciativa, y el calendario sigue sumando periodos: en Europa 1939 el turno 19 es septiembre-diciembre
  de 1945. La entrada en guerra programada no cambia: todas las entradas ya han llegado.
- La secuencia admite turnos por encima de `setup.lastTurn` solo con `KEEP_PLAYING`; con `DRAW`, un estado en
  un turno así es una posición imposible.

## Movimiento y zona de control

Lo implementa el paquete `core/.../movement` (ver [Estado de partida y motor](motor-estado.md#movimiento-coremovement)
y la [ADR 0018](decisiones/0018-alcance-de-movimiento-con-grafo-precalculado.md)). Los valores salen de
`movement`, `mountain.movement` y `passOver`; lo demás es igual en los dos presets.

- **Cuándo.** En la fase `movement` del bando activo, cada ficha del tablero mueve una vez por turno con
  una sola `MoveCounter` (sin movimiento fraccionado). También las colocadas como refuerzo ese turno.
- **Ruta.** Hexes adyacentes, sin repetir ni volver al de salida. Cada hex cuesta 1 y el total no puede
  pasar del factor de movimiento del tipo (5 / 8 / 12).
- **Medio.** Las terrestres van solo por tierra y las navales solo por mar, estrechos incluidos: no hay
  puertos, y un barco «en la costa» es el que está en un mar junto a tierra. Las aéreas van por
  cualquier hex, sobrevuelan lagos y no acaban en un lago. Nadie más cruza un lago.
- **Ríos.** Una terrestre que cruza un lado con río paga `riverCrossingCost` más.
- **Montaña** (solo terrestres). `penalty_when_crossed` (Clásico): si la ruta entra en algún hex de
  montaña, el de llegada incluido y el de salida no, el factor baja `points` una sola vez.
  `cost_per_hex` (Avanzado): cada hex de montaña cuesta `cost`.
- **Estrechos.** Una terrestre no cruza de una orilla a otra por su cuenta: necesita transporte o el
  puente naval (ver [Transporte](#transporte)).
- **Una ficha por hex.** El hex de llegada tiene que estar vacío. Un transporte con carga ocupa un solo
  hex: la carga no está en el tablero.
- **Paso sobre fichas.** Nunca se atraviesa un hex con fichas de otro bando: enemigas, neutrales o de
  un bando aliado (las de la URSS para los Occidentales y al revés). Esta última es una regla del motor,
  igual en los dos presets. Un hex con solo aviones propios se atraviesa sin coste extra. Por un hex
  con fichas propias de superficie, `never` (Clásico) no deja pasar y `own_surface` (Avanzado) deja
  pasar pagando `extraCost` más. Las aéreas sobrevuelan cualquier ficha.
- **Zona de control.** Una ficha terrestre o naval de una nación en guerra controla sus seis vecinos
  frente a las naciones enemigas: las que están en guerra en un bando no aliado. No la tienen las
  aéreas, los neutrales ni las naciones fuera de la guerra. Una ficha de superficie que entra en zona
  de control enemiga se detiene allí y tiene que combatir: queda en `GameState.movement.mustAttack` con
  los hexes de las fichas enemigas vecinas, y el combate (#11) aplicará `combat.multipleZones`. La zona
  afecta también entre tierra y mar: un barco detiene a una terrestre en la costa vecina, y una
  terrestre en la costa (o en la orilla de un estrecho) detiene a los barcos del mar vecino. Las
  aéreas ni la ejercen ni la sufren. Quien empieza el movimiento en zona de control puede salir, pero
  se detiene en el siguiente hex con zona de control.
- **Territorios y guerra.** Una ficha entra siempre en el territorio de su nación y, si su nación está en
  guerra, en el de las aliadas. En el de otra nación solo entra si su nación puede agredirla. Una nación
  fuera de la guerra (la URSS antes de su turno) solo se mueve por su propio territorio y por el mar: así
  sus fichas no ocupan territorio aliado donde nadie puede atacarlas. Es una regla del motor, igual en los
  dos presets. La agresión se
  aplica tras el movimiento, en el orden de la ruta, con la diplomacia de #16. Una zona de control que
  se active por esa agresión no afecta al movimiento que la provocó. Las terrestres y navales entran en
  cada hex de tierra de su ruta. Las aéreas solo entran en el territorio del hex donde acaban:
  sobrevolar un territorio no es entrar en él ni lo agrede, así que un avión puede cruzar Suiza sin
  meterla en la guerra, y uno de una nación fuera de la guerra puede sobrevolar territorio ajeno pero no
  acabar en él. Lo decide una sola función del motor, `countsAsEntry`.
- **Por qué no llega.** `Movement.explain` dice por qué una ficha no puede acabar en un hex, con la misma
  búsqueda que el alcance. La ayuda del tablero lo muestra (ver [ADR 0037](decisiones/0037-reglamento-y-ayuda-desde-las-reglas.md)).

## Combate

Lo implementa el paquete `core/.../combat` (ver [Estado de partida y motor](motor-estado.md#combate-corecombat)
y la [ADR 0019](decisiones/0019-sistema-de-combate-como-estrategia.md)). Los valores salen de `combat` y de
`mountain.defense`; lo demás es igual en los dos presets.

- **Cuándo.** En la fase `combat` del bando activo. Cada `DeclareCombat` nombra sus atacantes y los
  hexes que ataca antes de tirar, y se resuelve en el acto: el siguiente ataque se puede decidir viendo
  el resultado del anterior.
- **Una vez por turno.** Una ficha que ya ha combatido en el turno del bando activo, atacando o
  defendiendo, no vuelve a combatir hasta el turno del siguiente bando. Un defensor que sobrevive a un
  empate de la tirada por ficha no puede recibir otro ataque ese turno.
- **Quién combate.** Atacan fichas propias del tablero. Defienden todas las fichas del tablero de los
  hexes objetivo; un hex vacío no se puede atacar. Las fichas transportadas ni atacan ni defienden.
- **Qué contra qué.** Superficie contra superficie y aire contra aire. Un barco solo alcanza a una
  terrestre en la costa (la tierra vecina de su mar) y una terrestre solo alcanza a un barco del mar
  vecino. El **ataque combinado** es la única mezcla: una ficha de superficie y una aérea contra un solo
  defensor (de superficie o aéreo), las dos a su lado. La pareja tira una vez con el factor fijo de
  `combinedAttack.attackerFactor`, y el defensor usa `defenderFactor`, o `navalDefenderFactor` si es
  naval. Con `allowedAgainstMountain` falso (los dos presets), no se puede usar contra un defensor de
  superficie en montaña.
- **Bandos.** Antes de tirar, cada nación atacante agrede a cada nación defensora con la diplomacia
  (#16), en orden de id. Una nación que no está en guerra no ataca, un aliado no se ataca, y un neutral
  o la URSS antes de su turno entran en la guerra. Después todos los defensores tienen que ser del
  mismo bando: los Occidentales y la URSS nunca combaten juntos. Entre los atacantes se cumple siempre,
  porque la acción es de un solo bando.
- **Dado por suma de factores** (`scaled_die`, Clásico). Cada bando tira el dado (`faces`) una vez y lo
  multiplica por la suma de sus factores; gana el total mayor y todas las fichas del perdedor quedan
  eliminadas, sea cual sea `combat.loser`. El empate se tira otra vez, por eso el dado necesita al
  menos dos caras distintas. Como mucho `maxCountersPerSide` fichas por bando (dos contra dos), y cada
  atacante tiene que estar al lado de cada defensor.
- **Tirada por ficha** (`unit_rolls`, Avanzado). Cada ficha tira el dado y suma su factor; gana el
  bando con el mejor resultado de una ficha y el empate no tiene efecto (las fichas cuentan como que
  han combatido). Después el ganador tira una vez por cada ficha suya que combatió. Cada cara por
  encima del factor de la siguiente ficha perdedora que quede la elimina, y una cara que falla sigue
  contra la misma ficha. Las perdedoras caen en el orden declarado: los atacantes en el orden de la
  acción y los defensores en el de sus hexes. Si la pareja de un ataque combinado pierde y una cara
  llega a `bothAttackersLostFrom`, caen las dos. Sin límite de fichas: cada atacante al lado de algún
  defensor y cada defensor al lado de algún atacante.
- **Perdedor** (`combat.loser`). Con `eliminated` caen todas las perdedoras y no se tiran dados de
  eliminación. Con `retreat` (Avanzado), las que no caen en las tiradas se retiran y el atacante
  vencedor puede avanzar: ver [Retirada y avance](#retirada-y-avance-12).
- **Montaña** (`mountain.defense`, solo defensores de superficie en un hex de montaña):
  `multiply_factor` multiplica su factor (Clásico, ×2) y `add_to_roll` suma a su tirada (Avanzado, +1).
  Una tirada de eliminación se compara con el factor sin multiplicar.
- **Río** (`combat.riverDefenseBonus`, Avanzado +1): suma a la tirada de un defensor de superficie
  cuando hay un río entre él y cada atacante de superficie que tiene al lado.
- **Sumas con el dado por suma.** Si se mezclan bloques y una suma a la tirada llega al dado por suma,
  se aplica al valor del dado del defensor solo si se aplica a todos los defensores, porque hay un solo
  dado por bando.
- **Zonas de control** (`combat.multipleZones`). Una ficha que acabó en zona de control enemiga
  (`movement.mustAttack`) tiene objetivos abiertos: los hexes de su lista que aún tienen una ficha
  enemiga que no ha combatido. Si ataca con objetivos abiertos, `choose_one` (Clásico) exige que su
  combate incluya al menos uno y `all_engaged` (Avanzado) que incluya, además, todos los que se puedan
  sumar a ese combate: un objetivo omitido es exigible si, añadido al combate con los mismos atacantes,
  el combate sigue siendo legal sin contar las obligaciones. Así quedan fuera los de otro bando enemigo,
  los que pasan del máximo de defensores del sistema (uno en el combinado) y los de un tipo que los
  atacantes no pueden combatir (una aérea junto a la terrestre de un hex, contra fichas de superficie).
  Si hay varios combates que cumplen (con cupo de dos y tres objetivos, cualquier pareja), vale
  cualquiera. Los que ya atacaron otras fichas propias dejan de estar abiertos. La obligación **decae**
  si la ficha, sola, no puede atacar legalmente ninguno de sus objetivos abiertos: la obligación no
  exige buscar apoyo aéreo para hacer posible un ataque (por ejemplo, un combinado contra un hex con
  una aérea). La fase de combate no se cierra (`EndPhase`) mientras una ficha obligada
  siga en el tablero, no haya combatido y tenga una obligación que no ha decaído, así que siempre se
  puede cerrar. Las fichas de un neutral
  que entra en guerra por la propia ruta del movimiento no generan obligación: la zona de control se
  calcula antes de la agresión.
- **Probabilidades.** `Combat.preview` da, sin tirar, las probabilidades exactas de ganar, perder o
  quedarse sin efecto y el reparto de bajas de cada bando, con el sistema de la configuración. Cada ficha
  del combate lleva en `Fighter.modifiers` la montaña, el río o el ataque combinado que cambian sus valores.

## Reglamento en la app

La app escribe su reglamento desde un `RulesConfig` (`ui/.../rulebook`): las cifras salen de la
configuración, una regla con variantes elige su texto por el tipo de variante y un apartado se marca
cuando su parte de la configuración no es igual en todos los presets de la campaña. Ningún texto depende
de qué preset se lee. Ver [ADR 0037](decisiones/0037-reglamento-y-ayuda-desde-las-reglas.md).

## Retirada y avance (#12)

Lo implementan `Retreat` y `Advance` en `core/.../combat` (ver
[Estado de partida y motor](motor-estado.md#combate-corecombat) y la
[ADR 0022](decisiones/0022-retirada-por-distancia-euclidea-y-avance-como-accion.md)). Solo hay retirada y
avance con `combat.loser = retreat`; con `eliminated` (Clásico) el combate no cambia. Ninguna regla
pregunta qué preset se juega.

- **Quién se retira.** Toda ficha perdedora que no cae en las tiradas de eliminación, ataque o
  defienda: terrestres, navales y aéreas. Un combate sin efecto no retira a nadie. Se retiran una a una
  en el orden declarado (atacantes en el orden de la acción, defensores en el de sus hexes), y cada una
  ve el tablero como lo dejaron las anteriores.
- **Hacia dónde.** Lejos de las fichas del otro bando en ese combate. Cada vecino suma la distancia
  euclídea al cuadrado a cada una de ellas, con aritmética entera en coordenadas cúbicas: gana el que
  más suma. Frente a un solo atacante, el vecino diametralmente opuesto gana a los dos traseros
  laterales, con los que empataría por distancia en hexes.
- **Dónde puede pisar.** Un hex de su terreno (terrestre por tierra, naval por mar o estrecho, aérea por
  cualquier hex que no sea lago), sin fichas de otro bando (enemigas, neutrales o del bando aliado) y de
  un territorio en el que entra sin agresión nueva: el suyo, uno aliado o el de una nación con la que ya
  está en guerra. Una retirada nunca mete a nadie en la guerra. La zona de control enemiga no impide
  retirarse ni obliga a combatir.
- **Desempate.** Con varios vecinos igual de lejos, primero uno fuera de zona de control enemiga (las
  aéreas no la miran) y después el de menor índice de dirección. Lo decide el motor: ningún jugador
  elige, así que la partida nunca espera a un bando que no está jugando su turno.
- **A través de fichas propias.** Si no hay ningún vecino vacío, la ficha va en línea recta por la mejor
  dirección cuyo primer hex tiene fichas de su bando, atravesándolas hasta el primer hex vacío. Si por
  esa dirección no llega (borde del mapa, otro terreno, otro bando), prueba la siguiente.
- **Sin salida.** Queda eliminada: rodeada, en una esquina del mapa, contra la costa o con la única
  salida en un neutral. Un transporte cae con su carga; uno que se retira se la lleva.
- **Chequeo de las atravesadas** (`friendlyStandCheck`). Tras la retirada, cada ficha propia
  atravesada, en el orden del camino, tira el dado del sistema de combate (`combat.system.faces`). Con
  un resultado menor o igual que su factor de combate (`combat.factorOf`, sin montaña) aguanta; si no,
  se retira también en la misma dirección hasta el primer hex vacío, atravesando fichas propias sin
  provocar chequeos nuevos, o queda eliminada si no llega. Sin `friendlyStandCheck`, las atravesadas no
  se mueven y no se tira nada.
- **Orden de los dados.** Primero los del combate; después, por cada perdedora en el orden declarado,
  los chequeos de sus atravesadas en el orden del camino. Así la partida se rehace igual en cualquier
  plataforma.
- **Una vez por turno.** Las fichas que se retiran ya combatieron, así que no se las puede volver a
  atacar ese turno. Las atravesadas no cuentan como que han combatido.
- **Avance** (`winnerMayAdvance`). Si gana el atacante, queda abierta la opción de avanzar a los hexes
  objetivo que han quedado vacíos con los atacantes supervivientes de ese combate. Es una acción aparte
  y opcional, `AdvanceAfterCombat`: una ficha a un hex vaciado vecino, que pueda pisar por terreno, y
  la entrada pasa por la diplomacia como en el movimiento. Una ficha por hex y cada ficha avanza una
  vez; varias fichas pueden avanzar a varios hexes. La ficha que avanza ya combatió: no vuelve a atacar
  ese turno ni queda obligada por la zona de control. La opción caduca con el siguiente
  `DeclareCombat`, al cerrar la fase de combate o cuando no queda nada que avanzar. Si gana el
  defensor no hay avance. Una ciudad enemiga a la que se avanza cambia de manos al cerrar el turno del
  bando, como cualquier otra ([Conquista](#conquista-14)).

## Transporte

Lo implementa el paquete `core/.../transport` (ver [Estado de partida y motor](motor-estado.md#transporte-coretransport)
y la [ADR 0020](decisiones/0020-transporte-con-las-reglas-de-paso-del-movimiento.md)). Los valores salen
de `transport`; ninguna regla pregunta qué preset se juega.

- **Quién.** Solo las fichas terrestres viajan como carga. Las navales llevan hasta `navalCapacity` y
  las aéreas hasta `airCapacity`. Carga y transporte son del mismo bando, aunque puedan ser de naciones
  distintas.
- **Subir** (`Embark`). En la fase de movimiento, una terrestre que no ha movido puede andar por tierra
  hasta un hex vecino del transporte (la ruta va en la acción, con las reglas del movimiento) y subir.
  Una naval está siempre en el mar, así que se sube desde la costa. Un avión solo carga en un aeropuerto
  que controla su bando. Si la ruta entra en zona de control enemiga, la ficha se detiene y combate: no
  sube. Empezar en zona de control no impide subir. Quien sube cuenta como movida.
- **Coste** (`embarkCost`):
  - `points` (Clásico, 1 y 1): ruta + `boarding` ≤ factor. Puede bajar el mismo turno si lo gastado +
    `landing` ≤ factor; si no, baja otro turno pagando `landing`.
  - `whole_movement` (Avanzado): el viaje es el turno entero de la ficha. Sube desde parada (ya junto
    al transporte), viaja y puede bajar el mismo turno. Si baja otro turno, también le gasta ese turno.
  - En los dos casos, tras bajar la ficha ya no mueve.
- **Viajar.** El transporte mueve con `MoveCounter` y las reglas del movimiento; la carga va con él. Un
  avión con carga tiene que acabar en un aeropuerto que controla su bando. Mientras viaja, la carga no
  mueve, no combate, no tiene zona de control ni entra en territorios.
- **Bajar** (`Disembark`). A un hex de tierra vecino del transporte, vacío y de un territorio en el que
  la ficha puede entrar; desde un avión, solo si está en un aeropuerto controlado. La entrada pasa por
  la diplomacia como en el movimiento: un neutral entra en la guerra y una nación que no se puede
  agredir cierra el hex. Si el hex está en zona de control enemiga, la ficha tiene que combatir
  (`movement.mustAttack`).
- **Sin movimiento fraccionado.** Tras soltar carga, el transporte cuenta como movido: no puede soltar
  carga a mitad de recorrido y seguir. Puede cargar después de mover, pero entonces la carga espera a
  bordo hasta otro turno o baja donde está.
- **Aeropuerto controlado.** El de una ciudad que controla el bando, o uno sin ciudad en un territorio
  de una nación del bando. Los del bando aliado (la URSS para los Occidentales y al revés) no valen.
- **Puente en estrechos** (`straitBridge`, Avanzado). Una terrestre pasa de una orilla de un estrecho a
  la otra si en el estrecho hay una naval de su bando. Paga el paso a la otra orilla (montaña incluida)
  más `cost`, y en la ruta la otra orilla va justo tras la primera: no se detiene en el estrecho. Cada
  naval deja pasar `countersPerTurn` fichas por turno sin gastar su propio movimiento. La zona de
  control se mira en la orilla de llegada. Sin `straitBridge` (Clásico) no hay cruce. Si dos estrechos
  unen las mismas orillas, basta con que uno tenga puente abierto; el cruce cuenta para el primero en el
  orden del mapa.
- **Si cae el transporte, cae la carga.** `Transport.eliminateWithCargo` elimina el transporte y lo que
  lleve; el combate (#11) la usa en cada eliminación.

## Entrada en guerra (#16)

Hecho en `core/.../diplomacy` (ver [Estado de partida y motor](motor-estado.md#diplomacia)):

- `WarEntryRules` con una lista de `DelayedEntry(nación, earliestTurn, unlessAttacked)`, siempre
  ordenada por nación: dos configuraciones con las mismas entradas en otro orden son iguales y no dan
  un `RulesMismatch` falso.
- Una nación con entrada retrasada empieza fuera de la guerra (`StandardRuleset.atWarAtStart`) y entra
  sola al empezar el turno `earliestTurn`. Si `unlessAttacked`, entra antes en cuanto la agreden; si
  no, no se la puede atacar hasta entonces. La URSS solo entra antes si el agresor entra en territorio
  soviético o ataca una ficha soviética: atacar a Polonia o Yugoslavia no la mete en guerra.
- EEUU (`USA`, fuera del mapa) entra en el turno 8 con los dos presets y refuerza en los territorios de
  las naciones de su bando (`Diplomacy.alliedTerritories`). Los límites de país invadido son de los
  refuerzos.
- Un neutral entra al ser agredido (entrar en su territorio o atacar una ficha suya) y pasa al bando
  que dice su fila del catálogo para el bando del agresor (`Nation.joinsWhenAttacked`, ver
  [Catálogo de naciones](formato-catalogo.md)). Portugal e Irlanda son neutrales sin fichas: al entrar
  aportan sus territorios y ciudades. Dinamarca es un aliado menor de los Occidentales sin fichas, en
  guerra desde el principio.
- Un neutral que pasa al bando de la URSS entra en guerra aunque la URSS todavía no haya entrado: si el
  Eje agrede a Suecia o Turquía antes del turno soviético, el neutral lucha con la URSS y ella sigue
  fuera hasta su turno o hasta que la agredan.
- La tabla de neutrales no está en `RulesConfig` porque es igual en los dos reglamentos en que se
  inspiran los presets: es dato del teatro, como el bando inicial. Si un teatro necesitara que cambiara
  entre presets, tendría que pasar a un bloque del reglamento. Ver la
  [ADR 0016](decisiones/0016-entrada-de-neutrales-y-agresion.md).

## Conquista (#14)

Hecho en `core/.../conquest` (ver [Estado de partida y motor](motor-estado.md#conquista-coreconquest) y la
[ADR 0021](decisiones/0021-conquista-derivada-de-las-ciudades.md)). Solo `cityCapture` cambia entre
presets; lo demás es igual en los dos.

- **Cuándo.** Al cerrar la fase `end` del bando activo. Solo cuentan sus fichas terrestres: las navales y
  las aéreas no toman ciudades, y un bando no toma nada en el turno de otro.
- **Ocupación** (los dos presets). Una ciudad se toma si hay en ella una ficha terrestre del bando activo
  cuya nación es enemiga del dueño: las dos en guerra, en bandos no aliados. Una ficha de un bando aliado
  no toma la ciudad. La ciudad de un neutral solo se toma después de agredirlo, y entrar en su territorio
  ya lo es (#16).
- **Cerco** (`occupied_or_encircled`, Clásico). Una ciudad también se toma si cada uno de sus vecinos de
  tierra del tablero tiene una ficha terrestre del bando activo, enemiga del dueño, y en la ciudad no hay
  fichas del dueño ni de un bando aliado. El mar y los lagos no cuentan, así que una ciudad de la costa
  se cerca solo por tierra. Una ciudad sin vecinos de tierra (Ajaccio, en Córcega) no se puede cercar.
- **Quién se la queda.** Si la toma un bando enemigo de la nación de su territorio, la nación de la ficha
  que ocupa o la que más fichas tiene alrededor (si empatan, la de id menor). Si la recupera la propia
  nación, su bando o un bando aliado, vuelve a la nación de su territorio: París vuelve a Francia aunque
  la retome una ficha británica o soviética.
- **Territorios.** Cada territorio se conquista por separado: la metrópoli y cada colonia o posesión. Uno
  está conquistado cuando tiene ciudades y ninguna está en manos de su nación, de su bando o de un bando
  aliado; invadido si ha perdido algunas, y libre si no ha perdido ninguna. No se guarda: se deduce del
  dueño de las ciudades, así que una vez conquistado lo sigue estando aunque las tropas se vayan. Un
  territorio sin ciudades no se conquista nunca. En Europa 1939 no hay ninguno, y un test lo comprueba.
- **Rendición.** Cuando un territorio pasa a conquistado, se rinden las fichas terrestres de su nación
  que están en sus hexes: quedan eliminadas para siempre. No se rinden las navales ni las aéreas, ni las
  de otras naciones, ni las que están en otros territorios de la misma nación. Caer la metrópoli no
  afecta a las colonias.
- **Liberación.** Un territorio conquistado que recupera al menos una ciudad vuelve a estar invadido.
  Las fichas rendidas no vuelven. Si se conquista otra vez, se rinden las que haya entonces.
- **Nación conquistada.** Una nación está conquistada cuando lo están todos sus territorios con
  ciudades. Francia no lo está mientras le quede una colonia. Una nación sin territorios en el mapa
  (EEUU) no lo está nunca. Los refuerzos leen aquí si la nación los recibe.

## Despliegue y refuerzos (#15)

Hecho en `core/.../reinforcement` (ver [Estado de partida y motor](motor-estado.md#despliegue-y-refuerzos-corereinforcement)
y la [ADR 0023](decisiones/0023-refuerzos-con-calendario-derivado.md)). Solo cambia entre presets qué
especiales están en juego (`SPECIAL_REINFORCEMENTS`).

- **Despliegue (turno 0).** Cada bando coloca con `PlaceCounter` las fichas de sus naciones que esperan en
  su territorio: las terrestres en un hex de tierra del territorio, las aéreas en un aeropuerto (una ciudad o
  un aeropuerto sin ciudad) y las navales en un hex de mar junto a su costa. Nunca en un hex con fichas de
  otro bando. La fase no se cierra mientras quede una ficha pendiente con algún hex legal; las que no tienen
  ninguno se pierden al cerrar.
- **Neutrales.** No los juega nadie: al cerrar el despliegue del último bando, el motor coloca sus fichas
  siempre igual, las terrestres repartidas por sus ciudades en orden de id, las aéreas por sus aeropuertos y
  las navales por su costa. No se mueven hasta entrar en guerra.
- **Refuerzos (turnos 1 y siguientes).** En su fase `reinforcements`, cada bando coloca las fichas que la
  tabla da a sus naciones ese turno. Una nación con todos sus territorios conquistados no recibe nada: los
  refuerzos que le llegan mientras está conquistada se pierden al cerrar la fase, como los que no se colocan.
  Al liberar uno de sus territorios vuelve a recibir los de los turnos siguientes. Una nación fuera de la
  guerra (la URSS antes de entrar) también recibe los suyos, pero solo los coloca en su propio territorio
  (las navales, en el mar junto a él).
- **Dónde.** Para una nación en guerra, en cualquier territorio de una nación del bando (una ficha francesa puede salir en Gran
  Bretaña) y en los territorios enemigos que el bando ha conquistado del todo, con los mismos límites por
  tipo que en el despliegue. En un territorio invadido, solo en sus ciudades no tomadas y en los hexes de
  tierra del territorio vecinos a ellas; las aéreas, solo en esas ciudades, y las navales, solo en el mar
  junto a ellas. Nunca en territorio neutral, en territorio enemigo no conquistado del todo ni en un hex con
  fichas de otro bando. EEUU, sin territorio, entra así por los de su bando.
- **Lo que no se coloca se pierde.** Al cerrar la fase, las fichas que el bando podía colocar y no colocó
  pasan a eliminadas para siempre.
- **Después del último turno.** Si la partida sigue, esos turnos no tienen refuerzos: la fase se cierra sin más.
- **Especiales del Avanzado.** El aplazamiento deja a las naciones aplazadas sin desplegar (siguen en su
  bando y en guerra, con el territorio vacío) y sus fichas llegan como refuerzo en su turno. La bonificación
  por ciudad da sus fichas la primera vez que, en su fase de refuerzos, el bando controla la ciudad; si no
  las coloca, se pierden y no vuelven. El cambio de bando se aplica al cerrar la fase de refuerzos del bando
  de la condición si la cumple y la nación sigue neutral. Los voluntarios todavía no se aplican: la nación
  despliega esas fichas.

## Victoria y fin de partida (#17)

Hecho en `core/.../victory` (ver [Estado de partida y motor](motor-estado.md#victoria-corevictory) y la
[ADR 0024](decisiones/0024-victoria-al-final-de-cada-turno.md)). Solo cambian entre presets las
condiciones de ciudades (`cityVictory`); `forceRatio` y `afterLastTurn` son comunes y se pueden cambiar
como opción.

- **Coaliciones.** Los bandos aliados ganan y pierden juntos: el Eje contra los Occidentales con la URSS.
  No hay victoria de uno solo de los aliados. Un neutral que entra en guerra cuenta para el bando al que
  pasa; un neutral no gana nunca. En un escenario solo cuentan los bandos que juegan.
- **Escenarios.** Un escenario con condiciones de ciudades propias las usa **en lugar de** las del
  reglamento; la rendición, la aniquilación y la superioridad no cambian. La mayoría cuenta desde su último
  turno (ver [Formato del despliegue](formato-despliegue.md#escenario)).
- **Cuándo.** Al final de cada turno de campaña: al cerrar la fase `end` el último bando del orden del
  turno, después de su conquista. Nunca a mitad de turno ni en el despliegue.
- **Fichas en juego.** Las del tablero y las transportadas de todas las naciones de la coalición, estén
  en guerra o no (la URSS cuenta para los Aliados antes de entrar). No cuentan las de la reserva, las que
  esperan al despliegue ni las eliminadas, tampoco los refuerzos que no se pudieron colocar.
- **Condiciones**, por orden de prioridad:
  1. **Rendición.** El reglamento no concreta la rendición; aquí, una coalición se rinde cuando están
     conquistadas (ver [Conquista](#conquista-14)) todas sus naciones mayores con algún territorio con
     ciudades en el mapa. Las mayores son las del rol `major` del catálogo: en Europa 1939, Alemania e
     Italia para el Eje; Reino Unido, Francia y la URSS para los Aliados. EEUU no tiene territorio en el
     mapa y no cuenta. Gana la otra coalición. Una coalición sin mayores con territorio no se rinde nunca.
  2. **Aniquilación.** La otra coalición no tiene ninguna ficha en juego ni por llegar, y esta tiene
     alguna en juego. Por llegar son las que esperan al despliegue y las de la reserva que llegan por
     turno después del actual y no más tarde del último turno del setup, de una nación no conquistada. Las
     bonificaciones por ciudad no cuentan. Así, una coalición cuyo despliegue está aplazado no pierde en el
     turno 1.
  3. **Superioridad.** Esta coalición tiene al menos `forceRatio` veces las fichas en juego de la otra, que
     tiene alguna en juego. Contra una coalición sin fichas en juego solo decide la aniquilación.
  4. **Ciudades clave** (`hold_all`). Controla todas las ciudades de la lista. Las de los Occidentales y
     la URSS cuentan juntas.
  5. **Mayoría de ciudades** (`hold_at_least_at_end`). Desde el último turno de la campaña (y en cada
     turno de más con `KEEP_PLAYING`), controla al menos `minimum` de la lista. Con `sides`, la condición
     es la meta de esos bandos: solo la cumple una coalición que incluya alguno de ellos. Sin `sides`, vale
     para cualquier coalición. Así un reglamento asimétrico da a cada coalición una meta a su medida sobre
     la misma lista. En Europa 1939: en el Avanzado, los Occidentales con la URSS necesitan 20 de las 36
     ciudades objetivo y el Eje 11 (cumplir las dos a la vez exige tomar ciudades de neutrales y es
     muy improbable; si pasa, la partida acaba en empate); en el Clásico, cualquier
     coalición necesita 9 de las 22 capitales nacionales.
- **Prioridad.** Gana la condición de mayor prioridad que cumpla alguna de las dos coaliciones, aunque la
  otra cumpla una de menos prioridad. Solo hay empate (`SIMULTANEOUS_VICTORY`) si las dos cumplen a la vez
  esa misma condición de mayor prioridad. Varias condiciones del mismo tipo cuentan como una: se cumple
  la de ciudades clave si se cumple cualquiera de sus listas.
- **Sin ganador en el último turno.** Empate o seguir jugando, según `afterLastTurn` (ver
  [Tras el último turno](#tras-el-último-turno-17)).
- **Resultado.** Se guarda en el estado (`GameState.result`) y la partida no acepta más acciones.
- **En la app.** «Nueva partida» y el panel de objetivos explican cómo se gana con `VictoryGoals`, y el fin de
  partida cuenta por qué con `Victory.explain`. Los textos salen de estas condiciones: cambiar una lista o una
  meta en los datos los cambia ([ADR 0048](decisiones/0048-como-se-gana-desde-las-condiciones.md)).
- **Peso de cada aliado.** La victoria es de los dos, pero `Victory.breakdown` da para cada bando
  ganador cuántas ciudades objetivo controla (las de la primera condición de mayoría: en el Clásico, las
  22 capitales; si el reglamento no tiene ninguna, todas las del mapa) y cuántas fichas tiene en juego. No
  se elige un aliado principal.
- **Con los datos.** Los dos reglamentos se deciden casi siempre por ciudades al acabar el turno 18. En
  el Avanzado, los Aliados empiezan con 22 de las 36 ciudades objetivo y les basta no perder más de dos;
  el Eje empieza con 7 y tiene que llegar a 11. En el Clásico, los Aliados empiezan con al menos 9 de las
  22 capitales: si nadie las toma, ganan al acabar el turno 18. Una campaña en que nadie cumple su meta
  (ni la rendición, la aniquilación o la superioridad) acaba en empate. Las cifras están en
  [Equilibrio de la campaña](equilibrio-campana.md).

## Formato JSON

La configuración tiene el mismo formato en dos sitios:

- **Fichero de reglamento** (`data/rulesets/<id>.json`), que lee y escribe `RulesJson` con su propio
  `formatVersion` (hoy 2: la versión 2 añadió el dado de la iniciativa, `faces`; los ficheros de la 1 se
  rechazan sin migración porque no hay presets fuera del repo):

  ```json
  { "formatVersion": 2, "id": "europe-1939-classic", "name": "Clásico", "order": 1, "rules": { … } }
  ```

  `order` (opcional) es el puesto del preset en el selector de reglamento: primero el menor y, a
  igualdad, en el orden de los ficheros. Sin la clave, el preset va detrás de todos los que la llevan.
  Es un dato más, como el nombre: el código no pregunta qué preset es cuál. Al ser opcional, no cambia
  `formatVersion`: un fichero sin la clave se lee igual que antes.

  Un fichero de otra versión o mal formado lanza `InvalidRulesetException` con la lista de problemas.
- **Partida guardada:** el estado guarda la configuración completa en la clave `rules` (ver
  [Estado de partida y motor](motor-estado.md)), nunca el id del preset. Si un preset cambia en una
  versión futura, las partidas guardadas se rehacen con los valores con que se jugaron.

En los dos, las claves desconocidas se rechazan y un valor inválido (capacidad 0, tramos desordenados,
mínimo mayor que la lista…) hace que el documento se rechace como mal formado. Que las naciones,
ciudades y especiales existan lo comprueba `RulesContextValidator` al montar la partida, no la lectura.

`rules` del Clásico:

```json
"rules": {
  "movement": { "factors": { "land": 5, "naval": 8, "air": 12 }, "riverCrossingCost": 1 },
  "combat": {
    "factors": { "land": 1, "naval": 1, "air": 1 },
    "system": { "type": "scaled_die", "faces": [2, 3, 3, 4, 4, 5], "maxCountersPerSide": 2 },
    "combinedAttack": { "attackerFactor": 3, "defenderFactor": 2, "navalDefenderFactor": 2, "allowedAgainstMountain": false },
    "riverDefenseBonus": 0,
    "multipleZones": "choose_one",
    "loser": { "type": "eliminated" }
  },
  "mountain": {
    "movement": { "type": "penalty_when_crossed", "points": 1 },
    "defense": { "type": "multiply_factor", "factor": 2 }
  },
  "passOver": { "type": "never" },
  "transport": { "navalCapacity": 1, "airCapacity": 1, "embarkCost": { "type": "points", "boarding": 1, "landing": 1 } },
  "turnOrder": [ { "fromTurn": 1, "rule": { "type": "fixed", "sides": ["axis", "ussr", "western_allies"] } } ],
  "cityCapture": "occupied_or_encircled",
  "cityVictory": [],
  "specials": { "type": "none" },
  "warEntry": [
    { "nation": "SUN", "earliestTurn": 5, "unlessAttacked": true },
    { "nation": "USA", "earliestTurn": 8, "unlessAttacked": false }
  ],
  "victory": { "forceRatio": 3, "afterLastTurn": "draw" }
}
```

| Clave | Valores |
|---|---|
| `combat.system.type` | `scaled_die` (`faces`, `maxCountersPerSide` opcional), `unit_rolls` (`faces`) |
| `combat.combinedAttack.bothAttackersLostFrom` | Entero; si falta, nunca caen los dos |
| `combat.multipleZones` | `choose_one`, `all_engaged` |
| `combat.loser.type` | `eliminated`, `retreat` (`winnerMayAdvance`, `friendlyStandCheck`) |
| `mountain.movement.type` | `penalty_when_crossed` (`points`), `cost_per_hex` (`cost`) |
| `mountain.defense.type` | `multiply_factor` (`factor`), `add_to_roll` (`bonus`) |
| `passOver.type` | `never`, `own_surface` (`extraCost`) |
| `transport.embarkCost.type` | `points` (`boarding`, `landing`), `whole_movement` |
| `transport.straitBridge` | `{ countersPerTurn, cost }`; si falta, no hay puente |
| `turnOrder[].rule.type` | `fixed` (`sides`), `initiative` (`sides`, `tieBreak`: `reverse_previous_order`, `faces`: caras del dado, al menos dos y positivas) |
| `cityCapture` | `occupied_or_encircled`, `occupied_at_end_of_turn` |
| `cityVictory[].type` | `hold_all` (`cities`), `hold_at_least_at_end` (`cities`, `minimum` y, opcional, `sides`: bandos sin repetir y sin `neutral`; si falta, la condición vale para cualquier coalición y `encode` no la escribe) |
| `specials.type` | `none`, `all`, `only` (`ids`, ordenados) |
| `warEntry[]` | `nation`, `earliestTurn` (≥ 1), `unlessAttacked`; se escribe ordenada por nación |
| `victory.afterLastTurn` | `draw`, `keep_playing` |

### Versiones anteriores del formato

Esta sección habla del formato de la partida guardada (`GameJson`); su versión 3 añadió `turnOrder`, la 4,
el registro de movimiento del turno, la 5, el de combate con los objetivos en lista, la 6, el de
transporte con la ruta de `embark` y la acción `disembark`, la 7, el resultado de la partida, la 8, el
avance tras combate, y la 9, los asientos y el perfil de la IA (ver
[Estado de partida y motor](motor-estado.md#formato-json)). La clave `rules` llegó con `formatVersion` 2.
La versión 8 se lee como la 9 sin asientos ni perfil. Los documentos de cualquier versión anterior a la 8
se rechazan con `UnsupportedFormatVersion`, sin migración automática: no hubo partidas guardadas en los
dispositivos con esos formatos, y a los de la versión 1, sin reglas guardadas, asignarles un preset
inventaría reglas que la partida no tenía. Desde la versión 9 las partidas se guardan en el dispositivo
(ADR 0034): cada subida de `formatVersion` tiene que leer la anterior o rechazarla con su motivo.

## Tests

Los tests comunes usan dos presets inventados para el mapa, catálogo y setup pequeños de los tests
(`TestRulesets`: uno con dado por suma de factores y otro con tirada por ficha, que difieren en todos
los bloques). Los presets reales se comprueban en JVM contra `data/`.

- `commonTest/.../ruleset/RulesConfigTest`: validación de cada parámetro y las consultas.
- `commonTest/.../ruleset/RulesBlocksTest`: una opción cambia solo su bloque, `build`, «seguir
  jugando», `RulesDescription` y `differencesFrom`.
- `commonTest/.../ruleset/RulesJsonTest`: ida y vuelta, versión no soportada y documentos mal formados.
- `commonTest/.../ruleset/RulesContextValidatorTest`: naciones, ciudades y especiales desconocidos;
  tramos del orden de turno fuera de la campaña y bandos que faltan o sobran; entrada en guerra después
  del último turno, neutral con entrada retrasada, nación de entrada tardía sin turno y nación fuera de la
  guerra que despliega fuera de su territorio.
- `commonTest/.../ruleset/InitiativeOrderTest`: orden por tiradas, empate a dos y a tres contra el turno
  anterior.
- `commonTest/.../game/StandardRulesetTest`: fases por bando, orden de turno por preset, la tirada de
  iniciativa con los dados del estado, órdenes posibles de cada tramo, un bloque de orden tomado del otro
  preset, quién empieza en guerra, reglas que no encajan
  con los datos y la configuración guardada en el estado.
- `commonTest/.../game/GameJsonRulesTest`: ida y vuelta y replay desde JSON por preset, con bloques
  cambiados y con «seguir jugando»; rechazo de valores inválidos y de un estado con otras reglas.
- `jvmTest/.../ruleset/Europe1939RulesetsTest`: los ficheros reales contra la tabla de valores de este
  documento, orden de los 18 turnos, que encajan con el mapa, catálogo y setup reales, ida y vuelta y
  `RulesDescription`.
- `jvmTest/.../game/Europe1939TurnSequenceTest`: los 18 turnos reales con cada preset (ver
  [Estado de partida y motor](motor-estado.md#tests)).
- `commonTest/.../victory/VictoryTest` y `jvmTest/.../victory/Europe1939VictoryTest`: cada condición de
  victoria, la prioridad, el final del último turno con empate y con «seguir jugando», sobre un tablero
  inventado y sobre los datos reales con los dos presets.
- `jvmTest/.../game/Europe1939RulesetTest`: los dos presets reales jugados sobre los datos reales (URSS
  fuera de la guerra, especiales activos, JSON del estado).
