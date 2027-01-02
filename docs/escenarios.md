# Escenarios

Partidas cortas, de 4 a 6 turnos, sobre una parte del mapa y con algunas de las naciones. Cada escenario
es un fichero de `data/setup/` en el formato del setup (ver
[Despliegue, refuerzos y escenarios](formato-despliegue.md#escenario)): la app los ofrece en «Nueva
partida» junto a la campaña, sin nada escrito en el código. Este documento recoge el diseño de cada uno,
cómo se comprueba su equilibrio y el resultado de la última medición.

Los turnos conservan la numeración de la campaña: turnos de cuatro meses desde septiembre de 1939.

## Criterios comunes

- **Desde la historia.** La región, las fuerzas y los refuerzos salen de la situación histórica de cada
  momento, ajustados después con las pruebas de equilibrio y siempre dentro de las fichas del catálogo.
- **Todos en guerra desde el primer turno.** Cada nación que participa lo declara en `nationStatus`.
- **Ciudades clave que mezclan los dos bandos.** La lista de `hold_all` incluye ciudades de los dos
  bandos, así que nadie la cumple al empezar: gana de inmediato quien toma las del rival sin perder las
  suyas.
- **Mayoría al final con lista impar.** La lista de `hold_at_least_at_end` es impar y su mínimo es la mitad
  más una. Al cerrar el último turno, uno de los dos bandos la cumple, así que no hay empate salvo victoria
  simultánea.
- **Contexto histórico** en `description`, que «Nueva partida» enseña con el setup elegido.

## Francia 1940

| | |
|---|---|
| Fichero | `data/setup/francia-1940.json` |
| Turnos | 3 a 6 (mayo de 1940 a agosto de 1941) |
| Región | Alemania, Países Bajos, Bélgica, Francia y Reino Unido |
| Bandos | Eje (Alemania) contra Aliados occidentales (Francia, Reino Unido, Países Bajos y Bélgica) |
| Ciudades clave | París y Berlín |
| Mayoría | 9 de 17: las del frente francés, belga y neerlandés y las alemanas del Rin y del norte |

En mayo de 1940 Alemania ataca a la vez los Países Bajos, Bélgica y Francia. El Eje empieza con la
iniciativa y más fichas, y tiene que tomar al menos tres ciudades aliadas de la lista sin perder las
suyas; los Aliados ganan si aguantan. El Reino Unido entra en la región: su flota y su aviación pesan, y
una invasión de las islas es posible pero cara.

## Barbarroja 1941

| | |
|---|---|
| Fichero | `data/setup/barbarroja-1941.json` |
| Turnos | 6 a 10 (mayo de 1941 a diciembre de 1942) |
| Región | Polonia, la Unión Soviética, los Países Bálticos, Rumanía y Finlandia |
| Bandos | Eje (Alemania, Rumanía y Finlandia) contra la URSS |
| Estado inicial | Todas las ciudades de Polonia son alemanas; Chisinau y Cernauti (Besarabia), soviéticas |
| Ciudades clave | Moscú, Leningrado, Varsovia y Cracovia |
| Mayoría | 8 de 15: las grandes ciudades soviéticas del avance más Varsovia y Cracovia |

En junio de 1941 Alemania invade la Unión Soviética con Rumanía y Finlandia a su lado. El grueso alemán
despliega en la Polonia ocupada, que con todas sus ciudades en manos alemanas cuenta como territorio
conquistado: ahí despliega y recibe refuerzos el Eje. Es una simplificación: en junio de 1941 el este de
Polonia era soviético, pero el mapa no parte un territorio, y dar toda Polonia a Alemania deja al Eje un
sitio donde desplegar y recibir refuerzos. Alemania no está en la región, así que la partida no se decide
en Berlín. La URSS empieza con menos fichas en la frontera y recibe más refuerzos en los turnos 7, 8 y 10
(en el 9, los mismos que Alemania) y más en total: 10 terrestres y 1 aérea frente a 5 terrestres. El Eje
tiene que tomar seis de las ciudades soviéticas de la lista. Las ciudades clave son dos de cada bando: el
Eje gana de inmediato con Moscú y Leningrado si conserva Varsovia y Cracovia, y la URSS, al revés. Como
cada ciudad tiene un solo dueño, los dos bandos no pueden cumplirlas a la vez, y la mayoría (lista impar
de 15, mínimo 8) siempre da un ganador al final: no hay empate posible.

## Norte de África 1941-1942

| | |
|---|---|
| Fichero | `data/setup/norte-africa-1941.json` |
| Turnos | 5 a 10 (enero de 1941 a diciembre de 1942) |
| Región | Libia y Egipto |
| Bandos | Eje (Italia y Alemania) contra Aliados occidentales (Reino Unido) |
| Ciudades clave | Trípoli y Suez |
| Mayoría | 5 de 9: la costa libia desde Sirte y las ciudades de Egipto |

En enero de 1941 Italia ha perdido terreno en Libia y Alemania envía un cuerpo expedicionario, que llega
como refuerzo en el primer turno. Italia despliega en Libia; el Reino Unido, en Egipto, y recibe la mayor
parte de sus refuerzos a partir del segundo turno. El Eje tiene que tomar una ciudad egipcia y conservar
las libias. Malta y Túnez quedan fuera: Malta sería una bolsa de mar aislada del resto de la zona y
Túnez obligaría a activar Francia.

## Equilibrio

La tarea `scenarioBalance` juega cada escenario con la IA en todos los bandos (nivel normal), con las
semillas 1 a 300 y los dos reglamentos, y falla si un bando gana más del 65 % de las partidas de un
escenario con un reglamento o si alguna partida no termina:

```bash
./gradlew :core:scenarioBalance
```

Tarda menos de un minuto por escenario y no forma parte de `check`. El informe queda en
`core/build/reports/scenario-balance.md`. Con `-PbalanceSeeds=<n>` juega menos semillas y con
`-PbalanceScenario=<id>` solo un escenario, para iterar sobre uno. Los tests rápidos de `check` validan
cada escenario y juegan una partida de cada uno con cada reglamento.

### Última medición

IA normal, semillas 1 a 300, con la IA que en el Clásico ataca según el intercambio esperado
([ADR 0044](decisiones/0044-la-ia-decide-el-ataque-segun-el-sistema-de-combate.md)).

| Escenario | Reglamento | Eje | Aliados / URSS | Sin terminar | Turno final medio |
|---|---|---|---|---|---|
| Francia 1940 | Clásico | 43 % | 57 % | 0 | 5,9 |
| Francia 1940 | Avanzado | 48 % | 52 % | 0 | 6,0 |
| Barbarroja 1941 | Clásico | 58 % | 42 % | 0 | 9,7 |
| Barbarroja 1941 | Avanzado | 44 % | 56 % | 0 | 9,9 |
| Norte de África | Clásico | 63 % | 37 % | 0 | 8,6 |
| Norte de África | Avanzado | 49 % | 51 % | 0 | 9,5 |

No hay empates y todas las partidas terminan. Las de Francia 1940 llegan casi siempre al último
turno. En el Clásico, el Eje consigue 100 de sus 130 victorias por superioridad de fuerzas, 39 de ellas antes
del último turno.

El caso con menos margen es Norte de África en el Clásico (63 %). Un cambio de datos o de IA puede hacerlo
fallar: hay que volver a medirlo.

### Ajustes

Las fuerzas de partida dejaban a un bando por encima del 80 % en los tres escenarios. Los ajustes:

- **Francia 1940.** Alemania pasa de 12 a 15 fichas terrestres, con un refuerzo menos en el turno 4; la
  flota y la aviación británicas en las islas crecen, y en la mayoría Metz se cambia por Dijon y entran
  Bremen y Hannover. La última ficha alemana baja a los Aliados del 65 al 57 % en el Clásico y del 67 al 52 %
  en el Avanzado.
- **Barbarroja 1941.** Alemania sale de la región y despliega en Polonia (17 terrestres y 5 aéreas): con
  Berlín en juego, la URSS ganaba tomándolo. La URSS empieza con 12 terrestres en lugar de 14, y las
  ciudades clave pasan a Moscú, Leningrado, Varsovia y Cracovia.
- **Norte de África.** Italia despliega 7 terrestres en Libia; el Reino Unido, 4 terrestres con una naval y
  una aérea en Egipto, y recibe dos terrestres en el turno 6 y una de cada tipo en el turno 8.

**Partidas guardadas.** La ficha que Alemania gana al empezar en Francia 1940 cambia qué ficha llega en cada
refuerzo, y ese calendario se calcula con los datos actuales
([ADR 0023](decisiones/0023-refuerzos-con-calendario-derivado.md)). Una partida de este escenario
guardada antes del cambio carga si aún no ha colocado los refuerzos alemanes del turno 4. Si ya los colocó, no
se puede cargar: la app lo avisa y hay que empezarla de nuevo. Las de los demás escenarios y la campaña no
cambian.

Lo normal es que decida la mayoría de ciudades al final. Donde más pesa la superioridad de
fuerzas es en el Clásico: 136 de las 300 partidas en Norte de África, donde la IA rara vez toma una ciudad
defendida, 100 en Francia y 76 en Barbarroja. En Norte de África una misma ficha mueve los dos
reglamentos en direcciones distintas, y los ajustes buscan el punto en que los dos quedan dentro del
umbral.
