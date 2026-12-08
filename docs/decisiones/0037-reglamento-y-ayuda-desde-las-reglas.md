# 0037. Reglamento de la app escrito desde la configuración y ayuda con los motivos del motor

- **Estado:** Aceptada
- **Fecha:** 2026-12-08

## Contexto

Quien no ha jugado nunca tiene que poder leer las reglas en la app, ver en qué cambian los reglamentos y,
mientras juega, saber por qué un movimiento no es posible y qué modifica un combate (#27). Hay tres
restricciones:

- El motor sirve para otros conflictos y no tiene nada fijo de uno concreto. Las diferencias entre
  reglamentos son datos ([ADR 0003](0003-reglamento-configurable.md),
  [ADR 0015](0015-reglamento-como-configuracion-guardada.md)).
- La interfaz no decide reglas ([ADR 0031](0031-interaccion-de-movimiento.md)): lo que ya dice el motor
  no se vuelve a calcular en `ui`.
- El texto de las reglas es propio, escrito desde el comportamiento del motor.

## Decisión

- **Reglamento escrito desde la configuración.** `ui/.../rulebook/Rulebook` escribe los nueve capítulos
  a partir de un `RulesConfig`. Cada apartado es una clave de texto con sus valores, que salen de la
  configuración y de los datos (factores, caras del dado, costes, capacidades, orden de turno, naciones
  con entrada retrasada, ciudades de victoria). Si una regla tiene variantes (sistema de combate,
  montaña, paso sobre fichas, perdedor, embarque, conquista…), el apartado elige su texto según el tipo
  de variante, con un `when` exhaustivo. Nunca mira qué preset se lee.
- **Diferencias como datos.** Cada apartado declara qué parte de la configuración explica. Se marca
  «Cambia entre reglamentos» cuando esa parte no es igual en todos los presets de la campaña. Un preset
  nuevo o un teatro con otros valores marca sus diferencias sin tocar el texto.
- **Dónde se lee.** Desde el menú principal, como pantalla con un selector de presets. En partida, desde
  el menú de partida o desde la ayuda del tablero, como una capa sobre el tablero con las reglas de esa
  partida (también los bloques que tomó de otro preset). La capa no toca la partida: al cerrarla siguen
  la selección, la cámara y la fase.
- **Por qué no llega una ficha.** `Movement.explain(context, state, ficha, hex)` da el motivo como
  `MovementRejection`, o null si el hex es un destino. Usa el mismo tablero y la misma búsqueda que
  `Movement.reachable`: primero si la ficha puede mover y el propio hex; después, si un destino de
  `reachable` lo descarta; si no, repite la búsqueda sin tope de movimiento para dar `TooFar` con el
  coste real o, si ni así llega, `Unreachable`. `explain` es null exactamente para los destinos de
  `reachable`, y un test lo comprueba en todos los hexes con los dos tipos de reglas.
- **Qué modifica un combate.** `Fighter.modifiers` guarda las causas (`CombatModifier`: montaña con la
  defensa de la configuración, río con su bonificación y ataque combinado con su factor fijo). Las
  construye `BattleSetup`, y `Fighter.of` saca de esa misma lista el factor, el factor de eliminación y
  la bonificación a la tirada: el cálculo vive en un solo sitio.
- **Textos en ficheros propios.** El reglamento y la ayuda van en `values/rulebook.xml` y
  `values-en/rulebook.xml`, no en `strings.xml`, que comparten muchas PR.

## Alternativas consideradas

- Un texto redactado por cada preset: rompe la configuración como dato y no sirve para otro teatro.
- Deducir en `ui` por qué no llega una ficha (terreno, ocupación…): duplica reglas del motor.
- Jugar una ruta recta con `MoveCounter` para leer su rechazo: el motivo de una ruta arbitraria engaña,
  porque otra ruta podría llegar.
- Guardar en `Fighter` solo los valores y que la interfaz los explique comparándolos con la
  configuración: dos cálculos de lo mismo que pueden separarse.
- El reglamento en partida como pantalla aparte: al volver se reconstruiría el tablero y se perderían la
  selección y la cámara.

## Consecuencias

- Una regla nueva con variantes obliga a añadir su texto. Si entra como variante de un tipo sellado, el
  compilador lo señala en `Rulebook`.
- La ayuda de movimiento cambia el toque en un hex inalcanzable: la ficha sigue seleccionada y el panel
  dice el motivo. Un segundo toque en el mismo hex quita la selección.
- El tutorial guiado queda para otra PR, cuando exista el sistema de escenarios (#28).
