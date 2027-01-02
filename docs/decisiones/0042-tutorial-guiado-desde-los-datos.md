# 0042. Tutorial guiado: la partida en los datos y los pasos en la app

- **Estado:** Aceptada
- **Fecha:** 2026-12-22

## Contexto

Quien no ha jugado nunca necesita aprender jugando, no solo leyendo el reglamento. El tutorial tiene que usar
un escenario real de los datos y no un despliegue propio, y el código no puede fijar escenarios, naciones ni
bandos: los escenarios y los reglamentos son datos. A la vez, los textos tienen que estar en los recursos de
la app, en español e inglés, y no en los datos ni en Kotlin.

## Decisión

- La partida del tutorial la define `data/tutorial/tutorial.json`: setup, bando de la persona, reglamento,
  dificultad de la IA y una semilla fija ([formato](../formato-tutorial.md)). Se resuelve contra los datos
  cargados sin valores por defecto; una definición inválida quita la tarjeta del tutorial y se registra.
- Los pasos los define la app (`TutorialScript`): nueve pasos genéricos con su capítulo del reglamento, sus
  textos en los recursos y, en los prácticos, la acción que los completa (desplegar, mover, combatir,
  reforzar). Lo que un texto dice del escenario llega como argumento desde los datos.
- El avance (`TutorialRun`) se lee del registro de la partida: acciones de los bandos de la persona y fase
  en que se hacen, sin ids de fase ni de escenario. «Siguiente» está siempre disponible.
- La partida del tutorial no se guarda. Los ajustes recuerdan el paso más avanzado y si se completó.
- La entrada es la pantalla «Reglamento y tutorial» del menú principal, con la tarjeta «Aprender jugando»
  encima de los capítulos.

## Alternativas consideradas

- **Un escenario propio del tutorial en `data/setup/`:** duplicaría un escenario que ya existe y lo ofrecería
  también en «Nueva partida».
- **Los pasos en los datos:** obligaría a un formato de pasos y a resolver textos de los recursos por nombre,
  para pasos que explican mecánicas del motor y no historia.
- **Guardar y reanudar la partida del tutorial:** son pocos turnos, y guardarla obligaría a apartarla de la
  lista de partidas guardadas y de «Continuar».
- **El fichero en la raíz de `data/`:** el build solo copia e indexa ficheros dentro de una carpeta; con
  una carpeta propia no hay que tocar el build.

## Consecuencias

- Cambiar el escenario, el bando o la dificultad del tutorial es editar un fichero de datos; los tests
  comprueban que la definición real encaja con los datos.
- Cambiar los pasos es cambiar la app y sus textos en los dos idiomas.
- Volver a entrar al tutorial empieza de cero; la misma semilla da la misma partida.
