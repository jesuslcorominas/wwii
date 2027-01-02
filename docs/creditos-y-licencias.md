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
| Componentes de terceros de Skia | Lo que Skia m150 (el de Skiko 0.150.2) compila con él: expat, FreeType, HarfBuzz, ICU, libjpeg-turbo, libpng, libwebp, zlib, Wuffs y PartitionAlloc; PIEX y DNG SDK (no en web); Perfetto (escritorio) | Escritorio, web, iOS | MIT, FreeType License, «Old MIT», Unicode v3, IJG/BSD-3/zlib, libpng v2, BSD-3, zlib, Apache 2.0 y DNG SDK License |

### Fuentes

| Fuente | Ficheros | Licencia | Texto de la licencia |
|---|---|---|---|
| Barlow Condensed (The Barlow Project Authors) | `font/barlow_condensed_bold.ttf`, `font/barlow_condensed_semibold.ttf` | SIL Open Font License 1.1 | `files/licenses/barlow-condensed-OFL.txt` |
| Inter (The Inter Project Authors) | `font/inter_variable.ttf` | SIL Open Font License 1.1 | `files/licenses/inter-OFL.txt` |
| Mesa de Mando Titulares, recorte de Playfair Display (The Playfair Display Project Authors) | `font/newspaper_headline.ttf` | SIL Open Font License 1.1 | `files/licenses/newspaper-headline-OFL.txt` |

Las rutas son relativas a `ui/src/commonMain/composeResources/`. El recorte se genera con
[`tools/fonts/`](../tools/fonts/README.md).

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
  versiones modificadas. Barlow Condensed e Inter van sin modificar. La de los titulares es un recorte de
  Playfair Display, que reserva su nombre, y por eso lleva otro.
- **Dominio público (Natural Earth).** Ninguna obligación; se atribuye por cortesía.

## Estado en la app

La pantalla **Ajustes › Créditos y licencias** muestra:

- Las tres fuentes, con el texto completo de la licencia OFL.
- Natural Earth, como fuente de la geografía y el relieve.
- Las bibliotecas que se distribuyen, agrupadas por licencia: cada licencia se despliega con sus
  bibliotecas (nombre, versión y plataformas), los avisos propios y su texto completo.

### Cómo se genera el listado de bibliotecas

El listado no se escribe a mano ni se versiona: lo genera el build de `:ui` y entra en la app como el
recurso `files/licenses/libraries.json`.

1. El plugin de Gradle AboutLibraries (`com.mikepenz.aboutlibraries.plugin`) lee el nombre, la versión
   y la licencia de cada dependencia en sus POM, sin red (`offlineMode`, sin consultas a GitHub).
2. Lo que el plugin no puede sacar está en `ui/licenses/`:
   - `licenses/`: el texto de cada licencia, uno por fichero. En modo offline el plugin no los descarga.
   - `libraries/`: lo que no sale del grafo de Gradle: Skia y sus componentes, el runtime Java del
     instalador de escritorio y el runtime AWT de Skiko, que es distinto en cada sistema operativo.
   - `extras.json`: las plataformas de lo que añaden los lanzadores y no está en el grafo de `:ui`, el
     módulo del que toma la versión el runtime AWT de Skiko y los avisos propios de algunas entradas.
3. La tarea `generateLibraryLicenses` deja solo lo que distribuye cada destino. Recorre el grafo de
   runtime de Android, escritorio, web e iOS, con lo que quedan fuera las dependencias de test, y anota
   las plataformas de cada biblioteca. Los BOM no se listan, porque solo fijan versiones. Falla si una
   biblioteca no tiene licencia, si la licencia no tiene su texto en `ui/licenses/licenses/` o si un
   módulo del grafo no tiene definición.
4. `checkLicenseCoverage`, en `:desktopApp` y en `:androidApp`, falla si el lanzador distribuye un
   módulo de Maven que no está en el listado para su plataforma. Va enganchada a `check` y la CI de PR
   la ejecuta en el paso que compila los lanzadores. La web no añade dependencias propias, así que no la
   necesita.

