# 0025. Relieve del tablero en baldosas generadas desde Natural Earth, y montañas derivadas del relieve

- **Estado:** Aceptada
- **Fecha:** 2026-12-03

## Contexto

El tablero lleva de fondo un relieve sombreado con tintes de altitud, y encima las capas
vectoriales del juego: fronteras de 1939, costa por hex, ríos, ciudades y fichas. El fondo tiene
que encajar exactamente con la rejilla sin calibrarlo a mano, no puede mostrar fronteras actuales y
tiene que cargarse por partes en un móvil. Además, las montañas del juego tienen que coincidir con lo
que se ve: hasta ahora salían de las cordilleras de Natural Earth, que son zonas aproximadas para
etiquetas y marcaban como montaña llanuras como las de Belgrado o Timișoara. Como el mapa
([0012](0012-mapa-generado-desde-geografia-publica.md)), debe salir de geografía de dominio público y
poder rehacerse, y su formato no puede dar por hecho un único mapa.

## Decisión

- **Fuente.** El ráster de Natural Earth 2.0.0 «Cross Blended Hypso with Shaded Relief and Water» a
  1:10m (`HYP_HR_SR_W`, 21600 × 10800, 1/60° por píxel). Es de dominio público y se acredita en el
  manifiesto. No trae fronteras, ríos ni lagos. No se versiona: se descarga y se comprueba por
  SHA-256, como los vectores.
- **Sin dependencias nuevas.** El ráster es un TIFF sin comprimir, con una fila por strip: el
  generador lo lee del `.zip` en streaming con la biblioteca estándar (`zipfile`, `struct`) y recorta la
  zona del marco. Las baldosas se escriben como PNG con `zlib`.
- **Encaje por construcción.** Cada píxel de salida se lleva a longitud y latitud con la misma
  proyección inversa que usa la rejilla, y se muestrea en bilineal. El marco es el de la rejilla en
  km, así que el manifiesto da la posición de cualquier hex en píxeles sin calibrar nada.
- **Niveles.** Tres, de 16, 32 y 64 píxeles por hex (6,9, 3,4 y 1,7 km por píxel). El último ronda la
  resolución nativa del ráster. Un cuarto nivel cuadruplicaría el tamaño sin detalle real: la
  interfaz amplía el último.
- **Formato.** Baldosas PNG RGB de 256 px, las del borde recortadas, con filtro Paeth y un
  `manifest.json` con niveles, calibración de la rejilla, fuente y hash de píxeles por baldosa
  ([formato](../formato-relieve.md)). Nada del generador ni del formato es de Europa: el teatro da
  la fuente, los niveles y el tamaño de baldosa.
- **Dónde viven.** En el repo, como recursos de Compose de `:ui`
  (`ui/src/commonMain/composeResources/files/relief/<mapa>/`). Se leen de una en una en todas las
  plataformas y, en la web, se piden solo cuando hacen falta.
- **Deterministas.** El PNG no lleva fecha ni metadatos: los mismos píxeles dan los mismos bytes con
  la misma `zlib`. El generador no reescribe una baldosa cuyos píxeles no cambian, aunque otra
  `zlib` comprimiera distinto, y borra las que ya no están en el manifiesto. Un test comprueba que
  cada baldosa tiene los píxeles del manifiesto y ningún bloque más que `IHDR`, `IDAT` e `IEND`.

- **Montañas derivadas del relieve.** Se mide la rugosidad de cada hex sobre el sombreado de Natural
  Earth (`SR_HR`, el mismo relieve sin tintes, 1/60° por píxel): la media de la diferencia absoluta,
  en niveles de gris, entre muestras vecinas de una rejilla de 1/64 del ancho del hex, dentro del hex.
  Un hex de tierra es montaña si su rugosidad llega a 18, o si las cordilleras de Natural Earth cubren
  al menos la mitad de su tierra y la rugosidad llega a 7,5. La rugosidad sola no basta: un
  altiplano accidentado como Anatolia sale muy rugoso, y cordilleras boscosas y más suaves como los
  Cárpatos o el Atlas Tellien salen poco. Por eso las cordilleras siguen contando, pero solo si el
  relieve las confirma. Los umbrales son datos del teatro.

## Coste en el repo

La versión completa de `europe-1939` ocupa unos 14 MB (166 baldosas). Cada regeneración que cambie
los píxeles añade al historial lo que cambie, y el historial no se adelgaza. Por eso **no se
regeneran las baldosas sin necesidad**: solo cuando cambia la fuente fijada, el marco, los niveles o
el tamaño de baldosa, y en una PR propia que lo justifique. Regenerar el mapa (`data/maps/`) no las
toca si no se pasa `--relief`. Un test fija el presupuesto total en 25 MB.

## Alternativas consideradas

- **Montañas solo por rugosidad**: cambiaba 62 hexes en cada sentido, convertía Anatolia entera en
  montaña y dejaba sin ella los Cárpatos y el Atlas Tellien.
- **Mantener las cordilleras sin mirar el relieve**: la imagen y las reglas no coincidirían.
- **Un modelo digital de elevaciones** (otra fuente pública): daría la altitud, pero el fondo
  saldría de una fuente y las montañas de otra.

- **Git LFS**: saca los binarios del historial, pero cada checkout de la CI gasta la cuota mensual
  de ancho de banda del plan gratuito y obliga a instalar LFS a quien clone el repo.
- **Descargar las baldosas al compilar** (por ejemplo, de un asset de release): el build dependería
  de la red y de un fichero fuera del control de versiones.
- **Servirlas desde Firebase Hosting en tiempo de ejecución**: sin conexión no habría fondo, y se
  juega sin conexión.
- **JPEG o WebP**: ocuparían menos, pero la biblioteca estándar no los escribe; escribir un
  codificador o añadir Pillow no compensa con el PNG dentro del presupuesto.
- **PNG con paleta de 256 colores**: deja bandas en los degradados del mar y de los tintes.
- **Una sola imagen grande**: obliga a cargar todo el tablero para ver una parte.

## Consecuencias

- El fondo se puede rehacer igual desde la fuente fijada, y su encaje con la rejilla lo comprueba un
  test con ciudades costeras de todo el marco.
- La interfaz del tablero solo necesita el manifiesto para poner la rejilla y las capas vectoriales
  encima; no conoce la proyección.
- Otro mapa (otro teatro u otro conflicto) usa el mismo generador y el mismo formato con su propio
  marco.
- El repo crece unos 14 MB una vez; las regeneraciones sin cambio de píxeles no lo hacen crecer.
- El mapa de Europa pasa de 151 a 152 hexes de montaña: salen 19 que el relieve no confirma (sobre
  todo el Atlas argelino llano, el Pirineo oriental, Belgrado, Timișoara, Cernăuți y Maikop) y entran
  20 muy abruptos (Alpes occidentales, Dolomitas, Génova, Highlands, Patras, Skopie, Pirin y el sur y
  el este de Anatolia). El formato del mapa no cambia.
- Generar el mapa necesita también el ráster de sombreado (`SR_HR.zip`, 44 MB), comprobado por SHA-256.
- En Android, los recursos de Compose de `:ui` necesitan `androidResources { enable = true }`: el
  plugin de librería multiplataforma de Android los deja fuera si no.
