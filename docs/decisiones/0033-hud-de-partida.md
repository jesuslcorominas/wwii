# 0033. HUD de partida: fases del reglamento, registro derivado del replay y panel por estados

- **Estado:** Aceptada
- **Fecha:** 2026-12-06

## Contexto

Quien juega tiene que saber siempre en qué punto está la partida (#22): turno y fecha, bando activo,
fase, qué ha pasado, qué hay en un hex y cómo va cada bando. Además, el HUD tiene que poder cerrar la
fase. Hay tres restricciones:

- La interfaz no decide reglas ni ramifica por reglamento, bando o fase concreta
  ([ADR 0003](0003-reglamento-configurable.md)).
- Los eventos del motor no se guardan: un replay los vuelve a producir
  ([ADR 0014](0014-estado-de-partida-y-reglamento-enchufable.md)).
- La partida es su estado inicial más sus acciones, y vive en `PlayLog`
  ([ADR 0031](0031-interaccion-de-movimiento.md)).

## Decisión

- **Fases del reglamento.** La barra lista las fases de `TurnSequence.phasesOf(turno)`. El reglamento
  marca con `Ruleset.closesItself(fase)` las fases en las que nadie actúa (en el estándar, la de fin), y
  la barra no las muestra. El nombre de cada fase sale de un recurso traducible por su id; si no hay
  recurso, se muestra el id.
- **Avance de fase.** El botón cierra la fase con `EndPhase` y, a continuación, las fases que se cierran
  solas, hasta llegar a una que se juegue o al final de la partida. Cada cierre es una acción más, así
  que la partida guardada los contiene todos. La etiqueta dice adónde lleva: la fase siguiente del mismo
  bando o «Terminar turno». Si en la fase de movimiento quedan fichas sin mover, el botón pide
  confirmación. La casilla «No volver a preguntar» la desactiva, como ajuste persistente que se vuelve a
  activar en Ajustes. Mientras la IA no juegue sus turnos en la partida (#105), el botón también cierra
  las fases de los bandos de la IA.
- **Registro derivado.** `PlayLog` guarda los eventos de cada acción, también al reconstruirse desde una
  lista de acciones. Al deshacer, los eventos de la acción deshecha se quitan. El registro es una función
  pura de esos eventos. Un evento sin línea propia (fases, dados, movimientos) se omite.
- **Fecha del setup.** Los meses de cada turno salen de `CampaignCalendar`, que es parte del setup de cada
  campaña. La interfaz solo pone los nombres de los meses.
- **Panel por estados.** Con una ficha seleccionada, el panel muestra el movimiento. Sin selección,
  muestra el resumen (ciudades objetivo y registro), el detalle de un hex o los objetivos. El botón de
  fase queda siempre al pie. Un toque que el movimiento no usa abre el detalle de ese hex. Los números de
  objetivos son los de `Victory.breakdown`.

## Alternativas consideradas

- Leer las fases con un cast a `PhasedTurnSequence`: ataría la interfaz a una implementación.
- Una tabla de fases visibles o automáticas en la interfaz: nombraría fases concretas del reglamento.
- Guardar el registro en el estado: crece sin límite y cambia el formato de la partida guardada.
- Un registro solo de la sesión, sin replay: se perdería al cargar una partida.
- Una acción de motor que cierre varias fases a la vez: añade una acción nueva para algo que ya hace
  `EndPhase` repetido.

## Consecuencias

- Un reglamento nuevo solo tiene que dar sus fases y decir cuáles se cierran solas. Si una fase nueva
  necesita nombre, se añade su recurso.
- Cargar una partida reproduce sus acciones con `apply` para recoger los eventos. Cuesta lo mismo que el
  replay de validación.
- Lo pendiente de cada fase se amplía con las reglas que lo traigan: los combates obligatorios llegan
  con #20.
