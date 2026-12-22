# Publicación

Cómo se distribuyen las versiones de la app fuera de las tiendas. Por ahora cubre el escritorio; la
versión web queda pendiente.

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
