# 0040. Edición de la ruta por etapas: alcance con prefijo en el motor

- **Estado:** Aceptada
- **Fecha:** 2026-12-19

## Contexto

La vista previa de un movimiento ofrece una sola ruta por destino: la más barata, o la que no mete a
ninguna nación en la guerra si existe ([ADR 0031](0031-interaccion-de-movimiento.md)). Hay rutas legales
al mismo destino con otras consecuencias que no se pueden elegir. El caso que lo pide es el puente de
estrecho: la ruta más barata puede cruzar un estrecho y gastar un paso del puente de la naval del turno
aunque haya otra ruta legal, más larga, que no lo gasta.

La acción de movimiento ya lleva la ruta entera, así que el motor la acepta tal cual. Lo que falta es
componerla: la interfaz no calcula alcances ni costes ([ADR 0002](0002-motor-puro-y-determinista.md)), y
`core` solo sabía buscar el alcance desde la casilla de la ficha con su factor entero. Además, el panel
no decía que la ruta gasta el puente.

## Decisión

- **Alcance con prefijo en el motor.**
  - `Movement.reachableVia` busca adónde puede acabar una ficha siguiendo una ruta ya fijada (el
    prefijo). `Transport.reachableVia` le añade el filtro de aeródromo del aéreo con carga.
  - Recorre el prefijo con las mismas reglas de paso que `MoveCounter`: vecinos o puente abierto, sin
    repetir hexes, sin pasar por una zona de control enemiga y dentro del factor.
  - Sigue la búsqueda con el coste ya gastado y la penalización de montaña ya pagada, sin volver a los
    hexes pisados. Un prefijo ilegal no tiene continuación.
- **Etapas posibles.** El resultado lista también los hexes por los que la ficha puede pasar y seguir,
  valgan o no como final (por ejemplo, un hex propio que se cruza pagando el paso por encima). Excluye los
  que la paran, que son las zonas de control enemigas. Todas las rutas que devuelve empiezan por el
  prefijo.
- **Cambio aditivo.** La búsqueda acepta un arranque opcional. Sin él hace lo mismo que antes y no guarda
  nada más, así que `reachable`, `explain` y `MoveCounter` no cambian.
- **Edición en la interfaz.**
  - En la vista previa de un movimiento, «Cambiar ruta» abre la edición con la ruta de esa vista previa.
    El botón ocupa el sitio de «Deshacer», que vuelve al cancelar la vista previa, para que el panel no
    crezca en un teléfono.
  - Tocar una etapa posible la fija. El tramo hasta ella es el paso directo desde la última etapa cuando
    el motor lo acepta y, si no, el camino más barato. Así toda ruta legal se puede componer hex a hex.
  - El resto de la ruta es la continuación más barata hasta el destino. Se prefiere la que no mete
    naciones en la guerra, como en la vista previa.
  - Cada ruta se valida con `GameEngine.apply` en seco. Si una etapa deja el destino fuera de alcance, o
    el motor rechaza la ruta, la etapa no se añade y el panel da el motivo del motor.
  - «Quitar etapa» quita la última, y tocar el destino o «Mover» juega la ruta editada.
- **Destino fijo.** Durante la edición el destino no cambia. Para ir a otro sitio se cancela y se toca
  otro destino.
- **Puente a la vista.** El panel avisa cuando la vista previa cruza un puente, con los eventos
  `StraitCrossed` del motor.

## Alternativas consideradas

- **Calcular la continuación en la interfaz** a partir de vecinos y costes. Es repetir reglas fuera del
  motor.
- **Validar en seco cada hex candidato** y resaltar solo las etapas que mantienen el destino. Son
  cientos de búsquedas por toque. Se resaltan las etapas posibles y se rechaza con su motivo la que
  pierde el destino.
- **Poner la ficha en la etapa con el factor restante** y usar `Movement.reachable`. Pierde la
  penalización de montaña ya pagada y los hexes ya pisados, y fabrica estados que el motor no conoce.
- **Una acción de motor por etapa.** La acción ya lleva la ruta entera, y no hace falta tocar el formato
  de partida.

## Consecuencias

- Cualquier ruta legal a un destino se puede elegir. En particular, se puede llegar al otro lado de un
  estrecho sin gastar el puente cuando hay otra ruta legal.
- Un mismo puente no se puede cruzar dos veces en un movimiento: un estrecho une solo dos orillas y la
  ruta no repite hexes.
- La edición no cubre la ruta a pie hasta un transporte al embarcar.
- La IA no cambia: sigue con `Movement.reachable`.
