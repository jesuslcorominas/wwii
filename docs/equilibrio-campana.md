# Equilibrio de la campaña 1939-1945

Este documento recoge cómo se mide el equilibrio de la campaña de 18 turnos
(`data/setup/europe-1939.json`) con los dos reglamentos, los resultados y los ajustes hechos. El criterio
de las cifras de la tabla de refuerzos está en [Diseño de la tabla de refuerzos](diseno-refuerzos.md); el
de los escenarios cortos, en [Escenarios](escenarios.md). La decisión sobre las metas de victoria está en
la [ADR 0043](decisiones/0043-victoria-por-coalicion-y-medicion-con-matriz-de-ia.md).

## En resumen

Con 300 semillas por reglamento y tres combinaciones de niveles de IA, la campaña cumple todos los
criterios (cifras con la regla de las [naciones fuera de la guerra](#naciones-fuera-de-la-guerra)):

1. **Avanzado:** cada coalición tiene su meta de ciudades objetivo al acabar (los Aliados conservar 20 de
   las 36, el Eje llegar a 11). Con IA Normal, 41 % Eje, 43 % Aliados y 16 % tablas. Antes, el Eje no
   ganaba nunca y más de la mitad de las partidas acababa en tablas.
2. **Clásico:** gana la coalición que al acabar controla 9 de las 22 capitales nacionales. Con IA Normal,
   40 % Eje, 44 % Aliados y 16 % tablas. Antes, casi nueve de cada diez partidas acababan en tablas.
3. **Estable con otros niveles:** con el Eje o los Aliados en Difícil, ningún bando pasa del 58 % y las
   tablas no pasan del 21 %.

## Método

- Partidas completas de la IA contra sí misma. Las semillas fijan los dados: el informe es reproducible.
- Herramienta: `./gradlew :core:scenarioBalance` juega la campaña y los escenarios de `data/setup/`. Para
  trabajar solo con la campaña: `-PbalanceScenario=europe-1939`; para otro número de partidas:
  `-PbalanceSeeds=N`. El informe sale en `core/build/reports/scenario-balance.md`. No forma parte de
  `check`: la pasada completa tarda unos tres minutos.
- **Campaña:** semillas 1 a 300 por reglamento y tres combinaciones de niveles: Normal contra Normal, Eje
  en Difícil (el resto Normal) y Aliados en Difícil (Occidentales y URSS en Difícil, Eje Normal). Con 300
  semillas, una proporción del 40 % tiene un error típico de unos 3 puntos (con 100, de casi 5). Dos IA igual de prudentes tienden a empatar, así que una sola combinación no
  basta.
- **Escenarios:** semillas 1 a 100, IA Normal en todos los bandos, con los criterios de
  [Escenarios](escenarios.md).
- Criterios de la campaña, en **cada** combinación:
  1. ningún bando gana más del 65 % de las partidas (las tablas no son victoria);
  2. ninguna partida se queda sin terminar;
  3. Avanzado: tablas como mucho el 25 %, y con Normal contra Normal cada coalición gana entre el 30 y el
     55 %;
  4. Clásico: cada coalición gana al menos el 20 % y las tablas no pasan del 45 %;
  5. las tablas no esconden una coalición muy por delante: si pasan del 30 % de las partidas, la coalición
     con más ciudades objetivo al acabar tiene de media menos de 1,5 veces las de la otra.
- El informe da además los motivos de victoria y de tablas, el turno de fin, las fichas en juego y las
  ciudades de cada coalición al final, y sobre qué ciudades se cuenta el reparto: en el Clásico, las 22
  capitales nacionales; en el Avanzado, sus 36 ciudades objetivo.

### Por qué la ventaja en tablas se mide en ciudades

La medida anterior, en fichas en juego, daba por buena la simetría en fichas. El catálogo no es simétrico
(80 fichas aliadas frente a 61 del Eje) y en el Avanzado los Aliados acaban con unas 1,6 veces las fichas
del Eje en todas las partidas, no solo en las tablas: la medida castigaba el catálogo, no el resultado. Las
ciudades objetivo son lo que decide la partida. Con metas distintas por coalición (20 frente a 11), el
cociente de ciudades del Avanzado también es alto (1,9x en sus tablas), por eso solo se exige cuando las
tablas son muchas: con pocas, la media es ruido y la partida ya se decide casi siempre.

## Resultado

Victorias del Eje / de los Occidentales con la URSS / tablas, 300 partidas por fila. «Antes» son las
condiciones de victoria anteriores (Avanzado: 20 de 36 para cualquier coalición; Clásico: sin victoria
por ciudades), medidas con la misma herramienta y las mismas semillas.

| Reglamento | IA | Antes | Después | Sin terminar |
|---|---|---|---|---|
| Clásico | Normal contra Normal | 4 / 8 / **88 %** | 47 / 39 / 13 % | 0 |
| Clásico | Eje Difícil | 2 / 6 / **92 %** | 46 / 37 / 17 % | 0 |
| Clásico | Aliados Difíciles | 8 / 9 / **83 %** | 37 / 46 / 17 % | 0 |
| Avanzado | Normal contra Normal | **0** / 42 / 58 % | 45 / 42 / 13 % | 0 |
| Avanzado | Eje Difícil | **0** / 33 / 67 % | 49 / 33 / 17 % | 0 |
| Avanzado | Aliados Difíciles | **0** / 54 / 46 % | 34 / 54 / 12 % | 0 |

- La IA juega igual con las dos versiones: las medias de fichas en juego al final son idénticas en cada
  combinación.
  Solo cambia quién gana al acabar: en el Avanzado, las tablas con el Eje por encima de 11 objetivos pasan
  a ser victorias del Eje; en el Clásico, las tablas pasan a decidirse por las capitales.
- Casi todas las victorias llegan al acabar el turno 18 por las metas de ciudades. El resto son por
  proporción de fuerzas y, en el Avanzado, alguna por las ciudades clave.
- Ventaja media en las tablas, en ciudades objetivo: 1,00x en el Clásico (con 9 capitales, una partida en
  tablas acaba con las dos coaliciones a 8); 1,90x en el Avanzado, con
  tablas entre el 12 y el 17 %, por debajo del corte del 30 %.
- Los escenarios cortos no cambian: tienen sus propias condiciones de ciudades, que sustituyen a las del
  reglamento.

### Umbral del Clásico: 9 capitales y no 10

La primera medición, con 10 de las 22 capitales, daba 32 / 27 / 40 % con IA Normal, pero con el Eje en
Difícil los Aliados se quedaban en el 19 % y las tablas en el 54 %, fuera de los criterios. Con 9, las tres
combinaciones cumplen con margen. No hay empates por victoria simultánea: de las 22 capitales, 6 son de
neutrales, y en ninguna partida medida llegan las dos coaliciones a 9 a la vez.

## Ajuste de los refuerzos

Antes de las metas de ciudades, un primer ajuste de los datos: los cuatro últimos refuerzos alemanes (1 T en
el turno 12, 1 A en el 13, 1 T en el 14 y 1 T en el 15) llegan en los turnos 8 a 11. Con las condiciones de
victoria anteriores y 200 semillas, el Avanzado pasaba de 0 / 43 / 57 % a 0 / 42 / 59 % y el Clásico se
quedaba en 4 / 9 / 88 %: la tabla de refuerzos no era el cuello de botella.

Otras pruebas, descartadas entonces (200 semillas, ventaja en tablas medida en fichas, Clásico / Avanzado):

| Cambio sobre el ajuste elegido | Clásico | Avanzado | Por qué se descarta |
|---|---|---|---|
| Ninguno (el ajuste elegido) | 1,53x | 1,52x | — |
| Refuerzos soviéticos de los turnos 6 y 7, un turno más tarde (con 100 semillas) | 1,53x | 1,51x | El Eje gana muchas partidas del Clásico por proporción de fuerzas en los turnos 6 y 7 |
| 2 fichas terrestres alemanas del turno 2 al despliegue inicial | 1,56x | 1,51x | Partidas más decididas en los dos sentidos; peor el Clásico |
| Primeras llegadas de EEUU un turno más tarde | 1,45x | 1,54x | Mejora el Clásico y empeora el Avanzado |
| Refuerzos terrestres británicos un turno más tarde | 1,49x | 1,56x | Empeora el Avanzado |

## Naciones fuera de la guerra

Una nación que aún no está en guerra (la URSS antes de su entrada) solo se mueve por su propio territorio y
por el mar, y solo coloca refuerzos en su territorio (ver [Reglamento](reglamento.md)). Antes podía meter
fichas en territorio aliado, como Polonia, donde nadie podía atacarlas porque no estaba en guerra, y el Eje
no podía tomar Varsovia en los primeros turnos. Es una corrección de reglas, no un ajuste de equilibrio.

Campaña, 300 semillas por reglamento, con las metas de ciudades de la
[ADR 0043](decisiones/0043-victoria-por-coalicion-y-medicion-con-matriz-de-ia.md). Victorias del Eje / de
los Occidentales con la URSS / tablas, sin la regla y con ella:

| Reglamento | IA | Sin la regla | Con la regla |
|---|---|---|---|
| Clásico | Normal contra Normal | 47 / 39 / 13 % | 40 / 44 / 16 % |
| Clásico | Eje Difícil | 46 / 37 / 17 % | 40 / 39 / 21 % |
| Clásico | Aliados Difíciles | 37 / 46 / 17 % | 24 / 57 / 19 % |
| Avanzado | Normal contra Normal | 45 / 42 / 13 % | 41 / 43 / 16 % |
| Avanzado | Eje Difícil | 49 / 33 / 17 % | 44 / 41 / 15 % |
| Avanzado | Aliados Difíciles | 34 / 54 / 12 % | 30 / 58 / 12 % |

- La regla quita al Eje entre 4 y 13 puntos, que pasan a los Aliados y a las tablas.
- Todas las combinaciones siguen dentro de los criterios sin cambiar las metas (Avanzado 20 y 11, Clásico
  9). El margen más corto es el del Eje en el Clásico con los Aliados en Difícil (24 %, mínimo 20 %).
- Los escenarios cortos no tienen naciones fuera de la guerra y dan exactamente los mismos resultados.

## Pendiente

- **Umbral de ataque de la IA.** En el Clásico, quien pierde un combate lo pierde todo, y la IA decide el
  ataque con la misma probabilidad mínima que en el Avanzado. Con una IA más agresiva en un bando, el
  reparto se mueve mucho; un jugador humano agresivo verá otra cosa que estas cifras.
- **Listas propias de ciudades del Avanzado.** Las 36 ciudades objetivo incluyen siete de naciones neutrales;
  cambiar la lista obliga a recalibrar los umbrales de 20 y 11.
