# 0018. Alcance de movimiento con un grafo precalculado y una sola regla de paso

- **Estado:** Aceptada
- **Fecha:** 2026-11-29

## Contexto

El movimiento (#10) tiene dos clientes con necesidades distintas. El motor valida una `MoveCounter`
con su ruta. La interfaz (#19) y la IA (#25) quieren, para cada ficha, todos los hexes donde puede
acabar y la ruta a cada uno, y la IA lo pide para todas las fichas de un bando muchas veces por turno.
El objetivo es calcular el alcance de un bando entero en menos de 50 ms en un móvil, con el mapa
real (1939 hexes) y unas 60 fichas por bando.

El coste de un paso depende del reglamento: los ríos suman, la montaña del Avanzado cuesta 2 por hex
y la del Clásico quita un punto una sola vez si la ruta entra en ella. Además, pasar sobre fichas
propias puede costar uno más, y las zonas de control detienen la ficha. Si la validación y el alcance
se escriben por separado, tarde o temprano dirán cosas distintas.

## Decisión

- **Grafo del mapa en arrays.** `MapGraph` da a cada hex un índice denso y guarda en arrays de enteros
  y booleanos sus vecinos, el terreno, la montaña, el río de cada lado y la nación de su territorio. Se
  construye una vez por partida, de forma perezosa, en `GameContext.movementGraph`. No hay caché global
  por id de mapa.
- **Vista del tablero por consulta.** `MovementBoard` resume el estado una vez por consulta: qué bandos
  tienen fichas en cada hex (y si son de superficie) y, por nación, sus zonas de control enemigas y los
  territorios que puede pisar. `reachableForSide` la comparte entre todas las fichas del bando.
- **Una sola regla de paso.** `MovementBoard.stepCost`, `stopsIn` y `endIssue` son las únicas
  funciones que deciden si un paso o un final son legales y cuánto cuestan. La búsqueda de alcance y
  la validación de una ruta las usan las dos. Un test recorre todas las rutas simples de hasta 5 hexes
  y comprueba que el motor acepta exactamente los destinos del alcance, con el mismo coste mínimo.
- **Dijkstra con cola por cubos sobre (hex, penalización usada).** Los costes son enteros pequeños y
  acotados por el factor de movimiento, así que los estados salen en orden de coste sin montículo. El
  bit de estado modela la montaña del Clásico: una ruta que ya entró en montaña tiene un punto menos
  disponible. Se expande sin salir de un hex con zona de control enemiga, salvo el de partida.
- **Rutas a petición.** El alcance guarda, por hex final, el estado ganador y los predecesores de los
  estados visitados. `pathTo` reconstruye la ruta solo cuando se pide.
- **Guerra tras una interfaz.** Quién es enemigo, qué territorio se puede pisar y qué pasa al pisarlo
  se consultan a `Belligerence`, sin depender de cómo se implemente la diplomacia. Si el paso por un
  territorio cuenta como entrada es una sola función, `countsAsEntry`: las aéreas solo entran en el
  territorio donde acaban (decisión D25 del usuario).

## Medición

`Europe1939MovementTest.reachOfAWholeSideIsFastEnoughForAPhone`, en JVM y con el mapa real. Coloca
todas las fichas del catálogo, una por hex: 61 del Eje, 28 de los Aliados occidentales y 34 de la URSS
(de 152). Mide la mediana de 51 ejecuciones tras 50 de calentamiento. En un Mac M-series, con
cualquiera de los dos presets, el alcance de un bando tarda entre 0,4 y 1,4 ms. El test exige menos de
20 ms en JVM, con margen para los 50 ms de un móvil lento.

## Alternativas consideradas

- **A\* hacia un destino:** la interfaz y la IA quieren todo el alcance, no una ruta. Una búsqueda por
  destino repetiría trabajo.
- **Dijkstra sobre mapas de `HexCoord`:** es más simple, pero cada paso reserva memoria y hace
  búsquedas en tablas hash.
- **Guardar las zonas de control en el estado:** quedarían desfasadas tras cada acción y harían más
  grande el JSON. Se derivan en cada consulta, que es barato.
- **Caché global del grafo por id de mapa:** sería estado mutable compartido entre partidas y
  plataformas. Guardarlo en el contexto basta, porque el contexto vive toda la partida.

## Consecuencias

- Cualquier regla nueva de paso (transporte en #13, suministro) se añade en `MovementBoard` y vale a la
  vez para el alcance y para la validación.
- El alcance no mira la fase: la IA puede planificar en cualquier momento. La validación sí exige la
  fase de movimiento.
- Si un reglamento futuro necesitara un coste que dependa de más historia de la ruta que la montaña del
  Clásico, el estado de búsqueda tendría que crecer.
