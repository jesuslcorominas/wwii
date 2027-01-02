# 0047. Servicios externos detrás de interfaces en el módulo `services`

- **Estado:** Aceptada
- **Fecha:** 2026-12-22

## Contexto

La app va a usar tres servicios de Firebase: registro de errores, analítica y configuración remota de
parámetros. [0004](0004-sin-backend-propio.md) pide que Firebase viva detrás de interfaces propias y que el
juego funcione sin red, pero hasta ahora no había dónde poner esas interfaces: `core` es Kotlin puro y no
debe conocer servicios externos, `data/` es la carpeta de ficheros del juego y no un módulo, y meter el SDK
en `ui` o en los lanzadores lo acoplaría a toda la interfaz. Además, Firebase no da los mismos servicios en
todas las plataformas: escritorio no tiene Crashlytics ni Analytics.

## Decisión

- Un módulo Kotlin Multiplatform nuevo, `:services`, con los mismos targets que `ui`, solo `commonMain` y sin
  dependencias externas. Define `CrashReporter`, `Analytics`, `RemoteConfig` (con claves tipadas genéricas,
  cada una con su valor por defecto) y `AppServices`, que los agrupa.
- La implementación local (`AppServices.local()`: no-op para errores y analítica, valores por defecto para la
  configuración) es la que se usa sin Firebase, y la de escritorio siempre.
- La inyecta cada lanzador: `App(services)` y `MainViewController(services)` la reciben con la local por
  defecto y `ui` la expone con un `CompositionLocal`.
- Las implementaciones con el SDK de Firebase van en un módulo aparte que depende de `:services`, o en el
  código de cada lanzador; nunca en `:services`, porque `ui` lo expone con `api` y arrastraría el SDK.
- `core` no depende de `:services` ni `:services` de `core` o `ui`.
- Los ficheros de configuración de Firebase viven fuera del repo y la build funciona sin ellos
  ([Firebase](../firebase.md)).

## Alternativas consideradas

- **Un paquete dentro de `ui`:** ahorra un módulo, pero el SDK tendría que entrar en `ui` cuando llegue.
- **Un módulo llamado `data`:** se confunde con la carpeta `data/` de los datos del juego.
- **Interfaces en `core`:** el motor no las necesita y dejaría de ser independiente de servicios externos.
- **Usar el SDK directamente desde los lanzadores sin interfaces:** cada plataforma reportaría a su manera y
  la interfaz compartida no podría registrar errores ni leer parámetros.

## Consecuencias

- La app funciona igual sin red y sin ningún fichero de Firebase; los tests usan implementaciones falsas
  escritas a mano.
- Añadir Firebase es añadir implementaciones y que los lanzadores las pasen, sin tocar `ui` ni `core`.
- Cada parámetro remoto se declara como clave con su valor por defecto, que es el que rige sin red.
- La CI ejecuta también los tests de `:services`, y el build de iOS corre cuando cambia.
