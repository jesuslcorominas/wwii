# 0038. Hotseat: bandos asignados a jugadores numerados y pantalla de pasa el dispositivo

- **Estado:** Aceptada
- **Fecha:** 2026-12-09

## Contexto

La partida contra la IA ya separaba los bandos de la persona del dispositivo (`GameSession.yourSides`) de los
que juega la IA ([0036](0036-turno-de-la-ia-en-la-interfaz.md)). Faltaba que varias personas jugasen en el
mismo dispositivo por turnos (hotseat): decir al crear la partida quién lleva cada bando y tapar el tablero
cuando el dispositivo cambia de manos, sin que se vea la jugada anterior. Una misma persona puede llevar más
de un bando (en una partida de dos, uno lleva el Eje y el otro los Occidentales y la URSS), y entre sus bandos
el dispositivo no cambia de manos.

## Decisión

- **Jugadores numerados.** En «Nueva partida» cada bando que juega el escenario se asigna a «Jugador 1…N» o a
  la IA, con N el número de bandos; tocar la fila pasa al jugador siguiente y, tras el último, a la IA.
  Se puede crear como mucho un jugador nuevo (uno más que los de los otros bandos) y, tras cada cambio, los
  jugadores se renumeran 1, 2… en su orden, así que nunca falta un número. `Seat` es `Player(n)` o `Ai`. Si
  solo juega una persona, su chip sigue diciendo «Tú». Los bandos salen de los datos del escenario: no hay
  ramas por bando ni por reglamento.
- **Sesión.** Cada jugador es un `PlayerId` de `PlayerSeats`: `local` el jugador 1 (como hasta ahora),
  `local-n` los demás y `ai` la IA. `yourSides` pasa a ser los bandos de todos los jugadores salvo la IA, así
  que la IA, el HUD y el tablero no cambian. `isHotseat` dice si hay más de un jugador humano.
- **Pasa el dispositivo.** Paquete `ui.game.hotseat`. `Handoff.due` decide, con la sesión, el estado y el último
  jugador que tomó el dispositivo, a quién hay que pasarlo: al jugador del bando activo si es una persona
  distinta de ese último. Nunca en una partida de una sola persona, nunca para un bando de la IA, nunca entre
  fases de un bando ni entre bandos de un jugador. Tras el turno de la IA sale solo si le toca a otra persona.
  `PassDeviceScreen` ocupa el lugar del tablero, que no se compone mientras tanto (ni se ve ni se alcanza con
  el lector de pantalla), con el bando activo, el turno y «Soy el jugador n, empezar turno». Si el id del
  jugador no es de los del dispositivo, no inventa un número: dice «el siguiente jugador» y «Empezar turno».
  «Atrás» abre el menú de partida como en el tablero.
- **Quién tiene el dispositivo no se guarda.** Al empezar y al cargar nadie lo tiene, así que en hotseat la
  pantalla sale antes del tablero si el bando activo es de una persona.
- **Guardado.** El formato de partida no cambia (`GameJson` 9): `seats` ya guardaba jugador → bandos con ids
  libres. La cabecera de la lista gana `players` (opcional, 1 si falta) y `yourSides` lleva los bandos de
  todas las personas; la lista dice «Hotseat · n jugadores».
- **Fin de partida.** En hotseat no se dice «Has ganado» ni «Has perdido»: la pantalla nombra a los ganadores.

## Alternativas consideradas

- Un conjunto de bandos «humanos» (o Tú / Humano / IA, como el mock de «Nueva partida»): no distingue a una
  persona con dos bandos de dos personas, así que la pantalla saldría de más o no cabrían tres personas.
- Nombres de jugador: piden un campo por jugador y un formato de partida nuevo. Se dejan para más adelante;
  los textos dicen «jugador n».
- Guardar quién tiene el dispositivo: al cargar no se sabe quién lo sostiene; mostrar la pantalla es lo seguro.
- Mostrar la pantalla también al pasar a la IA: el turno de la IA es público y se ve en el tablero.

## Consecuencias

- Las partidas guardadas antes cargan igual: el jugador 1 sigue siendo `local` y una cabecera sin `players` es
  de una persona.
- Una partida de una persona contra la IA se juega como antes.
- El código del hotseat vive en su propio paquete; `GameScreen` solo gana el estado del último jugador y una
  rama que muestra la pantalla en lugar del tablero.
- No hay información oculta entre bandos más allá de tapar el tablero al cambiar de manos.
