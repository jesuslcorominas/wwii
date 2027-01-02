# Mesa de Mando: WWII

> **Nombre.** El juego se llama «Mesa de Mando: WWII»: «Mesa de Mando» es la marca y «WWII», el
> conflicto ([ADR 0045](docs/decisiones/0045-identidad-y-propiedad-intelectual.md)). El motor común vive en
> `com.jesuslcorominas.mesademando` y la app en `com.jesuslcorominas.mesademando.wwii`.

Juego de estrategia por turnos sobre la Segunda Guerra Mundial en Europa y el norte de África
(1939-1945), para Android, iOS, web y escritorio.

Se juega sobre un mapa hexagonal con hasta cuatro jugadores en tres bandos: el Eje, los Aliados
Occidentales y la URSS. Cada partida elige uno de dos reglamentos: **Clásico**, más sencillo, y
**Avanzado**, con más detalle. Habrá dos formas de jugar: la campaña completa de 18 turnos y
escenarios cortos de 4 a 6 turnos centrados en una región concreta.

> **Juego original.** Este proyecto está inspirado en las mecánicas de los wargames clásicos de
> tablero, pero el nombre, el mapa, los gráficos, los textos de las reglas y las tablas son propios.
> No usa marcas, tableros, fichas ni textos de ningún juego publicado.

## Estado

En desarrollo temprano. Hoy el repo contiene el esqueleto del proyecto: el motor (`core`) y la
interfaz (`ui`) arrancan en las cuatro plataformas con una pantalla de prueba, y la CI está en marcha.
El motor ya tiene el modelo del mapa hexagonal, el mapa de Europa y el norte de África de 1939, el
catálogo de naciones y fichas, el despliegue inicial con la tabla de refuerzos, el estado de partida,
el reglamento configurable, la secuencia de turnos, la diplomacia, el movimiento, el combate, la
conquista y el transporte naval y aéreo. Todavía no se puede jugar: faltan la victoria, la IA y la
interfaz.

