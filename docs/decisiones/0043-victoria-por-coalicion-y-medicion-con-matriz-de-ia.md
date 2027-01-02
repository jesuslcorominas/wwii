# 0043. Metas de victoria por coalición y medición del equilibrio con una matriz de IA

- **Estado:** Sustituida en parte por [0046](0046-ciudades-objetivo-del-avanzado.md): las metas del Avanzado
  y su número de ciudades. El resto sigue vigente.
- **Fecha:** 2026-12-23

## Contexto

Con muchas partidas de la IA contra sí misma, la campaña de 1939-1945 no estaba equilibrada por sus
condiciones de victoria, no por los datos de despliegue ni por la IA:

- En el Avanzado, la victoria por mayoría al acabar pedía lo mismo a las dos coaliciones (20 de las 36
  ciudades objetivo) desde posiciones muy distintas: los Aliados empiezan con 22 y el Eje con 7. El Eje no
  ganaba ninguna partida con ninguna combinación de niveles de IA.
- El Clásico no tenía victoria por ciudades: solo se ganaba por rendición o por triplicar en fichas al
  rival, y casi nueve de cada diez campañas acababan en tablas aunque el Eje dominara el territorio.

La medición tampoco lo detectaba bien: 100 semillas dan diferencias de hasta 13 puntos entre muestras, solo
se jugaba con dos IA de nivel Normal (dos IA igual de prudentes empatan) y la ventaja en tablas se medía en
fichas, que con un catálogo asimétrico favorece siempre a los Aliados aunque el resultado esté equilibrado.

## Decisión

- La condición `hold_at_least_at_end` admite una lista opcional de bandos (`sides`). Con ella es la meta de
  esos bandos: solo la cumple una coalición que incluya alguno. Sin ella vale para todas, como antes. El
  motor no conoce ningún bando concreto: las metas son datos del reglamento o del escenario.
- Es una clave opcional sin subir la versión del formato de reglamento ni del de despliegue. Los ficheros
  sin ella se leen igual. Como la partida guardada lleva dentro su reglamento, una partida cuyo reglamento
  usa `sides` no la puede abrir una versión anterior de la app; no hay ninguna publicada. Las partidas
  guardadas antes conservan su reglamento y se rehacen igual.
- Avanzado: los Occidentales con la URSS ganan si al acabar conservan 20 de las 36 ciudades objetivo; el Eje,
  si conserva 11. Cumplir las dos a la vez exige tomar ciudades de neutrales (11 + 20 es más que las 29
  en disputa): es muy improbable y, si pasa, la partida acaba en empate por victoria simultánea.
- Clásico: gana la coalición que al acabar controla 9 de las 22 capitales nacionales (con 10, la combinación con el Eje en Difícil acababa en tablas
  más de la mitad de las veces). Es una victoria como
  cualquier otra, sin categoría menor. Son las mismas ciudades que la IA ya tomaba como objetivo en el
  Clásico, así que su juego no cambia.
- La medición de la campaña (`:core:scenarioBalance`) juega 300 semillas por reglamento con tres
  combinaciones de niveles (Normal contra Normal, Eje en Difícil y Aliados en Difícil) y exige los criterios
  en cada una: ningún bando por encima del 65 %, ninguna partida sin terminar y los criterios propios de cada
  reglamento ([Equilibrio de la campaña](../equilibrio-campana.md)). La ventaja en tablas se mide en ciudades
  objetivo y solo se exige cuando las tablas pasan del 30 %. Los escenarios cortos se siguen midiendo como
  antes.

## Alternativas consideradas

- **Más fichas para Alemania o menos para EE. UU.:** medido, no saca al Eje del 0 % en el Avanzado; solo
  convierte victorias aliadas en tablas.
- **Una sola lista simétrica de ciudades en el Avanzado:** para equilibrarla habría que quitar ciudades como
  Londres o Gibraltar, y la IA dejaría de defenderlas.
- **Un margen de capitales entre coaliciones en el Clásico:** necesitaba una regla nueva en el motor para la
  misma idea que una mayoría simple, que ya existía.
- **Subir la versión del formato:** sin ninguna versión publicada, no protege a nadie y obliga a migrar.
- **Comprobar que los bandos de `sides` juegan en el setup:** las reglas de la campaña también se aplican a
  escenarios en que no juegan todos los bandos, así que daría falsos errores.
- **Seguir midiendo la ventaja en tablas en fichas:** castiga una asimetría del catálogo que no decide la
  partida.

## Consecuencias

- Las dos coaliciones tienen una vía de victoria alcanzable en los dos reglamentos, y el reglamento de la app
  lo explica desde la configuración, con los bandos de cada meta.
- En el Clásico, el reparto de ciudades del final de partida y el tablero cuentan las 22 capitales.
- Cambiar una meta o su umbral es editar los datos del reglamento y volver a medir con la matriz.
- La pasada completa de la medición tarda bastante más, pero sigue fuera de `check`.
- Quedan para después la regla de las naciones fuera de la guerra, el umbral de ataque de la IA y las listas
  propias de ciudades del Avanzado; cada una obliga a volver a medir.
