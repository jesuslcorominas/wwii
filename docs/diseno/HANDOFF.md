# Paquete de diseño para desarrollo

Punto de entrada para quien implemente la UI. Manda `DESIGN.md`. Este fichero dice dónde está cada
cosa y para qué issue sirve.

- **Lienzo estático**: `export/index.html`. Un PNG por artboard, agrupados en las cuatro páginas del
  lienzo (Pantallas, Navegación y esqueletos, Componentes, y Arte y estilo), con enlaces entre
  pantallas. En GitHub se ve en `export/README.md`.
- **Fuentes del lienzo**: `mocks/*.dc.html` y `mocks/canvas.json`. Son HTML con estilos en línea, así
  que los colores, las medidas y los textos se leen directamente del fichero. El prototipo navegable
  (con Play para recorrer las pantallas) se publica desde estas fuentes.
- **Tokens**: `tokens/tokens.json` (DTCG), generado desde la cabecera de `DESIGN.md`. El tema de Compose
  debe salir de ahí, no de copiar hexadecimales. Las medidas van en `px` con su unidad de Compose
  (`dp`, `sp`, `em`) al lado: ver `tokens/README.md`. Sigue DTCG 2025.10 y la CI lo valida con
  `tools/validate_tokens.py`.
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

## Decisiones citadas

`DESIGN.md` y los mocks citan decisiones del registro del proyecto por número. En resumen:

| Decisión | Qué fija |
|---|---|
| D5 | Rejilla: hex pointy-top de 110 km sobre Lambert cónica conforme (paralelos 38° y 62°, meridiano 18° E). |
| D6 | Estilo visual aprobado: paleta y forma por bando, fichas, estilo de mapa y mocks; `DESIGN.md` pasa a ser la guía. |
| D8 | Símbolo de tipo de ficha: silueta detallada y maciza, igual para todas las naciones. |
| D10 | Regla de lados: en dos paneles, el mapa a la izquierda y los controles a la derecha. |
| D11 | Territorios de 1939: uno por nación, con colonias y posesiones aparte. |
| D12 | Las ciudades tienen un id estable; nada se refiere a ellas por el nombre visible. |
| D13 | Ajuste de D5 y D11: rejilla final de 42 × 49 (1140 hexes de tierra, 278 ciudades) y 8 estrechos. |
| D14 | Formato del id de ciudad y lista de las 36 ciudades objetivo. |
| D15 | Fondo del tablero: relieve sombreado de Natural Earth en baldosas, con las capas del juego en vectorial encima. |
| D16 | El despliegue inicial es una fase de juego: cada bando coloca sus fichas en su territorio. |
| D21 | El paquete de diseño vive en el repo, en `docs/diseno/`. |

## Pendiente fuera del diseño

- Notificaciones push: dependen de Cloud Functions (plan Blaze). El diseño está listo en `Avisos`.
- Lista de hexes de cada escenario: #29.
- Nombre del juego: el icono y el splash usan «WWII» como texto provisional.
- Botones de inicio de sesión de Google y Apple: se usan los oficiales de cada SDK. Los mocks solo
  marcan su sitio.
