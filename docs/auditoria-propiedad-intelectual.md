# Auditoría de propiedad intelectual

Revisión de lo que se publicaría con el juego (app, tiendas y repositorio público), bloque a bloque,
para comprobar que todo es propio o de terceros con una licencia que permite usarlo. El criterio está
en el [ADR 0045](decisiones/0045-identidad-y-propiedad-intelectual.md) y el inventario de licencias, en
[Créditos y licencias de terceros](creditos-y-licencias.md).

Fecha: 2026-12-22. No es un dictamen jurídico: es la revisión del propio proyecto antes de publicar.

## Criterio

- **Propio:** lo diseña y escribe el proyecto. Las mecánicas de juego (mover por hexes, zonas de
  control, combate por tiradas, refuerzos por turno) son ideas y se pueden usar. Lo que no se usa es la
  expresión de nadie: textos, gráficos, tableros, fichas, tablas o selecciones de otros juegos. El
  material propio se diseña desde la historia y las mecánicas, no desde el material de referencia que
  se haya consultado.
- **Tercero con licencia:** material ajeno cuya licencia permite usarlo y redistribuirlo, cumpliendo lo
  que exija.
- **Pendiente:** propio, pero le falta algo antes de publicar (un criterio documentado, una versión
  final o un nombre definitivo).

## Resultado

| Bloque | Dónde | Clasificación | Notas |
|---|---|---|---|
| Geometría del tablero: costa, lagos, ríos, cordilleras | `data/maps/europe-1939.json`, generado por `tools/mapgen/` | Propio sobre datos de terceros con licencia | Rejilla y ajuste a hexes propios sobre Natural Earth 5.1.2 (dominio público) |
| Relieve del fondo | `ui/.../files/relief/` | Tercero con licencia | Baldosas derivadas del ráster de Natural Earth 2.0.0 (dominio público) |
| Territorios, fronteras de 1939, ciudades, estrechos, aeropuertos | `tools/mapgen/europe1939.py`, `tools/mapgen/europe-1939.retouches.json` | Propio | Datos de diseño escritos desde conocimiento histórico general; las coordenadas son hechos geográficos |
| Catálogo de naciones y fichas por tipo | `data/catalogs/europe-1939.json` | Propio | Cifras del diseño del juego |
| Despliegue inicial y tabla de refuerzos | `data/setup/`, [diseño de los refuerzos](diseno-refuerzos.md) | Propio | Cifras con criterio documentado |
| Reglamentos Clásico y Avanzado (parámetros) | `data/rulesets/` | Propio | Mecánicas expresadas como configuración |
| Ciudades objetivo del reglamento Avanzado | `cityVictory` de `data/rulesets/europe-1939-advanced.json` | **Pendiente** | Selección pendiente de un criterio propio documentado: [#132](https://github.com/jesuslcorominas/wwii/issues/132) |
| Texto del reglamento integrado y ayudas del tablero | `ui/.../values*/rulebook.xml` | Propio | Redactado desde la configuración del reglamento ([ADR 0037](decisiones/0037-reglamento-y-ayuda-desde-las-reglas.md)) |
| Textos de la interfaz | `ui/.../values*/strings.xml`, `androidApp/.../strings.xml` | Propio | Salvo el nombre provisional (fila de abajo) |
| Escenarios | Motor ([ADR 0039](decisiones/0039-escenarios-en-el-motor.md)), `docs/diseno/map/escenario-*.svg` | Propio | Regiones y fechas históricas; recorte y condiciones del diseño del juego |
| Fichas (SVG) | `docs/diseno/counters/` | Propio | Generadas por `docs/diseno/tools/counters.py`: formas por bando y emblemas propios |
| Mapa de referencia de estilo | `docs/diseno/map/europa-referencia.svg` | Propio sobre datos de terceros con licencia | `docs/diseno/tools/map.py` sobre Natural Earth 1:50m |
| Guía visual, tokens, paleta, mocks y exportaciones | `docs/diseno/` | Propio | Los mocks HTML cargan las fuentes desde Google Fonts por URL; son documentación y no viajan con la app |
| Fuentes | `ui/.../font/` | Tercero con licencia | Barlow Condensed e Inter, SIL OFL 1.1, con su licencia en la app |
| Bibliotecas | Dependencias de Gradle | Tercero con licencia | Apache 2.0 y BSD-3; falta mostrar sus avisos en la app: [#133](https://github.com/jesuslcorominas/wwii/issues/133) |
| Icono de la app | (sin icono final) | **Pendiente** | Borrador en el lienzo de diseño (lámina `Icono`); se cierra con el nombre definitivo |
| Nombre provisional «WWII» | `app_name`, título de la ventana de escritorio y de la página web | **Pendiente** | Se sustituye por «Mesa de Mando: WWII» en la PR de renombrado ([ADR 0045](decisiones/0045-identidad-y-propiedad-intelectual.md)) |
| Código | Todo el repositorio | Propio | Todos los derechos reservados ([ADR 0008](decisiones/0008-repo-publico-todos-los-derechos-reservados.md)) |

## Pendientes antes de publicar

1. Documentar un criterio propio para las ciudades objetivo del Avanzado y rehacer la selección con
   él ([#132](https://github.com/jesuslcorominas/wwii/issues/132)).
2. Mostrar en la app las licencias y los avisos de las bibliotecas
   ([#133](https://github.com/jesuslcorominas/wwii/issues/133)).
3. Renombrar la app y sus identificadores al nombre definitivo, y hacer el icono final.
4. Repetir la búsqueda de marcas del nombre definitivo (ver el [ADR 0045](decisiones/0045-identidad-y-propiedad-intelectual.md)).

## Cómo se mantiene

- Lo que entra en el repo es propio o trae su licencia, y si es de terceros se apunta en
  [Créditos y licencias de terceros](creditos-y-licencias.md) en la misma PR.
- Un dato nuevo que sea una selección o una tabla (ciudades, cifras, calendario) lleva su criterio
  documentado, como el de [los refuerzos](diseno-refuerzos.md).
- El material que se consulte como referencia no se versiona, no se cita en el repositorio y no se
  transcribe.
