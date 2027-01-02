---
version: alpha
name: "Mesa de Mando: WWII"
platform: android  # Compose Multiplatform: los mismos tokens sirven para Android, iOS, web y escritorio
description: "Juego de estrategia por turnos sobre la Segunda Guerra Mundial: interfaz oscura de «mesa de mando» sobre un mapa de papel, con bandos distinguibles sin depender del color."
colors:
  # Roles Material 3 (tema oscuro único)
  primary: "#d9a441"            # latón: acción principal, selección, fase activa
  on-primary: "#1a1408"
  primary-container: "#3a2f17"
  on-primary-container: "#f0c674"
  secondary: "#9aa3ad"
  on-secondary: "#12161c"
  secondary-container: "#262e39"
  on-secondary-container: "#e8e4d8"
  tertiary: "#a7c1cb"
  on-tertiary: "#12161c"
  background: "#12161c"
  on-background: "#e8e4d8"
  surface: "#12161c"
  surface-container-low: "#161b22"
  surface-container: "#1c222b"
  surface-container-high: "#262e39"
  on-surface: "#e8e4d8"
  on-surface-variant: "#9aa3ad"
  outline: "#6b7683"
  outline-variant: "#333d4a"
  error: "#f2b8b5"
  on-error: "#601410"
  warning: "#f0c674"            # plazos que vencen pronto
  scrim: "#000000"
  veil: "#0d1116"               # velo de diálogos al 72 %
  error-container: "#3b1f1e"
  on-error-container: "#f2b8b5"
  error-outline: "#8c4a47"      # borde del botón de peligro y banners de error
  primary-pressed: "#c08d2f"
  secondary-pressed: "#2f3845"
  focus-ring: "#f0c674"         # contorno de foco de 2 dp separado 2 dp
  inverse-surface: "#e8e4d8"    # snackbar
  inverse-on-surface: "#1a1408"
  inverse-primary: "#7a5a12"    # acción del snackbar
  # Bandos (juego). Luminosidad escalonada: L* 20 · 46 · 62 · 87
  side-axis: "#2c3137"
  side-axis-border: "#0f1215"
  on-side-axis: "#f2efe6"
  side-western: "#3a6fb0"
  side-western-border: "#1d3a63"
  on-side-western: "#ffffff"
  side-soviet: "#ea7550"
  side-soviet-border: "#8a3219"
  on-side-soviet: "#2b1a14"
  side-neutral: "#ead9a6"
  side-neutral-border: "#7a6a3c"
  on-side-neutral: "#2b2414"
  # Mapa
  map-land: "#ece3c9"
  map-sea: "#a7c1cb"
  map-coast: "#5f5238"
  map-river: "#4a7c92"
  map-ink: "#2b2414"
  map-mountain: "#6e5c3a"
  map-objective: "#b07f1e"
  map-offplay: "#d8d0b8"
  map-offplay-hatch: "#b9ae90"
  map-out-of-scenario: "#e9e4d6"
  # Portada del fin de partida: una hoja impresa, igual con cualquier tema
  newspaper-paper: "#f1e7d0"
  newspaper-ink: "#1c1812"
  newspaper-faded-ink: "#5a4e3b"  # fecha y sombreado de los dibujos
typography:
  display-lg:
    fontFamily: "Barlow Condensed"
    fontSize: 64sp
    fontWeight: 700
    lineHeight: 0.9
  headline-lg:
    fontFamily: "Barlow Condensed"
    fontSize: 42sp
    fontWeight: 700
    lineHeight: 1.0
  headline-md:
    fontFamily: "Barlow Condensed"
    fontSize: 28sp
    fontWeight: 600
    lineHeight: 1.1
  title-lg:
    fontFamily: "Barlow Condensed"
    fontSize: 22sp
    fontWeight: 600
    lineHeight: 1.15
  title-md:
    fontFamily: "Inter"
    fontSize: 16sp
    fontWeight: 600
    lineHeight: 1.3
  title-sm:
    fontFamily: "Barlow Condensed"
    fontSize: 17sp
    fontWeight: 600
    lineHeight: 1.1
  body-lg:
    fontFamily: "Inter"
    fontSize: 16sp
    fontWeight: 400
    lineHeight: 1.5
  body-md:
    fontFamily: "Inter"
    fontSize: 14sp
    fontWeight: 400
    lineHeight: 1.45
  body-sm:
    fontFamily: "Inter"
    fontSize: 13sp
    fontWeight: 400
    lineHeight: 1.45
  label-lg:
    fontFamily: "Inter"
    fontSize: 14sp
    fontWeight: 600
    lineHeight: 1.2
  label-md:
    fontFamily: "Inter"
    fontSize: 12sp
    fontWeight: 500
    lineHeight: 1.2
  label-sm:
    fontFamily: "Inter"
    fontSize: 11sp
    fontWeight: 600
    lineHeight: 1.2
    letterSpacing: 0.12em
    textTransform: uppercase
  map-label-capital:
    fontFamily: "Barlow Condensed"
    fontSize: 14sp
    fontWeight: 700
    lineHeight: 1.0
    textTransform: uppercase
  map-label-city:
    fontFamily: "Barlow Condensed"
    fontSize: 12sp
    fontWeight: 600
    lineHeight: 1.0
  map-label-sea:
    fontFamily: "Barlow Condensed"
    fontSize: 15sp
    fontWeight: 500
    lineHeight: 1.0
    fontStyle: italic
    letterSpacing: 0.2em
    textTransform: uppercase
  newspaper-name:
    fontFamily: "Playfair Display"
    fontSize: 42sp
    fontWeight: 800
    lineHeight: 1.0
  newspaper-headline:
    fontFamily: "Playfair Display"
    fontSize: 28sp
    fontWeight: 800
    lineHeight: 1.1
  counter-code:
    fontFamily: "Barlow Condensed"
    fontSize: 11.5   # unidades de la rejilla de 64 de la ficha
    fontWeight: 700
    lineHeight: 1.0
