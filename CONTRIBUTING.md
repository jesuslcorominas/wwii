# Cómo contribuir

Esta guía explica cómo se trabaja en el repo: ramas, pull requests, checks, commits, lint, tests y
documentación. Para compilar y ejecutar el proyecto, ver el [README](README.md).

El repositorio es público, pero el código no tiene licencia de código abierto (ver [LICENSE](LICENSE)).
Las contribuciones externas no están abiertas por ahora; si encuentras un fallo o tienes una idea,
abre una issue con las plantillas del repo.

## Ramas

| Rama | Para qué |
|---|---|
| `develop` | Rama base. Todo el trabajo sale de aquí y vuelve aquí por PR. |
| `main` | Releases. Solo recibe PR desde `release/*` y la sincronización posterior. |
| `release/*` | Preparación de una versión, por ejemplo `release/0.2.0`. Sale de `develop`. |
| Ramas de trabajo | Una por tarea, desde `develop`, con un prefijo según el tipo: `feature/`, `fix/`, `chore/`, `docs/`... |

`develop` y `main` están protegidas: no admiten push directo, force push ni borrado, y nada entra
en ellas sin PR.

## Pull requests

- **Siempre contra `develop`**, nunca contra `main`:

  ```bash
  gh pr create --base develop
  ```

- Una PR por tarea, enlazando la issue que resuelve (`Closes #N`).
- Rellena la [plantilla de PR](.github/PULL_REQUEST_TEMPLATE.md), incluido el checklist.
- La rama se borra sola al mergear la PR, si el secreto `BOTOMINAS_TOKEN` está configurado.

### Checks obligatorios

| Rama destino | Check obligatorio | Qué comprueba |
|---|---|---|
| `develop` | `CI Gate` | Resume [`pr-checks.yml`](.github/workflows/pr-checks.yml): lint, tests del motor, del editor y de la interfaz, compilación de las apps y build de iOS en simulador |
| `main` | `Tests & Lint` | [`release.yml`](.github/workflows/release.yml): lint y tests del motor y del editor. No se puede saltar |

En las PR a `develop`, estos jobs corren siempre y bloquean:

- **Lint (ktlint)**, que antes valida `gradle-wrapper.jar` contra los checksums que publica Gradle.
- **Tests & Coverage**: `:core:allTests`, `:online:allTests`, `:mapeditor:test` y `:ui:jvmTest` (la lógica del tablero, con los
  datos reales de `data/`).
- **Build apps (Linux)**: compila Android (`assembleDebug`), escritorio y web.

**iOS build (simulator)** solo corre si hace falta. Lo decide el job **Detect change scope** según los
ficheros de la PR: corre cuando la PR toca `core`, `ui`, `iosApp`, el build de Gradle o el propio
workflow, y si no puede listar los ficheros lo lanza por precaución. Es bloqueante. Una PR que solo
cambia documentación o plantillas pasa sin él.

**Map generator tests** sigue la misma regla: corre los unittest de `tools/mapgen` (solo biblioteca
estándar) cuando la PR toca `tools/mapgen/` o el propio workflow, o si no se pueden listar los
ficheros. Es bloqueante cuando corre.

