# Relieve del tablero: formato de las baldosas

El fondo del tablero es un relieve sombreado con tintes de altitud, troceado en baldosas PNG a varios
niveles de zoom para que la interfaz cargue solo las que se ven. Encaja exactamente con la rejilla
del mapa: sale de la misma proyección y del mismo marco en km. Encima, la interfaz dibuja las capas
vectoriales del juego. Lo genera `tools/mapgen` (cómo, en
[el documento del mapa](mapa-europa-1939.md#relieve)), y las decisiones están en
[0025. Relieve del tablero en baldosas generadas](decisiones/0025-relieve-en-baldosas-generadas.md).

## Dónde está

```
ui/src/commonMain/composeResources/files/relief/<mapa>/
├── manifest.json
├── 0/<x>_<y>.png
├── 1/<x>_<y>.png
└── 2/<x>_<y>.png
```

`<mapa>` es el `id` del mapa (`europe-1939`). Son recursos de Compose de `:ui`: cada baldosa se lee
por separado con `Res.readBytes("files/relief/<mapa>/<z>/<x>_<y>.png")`, en todas las plataformas, y
en la web se descarga solo cuando se pide. Empieza siempre por `manifest.json`.

## `manifest.json`

```json
{
  "formatVersion": 1,
  "map": "europe-1939",
  "source": {
    "name": "Natural Earth HYP_HR_SR_W",
    "title": "Cross Blended Hypso with Shaded Relief and Water (1:10m, large size)",
    "version": "2.0.0",
    "sha256": "…",
    "license": "public domain",
    "credit": "Made with Natural Earth. Free vector and raster map data @ naturalearthdata.com."
  },
  "tileSize": 256,
  "tileFormat": "png",
  "tilePath": "{z}/{x}_{y}.png",
  "frameKm": { "xMin": -2460.0, "yMax": 2420.0, "width": 4675.0, "height": 4699.6312 },
  "levels": [
    {
      "z": 0, "hexWidth": 16, "hexHeight": 18.4752, "originX": 8.0, "originY": 9.2376,
      "kmPerPixel": 6.875, "width": 680, "height": 684, "columns": 3, "rows": 3
    }
  ],
  "tiles": { "0/0_0.png": "<sha-256 de los píxeles>" }
}
```

| Campo | Qué es |
|---|---|
| `formatVersion` | Versión de este formato. Hoy, 1. |
| `map` | `id` del mapa al que corresponde el relieve. |
| `source` | De dónde sale la imagen: nombre, título, versión, SHA-256 del fichero, licencia y crédito. La pantalla de créditos lee de aquí. |
| `tileSize` | Lado de una baldosa en píxeles. |
| `tileFormat`, `tilePath` | Formato y ruta de cada baldosa respecto a la carpeta del manifiesto. |
| `frameKm` | Marco de la imagen en km de la proyección del mapa: esquina superior izquierda (`xMin`, `yMax`), ancho y alto. La interfaz no lo necesita; sirve para herramientas y tests. |
| `levels` | Un nivel por zoom, del más lejano al más cercano. Cada uno dobla el anterior. |
| `levels[].hexWidth`, `hexHeight` | Ancho (de lado plano a lado plano) y alto (de punta a punta) de un hex, en píxeles del nivel. |
| `levels[].originX`, `originY` | Centro del hex axial (0, 0), en píxeles del nivel. |
| `levels[].kmPerPixel` | Escala del nivel. |
| `levels[].width`, `height` | Tamaño de la imagen completa del nivel, en píxeles. |
| `levels[].columns`, `rows` | Baldosas por fila y por columna. |
| `tiles` | Cada baldosa con el SHA-256 de su tamaño y sus píxeles. El generador lo usa para no reescribir las que no cambian. |

## Baldosas

- PNG RGB de 8 bits, sin transparencia ni metadatos: solo los bloques `IHDR`, `IDAT` e `IEND`.
- La baldosa `(x, y)` del nivel `z` cubre los píxeles `[x · tileSize, (x + 1) · tileSize)` de ancho y
  `[y · tileSize, (y + 1) · tileSize)` de alto de la imagen del nivel. La de la última columna y la de
  la última fila están recortadas: miden lo que quede de imagen, no `tileSize`.
- El píxel (0, 0) es la esquina superior izquierda del marco del mapa: el lado izquierdo de la primera
  columna de hexes y la punta superior de la primera fila.

## Poner la rejilla encima

Los hexes son de punta arriba y las coordenadas son axiales (`q`, `r`), como en el
[formato del mapa](formato-mapa.md). Con los datos de un nivel, el centro del hex `(q, r)` en
píxeles de ese nivel es:

```
x = originX + hexWidth · (q + r / 2)
y = originY + r · 0.75 · hexHeight
```

Para mostrar el tablero a una escala de `s` píxeles de pantalla por hex, usa el nivel más pequeño
con `hexWidth ≥ s` y escálalo por `s / hexWidth`; si ninguno llega, el último, ampliado. Las
baldosas que caen en la vista se calculan con `width`, `height` y `tileSize`.

## Qué no lleva

- **Ninguna frontera ni nombre.** El relieve es solo geografía física. Las fronteras de 1939, la
  costa por hex, los ríos del juego, las ciudades y las fichas son capas vectoriales que la interfaz
  dibuja encima desde los datos del mapa.
- **Ríos ni lagos.** La imagen de origen no los trae; los del juego van por los lados de hex. Pese
  al «Water» del título, el ráster no pinta los lagos interiores: Ladoga, Onega, Vänern, Peipus,
  Balaton o Lemán salen con color de tierra. Si el mapa tiene hexes de lago, la interfaz los pinta
  encima desde los datos del mapa, como el resto de capas.
- **Marcos que crucen el antimeridiano.** El generador lee una ventana continua de longitudes del
  ráster. Un marco que cruce ±180° (o que contenga un polo en su interior) se rechaza con un error;
  uno que solo llegue a ±180° sin cruzarlo vale. Un polo en una esquina o en un borde del marco solo
  cuenta para la latitud (en el polo la longitud no significa nada): el rango de longitudes sale del
  resto del borde, y se rechaza solo si ese resto cruza ±180°.
- **Nada específico de un mapa.** Otro mapa con otra proyección o marco genera su propia carpeta con
  el mismo formato.