rounded:
  xs: 2dp
  sm: 6dp
  md: 10dp
  lg: 12dp
  xl: 16dp
  full: 9999dp
  counter-axis: 3     # sobre 64
  counter-western: 16 # sobre 64
  counter-soviet-chamfer: 12 # sobre 64
spacing:
  xxs: 4dp
  xs: 6dp
  sm: 8dp
  md: 12dp
  lg: 16dp
  xl: 20dp
  xxl: 24dp
  xxxl: 32dp
  touch-target: 44dp
  hex-play: 48dp       # ancho del hex en zoom de juego (44-56)
components:
  button-primary:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    typography: "{typography.label-lg}"
    rounded: "{rounded.md}"
    height: 44dp
  button-primary-large:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    typography: "{typography.title-md}"
    rounded: "{rounded.lg}"
    height: 56dp
  button-secondary:
    backgroundColor: "{colors.secondary-container}"
    textColor: "{colors.on-surface}"
    borderColor: "{colors.outline-variant}"
    rounded: "{rounded.md}"
    height: 44dp
  button-outline-accent:
    backgroundColor: "transparent"
    textColor: "{colors.warning}"
    borderColor: "{colors.primary}"
    rounded: "{rounded.md}"
    height: 44dp
  segmented-control:
    backgroundColor: "{colors.surface-container}"
    selectedColor: "{colors.primary}"
    selectedTextColor: "{colors.on-primary}"
    rounded: "{rounded.md}"
    padding: "{spacing.xxs}"
  option-card:
    backgroundColor: "{colors.surface-container}"
    borderColor: "{colors.outline-variant}"
    selectedBackgroundColor: "{colors.surface-container-high}"
    selectedBorderColor: "{colors.primary}"
    rounded: "{rounded.lg}"
    padding: "{spacing.md}"
  list-row:
    backgroundColor: "{colors.surface-container}"
    textColor: "{colors.on-surface}"
    rounded: "{rounded.lg}"
    height: 56dp
  section-label:
    textColor: "{colors.on-surface-variant}"
    typography: "{typography.label-sm}"
  hud-bar:
    backgroundColor: "{colors.surface-container}"
    borderColor: "{colors.outline-variant}"
    height: 44dp
  hud-phase-active:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    rounded: "{rounded.sm}"
  side-panel:
    backgroundColor: "{colors.surface-container}"
    borderColor: "{colors.outline-variant}"
    width: 220dp
  stat-tile:
    backgroundColor: "{colors.surface-container-high}"
    rounded: "{rounded.sm}"
    padding: "{spacing.sm}"
  counter:
    size: 64          # rejilla de diseño
    borderWidth: 3
    selectionRing: "{colors.primary}"
    movedOpacity: 0.45
  map-hex-reach:
    fillColor: "{colors.primary}"
    fillOpacity: 0.28
    borderColor: "{colors.map-objective}"
  map-hex-zoc:
    fillColor: "{colors.map-ink}"
    fillOpacity: 0.10
    borderColor: "{colors.map-ink}"
    borderDash: "4 3"
  map-hex-selected:
    fillColor: "{colors.primary}"
    fillOpacity: 0.18
    borderColor: "{colors.primary}"
    borderWidth: 3dp
  map-hex-deploy:
    fillColor: "{colors.primary}"
    fillOpacity: 0.22
    borderColor: "{colors.map-objective}"
    borderDash: "4 3"
  button-danger:
    backgroundColor: "transparent"
    textColor: "{colors.error}"
    borderColor: "{colors.error-outline}"
    rounded: "{rounded.md}"
    height: 44dp
  text-field:
    backgroundColor: "{colors.surface-container}"
    borderColor: "{colors.outline-variant}"
    focusBorderColor: "{colors.primary}"
    errorBorderColor: "{colors.error}"
    rounded: "{rounded.md}"
    height: 48dp
  switch:
    trackOnColor: "{colors.primary}"
    trackOffColor: "{colors.outline-variant}"
    thumbOnColor: "{colors.on-primary}"
    thumbOffColor: "{colors.on-surface-variant}"
    width: 52dp
    height: 32dp
  slider:
    trackColor: "{colors.outline-variant}"
    activeTrackColor: "{colors.primary}"
    thumbColor: "{colors.primary}"
    trackHeight: 4dp
    thumbSize: 20dp
  dialog:
    backgroundColor: "{colors.surface-container}"
    borderColor: "{colors.outline-variant}"
    scrimColor: "{colors.veil}"
    scrimOpacity: 0.72
    rounded: "{rounded.xl}"
    width: 340dp
    maxWidth: 520dp
  bottom-sheet:
    backgroundColor: "{colors.surface-container}"
    handleColor: "{colors.outline}"
    rounded: "{rounded.xl}"
  snackbar:
    backgroundColor: "{colors.inverse-surface}"
    textColor: "{colors.inverse-on-surface}"
    actionColor: "{colors.inverse-primary}"
    rounded: "{rounded.md}"
    height: 48dp
  banner-error:
    backgroundColor: "{colors.error-container}"
    textColor: "{colors.on-error-container}"
    borderColor: "{colors.error-outline}"
    rounded: "{rounded.md}"
  toast-online:
    backgroundColor: "{colors.surface-container}"
    borderColor: "{colors.outline-variant}"
    rounded: "{rounded.lg}"
    width: 360dp
  deadline-chip:
    backgroundColor: "{colors.surface-container-high}"
    textColor: "{colors.on-surface}"
    warningBackgroundColor: "{colors.primary-container}"
    warningTextColor: "{colors.warning}"
    expiredBackgroundColor: "{colors.error-container}"
    expiredTextColor: "{colors.error}"
    rounded: "{rounded.sm}"
  skeleton:
    color: "{colors.surface-container-high}"
    rounded: "{rounded.sm}"
  progress-linear:
    trackColor: "{colors.surface-container-high}"
    indicatorColor: "{colors.primary}"
    height: 4dp
  die:
    backgroundColor: "{colors.on-surface}"
    decisiveBackgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    size: 44dp
    rounded: "{rounded.md}"
