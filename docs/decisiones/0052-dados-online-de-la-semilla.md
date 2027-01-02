# 0052. Dados de la primera versión online: de la semilla de los dos

- **Estado:** Aceptada
- **Fecha:** 2027-01-02

## Contexto

El modelo de partida online ([0051](0051-modelo-de-partida-online.md)) dejó abierto de dónde salen los dados, en
[#193](https://github.com/jesuslcorominas/wwii/issues/193). Sin servidor propio
([0004](0004-sin-backend-propio.md)) no hay nadie neutral que los tire, y el replay necesita que cada app pueda
repetir las mismas tiradas.

El contrato recoge dos modelos: `seed`, que saca los dados de la semilla de la partida, y `rival_values`, que los
mezcla con valores secretos que deja el rival. La comparación está en
[Partida online: contrato](../online.md#6-dados).

## Decisión

**La primera versión online usa `seed`.** Las tiradas salen del generador de la partida, que empieza en la semilla
hecha con las mitades de los dos jugadores.

- No añade nada al contrato: ni campos, ni estados, ni operaciones.
- Cuesta menos escrituras: de 66 a 108 por partida, frente a las 138 a 221 de `rival_values`, medidas con el
  prototipo ([coste](../online.md#13-coste)).
- La primera versión se juega por código, entre gente que se conoce. Ahí pesa menos lo que `seed` no impide.

**Límite aceptado.** Una app modificada tiene la semilla y puede calcular las tiradas siguientes. Si además creó la
sala, puede calcularlas antes de empezar y cerrar salas hasta que le salga una que le convenga. Las jugadas son
legales, así que el replay no lo detecta.

## Alternativas consideradas

- **Valores secretos del rival (`rival_values`):** nadie sabe qué va a salir antes de que su ataque esté escrito. A
  cambio cuesta más escrituras y añade campos, un estado de espera y operaciones. Falta definir cuántos valores se
  dejan, qué pasa si se agotan y quién resuelve la iniciativa. Sus nombres siguen reservados en el contrato, sin
  implementar.
- **Hora del servidor:** ya descartada en la 0051. Las reglas no distinguen la hora que pone el servidor de la que
  escribe una app, que puede repetir el intento hasta que le convenga.

## Consecuencias

- El modelo de dados es un campo de la partida (`dice`) que se fija al crearla: añadir otro más adelante no rompe
  las partidas empezadas.
- Hay que volver a mirarlo antes del emparejamiento al azar
  ([#43](https://github.com/jesuslcorominas/wwii/issues/43)): entre desconocidos, el límite aceptado pesa más.
- La vista previa de la sala tiene que decir, antes de unirse, qué modelo de dados usa y qué implica
  ([Antes de unirse](../online.md#9-antes-de-unirse)).
- Las partidas locales no cambian.