La hoja de ruta está en los [hitos de GitHub](https://github.com/jesuslcorominas/wwii/milestones):

| Hito | Contenido |
|---|---|
| M0 · Fundamentos | Proyecto, CI, mapa y datos base |
| M1 · Motor de reglas | Reglas completas en `core` con ambos reglamentos |
| M2 · Partida contra la IA (MVP) | Juego completo en local contra la IA y hotseat |
| M3 · Escenarios | Modo rápido por escenarios y equilibrio de la campaña |
| M4 · Publicación | Identidad, arte, Firebase base y publicación en tiendas |
| M5 · Multijugador online | Partidas online asíncronas por código y aleatorias |

Los cambios por versión se recogen en el [CHANGELOG](CHANGELOG.md).

## Plataformas

| Plataforma | Lanzador | Estado |
|---|---|---|
| Android (8.0, API 26, o superior) | `androidApp` | Prioritaria |
| iOS (18.5 o superior) | `iosApp` (proyecto Xcode) | Prioritaria |
| Web (Kotlin/Wasm, navegador moderno) | `webApp` | Después |
| Escritorio (JVM: macOS, Windows, Linux) | `desktopApp` | Después |

## Requisitos

- **JDK 17.** Gradle lo usa como toolchain; el wrapper (`./gradlew`) descarga Gradle por sí mismo.
- **Android SDK** con la plataforma 37 (Android Studio lo instala). Si no usas Android Studio, crea
  `local.properties` en la raíz con `sdk.dir=<ruta al SDK>`.
- **Xcode** con un simulador de iOS 18.5 o superior, solo para iOS y solo en macOS.
- **Chrome**, para los tests del motor en Wasm (corren en Chrome sin interfaz).

Versiones de Kotlin, Compose Multiplatform y del resto de dependencias: en
[`gradle/libs.versions.toml`](gradle/libs.versions.toml).

## Compilar y ejecutar

Todos los comandos se lanzan desde la raíz del repo.

```bash
./gradlew build
```

Compila todos los targets y pasa los tests y el lint de Android. Las primeras ejecuciones tardan porque
descargan dependencias y la toolchain de Kotlin/Native.

### Android

Con un emulador arrancado o un dispositivo conectado:

```bash
./gradlew :androidApp:installDebug
```

Solo el APK de depuración (queda en `androidApp/build/outputs/apk/debug/`):

```bash
./gradlew :androidApp:assembleDebug
```

### iOS

Abre `iosApp/iosApp.xcodeproj` en Xcode y ejecuta el esquema `iosApp` en un simulador. La fase
"Compile Kotlin Framework" del proyecto compila el módulo `ui` como framework (`MesaDeMandoUi`) con
`:ui:embedAndSignAppleFrameworkForXcode`, así que no hace falta lanzar Gradle antes.

Desde la terminal, sin firmar y para el simulador:

```bash
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Debug -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO build
```

Para instalarla en un simulador concreto, compila con
`-destination 'platform=iOS Simulator,name=<dispositivo>'` e instala con
`xcrun simctl install booted <ruta a MesaDeMando-WWII.app>`.

### Escritorio

```bash
./gradlew :desktopApp:run
```

### Editor del mapa

Herramienta interna de escritorio para revisar y probar mapas (no se distribuye):

```bash
./gradlew :mapeditor:run
```

Con un mapa ya existente: `./gradlew :mapeditor:run --args="<ruta al mapa>.json"`. Uso en
[docs/editor-mapa.md](docs/editor-mapa.md).

El mapa de `data/maps/` no se edita aquí: lo genera `tools/mapgen` (ADR 0012). Un retoque hecho en el
editor dura si se exporta al fichero de retoques que aplica el generador (ADR 0041).

### Regenerar el mapa

El mapa de `data/maps/` lo genera `tools/mapgen/mapgen.py` (Python 3, sin dependencias) a partir de
Natural Earth 5.1.2, que no se versiona. Los pasos (descarga, checksums y generación) están en
[docs/mapa-europa-1939.md](docs/mapa-europa-1939.md#regenerar).

### Web

```bash
./gradlew :webApp:wasmJsBrowserDevelopmentRun
```

Sirve la app en <http://localhost:8080>.

### Tests, lint y cobertura

```bash
./gradlew :core:allTests
```

Pasa los tests del motor en JVM, simulador de iOS y Wasm. `./gradlew :core:jvmTest` es lo más rápido
para iterar. Los del editor del mapa: `./gradlew :mapeditor:test`. Los de la interfaz, que prueban la
lógica del tablero (geometría, baldosas, cámara, capas y estilo) con los datos reales:
`./gradlew :ui:jvmTest`. Los de la partida online: `./gradlew :online:allTests`.

```bash
./gradlew ktlintCheck
```

Es el mismo lint que la CI; `./gradlew ktlintFormat` corrige lo que puede.

```bash
./gradlew koverHtmlReport
```

Genera la cobertura del motor y del módulo online en `build/reports/kover/html/index.html` (`koverXmlReport` genera el XML
que lee la CI).

### Rendimiento del tablero

En el tablero, la tecla `F` muestra los fps y la `B` lanza un recorrido fijo de cámara que mide fps
medios, p95 y fotogramas perdidos. Para lanzarlo al abrir la app: `env WWII_BENCHMARK=1 ./gradlew
:desktopApp:run` en escritorio, `?benchmark` en la URL de la web, el extra `benchmark` del intent en
Android (con el tipo de build `benchmark`, el release firmado con la clave de debug, que no se publica)
y la variable `WWII_BENCHMARK=1` en iOS. Procedimiento completo y resultados en
[Rendimiento del tablero](docs/rendimiento-tablero.md).

## Estructura

```
core/         Motor del juego en Kotlin puro (solo commonMain): sin Compose, Firebase ni APIs de plataforma
online/       Partida online: interfaces, replay y veredicto, y un repositorio en memoria. Sin Firebase
services/     Interfaces de los servicios externos (errores, analítica, configuración remota) e implementación local
ui/           Pantallas en Compose Multiplatform, compartidas por todas las plataformas
androidApp/   Lanzador de Android
iosApp/       Lanzador de iOS (proyecto Xcode, no es módulo de Gradle)
desktopApp/   Lanzador de escritorio (JVM)
webApp/       Lanzador web (Kotlin/Wasm)
mapeditor/    Editor del mapa: herramienta interna de escritorio (JVM), no se distribuye
data/         Datos del juego (mapa, catálogo de naciones, despliegue y refuerzos, escenarios, reglamentos, tutorial)
data-test/   Datos que solo usan los tests (escenario de prueba); la app no los copia
tools/mapgen/ Generador del mapa a partir de Natural Earth (Python, sin dependencias)
docs/         Arquitectura, registro de decisiones y diseño (docs/diseno)
```

`ui` depende de `core` y de `services`, y cada lanzador depende de `ui`; `online` y `mapeditor` dependen solo de
`core`, y ni `core` ni `services` dependen de nada del proyecto. El
detalle, en [docs/arquitectura.md](docs/arquitectura.md).

## Documentación

- [Arquitectura](docs/arquitectura.md): módulos, motor determinista, reglamentos y capa de datos.
- [Mapa: modelo y formato JSON](docs/formato-mapa.md): coordenadas, territorios, formato del fichero
  del mapa y validación.
- [Editor del mapa](docs/editor-mapa.md): cómo revisar y probar un mapa sobre una imagen de referencia.
- [Mapa de Europa y norte de África, 1939](docs/mapa-europa-1939.md): contenido del mapa real, cómo
  regenerarlo, decisiones de diseño, fuentes y licencias.
- [Catálogo de naciones: modelo y formato JSON](docs/formato-catalogo.md): naciones, bandos
  iniciales, fichas por tipo y validación cruzada con el mapa.
- [Despliegue y refuerzos: modelo y formato JSON](docs/formato-despliegue.md): despliegue inicial,
  refuerzos por turno, refuerzos especiales y su validación.
- [Diseño de las ciudades objetivo](docs/diseno-ciudades-objetivo.md): el criterio de las ciudades que
  deciden la victoria en el Avanzado y de sus metas.
- [Diseño de la tabla de refuerzos](docs/diseno-refuerzos.md): el porqué de cada cifra y cómo
  reequilibrarlas.
- [Equilibrio de la campaña](docs/equilibrio-campana.md): cómo se mide, antes y después del ajuste y lo
  que no resuelven los datos.
- [Escenarios](docs/escenarios.md): diseño de cada escenario, cómo se mide su equilibrio y la última
  medición.
- [Tutorial guiado](docs/formato-tutorial.md): qué partida juega, su formato JSON y sus pasos.
- [Finales de partida](docs/formato-finales.md): las noticias con que acaba cada campaña o escenario y su formato JSON.
- [Nombres por idioma](docs/formato-nombres.md): los nombres de los datos en otros idiomas y su formato JSON.
- [Diseño](docs/diseno/HANDOFF.md): guía visual, tokens, pantallas, navegación, fichas y mapa de referencia.
- [Rendimiento del tablero](docs/rendimiento-tablero.md): cómo se mide y resultados por plataforma.
- [Créditos y licencias de terceros](docs/creditos-y-licencias.md): lo que se distribuye y no es
  propio, su licencia y lo que exige.
- [Auditoría de propiedad intelectual](docs/auditoria-propiedad-intelectual.md): qué material es
  propio, de terceros con licencia o pendiente, y cómo se mantiene.
- [Registro de decisiones](docs/decisiones/README.md): una nota (ADR) por cada decisión vigente.
- [Cómo contribuir](CONTRIBUTING.md): ramas, pull requests, commits, lint y tests.
- [CHANGELOG](CHANGELOG.md): cambios por versión.

## CI

GitHub Actions:

- **PR a `develop`** ([`pr-checks.yml`](.github/workflows/pr-checks.yml)): ktlint, tests del motor, del
  editor y de la interfaz con comentario de cobertura, compilación de Android, escritorio y web, y build de iOS en
  simulador cuando la PR toca código que lo necesita. El job **`CI Gate`** resume el resultado y es el
  check obligatorio para mergear.
- **Push a `develop`** ([`develop-build.yml`](.github/workflows/develop-build.yml)): build completo en
  macOS (`./gradlew build`) después de cada merge que toca el build de las apps. No bloquea las PR; si
  falla, el commit de `develop` queda en rojo y se abre una issue con la etiqueta `develop-build`, que
  se cierra sola cuando el build vuelve a verde.
- **PR a `main`** ([`release.yml`](.github/workflows/release.yml)): job **`Tests & Lint`**, obligatorio
  en `main`.
- Acciones fijadas por SHA, wrapper de Gradle verificado y sin secretos en los jobs que ejecutan código
  de la PR.
- **Releases**: un push a `release/**` abre la PR a `main` y sube la app a la beta de Google Play; al
  mergearla pasa a producción y se crean el GitHub Release `v<versión>` y una PR de sincronización
  `main → develop` ([Publicación](docs/publicacion.md)).

Más detalle en [CONTRIBUTING.md](CONTRIBUTING.md).

## Licencia

Copyright © 2026 Jesús López Corominas. **Todos los derechos reservados.**

El código es público para que se pueda leer, pero no es software libre ni de código abierto: no se
concede permiso para usarlo, copiarlo, modificarlo ni distribuirlo. Ver [LICENSE](LICENSE).
