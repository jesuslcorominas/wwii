# Créditos y licencias de terceros

Inventario de lo que el juego usa y no es propio, con la licencia de cada cosa y lo que exige al
distribuir la app. El resto del material es propio y está bajo la licencia del repositorio
([LICENSE](../LICENSE), todos los derechos reservados); la clasificación completa está en la
[auditoría de propiedad intelectual](auditoria-propiedad-intelectual.md).

Fecha del inventario: 2026-12-22, con las versiones de `gradle/libs.versions.toml` de ese día.

## Lo que se distribuye con la app

### Bibliotecas

Sale del grafo de dependencias de runtime de cada lanzador (`releaseRuntimeClasspath` de
`:androidApp`, `runtimeClasspath` de `:desktopApp` y `wasmJsRuntimeClasspath` de `:webApp`). iOS usa
las mismas bibliotecas de Kotlin y Compose, compiladas a nativo.

| Grupo | Componentes | Plataformas | Licencia |
|---|---|---|---|
| Kotlin | `kotlin-stdlib` | Todas | Apache 2.0 |
| kotlinx | coroutines, serialization (core y json), datetime, atomicfu, browser (web) | Todas | Apache 2.0 |
| Compose Multiplatform | runtime, foundation, ui, animation, material, material3, components-resources, ui-backhandler y sus módulos internos | Todas | Apache 2.0 |
| AndroidX | activity, annotation, arch.core, collection, compose (Android), core, customview, emoji2, graphics, interpolator, lifecycle, navigationevent, profileinstaller, savedstate, startup, tracing, versionedparcelable, window, autofill, concurrent; y las variantes multiplataforma de JetBrains de lifecycle, savedstate y navigationevent | Android (las variantes multiplataforma, en todas) | Apache 2.0 |
| Guava | `listenablefuture` (dependencia de AndroidX) | Android | Apache 2.0 |
| JetBrains | `annotations`, `jbr-api` (escritorio) | Android, escritorio | Apache 2.0 |
| JSpecify | `jspecify` | Android, escritorio | Apache 2.0 |
| Skiko | `skiko` y su runtime nativo o Wasm por plataforma | Escritorio, web, iOS | Apache 2.0 |
| Skia | Motor gráfico que Skiko lleva compilado dentro | Escritorio, web, iOS | BSD-3-Clause |
| Componentes de terceros de Skia | Bibliotecas que Skia compila con él (texto, Unicode, imágenes, compresión) | Escritorio, web, iOS | Licencias permisivas propias de cada una; la lista exacta por versión de Skiko está pendiente (ver más abajo) |

### Fuentes

| Fuente | Ficheros | Licencia | Texto de la licencia |
|---|---|---|---|
| Barlow Condensed (The Barlow Project Authors) | `font/barlow_condensed_bold.ttf`, `font/barlow_condensed_semibold.ttf` | SIL Open Font License 1.1 | `files/licenses/barlow-condensed-OFL.txt` |
| Inter (The Inter Project Authors) | `font/inter_variable.ttf` | SIL Open Font License 1.1 | `files/licenses/inter-OFL.txt` |

Las rutas son relativas a `ui/src/commonMain/composeResources/`.

### Datos geográficos

