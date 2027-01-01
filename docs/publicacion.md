# Publicación

Cómo se distribuyen las versiones de la app: los instaladores de escritorio y Android en Google Play. iOS y
la versión web quedan pendientes.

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
- **Workflow `Post-Release`**: al mergear `release/*` en `main`, y si la versión de Android ha pasado a
  producción en Google Play (ver [Android](#android)), crea la release, llama a `Desktop Packages` y, si
  los tres instaladores se han generado, los adjunta a la release. Si falla alguno no se adjunta ninguno y
  la release queda creada sin instaladores; se pueden adjuntar después lanzando `Desktop Packages` a mano
  sobre `main` y subiendo los artefactos a la release.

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
  `xattr -dr com.apple.quarantine /Applications/<app>.app`. Solo hace falta la primera vez.
- **Windows (SmartScreen):** en el aviso «Windows protegió su PC», pulsar «Más información» →
  «Ejecutar de todas formas».
- **Linux:** el deb se instala con `sudo apt install ./<fichero>.deb`; no hay aviso de firma.

Para firmarlos haría falta un certificado Developer ID de Apple (con notarización mediante `notarytool`)
y un certificado de firma de código para Windows, guardados como secretos del repositorio y pasados a
`nativeDistributions` (`macOS { signing { … }; notarization { … } }`) y a la firma del msi en el workflow.

## Android

La app se publica en Google Play desde la CI, en dos pasos:

1. **Beta (prueba abierta).** Cada push a una rama `release/x.y.z` compila el bundle, lo firma y lo sube a la
   pista beta.
2. **Producción.** Al fusionar la PR de esa release en `main`, el mismo `versionCode` que está en beta pasa a
   producción. No se compila ni se sube nada nuevo.

Ese flujo necesita que la app haya salido de borrador. Mientras siga en borrador, la subida de la CI no se confirma, así
que la primera publicación se hace a mano: ver [La primera beta y la prueba interna](#la-primera-beta-y-la-prueba-interna).
La app salió de borrador el 30 de diciembre de 2026 y la subida a beta desde la CI está comprobada desde la 0.3.0: ver
[Con la app fuera de borrador](#con-la-app-fuera-de-borrador).

> [!WARNING]
> **Fusionar la PR de release en `main` publica la app en producción, para todo el mundo.** Mientras solo se
> quiera repartir la beta, esa PR se deja abierta.

### Cómo funciona

- **Workflow `Publish Android`** (`.github/workflows/publish-android.yml`): corre con cada push a `release/**`,
  o a mano desde una de esas ramas. Comprueba la configuración, pregunta a Play si el `versionCode` está
  libre, genera el bundle firmado y lo sube a beta con las Novedades de
  `distribution/whatsnew/whatsnew-es-ES` (500 caracteres como máximo).
- **Workflow `Post-Release`** (`.github/workflows/post-release.yml`): al fusionar `release/*` en `main`, el
  job `promote` pasa la build de beta a producción. Solo si sale bien se crean la GitHub Release y los
  instaladores de escritorio. La PR `main → develop` se abre en cualquier caso.
- **Workflow `Android Bundle`** (`.github/workflows/android-bundle.yml`): compila y firma el bundle. Lo usa
  `Publish Android` y también se puede lanzar a mano (Run workflow) para obtener un AAB firmado sin publicar
  nada. En las PR a `develop` que tocan `androidApp/`, el workflow o el script de la firma compila **sin firmar**,
  sin leer ningún secret; no forma parte de `CI Gate`.

El AAB firmado queda 30 días como artefacto `android-bundle` del run. No se adjunta a la GitHub Release: el
que vale es el que tiene Play, y un AAB no se instala directamente en un dispositivo.

Antes de subirlo, la CI comprueba que el AAB está firmado con el certificado esperado y no con cualquiera
(`.github/scripts/verify-bundle-signature.sh`).

### El versionCode

Play no admite dos veces el mismo `versionCode`. Si el `app.versionCode` de `gradle.properties` ya está en
Play, **botominas** lo cambia por el siguiente libre con el commit `chore: subir versionCode a N` en la misma
rama. Ese push lanza otro run, que es el que sube el bundle. No hace falta tocarlo a mano, pero antes de
volver a empujar hay que traerse ese commit con `git pull`.

Un run que ya ha subido su build no se relanza entero: su código ya está ocupado, así que fallaría o subiría
otra build, y con el run en rojo la release no se promociona. Si falla solo la subida, se relanzan los jobs
fallidos.

### Desofuscación y símbolos nativos

Play Console avisa si una build no trae fichero de desofuscación ni símbolos de depuración nativos. Con un AAB los dos
van dentro del propio bundle y Play los coge de ahí ([ayuda de
Play](https://support.google.com/googleplay/android-developer/answer/9848633?hl=es)), así que el workflow no sube
nada aparte.

- **Desofuscación.** La release se compila sin R8 (`isMinifyEnabled = false` en `androidApp/build.gradle.kts`): el
  código no se ofusca, no hay `mapping.txt` y no hay nada que desofuscar. El aviso de Play salta igual y se puede
  ignorar. Si algún día se activa R8, el mapping entra en el AAB sin tocar la CI.
- **Símbolos nativos.** La app no tiene código nativo propio. La única librería nativa del AAB es
  `libandroidx.graphics.path.so`, de `androidx.graphics:graphics-path`, que llega con Compose. Viene ya sin símbolos
  (no tiene `.symtab` ni información de depuración), así que no hay símbolos que extraer. El AGP ya ejecuta la
  extracción (`extractReleaseNativeSymbolTables`) sin configurar nada: poner `ndk.debugSymbolLevel` no cambia el
  build ([símbolos nativos](https://developer.android.com/build/include-native-symbols)). Si en esa librería hubiera
  un fallo nativo, la traza saldría sin nombres de función.

### Secrets y variables

Se crean en GitHub → Settings → Secrets and variables → Actions.

En la pestaña **Secrets**:

| Secret | Valor |
|---|---|
| `KEYSTORE_BASE64` | El keystore de la clave de subida, en base64 |
| `KEYSTORE_PASSWORD` | Contraseña del keystore |
| `KEY_ALIAS` | Alias de la clave (`wwii-upload` en el ejemplo de abajo) |
| `KEY_PASSWORD` | Contraseña de la clave; en un keystore PKCS12 es la misma que la del keystore |
| `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` | El fichero JSON de la clave de la cuenta de servicio, entero |
| `BOTOMINAS_TOKEN` | Ya existe. Se usa para subir el `versionCode` |

En la pestaña **Variables**:

| Variable | Valor |
|---|---|
| `UPLOAD_CERT_SHA256` | Obligatoria. Huella SHA-256 del certificado de la clave de subida. No es secreta. Vale con o sin dos puntos, en mayúsculas o minúsculas |
| `PLAY_ROLLOUT_FRACTION` | Opcional. Parte de los usuarios que recibe la versión de producción, mayor que 0 y como mucho 1 (por ejemplo, `0.2`). Sin ella, todos. Para ampliar después el despliegue se usa Play Console |

### Una sola vez

#### 1. Crear la clave de subida

El keystore se guarda fuera de la carpeta del proyecto. `keytool` viene con el JDK y pregunta la contraseña y
los datos del certificado.

Bash:

```bash
mkdir -p ~/claves
keytool -genkeypair -v -keystore ~/claves/wwii-upload.jks -storetype PKCS12 -alias wwii-upload -keyalg RSA -keysize 4096 -validity 10000
```

PowerShell:

```powershell
New-Item -ItemType Directory -Force "$HOME\claves"
keytool -genkeypair -v -keystore "$HOME\claves\wwii-upload.jks" -storetype PKCS12 -alias wwii-upload -keyalg RSA -keysize 4096 -validity 10000
```

Hay que guardar el keystore y su contraseña en al menos dos sitios seguros fuera del repositorio. Los secrets
de GitHub no sirven de copia: no se pueden leer una vez guardados.

#### 2. Guardar la huella y los secrets de firma

La huella es la línea `SHA256:` de este comando, y va en la variable `UPLOAD_CERT_SHA256`:

```bash
keytool -list -v -keystore ~/claves/wwii-upload.jks -alias wwii-upload
```

```powershell
keytool -list -v -keystore "$HOME\claves\wwii-upload.jks" -alias wwii-upload
```

El keystore en base64 va directo al secret `KEYSTORE_BASE64` con `gh`, sin pasar por el portapapeles. El comando
comprueba antes que el fichero existe y no está vacío: sin eso, `gh` crearía un secret vacío. Si no sale el
mensaje de `gh` que confirma el secret, no se ha guardado nada y hay que revisar la ruta.

```bash
test -s ~/claves/wwii-upload.jks && base64 < ~/claves/wwii-upload.jks | gh secret set KEYSTORE_BASE64 --repo jesuslcorominas/wwii
```

```powershell
if ($b64 = [Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\claves\wwii-upload.jks"))) { $b64 | gh secret set KEYSTORE_BASE64 --repo jesuslcorominas/wwii }
```

Los otros tres se crean en la web o con estos comandos, iguales en Bash y en PowerShell. Cada uno pregunta el
valor sin mostrarlo, así que hay que lanzarlos de uno en uno:

```powershell
gh secret set KEYSTORE_PASSWORD --repo jesuslcorominas/wwii
```

```powershell
gh secret set KEY_ALIAS --repo jesuslcorominas/wwii
```

```powershell
gh secret set KEY_PASSWORD --repo jesuslcorominas/wwii
```

#### 3. Crear la app y subir la primera versión a mano

La API de Play no funciona con una app que todavía no tiene ninguna versión
([documentación](https://developers.google.com/android-publisher/edits)), así que la primera se sube desde
Play Console:

1. Crear la app en Play Console. El paquete queda fijado con la primera subida y ya no se puede cambiar:
   `com.jesuslcorominas.mesademando.wwii` (ADR 0045).
2. Mantener activado **Play App Signing**: Google guarda la clave de firma de la app y la de este documento es
   solo la de subida, que se puede sustituir si se pierde.
3. En GitHub, Actions → `Android Bundle` → Run workflow sobre `develop`. Descargar el artefacto
   `android-bundle` y descomprimirlo: dentro está el AAB.
4. Subirlo a la **prueba interna** (Probar y publicar → Pruebas → Prueba interna → Crear versión), con hasta
   100 testers. Quien se apunte a la interna no recibe la prueba abierta hasta que salga de ella
   ([ayuda de Play](https://support.google.com/googleplay/android-developer/answer/9845334?hl=es)).
5. Enviar la app a revisión desde **Resumen de publicación**, con los países de producción,
   [Ficha y declaraciones](#ficha-y-declaraciones) completas y el enlace a la política de privacidad en la app.

La **prueba abierta** (la pista `beta` de la API) solo admite los países dados de alta en Producción →
Países/territorios. Antes de crear su versión se añaden ahí, lo que no publica nada, y después se eligen en la prueba
abierta.

Mientras la app esté en borrador, las subidas desde la CI fallan: ver
[La primera beta y la prueba interna](#la-primera-beta-y-la-prueba-interna).

> [!NOTE]
> En las cuentas personales de Play creadas después del 13 de noviembre de 2023, la prueba abierta no está
> disponible hasta tener acceso a producción. Para pedirlo hace falta antes una prueba cerrada con al menos 12
> testers apuntados durante 14 días seguidos
> ([ayuda de Play](https://support.google.com/googleplay/android-developer/answer/14151465?hl=es)). Con una cuenta
> así, este flujo no sirve hasta completar ese paso.

#### 4. Crear la cuenta de servicio

1. En un proyecto de Google Cloud, activar **Google Play Developer API**.
2. En IAM y administración → Cuentas de servicio, crear una cuenta y, dentro de ella, una clave de tipo JSON.
3. En Play Console → Usuarios y permisos, invitar al correo de esa cuenta y darle permisos solo sobre esta app:
   ver la información de la app y publicar en las pistas de prueba y en producción.
4. Guardar el JSON en el secret `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` y borrar después el fichero descargado, que
   no lleva contraseña. Si hiciera falta otra vez, se crea una clave nueva. Igual que con el keystore, el comando
   no hace nada si el fichero no existe o está vacío: hay que borrarlo solo después de ver la confirmación de `gh`.

```bash
test -s clave.json && gh secret set GOOGLE_PLAY_SERVICE_ACCOUNT_JSON --repo jesuslcorominas/wwii < clave.json
```

```powershell
if ($json = Get-Content -Raw clave.json) { $json | gh secret set GOOGLE_PLAY_SERVICE_ACCOUNT_JSON --repo jesuslcorominas/wwii }
```

### Ficha y declaraciones

La prueba abierta y producción necesitan la ficha, una política de privacidad en una URL pública y las
declaraciones de «Contenido de la aplicación». Todo se pega o se responde a mano en Play Console: ningún
workflow lo sube.

#### Textos de la ficha

Están en `distribution/play/listing/es-ES/`, solo en español. Los límites son en caracteres
([ayuda de Play](https://support.google.com/googleplay/android-developer/answer/9859152?hl=es)):

| Fichero | Campo | Máximo |
|---|---|---|
| `title.txt` | Nombre de la aplicación | 30 |
| `short_description.txt` | Descripción breve | 80 |
| `full_description.txt` | Descripción completa | 4000 |

La categoría es Juego → Estrategia y el correo de contacto, `admin@jesuslcorominas.com`. La ficha solo describe
lo que la app hace en la versión publicada: al añadir o quitar una función se revisan los textos.

#### Gráficos de la ficha

También están en `distribution/play/listing/es-ES/`, con los requisitos de la
[ayuda de Play](https://support.google.com/googleplay/android-developer/answer/9866151?hl=es):

| Fichero | Campo | Formato |
|---|---|---|
| `icon.png` | Icono de la aplicación | 512 × 512, PNG de 32 bits y 1024 KB como máximo. Cuadrado y opaco: Play redondea las esquinas y pone la sombra |
| `feature_graphic.png` | Gráfico destacado | 1024 × 500, PNG de 24 bits sin transparencia |

Texto alternativo del gráfico destacado (140 caracteres como máximo): «Carro de combate en un hexágono de latón con
el mapa de Europa, junto al nombre Mesa de Mando: WWII».

Play puede recortar los bordes del gráfico destacado: el hexágono y el nombre quedan a 50 px o más de cada uno.

#### Capturas de pantalla

Están en la misma carpeta y se suben en el orden de su número. Son PNG de 24 bits sin transparencia: las de móvil,
de 1080 × 1920; las de tablet, de 1920 × 1080, y valen para los campos de 7 y de 10 pulgadas. Play admite hasta 8 por
tipo de dispositivo y, en la misma ayuda, recomienda 3 o más en los juegos y 4 o más en tablet.

| Fichero | Texto alternativo (140 caracteres como máximo) |
|---|---|
| `phone_1_campaign.png` | Mapa de Europa en 1943 con fichas del Eje, los Aliados y la URSS entre Londres, París, Berlín y Varsovia |
| `phone_2_movement.png` | Ficha soviética elegida en Odesa, con los hexes a los que puede llegar y la ruta hasta Dnipropetrovsk |
| `phone_3_combat.png` | Ataque de Francia y Países Bajos a una ficha alemana, con un 62 % de probabilidad de victoria antes de tirar los dados |
| `phone_4_north_africa.png` | Frente del norte de África entre Tobruk y Alejandría, con fichas italianas, alemanas y británicas |
| `phone_5_barbarossa.png` | Frente del Este en el escenario Barbarroja, de Varsovia a Moscú y Járkov, en el turno de la URSS |
| `phone_6_front_page.png` | Portada de periódico del final de la partida: «Victoria. Berlín ha capitulado» |
| `phone_7_scenarios.png` | Elección de partida: campaña de Europa, Francia 1940, Norte de África y Barbarroja, con dos reglamentos |
| `tablet_1_campaign.png` | Campaña de Europa en 1943: el mapa, de Londres a Moscú, junto a las ciudades objetivo y el registro del turno |
| `tablet_2_combat.png` | Frente de Francia con un ataque preparado: quién ataca, quién defiende y un 62 % de probabilidad de victoria |
| `tablet_3_north_africa.png` | Norte de África, de Derna a Suez, con las fichas de los dos bandos junto al registro del turno |
| `tablet_4_barbarossa.png` | Frente del Este en el escenario Barbarroja, de Varsovia a Stalingrado, junto al registro del turno |

Al repetirlas:

- Se hacen con la app en español, el tamaño de letra de serie y una partida avanzada, sin añadir texto ni marcos.
- La barra de estado va sin notificaciones ni operador, con la batería y la señal al máximo. En un emulador se consigue
  con el modo de demostración de Android, y el tamaño, con `adb shell wm size` y `adb shell wm density`.
- En tablet, con 600 dp de ancho mínimo o más, Android puede enseñar su barra de tareas con iconos de otras apps, que
  no debe salir. Las actuales están hechas a 290 ppp.
- En móvil, las actuales están hechas a 420 ppp (`wm size 1080x1920` y `wm density 420`).
- El menú principal no se usa: lleva el número de versión.

#### Política de privacidad

El workflow `Pages` (`.github/workflows/pages.yml`) publica la carpeta `site/` en GitHub Pages con cada merge a
`develop` que la toque, y también se puede lanzar a mano. La política queda en
`https://jesuslcorominas.github.io/wwii/privacidad.html`.

- **Una sola vez:** en GitHub → Settings → Pages, elegir **GitHub Actions** en Source. Si el entorno
  `github-pages` limita las ramas que pueden desplegar, tiene que admitir `develop`.
- **Si no está activado,** el workflow falla y la URL da 404. No afecta a `CI Gate` ni a la app. Al activarlo, se
  lanza `Pages` a mano (Run workflow) sobre `develop`.
- **Al cambiar la política,** se actualiza su fecha de vigencia. El cambio es público en cuanto llega a `develop`.

Play pide el enlace en la ficha y también dentro de la app
([política de datos de usuario](https://support.google.com/googleplay/android-developer/answer/10144311?hl=es)). En
la app de Android está en Ajustes, en «Política de privacidad», debajo de «Créditos y licencias».

#### Respuestas propuestas

| Declaración | Respuesta | Motivo |
|---|---|---|
| [Política de privacidad](https://support.google.com/googleplay/android-developer/answer/9859455?hl=es) | La URL de arriba | Obligatoria aunque la app no recoja datos |
| [Anuncios](https://support.google.com/googleplay/android-developer/answer/9859455?hl=es) | No | La app no lleva ningún SDK de anuncios |
| [Acceso a la aplicación](https://support.google.com/googleplay/android-developer/answer/9859455?hl=es) | Todo disponible sin credenciales | No hay cuentas ni partes restringidas |
| [Público objetivo](https://support.google.com/googleplay/android-developer/answer/9867159?hl=es) | 13-15, 16-17 y 18 o más; no diseñada para menores de 13 | Ni la ficha ni las capturas pueden llevar elementos dirigidos a niños |
| [Seguridad de los datos](https://support.google.com/googleplay/android-developer/answer/10787469?hl=es) | No recoge ni comparte datos | Recoger es sacar datos del dispositivo, y la app no tiene permiso de internet. El formulario se rellena igual; solo la prueba interna está exenta |
| ID de publicidad | No se usa | El manifest de release no lleva el permiso `AD_ID` |
| Gobierno, finanzas, salud y noticias | No | No aplican. Falta comprobar en Play Console qué pregunta cada formulario |

Las de anuncios, datos e ID de publicidad se comprueban en el manifest fusionado de release
(`./gradlew :androidApp:processReleaseMainManifest`) y en las dependencias
(`./gradlew :androidApp:dependencies --configuration releaseRuntimeClasspath`).

#### Clasificación de contenido (IARC)

El [cuestionario](https://support.google.com/googleplay/android-developer/answer/9859655?hl=es) solo se ve en Play
Console. Estas son las respuestas dadas:

| Pregunta | Respuesta |
|---|---|
| Inferencias, representaciones o referencias a violencia | Sí |
| Tipo de violencia | Violencia o violencia implícita contra seres humanos, que incluye los vehículos tripulados. La de «no humanos» no se marca |
| Contexto | Realista |
| Estilo pixelado o infantil | No |
| Reacciones | Poco realista: la ficha desaparece |
| Cómo aparece | Se hace referencia a ella; de forma implícita, pero no expresa |
| Sangre | Ninguna |
| Guerra realista o histórica | Sí |
| Daño a personajes inocentes o indefensos | No |
| Sonidos violentos y personajes siniestros | No (la app no lleva audio) |
| Miedo, sexualidad, apuestas, lenguaje, sustancias, humor escatológico y compras digitales | No |
| Interacción entre usuarios, ubicación, símbolos nazis, identidad de Corea, terrorismo y delitos | No |

- Los dados no cuentan: el cuestionario solo pregunta por apuestas.
- «Símbolos nazis» es «No» porque el régimen solo se menciona, sin mostrar sus símbolos ni ensalzarlo.

El resultado:

| Sistema | Clasificación |
|---|---|
| PEGI | 7 |
| USK | 12 |
| ESRB | Mayores de 10 |
| Taiwán | 12 |
| Indonesia | 13+ |
| Arabia Saudí, Rusia y genérica | 7 |
| Brasil y Corea del Sur | Todas las edades |
| Australia | General |

El cuestionario **se repite** cuando cambia el contenido o una función que afecta a sus respuestas
([ayuda de Play](https://support.google.com/googleplay/android-developer/answer/9898843?hl=es)). En concreto:

- al añadir sonido ([#33](https://github.com/jesuslcorominas/wwii/issues/33)), si hay explosiones o gritos;
- al añadir la partida en línea ([#40](https://github.com/jesuslcorominas/wwii/issues/40)), porque los jugadores
  pasan a interactuar entre sí.

Una respuesta falsa puede llevar a que Play retire la app: ante la duda, se contesta lo que mejor describa el
juego, aunque suba la edad.

#### Cuándo revisarlo

La política, las declaraciones y la ficha se revisan **antes** de publicar una versión que cambie los datos que se
tratan: al activar Firebase ([#35](https://github.com/jesuslcorominas/wwii/issues/35)) y al añadir cuentas
([#39](https://github.com/jesuslcorominas/wwii/issues/39)). Cuándo repetir el cuestionario IARC está en
[Clasificación de contenido](#clasificación-de-contenido-iarc).

### Cada release

1. Crear la rama `release/x.y.z` desde `develop`. En ella, poner esa versión en `app.versionName`
   (`gradle.properties`) y actualizar `distribution/whatsnew/whatsnew-es-ES` y `CHANGELOG.md`.
2. Empujar la rama. Se abre sola la PR a `main` y `Publish Android` sube la build a beta.
3. Para corregir algo, empujar más commits a la misma rama: cada push sube una build nueva a beta. Si se hacen
   varios pushes seguidos, los runs van de uno en uno y los intermedios pueden cancelarse; el último sí se sube.
   La PR sigue abierta mientras dure la prueba.
4. Cuando la build esté lista para todo el mundo, y con el `Publish Android` del último commit en verde,
   fusionar la PR. **Ese merge la publica en producción.**

Estos pasos dan por hecho que la app ya ha salido de borrador, como lo está desde el 30 de diciembre de 2026. Con la
app en borrador, el paso 2 no llega a la beta: ver
[La primera beta y la prueba interna](#la-primera-beta-y-la-prueba-interna).
En el paso 2 la versión se envía a revisión sola y se publica en la prueba abierta cuando se aprueba: ver
[Con la app fuera de borrador](#con-la-app-fuera-de-borrador).

La primera vez que se pase a producción, antes hay que tener completas en Play Console la ficha, las
declaraciones de la app (ver [Ficha y declaraciones](#ficha-y-declaraciones)) y los países de producción. Esa
primera vez `PLAY_ROLLOUT_FRACTION` tiene que estar sin crear: Play solo admite el despliegue gradual en las
actualizaciones ([ayuda de Play](https://support.google.com/googleplay/android-developer/answer/6346149?hl=es)).

### La primera beta y la prueba interna

`Publish Android` sube a la pista `beta` con la versión completada (`status: completed`). Mientras la app no tenga
ninguna versión publicada, Play la tiene en **borrador** y la API solo admite versiones con `status: draft`. El job
`Upload to Google Play (beta)` sube el AAB, pero falla al confirmar la edición con
`Only releases with status draft may be created on draft app.` No se confirma nada en Play, el `versionCode` sigue
libre y el AAB firmado queda como artefacto `android-bundle` del run. Relanzar los jobs fallidos da el mismo error
mientras la app siga en borrador.

La primera publicación se hace a mano, sin cambiar nada en la CI:

1. Descargar el artefacto `android-bundle` del run (se guarda 30 días) y descomprimirlo: dentro está el AAB.
2. Subirlo en Play Console → Probar y publicar → Pruebas → **Prueba interna** → Crear versión. El AAB se arrastra al
   recuadro de app bundles. La versión queda «Sin revisar» y disponible para los testers internos.
3. Enviar la app a revisión desde **Resumen de publicación**, con los países de producción, la ficha y las
   declaraciones completas (ver [Ficha y declaraciones](#ficha-y-declaraciones)).
4. Con la revisión aprobada, la app sale de borrador y en la lista de apps de Play Console aparece en «Prueba
   interna». Esa versión no hace falta pasarla a la prueba abierta: la siguiente rama `release/*` sube la suya a beta
   desde la CI (ver [Con la app fuera de borrador](#con-la-app-fuera-de-borrador)).

El `versionCode` subido a mano queda gastado en Play. El siguiente push a la rama `release/*` lo resuelve como cuenta
[El versionCode](#el-versioncode). Ninguna ejecución de `Publish Android` ha subido
ese bundle, así que fusionar la PR de release no lo promociona: falla en `promote` sin tocar producción.

### Con la app fuera de borrador

Comprobado con la 0.3.0 el 1 de enero de 2027, con la app en prueba interna desde el 30 de diciembre de 2026:

- `Upload to Google Play (beta)` sube el AAB y confirma la edición (`Successfully committed …`), con la misma
  configuración de la CI que falla en borrador (`status: completed`). No hubo que tocar nada.
- La versión se envía a revisión sola. En **Resumen de publicación** aparece en «Cambios en revisión» como «Prueba
  abierta → 0.3.0 → Iniciar lanzamiento completo». Primero pasan unas comprobaciones rápidas (Play las estima en
  hasta 12 minutos) y después la revisión.
- Con la **publicación gestionada** desactivada, la versión se publica en la prueba abierta en cuanto la revisión se
  aprueba, sin pasos a mano.

Queda por ver en un run que la versión llegue a los testers de la prueba abierta tras la revisión y que el merge en
`main` la promocione a producción. Hasta entonces, esa parte de [Cada release](#cada-release) es lo esperado, no lo
comprobado.

### Si algo falla

| Qué pasa | Qué hacer |
|---|---|
| «Falta configuración» | El mensaje nombra los secrets o la variable que faltan. No se ha publicado nada. Crearlos y relanzar el run |
| «Está firmado con otro certificado» | El keystore del secret no es el de la huella de `UPLOAD_CERT_SHA256`. Revisar cuál de los dos está mal |
| «Package not found» u otro rechazo de Play al subir que no sea el de la app en borrador | La app todavía no tiene ninguna versión subida a mano (ver [Crear la app y subir la primera versión a mano](#3-crear-la-app-y-subir-la-primera-versión-a-mano)) o la cuenta de servicio no tiene permisos sobre ella. Para el error de la app en borrador, ver la fila siguiente |
| `Only releases with status draft may be created on draft app.` al confirmar la subida a beta | La app sigue en borrador: no tiene ninguna versión publicada. No se ha confirmado nada y el `versionCode` sigue libre. Relanzar da el mismo error. Subir el AAB a mano a la prueba interna y enviar la app a revisión. Ver [La primera beta y la prueba interna](#la-primera-beta-y-la-prueba-interna) |
| Play Console dice que las pruebas abiertas están restringidas | Producción → Países/territorios no tiene países. Añadirlos ahí, lo que no publica nada, y elegirlos después en la prueba abierta |
| Play rechaza la subida a beta porque los cambios no se pueden enviar a revisión, con la app ya fuera de borrador | No está comprobado que pase. Lo esperable es que falten la ficha, las declaraciones o el cuestionario IARC. No se ha publicado nada y el `versionCode` sigue libre. Con todo completo, relanzar solo los jobs fallidos |
| El `versionCode` de la última subida automática ya está en Play | O se ha relanzado un run que ya había subido su build, o algo ocupó ese código. Mirarlo en Play Console antes de volver a empujar |
| «El último commit de la release no tiene un run…» al fusionar | Se fusionó antes de que esa build llegara a beta. No se ha tocado producción. Si su `Publish Android` acaba bien, relanzar los jobs fallidos de `Post-Release`. Si ese commit no va a tener build, promocionar una desde Play Console; entonces la GitHub Release se crea a mano |
| La promoción falla por otro motivo | No se crean la GitHub Release ni los instaladores. Corregir la causa y relanzar los jobs fallidos de `Post-Release` |

### Firmar en local

`androidApp/build.gradle.kts` lee los cuatro valores de variables de entorno o, si no están, de propiedades de
Gradle (por ejemplo en `~/.gradle/gradle.properties`, nunca en el del proyecto):

| Variable de entorno | Propiedad de Gradle |
|---|---|
| `KEYSTORE_FILE` (ruta absoluta al keystore) | `android.signing.storeFile` |
| `KEYSTORE_PASSWORD` | `android.signing.storePassword` |
| `KEY_ALIAS` | `android.signing.keyAlias` |
| `KEY_PASSWORD` | `android.signing.keyPassword` |

Con los cuatro, `./gradlew :androidApp:bundleRelease` genera el AAB firmado en
`androidApp/build/outputs/bundle/release/`. Sin ninguno, lo genera sin firmar, y `check` y las builds de debug
no cambian. Con solo una parte, empaquetar la release falla y nombra los que faltan. La build `benchmark`
sigue firmada con la clave de debug.

### Si se pierde la clave de subida

Con Play App Signing se puede registrar otra: se crea una clave nueva, se exporta su certificado y se pide el
cambio en la página de Play App Signing de Play Console
([ayuda de Play](https://support.google.com/googleplay/android-developer/answer/9842756?hl=es)). Después hay que
actualizar los cuatro secrets de firma y `UPLOAD_CERT_SHA256`.
