# mapgen

Generador del mapa de `data/maps/`. Construye el JSON del formato del mapa a partir de Natural Earth
(dominio público) y de los datos de diseño de `europe1939.py`. Es la fuente del mapa
([ADR 0012](../../docs/decisiones/0012-mapa-generado-desde-geografia-publica.md)): un retoque hecho
solo en `:mapeditor` se pierde al regenerar, salvo que se pase a `europe1939.py`.

- Cómo descargar Natural Earth y regenerar el mapa: [docs/mapa-europa-1939.md](../../docs/mapa-europa-1939.md#regenerar).
- El generador comprueba el SHA-256 de cada fichero de Natural Earth antes de usarlo y se para con un
  error (hash esperado y obtenido) si no es el de la versión fijada. Los hashes están en
  `NATURAL_EARTH_SHA256` (`mapgen.py`) y en la tabla del documento del mapa: si cambia la versión,
  hay que cambiar los dos.

## Tests

Solo usan la biblioteca estándar. La CI no ejecuta Python, así que se pasan a mano al tocar el
generador, desde la raíz del repo:

```bash
python3 -I -m unittest discover -s tools/mapgen -p 'test_*.py'
```
