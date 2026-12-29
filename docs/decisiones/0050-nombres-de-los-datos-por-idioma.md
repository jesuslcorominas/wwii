# 0050. Nombres de los datos por idioma

- **Estado:** Aceptada
- **Fecha:** 2026-12-29

## Contexto

La interfaz está en español y en inglés, pero los nombres de naciones, territorios, ciudades, escenarios y
reglamentos salen de `data/`, que solo los tiene en español. Con la app en inglés se mezclaban los dos idiomas.

Esos nombres los leen unos veinte sitios de la interfaz, siempre del catálogo, el mapa, el setup o el reglamento
de la partida. El mapa es un fichero generado ([0012](0012-mapa-generado-desde-geografia-publica.md)), y las
partidas guardadas llevan ids, no nombres ([0034](0034-formato-de-partida-guardada.md)).

## Decisión

- **Un fichero por idioma en `data/names/`**, con los nombres por id ([formato](../formato-nombres.md)). Lo que no
  está usa el nombre de los datos, y un idioma sin fichero los usa todos. Ningún idioma es especial en el código.
- **Se aplican en un solo punto.** `GameLibrary.inLanguage` da los mismos datos con sus nombres en un idioma, y la
  raíz de la app (`AppContent`) entrega esa biblioteca a todas las pantallas, en el idioma de los textos. Quien lee
  un nombre no sabe nada de idiomas.
- **Se cargan con la biblioteca**, antes de salir de la pantalla de inicio. Un fichero roto se registra y deja ese
  idioma con los nombres de los datos.
- **El motor no cambia**, ni los ficheros que ya había ni el formato de las partidas guardadas.
- **Los tests exigen todos los ids**, también los de nombres iguales en los dos idiomas.

## Alternativas consideradas

- **Los dos idiomas dentro de cada JSON:** cambia el formato que lee el motor, y el mapa se genera.
- **Los nombres como recursos de texto de la app:** un conflicto nuevo no sería solo datos.
- **Traducir donde se pinta cada nombre:** unos veinte sitios, y es fácil olvidar uno.
- **Cambiar los nombres de una partida en curso:** Ajustes solo se abre desde el menú principal, así que el idioma
  no cambia con el tablero delante.

## Consecuencias

- Un nombre nuevo en los datos obliga a escribir el suyo en cada idioma.
- Una partida guardada en un idioma sigue en otro: al abrirla, los nombres son los del idioma actual.
- Si algún día se puede cambiar el idioma desde la partida, habrá que cambiar los nombres de la sesión en curso sin
  empezarla de nuevo.
- Las listas ordenadas por nombre cambian de orden con el idioma.
