# 0034. Formato de partida guardada, versionado y almacén por plataforma

- **Estado:** Aceptada
- **Fecha:** 2026-12-06

## Contexto

Una partida contra la IA tiene que poder dejarse y retomarse en Android, iOS, escritorio y web, y volver
exactamente al mismo punto. El motor ya define una partida como estado inicial (que lleva la semilla, el
generador y la configuración del reglamento) más la lista de acciones, y `GameJson` la serializa
([0014](0014-estado-de-partida-y-reglamento-enchufable.md)). Faltaba lo que la interfaz necesita para
retomarla: quién juega cada bando y con qué dificultad juega la IA. También faltaba dónde guardarla:
el almacén clave-valor de los ajustes ([0029](0029-navegacion-propia-y-ajustes-persistentes.md)) está
pensado para valores pequeños.

Las partidas guardadas son datos que vienen de fuera de la app: pueden estar dañadas, a medio escribir o
ser de una versión del juego más nueva o más vieja. Ninguna puede tumbar la app.

## Decisión

- **El formato del motor, versión 9.** El documento de partida guardada de `GameJson` gana dos campos
  opcionales: `seats` (los bandos de cada jugador, `PlayerSeats`) y `aiProfile` (el perfil de la IA).
  `GameState` no cambia. El replay no usa ninguno de los dos: la IA juega con acciones normales, así que
  rehacer una partida con IA no llama a la IA.
- **Lectura tipada y migración.** `GameJson.readSavedGame` devuelve la partida, con la versión de la que
  se migró si no es la actual, o la lista de problemas, sin lanzar excepciones. Lee las versiones 8 y 9
  (la 8 es la 9 sin asientos ni perfil) y escribe siempre la 9. Cualquier otra versión es
  `UnsupportedFormatVersion`. Las funciones que lanzan siguen para quien ya las usa.
- **Una entrada por partida, cabecera y cuerpo juntos.** Cada partida guardada es un único texto: en la
  primera línea, una cabecera con versión propia (fecha de guardado, campaña, reglamento base, turno,
  fase, bandos de la persona y de la IA); en la segunda, la partida en `GameJson` 9, que siempre ocupa
  una línea. Se escriben de una vez, así que la cabecera nunca describe otra partida que la de debajo. La
  lista y «Continuar» leen solo la cabecera; cargar decodifica y hace el replay. El autoguardado y
  «Guardar partida» sobrescriben la misma entrada, y se borra al acabar la partida.
- **Almacén propio por plataforma (`SaveStorage`, expect/actual).** Ficheros en Android (`files/saves`),
  iOS (`Application Support/saves`) y escritorio (carpeta de datos del usuario del sistema). Cada
  escritura va a un fichero temporal que después se renombra sobre la entrada, así que nunca queda una
  entrada a medias. En web, `localStorage` con claves `saves/<id>`: cada `setItem` sustituye el valor
  entero. Ningún método lanza: un fallo de la plataforma (sin espacio, cuota superada) es un resultado.
- **Errores tipados de punta a punta.** Una entrada ilegible, sin partida, de versión desconocida, de una
  campaña que ya no está en los datos o cuyo replay rechaza una acción es una partida no cargable
  (`SaveProblem`). La lista la muestra atenuada, con el motivo y la opción de borrarla. Un fallo al
  escribir se ve en el menú de partida y la partida sigue.
- **Fuera del hilo de interfaz.** Codificar, escribir, leer y rehacer partidas enteras corre en
  segundo plano. Las escrituras van en cola, en el orden en que se piden, para que un guardado posterior
  nunca quede debajo de uno anterior.
- **El despliegue automático, con acciones.** Hasta que exista la pantalla de despliegue, la partida
  nueva se despliega con acciones `PlaceCounter` y `EndPhase` del motor en lugar de tocar el estado, para
  que la partida guardada sea de verdad estado inicial más acciones.

## Alternativas consideradas

- **Guardar en `KeyValueStore`:** en escritorio `java.util.prefs` no admite valores de más de 8 192
  caracteres, y en Android e iOS `SharedPreferences` y `NSUserDefaults` cargan todo en memoria. Una campaña
  larga ocupa cientos de KB. Descartada.
- **Cabecera y cuerpo en dos entradas:** la lista leería menos, pero un fallo entre las dos escrituras deja
  una cabecera que no corresponde a su partida. Descartada a favor de una sola escritura.
- **Instantáneas del estado además de las acciones:** duplican la verdad y no se pueden validar por replay.
- **Guardar como inicial el estado tras el despliegue automático:** rompe que el inicial sea el de
  `GameEngine.start`, lo que el juego en línea comprobará.
- **Fecha, nombres y demás datos de presentación dentro de `GameJson`:** mezclarían la interfaz con el
  formato del motor, que también usará Firestore. Van en la cabecera de la interfaz.
- **IndexedDB en web:** asíncrona y con mucha interoperabilidad en Wasm, para tamaños que caben en
  `localStorage`.
- **Una fuente común `java.io` para Android y escritorio:** un source set compartido solo por los dos
  desactiva la jerarquía por defecto del plugin de Kotlin. La clase de ficheros se repite en los dos.

## Consecuencias

- Cambiar el formato de la partida exige subir `GameJson.FORMAT_VERSION` y decidir si la versión anterior
  se lee (migración) o se rechaza con su motivo; ya hay partidas guardadas en los dispositivos.
- Cambiar la cabecera exige subir su versión; una cabecera de otra versión es una partida no cargable.
- En web caben pocas campañas largas (unos 5 MB por sitio); al llenarse, guardar falla con aviso. El
  guardado en la nube con límite por jugador va aparte.
- «Atrás» en la partida abre y cierra el menú de partida. Antes, el tablero quita la selección o la vista
  previa que haya (`BackDispatcher`).
