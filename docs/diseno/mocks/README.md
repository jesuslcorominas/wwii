# Mocks de pantallas, componentes y láminas de arte

Fuentes del lienzo de diseño. La copia que se abre sin herramientas está en `../export/`.

Tiene cuatro páginas: **Pantallas**, **Navegación y esqueletos**, **Componentes** y **Arte y estilo**.
La guía que manda es `../DESIGN.md`; estos ficheros son su ilustración y están aprobados con ella.
El índice de pantallas, artboards e issues y el resumen de las decisiones de diseño están en
`../HANDOFF.md`.

Cada `.dc.html` es un artboard: HTML con estilos en línea, así que los colores, las medidas y los
textos se leen del fichero. Dependen del runtime del editor (`support.js`) y de imágenes subidas al
lienzo, así que no se abren tal cual en un navegador: para verlos, `../export/`, que se regenera con
`../tools/export.py`. `canvas.json` es la disposición en el lienzo. Si se retoca un artboard en el
lienzo interactivo, se copia aquí el fichero publicado y se vuelve a exportar.

## Origen de cada fichero

- Pantallas de la primera entrega (Main, NuevaPartida, MisPartidas, BuscarRival, Tutorial,
  TableroVertical, MenuTablet, Tablero, DeclararCombate, Combate, Transporte, Refuerzos,
  PasaDispositivo) y láminas de arte (Paleta, Fichas, Mapa, Escenarios): hechas a mano en el lienzo.
- Pantallas, componentes, navegación, esqueletos e icono añadidos después, y FinPartida: los genera
  `../tools/handoff/` (ver su sección en `../tools/README.md`). Para cambiarlos, se edita el
  generador y se regenera; si se retocan a mano en el lienzo, se copia aquí el fichero publicado.
- FinPartida copia la portada que dibuja la app (`ui/.../ui/gameover`), con los textos de una partida acabada. Manda
  el código: si cambia la portada, se actualiza `front.py` después.

## Límites

- Turnos, tiradas, probabilidades, cifras y nombres de jugador son ilustrativos.
- Las fichas de los mocks de tablero están simplificadas (sin emblema). Las fichas completas están
  en `../counters/`.
- El fondo del mapa de los mocks es un dibujo esquemático; el tablero real lleva relieve.
