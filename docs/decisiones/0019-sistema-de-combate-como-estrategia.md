# 0019. Sistema de combate como estrategia y probabilidades exactas

- **Estado:** Aceptada
- **Fecha:** 2026-11-30

## Contexto

El combate (#11) tiene dos sistemas muy distintos según el reglamento. Con el dado por suma de
factores, cada bando tira un dado y lo multiplica por la suma de sus factores; el empate se repite y el
perdedor queda eliminado. Con la tirada por ficha, cada ficha tira y suma su factor, el empate no tiene
efecto y el ganador hace tiradas de eliminación aparte. Una partida puede mezclar bloques de los dos
presets (el combate de uno con la montaña del otro), así que la montaña y el río tienen que funcionar
con cualquier sistema.

Además del motor, el combate tiene otros dos clientes. La vista previa de la interfaz (#19) quiere las
probabilidades antes de declarar, y la IA (#25) las pide para muchos combates posibles en cada turno.
El proyecto prohíbe los `if (classic)` y exige que toda la aleatoriedad salga del generador del estado.
Por eso una acción rechazada no puede haber tirado ningún dado.

## Decisión

- **El combate como dato puro.** `BattleSetup` convierte la acción, el contexto y el estado en un
  `Battle`: el tipo (superficie, aire o combinado) y cada ficha como `Fighter`, con su hex, el factor
  ya modificado (montaña que multiplica, factores fijos del combinado), la suma a su tirada (montaña
  que suma y río) y el factor que tiene que superar una tirada de eliminación. Toda la validación, la
  agresión diplomática incluida, ocurre ahí, antes de tirar.
- **Un resolutor por sistema.** `CombatResolver` dice quién puede combatir junto (número de fichas y
  adyacencia), resuelve el combate y calcula sus probabilidades. Lo implementan `ScaledDieResolver` y
  `UnitRollsResolver`. `CombatResolvers.of` es el único `when` sobre `combat.system`: con una tercera
  variante, el compilador señala ese punto y nada más.
- **Las caras como fuente inyectada.** Los resolutores tiran de un `FaceSource`. En partida envuelve
  `Dice`, así que las tiradas quedan en el generador del estado y en el evento `DiceRolled`. En los
  tests, un generador con semilla. La simulación que comprueba las probabilidades usa el mismo código
  que la partida.
- **Probabilidades exactas, no simuladas.** Dado por suma: se recorren todos los pares de caras (como
  mucho 10 × 10) y el empate que se repite se normaliza. Tirada por ficha: el mejor resultado de cada
  bando se calcula como producto de las acumuladas de sus fichas, y las bajas con programación
  dinámica sobre (tiradas hechas, fichas caídas), con el umbral de la ficha perdedora que toca. Es
  barato y no tiene ruido, que es lo que necesita una IA que compara jugadas.
- **Sumas en el dado por suma.** Hay un solo dado por bando, así que una suma a la tirada (montaña del
  Avanzado, río) se aplica al valor del dado del defensor solo si se aplica a todos sus defensores.
  Solo ocurre al mezclar bloques.
- **Un solo punto de eliminación.** `Combat` elimina las fichas en una sola función y emite
  `CounterEliminated(ficha, hex)` por cada una, en el orden en que caen. Es el enganche del transporte
  (#13) para perder la carga de un transporte que cae.
- **Obligaciones derivadas.** El estado solo guarda qué fichas combatieron en el turno (`CombatLog`).
  Si a una ficha detenida por una zona de control le queda un objetivo abierto se calcula a partir de
  `movement.mustAttack`, del tablero y de ese registro, al declarar y al cerrar la fase.

## Alternativas consideradas

- **Declarar todos los combates y tirar al cerrar la fase:** el combate se resuelve uno a uno, y el
  bando decide el siguiente ataque viendo el resultado del anterior.
- **Probabilidades por Monte Carlo:** lentas en móvil y con ruido, de modo que la IA podría preferir
  una jugada por azar. Se usan solo en los tests, para comprobar el cálculo exacto.
- **Un `when` sobre el sistema dentro de cada regla:** repartiría la diferencia entre presets por el
  código, que es lo que prohíbe el proyecto.
- **Guardar qué hex atacó cada ficha:** redundante, porque la obligación se comprueba al declarar.
- **Retirada y avance en #11:** van a #12. Hasta entonces, con `loser = retreat`, los
  perdedores que no caen se quedan en su hex.

## Consecuencias

- La vista previa y la IA tienen `Combat.preview`, que devuelve el rechazo o el combate con sus
  probabilidades, sin tocar el generador ni mirar la fase.
- Un sistema de combate nuevo es una clase más y un caso más en `CombatResolvers.of`. Sus
  probabilidades se comprueban con la misma simulación.
- La retirada (#12) se enganchará a lo que dejan los resolutores: los perdedores que no han caído.
- Para que el empate repetido del dado por suma termine, la configuración exige al menos dos caras
  distintas.
