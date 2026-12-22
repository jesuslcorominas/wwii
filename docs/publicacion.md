# Publicación

Cómo se distribuyen las versiones de la app. Por ahora cubre el escritorio y el bundle firmado de
Android; la subida a Google Play y la versión web quedan pendientes.

## Escritorio

### Qué se publica

Cada release (merge de `release/*` en `main`) crea una GitHub Release con la etiqueta `v<versión>` y le
adjunta tres instaladores de `desktopApp`:

| Sistema | Paquete | Arquitectura |
|---|---|---|
| macOS | `<paquete>-<versión>-macos-arm64.dmg` | Apple Silicon |
| Windows | `<paquete>-<versión>-windows-x64.msi` | x64 |
| Linux (Debian, Ubuntu) | `<paquete>-<versión>-linux-amd64.deb` | amd64 |

`<paquete>` es el `packageName` de `nativeDistributions` en `desktopApp/build.gradle.kts`, el único sitio
que hay que cambiar para renombrarlo, y `<versión>` es `app.versionName` de `gradle.properties`.

Los Mac con procesador Intel no están cubiertos: el dmg se genera en un runner de Apple Silicon y solo
funciona en esos equipos.

### Cómo se generan

- **Workflow `Desktop Packages`** (`.github/workflows/desktop-packages.yml`): empaqueta en paralelo en
  macOS, Windows y Linux y sube cada instalador como artefacto del run (se guardan 7 días).
  - Se lanza a mano desde la pestaña Actions (Run workflow) sobre cualquier rama, para probar el
    empaquetado sin hacer una release.
  - Corre solo en las PR a `develop` que tocan `desktopApp/` o el propio workflow. No forma parte de
    `CI Gate`: un fallo se ve en la PR pero no bloquea el merge.
- **Workflow `Post-Release`**: al mergear `release/*` en `main`, crea la release, llama a
  `Desktop Packages` y, si los tres instaladores se han generado, los adjunta a la release. Si falla
  alguno no se adjunta ninguno y la release queda creada sin instaladores; se pueden adjuntar después
  lanzando `Desktop Packages` a mano sobre `main` y subiendo los artefactos a la release.

En local, `./gradlew :desktopApp:packageReleaseAssets` genera el instalador del sistema en el que se
ejecuta y lo deja en `desktopApp/build/release-assets/` con el mismo nombre que en la release.

### Versión de los instaladores

jpackage no admite una versión que empiece por 0 en los instaladores de macOS y Windows, y la app va por
la `0.x`. Por eso el dmg y el msi llevan como versión interna la de la app con la primera cifra más uno:
la `0.1.0` se instala como `1.1.0` y la `1.0.0` lo hará como `2.0.0`. El deb usa la versión de la app tal
cual.

Se suma uno siempre, y no solo mientras la app esté en la `0.x`, para que la versión interna crezca
también al pasar a la `1.0`. Windows solo actualiza un msi encima de otro si la versión nueva es mayor;
si bajara, habría que desinstalar antes. La versión visible para quien descarga es la del nombre del
fichero y la de la release, que siempre es la de la app.

La regla está en `desktopInstallerVersion()` de `desktopApp/build.gradle.kts`.

### Paquetes sin firmar

Los instaladores no están firmados ni, en macOS, notarizados, así que el sistema avisa al abrirlos:

- **macOS (Gatekeeper):** el primer intento de abrir la app muestra que no se puede verificar. Desde
  macOS 15 el clic derecho → Abrir ya no basta: hay que ir a Ajustes del Sistema → Privacidad y
  seguridad y pulsar «Abrir igualmente» junto al aviso de la app. Como alternativa, en Terminal:
  `xattr -d com.apple.quarantine /Applications/<app>.app`. Solo hace falta la primera vez.
- **Windows (SmartScreen):** en el aviso «Windows protegió su PC», pulsar «Más información» →
  «Ejecutar de todas formas».
- **Linux:** el deb se instala con `sudo apt install ./<fichero>.deb`; no hay aviso de firma.

Para firmarlos haría falta un certificado Developer ID de Apple (con notarización mediante `notarytool`)
y un certificado de firma de código para Windows, guardados como secretos del repositorio y pasados a
`nativeDistributions` (`macOS { signing { … }; notarization { … } }`) y a la firma del msi en el workflow.

## Android

### Qué se publica

