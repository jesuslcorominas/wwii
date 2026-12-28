# Mapa de navegación

Versión en texto del artboard «Mapa de navegación» del lienzo (página «Navegación y esqueletos»).
Debajo de cada pantalla va el nombre de su artboard en `mocks/`. Formas: rectángulo, pantalla;
redondeado, estado del tablero; rombo, diálogo; bandera, salto a otra rama.
Se mantiene a mano: el generador con el que se creó no está en el repo, así que un cambio de navegación
se refleja editando este fichero.

Reglas: «Atrás» vuelve a la pantalla anterior del árbol; en el tablero abre el menú de partida.
Antes del tablero va siempre la carga, y en partida nueva, el despliegue inicial.

```mermaid
flowchart LR
  subgraph Menus
  n0["Splash<br/><small>Splash</small>"]
  n0 --> n1
  n1["Menú principal<br/><small>Main</small>"]
  n1 -->|Continuar| n2
  n2>"→ Partida<br/><small>banda inferior</small>"]
  n1 --> n3
  n3["Nueva partida<br/><small>NuevaPartida · MenuTablet</small>"]
  n3 --> n4
  n4["Ficha de escenario<br/><small>FichaEscenario</small>"]
  n4 -->|Empezar| n5
  n5>"→ Partida<br/><small>banda inferior</small>"]
  n1 --> n6
  n6["Partidas online<br/><small>MisPartidas</small>"]
  n6 --> n7
  n7["Buscar rival<br/><small>BuscarRival</small>"]
  n7 -->|al emparejar| n8
  n8>"→ Partida<br/><small>banda inferior</small>"]
  n6 --> n9
  n9["Partida privada<br/><small>CrearPrivada</small>"]
  n9 --> n10
  n10["Sala de espera<br/><small>SalaEspera</small>"]
  n10 -->|Empezar| n11
  n11>"→ Partida<br/><small>banda inferior</small>"]
  n6 -->|Unirse| n12
  n12>"→ Sala de espera<br/><small>Unirse con código</small>"]
  n6 -->|abrir| n13
  n13>"→ Partida<br/><small>banda inferior</small>"]
  n1 --> n14
  n14["Reglamento y tutorial<br/><small>Tutorial</small>"]
  n14 -->|Tutorial| n39
  n39>"→ Partida<br/><small>banda inferior</small>"]
  n1 --> n15
  n15["Ajustes<br/><small>Ajustes</small>"]
  n15 --> n16
  n16["Perfil<br/><small>Perfil</small>"]
  end
  subgraph Partida
  n17["Carga de partida<br/><small>CargaPartida</small>"]
  n17 -->|partida nueva| n18
  n18["Despliegue inicial<br/><small>Despliegue</small>"]
  n18 --> n19
  n19>"→ Tablero<br/><small>al terminar</small>"]
  n17 -->|en curso| n20
  n20["Tablero<br/><small>Tablero · TableroVertical</small>"]
  n20 --> n21
  n21["Refuerzos<br/><small>Refuerzos</small>"]
  n20 --> n22
  n22["Declarar combate<br/><small>DeclararCombate</small>"]
  n22 --> n23
  n23["Combate<br/><small>Combate</small>"]
  n20 --> n24
  n24["Transporte<br/><small>Transporte</small>"]
  n20 -->|pulsación larga| n25
  n25["Detalle de hex<br/><small>DetalleHex</small>"]
  n20 --> n26
  n26["Menú de partida<br/><small>MenuPartida</small>"]
  n26 --> n27
  n27["Objetivos<br/><small>Objetivos</small>"]
  n26 --> n28
  n28>"→ Reglamento<br/><small>Tutorial</small>"]
  n26 --> n29
  n29>"→ Ajustes<br/><small>Ajustes</small>"]
  n26 --> n30
  n30{"¿Rendirte?<br/><small>diálogo</small>"}
  n30 --> n31
  n31>"→ Fin de partida<br/><small>FinPartida</small>"]
  n26 --> n32
  n32>"→ Menú principal<br/><small>Salir</small>"]
  n20 -->|cambio de turno| n33
  n33("Resumen de turno<br/><small>ResumenTurno</small>")
  n20 --> n34
  n34("Turno de la IA<br/><small>TurnoIA</small>")
  n20 -->|online| n35
  n35("Turno del rival<br/><small>TurnoRival</small>")
  n20 -->|hotseat| n36
  n36("Pasa el dispositivo<br/><small>PasaDispositivo</small>")
  n20 --> n37
  n37["Fin de partida<br/><small>FinPartida</small>"]
  n37 --> n40
  n40>"→ Nueva partida<br/><small>NuevaPartida</small>"]
  n37 --> n38
  n38>"→ Menú principal"]
  end
```
