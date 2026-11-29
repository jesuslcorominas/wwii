# 0015. Reglamento como configuración guardada con la partida

- **Estado:** Aceptada
- **Fecha:** 2026-11-28

## Contexto

La [0003](0003-reglamento-configurable.md) decidió que cada diferencia entre reglamentos es una opción o
una estrategia, no un `if (classic)`. La [0014](0014-estado-de-partida-y-reglamento-enchufable.md) dejó
la interfaz `Ruleset` como punto de extensión, pero sin decir dónde viven los valores de cada
reglamento, cómo se combinan ni cómo se guardan para que el replay use las mismas reglas. Hacía falta
fijarlo antes de que lleguen las reglas de verdad (turnos, movimiento, combate, diplomacia, victoria),
que consultarán esos valores.

## Decisión

- **Datos puros.** Un reglamento es un `RulesConfig` inmutable, validado al crearse, en el paquete
  `core/.../ruleset`. `core` solo conoce este modelo: ni el motor ni las reglas dependen de un preset. Cuando una regla tiene variantes, la variante es un tipo sellado con sus
  parámetros (`CombatSystem.ScaledDie` o `UnitRolls`, `MountainMovement.PenaltyWhenCrossed` o
  `CostPerHex`…), no un booleano. Cada regla hace un `when` exhaustivo sobre la variante.
- **Una sola implementación.** `StandardRuleset(config)` implementa `Ruleset` para todos los presets.
  La interfaz `Ruleset` gana `val config: RulesConfig`.
- **Presets como datos de cada teatro.** Un preset (`RulesPreset`: id, nombre y configuración) es un
  fichero de `data/rulesets/`, como el mapa, el catálogo y el setup (D7, D9), y se lee con `RulesJson`,
  que tiene su propio `formatVersion`. Europa 1939 trae `classic.json` y `advanced.json` (renombrados en #9 a
  `europe-1939-classic.json` y `europe-1939-advanced.json`, con el id igual al nombre del fichero).
- **Validados contra el contexto.** Al crear un `GameContext`, `RulesContextValidator` comprueba que
  las naciones, ciudades y especiales que nombra la configuración existen en el catálogo, el mapa y el
  setup. Si no, es un error de configuración.
- **Opciones por bloques.** Las opciones sueltas toman un bloque entero (`RuleBlock`) de otro preset,
  nunca un valor suelto (decisión del usuario). Tras el último turno sin ganador, la
  partida acaba en empate por defecto; seguir jugando es una opción al crear la partida (decisión del
  usuario).
- **Valores de mecánica.** Los presets usan los números de mecánica de las reglas en que se inspiran
  (factores, dados, costes, capacidades, turnos), con nombres, ids y textos propios (decisión del
  usuario).
- **Guardada entera con la partida.** `GameState.rules` lleva la configuración completa y `GameJson` la
  escribe valor a valor en `formatVersion` 2, nunca como id de preset. El motor rechaza un estado cuya
  configuración no coincide con la del reglamento con `RulesMismatch`, que nombra las partes que
  difieren. La etiqueta de preset y opciones (`RulesDescription.of(config, presets)`) se deriva de los
  valores y de los presets que se le pasen; no se guarda aparte.
- **Sin migración de la versión 1.** Los documentos v1, que no tenían reglas, se rechazan como versión
  no soportada. No hay partidas v1 fuera de los tests.

Valores, formato y puntos de consulta en [Reglamento configurable](../reglamento.md).

## Alternativas consideradas

- **Guardar solo el preset y las opciones:** el documento sería más corto, pero el replay dependería
  de los valores del código del momento. Retocar un preset cambiaría partidas ya jugadas.
- **Guardar la configuración y además la etiqueta del preset:** dos fuentes que pueden contradecirse.
  La etiqueta se calcula a partir de los valores.
- **Presets como un enum de `core`:** mete datos de un teatro (la
  URSS, las 36 ciudades, el orden de bandos) en el código del motor, en contra de D7 y D9, y hace que el
  motor dependa de Europa para algo tan básico como el texto de un rechazo.
- **Una clase de `Ruleset` por preset:** duplica la lógica común y facilita que un reglamento herede por
  error una regla del otro.
- **Booleanos y números sueltos en vez de variantes selladas:** permiten combinaciones sin sentido (un
  coste por hex junto a una penalización única) y obligan a cada regla a interpretar banderas.
- **Opciones parámetro a parámetro:** más flexibles, pero producen combinaciones sin equilibrar, como
  factores de 1 con un dado de 0 a 9. El usuario eligió bloques.
- **Migrar v1 asignándole un preset:** inventaría reglas que la partida no tenía.

## Consecuencias

- Cada regla nueva decide si es común o depende del reglamento. Si depende, entra en `RulesConfig` con
  su DTO, sus valores en los ficheros de `data/rulesets/`, su bloque y sus tests, y sube el
  `formatVersion` de `RulesJson` y de `GameJson` si cambia el formato.
- Si una regla nueva nombra naciones, ciudades u otros ids de los datos, `RulesContextValidator` los
  comprueba.
- Una partida guardada pesa algo más (la configuración ocupa unos cientos de bytes) a cambio de ser
  reproducible sin depender de la versión de los presets.
- Añadir una variante nueva (un tercer sistema de combate) rompe la compilación de cada regla que la
  tiene que tratar. Es lo que queremos.
- Las reglas de #9-#17 leen `context.ruleset.config`. Las fases y la iniciativa de `StandardRuleset`
  son provisionales hasta #9, y la entrada en guerra durante la partida llega con #16.
