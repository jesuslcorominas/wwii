# Paquete de diseño para desarrollo

Punto de entrada para quien implemente la UI. Manda `DESIGN.md`. Este fichero dice dónde está cada
cosa y para qué issue sirve.

- **Lienzo estático**: `export/index.html`. Un PNG por artboard, agrupados en las cuatro páginas del
  lienzo (Pantallas, Navegación y esqueletos, Componentes, y Arte y estilo), con enlaces entre
  pantallas. En GitHub se ve en `export/README.md`.
- **Fuentes del lienzo**: `mocks/*.dc.html` y `mocks/canvas.json`. Son HTML con estilos en línea, así
  que los colores, las medidas y los textos se leen directamente del fichero. El lienzo interactivo
  de Claude (con Play para recorrer las pantallas) se publica desde aquí y es privado de su dueño.
- **Tokens**: `tokens/tokens.json` (DTCG), generado desde la cabecera de `DESIGN.md`. El tema de Compose
  debe salir de ahí, no de copiar hexadecimales.
- **Navegación**: `navegacion.md` (Mermaid) y el artboard `Navegacion`.
- **Arte**: `counters/` (fichas SVG), `map/` (mapa de referencia y escenarios).

Cifras, turnos, nombres de jugador y tiradas de los mocks son ilustrativos. Las reglas (factores,
apilamiento, condiciones de victoria) las fija el reglamento, no el diseño.

## Pantallas

| Pantalla | Artboard | Formato | Issues |
|---|---|---|---|
| Splash | `Splash`, `Icono` | Sistema | #23, #31 |
| Menú principal | `Main` | Móvil vertical | #23 |
| Nueva partida | `NuevaPartida`, `MenuTablet` | Móvil, tablet | #23, #28 |
| Ficha de escenario | `FichaEscenario` | Móvil vertical | #28, #29 |
| Partidas online | `MisPartidas` | Móvil vertical | #41, #46 |
| Buscar rival | `BuscarRival` | Móvil vertical | #43 |
| Partida privada (crear) | `CrearPrivada` | Móvil vertical | #42, #45 |
| Sala de espera | `SalaEspera` | Móvil vertical | #42 |
| Reglamento y tutorial | `Tutorial` | Móvil vertical | #27 |
| Ajustes | `Ajustes` | Móvil vertical | #23, #34 |
| Perfil y cuenta | `Perfil` | Móvil vertical | #39 |
| Carga de partida | `CargaPartida` | Horizontal | #24 |
| Despliegue inicial | `Despliegue` | Horizontal | #15, #21 (D16) |
| Tablero · movimiento | `Tablero`, `TableroVertical` | Horizontal, vertical | #18, #19, #22 |
| Detalle de hex | `DetalleHex` | Horizontal | #22 |
| Refuerzos | `Refuerzos` | Horizontal | #15, #21 |
| Declarar combate y combate | `DeclararCombate`, `Combate` | Horizontal | #20 |
| Transporte | `Transporte` | Horizontal | #13, #19 |
| Menú de partida | `MenuPartida` | Horizontal | #24, #27 |
| Objetivos | `Objetivos` | Horizontal | #17, #22 |
| Resumen de cambio de turno | `ResumenTurno` | Horizontal | #14, #16 |
| Turno de la IA | `TurnoIA` | Horizontal | #25 |
| Turno del rival | `TurnoRival` | Horizontal | #41 |
| Pasa el dispositivo | `PasaDispositivo` | Horizontal | #26 |
| Fin de partida | `FinPartida` | Móvil vertical | #17, #23 |

La vista estratégica no es una pantalla: son los niveles de zoom del tablero (tabla en `DESIGN.md`).

## Componentes y láminas

| Lámina | Contenido |
|---|---|
| `Botones` | Primario, secundario, terciario, peligro e icono, con sus estados |
| `Controles` | Campo de texto, interruptor, deslizador, segmentado, selector de bando, filas, chips y plazos |
| `Contenedores` | Tarjeta de partida, diálogos, hoja inferior, snackbar, banner y ayuda del mapa |
| `Progreso` | Indicadores, progreso lineal, esqueletos de carga, fases, turno, probabilidad y dados |
| `Estados` | Vacío, error y sin conexión |
| `Avisos` | Los seis avisos online de #46, dentro de la app y como notificación push |
| `HudMapa` | HUD, estados de hex, flechas y fichas en el mapa |
| `Esqueletos` | Regiones y medidas de los cinco formatos de pantalla |
| `Icono` | Icono de la app, capas adaptativas, monocromo, notificación y splash |
| `Paleta`, `Fichas`, `Mapa`, `Escenarios` | Arte aprobado en D6 y D8 |

## Pendiente fuera del diseño

- Notificaciones push: dependen de Cloud Functions (plan Blaze). El diseño está listo en `Avisos`.
- Lista de hexes de cada escenario: #29.
- Nombre del juego: el icono y el splash usan «WWII» como texto provisional.
- Botones de inicio de sesión de Google y Apple: se usan los oficiales de cada SDK. Los mocks solo
  marcan su sitio.
