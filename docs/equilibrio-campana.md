# Equilibrio de la campaña 1939-1945

Este documento recoge cómo se mide el equilibrio de la campaña de 18 turnos
(`data/setup/europe-1939.json`) con los dos reglamentos, el resultado antes y después del ajuste y lo
que queda fuera del alcance de los datos de despliegue y refuerzos. El criterio de las cifras de la
tabla está en [Diseño de la tabla de refuerzos](diseno-refuerzos.md); el de los escenarios cortos, en
[Escenarios](escenarios.md).

## En resumen

Con 100 semillas por reglamento, la campaña cumple los umbrales de la herramienta, pero **todavía no
está equilibrada**:

1. **Avanzado: el Eje no gana ninguna partida.** Los Aliados ganan el 45 % por ciudades objetivo y el
   resto son tablas.
2. **Clásico: el 89 % de las partidas acaba en tablas** por fin de campaña.
3. **La ventaja en las tablas queda en el límite:** con 200 semillas, 1,53x en el Clásico y 1,52x en el
   Avanzado, por encima de 1,5x.

Los dos primeros dependen de las reglas de victoria. El tercero, en el Avanzado, del catálogo; en el
Clásico, de lo dispersas que salen las partidas. Ninguno se resuelve con el despliegue ni la tabla de
refuerzos (ver [lo que los datos no resuelven](#lo-que-los-datos-de-despliegue-y-refuerzos-no-resuelven)).

## Método

- Partidas completas de la IA contra sí misma, nivel normal en todos los bandos, semillas 1 a 100 por
  reglamento. Las semillas fijan los dados: el informe es reproducible.
- Herramienta: `./gradlew :core:scenarioBalance` juega la campaña y los escenarios de `data/setup/`.
  Para trabajar solo con la campaña: `-PbalanceScenario=europe-1939`; para otro número de partidas:
  `-PbalanceSeeds=N`. El informe sale en `core/build/reports/scenario-balance.md`. No forma parte de
  `check`: 200 partidas de campaña tardan alrededor de medio minuto.
- Criterio, por reglamento:
  1. ningún bando gana más del 65 % de las partidas (las tablas no son victoria);
  2. ninguna partida se queda sin terminar;
  3. las tablas no esconden un bando muy por delante: en ellas, la coalición con más fichas en juego
     tiene de media menos de 1,5 veces las de la otra.
- El informe da además los motivos de victoria y de tablas, el turno de fin, las fichas en juego y las
  ciudades objetivo de cada coalición al final, y cuántas tablas acaba por delante cada una.

## Resultado

### Antes y después (100 semillas por reglamento)

| Reglamento | | Eje | Occidentales + URSS | **Tablas (motivo)** | Sin terminar | Ventaja en tablas | Por delante en tablas (Eje / Aliados) |
|---|---|---|---|---|---|---|---|
| Clásico | antes | 3 % | 6 % | **91 % (fin de campaña)** | 0 | 1,49x | 30 / 55 |
| Clásico | después | 3 % | 8 % | **89 % (fin de campaña)** | 0 | 1,43x | 35 / 48 |
| Avanzado | antes | 0 % | 40 % | **60 % (fin de campaña)** | 0 | 1,59x | 2 / 58 |
| Avanzado | después | 0 % | 45 % | **55 % (fin de campaña)** | 0 | 1,45x | 2 / 53 |

Las victorias del Clásico son todas por proporción de fuerzas. Las del Avanzado son casi todas por
ciudades al final de la campaña (43 de 45 después del ajuste) y el resto por proporción de fuerzas.

### Con 200 semillas

Con el doble de partidas, la ventaja en tablas queda justo en el límite:

| Reglamento | | Eje | Occidentales + URSS | Tablas | Ventaja en tablas |
|---|---|---|---|---|---|
| Clásico | antes | 4 % | 9 % | 88 % | 1,53x |
| Clásico | después | 4 % | 9 % | 88 % | 1,53x |
| Avanzado | antes | 0 % | 43 % | 57 % | 1,59x |
| Avanzado | después | 0 % | 42 % | 59 % | 1,52x |

El ajuste mejora con claridad el Avanzado. En el Clásico el cambio queda dentro del ruido: las tablas
se reparten entre las dos coaliciones y su ventaja media depende más del azar de cada partida que de la
tabla de refuerzos.

## Ajuste

Los cuatro últimos refuerzos alemanes (1 T en el turno 12, 1 A en el 13, 1 T en el 14 y 1 T en el 15)
llegan en los turnos 8 a 11. Nada más cambia.

Otras pruebas, descartadas (200 semillas, ventaja en tablas Clásico / Avanzado):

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

Campaña, 300 semillas por reglamento, IA normal en todos los bandos:

| Reglamento | | Eje | Occidentales + URSS | Tablas | Ventaja en tablas | Por delante en tablas (Eje / Aliados) |
|---|---|---|---|---|---|---|
| Clásico | antes | 4 % | 8 % | 88 % | 1,53x | 97 / 156 |
| Clásico | después | 0 % | 9 % | 91 % | 1,50x | 54 / 211 |
| Avanzado | antes | 0 % | 42 % | 58 % | 1,51x | 4 / 168 |
| Avanzado | después | 0 % | 43 % | 57 % | 1,55x | 3 / 169 |

En el Clásico desaparecen las victorias tempranas del Eje por proporción de fuerzas (antes, una docena de
partidas acababan entre los turnos 5 y 7) y las tablas pasan a ir más por delante de los Aliados. En el
Avanzado el cambio queda dentro del ruido. Los escenarios cortos no tienen naciones fuera de la guerra y
dan exactamente los mismos resultados.

## Lo que los datos de despliegue y refuerzos no resuelven

- **Clásico: casi todo acaba en tablas.** El reglamento no tiene victoria por ciudades: solo deciden la
  rendición, la aniquilación y la proporción de fuerzas 3:1, y tras el turno 18 la partida queda en
  tablas. Con la IA actual, nueve de cada diez campañas llegan al final sin vencedor. Es una cuestión de
  diseño del reglamento (cómo se gana una campaña del Clásico), no de la tabla de refuerzos.
- **Avanzado: el Eje no gana nunca.** Las victorias son de los Aliados por mayoría de ciudades
  objetivo al final: empiezan con 20 de las 36 y al Eje le cuesta quitarles las suficientes. Equilibrar
  eso pide revisar los objetivos del reglamento (reparto, peso o umbral), no el despliegue.
- **Avanzado: el techo del catálogo.** El catálogo da 61 fichas al Eje y 80 a los Aliados (1,31x). Al
  final de la campaña del Avanzado quedan, de media, 31,7 frente a 51,0, y en las tablas van por delante
  los Aliados casi siempre (53 de 55). Las fichas solo se pueden mover en el tiempo, y moverlas cambia
  poco cuántas siguen en juego al final, así que la ventaja media en las tablas no baja con margen de
  1,5x. Para tener margen, el cambio que se propondría es de catálogo: unas 4 fichas terrestres más para
  Alemania (de 30 a 34, repartidas en 1942-1943) o, a la inversa, 2-3 terrestres menos para EEUU. La
  proporción del catálogo bajaría a 1,23x-1,28x; cuánto baja la del final de partida hay que medirlo con
  esta misma herramienta. Cualquiera de los dos cambia la escala relativa de
  [Diseño de la tabla de refuerzos](diseno-refuerzos.md) y queda pendiente de decisión.
- **Clásico: la ventaja viene de la dispersión.** Al final, las medias están cerca (22,2 fichas del Eje
  frente a 24,6) y las tablas se reparten: va por delante el Eje en 35 y los Aliados en 48. La ventaja
  media sale de lo dispersas que son las partidas, no de un techo del catálogo. La propuesta de catálogo
  apunta al Avanzado; en el Clásico su efecto es incierto y podría inclinar la balanza hacia el Eje.
