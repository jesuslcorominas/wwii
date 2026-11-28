# 0014. Estado de partida, acciones y reglamento enchufable

- **Estado:** Aceptada
- **Fecha:** 2026-11-28

## Contexto

La [0002](0002-motor-puro-y-determinista.md) fija que una partida es estado inicial + semilla + lista
de acciones, y la [0003](0003-reglamento-configurable.md) que las diferencias entre reglamentos no
pueden ser `if (classic)`. Faltaba concretarlo: cómo es el estado, qué es una acción, quién decide si
una acción es legal, de dónde salen los dados y cómo se guarda una partida para rehacerla en otro
cliente. Las reglas de verdad (movimiento, combate, refuerzos, secuencia de turno) llegan después y no
pueden obligar a rehacer esta base.

## Decisión

- **Estado inmutable que referencia sus datos por id.** `GameState` guarda los ids de mapa, catálogo,
  setup y reglamento, la posición (turno, bando y fase), dónde está cada ficha del catálogo, qué nación
  controla cada ciudad (por `CityId`), el bando y el estado de guerra de cada nación, la semilla y el
  estado del generador. El mapa, el catálogo, el setup y el reglamento llegan aparte en un
  `GameContext`, nunca como objetos globales, así que el motor no supone un único teatro.
- **Acciones como datos sellados** (`GameAction`), cada una con el bando que la emite para que un
  cliente online compruebe quién la mandó.
- **Aplicador puro con resultado tipado.** `GameEngine.apply(estado, acción)` devuelve `Applied` con el
  estado nuevo y los eventos, o `Rejected` con un motivo tipado. Las reglas nunca lanzan excepciones y
  una acción rechazada no cambia nada.
- **El reglamento es una interfaz (`Ruleset`).** El motor hace los chequeos comunes a cualquier
  reglamento (contexto correcto, bando activo, fichas y hexes que existen, fichas propias) y avanza la
  fase con la `TurnSequence` del reglamento. Todo lo demás lo resuelve el reglamento. Rechazos y
  eventos son interfaces abiertas para que cada reglamento añada los suyos.
- **RNG propio: SplitMix64 sobre un `Long`.** Solo aritmética entera de 64 bits, igual en JVM, Native y
  Wasm. Su estado es un número que se guarda con la partida. Durante una acción el reglamento tira con
  un `Dice` local; el motor guarda el estado final del generador y anota las tiradas como evento.
- **Despliegue inicial en una fase propia** (decisión del usuario). El estado inicial deja cada ficha
  del despliegue pendiente en su territorio y cada bando la coloca con `PlaceCounter`. El formato del
  setup no cambia.
- **Formato propio y versionado.** `GameJson` guarda el estado o la partida (estado inicial + acciones)
  con `formatVersion` 1 y DTOs separados del dominio. La semilla y el generador van como texto porque
  JavaScript y Firestore solo guardan enteros de 53 bits.

- **Cómo crece el estado.** Lo que necesiten las reglas siguientes (puntos de producción, suministro,
  bonificaciones ya cobradas, opciones del reglamento…) entra como **campos tipados nuevos** de
  `GameState`, con valor por defecto, su DTO en `GameJson` y su test de ida y vuelta, en la PR de la
  regla que los usa. Nada de un saco genérico de claves y valores: el motor y la IA leen el estado sin
  saber qué reglamento lo escribió. Un dato que solo tenga sentido en un reglamento va igualmente
  tipado, opcional, y lo rellena solo ese reglamento. Mientras no haya partidas guardadas en
  producción, un cambio de formato sube `formatVersion` sin migración; después, cada subida trae su
  migración desde la versión anterior.

El modelo y el formato están en [Estado de partida y motor](../motor-estado.md).

## Alternativas consideradas

- **`kotlin.random.Random(semilla)`:** nada garantiza que su algoritmo siga igual entre versiones de
  Kotlin, y no expone su estado para guardarlo a mitad de partida.
- **Un reglamento que lo resuelve todo, también el avance de fase:** cada reglamento repetiría la
  secuencia de turno y los chequeos comunes.
- **Rechazos y eventos sellados:** una clase sellada no admite subclases fuera de su paquete, y los
  reglamentos tendrán los suyos.
- **Anotar el dominio con `@Serializable`:** ata el formato guardado a cada cambio del modelo.
- **Un campo genérico y opaco que posee el reglamento** (mapa de claves o JSON libre): ahorra tocar el
  formato, pero nadie más puede leer ese estado sin conocer el reglamento, y los errores de tipo salen
  al cargar una partida en lugar de al compilar.
- **Guardar el mapa o el catálogo dentro del estado:** el estado pesaría mucho más y cada partida
  llevaría una copia de datos que ya están en `data/`.
- **Colocar el despliegue de forma automática o con hexes fijos en el JSON:** el usuario prefirió que
  cada bando coloque sus fichas, como en el tablero.

## Consecuencias

- Rehacer una partida en otro cliente es decodificar el JSON y llamar a `GameEngine.replay`. Si una
  acción es ilegal, el replay dice cuál y por qué.
- Las reglas de #8 a #17 se escriben como implementaciones de `Ruleset` (o piezas que estas usen) sin
  tocar el motor. La primera que lo necesite añade al documento lo que el reglamento tenga que guardar
  (sus opciones), subiendo `formatVersion` si cambia el formato.
- Toda tirada pasa por `Dice`. Usar otra fuente de aleatoriedad rompe el replay.
- Los eventos y los motivos de rechazo no se guardan: se vuelven a obtener al rehacer la partida.
- El último `EndPhase` de la campaña se rechaza hasta que #17 defina el fin de partida.
