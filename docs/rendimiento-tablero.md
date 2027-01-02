# Rendimiento del tablero

Cómo se mide el tablero (`ui/.../board`), qué ha salido en cada plataforma y qué falta por medir. El
objetivo es 60 fps con el mapa completo en un móvil de gama media. La estrategia de render está en
[0028. Render del tablero](decisiones/0028-render-del-tablero.md).

## Qué se mide

Un **recorrido fijo de cámara** de 20 s sobre la campaña de muestra (mapa completo, 1939 hexes y todas
las fichas del despliegue inicial). Parte del mapa entero, baja al zoom operacional, al de juego y al de
detalle, barre de Europa central al este, al Mediterráneo y al oeste, y vuelve a alejarse. El zoom
avanza en escala logarítmica, como un pellizco. El recorrido es el mismo en todas las plataformas
(`CameraTour`), así que las cifras se pueden comparar entre ellas y entre versiones.

Durante el recorrido se registra el intervalo entre fotogramas (`withFrameNanos`). Al terminar se
muestra, y se escribe en la salida estándar como `Board benchmark: …`:

| Cifra | Qué es |
|---|---|
| `frames` | Fotogramas del recorrido |
| `avgFps` | Fotogramas por segundo de media |
| `p95Ms` | Percentil 95 del intervalo entre fotogramas, en ms |
| `worstMs` | Peor intervalo, en ms |
| `over25ms` | Intervalos de más de 25 ms: en una pantalla de 60 Hz, al menos un refresco perdido |

A 60 Hz el intervalo oscila alrededor de 16,7 ms por la propia sincronización con la pantalla, así que
se cuentan como perdidos los que superan 25 ms y no los que pasan de 16,7.

## Cómo lanzarlo

Con el tablero abierto, la tecla `B` lanza el recorrido y la `F` muestra los fps en vivo. Para medir sin
teclado, cada lanzador lo arranca solo al abrir:

| Plataforma | Cómo |
|---|---|
| Escritorio | `env WWII_BENCHMARK=1 ./gradlew :desktopApp:run` |
| Android | `./gradlew :androidApp:assembleBenchmark`, instalar `androidApp-benchmark.apk` y `adb shell am start -n com.jesuslcorominas.mesademando.wwii/.android.MainActivity --ez benchmark true`; el resultado sale en `adb logcat` |
| iOS | Compilar `iosApp` en Release y lanzar con la variable `WWII_BENCHMARK=1` (en el simulador: `env SIMCTL_CHILD_WWII_BENCHMARK=1 xcrun simctl launch --console-pty <dispositivo> com.jesuslcorominas.mesademando.wwii`) |
| Web | Abrir la página con `?benchmark` en la URL; el resultado sale en la consola del navegador |

En Android se mide el tipo de build `benchmark`: copia la configuración del release y solo cambia la
firma, que es la clave local de debug, para poder instalarlo. La firma y la configuración de `release`
no se tocan, y el APK `benchmark` no se publica nunca: es solo para medir. Un build debug de Compose es
varias veces más lento y no dice nada del rendimiento real.

La ventana o la pestaña tiene que estar en primer plano y a la vista: el navegador y los sistemas
operativos estrangulan los fotogramas de lo que está en segundo plano. La máquina debería estar en
reposo; con otras compilaciones en marcha, las cifras del emulador varían mucho entre pasadas.

## Resultados

Medido el 5 de diciembre de 2026 sobre la rama del tablero, con un portátil Apple M3 Pro (18 GB) como
anfitrión.

Condiciones: la máquina no estaba en reposo. La carga media era de 5 a 6, con Android Studio abierto
(en torno al 100 % de una CPU) y un segundo emulador en marcha. Con esa carga, las tres pasadas de
Android dieron entre 56,8 y 57,7 fps, y las de escritorio e iOS, una pasada cada una, cifras parecidas a
las de pasadas anteriores. Antes, con la carga por encima de 16 por otras compilaciones, el mismo APK
del emulador daba entre 16 y 45 fps según la pasada: esas cifras no se usan. Una medición en reposo
debería dar lo mismo o algo mejor.

| Plataforma | Equipo | avgFps | p95Ms | worstMs | over25ms |
|---|---|---|---|---|---|
| Escritorio (JVM) | M3 Pro, ventana en una pantalla de 60 Hz | 59,6 | 18,3 | 160,0 | 3 de 1192 |
| iOS (Release) | Simulador iPhone 17 Pro, iOS 26.4 | 59,9 | 16,7 | 35,4 | 2 de 1198 |
| Android (benchmark) | Emulador Medium Phone, Android 12 (API 31), 1080 × 2400 a 420 dpi, HWUI con GL | 57,4 (56,8–57,7 en tres pasadas) | 16,7 | 66,7 | 41 de 1149 (3,6 %) |
| Web (Wasm) | Sin medir | — | — | — | — |
| Móvil real de gama media | Sin medir | — | — | — | — |

Lo que sigue pendiente, en [#101](https://github.com/jesuslcorominas/wwii/issues/101):

- **Móvil real de gama media.** Es el objetivo de la issue y no se ha medido: el emulador y el
  simulador corren sobre la CPU y la GPU del portátil y no representan un móvil. Para medirlo, instalar
  el APK `benchmark` en un Android de gama media (o el Release de iOS en un iPhone) y lanzar el recorrido
  como arriba. Una media de 55 fps o más, con menos de un 5 % de fotogramas perdidos, cumple el
  objetivo.
- **Web.** El tablero funciona en la web (comprobado con zoom, rueda y teclado), pero la única medición
  hecha fue en una pestaña en segundo plano, con el navegador estrangulando los fotogramas, y no vale.
  Hay que repetirla con `?benchmark` en una pestaña a la vista.
- En el emulador de Android, el renderer de HWUI se fijó en GL (`adb shell setprop debug.hwui.renderer
  skiagl`): por defecto usaba Vulkan por software (lavapipe) y no llegaba a 4 fps con nada.

## Qué se optimizó y por qué

Medido con el recorrido en el emulador de Android, que es donde más se notaba cada coste. Las cifras de
la primera fila son de un build debug; las demás, del build `benchmark`.

| Cambio | Antes | Después |
|---|---|---|
| El rayado fuera de juego deja de recortarse con `clipPath` (HWUI rasteriza el recorte por software en cada fotograma): las líneas se cortan contra cada hexágono al preparar la escena, a varios espaciados | 3,4 fps (debug) | 43 fps (debug) |
| Las capas de trazo (rejillas, costa, ríos, fronteras, frente y rayado) se dibujan como lotes de líneas (`drawRawPoints`) en bloques con culling, no como paths con trazo, que HWUI vuelve a teselar al cambiar el zoom | 45 fps | 54,5 fps |
| Los tintes de control y el fondo fuera de juego se rellenan con el contorno de cada región, no con un hexágono por hex (unos 6800 vértices menos) | — | sin cambio medible con la máquina cargada; se mantiene porque reduce el trabajo |
| Cada ficha se pinta una vez por aspecto y tamaño en una imagen, y los fotogramas solo la estampan | 55 fps, 6–15 % perdidos | 58 fps, 3 % perdidos |

Se probaron y se descartaron un halo de etiquetas hecho con ocho copias de relleno (no mejoraba nada al
texto con trazo, que además se ve mejor) y quitar el discontinuo de las fronteras (no influía).
