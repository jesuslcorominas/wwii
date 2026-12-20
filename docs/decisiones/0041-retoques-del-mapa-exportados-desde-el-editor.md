# 0041. Retoques del mapa exportados desde el editor como parche de datos del generador

- **Estado:** Aceptada
- **Fecha:** 2026-12-19

## Contexto

El mapa de `data/maps/` es salida de `tools/mapgen`, que es su fuente
([0012](0012-mapa-generado-desde-geografia-publica.md)). Lo que se retocaba en `:mapeditor` se perdía
al regenerar, salvo que alguien lo copiase a mano a las listas de `europe1939.py` (`HEX_OVERRIDES`,
`CITIES`, `STRAITS`, `EXTRA_RIVER_SIDES`, `REMOVED_RIVER_SIDES`). Copiarlo era lento y propenso a
errores, y el resultado era código, no datos. Hacía falta que un retoque del editor durase al regenerar
y que su diff se pudiera revisar.

## Decisión

- **Fichero de retoques.** El editor exporta las diferencias a un JSON versionado (`formatVersion` 1)
  con el id del mapa al que se aplica y cuatro secciones: hexes (quitados, añadidos y cambiados, estos
  solo con los campos que cambian), ciudades, estrechos y lados de río (quitados y añadidos). Las
  ciudades y los estrechos van aparte de los hexes, y uno que cambia es uno quitado más uno añadido. El
  formato es genérico: no sabe nada de un mapa concreto, y lo mismo vale para el código que lo escribe y
  el que lo aplica.
- **Parche relativo, con errores.** Cada retoque apunta a algo que tiene que existir (o no existir) en
  el mapa generado. Si no encaja, la generación da un error con su coordenada o su id y no escribe el
  mapa. El orden de aplicación es fijo (quitar, añadir hexes, cambiar, añadir ciudades, estrechos y
  ríos), así que quitar algo y volver a ponerlo no es ambiguo.
- **El generador lo aplica al final.** El módulo del mapa declara el fichero (`RETOUCHES`). Se aplica
  después de los ríos y antes de escribir el mapa; luego se repiten las comprobaciones de ciudades y
  aeropuertos, y la marca `discontiguous` se calcula sobre el mapa retocado. El fichero de Europa
  arranca vacío.
- **Base del editor y composición.** El editor compara el borrador con el mapa tal como lo abrió (que
  ya trae los retoques anteriores si se regeneró con ellos) y compone la diferencia con lo que ya tiene
  el fichero. El resultado lleva del mapa sin retocar al borrador. Tras exportar, la base pasa a ser el
  borrador exportado; guardar no la cambia.
- **Lo que no cubre no se exporta.** La lista de territorios y el id y el nombre del mapa se deciden en
  el módulo del mapa. Si el borrador los cambia, el editor no exporta nada y enumera las diferencias.
- **Formato de la herramienta, no del juego.** El modelo y el JSON de los retoques viven en
  `:mapeditor` y en `tools/mapgen`; `core` no cambia.

## Alternativas consideradas

- Estado absoluto por hex (el hex entero o nada): componer sería trivial, pero no detectaría un retoque
  que apunta a un hex o a una ciudad que ya no existe.
- Comparar con el fichero en disco al exportar: si se guarda antes de exportar, no sale ninguna
  diferencia.
- Versionar aparte la salida sin retocar del generador, para usarla de base: duplica un fichero de miles
  de hexes.
- Seguir copiando los retoques a `europe1939.py`: es justo lo que se quería evitar.
- Meter el formato en `core` junto al del mapa: acoplaría el modelo del juego a un flujo de edición.

## Consecuencias

- Retocar en el editor y regenerar no pierde nada, y el diff de los retoques es de datos.
- Las listas de `europe1939.py` siguen valiendo; el fichero de retoques las complementa.
- Límite: si en una sesión se guardan retoques en el mapa sin exportarlos, en otra sesión ya forman
  parte de la base y no salen en el fichero. El editor avisa al guardar y la documentación del mapa lo
  explica.
- Un cambio en el formato del mapa que añada campos a los hexes obliga a añadirlos también a los
  retoques, en el editor y en el generador.
