# 0035. Colocación de fichas en la interfaz: consulta del reglamento y retirada por replay

- **Estado:** Aceptada
- **Fecha:** 2026-12-08

## Contexto

El motor ya resuelve el despliegue inicial y los refuerzos con `PlaceCounter` y `EndPhase`. Hasta ahora,
una partida nueva se desplegaba siempre sola con el despliegue automático
([0034](0034-formato-de-partida-guardada.md)), y en la fase de refuerzos la persona no podía colocar nada.
Hacen falta tres cosas: colocar a mano, ver dónde se puede y retirar lo colocado antes de cerrar la fase.

Restricciones:

- La legalidad la decide el motor: la interfaz no puede ofrecer un hex que el motor rechace, ni dejar
  fuera uno que acepte.
- La interfaz no compara ids de fase ni ramifica por reglamento o bando
  ([0003](0003-reglamento-configurable.md), [0033](0033-hud-de-partida.md)).
- La partida es su estado inicial más sus acciones, y se valida por replay
  ([0014](0014-estado-de-partida-y-reglamento-enchufable.md)).

## Decisión

- **Consulta del reglamento.** `Ruleset.placements(context, state)` devuelve las fichas que el bando
  activo puede colocar ahora, cada una con los hexes donde el motor la acepta. Por defecto está vacía.
  `StandardRuleset` la resuelve con la misma comprobación que aplica a `PlaceCounter`: lo que se ofrece y
  lo que se acepta salen de la misma función. Una ficha sin hex legal no se ofrece.
- **Qué fase de colocación es.** Una fase es de colocación si su reglamento admite `PlaceCounter` en ella
  (`actionsIn`). Es la del despliegue inicial si coincide con la primera posición de la secuencia de
  turnos, y de refuerzos en otro caso. El despliegue automático solo se ofrece en el despliegue inicial.
- **Bandeja y toques.** La bandeja agrupa lo que se ofrece por nación y por tipo de ficha. La regla de los
  toques es esta:
  - con un tipo elegido, tocar uno de sus hexes resaltados coloca la siguiente ficha de ese tipo (por
    orden de id), aunque el hex ya tenga fichas colocadas en esta fase;
  - sin tipo elegido, tocar un hex con fichas colocadas en esta fase retira la última que se colocó en él;
  - cualquier otro toque sin tipo elegido abre el detalle del hex, como en el resto de fases.

  «Atrás» suelta el tipo elegido antes de llegar al menú de partida.
- **Retirar sin acciones nuevas.** La ventana de deshacer de `PlayLog` se abre también en las fases de
  colocación. `PlayLog.withdraw` quita de la ventana la colocación de una ficha y reconstruye la fase con
  el motor desde su estado inicial. «Deshacer» quita la última colocación igual. `EndPhase` cierra la
  ventana. La partida guardada nunca lleva una colocación retirada.
- **Guardar y cargar.** El formato no cambia (`GameJson` 9). Al cargar una partida en una fase de
  colocación, `PlayLog.of` reabre la ventana desde el último `EndPhase`, así que lo colocado antes de
  guardar se puede retirar. En el resto de fases, al cargar no hay nada que deshacer, como hasta ahora.
- **Cerrar la fase.** Solo cierra el botón de fase del HUD. En el despliegue está desactivado mientras
  quede alguna ficha colocable, porque el motor rechazaría el cierre. En los refuerzos, si queda alguna
  sin colocar, pide confirmación: al cerrar, se pierden.
- **Bandos que no juega la persona.** `AiPlacement.actions` (en `ui/game`) es el punto de enganche: en el
  despliegue inicial de un bando que no es de la persona devuelve las colocaciones del despliegue
  automático y su `EndPhase`, y la pantalla de partida las aplica cuando llega esa fase. En el resto de
  fases devuelve vacío: los turnos de la IA en la partida lo sustituyen.

## Alternativas consideradas

- **Una acción del motor para quitar una ficha:** deja en la partida guardada acciones que se anulan entre
  sí, cambia el formato y obliga a validarla en el replay. Retirar reconstruyendo la fase no deja rastro.
- **Calcular los hexes legales en la interfaz previsualizando `PlaceCounter` en cada hex:** son miles de
  llamadas al motor por cada colocación. La consulta da el mismo conjunto de una vez.
- **Distinguir despliegue y refuerzos por id de fase en la interfaz:** va contra que el reglamento sea
  datos. Se distingue con lo que dice la secuencia de turnos.
- **Elegir siempre un tipo por defecto:** con un tipo siempre elegido, tocar una ficha colocada nunca la
  retiraría. Sin elección, la regla de retirar queda a la vista.

## Consecuencias

- Una partida nueva empieza en su despliegue. Los tests que necesitan una partida ya desplegada usan el
  despliegue automático, como antes.
- Cualquier reglamento que implemente `placements` tiene colocación en la interfaz sin tocar la interfaz.
- Los turnos de la IA en la partida sustituyen `AiPlacement` y se encargan también de sus refuerzos.
