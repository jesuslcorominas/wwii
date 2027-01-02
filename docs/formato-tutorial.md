# Tutorial guiado: formato JSON

El tutorial es una partida real y corta de un escenario de los datos, contra la IA, con una tarjeta sobre el
tablero que explica una regla en cada paso y deja probarla. Qué partida es lo dicen los datos, en
`data/tutorial/tutorial.json`. Los pasos, sus textos y cuándo avanzan los pone la app (ver
[0042](decisiones/0042-tutorial-guiado-desde-los-datos.md)).

## Fichero

```json
{
  "formatVersion": 1,
  "setup": "francia-1940",
  "side": "axis",
  "ruleset": "europe-1939-classic",
  "difficulty": "easy",
  "seed": 1940
}
```

| Clave | Qué es |
|---|---|
| `formatVersion` | Versión del formato. Hoy, 1. |
| `setup` | Id de un setup de `data/setup/` que la app ofrece. |
| `side` | Bando que juega la persona, con el mismo nombre que en los setups (`axis`, `western_allies`, `ussr`). Tiene que jugar en ese setup; la IA juega el resto. |
| `ruleset` | Id del reglamento, entre los que encajan con el setup. |
| `difficulty` | Perfil de la IA: `easy`, `normal` o `hard`. |
| `seed` | Semilla de la partida: misma semilla y mismas jugadas dan la misma partida, dados e IA incluidos. |

## Validación

La definición se resuelve contra los datos ya cargados, sin valores por defecto. Una versión desconocida, un
setup inexistente, un bando desconocido o que no juega en el setup, un reglamento que no existe o no encaja,
o una dificultad desconocida invalidan la definición. Si el fichero falta, no se lee o no valida, la tarjeta
del tutorial no aparece, el reglamento sigue disponible y el fallo se registra; el resto de los datos se
carga igual.

El fichero va en su propia carpeta: el build copia e indexa `data/*/*.json`, y ningún lector de mapas,
catálogos, reglamentos o setups mira `data/tutorial/`.

## Pasos

Los pasos son genéricos: explican mecánicas del motor y no nombran naciones, fichas ni ciudades. Lo que un
texto dice del escenario (su nombre, el bando de la persona, el número de ciudades objetivo) sale de los
datos. Los prácticos avanzan solos al hacer la acción en el tablero, y «Siguiente» está siempre disponible
para no quedarse atascado.

1. El objetivo y los bandos.
2. El mapa.
3. Desplegar las fichas (práctico).
4. El turno.
5. Mover (práctico).
6. Combatir (práctico).
7. El turno de la IA.
8. Reforzar (práctico: espera al turno en que la persona tiene refuerzos).
9. Cómo se gana.

Cada paso enlaza con su capítulo del reglamento integrado. La partida del tutorial no se guarda; la app
recuerda solo el paso más avanzado y si se completó, que muestra la tarjeta «Aprender jugando».
