# 0029. Navegación propia y ajustes persistentes por plataforma

- **Estado:** Aceptada
- **Fecha:** 2026-12-05

## Contexto

La app sale de su pantalla de prueba y tiene un flujo fuera del tablero: splash, menú principal, nueva
partida, ajustes, créditos, la partida y su fin ([navegación del diseño](../diseno/navegacion.md)). Tiene
que funcionar igual en Android, iOS, escritorio y web, con «Atrás» del sistema o por gesto en móvil y
`Esc` en escritorio y web. La partida que arranca nueva partida lleva objetos del motor (`GameContext`,
`GameState`) que no son serializables, y todavía no se guardan partidas.

Los ajustes (sonido, animaciones, idioma, tamaño del texto y tramas de bando) tienen que guardarse
entre sesiones en las cuatro plataformas y aplicarse al momento, incluido el cambio de idioma.

## Decisión

- **Navegación propia en `commonMain`.** Una pila de destinos (`Destination`, una interfaz sellada) en
  un `Navigator` recordado en la raíz de la app. «Atrás» quita el último destino; la partida y su fin
  vuelven siempre al menú principal, y desde el menú no se intercepta, así que el sistema cierra la app.
  Llega por `BackHandler` de Compose Multiplatform (botón y gesto en Android, gesto de borde en iOS) y
  por `Esc` en la raíz. La pila no se restaura si el sistema mata el proceso: eso llega con guardar y
  cargar partidas.
- **Ajustes en un almacén clave-valor por plataforma.** Una interfaz `KeyValueStore` con su
  implementación en cada plataforma: `SharedPreferences` en Android, `NSUserDefaults` en iOS,
  `java.util.prefs` en escritorio y `localStorage` en web. `SettingsRepository` guarda cada ajuste en su
  clave y, al leer, un valor ausente, ilegible o fuera de rango vuelve al de por defecto.
- **Los ajustes se aplican desde la raíz.** El idioma fija el de los recursos de Compose en cada
  plataforma (`Locale`, `AppleLanguages` o un `navigator.languages` redefinido en web) y recompone la
  interfaz; el tamaño del texto multiplica la escala de fuente del sistema; las animaciones y las tramas
  de bando se exponen como `CompositionLocal` para que el tablero y los diálogos las lean.
- **Tamaño de ventana propio.** Los tres umbrales de Material 3 (600 y 840 dp) salen de
  `BoxWithConstraints` ([0007](0007-layout-por-tamano-de-ventana.md)).

## Alternativas consideradas

- **Navigation Compose multiplataforma:** sus rutas serializables no encajan con pasar la partida
  arrancada y añade una dependencia para seis destinos. Su ventaja, restaurar la pila tras matar el
  proceso, no sirve mientras no se guarden partidas; se puede revisar entonces.
- **Una librería de ajustes multiplataforma:** dependencia de terceros para cuatro implementaciones de
  una interfaz de dos métodos.
- **Window size class de `material3-adaptive`:** otra dependencia para tres umbrales.
- **Cambiar el idioma solo al reiniciar:** más simple, pero el ajuste parece no funcionar.

## Consecuencias

- Añadir una pantalla es añadir un destino y su caso en la raíz; los tests de la pila corren en JVM sin
  interfaz.
- El destino de la partida recibe la partida arrancada (contexto, estado, asientos y dificultad de la
  IA) y avisa con el estado final para ir al fin de partida.
- El tablero todavía no lee `LocalSideHatching` ni `LocalAnimationLevel`: no dibuja tramas ni tiene
  animaciones. Quien las añada tiene que respetar esos dos ajustes.
- Un ajuste nuevo es un campo de `AppSettings` con su valor por defecto, su clave y, si tiene rango, su
  comprobación al leer.
- En web, el cambio de idioma depende del script de `webApp/.../index.html` que redefine
  `navigator.languages`.
