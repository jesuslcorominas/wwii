# 0027. Topes numéricos en los datos y copias propias de lo validado

- **Estado:** Aceptada
- **Fecha:** 2026-12-03

## Contexto

Los formatos del mapa, del catálogo y del setup son públicos y están pensados para cargar otros teatros.
Una auditoría encontró dos tipos de agujero en la promesa «solo existe validado»:

- **Valores extremos.** La suma de voluntarios se desbordaba en `Int` y daba por bueno un despliegue
  imposible; un `count` enorme en el catálogo agotaba la memoria al expandir las fichas; y coordenadas
  cerca de los límites de `Int` daban la vuelta, de modo que dos hexes de extremos opuestos salían
  adyacentes.
- **Colecciones compartidas.** Los tipos validados guardaban por referencia las listas y mapas que
  recibían. Si quien los construía conservaba una colección mutable y la cambiaba después, el objeto
  dejaba de cumplir lo que se había validado y su igualdad (en la que se apoya `RulesMismatch`) cambiaba.

## Decisión

- **Topes en los datos.** `q` y `r` de hexes, ríos y orillas de estrecho van de `-HexMap.MAX_COORD` a
  `HexMap.MAX_COORD` (2^20), con `MapIssue.CoordOutOfRange`; lo que queda fuera no entra en el resto de
  comprobaciones. Cada entrada del catálogo admite como mucho `NationCatalog.MAX_COUNT` (999) fichas, con
  `CatalogIssue.CountTooLarge`. Las sumas que mezclan entradas del fichero se hacen en `Long`.
- **Copia al validar.** `HexMap.build`, `NationCatalog.build` y `GameSetup.build` copian lo que reciben
  (también las listas y mapas anidados de naciones y especiales) antes de validarlo, así que lo
  comprobado es lo que se guarda.
- **Piezas de las reglas.** Las partes de `RulesConfig` que guardan una colección (`MovementRules`,
  `CombatRules`, `CombatSystem.ScaledDie` y `UnitRolls`, `TurnOrder`, `TurnOrderRule.Fixed` e `Initiative`,
  `CityVictoryRules`, `CityVictoryCondition.HoldAll` y `HoldAtLeastAtEnd`, y `SpecialSelection.Only`) dejan de
  ser `data class`: Kotlin no deja copiar en el constructor de una `data class` ni escribir su `copy`.
  `WarEntryRules` ya guardaba una lista propia, ordenada. Quedan fuera `RulesDescription`, que no forma parte
  de la configuración y solo la describe, y las piezas sin colecciones. Son clases con `equals`, `hashCode`,
  `toString` y `copy` escritos a mano, con los mismos nombres de parámetros, así que quien las usa no cambia.
  Un test por tipo comprueba las cuatro cosas y que una colección mutada después no las altera.
- **Estado y acciones, contrato del motor.** `GameState` y `GameAction` siguen siendo `data class`:
  `GameState` crece con cada regla, y repetir cada campo en `equals`, `hashCode`, `toString` y `copy`
  escritos a mano invitaría a olvidos que romperían la igualdad o el replay sin avisar. En su lugar,
  `GameEngine.apply` trabaja sobre una copia propia de las colecciones del estado y de la acción, `start`
  construye las suyas y `GameJson` decodifica a colecciones nuevas. Lo que devuelve el motor nunca comparte
  una colección con quien llama.

## Alternativas consideradas

- Sumar en `Long` sin topes: no evita el agotamiento de memoria del catálogo ni la vuelta de las
  coordenadas en las cuentas del motor.
- Topes más ajustados (un mapa real cabe en unos cientos de hexes): restringirían otros teatros sin
  ganar nada; el tope solo tiene que evitar el desbordamiento.
- Colecciones inmutables de una librería: añade una dependencia a `core` y cambia la API pública de todos
  los tipos.
- Convertir también `GameState` y las acciones en clases escritas a mano: ver arriba; el contrato del motor
  cierra el mismo agujero en el único punto por el que entran.

## Consecuencias

- Un `GameState` construido a mano con un mapa mutable sigue cambiando si se cambia el mapa, pero lo que
  el motor devuelve a partir de él no.
- `apply` copia las colecciones del estado en cada acción. Con los tamaños de una partida es un coste
  despreciable frente a las reglas.
- Una pieza nueva de las reglas que guarde una colección tiene que seguir el mismo patrón.
- El formato de la partida no cambia.
