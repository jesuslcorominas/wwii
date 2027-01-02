# 0051. Modelo de partida online: envíos numerados y replay como juez

- **Estado:** Aceptada
- **Fecha:** 2026-12-30

## Contexto

El online es asíncrono, con plazo por turno ([0005](0005-online-asincrono-con-plazo.md)) y sin servidor
([0004](0004-sin-backend-propio.md)). Las reglas de Firestore comprueban quién escribe, cuándo y qué campos,
pero no pueden ejecutar el motor. El motor es determinista y rehace una partida desde sus acciones
([0002](0002-motor-puro-y-determinista.md)). Faltaba decidir cómo se guarda la partida, quién decide que algo
es ilegal, qué pasa cuando alguien no vuelve y de dónde salen los dados.

Un prototipo desechable contra el emulador demostró que el modelo sirve. También enseñó dónde falla: esperas
que daban la victoria sin poder discutirla, acusaciones que perdía el honrado y reglas que llegaban al máximo
de 1.000 expresiones por petición.

## Decisión

El detalle está en [Partida online: contrato](../online.md).

- **Envíos numerados que solo se añaden.** La partida es un documento con lo acordado y a quién le toca, y una
  subcolección de envíos cuyo id es su número. Se envía al cerrar cada fase y en cada combate. Nadie edita ni
  borra un envío, y dos que compiten por el mismo número no pueden entrar los dos.
- **Transacción, no lote.** Sin red falla en el momento y no deja nada que llegue tarde. Una clave al azar por
  envío permite reintentar sin duplicar.
- **El replay es el juez.** Cada app repite la partida y saca el veredicto con la misma función. El documento
  no guarda ganador. Un envío ilegal deja la partida no válida, sin ganador y con su autor. Quien cierra una
  partida legal la pierde por abandono. No hay acusaciones ni respuestas.
- **Turno perdido con colocación automática.** Vencido el plazo, el rival puede reclamar el turno con una acción
  del motor que coloca lo pendiente, no mueve ni ataca y cierra el turno. Mientras nadie reclame, quien llega
  tarde puede enviar, sin renovar su plazo. Tras un número de turnos perdidos seguidos, que es un dato de la
  partida, el rival puede darla por abandonada; la cuenta vuelve a cero solo cuando el jugador cierra un turno.
- **Siempre hay salida.** Ningún estado depende de que el otro vuelva.
- **Compatibilidad por número.** Una partida se juega entera con la misma. Un documento que solo se edita desde
  la consola dice la mínima vigente; las partidas anteriores se pueden anular sin ganador.
- **Semilla de los dos.** El creador fija su mitad con un hash y el invitado añade la suya antes de verla.
- **Los dados no salen de la hora del servidor.** El modelo de dados es un campo de la partida y sigue abierto
  en [#193](https://github.com/jesuslcorominas/wwii/issues/193); el resto vale para las dos opciones.
  *Nota (2027-01-02): decidido en la [0052](0052-dados-online-de-la-semilla.md).*
- **Cada operación se comprueba por separado.** Un campo dice qué operación es y las reglas evalúan solo esa.
- **Módulo `:online`**, sobre `core`, con las interfaces, el veredicto y un repositorio en memoria. La
  implementación con Firebase va en `:online-firebase`, que solo ven los lanzadores, como en
  [0047](0047-servicios-externos-en-el-modulo-services.md).

## Alternativas consideradas

- **Dados con la hora del servidor:** las reglas no distinguen la hora que pone el servidor de la que escribe
  una app. En el prototipo, una app modificada logró la tirada que quería en 72 de 72 ataques, repitiendo el
  intento.
- **Guardar el estado de la partida en vez de las acciones:** ocupa más y no se puede comprobar si es legal.
- **Escribir el ganador en el documento:** las reglas no pueden comprobarlo, así que habría que poder
  impugnarlo.
- **Acusar y responder, con perdedor automático:** en el prototipo hubo casos en los que perdía quien había
  jugado bien.
- **Descartar el envío ilegal y seguir:** las reglas no dejan borrar ni saben cuál sobra, y las dos apps
  tendrían que ponerse de acuerdo en qué se ignora.
- **Lotes de escritura:** sin red se quedan en cola y pueden llegar fuera de plazo.
- **Perder la partida al primer turno vencido:** ya descartado en la 0005.
- **Interfaces en `:services`:** no depende de `core`, y el veredicto necesita el motor.

## Consecuencias

- Una app modificada no puede hacer pasar por buena una jugada ilegal, pero quien va perdiendo puede estropear
  la partida a propósito: queda sin ganador y con su nombre. Con una clasificación habría que revisarlo.
- Con los dados sacados de la semilla, una app modificada puede calcular las tiradas siguientes y, si creó la
  sala, cerrar salas hasta que le convengan. Cerrarlo depende de lo que se decida en #193.
  *Nota (2027-01-02): la [0052](0052-dados-online-de-la-semilla.md) lo acepta en la primera versión.*
- La partida no empieza hasta que el creador vuelve a abrir la app, porque tiene que enseñar su mitad.
- El formato de `GameJson` cambia por la acción nueva: hay que subir su versión y seguir leyendo las
  anteriores ([0034](0034-formato-de-partida-guardada.md)).
- Subir la compatibilidad mínima es un paso manual de cada publicación que cambie reglas o datos. Si se olvida
  cambiar el número de la app, dos apps honradas pueden no estar de acuerdo en quién ha ganado.
- Los módulos nuevos se añaden a los tests de la CI (`pr-checks.yml` y `release.yml`), al patrón que decide el
  build de iOS y a la tabla de módulos de la arquitectura.
- Las corrutinas pasan a ser dependencia directa y el SDK de Firebase será una nueva: hay que comprobar que
  salen en la pantalla de licencias y en [Créditos y licencias](../creditos-y-licencias.md).
- Al borrar una cuenta, su identificador se queda en las partidas empezadas, que no caducan. La política de
  privacidad tiene que decirlo.
- El modo de 4 necesitará ampliar el formato, por dos motivos: un bando se reparte entre dos jugadores, y si
  sale de la sala un invitado que no es el último, los asientos de detrás se desplazan y dejan de cuadrar con
  sus bandos. Con 2 jugadores no pasa.
- Las reglas de Firestore se prueban en el emulador; sus límites reales y el coste, en un proyecto de
  desarrollo antes de publicar.
