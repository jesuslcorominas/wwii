# 0021. Conquista derivada del dueño de las ciudades, al cerrar el turno de cada bando

- **Estado:** Aceptada
- **Fecha:** 2026-11-30

## Contexto

La conquista (#14) decide cuándo una ciudad cambia de manos, cuándo cae un territorio (cada metrópoli y
cada colonia por separado), qué fichas se rinden y cuándo se libera. Los refuerzos (#15) necesitan
saber si una nación está conquistada, y la victoria (#17), cuántas ciudades controla cada bando. Los dos
reglamentos solo difieren en el cerco: el Clásico toma también la ciudad completamente rodeada.

El estado ya guarda el dueño de cada ciudad (`GameState.cityOwners`). Combate (#11) y transporte (#13) se
desarrollan a la vez y pueden necesitar subir el formato de la partida.

## Decisión

- **Estado derivado.** Si un territorio está libre, invadido o conquistado se calcula a partir del dueño de
  sus ciudades. No se guarda nada nuevo, así que el formato de la partida no cambia. Un territorio está
  conquistado cuando tiene ciudades y ninguna está en manos de su nación, de su bando o de un bando
  aliado. Una nación está conquistada cuando lo están todos sus territorios con ciudades.
- **Un solo momento.** Las ciudades cambian de manos solo al cerrar la fase `end` del bando activo, y
  solo cuentan sus fichas terrestres. `StandardRuleset.onPhaseEnd` llama a `Conquest.endOfTurn` antes de
  vaciar el registro de movimiento y antes de la entrada en guerra del turno nuevo. Las transiciones de
  territorio y nación se detectan comparando el antes y el después de esa llamada, el único sitio donde
  cambian las ciudades. Así salen los eventos y la rendición, que solo ocurre al pasar a conquistado.
- **Liberación sin memoria.** Una ciudad que recupera un bando amigo de su territorio vuelve a la nación
  del territorio, que sale del mapa. Una ciudad que toma un enemigo pasa a la nación de la ficha.
- **Enemigo.** Es la definición de enemigo del movimiento (`DiplomaticBelligerence.areEnemies`). Una
  ciudad neutral no se toma sin agresión: entrar en el territorio ya mete al neutral en la guerra por la
  diplomacia.
- **Cerco por configuración.** `CityCapture` elige con un `when` exhaustivo sobre `CityCaptureRule` si
  también cuenta el cerco. No hay ningún `if (classic)`.

Las reglas de juego (momento, colonias, liberación y cerco) son decisiones de diseño del juego; esta ADR
solo fija cómo se modelan.

## Alternativas consideradas

- Guardar los territorios conquistados en `GameState`: duplica lo que dicen las ciudades, puede
  contradecirlas y obliga a subir `formatVersion` justo cuando otras reglas también lo suben.
- Tomar la ciudad al entrar en ella durante el movimiento: el diseño fija el fin del turno, y así no
  se puede cercar.
- Revisar todas las ciudades con las fichas de todos los bandos en cada fin de fase: un bando tomaría
  ciudades en el turno de otro.
- Guardar el dueño original de cada ciudad para la liberación: ya lo da el territorio del mapa.

## Consecuencias

- Cualquier regla que cambie el dueño de una ciudad fuera de `Conquest.endOfTurn` tiene que emitir sus
  propios eventos de territorio, porque las transiciones solo se detectan ahí.
- Si un neutral cambia de bando, el estado de sus territorios puede cambiar sin evento. No pasa hoy: un
  neutral solo entra en guerra al ser agredido, antes de que nadie tome sus ciudades.
- Las fichas rendidas pasan a `Eliminated` y no vuelven al liberar el territorio.
- Las consultas recorren el mapa o `cityOwners` en cada llamada (278 ciudades en Europa 1939). Si la IA
  las pide demasiado a menudo, se puede guardar el reparto de ciudades por territorio en `GameContext`,
  como el grafo del movimiento.
