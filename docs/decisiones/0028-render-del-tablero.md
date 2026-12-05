# 0028. Render del tablero: un lienzo con cámara propia, geometría precalculada y estilo como dato

- **Estado:** Aceptada
- **Fecha:** 2026-12-05

## Contexto

El tablero tiene que mostrar el mapa entero (1939 hexes, 1140 de tierra, 278 ciudades) con el relieve
de fondo ([0025](0025-relieve-en-baldosas-generadas.md)), las capas del juego encima y todas las
fichas, a 60 fps en un móvil de gama media, igual en Android, iOS, escritorio y web
([0001](0001-kotlin-multiplatform-y-compose.md)). Se hace zoom desde la vista estratégica (todo el
mapa) hasta el detalle de un hex, y lo que se ve cambia con el zoom (tabla de niveles de
`docs/diseno/DESIGN.md`). El control, el frente y las fichas cambian durante la partida, así que no se
pueden hornear en una imagen. La interfaz no decide reglas: lee el estado de `core`.

## Decisión

- **Un solo `Canvas` con cámara propia.** La cámara es una escala y un desplazamiento
  (`pantalla = mundo · escala + desplazamiento`). El «mundo» son los píxeles del nivel más fino del
  relieve, así que las baldosas y las capas vectoriales comparten coordenadas sin calibrar nada. El
  zoom mínimo encuadra el mapa entero; el máximo deja el hex en 96 dp. La vista no pasa de medio hex
  más allá del marco. El zoom con rueda o con los dedos mantiene fijo el punto de debajo.
- **Geometría precalculada, en bloques.** Lo que no cambia en partida (rejillas de mar y tierra, costa
  por lado de hex, ríos del juego, fronteras de nación, lagos y celdas fuera de juego) se construye una
  vez en espacio de mundo, repartido en bloques de 8 × 8 hexes; cada fotograma dibuja solo los bloques a
  la vista. Los tintes de control y el frente se rehacen solo cuando cambia el estado. Cada fotograma
  solo aplica la transformación de la cámara y dibuja. Los grosores se dividen por la escala para que
  sean constantes en dp.
- **Primitivas baratas para el renderer.** Las capas de trazo son lotes de segmentos sueltos
  (`drawRawPoints`), no paths con trazo, que Android vuelve a teselar en cada zoom. Los rellenos por
  región (tintes de control, fondo fuera de juego) son el contorno de la región, no un hexágono por hex.
  El rayado fuera de juego se corta contra los hexágonos al preparar la escena, a varios espaciados, en
  lugar de recortarlo con `clipPath` en cada fotograma. Cada ficha se pinta una vez por aspecto y tamaño
  en una imagen que luego se estampa. Cada una de estas decisiones salió de una medición
  ([Rendimiento del tablero](../rendimiento-tablero.md#qué-se-optimizó-y-por-qué)).
- **Marcas en espacio de pantalla.** Ciudades, glifos de montaña y estrecho, fichas y etiquetas se
  dibujan en píxeles de pantalla, solo las que caen en la vista. Las etiquetas se miden una vez, se
  dibujan por prioridad (capitales, ciudades objetivo y el resto) y se omite la que taparía otra.
- **Niveles de detalle por tamaño del hex en dp**, con los umbrales de la tabla de DESIGN: estratégico,
  operacional, juego y detalle. En estratégico las fichas son puntos del color de su bando.
- **Baldosas bajo demanda.** Se elige el nivel del relieve que no hay que ampliar y se piden solo las
  baldosas visibles. Se cargan de forma asíncrona y se guardan en una caché LRU. El nivel más grueso
  (nueve baldosas) se carga entero al empezar y se queda siempre: es lo que se ve bajo una baldosa que
  aún no ha llegado.
- **Control de cada hex, derivado del estado.** Un hex con ciudad es del bando que la controla.
  Cualquier otro hex de tierra es del bando de la nación de su territorio, salvo que el territorio esté
  conquistado, y entonces es del bando que tiene sus ciudades. El frente es el lado entre dos hexes de
  bandos que no son aliados. Las ciudades objetivo son las que nombran las condiciones de victoria por
  ciudades del reglamento; un reglamento sin ellas no marca ninguna. Todo con consultas públicas de
  `core` (`controllerOf`, `Conquest.statusOf`, `isAlliedWith` y el `RulesConfig`): `core` no cambia.
- **Estilo como dato.** Los colores y las medidas salen de `docs/diseno/tokens/tokens.json`, que el
  build copia a los recursos y la interfaz lee al arrancar. Lo que depende del bando o del tipo de ficha
  (cuerpo, borde, tinta, tinte de control, forma y silueta) está en `files/board/board-style.json`, con
  la clave que el bando o el tipo tienen en los JSON del juego (`axis`, `land`…). La interfaz no ramifica
  por bando ni por nación, y el código de la ficha es el id de la nación.
- **Datos del juego sin copias.** El build copia a los recursos de Compose solo los ficheros de `data/`
  que necesita el tablero; en el repo no hay ninguna copia.
- **Medición reproducible.** Un recorrido fijo de cámara de 20 s (tecla `B`) mide fps medios, p95 y
  peor fotograma con el mapa completo y todas las fichas; la tecla `F` muestra los fps en vivo.
  Resultados en [Rendimiento del tablero](../rendimiento-tablero.md).

## Alternativas consideradas

- **Un composable por hex o por ficha**: miles de nodos de layout que se recolocan en cada zoom.
- **`graphicsLayer` con escala sobre un lienzo del tamaño del mapa**: escala también trazos y texto, y
  obliga a rasterizar un lienzo enorme.
- **Rasterizar las capas vectoriales en baldosas propias**: dibujar sería más barato, pero control,
  frente y fichas cambian en partida, y DESIGN prohíbe hornear nada que no sea el relieve.
- **Recortar el tinte de control a la costa real**: haría falta la costa vectorial, que no está en los
  datos del mapa. El tinte cubre el hex entero y la costa se dibuja por lado de hex encima.
- **Generar el tema de Compose desde los tokens en el build**: más infraestructura de la que necesita el
  tablero. Leer los tokens en tiempo de ejecución deja una sola fuente sin generar código.
- **Copiar `data/` dentro de los recursos de `ui` en el repo**: dos fuentes que se desincronizan.

## Consecuencias

- Pintar un fotograma cuesta lo mismo con cualquier estado: el trabajo caro se hace al cargar el mapa o
  al cambiar la partida, no al mover la cámara.
- Un mapa nuevo, con su relieve y su estilo, se dibuja sin cambiar código. Un bando nuevo en `core`
  necesita su entrada en `board-style.json`, y un test lo comprueba.
- La selección y las órdenes (#19) reciben el hex tocado y pasan los resaltados como conjuntos de hexes.
  El HUD y los paneles (#22) se colocan alrededor siguiendo la regla de lados de la
  [0007](0007-layout-por-tamano-de-ventana.md).
- Las fichas son provisionales; el arte final (#32) solo cambia cómo se dibuja cada ficha.
- La medición en un móvil real de gama media sigue pendiente (ver el documento de rendimiento).
