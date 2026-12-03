# mapgen

Generador del mapa de `data/maps/`. Construye el JSON del formato del mapa a partir de Natural Earth
(dominio público) y de los datos de diseño de `europe1939.py`. Es la fuente del mapa
([ADR 0012](../../docs/decisiones/0012-mapa-generado-desde-geografia-publica.md)): un retoque hecho
solo en `:mapeditor` se pierde al regenerar, salvo que se pase a `europe1939.py`.

- Cómo descargar Natural Earth y regenerar el mapa: [docs/mapa-europa-1939.md](../../docs/mapa-europa-1939.md#regenerar).
- `relief.py` escribe el relieve del fondo del tablero en baldosas (`--relief <dir>`): lee el ráster de
  Natural Earth del `.zip`, lo reproyecta al marco de la rejilla y lo trocea. No sabe nada de un mapa
  concreto. Formato: [docs/formato-relieve.md](../../docs/formato-relieve.md). No regeneres las
  baldosas sin necesidad ([ADR 0025](../../docs/decisiones/0025-relieve-en-baldosas-generadas.md)).
- El generador comprueba el SHA-256 de cada fichero de Natural Earth antes de usarlo y se para con un
  error (hash esperado y obtenido) si no es el de la versión fijada. Los hashes están en
  `NATURAL_EARTH_SHA256` y `NATURAL_EARTH_RASTER_SHA256` (`mapgen.py`) y en las tablas del documento
  del mapa: si cambia la versión, hay que cambiar los dos.

## Tests

Solo usan la biblioteca estándar y no necesitan Natural Earth: los del relieve usan rásteres
sintéticos y las baldosas versionadas. La CI no ejecuta Python, así que se pasan a mano al tocar el
generador o las baldosas, desde la raíz del repo:

```bash
python3 -I -m unittest discover -s tools/mapgen -p 'test_*.py'
```
