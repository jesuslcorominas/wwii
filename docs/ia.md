# Jugador IA

Cómo juega la IA de `core`, cómo se elige su nivel y cuánto tarda. El código está en
`core/src/commonMain/kotlin/com/jesuslcorominas/mesademando/core/ai/`; la decisión de fondo, en la
[ADR 0030](decisiones/0030-jugador-ia-como-interfaz.md).

## Uso

```kotlin
val player: AiPlayer = HeuristicAi(AiProfiles.byIdOrDefault(config.aiLevel))
val turn = AiTurn.playTurn(player, context, state)   // fases seguidas del bando activo
// turn.actions: lo que se guarda en la partida; turn.events: para mostrarlo; turn.state: el estado nuevo
```

- `AiPlayer.playPhase(contexto, estado)` juega la fase actual del bando activo y devuelve `AiPhase(acciones,
  eventos, estado)`. Las acciones ya están aplicadas por el motor, en orden, y la última es `EndPhase` (o la
  partida acabó). Con la partida terminada devuelve una fase vacía.
- `AiTurn.playTurn` juega fases mientras siga el mismo bando en el mismo turno: su despliegue en el turno 0,
  sus cuatro fases después.
- Las acciones se guardan como las de cualquier jugador. El replay no llama a la IA.

## Niveles