El listado lleva el módulo común de cada biblioteca multiplataforma (`ui`) y no el de cada plataforma
(`ui-desktop`): las dos tareas los relacionan con lo que dice el grafo de Gradle, no por el nombre. La
excepción son los módulos de Compose Desktop y de Skiko que llevan el sistema y la arquitectura en el
nombre (`skiko-awt-runtime-linux-x64`), a los que `checkLicenseCoverage` quita ese sufijo. Un sistema o
una arquitectura que no conoce hacen fallar la comprobación.

Para ver el resultado: `./gradlew :ui:generateLibraryLicenses` y abrir
`ui/build/generated/licenses/libraries.json`.

## Solo build y CI (no se distribuye)

No viajan con la app, así que sus licencias no imponen avisos en ella:

| Herramienta | Uso | Licencia |
|---|---|---|
| Gradle y su wrapper | Build | Apache 2.0 |
| Android Gradle Plugin | Build de Android | Apache 2.0 |
| Plugins de Kotlin (multiplatform, jvm, serialization, compose) y de Compose Multiplatform | Build | Apache 2.0 |
| ktlint-gradle y ktlint | Lint | MIT |
| Kover | Cobertura | Apache 2.0 |
| AboutLibraries (plugin de Gradle) | Listado de licencias de las bibliotecas | Apache 2.0 |
| Python 3, biblioteca estándar | `tools/mapgen/`, `docs/diseno/tools/` | PSF License |
| Pillow | Imagen de referencia del mapa (`--reference`, opcional) en `tools/mapgen/` y exportación del lienzo de diseño en `docs/diseno/tools/export.py` | MIT-CMU (HPND) |
| PyYAML | Validación de tokens en la CI | MIT |
| Acciones de GitHub | CI | Las de cada acción; se ejecutan en los runners, no se redistribuyen |

## Escritorio empaquetado

Los instaladores de escritorio llevan un runtime de Java recortado con `jlink`, sacado del JDK con el
que se empaqueta: Eclipse Temurin 17, en `desktop-packages.yml`. Ese runtime se redistribuye. OpenJDK
usa GPLv2 con Classpath Exception: puede ir con una app de licencia propia, pero hay que incluir su
licencia y sus avisos y ofrecer su código fuente o decir dónde obtenerlo. La pantalla de créditos lo
lista con su licencia y con la dirección del código fuente
([adoptium/jdk17u](https://github.com/adoptium/jdk17u)). Los avisos de sus componentes van en el
directorio `legal/` del propio runtime, dentro del instalador.

## Cómo mantener este inventario

- Al añadir o subir una dependencia de runtime, comprobar su licencia y si trae `NOTICE`, y
  actualizar la tabla de este documento en la misma PR. El listado de la app se actualiza solo. Si la
  dependencia trae una licencia que no está en `ui/licenses/licenses/`, el build falla hasta que se
  añade su texto. Si la añade un lanzador y no está en el listado, falla `checkLicenseCoverage`
  hasta que se añade a `ui/licenses/libraries/` o a `ui/licenses/extras.json`.
- Al subir Skiko, mirar qué Skia lleva (`dependencies.skia` en `skiko/gradle.properties` de su
  repositorio) y, en el `DEPS` de esa etiqueta en el fork del que se compila
  ([JetBrains/skia](https://github.com/JetBrains/skia)), las revisiones de sus componentes. Las actuales
  salen del `DEPS` de `m150-a3f509bf52`. Actualizar la versión de
  las entradas `native:*` de `ui/licenses/libraries/` y, si alguna licencia cambia, su texto en
  `ui/licenses/licenses/`.
- Al cambiar el JDK con el que se empaqueta el escritorio, actualizar `runtime-eclipse-temurin.json` y
  su aviso en `ui/licenses/extras.json`.
- Una dependencia con licencia copyleft (GPL, LGPL, MPL…) o sin licencia no entra sin decidirlo antes
  en un ADR.
- Las herramientas de build no hace falta listarlas una a una, salvo que pasen a distribuirse.
