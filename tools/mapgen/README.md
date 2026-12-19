# mapgen

Generador del mapa de `data/maps/`. Construye el JSON del formato del mapa a partir de Natural Earth
(dominio público) y de los datos de diseño de `europe1939.py`. Es la fuente del mapa
([ADR 0012](../../docs/decisiones/0012-mapa-generado-desde-geografia-publica.md)): un retoque hecho
solo en `:mapeditor` dura si se exporta como retoque (ver [Retoques](#retoques)).

- Cómo descargar Natural Earth y regenerar el mapa: [docs/mapa-europa-1939.md](../../docs/mapa-europa-1939.md#regenerar).
- `relief.py` escribe el relieve del fondo del tablero en baldosas (`--relief <dir>`): lee el ráster de
  Natural Earth del `.zip`, lo reproyecta al marco de la rejilla y lo trocea. No sabe nada de un mapa
  concreto. Formato: [docs/formato-relieve.md](../../docs/formato-relieve.md). No regeneres las
  baldosas sin necesidad ([ADR 0025](../../docs/decisiones/0025-relieve-en-baldosas-generadas.md)).
- El generador comprueba el SHA-256 de cada fichero de Natural Earth antes de usarlo y se para con un
  error (hash esperado y obtenido) si no es el de la versión fijada. Los hashes están en
  `NATURAL_EARTH_SHA256` y `NATURAL_EARTH_RASTER_SHA256` (`mapgen.py`) y en las tablas del documento
  del mapa: si cambia la versión, hay que cambiar los dos.

## Retoques

`:mapeditor` exporta las diferencias entre el mapa generado y el borrador retocado a un fichero de
retoques JSON. El generador lo aplica al final, después de los ríos y antes de escribir el mapa. El
módulo del mapa declara el fichero en `RETOUCHES`, con una ruta relativa a esta carpeta; sin esa
declaración no se aplica nada. Europa usa `europe-1939.retouches.json`. `retouches.py` aplica los
retoques y no sabe nada de un mapa concreto.

```json
{
  "formatVersion": 1,
  "map": "<id del mapa>",
  "hexes": {
    "removed": [[q, r]],
    "added": [{"q": 0, "r": 0, "terrain": "land", "territory": "<id>", "mountain": true, "airport": true}],
    "changed": [{"q": 0, "r": 0, "territory": "<id>"}]
  },
  "cities": {
    "removed": ["<id de ciudad>"],
    "added": [{"q": 0, "r": 0, "id": "<id>", "name": "<nombre>", "kind": "city"}]
  },
  "straits": {
    "removed": [[q, r]],
    "added": [{"q": 0, "r": 0, "shores": [[q, r], [q, r]]}]
  },
  "rivers": {
    "removed": [{"a": [q, r], "b": [q, r]}],
    "added": [{"a": [q, r], "b": [q, r]}]
  }
}
```

- Un hex añadido lleva su terreno y, si es tierra, el territorio, la montaña y el aeropuerto. Un hex
  cambiado lleva solo los campos que cambian (`terrain`, `territory`, `mountain`, `airport`). Las
  ciudades y los estrechos van en sus secciones, nunca en los hexes. Una ciudad o un estrecho que cambia
  es uno quitado más uno añadido. `kind` es `city`, `territory_capital` o `national_capital`.
- Pasar un hex a agua quita lo que solo tiene la tierra (territorio, montaña, ciudad, aeropuerto);
  pasarlo a tierra quita su estrecho. Los ríos que se quedan sin tierra a un lado se descartan, como en
  la generación.
- **Orden de aplicación:** quitar ríos, ciudades y estrechos; quitar hexes; añadir hexes; cambiar
  hexes; añadir estrechos y ciudades; añadir ríos. Así se puede quitar un hex o una ciudad y volver a
  ponerlos.
- **Errores.** Un retoque que no encaja con el mapa es un error con su coordenada o su id, y el mapa no
  se escribe: un hex quitado o cambiado que no existe, un hex añadido que ya existe, tierra sin
  territorio, una ciudad quitada que no está o una añadida fuera de tierra, sobre otra ciudad o con un id
  repetido, un estrecho quitado que no está o uno añadido fuera del mar o sin dos orillas de tierra
  vecinas, un río quitado que no está o uno añadido que ya está, entre hexes no vecinos o sin tierra a
  los dos lados. Un fichero declarado que falta, que no es JSON, de otro mapa o de otra versión de
  formato para la generación. Después se vuelven a comprobar las ciudades objetivo y que ningún
  aeropuerto comparta hex con una ciudad, y la marca `discontiguous` sale del mapa ya retocado.
- El editor escribe el fichero en forma canónica (indentado de 2, una entrada por línea, hexes por
  `(r, q)`, ciudades por id, ríos por sus extremos y todas las secciones, aunque estén vacías), así
  que su diff se revisa bien.
- **Base del editor.** El editor compara el borrador con el mapa tal como lo abrió y compone el
  resultado con lo que ya tenga el fichero. Si en otra sesión se guarda el mapa con retoques sin
  exportarlos, la base siguiente ya los trae y no saldrán en el fichero. Por eso el editor avisa al
  guardar con cambios sin exportar. El flujo está en
  [docs/mapa-europa-1939.md](../../docs/mapa-europa-1939.md#retoques).

## Tests

Solo usan la biblioteca estándar y no necesitan Natural Earth: los del relieve usan rásteres
sintéticos y las baldosas versionadas. Los de los retoques usan un mapa pequeño inventado
(`testdata/retouches/`: base, borrador retocado y retoques esperados), que también usan los tests de
`:mapeditor`: el editor comprueba que exporta esos retoques y el generador, que al aplicarlos sale el
borrador. La CI no ejecuta Python, así que se pasan a mano al tocar el
generador o las baldosas, desde la raíz del repo:

```bash
python3 -I -m unittest discover -s tools/mapgen -p 'test_*.py'
```
