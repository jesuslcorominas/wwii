# 0022. Retirada por distancia euclídea con desempate fijo y avance como acción aparte

- **Estado:** Aceptada
- **Fecha:** 2026-12-01

## Contexto

Con `combat.loser = retreat` (reglamento Avanzado), las fichas perdedoras que sobreviven a las tiradas
de eliminación no se quedan en su hex: se retiran al hex más opuesto a las fichas que las vencieron. Si
no tienen salida quedan eliminadas, y las fichas propias que atraviesan pueden tener que retirarse
también. El atacante vencedor puede ocupar el hex que queda vacío. Hasta ahora (ADR 0019) las
perdedoras se quedaban en su hex de forma provisional.

Hay que concretar varias cosas: qué significa «lo más opuesto» en una rejilla hexagonal, quién elige
cuando hay varios hexes igual de buenos, cuándo y cómo decide el vencedor si avanza, y cómo entra todo
eso en un motor determinista que se rehace por replay. La partida online es asíncrona: el bando que se
retira no suele ser el que juega el turno.

## Decisión

- **«Opuesto» por distancia euclídea al cuadrado.** Cada vecino de la perdedora suma la distancia
  euclídea al cuadrado a cada ficha del otro bando en ese combate, calculada en coordenadas cúbicas
  (`dq² + dr² + ds²`, proporcional al cuadrado de la distancia entre centros), y gana el que más suma.
  La distancia en hexes no sirve: frente a un solo atacante, el vecino diametralmente opuesto y los dos
  traseros laterales están todos a distancia 2 y empatarían. Con la euclídea el opuesto suma 8 y los
  laterales 6. Es aritmética entera, igual en todas las plataformas, y con varios atacantes equivale a
  alejarse de su centro.
- **Desempate fijo del motor.** Entre vecinos que suman lo mismo, primero uno fuera de zona de control
  enemiga y después el de menor índice de dirección de `HexDirections`. Ningún jugador elige: la
  partida no se queda esperando una acción del bando que no juega, y el resultado solo depende del
  estado.
- **Un hex válido es el mismo para todos.** Del terreno de la ficha (las tres clases de ficha se
  retiran), sin fichas de otro bando y en un territorio en el que la ficha entra sin agresión nueva. Así
  una retirada nunca mete a nadie en la guerra, y no hay que encadenar la diplomacia en mitad de un
  combate.
- **A través de propias solo sin hueco libre, en línea recta.** Si no queda ningún vecino vacío, la
  ficha avanza en línea recta por la mejor dirección con fichas de su bando hasta el primer hex vacío.
  Las atravesadas tiran, en el orden del camino, el dado del sistema contra su factor de combate; las
  que fallan siguen la misma dirección sin chequeos nuevos o caen si no llegan. Los dados salen del
  generador del estado en un orden fijo: los del combate y después los chequeos de cada perdedora en el
  orden declarado.
- **Retirada con una comprobación propia, no con el movimiento.** La retirada no paga movimiento, ríos
  ni montaña, ni sigue las reglas de paso sobre fichas. Por eso `Retreat` mira el terreno, los bandos y
  los territorios por su cuenta y no reutiliza `MovementBoard`: el movimiento no cambia.
- **Avance como acción aparte y opcional.** Si gana el atacante, el estado guarda la opción abierta
  (`CombatLog.pendingAdvance`: hexes vaciados y atacantes supervivientes), y el bando activo la usa, o
  no, con `AdvanceAfterCombat` después de ver el resultado. La opción caduca con el siguiente combate,
  al cerrar la fase de combate o cuando no queda nada que avanzar. El avance no tira dados, y un avance
  rechazado no cambia nada.
- **Un solo punto de eliminación.** Las fichas sin salida caen por la misma función que las bajas del
  combate, así que un transporte arrastra su carga igual que en el combate.

## Alternativas consideradas

- **Distancia en hexes:** deja empatados tres de los seis vecinos frente a un solo atacante, y el
  desempate acabaría decidiendo casi todas las retiradas.
- **Que elija el dueño de la ficha que se retira:** necesitaría una decisión pendiente del bando no
  activo a mitad del turno de otro, que en el online asíncrono puede tardar horas.
- **Que elija el bando activo:** le daría al atacante el control de la retirada enemiga.
- **Avance declarado en el `DeclareCombat`, o automático:** obligaría a decidir antes de conocer el
  resultado, o quitaría la decisión al jugador.
- **Reutilizar `MovementBoard`:** su paso tiene costes y reglas de paso que la retirada no aplica, y
  adaptarlo cambiaría el movimiento.

## Consecuencias

- El estado guarda el avance abierto y la acción nueva va en la partida guardada: `GameJson` pasa a la
  versión 8 y rechaza la 7 sin migración, como permite la ADR 0014 mientras no haya partidas en
  producción.
- Con `eliminated` no hay supervivientes ni avance: el reglamento Clásico juega igual que antes.
- `Combat.preview` no cambia: sus probabilidades son de ganar y de bajas por tirada. Dónde acabará la
  retirada depende del tablero en el momento y lo puede calcular la interfaz con las mismas reglas.
- Las retiradas y los avances emiten eventos (`CounterRetreated`, `StandCheck`, `CounterAdvanced`) para
  el resumen del turno.