| Fuente | Uso | Licencia |
|---|---|---|
| [Natural Earth](https://www.naturalearthdata.com/) 5.1.2, vectorial 1:50m (tierra, países y lagos) y 1:10m (ríos y regiones físicas) | Costa, lagos, ríos y cordilleras del tablero (`data/maps/`, generado por `tools/mapgen/`) | Dominio público |
| Natural Earth ráster 2.0.0 1:10m, «Cross Blended Hypso with Shaded Relief and Water» y «Shaded Relief» | Relieve del fondo del tablero (`files/relief/`) y detección de montañas en `tools/mapgen/` | Dominio público |
| Natural Earth 1:50m | Mapa de referencia de estilo de `docs/diseno/map/` (solo documentación) | Dominio público |

Natural Earth no exige atribución, pero la sugiere: «Made with Natural Earth». El manifiesto de las
baldosas la lleva y la app la muestra.

## Lo que exige cada licencia

- **Apache 2.0.** Quien redistribuye la biblioteca, también compilada dentro de una app, tiene que
  entregar una copia de la licencia, conservar los avisos de copyright y de atribución y, si la
  biblioteca trae fichero `NOTICE`, reproducir su contenido en la documentación o en una pantalla de
  la app. No exige publicar el código propio.
- **BSD-3-Clause (Skia).** Reproducir el aviso de copyright, la lista de condiciones y la exención de
  garantía en la documentación o en los materiales que acompañan a la distribución. No permite usar
  el nombre de los autores para promocionar el producto.
- **SIL OFL 1.1 (fuentes).** La fuente puede ir embebida en la app. Hay que acompañarla del aviso de
  copyright y de la licencia, no venderla por separado y no usar el nombre reservado de la fuente en
  versiones modificadas (aquí no se modifica).
- **Dominio público (Natural Earth).** Ninguna obligación; se atribuye por cortesía.

## Estado en la app

La pantalla **Ajustes › Créditos y licencias** muestra hoy:

- Las dos fuentes, con el texto completo de la licencia OFL.
- Natural Earth, como fuente de la geografía y el relieve.

**Todavía no lista las bibliotecas de código abierto** (Apache 2.0, BSD-3 y los componentes de Skia)
ni sus avisos. Hasta que lo haga no se cumple lo que piden esas licencias al distribuir. Está
pendiente en [#133](https://github.com/jesuslcorominas/wwii/issues/133): generar el listado desde
Gradle para que no se desfase, añadir los avisos de los componentes nativos que no salen del grafo
de Gradle y mostrarlo en esa pantalla. Hay que resolverlo antes de la primera publicación en tiendas.

## Solo build y CI (no se distribuye)

No viajan con la app, así que sus licencias no imponen avisos en ella:

| Herramienta | Uso | Licencia |
|---|---|---|
| Gradle y su wrapper | Build | Apache 2.0 |
| Android Gradle Plugin | Build de Android | Apache 2.0 |
| Plugins de Kotlin (multiplatform, jvm, serialization, compose) y de Compose Multiplatform | Build | Apache 2.0 |
| ktlint-gradle y ktlint | Lint | MIT |
| Kover | Cobertura | Apache 2.0 |
| Python 3, biblioteca estándar | `tools/mapgen/`, `docs/diseno/tools/` | PSF License |
| Pillow | Imagen de referencia del mapa (`--reference`, opcional) en `tools/mapgen/` y exportación del lienzo de diseño en `docs/diseno/tools/export.py` | MIT-CMU (HPND) |
| PyYAML | Validación de tokens en la CI | MIT |
| Acciones de GitHub | CI | Las de cada acción; se ejecutan en los runners, no se redistribuyen |

## Escritorio empaquetado

Si el instalador de escritorio lleva un runtime de Java (JDK recortado con `jlink`), ese runtime se
redistribuye. OpenJDK y JetBrains Runtime usan GPLv2 con Classpath Exception: el runtime puede ir con
una app de licencia propia, pero hay que incluir su licencia y sus avisos (están en el directorio
`legal/` del propio runtime) y ofrecer su código fuente o indicar dónde obtenerlo. Se revisa al
empaquetar el escritorio y se añade a #133.

## Cómo mantener este inventario

- Al añadir o subir una dependencia de runtime, comprobar su licencia y si trae `NOTICE`, y
  actualizar la tabla de este documento en la misma PR.
- Una dependencia con licencia copyleft (GPL, LGPL, MPL…) o sin licencia no entra sin decidirlo antes
  en un ADR.
- Las herramientas de build no hace falta listarlas una a una, salvo que pasen a distribuirse.
