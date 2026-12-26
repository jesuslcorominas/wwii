# 0048. Cómo se gana y por qué se ha ganado, desde las condiciones de victoria

- **Estado:** Aceptada
- **Fecha:** 2026-12-25

## Contexto

Antes de empezar una partida no se decía qué hace falta para ganarla, y al acabar la razón era genérica
(«los ganadores controlan las ciudades objetivo que exige la partida»). Para explicarlo hacen falta las
condiciones de victoria de esa partida, que dependen del reglamento, del escenario y de los bandos que
juegan.

Cada pantalla que las leía por su cuenta podía equivocarse: el reglamento de la app, abierto dentro de un
escenario, explicaba las ciudades del reglamento y no las del escenario, que son las que juzga el motor.
Además, el resultado guardado dice qué condición decidió, pero no con qué cifras, y en unas tablas por
victoria simultánea ni siquiera dice cuál fue.

## Decisión

- **Una fuente para cómo se gana.** `VictoryGoals.of(context)`, en `core`, da como datos las potencias que
  rinden a cada coalición, la proporción de fichas, las listas de ciudades clave, las metas del final con las
  coaliciones que pueden cumplirlas, el último turno y qué pasa después. Lee lo mismo que `Victory`:
  `GameContext.cityVictory`, las coaliciones de la partida y la configuración del reglamento.
- **Solo lo que se puede cumplir.** Una meta con `sides` nombra las coaliciones enteras que pueden cumplirla.
  Si ninguna de la partida puede, no aparece. Lo mismo vale para la rendición: se nombran las potencias que
  cuentan para `Victory.hasSurrendered`, las que tienen territorio con ciudades en el mapa de la partida, y una
  coalición sin ninguna no aparece, porque no se rinde nunca (el Eje en Barbarroja 1941).
- **La razón sale del estado final.** `Victory.explain(context, state)` da los nombres y las cifras de lo que
  decidió la partida: potencias conquistadas, bandos vencidos, fichas de cada parte, ciudades clave o
  ciudades frente a la meta. En unas tablas dice cómo quedó cada coalición o qué condición cumplieron a la
  vez, con las cifras de cada una si fue su meta de ciudades. Es una consulta pura; `Victory.judge` no cambia.
- **El motor no escribe frases.** `core` da datos y la interfaz pone el texto en cada idioma.
- **El reglamento de la app** explica las ciudades del escenario cuando este fija las suyas, y no las marca
  como distintas entre reglamentos. Que el escenario sustituya al reglamento se decide en un solo sitio,
  `GameSetup.cityVictoryWith`, que usan el motor y el reglamento de la app.
- **El fin de partida es una noticia y los datos van aparte.** La pantalla da un titular y una frase, distintos
  para quien gana y para quien pierde; la regla cumplida, las cifras y el desglose están en «Más información».
  `GameOverReport` lo calcula todo sin saber cómo se muestra.
- **Las noticias son datos de cada setup**, en `data/endings/` ([formato](../formato-finales.md)). Cada una
  declara las ciudades que el ganador controla o no al acabar, y solo sale si se cumple en el tablero. Sin
  ninguna que se cumpla, sale un texto general según la regla que dio la victoria. En el código no hay
  escenarios, ciudades ni bandos concretos.
- **La noticia se lee en la portada de un periódico**, una hoja de papel igual con cualquier tema de la app. El
  dibujo lo elige el dato `picture` de cada noticia. Los breves del pie solo dicen lo que muestra el tablero:
  las ciudades caídas en el último turno y las que conserva quien no ha ganado. La portada recibe ya resuelto
  `GameOverReport`, así que se puede cambiar o quitar sin tocar las noticias.

## Alternativas consideradas

- **Leer las condiciones en cada pantalla:** varias lecturas que pueden divergir, como ya pasaba.
- **Generar las frases en `core`:** metería el idioma en el motor.
- **Guardar en el resultado la condición y las cifras:** obliga a cambiar el formato de partida para algo que
  se deduce del estado final.
- **Un texto escrito en los datos de cada escenario:** se quedaría viejo al cambiar una meta y habría que
  traducirlo aparte. Las noticias del final sí se escriben así: cuentan lo ocurrido, no las reglas.
- **Las noticias dentro de `data/setup/`:** cambia el formato de los escenarios, que lee el motor, para un texto
  que solo usa la interfaz.

## Consecuencias

- Cambiar una lista o una meta en los datos cambia los textos sin tocar código.
- Un tipo nuevo de condición o de razón de victoria obliga a ampliar `VictoryGoals` y `Victory.explain`.
- Si varias condiciones del mismo tipo se cumplen a la vez, se cuenta la primera de la lista.
