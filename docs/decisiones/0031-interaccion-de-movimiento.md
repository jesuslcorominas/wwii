# 0031. Interacción de movimiento: opciones del motor, vista previa en seco y deshacer por replay

- **Estado:** Aceptada
- **Fecha:** 2026-12-06

## Contexto

La partida contra la IA (M2) necesita que el jugador mueva sus fichas con el dedo (#19). Hace falta
seleccionar una ficha o una de la pila de un transporte, ver adónde puede ir y por dónde, confirmar,
embarcar y desembarcar, y deshacer dentro de la fase de movimiento. Todo movimiento legal tiene que ser
posible y ninguno ilegal, en un teléfono de 6" y sin toques erróneos frecuentes.

Hay tres restricciones previas. La interfaz no decide reglas
([ADR 0002](0002-motor-puro-y-determinista.md)). La partida es su estado inicial más sus acciones, y se
valida por replay. El tablero dibuja sin asignaciones por fotograma
([ADR 0028](0028-render-del-tablero.md)).

## Decisión

- **Opciones solo del motor.** Lo que puede hacer la ficha seleccionada sale de las consultas de `core`:
  `Transport.reachable` para mover, `Transport.boardingOptions` para embarcar y `Transport.landingOptions`
  para desembarcar. Cada opción es la acción que el motor acepta. La interfaz no calcula alcances ni
  costes.
- **Ruta sin agresión.** Una misma casilla puede alcanzarse por varias rutas. Si alguna llega sin meter
  en la guerra a una nación que no lo está, se ofrece esa, aunque otra sea más barata. La busca el mismo
  buscador del motor con `Belligerence.withoutNewWars()`. La acción final se valida siempre con la
  beligerancia del reglamento.
- **Vista previa en seco.** Tocar un destino aplica la acción con `GameEngine.apply` sin guardar el
  resultado. La vista previa muestra la ruta y la ficha fantasma. Si el resultado trae
  `NationEnteredWar`, la confirmación abre un diálogo que nombra esas naciones, con el nombre del
  catálogo. Un segundo toque en el mismo destino o «Mover» confirma la acción.
- **Pilas.** Va una ficha por hex, así que la única pila es un transporte con carga. Tocarla selecciona
  el transporte, que se mueve con su carga. La carga se elige en una lista del panel, con filas de
  48 dp, para desembarcarla.
- **Deshacer por replay.** `PlayLog` guarda el estado inicial, las acciones aplicadas y, de la fase de
  movimiento en curso, el estado con que empezó. Deshacer quita la última acción de la fase y rehace
  el estado con `GameEngine.replay` desde el inicio de la fase con las que quedan. No existe una acción
  de deshacer: lo deshecho nunca llega a la lista de la partida.
  - El movimiento no tira dados, así que el generador queda igual.
  - Deshacer una invasión devuelve a la nación a la neutralidad: el estado es idéntico al de antes.
  - Cerrar la fase cierra la ventana de deshacer.
- **Zoom mínimo para jugar.** Por debajo del zoom de juego (hex de menos de 44 dp) no se selecciona ni se
  mueve. Un toque sobre una ficha propia o un destino solo acerca la cámara al zoom de juego, centrada
  en ese hex.
- **Interacción pura.** `MoveInteraction` es una función del registro de la partida, la selección y el
  toque. Devuelve la nueva selección y un efecto: aplicar, acercar la cámara o nada. El composable solo
  guarda la selección y ejecuta el efecto.
- **Dibujo precalculado.** Resaltados, ruta y fantasma se construyen al cambiar la selección. Trazos e
  insignias se cachean por escala y tamaño, así que un fotograma quieto no asigna nada.

## Alternativas consideradas

- **Pila de estados para deshacer.** Es igual de correcta con un motor puro, pero duplica la fuente de
  verdad. El replay deja las acciones como única verdad y cuesta, como mucho, rehacer las acciones de
  una fase.
- **Acción `Undo` en el motor.** Metería en la partida acciones que no son jugadas y complicaría el
  replay y el juego en línea.
- **Validar cada hex con el motor para construir el alcance.** Es correcto, pero exige cientos de
  aplicaciones por selección. Solo se aplica en seco la acción en vista previa, y los desembarques,
  que son pocos hexes, para saber si obligan a combatir.
- **Filtrar en la interfaz los destinos del aéreo con carga.** Sería reimplementar la regla del
  aeropuerto fuera del motor. Por eso existe `Transport.reachable` en `core`.
- **Mover al primer toque, confiando en deshacer.** En un móvil provoca jugadas por error.
- **Editar la ruta por etapas.** Permitiría elegir entre rutas legales con otras diferencias (coste,
  puente de estrecho). Queda como mejora posterior, resuelta después en el
  [ADR 0040](0040-edicion-de-ruta-por-etapas.md).

## Consecuencias

- Toda acción ofrecida es aceptada por el motor. Un test con los datos reales y los dos reglamentos lo
  comprueba, y comprueba también que los hexes no ofrecidos se rechazan.
- La partida guardada sigue siendo estado inicial más acciones, sin rastro de lo deshecho.
- Al mismo destino solo se ofrece una ruta. Las rutas alternativas que no cambian la agresión pero sí
  otra cosa (gastar el paso de un puente de estrecho, por ejemplo) se eligen editando la ruta por etapas
  ([ADR 0040](0040-edicion-de-ruta-por-etapas.md)).
- La IA sigue usando `Movement.reachable` y puede intentar mover un aéreo con carga a un hex que el
  motor rechaza. No es un error, porque la IA descarta el rechazo, pero puede pasar a
  `Transport.reachable`.
- El panel de movimiento ocupa el cuerpo del panel del HUD mientras hay una ficha seleccionada
  (ADR 0033).

## Combate

La fase de combate (#20) sigue el mismo patrón: candidatos baratos, el motor decide y la interfaz solo
guarda la selección y ejecuta efectos.

- **Objetivo primero.** Tocar un hex enemigo atacable lo hace objetivo y propone los atacantes propios
  vecinos que pueden combatir: los obligados a atacarlo primero y, después, el resto por id. Cada uno se
  queda solo si `Combat.preview` sigue aceptando el combate y su tipo no cambia, así que la propuesta se
  para en el máximo del sistema y nunca se vuelve un ataque combinado por su cuenta. Tocar fichas propias
  y otros hexes enemigos los añade o quita. El ataque combinado sale de la composición: una de superficie
  y una aérea contra un solo defensor.
- **Vista previa sin dados.** La probabilidad es la de `Combat.preview`. Un `DeclareCombat` nunca se
  aplica en seco: `GameEngine.apply` tiraría los dados del estado y la vista previa revelaría el
  resultado. Por eso `CombatPreview.Legal` trae los eventos de la agresión, para avisar de una entrada en
  guerra con el mismo diálogo que el movimiento.
- **Resultado desde los eventos.** El panel muestra la cara y el resultado de cada tirada
  (`CombatRound`), el ganador, las tiradas de eliminación y las fichas eliminadas y retiradas, sin saber
  qué sistema de combate se juega: hay una fila por elemento de las listas del evento.
- **Dados como presentación.** La tirada ya está aplicada cuando los dados empiezan a girar. Giran 600 ms
  con animaciones completas, 300 ms con rápidas y nada sin animaciones, pasando por las caras del sistema
  sin usar el generador de la partida.
- **Avance propuesto.** Si queda un avance abierto, se propone el primer superviviente que el motor deja
  entrar en el primer hex vaciado. Tocar otro superviviente u otro hex lo cambia, y «No avanzar» lo deja
  abierto hasta el siguiente combate o el cierre de la fase.
- **Obligaciones.** `Combat.openObligations` da las fichas obligadas con objetivos abiertos, con el mismo
  criterio que usa el motor para no cerrar la fase. Llevan la insignia «debe combatir» y el panel las
  cuenta; tocar el recuento propone el combate de la primera.
- **Fase por lo que admite.** La interfaz elige panel e interacción con `Ruleset.actionsIn(fase)`: la
  fase que admite `MoveCounter` es la de movimiento y la que admite `DeclareCombat`, la de combate.
- **En el HUD.** Con un combate en marcha, el panel de combate ocupa el cuerpo del panel del HUD, como
  el de movimiento, y el botón de fase sigue al pie. Sin combate seleccionado, el recuento de
  obligaciones y la pista van encima del resumen.
- **Declaración en horizontal.** Atacantes y defensores van en dos columnas, cada ficha con su factor
  al final, para que la probabilidad y las bajas esperadas se vean sin desplazar en un móvil en vertical.
  El nombre solo pasa a una segunda línea si la columna es estrecha, como en el panel lateral. Solo la
  pista de cómo cambiar el ataque puede quedar debajo.
- **Sin deshacer.** `PlayLog` solo deshace dentro de la fase de movimiento. Un combate tira dados y un
  avance depende de él, así que ninguno de los dos se deshace.

Alternativas descartadas: deshacer el avance, que no tira dados pero obligaría a abrir otra ventana en
`PlayLog`; deducir la cara del dado desde el total, que repetiría en la interfaz la fórmula de cada
sistema; y explicar las reglas en el panel («si pierdes, retirada»), que exigiría ramificar por la
configuración: el panel muestra datos del motor.
