# Partida online: contrato

Qué se guarda de una partida online, quién puede cambiarlo, qué comprueba cada parte y con qué interfaz lo
usa la app. El motor, las reglas de Firestore y las pantallas se escriben a partir de este documento.

> Estado: el módulo `:online` tiene las interfaces, el replay, el veredicto, las clases que llevan la
> lista de partidas, la sala y la partida, y un repositorio y una cuenta en memoria. Faltan las reglas de
> Firestore definitivas, el SDK y las pantallas. El modelo se ha probado en el proyecto de Firebase de
> desarrollo, en el plan gratuito, con reglas y una app de prueba en el emulador de Android. Lo que queda por
> probar está en [Sin comprobar](#14-sin-comprobar).

Decisiones de fondo: [0051. Modelo de partida online](decisiones/0051-modelo-de-partida-online.md) y
[0052. Dados de la primera versión online](decisiones/0052-dados-online-de-la-semilla.md).

## 1. Alcance y quién comprueba qué

La primera versión: dos personas, partida por código, los tres escenarios con los dos reglamentos, plazo de
24 o 48 horas, Android, y cuenta anónima o de Google. El formato no supone dos jugadores ni bandos concretos.

| Quién | Qué garantiza | Qué no puede |
|---|---|---|
| Reglas de Firestore | Quién escribe, en qué estado, con qué campos, en qué orden y cuándo. Nadie edita ni borra un envío | Ejecutar el motor: no saben si una jugada es legal ni a quién le toca después |
| Replay en cada app | Legalidad de cada envío, a quién le toca, y el resultado | Impedir que se escriba algo ilegal: solo lo detecta |
| Nadie | | Lo que una app modificada enseñe a su propio dueño, ni que calcule cosas con los datos que ya tiene ([dados](#6-dados)) |

**El resultado que enseña la app sale siempre de su replay, nunca del documento.** Por eso el documento no
guarda ganador.

## 2. Documentos

`uid` es el identificador de Firebase Auth. «Hora» es siempre `request.time`: las reglas exigen esa igualdad.
Un documento con campos que no estén aquí se rechaza.

### `config/online`

| Campo | Tipo | Qué es |
|---|---|---|
| `compat` | entero ≥ 1 | Compatibilidad mínima para crear, unirse y empezar ([§8](#8-compatibilidad)) |

La lee cualquiera con sesión. Solo se escribe desde la consola.

### `players/{uid}`

| Campo | Tipo y límite | Qué es |
|---|---|---|
| `name` | texto, 1 a 20 caracteres, sin saltos de línea | Nombre corto |
| `createdAt` | hora | Alta. Se escribe al crear el perfil; cambiar el nombre no lo toca |

Lo lee, escribe y borra solo su dueño. El rival ve la copia del nombre que hay en la partida. Ni el correo ni
el nombre de Google se copian a Firestore.

### `codes/{código}`

El id es el código: 8 caracteres de `A-Z` y `2-9`, sin `I` ni `O` (`^[A-HJ-NP-Z2-9]{8}$`).

| Campo | Tipo | Qué es |
|---|---|---|
| `game` | texto | Id de la partida |
| `owner` | uid | Quien la creó |

Se lee por id (`get`), nunca se lista. Lo crea el dueño junto con la partida y lo borra al empezarla o al
cerrar la sala. No se edita.

### `games/{id}`

El id lo genera la app antes de crear: 20 caracteres `A-Za-z0-9`. **Todos los campos están siempre presentes**,
también los que aún no tienen valor; qué se escribe en cada momento está en
[Valores que escribe cada operación](#valores-que-escribe-cada-operación).

| Campo | Tipo y límite | Lo fija | Qué es |
|---|---|---|---|
| `code` | texto, 8 | crear | Código de la sala |
| `scenario`, `ruleset` | id, 1 a 40 (`^[a-z0-9_-]+$`) | crear | Escenario (`setup`) y reglamento |
| `players` | entero | crear | Número de asientos. En la primera versión, 2 |
| `sides` | mapa bando → asiento, 2 a 4 entradas | crear | Qué asiento juega cada bando. Un asiento puede llevar varios, pero un bando no se reparte entre dos. Los ids de bando son los de `GameJson` |
| `firstSeat` | entero | crear | Asiento que empieza: el del primer bando de la secuencia, que no depende de dados |
| `deadlineMinutes` | entero | crear | Plazo por turno: 1440 o 2880 |
| `maxMissed` | entero, 1 a 9 | crear | Turnos perdidos seguidos con los que el rival puede cerrar la partida. La app pone 2 |
| `roomDays` | entero, 1 a 30 | crear | Días que la sala espera sin empezar. La app pone 7 |
| `compat` | entero ≥ 1 | crear | Compatibilidad con la que se juega entera |
| `dice` | `seed` o `rival_values` | crear | Modelo de dados. En la primera versión, `seed` ([§6](#6-dados)) |
| `seedHash` | hex, 64 | crear | SHA-256, en minúsculas, del texto hexadecimal de la mitad de semilla del creador |
| `createdAt` | hora | crear | Con `roomDays`, da la caducidad de la sala |
| `uids` | lista de uid, máximo `players` | crear, unirse, salir | Jugadores por asiento. El 0 es el creador |
| `names` | mapa uid → texto (1 a 20) o nulo | crear, unirse, salir, borrar nombre | Nombre corto de cada uno; nulo si borró la cuenta |
| `seeds` | mapa uid → hex, 32, en minúsculas | unirse, salir, empezar | Mitades de semilla ya enseñadas. La del creador no está hasta empezar |
| `state` | texto | cada operación | Ver [§3](#3-estados-y-operaciones) |
| `open` | booleano | cada operación | Falso si `state` es final. Es el filtro de «Mis partidas» |
| `op` | texto | cada operación | Última operación. Dice a las reglas qué rama comprobar |
| `last` | entero, 0 a 1000 | enviar | Número del último envío |
| `turn` | uid o nulo | empezar, enviar | A quién le toca. Nulo antes de empezar y tras el envío con `over`. Los demás cierres no lo tocan |
| `turnStartedAt` | hora o nulo | empezar, enviar | De aquí sale el plazo |
| `missed` | mapa uid → entero | empezar, enviar | Turnos perdidos seguidos de cada uno |
| `left` | uid o nulo | abandonar, dar por abandonada | Quién dejó la partida. Una vez puesto no cambia |
| `by` | uid o nulo | abandonar, dar por abandonada, anular, marcar no válida | Quién la cerró. Un final normal lo deja nulo |
| `about` | entero o nulo | marcar no válida | Número del envío señalado |
| `updatedAt` | hora | todas menos borrar nombre | Para ordenar la lista |

- **Leer:** los jugadores. Además, cualquiera con sesión puede leer **por id** una partida en `waiting`: el
  id solo se conoce por el código, y así se enseña antes de unirse. La regla de `get` admite también
  `resource == null`, para que quien sigue una sala borrada reciba «no existe» y no «permiso denegado». No
  descubre nada: el id es al azar.
- **Listar:** solo con `uids array-contains <mi uid>`; la regla lo exige. Las abiertas no piden índice
  compuesto. Las acabadas sí: `uids` (contiene), `open`, `updatedAt` descendente y `__name__` descendente.
- **Borrar:** solo el creador y solo antes de empezar.

### `games/{id}/submissions/{n}`

El id es el número en texto, sin ceros delante: `1`, `2`… Se ordena por el campo `n`.

| Campo | Tipo y límite | Qué es |
|---|---|---|
| `n` | entero, 1 a 1000 | Número; igual al id y a `last` de la partida |
| `uid` | uid | Autor |
| `kind` | `play` o `lost_turn` | Jugada propia o turno vencido del rival |
| `actions` | texto, 3 a 50.000 caracteres | Lista JSON de acciones, con el formato de `GameJson` |
| `next` | `same`, `turn` u `over` | Qué viene después: sigue el mismo turno, empieza otro o acabó la partida |
| `nextUid` | uid o nulo | Con `turn`, quién lo juega (puede ser el mismo). Si no, nulo |
| `key` | hex, 32, en minúsculas | Clave al azar para reintentar sin duplicar |
| `at` | hora | Cuándo se escribió |

Lo leen los jugadores. Solo se crea: nunca se edita ni se borra, tampoco al borrar la cuenta.

Las acciones van en texto porque Firestore no admite listas dentro de listas y así el formato es uno solo, el
del motor. El tope de 1000 envíos y de 50.000 caracteres acota lo que puede ocupar una partida (50 MB como
mucho); las partidas medidas se quedan en unos 50 envíos y menos de 25 KB sin valores secretos. Con el tope de
envíos alcanzado solo queda abandonar: ninguna partida de escenario debería acercarse.

## 3. Estados y operaciones

```
 crear ─▶ waiting ─ unirse ─▶ ready ─ empezar ─▶ playing ─┬─▶ finished   (enviar con «over»)
            ▲ │                │ │                        ├─▶ abandoned  (abandonar, dar por abandonada)
            │ └─ cerrar ─▶ ∅ ◀─┘ │                        ├─▶ voided     (anular por versión)
            └────── salir ───────┘                        └─▶ invalid    (marcar no válida)
```

`finished`, `abandoned`, `voided` e `invalid` son finales. Desde `finished` y `abandoned` solo se puede pasar
a `invalid`; no cambia nunca un resultado legal ([§7](#7-partida-no-válida-y-veredicto)).

Cada operación es una transacción que escribe `op` y `updatedAt` (salvo `forget`, que no toca
`updatedAt`), y solo puede tocar los campos de su fila en
[Valores que escribe cada operación](#valores-que-escribe-cada-operación).

| Operación (`op`) | Quién y desde dónde | Qué comprueban las reglas | Qué comprueba la app o el replay |
|---|---|---|---|
| Crear (`create`) | Cualquiera con sesión | Tipos y límites del §2; se crean a la vez partida y código, que se citan; `compat` ≥ `config/online`; los demás campos, con su valor inicial | Que los datos existen y que `sides` y `firstSeat` son los del escenario |
| Unirse (`join`) | Quien no está, desde `waiting` | Asiento libre; añade solo su uid, su nombre y su mitad de semilla; sala sin caducar; `compat` ≥ `config/online`; pasa a `ready` si se llena | Antes de unirse: misma `compat`, escenario y reglamento conocidos, `sides` y `firstSeat` correctos |
| Salir (`leave`) | Un invitado, desde `waiting` o `ready` | Quita solo lo suyo; vuelve a `waiting` | |
| Cerrar la sala (sin `op`: se borra) | El creador, desde `waiting` o `ready` | Que es el creador y no ha empezado | |
| Empezar (`start`) | El creador, desde `ready` | Su mitad da `seedHash`; `turn` es el uid de `firstSeat`; `turnStartedAt` es la hora; `missed` a cero; sala sin caducar; `compat` ≥ `config/online` | La semilla sale de todas las mitades, en orden de asiento |
| Enviar (`submit`), `kind = play` | Quien tiene el turno, en `playing` | Ver [§4](#4-envíos) | Ver [§7](#7-partida-no-válida-y-veredicto) |
| Reclamar (`submit`), `kind = lost_turn` | Otro jugador, en `playing` | Lo de enviar, y que el plazo ha pasado; suma 1 a `missed` del ausente | Que es una sola acción de turno perdido, del bando activo |
| Abandonar (`abandon`) | Cualquier jugador, en `playing` | `left` y `by` son quien escribe | |
| Dar por abandonada (`dismiss`) | Otro jugador, en `playing` | `missed` de `left` ≥ `maxMissed`; `left` no es quien escribe | |
| Anular por versión (`void`) | Cualquier jugador, en `playing` | `compat` de la partida menor que la de `config/online` | |
| Marcar no válida (`invalidate`) | Cualquier jugador, en `playing`, `finished` o `abandoned` | `by` es quien escribe; `about` entre 1 y `last` | El veredicto sale del replay, no de esta marca |
| Borrar mi nombre (`forget`) | Cualquier jugador, en cualquier estado | Solo pone a nulo su entrada de `names` | |

### Valores que escribe cada operación

Lo que no sale en una fila no cambia, y las reglas rechazan que cambie. `yo` es quien escribe; `hora`,
`request.time`. Todas escriben `op` con su nombre y `updatedAt = hora`, salvo `forget`, que solo escribe `op`.

| `op` | `state` | `open` | Otros campos |
|---|---|---|---|
| `create` | `waiting` | verdadero | Lo acordado (`code`, `scenario`, `ruleset`, `players`, `sides`, `firstSeat`, `deadlineMinutes`, `maxMissed`, `roomDays`, `compat`, `dice`, `seedHash`); `createdAt = hora`; `uids = [yo]`; `names = {yo: nombre}`; `seeds = {}`; `last = 0`; `missed = {}`; nulos `turn`, `turnStartedAt`, `left`, `by` y `about` |
| `join` | `ready` si se llena; si no, `waiting` | | Añade `yo` al final de `uids`, `names[yo]` y `seeds[yo]` |
| `leave` | `waiting` | | Quita `yo` de `uids`, `names` y `seeds` |
| `start` | `playing` | | `seeds[yo]`; `turn = uids[firstSeat]`; `turnStartedAt = hora`; `missed = {uid: 0}` con todos los `uids` |
| `submit`, `next = same` | | | `last + 1` |
| `submit`, `next = turn` | | | `last + 1`; `turn = nextUid`; `turnStartedAt = hora`; `missed`, según `kind` |
| `submit`, `next = over` | `finished` | falso | `last + 1`; `turn = nulo`; `missed`, según `kind` |
| `abandon` | `abandoned` | falso | `left = yo`; `by = yo` |
| `dismiss` | `abandoned` | falso | `left` = el ausente; `by = yo` |
| `void` | `voided` | falso | `by = yo` |
| `invalidate` | `invalid` | falso | `by = yo`, aunque ya tuviera valor; `about` = número del envío. `left` no cambia |
| `forget` | | | `names[yo] = nulo` |

- **`missed`, según `kind`:** con `play`, el de `yo` pasa a 0; con `lost_turn`, el de quien tenía el turno sube 1.
- **Código:** `create` lo crea en la misma transacción y `start` lo borra. Cerrar la sala borra partida y código.

### Repetir una operación

Con cualquiera se puede perder la respuesta y no saber si entró. **Repetirla es seguro:** el repositorio lee
antes la partida y da éxito, sin escribir, si ya está hecha.

| Operación | Ya está hecha si |
|---|---|
| `create` | Existe la partida con ese id, el creador soy yo y `seedHash` es el mismo. El id y la mitad de semilla se guardan en el dispositivo antes de crear, así que se repite con los mismos |
| `join` | Mi uid está en `uids` y no soy el creador, aunque la partida ya haya empezado |
| `start` | Soy el creador y mi mitad está en `seeds` |
| `submit` | Existe el envío `n` con la misma `key` ([§4](#reintentos-y-sin-red)) |
| `leave`, cerrar la sala | Ya no estoy en ella, o no existe. Al repetir `leave` cuando otro ya ocupa el asiento, la sala no se puede leer: ese «permiso denegado» cuenta como éxito, porque quien repite ya no está en ella |
| `abandon`, `dismiss` | `left` ya es quien se iba a poner |
| `void` | `state` ya es `voided` |
| `invalidate` | `state` ya es `invalid` |
| `forget` | Mi nombre ya es nulo |

### Si el otro no vuelve nunca, ¿se puede salir?

| Estado | Yo soy | Salida |
|---|---|---|
| `waiting` | Creador | Sí: cerrar la sala |
| `ready` | Creador | Sí: empezar, o cerrar la sala. Caducada, solo cerrarla |
| `ready` | Invitado | Sí: salir en cualquier momento. Pasados los `roomDays` días, la sala ya no puede empezar y la app sale sola al abrirla |
| `playing`, me toca | Cualquiera | Sí: jugar. O abandonar, y gana el rival |
| `playing`, le toca | Cualquiera | Sí: cuando vence el plazo, reclamar; con 2 turnos perdidos seguidos, dar la partida por abandonada y ganarla. O abandonar |
| `playing`, versión antigua | Cualquiera | Sí: anular sin ganador si `config/online` ya subió. Si no, abandonar o esperar |
| `playing`, envío ilegal | El otro | Sí: marcarla no válida. No hace falta que nadie conteste |
| Final | Cualquiera | No hay nada pendiente |

Si no vuelve ninguno de los dos, los documentos se quedan: el plan gratuito no tiene borrado por caducidad.

### La sala mientras se espera

- **Mitad de semilla del creador.** Se guarda en su dispositivo, con el id de la partida, desde antes de crear
  hasta empezar. Si se pierde (reinstala, cambia de móvil), esa sala no puede empezar: la app lo dice y ofrece
  cerrarla.
- **Cuándo se borra esa mitad.** Solo cuando el servidor dice que ya no hace falta: empezar o cerrar han dado éxito,
  la partida se ve empezada, o al abrir la app la sala ya no existe. Nunca por un fallo ni con datos de caché. Si la
  app ha intentado crear la sala desde que se abrió, que no exista no basta: puede entrar tarde.
- **Empezar.** Empieza sola si el creador tiene abierta la lista o la sala cuando se llena, o al abrirlas. Además, al
  abrir la app, y **solo si hay una mitad guardada**, se mira una vez esa sala y se empieza si está lista. Con la app
  abierta en otra pantalla no se sigue: gastaría lecturas también en las partidas locales. El plazo del primer turno
  cuenta desde que empieza, no desde que alguien se une.
- **Un solo intento a la vez** por sala, lo pida quien lo pida. Si falla, se repite con las mismas condiciones que un
  envío ([§4](#reintentos-y-sin-red)); que cambie el invitado cuenta como cambio.
- **El invitado ve** «Esperando a que ‹nombre› empiece», cuándo caduca la sala y el botón de salir.
- **Límite aceptado.** El creador ve la mitad del invitado antes de enseñar la suya. No puede cambiarla, pero sí
  no empezar. Con `seed`, una app modificada puede calcular los dados de toda la partida y cerrar salas hasta
  que le salga una que le convenga. El invitado solo ve que la sala se cierra.

## 4. Envíos

### Qué se sube y cuándo

| Momento | Contenido |
|---|---|
| Al cerrar una fase | Las acciones desde el envío anterior y el cierre. Las fases que se cierran solas van en el mismo envío |
| En cada combate | Las acciones pendientes y el combate, que es la última |
| Si lo pendiente pasa de 50.000 caracteres | Se parte por donde haga falta, con `next = same` |
| Al reclamar un turno vencido | Solo la acción de turno perdido |

**Solo la última acción de un envío puede tirar dados**, sea cual sea el modelo. «Deshacer» funciona como en
local hasta el último envío; lo enviado no se deshace. El rival ve el turno avanzar envío a envío, y si el
plazo vence a medias, lo enviado vale.

**El borrador**, lo jugado que aún no toca enviar, se guarda también en el dispositivo en cada jugada. Al volver a
abrir la partida se recupera si nadie ha escrito después y el motor lo acepta. Si no, se descarta.

**Los dados se enseñan cuando la jugada ya está guardada**, no antes: si no, cerrar la app borraría una mala
tirada. No hace falta esperar a que llegue al servidor.

**Tope de envíos.** Una jugada que no cabe entera en los 1.000 envíos se rechaza sin guardar nada, igual que una
reclamación. Solo queda abandonar.

### La transacción

1. La app aplica las acciones con el motor y calcula `next` y `nextUid`.
2. Guarda el envío pendiente en el dispositivo: partida, `n`, `key` y contenido.
3. En una **transacción** (nunca un lote): lee `submissions/{n}` y la partida. Si el envío no existe y la partida
   sigue en juego, lo crea y actualiza la partida, con `last` y `missed` a partir de lo leído.
4. Al confirmarse, borra el pendiente.

Las reglas comprueban, en la partida y en el envío a la vez:

- `n` es `last + 1`, y las dos escrituras van juntas (`getAfter`).
- `play`: escribe quien tiene el turno. Si lo cierra (`next` es `turn` u `over`), su `missed` vuelve a 0; con
  `same` no cambia.
- `lost_turn`: escribe otro, y `request.time` pasa de `turnStartedAt` más el plazo. El `missed` del ausente
  sube 1.
- La partida hace lo que declara el envío, según la tabla de abajo.

| `next` | `turn` | `turnStartedAt` | `state` |
|---|---|---|---|
| `same` (solo con `play`) | Igual | Igual | `playing` |
| `turn` | `nextUid`, que está en `uids` | La hora | `playing` |
| `over` | Nulo | Igual | `finished` |

### Quién escribe cada envío

Un turno es lo que juega un bando seguido, hasta que cambia el bando activo o el número de turno. La misma
persona puede escribir varios envíos seguidos, y también jugar **dos turnos seguidos**: porque lleva los dos
bandos o porque la iniciativa se lo da. Ejemplo con A y B:

| Envío | Escribe | `kind` | `next` / `nextUid` | Le toca después | Plazo | `missed` de A / B |
|---|---|---|---|---|---|---|
| 6 | B | `lost_turn` | `turn` / A | A | Nuevo | 1 / 0 |
| 7 | A | `play` | `same` | A | Sigue el mismo | 1 / 0: aún no ha cerrado el turno |
| 8 | A | `play` | `turn` / A | **A: turno doble** | **Nuevo** | 0 / 0 |
| 9 | A | `play` | `turn` / B | B | Nuevo | 0 / 0 |
| 10 | A | `lost_turn` | `turn` / B | **B otra vez, turno doble** | Nuevo: A espera otro plazo | 0 / 1 |
| 11 | B | `play` | `same` | B | Sigue el mismo | 0 / 1 |
| 12 | A | `lost_turn` | `turn` / A | A, que puede dar la partida por abandonada o jugar | Nuevo | 0 / 2 |

Las reglas no saben si un turno doble es cierto. Quien lo declare sin serlo, para renovarse el plazo, deja un
envío ilegal que el replay señala.

### Reintentos y sin red

| Caso | Qué pasa |
|---|---|
| Sin conexión | La transacción falla y no deja nada en cola. El pendiente sigue en el dispositivo y se reintenta con la misma `key` al volver la red o a petición. En Android tardó de 8 a 10 s en fallar: la pantalla enseña «enviando» mientras tanto y no admite otra jugada |
| Cuota agotada, sin sesión o error desconocido (`Unexpected`) | El pendiente se guarda: puede entrar más tarde, o haber entrado ya |
| Denegado sin explicación (`Rejected`) | Se descarta y se recarga: repetir lo mismo daría lo mismo |
| Lo guardado está roto, o el motor no lo acepta | No se envía. Se descarta, se avisa y se sigue con lo del servidor |
| El dispositivo no ha podido leer lo guardado (`Failed`) | Se avisa y se sigue con lo del servidor, sin borrarlo: si no se juega otra cosa, se vuelve a mirar al abrir |
| Se abandona con un envío pendiente | Se puede siempre. Si entra, se borran el pendiente y el borrador |
| Entró, pero se perdió la respuesta | Al reintentar, `submissions/{n}` existe con la misma `key`: se da por enviado |
| Mi jugada está pendiente y `n` es un `lost_turn` del rival | Reclamó antes (`TurnClaimed`). Se descarta el pendiente y se enseña el turno perdido |
| Mi reclamación está pendiente y `n` es una jugada del rival | Envió tarde, pero antes de que entrara la reclamación (`OutOfDate`). Se descarta y se recarga. Si no cerró el turno, su plazo sigue vencido y se puede volver a reclamar, con otro `n` |
| `n` existe con otra `key` y mi uid | Se jugó desde otro dispositivo (`OutOfDate`). Se descarta el pendiente y se recarga |
| `n` no existe y la partida está cerrada | `GameClosed`. Se descarta el pendiente |
| La app se cierra a medias | Al abrirla, mira si hay pendiente y sigue por el paso 3 |

Si una jugada se parte en varios envíos, salen en orden, y si uno se descarta se descartan los siguientes.

**Cada intento gasta cuota, así que un fallo nunca provoca el siguiente.** Algo que ha fallado se repite solo al
abrir la partida, a petición, si la partida ha cambiado en el servidor desde el intento o, tras `NoConnection`, al
volver la red. Esto último, tres veces seguidas como máximo.

No se usan lotes porque sin conexión se encolan y llegarían más tarde, quizá fuera de plazo.

## 5. Plazo y turno perdido

- El plazo vence al pasar de `turnStartedAt` más `deadlineMinutes`, no al llegar a ese instante. Igual con la
  caducidad de la sala: `createdAt` más `roomDays`. La app enseña la cuenta con el reloj del móvil,
  pero deciden las reglas con la hora del servidor. Límite aceptado: con el reloj adelantado varios días, la app de
  un invitado sale de una sala que aún vale. Hasta que corrija el reloj no puede quedarse: si vuelve con el código, la
  app sale otra vez al abrir la sala.
- **Quien llega tarde todavía puede enviar si nadie ha reclamado.** No renueva su plazo: con `same` no cambia,
  y el rival puede reclamar en cualquier momento. Si cierra el turno, vale como a tiempo.
- Si el que llega tarde y el que reclama escriben a la vez, entra uno solo: los dos quieren el mismo `n`.
- **Turno perdido.** Es una acción nueva del motor, `LoseTurn(side)`. Coloca de forma automática y legal el
  despliegue y los refuerzos pendientes, no mueve ni ataca, perdona los ataques obligatorios y cierra el
  turno. Lo jugado antes en ese turno vale. Se acepta que dejar vencer el plazo libre de esos ataques.
- **Turnos perdidos seguidos.** Cada reclamación suma 1 a `missed` del ausente. Solo vuelve a 0 cuando él mismo
  cierra un turno: enviar algo y dejarlo vencer cuenta como perdido. Al llegar a `maxMissed` (2), el rival
  **puede** dar la partida por abandonada; no es automático y puede seguir jugando. Es un dato de cada partida:
  cambiar el 2 no afecta a las reglas ni a las que están en curso.

## 6. Dados

**La primera versión usa `seed`** ([0052](decisiones/0052-dados-online-de-la-semilla.md)). `rival_values` queda
reservado, sin implementar. El campo `dice` se fija al crear, así que los dos modelos pueden convivir y añadir uno
después no rompe las partidas empezadas.

| | `seed` | `rival_values` |
|---|---|---|
| De dónde sale la tirada | Del generador de la partida, que empieza en la semilla de los dos | Del generador mezclado con un valor secreto que dejó el rival y otro del atacante |
| Qué puede saber una app modificada | Las tiradas siguientes, porque tiene la semilla. Si creó la sala, también antes de empezar, y puede elegir con cuál empieza ([§3](#la-sala-mientras-se-espera)). El replay no lo detecta | Nada antes de que su ataque esté escrito |
| Qué añade a este contrato | Nada | La tabla de abajo |
| Escrituras por partida (medido, [§13](#13-coste)) | 66 a 108 | 138 a 221 |

**Común a los dos:** semilla en dos mitades, solo la última acción de un envío tira dados y un envío por
combate. La mezcla de semillas es una función del motor (`SeedMix`), igual en todas las plataformas: se juntan
los textos de todas las mitades, en orden de asiento, se calcula su SHA-256 y la semilla son los 8 primeros
bytes, como entero de 64 bits con signo y el más significativo primero.

**Nombres reservados** para `rival_values`. Con `seed` estos campos no existen y las reglas los rechazan:

| Dónde | Nombre | Para qué |
|---|---|---|
| Partida | `floor` | Valores que cada uno tiene que tener por delante |
| Partida | `rolled` | Mapa uid → valores del rival ya usados |
| Partida | `state = refill`, `op = refill` | Espera a que el dueño reponga |
| Envío | `rolls`, `value`, `nonce` | Si tira, qué valor usa y el número al azar del atacante |
| Envío | `next = open` | No se sabe a quién le toca hasta ver la tirada de iniciativa |
| Partida | `op = settle` | Escribir a quién le toca tras `open` |
| Subcolección | `values/{uid}-{k}` | Los valores secretos |

Si se añade, hay que definir antes de implementarlo: cuántos valores se dejan, qué pasa si se agotan y quién
resuelve la iniciativa. Condiciones que ya se conocen: agotarse nunca da una tirada sin valor secreto; no
reponer a tiempo cuesta como mucho el turno, no la partida; y un turno sin resolver no puede quedarse parado
si uno no vuelve.

Descartado: usar la hora del servidor. Las reglas no distinguen la hora que pone el servidor de la que escribe
una app, que puede repetir el intento hasta que le convenga.

## 7. Partida no válida y veredicto

Cada app calcula el veredicto con la misma función, que solo mira lo que hay escrito. Las filas 3 a 7 necesitan
**todos los envíos, del 1 a `last`, sin huecos y leídos del servidor**, igual que la partida. Un envío ya leído
del servidor se puede guardar, porque no cambia. Si falta alguno no hay veredicto: es `NoConnection`, no se
señala a nadie y no se marca nada.

Un envío propio que el servidor ha confirmado cuenta como leído, sin gastar otra lectura: la confirmación exige
la misma `key`. No sabe a qué hora entró (`at`), y no vale para señalar a nadie: antes de marcar una partida se
relee la lista entera, también lo propio.

**Manda la primera fila que se cumple:**

| # | Condición | Veredicto |
|---|---|---|
| 1 | `state = voided` | Anulada por versión, sin ganador |
| 2 | La compatibilidad de la partida no es la de la app, o la app no conoce su modelo de dados, su escenario o su reglamento, o `sides` y `firstSeat` no son los del escenario | **No se puede comprobar.** No se señala a nadie |
| 3 | Algún envío no pasa el replay | **No válida, sin ganador.** Se dice qué envío y de quién: el primero que falla |
| 4 | El replay llega al final | El resultado del motor |
| 5 | `left` tiene valor | Pierde quien dejó la partida |
| 6 | `state = invalid` y todo es legal | Pierde `by`: cerró una partida legal, así que cuenta como abandono |
| 7 | Nada de lo anterior | En juego |

Un envío pasa el replay si, en orden:

1. Se puede leer y trae al menos una acción, todas del bando activo.
2. `play` lo firma quien lleva ese bando y no contiene turnos perdidos; `lost_turn` lo firma otro y es una
   sola acción `LoseTurn`.
3. El motor acepta todas las acciones y solo la última tira dados. Si una hace fallar al motor, cuenta como
   rechazada: el replay nunca se interrumpe por lo que escriba el rival.
4. `next` y `nextUid` son los que salen de comparar el estado de antes del envío con el de después. Un envío puede
   cerrar un turno y seguir en el siguiente si es del mismo bando y no hubo tirada: declara `turn` una vez, y el
   plazo se renueva una sola vez.

Una app honrada revisa cada envío al recibirlo. En cuanto uno falla deja de jugar, vuelve a leer del servidor
la partida y la lista entera, y repite el veredicto. Hasta entonces no dice de quién es. Solo si sigue fallando la
marca como no válida; si no puede (sin red), lo hace al volver. La marca solo sirve para cerrarla: el veredicto es
el mismo sin ella.

**Por qué es suficiente.** No hay acusación, respuesta ni plazo para contestar, que es donde el prototipo
falló dos veces:

| Agujero | Por qué no pasa aquí |
|---|---|
| Mandar algo ilegal, forzar una espera y ganar porque el otro no contesta | Ninguna espera da la victoria sin replay. La fila 3 va antes que cualquier abandono, y se aplica también con la partida ya cerrada |
| Señalar algo antiguo o mal entendido y que pierda el honrado | `about` no decide nada. Se repite la partida entera y solo cuentan los envíos; no hay otros datos firmados que discutir |

**Límites aceptados**, mientras no haya clasificación:

- Quien va perdiendo puede mandar a propósito un envío ilegal: la partida queda sin ganador y con su nombre. No
  puede ganar así ni hacer que pierda el otro. Si cierra una partida legal, la fila 6 le da la derrota.
- Una partida anulada por versión (fila 1) no se juzga. Si había un envío ilegal, no consta de quién.
- **Si se cambian las reglas y se olvida subir `compat`**, dos apps honradas pueden no estar de acuerdo: una ve
  ilegal lo que la otra ve legal, marca la partida, y para la otra la ha abandonado. El contrato no puede
  detectarlo; se evita revisando el número en cada publicación ([§8](#8-compatibilidad)).

## 8. Compatibilidad

Un número entero en el código de la app (`ONLINE_COMPAT`, en `:online`). **Sube solo si cambian** las reglas, los
datos de juego, el formato de
las acciones o este contrato, de forma que la misma partida pudiera dar otro resultado o no leerse. Los cambios
de textos, imagen o interfaz no lo suben. **Cada publicación que toque el motor o los datos revisa si hay que
subirlo.** Una app juega solo su número; los cambios se agrupan para que suba poco.

| Partida frente a la app | Al ir a unirse | Al abrir una ya empezada |
|---|---|---|
| Igual | Se puede | Se juega |
| Partida mayor | «Actualiza la app» | «Actualiza la app». No se juzga ni se toca |
| Partida menor | «Quien la creó tiene que actualizar» | No se puede seguir. Si `config/online` ya es mayor que la partida, se ofrece anularla sin ganador |

- **Acabadas de otra versión.** La app guarda en el dispositivo lo que dio el replay (resultado, envío ilegal o
  ninguno de los dos) y cuántos envíos había. Lo que enseña sale de eso y del documento de ahora, porque una partida
  acabada aún se puede marcar como no válida. Si no cuadran, o no hay nada guardado, enseña «Acabada con otra versión
  del juego».
- **Subir `config/online` es un paso de la publicación:** se hace a mano en la consola cuando la versión nueva
  ya se puede descargar, nunca antes. Hasta entonces, la versión nueva crea partidas que solo abre ella.
- **Si se olvida:** las apps antiguas siguen creando partidas entre ellas, y las partidas antiguas no se pueden
  anular desde la nueva, solo abandonar. Se arregla subiéndolo.
- **Si se sube de más:** nadie puede crear, unirse ni empezar, y las partidas en curso se pueden anular.
- Si falta el documento, no se puede crear, unirse, empezar ni anular (`Rejected`), y `requiredCompat()` da
  `Unexpected`. Se crea al montar cada proyecto de Firebase.

Límite aceptado: tras subir el número, quien va perdiendo una partida antigua también puede anularla.

## 9. Antes de unirse

Al escribir el código, y antes de aceptar, se enseña: escenario, reglamento, bando o bandos de cada uno y quién
empieza, plazo por turno, turnos perdidos seguidos permitidos, **modelo de dados con una frase que diga qué
implica**, y nombre del creador. Si la versión no coincide, se enseña eso en lugar del botón.

Lo da `preview(code)`: se puede unir, ya está dentro, o el motivo de que no. Además de los errores del repositorio, los
motivos son que la partida sea de una versión mayor o menor, o que la app no conozca sus datos. La sala propia llega
como `OwnRoom`, sin id: se busca por su código en la lista.

En la primera versión el creador elige su bando y el invitado juega el otro.

## 10. Interfaz en Kotlin

Módulo nuevo **`:online`**, solo `commonMain`, con los destinos de `core` y dependencia de `core` y de las
corrutinas, y de kotlinx.serialization para lo que guarda en el dispositivo. Paquete
`com.jesuslcorominas.mesademando.online`.

| Módulo | Qué lleva | Quién depende de él |
|---|---|---|
| `core` | `LoseTurn`, mezcla de semillas, leer y escribir una lista de acciones. No conoce envíos, uid ni Firebase | `online`, `ui` |
| `online` | Interfaces, tipos, errores, replay y veredicto, la clase que lleva la partida, y un repositorio falso en memoria que aplica las mismas comprobaciones que las reglas | `ui`, `online-firebase` |
| `online-firebase` | `OnlineGameRepository` y `OnlineAccount` con el SDK | Solo los lanzadores |

El repositorio **no ejecuta el motor ni decide nada**: lee y escribe. La partida (replay, veredicto, preparar
envíos, pendientes) la lleva [`OnlineMatch`](#la-partida-abierta-onlinematch), por encima.

```kotlin
@JvmInline value class OnlineGameId(val value: String)
@JvmInline value class GameCode(val value: String)

enum class OnlineGameState { WAITING, READY, PLAYING, FINISHED, ABANDONED, VOIDED, INVALID }
enum class DiceModel { SEED, RIVAL_VALUES }

/** Mirrors `games/{id}`. Times are epoch milliseconds. */
data class OnlineGame(
    val id: OnlineGameId,
    val setup: OnlineGameSetup,
    val code: GameCode,
    val createdAt: Long,
    val seats: List<PlayerId>,
    val names: Map<PlayerId, String?>,
    val seedHash: String,
    val seeds: Map<PlayerId, String>,
    val state: OnlineGameState,
    val last: Int,
    val turn: PlayerId?,
    val turnStartedAt: Long?,
    val missed: Map<PlayerId, Int>,
    val left: PlayerId?,
    val closedBy: PlayerId?,
    val about: Int?,
    val updatedAt: Long,
    /** Read from the local cache: it may be out of date, so nothing is judged nor sent from it. */
    val fromCache: Boolean,
)

/** What is agreed on creation and never changes. */
data class OnlineGameSetup(
    val scenario: String,
    val ruleset: String,
    val players: Int,
    val sides: Map<Side, Int>,
    val firstSeat: Int,
    val deadlineMinutes: Int,
    val maxMissed: Int,
    val roomDays: Int,
    val compat: Int,
    val dice: DiceModel,
)

enum class SubmissionKind { PLAY, LOST_TURN }

sealed interface Next {
    data object Same : Next
    data class Turn(val player: PlayerId) : Next
    data object Over : Next
}

/** Mirrors `submissions/{n}`. [actions] is the raw text: whoever judges it decodes it. */
data class Submission(
    val number: Int,
    val author: PlayerId,
    val kind: SubmissionKind,
    val actions: String,
    val next: Next,
    val key: String,
    /** Epoch milliseconds written by the rules; null in one still to be sent. */
    val at: Long? = null,
)

sealed interface OnlineResult<out T> {
    data class Success<T>(val value: T) : OnlineResult<T>
    data class Failure(val error: OnlineError) : OnlineResult<Nothing>
}

interface OnlineGameRepository {
    /** Games of the signed-in player that are not over. */
    fun observeOpenGames(): Flow<OnlineResult<List<OnlineGame>>>

    /** Finished ones, newest first, in pages of 20. */
    suspend fun closedGames(after: OnlineGame? = null): OnlineResult<List<OnlineGame>>

    /**
     * If the room is deleted it emits `Failure(RoomNotFound)` and ends. If it can no longer be read, because
     * somebody else took the last seat, it emits `Failure(RoomFull)` and ends.
     */
    fun observeGame(id: OnlineGameId): Flow<OnlineResult<OnlineGame>>

    /**
     * Submissions [number] + 1 to [last], in order and read from the server, never from the cache. Success only
     * if none is missing; otherwise `NoConnection`. [last] comes from a game that is not `fromCache`.
     */
    suspend fun submissionsAfter(id: OnlineGameId, number: Int, last: Int): OnlineResult<List<Submission>>

    /**
     * [id] comes from the caller, who has already saved it with the half of the seed: repeating it is safe.
     * The code is generated here; if it is taken, another one is tried.
     */
    suspend fun create(
        id: OnlineGameId,
        setup: OnlineGameSetup,
        name: String,
        seedHash: String,
    ): OnlineResult<OnlineGame>

    suspend fun find(code: GameCode): OnlineResult<OnlineGame>

    suspend fun join(id: OnlineGameId, name: String, seedHalf: String): OnlineResult<Unit>

    suspend fun leave(id: OnlineGameId): OnlineResult<Unit>

    suspend fun closeRoom(id: OnlineGameId): OnlineResult<Unit>

    suspend fun start(id: OnlineGameId, seedHalf: String): OnlineResult<Unit>

    /** Success also when a submission with the same number and key is already in. */
    suspend fun submit(id: OnlineGameId, submission: Submission): OnlineResult<Unit>

    suspend fun abandon(id: OnlineGameId): OnlineResult<Unit>

    suspend fun dismiss(id: OnlineGameId, absent: PlayerId): OnlineResult<Unit>

    suspend fun voidOutdated(id: OnlineGameId): OnlineResult<Unit>

    suspend fun invalidate(id: OnlineGameId, submission: Int): OnlineResult<Unit>

    suspend fun forgetName(id: OnlineGameId): OnlineResult<Unit>

    /** `config/online`. */
    suspend fun requiredCompat(): OnlineResult<Int>
}
```

`PlayerId` y `Side` son los de `core`; `PlayerId` lleva el uid. Ninguna función lanza excepciones, salvo la de
cancelación de las corrutinas. Las que escriben dan éxito si la operación ya estaba hecha
([§3](#repetir-una-operación)).

### Las partidas del jugador (`OnlineGames`)

Hay una por sesión. Es lo que usa `ui` antes de abrir una partida.

| Función | Qué hace |
|---|---|
| `open` | Las partidas y salas abiertas, cada una con su estado ([§11](#11-estados-de-pantalla)). **Se recoge solo mientras se ve la lista**, porque gasta lecturas; mientras tanto empieza las salas que están listas |
| `closed(after)` | Las acabadas, por páginas. Sin estado si este dispositivo no las ha juzgado |
| `newId()` | Id para una sala. `ui` lo guarda antes de crear y repite con el mismo |
| `create(id, setup, name)` | Guarda la mitad de semilla y crea la sala. Si no la puede guardar, no crea nada y da `Unexpected` |
| `preview(code)`, `join(id, name)` | Ver una sala por su código y unirse ([§9](#9-antes-de-unirse)) |
| `startPendingRooms()` | Al abrir la app con sesión: la comprobación única del [§3](#la-sala-mientras-se-espera). Sin mitades guardadas no usa la red |
| `match(id)` | Abre una partida o una sala. Da la misma hasta que se cierra, o hasta volver a unirse a una sala de la que se había salido |

### La partida abierta (`OnlineMatch`)

Es lo que usa `ui`. `OnlineGames` da una por partida, la misma hasta que se cierra, y vive en un ámbito que dura
más que la pantalla.

| Función | Qué hace |
|---|---|
| `state` | Estado, avisos, partida, tablero y fin del plazo ([§11](#11-estados-de-pantalla)) |
| `play(actions)` | Recibe la partida **entera**, desde la primera acción. Comprueba que empieza por lo ya enviado, toma el resto como borrador y envía lo que toca. Deshacer es pasar una lista más corta |
| `claim()` | Reclama el turno vencido |
| `abandon()`, `dismiss(absent)`, `voidOutdated()` | Cierran la partida |
| `leave()`, `closeRoom()` | Antes de empezar: el invitado sale, o el creador cierra la sala |
| `retry()` | Repite lo que falló y vuelve a escuchar si la escucha terminó. También al volver la app a primer plano |
| `close()` | Al salir de la pantalla. Lo que se está enviando termina |

- **Una sala nueva se abre con `match(id)` después de que `create` dé éxito.** Antes no existe en el servidor y se
  queda en «Sala cerrada». Si se abrió con `create` en marcha, sale de ahí con `retry()`. Si se abrió antes de llamar a
  `create`, esa ya no vale: hay que pedir otra con `match(id)`.
- **`play` y `claim` contestan cuando la jugada está guardada**, no cuando ha llegado: `Kept` (borrador),
  `Committed` (guardada y de camino: ya se pueden enseñar los dados) o `Refused` con el motivo. Cómo acaba el envío
  se ve en `state`.
- **Por qué la lista entera:** dos toques seguidos, o una lista calculada antes de que el rival reclamara, no juegan
  nada por error.
- Todo se hace de una cosa en una, en el orden pedido. Cancelar a quien llama no para una jugada. Empezar una sala,
  salir y cerrarla van aparte: mientras tardan, sigue entrando lo demás.
- Una partida del servidor leída antes de un envío ya confirmado no hace volver atrás.

### Lo que se guarda en el dispositivo (`OnlineStore`)

La implementa cada plataforma. Los datos de cada jugador van aparte, y `clear` los borra con su cuenta. El texto es
cosa de `:online`.

```kotlin
interface OnlineStore {
    /** Found(text), Nothing or Failed. */
    suspend fun read(player: PlayerId, key: String): StoredText

    /** Whether the text is already safe: it has to be there even if the app dies right after. */
    suspend fun write(player: PlayerId, key: String, text: String): Boolean

    suspend fun remove(player: PlayerId, key: String)

    suspend fun clear(player: PlayerId)
}
```

El borrador y los envíos pendientes de una partida van en un solo texto, así que se guardan a la vez. **Si no se
puede guardar, no se juega.** Las mitades de semilla de todas las salas van en otro, y lo que dio el replay de cada
partida cerrada, en uno por partida. Si el dispositivo no puede leer las mitades, no se crea otra sala: escribir encima
borraría las demás.

### Errores (`OnlineError`)

Firestore solo contesta «permiso denegado», sin motivo. Tras un rechazo, el repositorio **relee la partida del
servidor y deduce el error**. Esa relectura también gasta cuota.

| Error | Cuándo |
|---|---|
| `NoConnection` | Sin red o sin respuesta. **El cambio puede haber entrado:** se repite la operación con los mismos datos, que es seguro. También, una lista de envíos incompleta |
| `NotSignedIn` | No hay sesión |
| `QuotaExceeded` | Se agotó la cuota del plan |
| `RoomNotFound` | El código no existe: mal escrito, sala cerrada o partida ya empezada |
| `RoomFull` | El código existe, pero la sala ya no admite a nadie. También, al seguirla antes de unirse, si otro ocupa el último asiento |
| `RoomExpired` | La sala ha caducado (`roomDays`) |
| `OwnRoom` | El creador busca su sala o intenta unirse a ella, aunque haya caducado: desde ella puede cerrarla |
| `UpdateRequired(required: Int)` | `config/online` pide más que la partida |
| `NotYourTurn` | El turno es de otro |
| `DeadlineNotOver` | Se reclama antes de tiempo |
| `TurnClaimed` | El rival reclamó el turno antes de que entrara el envío |
| `OutOfDate` | El número ya está usado por otro motivo, la sala ha cambiado (se fue el invitado, o ya empezó) o el ausente volvió antes de darlo por retirado: hay que recargar |
| `GameClosed(state: OnlineGameState)` | La partida ya no está en juego |
| `Rejected` | Denegado sin que la relectura lo explique |
| `Unexpected(detail: String)` | Cualquier otro. Va también a `CrashReporter`, sin uid ni nombres |

### Cuenta (`OnlineAccount`)

```kotlin
/** [name] is null while the player has no profile: the app asks for one and calls [OnlineAccount.rename]. */
data class OnlinePlayer(val id: PlayerId, val name: String?, val anonymous: Boolean)

interface OnlineAccount {
    val player: StateFlow<OnlinePlayer?>

    /** Signs in and writes the profile. */
    suspend fun playWithoutAccount(name: String): AccountResult

    /**
     * Signs in or, with an anonymous player, links the account to it. [name] is only for a player without a
     * profile. [idToken] comes from the launcher, which shows the system dialog.
     */
    suspend fun continueWithGoogle(idToken: String, name: String?): AccountResult

    /**
     * Leaves the anonymous player for the one that Google account already has. It checks on the server that
     * there are no open games, and returns [AccountResult.OpenGames] without touching anything if there are.
     * The order and what happens if it fails halfway are in docs/online.md, section 12.
     */
    suspend fun switchToGoogle(idToken: String): AccountResult

    /** Confirms who the player is, before deleting anything. Only for a player with Google. */
    suspend fun reauthenticate(idToken: String): AccountResult

    /** Also creates the profile if it is missing. The name copied in each game does not change. */
    suspend fun rename(name: String): AccountResult

    /** Deletes the profile and then the identifier. The games are left before, by whoever calls. */
    suspend fun delete(): AccountResult
}

sealed interface AccountResult {
    data object Done : AccountResult
    data object NoConnection : AccountResult
    /** The quota of the plan ran out. */
    data object QuotaExceeded : AccountResult
    /** Signed in, but there is no profile and no name was given: ask for it and call `rename`. */
    data object NameNeeded : AccountResult
    /** That Google account already has a player. */
    data object AlreadyInUse : AccountResult
    /** There are rooms or games not over: nothing has been changed. */
    data object OpenGames : AccountResult
    /** The Google account confirmed is not the one of this player. */
    data object OtherAccount : AccountResult
    /** Too long since the last confirmation: call `reauthenticate`. */
    data object SignInAgain : AccountResult
    /** The data is gone, but the empty identifier could not be deleted. */
    data object IdentifierKept : AccountResult
    /** Also without a session, or with a name that is not valid: the app checks both before. */
    data class Unexpected(val detail: String) : AccountResult
}
```

## 11. Estados de pantalla

La pantalla es **un estado base más los avisos que toquen**. Por ejemplo, a alguien le puede tocar jugar y, a
la vez, poder dar la partida por abandonada.

### Estado base

| Estado | De dónde sale | Qué se puede hacer |
|---|---|---|
| Cargando | Aún no se ha leído, no se ha podido leer entera o se está releyendo un envío dudoso | Esperar, reintentar, abandonar |
| Falta el nombre | Sesión sin perfil | Escribirlo |
| Vista previa | Código válido y partida en `waiting`, antes de unirse ([§9](#9-antes-de-unirse)) | Unirse, volver |
| No se puede unir | `RoomNotFound`, `RoomFull`, `RoomExpired`, `OwnRoom` o versión distinta | Ver el motivo y volver. Con `OwnRoom`, abrir la sala; con versión mayor, ir a la tienda |
| Esperando rival | `waiting`, soy el creador | Compartir el código, cerrar la sala |
| Empezando | `ready`, soy el creador y tengo mi mitad de semilla, o el dispositivo no ha podido leerla (con aviso) | Nada: empieza sola. Si falla, reintentar o cerrar la sala |
| No se puede empezar aquí | `ready`, soy el creador y falta mi mitad de semilla | Cerrar la sala |
| Esperando a que empiece | `waiting` o `ready`, soy invitado | Salir |
| Sala cerrada | `RoomNotFound` al seguir la sala, o ya no estoy en ella: he salido, o mi asiento es de otro | Volver |
| Sala caducada | `waiting` o `ready`, y han pasado los `roomDays` días | El creador, cerrar la sala: mientras no lo haga cuenta como abierta. El invitado, salir; la app lo hace sola al abrirla |
| Te toca | `playing`, `turn` soy yo | Jugar, abandonar |
| Turno del rival | `playing`, `turn` es otro | Mirar, abandonar |
| Envío ilegal, sin cerrar | Veredicto 3 y `invalid` aún sin escribir (por ejemplo, sin red) | Ver de quién es. No se juega; la app reintenta marcarla |
| Actualiza la app | Partida mayor, o `UpdateRequired` | Ir a la tienda. En una sala, también cerrarla o salir |
| Partida de una versión anterior | Partida menor, en `playing` o en una sala | Anular si se puede, abandonar. En una sala, cerrarla o salir: no se empieza |
| Partida acabada | Veredicto 4 | Ver el final |
| Rival que abandona, o abandono propio | Veredicto 5 o 6 | Ver quién ganó |
| Partida anulada | Veredicto 1 | Volver |
| Partida no válida | Veredicto 3, ya cerrada | Ver de quién fue el envío; volver |
| No se puede comprobar | Veredicto 2, con la partida cerrada. También en juego, si la versión es la misma pero la app no conoce sus datos | Volver; en juego, abandonar |

**En una sala** manda el primero que se cumple: sala cerrada, caducada, otra versión, y después los demás. Con datos de
caché no se empieza, no se sale y no se dice que falta la mitad.

### Avisos

| Aviso | De dónde sale | Qué añade |
|---|---|---|
| Fuera de plazo | Me toca y el plazo ha vencido | El rival puede reclamar en cualquier momento |
| Rival fuera de plazo | Le toca y el plazo ha vencido | Reclamar, o esperar |
| Rival ausente | `missed` del rival ≥ `maxMissed`, le toque a quien le toque | Dar la partida por abandonada, o seguir |
| Enviando | Transacción en curso | No se puede jugar otra acción hasta que acabe |
| Envío pendiente | Al abrir hay un envío a medias en el dispositivo | Se reintenta solo. No se juega hasta resolverlo |
| Sin conexión | `NoConnection` | Reintentar |
| Datos sin confirmar | `fromCache` | Se puede mirar, no jugar ni juzgar |
| Jugada descartada | `TurnClaimed` (rechazada por plazo), otro rechazo, o lo guardado no se puede usar. Dura hasta la jugada siguiente | Lo no enviado se pierde; ver el motivo |
| Turno perdido | El último turno acabó con `lost_turn` | Ver qué se colocó solo y cuándo. La hora falta si lo reclamó este dispositivo y aún no lo ha releído |
| Algo falló | Un error automático sin aviso propio | Reintentar |
| Servicio agotado por hoy | `QuotaExceeded` | Esperar. El plazo sigue corriendo |

«Mis partidas» no hace el replay de todas. En las acabadas enseña lo que sale de lo guardado en el dispositivo
([§8](#8-compatibilidad)) y, si no hay nada, «Acabada»: se calcula al abrirla. En las que están en juego, el turno es
el que dice el documento, sin comprobar.

## 12. Cuenta

- **Entrar:** «Continuar con Google» (recomendado) o «Jugar sin cuenta», con un nombre corto. Sin correo y
  contraseña. Sin cuenta, desinstalar o cambiar de móvil pierde las partidas, y se avisa.
- **Vincular Google después** conserva el uid y las partidas.
- **Si ese Google ya tiene jugador** (`AlreadyInUse`), no se juntan. Sin partidas abiertas, se puede cambiar a
  él y se borra el anónimo. Con partidas, se elige: acabarlas antes o abandonarlas.
- **Sesión sin perfil** (un alta o un borrado a medias): la app pide el nombre y crea el perfil, o termina el
  borrado si estaba empezado. Lo sabe por una marca en el dispositivo.
- **Sin borrado por inactividad.** Los datos se conservan hasta que el jugador pida borrarlos.

### Cambiar a un Google que ya tiene jugador

Lo hace entero `switchToGoogle`. El orden asegura que **nunca se queda sin sesión ni sin cuenta**:

| Paso | Si falla |
|---|---|
| 1. Comprobar en el servidor que el anónimo no tiene partidas ni salas abiertas (`open`) | Si las hay, `OpenGames`; sin red, `NoConnection`. No se ha tocado nada |
| 2. Quitar el nombre de las partidas acabadas del anónimo | Se sigue con el anónimo. Se puede repetir |
| 3. Borrar el perfil del anónimo | Igual |
| 4. Entrar con Google | La sesión anónima sigue abierta: se vuelve a crear su perfil con el mismo nombre. El jugador de Google no se ha tocado |
| 5. Borrar el identificador anónimo, con la sesión que se guardó antes del paso 4 | Ya se juega con Google. Queda un identificador vacío (`IdentifierKept`) |

Borrar primero el identificador dejaría a la persona sin sesión si Google fallara después. Se pierden de la
lista las partidas acabadas del anónimo, y se avisa antes.

### Borrar la cuenta

Desde la app, en este orden. Si se corta, se repite sin problema:

1. Con Google, confirmar la identidad (`reauthenticate`), **antes de borrar nada**.
2. Cerrar las salas propias sin empezar (se borran enteras) y salir de las ajenas.
3. Abandonar las partidas en juego: gana el rival.
4. Quitar el nombre de todas sus partidas.
5. Borrar `players/{uid}` y los datos online del dispositivo.
6. Borrar el usuario de Firebase Auth.

| Se borra | Se queda, sin fecha de borrado |
|---|---|
| Perfil, nombre en todas las partidas, salas sin empezar y usuario de Auth | Las partidas empezadas, con las jugadas y sus horas, y **el uid** en ellas y en sus envíos |

El uid se queda porque sin autor el rival no podría repetir la partida. Es un identificador al azar, sin nombre
ni correo, pero **la política de privacidad tiene que decirlo** antes de publicar, y también que las partidas
no caducan.

Con la cuenta anónima no hay forma de confirmar la identidad de nuevo. En el proyecto de desarrollo se dejó borrar
67 minutos después de entrar, sin pedirlo; con más tiempo no se ha probado. Con Google sí lo pide, a los pocos
minutos. `IdentifierKept` sigue haciendo falta: el último paso puede fallar por otros motivos, y entonces quedan
borrados los datos y un identificador vacío.

**Pedir el borrado desde la web.** El código de cuenta es el propio uid: la app lo enseña en el perfil y deja
copiarlo. No hay otro código que guardar. El uid no es secreto, porque está en las partidas que lee el rival,
así que **no basta para demostrar que la cuenta es de quien la pide borrar**. Cómo demostrarlo está por definir
y hay que cerrarlo antes de publicar.

## 13. Coste

El objetivo es 0 €: no se añade cuenta de facturación.

Plan gratuito (Spark), según la documentación oficial leída el 2026-12-30:

| Límite | Valor |
|---|---|
| Firestore al día | 50.000 lecturas, 20.000 escrituras, 20.000 borrados. Se reinicia hacia medianoche, hora del Pacífico |
| Almacenamiento y salida | 1 GiB; 10 GiB al mes |
| Documento | 1 MiB |
| Reglas | 1.000 expresiones por petición; 10 consultas de documentos por operación y 20 por transacción |
| Lecturas que hacen las reglas | Se cobran, aunque rechacen la petición |

Fuentes: [cuotas de Firestore](https://firebase.google.com/docs/firestore/quotas) y
[condiciones de las reglas](https://firebase.google.com/docs/firestore/security/rules-conditions).

**Por partida.** Medido con el prototipo contra el emulador, jugando la IA los dos bandos de Norte de África
1941; medias de grupos de 5 o 10 partidas, los dos jugadores sumados. Las lecturas de las reglas y las partidas
al día son **calculadas**. Francia 1940 y Barbarroja 1941 no se han medido, y una persona puede hacer más envíos
que la IA.

| | `seed` | `rival_values`, 26 por jugador | `rival_values`, 52 |
|---|---|---|---|
| Envíos | 31 a 52 | 37 a 47 | 43 a 48 |
| Escrituras | 66 a 108 | 138 a 166 | 207 a 221 |
| Lecturas de las apps | 102 a 215 | 130 a 166 | 155 a 197 |
| Lecturas de las reglas | 107 a 211 | 225 a 274 | 314 a 345 |
| Guardado, sin índices | 14 a 23 KB | 27 a 31 KB | 38 a 41 KB |
| Partidas completas al día, con lo medido | 117 a 239 | 113 a 141 | 90 a 96 |
| Partidas completas al día, con este contrato | 104 a 208 | 102 a 127 | 85 a 96 |

**Cómo salen las partidas al día.** De cada grupo medido se toma lo que se agota antes: 20.000 entre sus
escrituras, o 50.000 entre sus lecturas, las de las apps más las de las reglas. La tabla da el grupo peor y el
mejor, así que no se obtiene cruzando los extremos de las otras filas. Con `seed` y con 26 valores se agotan
antes las lecturas; con 52, unas veces las lecturas y otras las escrituras. La última fila suma una lectura por
envío, porque la transacción lee también la partida.

**Medido en el proyecto de desarrollo, en una sola partida** de 41 envíos, con la consola de facturación: 86
lecturas, 86 escrituras y 1 borrado, o 2,1 lecturas y 2,1 escrituras por envío. Las consultas de las reglas no se
cobraron en ella, aunque la tabla las cuenta. Es una muestra: no garantiza que sea siempre así, y la tabla se deja
como cálculo prudente.

Cada envío son 2 escrituras. Sin contar en la tabla, este contrato añade al prototipo una lectura de
`config/online` al crear, unirse, empezar o anular, otra antes de cada operación que no sea un envío, para poder repetirla,
y la lista de partidas: una lectura por partida abierta y hasta 20 por página de acabadas. Cada escritura
rechazada gasta las lecturas de las reglas y una relectura.

**La sala, calculado** con este contrato y sin contar las lecturas de las reglas:

| Operación | Lecturas | Escrituras | Borrados |
|---|---|---|---|
| Crear | 2 | 2 | |
| Ver una sala por su código | 2 | | |
| Unirse | 2 | 1 | |
| Empezar | 2 | 1 | 1 |
| Salir | 1 | 1 | |
| Cerrar la sala | 1 | | 2 |
| Seguir una sala o la lista | 1 por documento y 1 por cambio | | |
| Abrir la app | 1 por mitad guardada; 0 si no hay | | |

De crear a empezar, entre los dos: unas 13 lecturas, 4 escrituras y 1 borrado. Nada pregunta al servidor cada cierto
tiempo. Una sala caducada que nadie cierra cuesta a su creador una lectura cada vez que abre la app.

### Reglas cortas

El prototipo encadenaba todas las operaciones con «o»; muchos rechazos llegaron a las 1.000 expresiones en el
emulador. Aquí `op` elige la rama:

```
allow update: if signedIn() && (
  after().op == 'submit' ? submit() :
  after().op == 'join' ? join() :
  …
  false);
```

- Cada rama empieza por lo más barato: estado, quién escribe y `affectedKeys().hasOnly(…)`.
- Mentir en `op` no sirve: la rama elegida exige sus propios campos y valores.
- Leer, listar, crear y borrar van en reglas separadas. Los envíos tienen la suya.
- `create`, `join`, `start` y `void` leen además `config/online`: cuenta para su margen.
- El id de un envío se comprueba con `subId == string(n)`.
- Un envío hace 3 consultas: la partida, la partida después y el envío después. El coste de arriba cuenta 2
  documentos leídos, la partida y el envío.
- **Margen medido** con las reglas de prueba, sobre el máximo de 1.000 expresiones: enviar una jugada gasta unas
  255; reclamar, 270; empezar, 285; y unirse, 265, esta última solo en el emulador. El emulador da las mismas cifras
  que el proyecto real, así que las reglas definitivas se pueden medir en él.
- Las consultas de documentos se limitan a 10 por documento y 20 por transacción; el proyecto real las aplica. Un
  envío usa 3.

## 14. Sin comprobar

| Qué | Dónde se comprueba |
|---|---|
| Las reglas definitivas: lo probado son reglas de prueba | Tests en el emulador |
| Qué pasa exactamente al agotar la cuota diaria | Proyecto de desarrollo; la página de cuotas no lo dice |
| Si la facturación por envío se repite en otras partidas | Proyecto de desarrollo |
| El coste de la sala: está calculado | Proyecto de desarrollo |
| La caducidad real de una sala: solo se ha probado sin vencer | Emulador, moviendo `createdAt` |
| El turno vencido, con plazos de 24 y 48 horas. Con un plazo de un minuto, en reglas de prueba, se rechaza antes y entra después | **Solo en el emulador**, moviendo `turnStartedAt`. No hay reglas distintas por proyecto con un plazo corto |
| Borrar un usuario anónimo más de 67 minutos después de entrar, y el orden de `switchToGoogle` de este contrato | Proyecto de desarrollo |
| iOS y web con su SDK, y un móvil Android real | Dispositivos reales |
| Envíos, lecturas y escrituras de Francia 1940 y Barbarroja 1941: solo se ha medido Norte de África 1941 | Emulador, con el motor y el repositorio de verdad |
| Tiempo del replay en un móvil | Dispositivo real |
| Abuso: con una cuenta anónima se pueden crear partidas hasta agotar la cuota. App Check lo dificulta, y no se ha probado | Antes de abrir partidas entre desconocidos ([#43](https://github.com/jesuslcorominas/wwii/issues/43)) |