---

## Overview

**Estado: vigente.** Es la guía de estilo aprobada y la referencia obligatoria para todo el arte y la UI. Las decisiones de diseño en las que se apoya se resumen en `HANDOFF.md`.

Juego de mesa de guerra llevado al móvil: un **puesto de mando oscuro** (la interfaz) alrededor de un **mapa de papel** (el tablero). La interfaz se retira para que mande el mapa; el mapa se lee como una carta de campaña limpia, no como una ilustración recargada.

Principios, en orden de prioridad:

1. **Legibilidad en un móvil de 6"**: contraste y silueta antes que detalle. Todo lo que hay en el mapa debe leerse a 24 dp.
2. **Nunca solo color**: cada bando se distingue por color, por luminosidad y por forma. Cada estado (alcance, ZOC, seleccionado, movido) tiene también trazo, patrón u opacidad.
3. **Datos, no dibujos**: el mapa se pinta desde los datos (terreno, territorios, control) más una capa vectorial de geografía. Nada rasterizado que haya que redibujar al cambiar el control o recortar un escenario.
4. **Original**: sin material de juegos existentes ni el estilo reconocible de otros juegos comerciales. Geografía solo de fuentes de dominio público.
5. **Texto con holgura**: la UI está en español con inglés previsto (#34). Botones y celdas aguantan textos un 30 % más largos sin cortar.

### Fuentes, licencias y créditos

| Recurso | Origen | Licencia |
|---|---|---|
| Barlow Condensed | Google Fonts (Jeremy Tribby) | SIL OFL 1.1: uso comercial y embebido |
| Inter | Google Fonts (Rasmus Andersson) | SIL OFL 1.1: uso comercial y embebido |
| Playfair Display (cabecera y titular de la portada). La app lleva un recorte con otro nombre: ver `tools/fonts/README.md` en la raíz del repo | Google Fonts (The Playfair Display Project Authors) | SIL OFL 1.1: uso comercial y embebido |
| Dibujos de la portada del fin de partida | Dibujo propio (código) | Propio |
| Geografía del mapa (costas, países, ríos, lagos) | Natural Earth 1:50m | Dominio público |
| Relieve sombreado con tintes de altitud (fondo del tablero) | Natural Earth | Dominio público |
| Emblemas, símbolos de tipo, iconos de mapa e iconos de interfaz | Dibujo propio (SVG generado) | Propio |
| Icono de la app y fondo de mapa (gráfico de la tienda y pantalla de carga) | Imagen aportada por el titular del proyecto | Propio |
| Silueta monocroma del icono (Android) | Hexágono derivado del icono de la app, con el símbolo de tierra de las fichas | Propio |

Toda incorporación nueva de fuente, icono o textura se añade a esta tabla antes de usarse.

### Entregables y dónde viven

Todo vive en `docs/diseno/` del repo.

- `DESIGN.md`: esta guía (fuente única).
- `mocks/`: fuentes del lienzo de diseño (artboards `.dc.html` y `canvas.json`).
- `export/`: copia estática del lienzo, un PNG por artboard e `index.html` navegable. Se genera con `tools/export.py`.
- `map/`: mapa de referencia, recortes de escenario y `map-stats.json`.
- `counters/`: 84 fichas SVG (`<código>-<tipo>[-<bando>].svg`), hoja resumen `_hoja.svg` y estados `_estados.svg`.
- `tools/`: generadores en Python (`counters.py`, `map.py`, `proj.py`, `cvd.py`, `tokens.py`, `handoff/` para los artboards del paquete de desarrollo y `export.py` para la copia estática). Ver su README para regenerar.
- `tokens/tokens.json`: los tokens de esta cabecera en formato DTCG, más los de movimiento. Se genera con `tools/tokens.py`; no se edita a mano.
- `navegacion.md`: mapa de navegación en Mermaid.
- `HANDOFF.md`: índice del paquete para desarrollo (qué pantalla, en qué artboard y para qué issue).

Los assets que use la app entran en el repo con las issues de UI y #32, no desde aquí.

## Colors

Tema oscuro único. No hay tema claro: el mapa ya es la superficie clara.

**Interfaz (roles M3).** `background`/`surface` `#12161c` → `surface-container` `#1c222b` (tarjetas, barras, paneles) → `surface-container-high` `#262e39` (filas destacadas, botones secundarios, tiles). `on-surface` `#e8e4d8` (marfil cálido, 14,3:1 sobre el fondo) y `on-surface-variant` `#9aa3ad` (6,3:1 sobre `surface-container`, 5,4:1 sobre `surface-container-high`). `primary` latón `#d9a441` se reserva para **una** acción principal por pantalla, la fase activa y la selección. `warning` `#f0c674` para plazos que vencen. `error` `#f2b8b5` (rosa claro, deliberadamente lejos del coral de la URSS).

**Bandos.** Escala de luminosidad fija, del más oscuro al más claro:

| Bando | Color | L* | Forma de ficha | Tinta |
|---|---|---|---|---|
| Eje | `#2c3137` grafito | 20 | cuadrada, esquinas vivas | `#f2efe6` |
| Aliados occidentales | `#3a6fb0` azul | 46 | esquinas muy redondeadas | `#ffffff` |
| URSS | `#ea7550` bermellón claro | 62 | esquinas achaflanadas | `#2b1a14` |
| Neutral | `#ead9a6` arena | 87 | cuadrada con borde interior discontinuo | `#2b2414` |

Comprobado con simulación Machado 2009 (severidad 1,0), script `tools/cvd.py`:
- Deuteranopía: todos los pares con ΔE ≥ 27 y ΔL ≥ 15 salvo neutral/URSS (ΔL 22).
- Protanopía: el par más ajustado es Occidentales/URSS (ΔL 7), pero ΔE 71, porque se separa por el eje azul–amarillo que conservan.
- Escala de grises: la forma de la ficha resuelve los cuatro bandos.

El verde **no** se usa para ningún bando (problema rojo-verde). En chips de la interfaz, el swatch del Eje lleva contorno `#c3c8ce` de 1,5 dp, porque si no desaparece sobre el fondo oscuro.

**Mapa.** Papel `#ece3c9`, mar `#a7c1cb`, costa `#5f5238`, ríos `#4a7c92`, tinta `#2b2414` (texto e iconos), montaña `#6e5c3a`, anillo de ciudad objetivo `#b07f1e`. Tintes de control sobre el papel (relleno del hex, recortado a la costa): Eje `#2c3137` al 24 %, Occidentales `#3a6fb0` al 34 %, URSS `#ea7550` al 32 %, neutral `#c9a23f` al 30 %. Fuera de juego: rayado 45° `#d8d0b8` / `#b9ae90`.

**Portada del fin de partida.** Es una hoja impresa sobre el fondo oscuro, con los mismos colores en cualquier tema: papel `newspaper-paper` `#f1e7d0`, tinta `newspaper-ink` `#1c1812` y tinta gastada `newspaper-faded-ink` `#5a4e3b`, para la fecha y el sombreado de los dibujos. Todo lo escrito cumple AA sobre el papel (14,4:1 la tinta y 6,6:1 la gastada). No se usa fuera de la portada y no lleva colores ni símbolos de bando.

## Typography

Dos familias para toda la interfaz y una tercera solo para la portada, todas OFL:

- **Barlow Condensed** (600/700): titulares, cifras del HUD (turno, factores), etiquetas del mapa y códigos de nación de las fichas. Es estrecha: cabe mucho en poco ancho, lo que importa en horizontal y en el mapa.
- **Inter** (400/500/600): todo el texto de interfaz, botones, formularios y ayudas.
- **Playfair Display** (800): solo la cabecera (`newspaper-name`) y el titular (`newspaper-headline`) de la portada del fin de partida. El resto de la hoja usa las otras dos.

Escala (sp): display 64 · headline 42/28 · title 22/17 (Barlow) y 16 (Inter) · body 16/14/13 · label 14/12/11. Mínimo 11 sp, y solo en etiquetas de sección en mayúsculas con tracking 0,12 em. Las cifras de los combates usan `font-variant-numeric: tabular-nums`.

En el mapa, las etiquetas llevan halo del color del papel de 3 dp (trazo bajo el texto) para leerse sobre tintes, ríos y rejilla. Capitales de nación en mayúsculas 14 sp/700; ciudades 12 sp/600; mares en cursiva 15 sp, mayúsculas, tracking 0,2 em, color `#2a4b5a` (4,9:1 sobre el mar).

## Layout

El layout lo decide el **tamaño de ventana**, no la orientación (ADR 0007).

- **Menús**: una columna. En móvil, fijada en vertical, con márgenes laterales de 20 dp y separación entre secciones de 20 dp. En tablet, web y escritorio, una columna centrada de 480–600 dp o dos paneles: a la izquierda la vista previa del mapa (unos 640 dp) y a la derecha, en 420 dp, la lista y las opciones con la acción principal al pie. Van separados 24 dp.
- **Tablero horizontal (principal)**: barra HUD superior de 44 dp, mapa a todo lo que quede y panel lateral derecho de 220–340 dp (más ancho en combate). Las acciones van al pie del panel, al alcance del pulgar.
- **Regla de lados**: en horizontal, y en cualquier pantalla de dos paneles, el mapa (o su vista previa) va siempre a la izquierda y los controles a la derecha, con la acción principal abajo, al alcance del pulgar derecho. Menú de tablet y tablero siguen la misma regla.
- **Tablero vertical (alternativa)**: barra HUD de 3 líneas (4 si los contadores no caben junto al bando), mapa arriba (~50 % del alto) y panel inferior tipo hoja, con asa de 40 × 4 dp, que se puede expandir.
- **Pantallas de transición** (pasa el dispositivo): centradas, con una sola acción primaria.
- **Fin de partida**: la portada de un periódico en la columna de los menús, con las acciones fuera de la hoja y siempre a la vista. Si la hoja no cabe, se desplaza y su final se funde con el fondo, con una flecha hacia abajo.

Rejilla base de 4 dp. Espaciados habituales: 8 entre controles, 12–16 dentro de tarjetas, 20 entre secciones. Objetivo táctil mínimo de 44 dp, también en el mapa: el hex en zoom de juego mide 44–56 dp.

## Elevation

Sin sombras. La jerarquía va por capas tonales (`surface` → `surface-container` → `surface-container-high`) y bordes de 1 dp `outline-variant`. Sobre el mapa, los elementos flotantes (leyendas, zoom, avisos) usan `#12161c` al 85–88 % con borde `#333d4a` y radio 6–8 dp. El único «brillo» permitido es el anillo latón de selección.

## Shapes

- **Interfaz**: radios moderados. 6 dp en chips y fase activa, 10 dp en botones y campos, 12 dp en tarjetas y filas, 16 dp en paneles grandes. Píldora (`full`) solo en chips de estado y contadores.
- **Fichas**: la forma *es* información (bando) y no se reutiliza para decorar. Cuadrada (Eje), redondeada (Occidentales), achaflanada (URSS), cuadrada con borde interior discontinuo (neutral).
- **Hexágonos**: pointy-top siempre (vértice arriba).
- **Iconografía**: trazo de 2 dp con extremos redondeados en la interfaz; en el mapa, formas rellenas y sólidas.

## Components

### Interfaz
- **Botón primario**: latón, texto `on-primary` en 600, 44 dp (56 dp al pie de los menús). Uno por pantalla.
- **Botón secundario**: `surface-container-high` con borde `outline-variant`.
- **Botón de avance de fase**: contorno latón y texto `warning`, con «→». Lleva debajo el recuento de lo pendiente («4 fichas sin mover»). Si el motor no deja cerrar la fase por obligaciones de zona de control, el aviso en `error` dice cuántas quedan y cuál es la primera (nación, tipo de ficha, dónde está y qué lugares puede atacar); tocarla lleva el mapa a la ficha. Se anuncia a los lectores de pantalla al aparecer.
- **Obligaciones pendientes** (panel de combate, sin combate elegido): título «Obligaciones pendientes: N» en `warning` y una línea por obligación con «→» y la frase entera («La ficha terrestre de Alemania en Varsovia tiene que atacar Lodz»), de 44 dp como mínimo. Tocar una centra la ficha, propone su combate y deja marcados sus otros objetivos. La lista tiene una altura máxima y se desplaza, para que con letra grande en un móvil pequeño quede sitio para el resto; se actualiza con cada combate y desaparece cuando no queda ninguna o han caducado todas.
- **Control segmentado** (reglamento, plazo): contenedor `surface-container`; el segmento elegido en latón.
- **Tarjeta de opción** (modo, jugadores): borde 2 dp; elegida con borde latón y fondo `surface-container-high`.
- **Etiqueta de sección**: `label-sm` en mayúsculas, `on-surface-variant`.
- **Chip de bando**: swatch de 10–12 dp con la **forma** del bando (cuadrado, redondeado o achaflanado) y su nombre. Nunca el swatch solo.
- **HUD**: menú · turno y estación · chip de bando activo · fases en lista ordenada (la activa en latón, las hechas con ✓) · contadores. Cumple #22: el registro de eventos y el resumen de ciudades objetivo van en el panel.
- **Barra de probabilidad** (declarar combate): ganar en latón, empate en `#9aa3ad`, perder en `#4d5866`, con leyenda textual de los tres porcentajes.

### Portada del fin de partida
La pantalla `FinPartida`, de arriba abajo: cabecera a todo lo ancho (hasta 44 sp); «Edición extraordinaria» y la fecha del último turno, entre un filete y otro doble; el resultado en mayúsculas de `display-lg`, tan grande como quepa (hasta 104 sp); los ganadores, solo si hay varias personas en el dispositivo; el titular; un dibujo a tinta de 320 × 110; la frase; y hasta dos breves en columnas separadas por un filete. Filetes y bordes de 1 dp en tinta.

Debajo, fuera de la hoja: «Más información» y «Menú», que comparten fila si caben, y «Nueva partida» como acción principal. «Más información» abre un diálogo con la regla cumplida, las cifras y el desglose por bando.

Los dibujos son esquemas de un mapa de campaña (avance, defensa, dos frentes y armisticio), sin colores ni símbolos de nadie. Los textos salen de los datos de cada campaña o escenario (`docs/formato-finales.md`).

### Mapa (capas de abajo arriba)
1. **Mar**: `map-sea`, con la rejilla de hex en blanco al 28 % y 0,6 dp.
2. **Tierra y relieve**: relieve sombreado con tintes de altitud de Natural Earth, reproyectado a la misma Lambert y troceado en baldosas multizoom. Nunca muestra fronteras actuales. Mientras no hay baldosas, `map-land` liso.
3. **Control**: tinte del bando en cada hex de tierra, recortado a la costa.
4. **Fuera de juego**: rayado 45°. Son hexes sin nación (Sahara, Oriente Medio, Islandia).
5. **Rejilla de tierra**: `map-ink` al 22 % y 0,7 dp.
6. **Lagos** (relleno de mar, borde de costa), **costa** (1,1 dp) y **ríos** (1,6 dp, `map-river`). Los ríos de las reglas son lados de hex: en zoom de juego se resaltan esos lados con 3 dp `map-river`; el río geográfico es solo contexto.
7. **Fronteras por lado de hex**: entre naciones, discontinua de 1,3 dp al 55 %; entre bandos (el frente), continua de 2,4 dp al 85 %. Se recalculan con el control.
8. **Montaña**: glifo de dos picos de 18 × 10 dp en `map-mountain`, centrado en el hex.
9. **Estrechos jugables**: disco blanco de 14 dp con doble flecha `map-river`. Son 8: Gibraltar, Dover, Øresund, Mesina, Bonifacio, Dardanelos, Bósforo y Kerch.
10. **Ciudades**: capital de nación (disco de 12 dp con estrella de papel), capital de territorio (rombo de 8 dp) y ciudad (disco de 7 dp). Toda ciudad es aeropuerto, así que no hay icono aparte. Las objetivo llevan anillo `map-objective` de 2 dp y radio 8,5. El control de la ciudad se ve en el tinte de su hex.
11. **Resaltados de juego**: alcance (latón al 28 %), ZOC enemiga (tinta al 10 % con borde discontinuo), hex atacado (tinte del defensor al 30 %), destino de desembarco (latón). En combate, los objetivos que una ficha está obligada a atacar llevan el borde discontinuo de la ZOC y no el de alcance, que taparía la trama; la ficha obligada lleva su insignia con flecha. Así se distinguen por la forma, no solo por el color.
12. **Fichas** y **flechas de orden** (tinta, 2,5–3 dp, discontinua para rutas planeadas).
13. **Etiquetas** con halo.

**Niveles de zoom.**

| Nivel | Hex | Se ve | Se oculta |
|---|---|---|---|
| Estratégico | < 20 dp | tierra, control, frente, capitales | rejilla, ríos menores, etiquetas de ciudad, fichas (se muestran como puntos del color del bando) |
| Operacional | 20–43 dp | + rejilla, ciudades objetivo, fichas sin código | etiquetas de ciudades no objetivo |
| Juego | 44–56 dp | todo | — |
| Detalle | > 56 dp | todo, con ríos de lado a 3 dp | — |

**Rejilla.** Proyección Lambert cónica conforme (paralelos estándar 38° y 62°, meridiano central 18° E). Hex pointy-top de 110 km entre lados. Resultan 42 × 49 = 2058 hexes, con 1140 de tierra y 278 ciudades, desde Irlanda y Portugal hasta el Volga y desde el Cabo Norte hasta Suez. Movimiento 5 = 550 km por turno: la frontera polaca queda a dos turnos de Moscú. Se elige pointy-top porque así las filas son horizontales y el avance este–oeste, el eje del frente oriental, va en línea recta. Una alternativa más gruesa, de 120 km, daría unos 38 × 44 hexes.

**Escenarios.** Son recortes del mismo mapa. Fuera de la región: velo `map-out-of-scenario` al 72 % (la geografía se intuye), sin selección. El límite jugable se marca con una línea latón de 3 dp. La cámara inicial encuadra la región en la proporción de la ventana; si la región es más ancha (Barbarroja en móvil), se centra en la línea de contacto. No se puede desplazar más de medio hex fuera del encuadre.

### Fichas
- Rejilla de diseño de 64 × 64. Cuerpo con borde de 3; emblema en un disco de r=11 centrado en (18, 18); código alfa-3 en (47, 22,5) a 11,5/700; símbolo de tipo de unos 48 × 26 centrado en (32, 44) (el avión, de 41 × 30, en (32, 46)), que es el elemento más grande.
- Símbolos de tipo: siluetas macizas, iguales para todas las naciones (la nación la dicen el emblema y el código): tierra, carro de perfil mirando a la derecha con torre, cañón y ruedas; mar, buque de guerra de perfil con torres a proa y popa, puente y chimenea; aire, caza en planta con el morro arriba, cabina y hélice. Van en la tinta del bando, y los huecos (ruedas, cabina, línea de flotación) en el color del cuerpo. No se dibujan modelos concretos por nación: a 32 dp las diferencias no se aprecian. Las geometrías están en `tools/counters.py` (`sil_tierra`, `sil_naval`, `sil_aerea`).
- **Códigos** (ISO 3166 alfa-3, iguales en todos los idiomas): DEU ITA FIN HUN ROU BGR · GBR FRA USA NOR NLD BEL GRC · SUN POL YUG · ESP SWE CHE TUR. Dinamarca e Irlanda no tienen fichas.
- **Emblemas**: escarapelas o franjas propias con los colores nacionales. Alemania con cruz de brazos rectos, Italia con escarapela tricolor, Finlandia con cruz nórdica azul, EEUU con estrella blanca sobre azul, URSS con estrella roja lisa, Holanda con triángulo naranja y Polonia con damero.
- **Neutrales**: cuerpo arena con borde discontinuo. Al entrar en guerra pasan al cuerpo de su nuevo bando y conservan emblema y código. España y Suiza → Eje u Occidentales; Suecia y Turquía → Eje o URSS. Hay ficheros `-eje`, `-occ` y `-urss` para cada variante.
- **Estados**: seleccionada (anillo latón de 3 dp por fuera), ya movida (opacidad 45 %), transporte cargado (insignia latón con el número a bordo), debe combatir (insignia blanca con flecha).
- **Tamaños en pantalla**: 36–48 dp en juego, con todo visible; 24–35 dp sin código; < 24 dp solo cuerpo y símbolo.

### Biblioteca de componentes
Cada componente, con todos sus estados, está en la página «Componentes» del lienzo (`mocks/Botones`, `Controles`, `Contenedores`, `Progreso`, `Estados`, `Avisos`, `HudMapa`). Tokens en la cabecera de esta guía.
- **Estados comunes**: normal; pulsado (fondo `primary-pressed` o `secondary-pressed`); foco (contorno `focus-ring` de 2 dp separado 2 dp, para teclado, mando y lector de pantalla); deshabilitado (opacidad 38 %); cargando (el indicador sustituye al texto y el ancho no cambia).
- **Botón de peligro**: transparente con borde `error-outline` y texto `error`. Solo para acciones destructivas (rendirse, borrar cuenta), y siempre tras un diálogo de confirmación.
- **Campo de texto**: 48 dp, etiqueta visible encima; foco con borde latón de 2 dp; error con borde `error`, icono y frase que diga qué hacer.
- **Interruptor** 52 × 32 dp y **deslizador** de pista 4 dp con mando de 20 dp; los dos con 44 dp de área táctil.
- **Diálogo**: velo `veil` al 72 %, 340 dp en móvil y hasta 520 dp en horizontal, radio 16. Acción principal a la derecha.
- **Hoja inferior** (tablero vertical): asa de 40 × 4 dp; se expande arrastrando.
- **Snackbar**: superficie inversa, 4 s, una acción como mucho. **Banner de error** (sin conexión): fijo mientras dure el estado.
- **Aviso online** (#46): tarjeta de 360 dp arriba, con icono, título, una línea y una acción. 4 s, salvo plazo a punto de vencer y turno perdido, que se quedan hasta tocarlos. La variante push repite título y texto.
- **Chip de plazo**: normal; menos de 1 h en `warning` sobre `primary-container`; vencido en `error` sobre `error-container`. Siempre con reloj y texto.
- **Esqueleto de carga**: bloques `surface-container-high` con la forma del contenido, en Mis partidas y en el selector de escenario. Sin brillo animado si las animaciones están en «Ninguna».
- **Dado** de 44 dp (36 dp si en un bando hay más de tres): un sólido de hueso envejecido dibujado con volumen, con la forma que dan las caras del sistema (cubo para seis, de diez caras para diez, ficha para cualquier otro número). Bordes redondeados y pulidos, números grabados en la letra de los titulares, y manchas, fibra, grietas finas y tinta saltada que salen de su sitio en la tirada, siempre iguales. El atacante en hueso oscuro y el defensor en hueso claro, distintos también en luminosidad; la tinta del resultado contrasta al menos 4,5:1 con su cara. Los dados de cada bando van bajo su rótulo, y el lector de pantalla oye una frase con las caras de los dos («Atacantes: 4, 3. Defensores: 2»). Tras la tirada quedan quietos con el resultado. Ese tamaño es el del panel; en el popup de la tirada son mayores.
- **Popup de la tirada** (#203): al tirar los dados de un combate propio, una capa sobre el tablero y el panel con el velo `veil` al 72 % y una tarjeta `surface-container` de hasta 560 dp, radio 16, 12 dp de margen (8 arriba y abajo en horizontal) y 20 dp de relleno (16 en horizontal). Arriba, el estado en 18 sp semibold («Tirando los dados…», «Empate: se repite» y, al parar, «Combate»); debajo, los dados de cada bando bajo su rótulo (13 sp, `on-surface-variant`), con 8 dp entre dados: en vertical los bandos uno bajo otro, atacan arriba; en horizontal, lado a lado. El dado es el mayor que cabe en el hueco que queda, de 36 a 96 dp, igual toda la tirada; si ni a 36 dp caben, los dados se desplazan. Al final, el mismo recuadro de resultado que el panel, cuyo sitio se guarda desde el principio, y «Toca para cerrar» con el botón «Cerrar» de 44 dp, al pie en vertical y junto al título en horizontal. Un toque en cualquier sitio, «Atrás» o `Esc` saltan al resultado mientras ruedan los dados y después cierran; el panel sigue con el resultado. Con el popup abierto, el tablero y el panel salen del árbol de accesibilidad, así que el lector oye los dados y el resultado una vez. Solo en los combates de quien tiene el dispositivo: ni en el turno de la IA ni en la repetición del turno de los demás.

### Estados de pantalla
Toda pantalla que depende de datos tiene cuatro estados: cargando (esqueleto o indicador), con datos, vacío y error. Sin conexión es un error con salida: jugar contra la IA o en hotseat. El turno de la IA y el del rival online son el tablero en solo lectura: el mapa se mueve y se consulta, pero no hay órdenes, y el HUD dice quién juega (indicador para la IA, reloj y plazo para el rival).

### Navegación
El mapa completo está en la página «Navegación y esqueletos» del lienzo y en `navegacion.md`. Reglas:
- «Atrás» del sistema vuelve a la pantalla anterior del árbol; en el tablero abre el menú de partida, nunca sale de la partida sin confirmar.
- Se entra en la partida desde Continuar, Ficha de escenario, Buscar rival (al emparejar), Sala de espera y la tarjeta de una partida online. Antes del tablero va la carga, y en partida nueva, el despliegue inicial, que es una fase de juego: cada bando coloca sus fichas en su territorio.
- Los cinco esqueletos (menú en móvil, menú en tablet, tablero horizontal, tablero vertical y diálogo) están en el artboard «Esqueletos». Toda pantalla nueva encaja en uno de ellos.

### Movimiento
| Uso | Duración | Curva |
|---|---|---|
| Respuesta a toque (pulsado, interruptor) | 100 ms | estándar |
| Paneles, hoja inferior, diálogo (y popup de la tirada) al entrar | 250 ms | desaceleración |
| Salida de paneles, diálogos y popup de la tirada | 200 ms | aceleración |
| Ficha que se mueve, por hex recorrido | 120 ms (máx. 600 ms) | estándar |
| Tirada de dados | 900 ms; cada repetición de un empate, 450 ms tras una pausa de 315 ms con «Empate: se repite» | desaceleración |
| Cambio de pantalla | 300 ms | estándar |

Curvas: estándar `cubic-bezier(0.2, 0, 0, 1)`, desaceleración `(0, 0, 0, 1)`, aceleración `(0.3, 0, 1, 1)`. Con «Rápidas», todo a la mitad; con «Ninguna» o con «Reducir movimiento» del sistema, cambios instantáneos y dados sin rodar.

### Sonido y háptica
Efectos cortos y secos, sin música durante el turno salvo que se active. Háptica ligera al confirmar una orden, media al tirar los dados y de aviso en errores. Todo se puede apagar en Ajustes, y nada depende solo del sonido.

### Accesibilidad
- Cada ficha y cada hex tienen descripción para TalkBack y VoiceOver: «Terrestre de Alemania, seleccionada, 3 de 5 de movimiento», «Kiev, ciudad objetivo, controla la URSS, 3 fichas».
- Tamaño de texto de 85 % a 130 % en Ajustes, además del del sistema. Las pantallas de menú se desplazan; el HUD y las fichas no crecen, pero los paneles sí.
- «Tramas de bando» añade rayado a los tintes de control, para quien no distingue los colores.
- Las obligaciones de zona de control se leen enteras: cada línea es un botón («ver en el mapa») con la frase de la obligación, y la flecha decorativa no se lee.
- Foco visible en todos los controles y orden de foco que sigue la lectura: HUD, mapa, panel.

### Textos e idiomas
Español de partida e inglés previsto (#34). Todo texto sale de recursos traducibles; nada se hornea en imágenes, salvo los códigos alfa-3 de las fichas, que son iguales en todos los idiomas. Las etiquetas de ciudad usan el nombre traducido; las referencias internas usan el id estable de ciudad, nunca el nombre visible.

## Do's and Don'ts

- **Do**: comunicar bando con color, forma y luminosidad a la vez. **Don't**: crear un estado o bando que solo se distinga por el tono.
- **Do**: usar latón solo para la acción principal, la fase activa y la selección. **Don't**: usar latón como decoración ni para los neutrales del mapa.
- **Do**: dibujar desde los datos (hexes y lados) todo lo que cambia en partida: control, frente, ciudades, fichas y resaltados. **Don't**: hornear nada de eso en una imagen. El único raster es el relieve de fondo.
- **Do**: mantener 44 dp de objetivo táctil, también al tocar hexes. **Don't**: permitir jugar (seleccionar fichas) en zoom estratégico.
- **Do**: dejar al menos un 30 % de holgura en el ancho de los textos. **Don't**: fijar anchos al texto en español.
- **Do**: añadir cada fuente, icono o textura a la tabla de créditos. **Don't**: usar recursos sin licencia comercial clara.
- **Don't**: usar esvástica, runas SS, águilas de régimen, fasces, hoz y martillo ni otra simbología prohibida o de régimen, ni siquiera «histórica». Revisar con las políticas de las tiendas y la ley alemana (StGB §86a) antes de añadir cualquier emblema.
- **Don't**: copiar tableros, fichas, tablas o textos de juegos existentes, ni imitar el estilo reconocible de otro juego comercial.
- **Do**: contraste de texto ≥ 4,5:1 (≥ 3:1 en cifras de 24 sp o más) y de controles ≥ 3:1. **Don't**: poner texto gris sobre tintes del mapa sin halo.