Cada release adjunta a la GitHub Release el Android App Bundle firmado con la clave de subida:
`wwii-<versión>-android.aab`, con `<versión>` igual a `app.versionName` de `gradle.properties`. Es el
fichero que se sube a Google Play; no se instala directamente en un dispositivo. El AAB solo aparece si
los secrets de firma están cargados; sin ellos la release se crea igual, sin el AAB y con un aviso en el
run.

### Cómo se genera

- **Workflow `Android Bundle`** (`.github/workflows/android-bundle.yml`): construye
  `:androidApp:bundleRelease`, lo firma, comprueba la firma con `jarsigner` y sube el AAB como artefacto
  `android-bundle` del run (se guarda 7 días).
  - Se lanza a mano desde la pestaña Actions (Run workflow) para generar un AAB firmado sin hacer una
    release.
  - En las PR a `develop` que tocan `androidApp/` o el propio workflow construye el AAB **sin firmar**,
    solo para comprobar que se genera. Esos runs nunca leen los secrets de firma. No forma parte de
    `CI Gate`.
- **Workflow `Post-Release`**: al mergear `release/*` en `main`, tras crear la release llama a
  `Android Bundle` con firma y adjunta el AAB a la release.

### Clave de subida

La firma usa una clave de subida guardada en un keystore que se genera una vez, fuera del repositorio.
El repositorio ignora `*.jks` y `*.keystore`, pero el keystore no debe estar nunca dentro de la carpeta
del proyecto.

```bash
keytool -genkeypair -v -keystore ~/claves/wwii-upload.jks -storetype PKCS12 \
  -alias wwii-upload -keyalg RSA -keysize 4096 -validity 10000
```

`keytool` pide la contraseña del keystore y los datos del certificado. En un keystore PKCS12 la
contraseña de la clave es la misma que la del keystore.

### Secrets del repositorio

En Settings → Secrets and variables → Actions hay que crear cuatro secrets:

| Secret | Valor |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | El keystore codificado en base64: `base64 -i ~/claves/wwii-upload.jks \| pbcopy` en macOS, `base64 -w0 ~/claves/wwii-upload.jks` en Linux |
| `ANDROID_KEYSTORE_PASSWORD` | Contraseña del keystore |
| `ANDROID_KEY_ALIAS` | Alias de la clave (`wwii-upload` en el ejemplo) |
| `ANDROID_KEY_PASSWORD` | Contraseña de la clave |

Si falta alguno, `Android Bundle` avisa de cuáles faltan y termina sin AAB firmado.

### Firmar en local

`androidApp/build.gradle.kts` lee los cuatro valores de variables de entorno o, si no están, de
propiedades de Gradle (por ejemplo en `~/.gradle/gradle.properties`, nunca en el del proyecto):

| Variable de entorno | Propiedad de Gradle |
|---|---|
| `ANDROID_KEYSTORE_PATH` (ruta absoluta al keystore) | `android.signing.storeFile` |
| `ANDROID_KEYSTORE_PASSWORD` | `android.signing.storePassword` |
| `ANDROID_KEY_ALIAS` | `android.signing.keyAlias` |
| `ANDROID_KEY_PASSWORD` | `android.signing.keyPassword` |

Con los cuatro, `./gradlew :androidApp:bundleRelease` genera el AAB firmado en
`androidApp/build/outputs/bundle/release/`. Sin ninguno, la release se genera sin firmar, como hasta
ahora, y `check` y las builds de debug no cambian. Con solo una parte, empaquetar la release falla y
nombra los que faltan. La build `benchmark` sigue firmada con la clave de debug.

### Copia de seguridad del keystore

Hay que guardar el keystore y sus contraseñas en al menos dos sitios seguros fuera del repositorio, por
ejemplo un gestor de contraseñas y una copia cifrada aparte. Los secrets de GitHub no sirven de copia:
no se pueden leer una vez guardados.

Si la app se publica firmada directamente con esta clave y se pierde, no se puede publicar ninguna
actualización: habría que darla de alta como una app nueva. Con **Play App Signing**, que Google Play
activa por defecto en las apps nuevas, Google guarda la clave de firma de la app y esta pasa a ser solo
la clave de subida: si se pierde o se filtra, se puede pedir a Google que registre una nueva. Conviene
usar Play App Signing desde la primera subida.

### Antes de la primera subida a Google Play

El `applicationId` no se puede cambiar una vez publicada la app. Hoy es `com.jesuslcorominas.wwii`,
provisional; el definitivo es `com.jesuslcorominas.mesademando.wwii` (ADR 0045). Hay que fijarlo en
`androidApp/build.gradle.kts` antes de subir el primer AAB.