El build completo en macOS (`./gradlew build`) no corre en las PR. Lo lanza
[`develop-build.yml`](.github/workflows/develop-build.yml) después de cada merge a `develop` que toca
`ui`, los lanzadores, el build de Gradle o el código de iOS, y también se puede lanzar a mano desde
Actions. Un push nuevo no cancela el build en curso: espera a que termine, y de los merges que llegan
mientras solo se construye el último. Si falla, el commit de `develop` queda en rojo y el job
**Notify develop status** abre una issue con la etiqueta `develop-build` (o comenta en la que ya está
abierta) con el enlace a la ejecución y los cambios desde el último build verde: `./gradlew build` está
roto y hay que abrir una PR que lo arregle. Cuando un build vuelve a salir verde, la issue se cierra
sola. Un job cancelado (sin runner de macOS, por timeout o a mano) no avisa. El timeout entra ahí
porque GitHub cancela el job que pasa su `timeout-minutes` (así lo dice la
[sintaxis de workflows](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax#jobsjob_idtimeout-minutes)).
Un build que choque una y otra vez con los 90 minutos aparece como ejecuciones canceladas en
`develop`, sin issue: conviene mirarlas en Actions.

La CI comenta la cobertura de `core` y `online` en la PR como botominas. Es informativa: no bloquea `CI Gate`. La
publica un job aparte, **Coverage comment**, que descarga el informe y lo comenta con la acción
fijada por SHA.

#### Cómo decide CI Gate

La decisión está en [`.github/scripts/ci-gate.sh`](.github/scripts/ci-gate.sh) y su test de tabla,
[`ci-gate-test.sh`](.github/scripts/ci-gate-test.sh), corre en el mismo job antes de decidir:

- **Detect change scope**, **Lint**, **Tests & Coverage** y **Build apps** tienen que terminar en
  `success`. Fallido, cancelado o saltado hace fallar el gate.
- **iOS build** y **Map generator tests** tienen que terminar en `success`. Saltado solo vale si el
  scope terminó bien y decidió que la PR no lo necesita. Cancelado (por ejemplo, por el runner) hace
  fallar el gate.

Para cambiar las reglas, edita los dos ficheros y comprueba en local:

```bash
bash .github/scripts/ci-gate-test.sh
```

El mismo job corre también el test de tabla del aviso de `develop`,
[`develop-build-notify-test.sh`](.github/scripts/develop-build-notify-test.sh): ese aviso solo se
ejecuta después de un merge, y así un cambio en su script se prueba en la PR.

#### Cadena de suministro

- Las acciones de los workflows van fijadas por SHA de commit, con la versión en un comentario. Para
  actualizar una, resuelve el SHA del tag nuevo y cambia los dos.
- Los jobs que ejecutan código de la PR (Gradle) no reciben secretos, y cada workflow declara los
  permisos mínimos de `GITHUB_TOKEN`.
- `BOTOMINAS_TOKEN` solo llega, en las PR, al job **Coverage comment** (y a **Notify failure** en
  `release.yml`). Están separados de los tests porque Gradle ejecuta código de la PR, que podría leer el
  token o reescribir la acción ya descargada si compartiera job con él. En esos jobs no hay checkout ni
  Gradle: solo se descarga el informe y se pasa a una acción fijada por SHA. No metas pasos que
  ejecuten código del repo en ellos. Esto protege del código que ejecuta Gradle, no de una PR que
  cambie el propio workflow: por eso las PR de forks no reciben secretos.
- `gradle-wrapper.properties` fija `distributionSha256Sum`. Al subir de versión de Gradle, usa el
  checksum que publica Gradle para la distribución `-bin`:

  ```bash
  ./gradlew wrapper --gradle-version <versión> --gradle-distribution-sha256-sum <sha256>
  ```

- La excepción es [`pr-agent.yml`](.github/workflows/pr-agent.yml), que no usa una acción sino una
  imagen Docker fijada por digest. La acción de PR-Agent construye su imagen desde una etiqueta móvil,
  así que fijar su SHA no fijaría la versión.

### Revisor automático (PR-Agent)

Las PR hacia `develop` reciben una revisión automática de
[PR-Agent](https://github.com/The-PR-Agent/pr-agent) con Gemini, en
[`pr-agent.yml`](.github/workflows/pr-agent.yml). Es **orientativa**: no es un check obligatorio ni
bloquea el merge, y sus comentarios se pueden descartar con criterio.

- Revisa una vez por PR, al abrirla, reabrirla o sacarla de borrador. Los push posteriores no la
  repiten.
- Tras cada revisión deja un **veredicto** como review de tipo comentario, también cuando no
  encuentra nada: «✅ aprobación recomendada», «⚠️ cambios recomendados» (con el número de
  observaciones y la severidad más alta, si la indican) o «⚪ sin resultado» si PR-Agent falla. Dice
  sobre qué commit se emitió, y al repetir la revisión los veredictos anteriores quedan marcados como
  sustituidos. Sale de la propia revisión, sin otra llamada al modelo.
- El veredicto es **consultivo**: nunca aprueba ni pide cambios en GitHub, y la aprobación que vale
  para el merge sigue siendo la del revisor obligatorio.
- Comandos, en un comentario de la PR (solo para owner, miembros y colaboradores):
  - `/review` vuelve a revisar la PR.
  - `/improve` es, desde PR-Agent 0.51, otro nombre de `/review`: lanza la misma revisión. Las
    observaciones que lo permiten ya traen un arreglo propuesto.
  - `/ask <pregunta>` responde a una pregunta sobre la PR.
- La configuración (idioma, foco y número de observaciones) está en [`.pr_agent.toml`](.pr_agent.toml)
  y PR-Agent la lee de `develop`, no de la rama de la PR.
- Necesita el secreto `GEMINI_API_KEY` en el repositorio, una clave de
  [Google AI Studio](https://aistudio.google.com/). Sin él, el job falla, pero no afecta a `CI Gate`.

## Commits

Mensajes en español con el formato de [Conventional Commits](https://www.conventionalcommits.org/es/v1.0.0/):

```
<tipo>: <descripción en minúscula, sin punto final>
```

Tipos habituales:

| Tipo | Uso |
|---|---|
| `feat` | Funcionalidad nueva |
| `fix` | Corrección de un fallo |
| `docs` | Solo documentación |
| `test` | Tests nuevos o corregidos, sin cambiar código de producción |
| `refactor` | Cambio de código que no altera el comportamiento |
| `ci` | Workflows y plantillas de GitHub |
| `chore` | Mantenimiento: dependencias, build, configuración |

Ejemplos del historial:

```
feat: esqueleto del proyecto KMP con core, ui y lanzadores
ci: portar workflows y plantillas desde teamflowmanager
```

Cada commit debe ser una unidad coherente que se pueda revisar y revertir por separado. No se usa
`--no-verify` ni se reescribe el historial de `develop` ni de `main`.

## Lint

El estilo de Kotlin lo controla ktlint (configuración en [`.editorconfig`](.editorconfig)):

```bash
./gradlew ktlintCheck
```

Es el mismo check que la CI. Para corregir lo que se pueda de forma automática:

```bash
./gradlew ktlintFormat
```

## Tests

```bash
./gradlew :core:allTests
```

Pasa los tests del motor en JVM, simulador de iOS y Wasm (Chrome sin interfaz). Para iterar,
`./gradlew :core:jvmTest` es lo más rápido.

Reglas:

- **TDD en `core`.** Toda regla del juego entra con su test en `core/src/commonTest`: primero el test
  que falla y después la implementación mínima que lo pasa.
- Los tests de `commonTest` tienen que pasar en todos los targets, no solo en JVM.
- Sin librerías de mocking en `core`. Las dependencias externas van detrás de interfaces propias y en
  los tests se sustituyen por implementaciones falsas escritas a mano.
- La aleatoriedad nunca se mockea: se inyecta un generador con semilla fija y se comprueba el
  resultado, que es determinista.
- Ficheros `<Clase>Test.kt` en el mismo paquete que la clase probada; nombres de test en camelCase que
  describen el comportamiento (`campaignHasEighteenTurns`).

En `ui` y en los lanzadores los tests son opcionales mientras la lógica viva en `core`.

Cobertura de `core` y `online`:

```bash
./gradlew koverHtmlReport
```

## Documentación

La documentación forma parte de la tarea. Toda PR que cambie cómo se construye, se ejecuta, se juega o
se estructura el proyecto actualiza en la misma PR lo que corresponda:

- [`README.md`](README.md): qué es, estado, plataformas, requisitos, cómo compilar y ejecutar,
  estructura.
- [`docs/`](docs/arquitectura.md): arquitectura, formatos de datos y features complejas.
- [`docs/decisiones/`](docs/decisiones/README.md): un ADR nuevo por cada decisión de arquitectura o de
  producto, o uno que sustituye a otro si cambia una decisión vigente.
- [`CHANGELOG.md`](CHANGELOG.md): los cambios visibles van a la sección "Sin publicar".

Las reglas del juego se redactan desde cero. No se copian textos, tablas, mapas ni fichas de ningún
juego publicado.

## Releases

1. Crea `release/<versión>` desde `develop` y actualiza `app.versionName` en `gradle.properties`, las
   Novedades de `distribution/whatsnew/` y el [CHANGELOG](CHANGELOG.md).
2. Al hacer push de la rama, la CI abre la PR a `main` y sube la app a la beta de Google Play. Esa PR
   tiene que pasar `Tests & Lint` y se queda abierta mientras dure la beta.
3. **Al mergearla, la app pasa a producción en Google Play.** Después la CI crea el GitHub Release
   `v<versión>` y abre una PR de sincronización `main → develop` con auto-merge. Detalle en
   [Publicación](docs/publicacion.md#android).
