# Firebase

Cómo usa la app los servicios de Firebase (errores, analítica y configuración remota), qué hace sin
ellos y cómo se conectan los proyectos reales. Todo en el plan gratuito (Spark): coste 0.

> Estado: las interfaces y la implementación local están en el código y son lo que usa hoy cada
> plataforma. El proyecto de Firebase de desarrollo ya existe, en el plan Spark. El de publicación, el SDK
> y los secrets de la CI todavía no: se añaden siguiendo este documento.

Ver [0047. Servicios externos detrás de interfaces en el módulo `services`](decisiones/0047-servicios-externos-en-el-modulo-services.md)
y [0004. Sin backend propio](decisiones/0004-sin-backend-propio.md). Las partidas online (Firestore y Auth) tienen
su propio documento: [Partida online: contrato](online.md).

## Interfaces

El módulo `:services` (Kotlin puro, solo `commonMain` y sin dependencias) define lo que la app espera de
los servicios externos, en el paquete `com.jesuslcorominas.mesademando.services`:

| Interfaz | Para qué | Implementación local |
|---|---|---|
| `CrashReporter` | Errores de los que la app se recupera (`recordException`), rastro (`log`) y claves (`setKey`) | `NoOpCrashReporter`: descarta todo |
| `Analytics` | Eventos de uso (`logEvent` con parámetros de texto) | `NoOpAnalytics`: descarta todo |
| `RemoteConfig` | Parámetros que cambian sin publicar versión, con claves tipadas (`BooleanKey`, `LongKey`, `DoubleKey`, `StringKey`), cada una con su valor por defecto | `LocalRemoteConfig`: el valor por defecto de cada clave, o el de un mapa fijo; `fetchAndActivate()` no hace nada y devuelve `false` |

`AppServices` agrupa los tres. `AppServices.local()` es la combinación local: sin red y sin enviar nada.

- Las claves de configuración son genéricas: cada parte de la app declara las suyas donde las usa, con un
  valor por defecto que es el que rige sin red. No hay claves con nombres de naciones ni de bandos.
- Ninguna operación lanza excepciones ni bloquea el juego. Leer una clave nunca va a la red.
- `core` no conoce estos servicios; los parámetros de equilibrio que lleguen por configuración remota se
  pasarán al motor como datos.

## Inyección

- `App(services = …)` en `ui` recibe los servicios con `AppServices.local()` por defecto y los expone a
  toda la interfaz con `LocalAppServices`. En iOS, `MainViewController(services)` hace lo mismo.
- Cada lanzador elige la implementación. Hoy los cuatro usan el valor por defecto, así que la app funciona
  igual con o sin red y sin ningún fichero de Firebase.
- El uso de hoy: si fallan los datos del juego al arrancar, el error va a `CrashReporter.recordException`.

Las implementaciones con el SDK de Firebase **no van en `:services`**: `ui` depende de `:services` con
`api`, y lo que entrase ahí llegaría a `ui`. Van en un módulo aparte que depende de `:services` (o en el
código de cada lanzador), y solo los lanzadores dependen de él.

## Qué cubre cada plataforma

| Plataforma | Errores | Analítica | Configuración remota |
|---|---|---|---|
| Android | Crashlytics | Analytics | Remote Config |
| iOS | Crashlytics | Analytics | Remote Config |
| Web (Wasm) | Local | Local | Remote Config |
| Escritorio | Local | Local | Local |

Escritorio usa siempre la implementación local: Firebase no tiene Crashlytics ni Analytics para
aplicaciones de escritorio.

## Configuración fuera del repo

Los ficheros de configuración de Firebase nunca se suben al repo. `.gitignore` ignora estos nombres en
cualquier carpeta:

- `google-services.json` (Android)
- `GoogleService-Info.plist` (iOS)
- `firebase-web.json` (web: el objeto `firebaseConfig` de la consola, en JSON)

En local viven en un directorio fuera del repo, con una carpeta por proyecto:

```
<directorio de configuración>/
  dev/
    google-services.json
    GoogleService-Info.plist
    firebase-web.json
  prod/
    google-services.json
    GoogleService-Info.plist
    firebase-web.json
```

La build lo encontrará con la propiedad de Gradle `mesademando.firebaseConfigDir` (en
`~/.gradle/gradle.properties`, nunca en el `gradle.properties` del repo) o con la variable de entorno
`MESADEMANDO_FIREBASE_CONFIG_DIR`. Sin el directorio, la build funciona igual y la app usa `AppServices.local()`.
Las compilaciones de desarrollo usan `dev/` y las de publicación, `prod/`.

### Secrets de la CI

La CI recibirá los mismos ficheros como secrets del repositorio, en base64:

| Secret | Fichero |
|---|---|
| `FIREBASE_GOOGLE_SERVICES_JSON_DEV` | `dev/google-services.json` |
| `FIREBASE_GOOGLE_SERVICES_JSON_PROD` | `prod/google-services.json` |
| `FIREBASE_GOOGLE_SERVICE_INFO_PLIST_DEV` | `dev/GoogleService-Info.plist` |
| `FIREBASE_GOOGLE_SERVICE_INFO_PLIST_PROD` | `prod/GoogleService-Info.plist` |
| `FIREBASE_WEB_CONFIG_DEV` | `dev/firebase-web.json` |
| `FIREBASE_WEB_CONFIG_PROD` | `prod/firebase-web.json` |

Las PR solo usan la implementación local: los secrets se leen en los workflows de `develop` y de release,
nunca en jobs que ejecuten código de una PR.

## Paso a paso en la consola

Se hace una vez por proyecto: primero `dev` y después `prod`.

1. **Crear el proyecto.** En [console.firebase.google.com](https://console.firebase.google.com), «Crear
   un proyecto» con un nombre terminado en `-dev` (o `-prod`). Activar Google Analytics y usar o crear
   una cuenta de Analytics. El proyecto nace en el plan Spark: no añadir una cuenta de facturación.
2. **App Android.** En la vista general, «Añadir app» → Android, con el `applicationId` de
   `androidApp/build.gradle.kts`. La huella SHA-1 no hace falta todavía (solo la pide la autenticación).
   Descargar `google-services.json`.
3. **App iOS.** «Añadir app» → iOS, con el `PRODUCT_BUNDLE_IDENTIFIER` del proyecto de Xcode
   (`iosApp/iosApp.xcodeproj`). Descargar `GoogleService-Info.plist`.
4. **App web.** «Añadir app» → Web, sin marcar Firebase Hosting. Copiar el objeto `firebaseConfig` que
   muestra la consola y guardarlo como `firebase-web.json` (las mismas claves, en JSON).
5. **Crashlytics.** En «Crashlytics», activarlo para las apps Android e iOS.
6. **Remote Config.** En «Remote Config», crear la configuración. Los parámetros se añaden cuando la app
   declare cada clave, con el mismo nombre y tipo; sin parámetros, la app usa sus valores por defecto.
7. **Guardar los ficheros** en `<directorio de configuración>/dev/` (o `prod/`).
8. **Secrets de la CI** (cuando se integre el SDK), desde la raíz del repo:

   ```bash
   base64 -i <directorio de configuración>/dev/google-services.json | gh secret set FIREBASE_GOOGLE_SERVICES_JSON_DEV
   ```

   Lo mismo con cada fila de la tabla de secrets.
9. **Comprobar el coste.** En «Uso y facturación», el plan tiene que ser Spark. Crashlytics, Analytics y
   Remote Config no tienen coste en él.
