# Generadores de arte

Scripts en Python 3. Regeneran el arte de `../map/` y `../counters/`, los tokens, los artboards y la
copia estática del lienzo, y validan los tokens. Solo `tokens.py` (PyYAML) y `export.py` (Pillow y
Google Chrome) tienen dependencias externas; `validate_tokens.py` las necesita solo con `--design`.

| Script | Qué hace |
|---|---|
| `proj.py` | Proyección Lambert cónica conforme (paralelos 38° y 62°, origen 50° N, 18° E), en km. |
| `map.py` | Mapa de referencia y recortes de escenario: rejilla pointy-top de 110 km, tintes de control, fronteras por lado de hex, ríos, montañas, estrechos y ciudades. También escribe `map-stats.json`. |
| `counters.py` | Las 84 fichas SVG (nación × tipo, y variantes de bando de los neutrales), la hoja `_hoja.svg` y `_estados.svg`. |
| `cvd.py` | Simula deuteranopía, protanopía y tritanopía (Machado 2009) y da L*, ΔE y contraste entre colores. |
| `tokens.py` | Genera `../tokens/tokens.json` (DTCG 2025.10) desde la cabecera de `../DESIGN.md`. Medidas en px con la unidad de Compose en `$extensions` (ver `../tokens/README.md`). Necesita PyYAML. |
| `validate_tokens.py` | Valida `../tokens/tokens.json` contra DTCG 2025.10 (solo biblioteca estándar). Con `--design ../DESIGN.md` exige además que sea lo que genera `tokens.py` (necesita PyYAML). Sus pruebas están en `test_validate_tokens.py`; `requirements-ci.txt` fija PyYAML para la CI. |
| `handoff/` | Genera los artboards del paquete de desarrollo en `../mocks/`: pantallas de menú (`menus.py`), portada del fin de partida (`front.py`, copiada de la que dibuja la app), estados del tablero (`board.py`), componentes (`library.py`), navegación y su Mermaid (`nav.py`), y esqueletos e icono (`system.py`). Piezas comunes en `lib.py`. |
| `export.py` | Exporta el lienzo a `../export/`: un PNG por artboard (paleta de 256 colores), `index.html` y `README.md`. Renderiza con Chrome sin interfaz y `export/shim.js` en lugar del runtime del lienzo. Solo regenera los PNG de los artboards que cambian. |

## Regenerar

Los comandos de esta sección se lanzan desde `tools/`. Desde la raíz del repo funcionan igual con
las rutas completas, por ejemplo:

```bash
python3 docs/diseno/tools/tokens.py docs/diseno/DESIGN.md docs/diseno/tokens/tokens.json
```

```bash
python3 docs/diseno/tools/export.py docs/diseno/mocks docs/diseno/export
```

El mapa necesita Natural Earth 1:50m (dominio público), que no se guarda aquí. Descarga
`ne_50m_land`, `ne_50m_admin_0_countries`, `ne_50m_rivers_lake_centerlines` y `ne_50m_lakes`
en GeoJSON desde el repositorio `nvkelso/natural-earth-vector` (carpeta `geojson/`) a un directorio
temporal, y luego:

```bash
python3 map.py <dir_natural_earth> ../map
```

```bash
python3 counters.py ../counters
```

```bash
python3 cvd.py eje=#2c3137 occ=#3a6fb0 urss=#ea7550 neutral=#ead9a6
```

```bash
python3 tokens.py ../DESIGN.md ../tokens/tokens.json
```

Después de regenerar los tokens, se validan (la CI hace lo mismo en cada PR):

```bash
python3 validate_tokens.py ../tokens/tokens.json --design ../DESIGN.md
```

```bash
python3 -m unittest test_validate_tokens
```

Los artboards del paquete de desarrollo se escriben en el directorio de la variable `DC_OUT`
(desde `handoff/`). `nav.py` recibe además la ruta del Mermaid, que luego se pega en
`../navegacion.md`:

```bash
env DC_OUT=../../mocks python3 menus.py
```

```bash
env DC_OUT=../../mocks python3 nav.py /tmp/navegacion.mmd
```

Los mismos comandos sirven para `front.py`, `board.py`, `library.py` y `system.py`. Después hay que publicar
los ficheros en el lienzo, con `canvas.json` al final, y regenerar la copia estática. Necesita red
para cargar las fuentes; si Chrome no está en la ruta por defecto de macOS, se indica con `CHROME`:

```bash
python3 export.py ../mocks ../export
```

Si cambia el render (el shim, la escala o la cuantización), sube `VERSION` en `export.py` para
regenerarlo todo. Si se sube al lienzo una imagen nueva, se añade su id a `BLOBS`.

## Límites conocidos

- Las fronteras de 1939 se aproximan reasignando países actuales (Austria y Chequia a Alemania,
  Bálticos a la URSS, Magreb a Francia, etc.). Sirven como referencia de estilo, **no** son los datos
  de la issue #4.
- Las montañas son círculos aproximados por cordillera, y las regiones de escenario, recuadros de
  longitud/latitud. El diseño real lo fijarán #4 y #29.
- Las etiquetas de los SVG usan Barlow Condensed; si no está instalada, se muestran con una fuente
  estrecha de reserva.