Un nivel es un `AiProfile`: datos, no código. La configuración de partida guarda su `id` (lo elige la
pantalla de nueva partida, #23) y la partida lo recupera con `AiProfiles.byIdOrDefault(id)`, que da el nivel
Normal si el id no existe. `AiProfiles.byId(id)` devuelve `null` en ese caso.

| Parámetro | Fácil (`easy`) | Normal (`normal`) | Difícil (`hard`) | Qué hace |
|---|---|---|---|---|
| `minAttackOdds` | 0,40 | 0,55 | 0,60 | Probabilidad mínima de ganar para atacar por iniciativa propia cuando el perdedor de un combate se retira (ver [Cuándo ataca](#cuándo-ataca)) |
| `lossAversion` | 0,8 | 1,0 | 1,2 | Cuánto pesa una ficha propia perdida frente a una enemiga; cuando el perdedor queda eliminado, también el margen que pide un ataque |
| `cityAttackBonus` | 0,5 | 1,0 | 1,5 | Valor de tomar o vaciar un hex con ciudad, por el valor de la ciudad |
| `defenseWeight` | 0,6 | 1,0 | 1,3 | Peso de guardar una ciudad propia amenazada |
| `advanceWeight` | 1,0 | 1,0 | 1,1 | Peso de acercarse a ciudades enemigas y objetivo |
| `neutralInvasionRatio` | 3 | 3 | 2,5 | Fichas propias cerca por ficha del neutral para invadirlo |
| `hostileNeutralRatio` | 4 | 4 | 3,5 | Lo mismo si el neutral pasaría a un bando enemigo |
| `blunderPermille` | 250 | 0 | 0 | Decisiones por mil en las que toma una de las siguientes mejores |
| Presupuesto | menor | por defecto | mayor | Ver [Tiempo por turno](#tiempo-por-turno) |

## Cuándo ataca

Un ataque por iniciativa propia (o el movimiento que lo prepara) se hace si merece la pena. Qué significa
eso depende del bloque de combate del reglamento, no del reglamento concreto: la IA solo pregunta
`CombatRules.eliminatesLoser` (el dado escalado elimina siempre; con tiradas por ficha decide `loser`).

- **El perdedor se retira:** merece la pena si la probabilidad de ganar llega a `minAttackOdds`. Entre los que
  la cumplen elige el de mayor valor esperado: bajas enemigas esperadas, menos bajas propias por
  `lossAversion`, más la ciudad (`cityAttackBonus` por el valor de la ciudad, por la probabilidad de ganar).
- **El perdedor queda eliminado:** se arriesga todo lo que ataca, así que un umbral fijo no sirve. Merece la
  pena si el **intercambio esperado** supera el 40 % del valor de las fichas que arriesga, con cualquier
  probabilidad. Es el mismo valor esperado, con cada ficha pesada por su factor de combate entre la media de
  factores del reglamento (con factores iguales, contar fichas). La ciudad solo cuenta si ganar la toma:
  todas las fichas de su hex combaten y alguna atacante es terrestre. Una ficha contra otra sobre una
  capital al 50 % sale a cuenta, y dos contra una, también. Arriesgar dos fichas por una con poca
  probabilidad o pelear al 50 % sin ciudad, no. El margen y su medición están en la
  [ADR 0044](decisiones/0044-la-ia-decide-el-ataque-segun-el-sistema-de-combate.md).

Los niveles se distinguen con retirada por el umbral y con eliminación por `lossAversion` (Difícil pide más
margen para arriesgar fichas) y `cityAttackBonus` (y va más a por las ciudades). Los combates obligados por
zona de control se hacen siempre. Lo decide `AttackJudge`, que usan el combate y el movimiento.

## Cómo juega

Cada fase empieza con una evaluación del tablero (`Assessment`) para el bando activo:

- **Valor de las ciudades.** 1, más 2 si es objetivo, más 1 si es clave (`hold_all`), más 1 si es capital
  nacional. Las objetivo son las de las condiciones de victoria por ciudades del reglamento (en el Clásico,
  las 22 capitales nacionales); sin ellas, las capitales nacionales del mapa.
- **Amenaza.** Cuántas fichas terrestres enemigas en guerra pueden llegar a cada hex o a uno vecino en su
  próximo movimiento (el alcance real del motor).
- **Ciudades deseadas y distancias.** Ciudades de enemigos en guerra o de neutrales que puede invadir, y la
  distancia por tierra de cada hex a la más cercana y a la objetivo más cercana.

Después, por fase:

| Fase | Qué hace |
|---|---|
| Despliegue y refuerzos | Coloca todo lo colocable, primero las terrestres, en el hex legal que puntúa mejor: ciudad propia amenazada sin guarnición, frente (en línea con fichas propias), camino a las ciudades deseadas. Evita apilar y quedarse solo frente a muchos |
| Movimiento | 1) Baja la carga que ya viaja embarcada. 2) Planes de ataque: para los hexes enemigos que más valen, acerca fichas terrestres (en una copia del estado) hasta que el ataque merezca la pena (ver [Cuándo ataca](#cuándo-ataca)), y solo entonces mueve de verdad. 3) Cada terrestre, de la más cercana al frente a la más lejana, va al destino que puntúa mejor si mejora quedarse; en zona de control enemiga solo si el ataque obligado merece la pena. 4) Transporte naval: las terrestres sin camino por tierra a ninguna ciudad deseada (islas, colonias aisladas) suben a una naval vecina; las navales cargadas navegan junto a la costa con mejor camino y descargan; las vacías van hacia las que esperan. 5) Aéreas: donde guardan ciudades amenazadas o apoyan el frente |
| Combate | Primero los combates obligados por zona de control, el mejor posible para cada ficha entre atacar todos sus objetivos, el mayor grupo de ellos que puede atacar sola y cada uno suelto. Después, uno a uno, el ataque de mayor valor esperado entre los que merecen la pena ([Cuándo ataca](#cuándo-ataca)), con las probabilidades exactas de `Combat.preview`. Tras ganar, avanza a una ciudad vaciada o a un hex que acerca a las ciudades deseadas |
| Fin | Cierra la fase |

### Diplomacia

- **Neutrales.** Solo los invade (entrar en su territorio o atacar sus fichas) con motivo y superioridad.
  Motivo: su territorio tiene una ciudad objetivo, o es el único camino por tierra hacia una ciudad objetivo
  de un enemigo en guerra. Superioridad: fichas terrestres propias a dos hexes o menos de su territorio, al
  menos `neutralInvasionRatio` por ficha del neutral en el tablero, o `hostileNeutralRatio` si el catálogo
  (`joinsWhenAttacked`) dice que pasaría a un bando enemigo.
- **Entrada programada.** Una nación fuera de la guerra que no es neutral (la que espera su turno de
  entrada) no se ataca ni se pisa nunca: la IA no adelanta su entrada.
- Todo sale del estado y de los datos; ninguna nación se nombra en el código.

## Determinismo

Mismo contexto, estado y nivel dan las mismas acciones en cualquier plataforma: el orden de recorrido es
siempre por id o por coordenada, y el azar del nivel Fácil sale de `AiRandom`, sembrado con la semilla de la
partida, el bando, el turno y la fase. `AiRandom` nunca lee ni avanza `GameState.rng`, así que los dados de la
partida no dependen del nivel.

## Tiempo por turno

El tiempo se acota con un presupuesto de trabajo (`AiBudget`), no con el reloj:

| Tope | Normal | Qué limita |
|---|---|---|
| `maxActionsPerPhase` | 600 | Acciones intentadas por fase (aplicadas o rechazadas) |
| `maxMoveCandidates` | 8 | Destinos comprobados del todo por ficha |
| `maxAttackSets` | 24 | Grupos de atacantes evaluados por objetivo |
| `maxZoneChecks` | 2 | Entradas en zona de control simuladas por ficha |
| `maxAttackPlans` | 12 | Objetivos con plan de ataque por fase de movimiento |
| `maxPlanMovers` | 4 | Fichas que un plan acerca a un objetivo |

Medida con los datos reales (`Europe1939AiGameTest`, partida completa de 18 turnos, IA en los tres bandos,
semilla 1939). Condiciones: portátil Apple M3 Pro, JVM 17 de los tests de Gradle, ejecución aislada (solo
`./gradlew :core:jvmTest --tests '*Europe1939AiGameTest*'`, sin otras tareas en paralelo), dos ejecuciones.

La primera partida de cada JVM paga el calentamiento del JIT: su turno más lento es uno de los primeros, y
ese máximo varía mucho de una ejecución a otra. Por eso la tabla separa el máximo con la JVM ya caliente (la
partida no es la primera de la JVM o, en Fácil, sin sus primeros turnos) del máximo de una partida que se
juega la primera en una JVM recién arrancada:

| Partida | Mediana por turno de bando | Máximo, JVM caliente | Máximo, primera partida de la JVM |
|---|---|---|---|
| Clásico, Normal | ≈ 15 ms | ≈ 65 ms | ≈ 130-150 ms |
| Avanzado, Normal | ≈ 20-30 ms | ≈ 70 ms | ≈ 170-300 ms |
| Clásico, Fácil / Difícil | ≈ 20-35 ms / ≈ 12-20 ms | ≈ 95 ms / ≈ 40 ms | ≈ 190 ms (Fácil) |

Con otras tareas de Gradle en paralelo los tiempos crecen: en una medida así, el máximo del Avanzado llegó a
unos 250 ms. Con más carga en la máquina, el turno más lento del Avanzado llega a unos
0,5 s.

**Extrapolación a móvil de gama media.** Un núcleo de un móvil de gama media rinde del orden de 3 a 5 veces
menos que este portátil, y Kotlin/Native o el JIT de Android sin calentar pueden sumar otro factor de 2.
Con un factor 10 sobre el máximo con la JVM caliente, el turno más lento queda por debajo de 1 s y la mediana
en torno a 0,3 s, dentro del objetivo de 2 s. El peor turno medido en frío (≈ 300 ms) no se multiplica por
ese factor completo, porque el factor 2 del JIT sin calentar ya está en él; con el factor 5 del procesador
queda en torno a 1,5 s, también dentro del objetivo. El test registra mediana y máximo y solo falla por
encima de 10 s por turno (cinco veces el objetivo), porque las máquinas de CI varían; el límite real es el
presupuesto.

## En la partida

La pantalla de partida juega con la IA toda fase de un bando que no es de la persona del dispositivo
(`AiTurnDriver`, paquete `ui.game.ai`, [ADR 0036](decisiones/0036-turno-de-la-ia-en-la-interfaz.md)):

- Calcula cada fase con `playPhase` en `Dispatchers.Default` y encadena fases hasta la siguiente de una
  persona o el final de la partida, también el despliegue inicial y los refuerzos.
- Aplica las acciones al log de la partida con el motor y las muestra una a una al ritmo del nivel de
  animación (`AiPacing`); «Ir al final del turno» las muestra de golpe y el menú de partida las pausa. El
  ritmo nunca cambia las acciones.
- Guardar o salir mientras juega guarda el inicio de su fase en curso; al Continuar, la IA juega esa fase
  con las mismas acciones.
- En web el cálculo de una fase ocupa el hilo principal (sin hilos en Wasm): el tramo más largo medido fue de
  125 ms con el nivel Difícil en el reglamento Avanzado.

## Con los datos de Europa 1939

- Desde que cada reglamento tiene metas de ciudades al acabar la campaña (9 de las 22 capitales en el
  Clásico; 20 de las 36 ciudades objetivo para los Aliados y 11 para el Eje en el Avanzado), el resultado
  de una semilla suelta dice poco. El reparto con 300 semillas y tres combinaciones de niveles está en
  [Equilibrio de la campaña](equilibrio-campana.md).

## Tests

- `jvmTest/.../ai/Europe1939AiGameTest`: partida completa en Clásico y Avanzado y con los tres niveles; cada
  una acaba, se rehace por JSON con el mismo estado byte a byte y no adelanta ninguna entrada programada; la
  misma semilla da las mismas acciones y otra, otras; Fácil juega distinto de Normal; el azar del nivel no
  toca los dados (las fases sin combate dejan el generador igual y, cuando dos niveles eligen el mismo
  ataque, tiran los mismos dados); tiempo por turno registrado.
- `jvmTest/.../ai/NeutralPolicyTest`: neutral con ciudad objetivo y superioridad, sin superioridad, ratio
  hostil, neutral sin objetivo, entrada programada y capitales como objetivos del Clásico.
- `jvmTest/.../ai/AiCombatTest`: umbral de probabilidad con retirada; con eliminación, ataque por debajo
  del umbral si el intercambio sale a cuenta y ninguno si no, aunque la probabilidad sea alta; el criterio
  cambia con `loser` y no con el reglamento; preferencia por la ciudad y combate obligado por zona de control.
- `jvmTest/.../ai/AttackJudgeTest`: valor de cada ficha por su factor y criterio según el reglamento.
- `jvmTest/.../ai/AiPlacementTest`: todo el despliegue colocado con los dos presets y refuerzo a la ciudad
  propia amenazada.
