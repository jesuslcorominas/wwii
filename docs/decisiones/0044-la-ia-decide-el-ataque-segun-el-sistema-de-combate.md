# 0044. La IA decide el ataque según el sistema de combate

- **Estado:** Aceptada
- **Fecha:** 2026-12-23

## Contexto

La IA solo atacaba por iniciativa propia cuando la probabilidad de ganar llegaba a un umbral fijo de su
nivel (`minAttackOdds`, 0,55 en Normal). Entre los ataques que lo cumplían elegía el de más valor esperado.

Con retirada, perder un combate cuesta poco y ese umbral funciona. Cuando el sistema de combate elimina a
todo el bando que pierde, el umbral es un mal criterio. Rechaza ataques que salen a cuenta, como una ficha
contra otra sobre una capital al 50 %, y acepta otros que no, como arriesgar mucho por poco con algo más
del 55 %.

Además, el reparto de la campaña dependía de que los dos bandos fueran igual de prudentes. En el Clásico,
antes de este cambio, con los dos bandos en Normal ganaba el Eje el 40 % de las partidas y los Aliados el
44 % (300 semillas). Contra un Eje que atacaba desde el 45 %, los Aliados ganaban el 82 %. Si los que
atacaban así eran los Aliados, el Eje ganaba el 55 %. Un jugador que arriesga más que la IA veía otro
equilibrio que el medido.

## Decisión

- El reglamento dice si el perdedor queda eliminado con una propiedad derivada de su bloque de combate
  (`CombatRules.eliminatesLoser`). El dado escalado elimina siempre. Con tiradas por ficha decide `loser`.
  La IA solo lee esa propiedad, nunca el id del reglamento.
- Cuando el perdedor queda eliminado, la IA ataca si el **intercambio esperado** supera el 40 % del valor
  de las fichas que arriesga, con cualquier probabilidad de ganar. El intercambio es lo que espera tomar
  (fichas enemigas y el valor de la ciudad) menos lo que espera perder, por `lossAversion`. Cada ficha pesa
  su factor de combate entre la media de factores del reglamento; con factores iguales equivale a contar
  fichas.
- La ciudad solo cuenta si ganar la toma: todas las fichas de su hex están en el combate, de modo que el hex
  queda vacío, y alguna atacante es terrestre.
- **Por qué un margen y por qué 0,4.** Con el intercambio a secas (mayor que 0), una ficha contra otra al
  50 % sobre una ciudad siempre sale a cuenta. En los escenarios cortos del Clásico, el bando con la
  iniciativa y más fichas cerca ganaba entonces por desgaste (hasta el 98 % en el norte de África, con 100 semillas). Contar
  la ciudad solo si se toma no bastaba (74 %), y un margen solo tampoco (86 %). Con las dos cosas juntas y
  300 semillas por escenario, 0,4 es el único margen medido que deja los tres escenarios en el 65 % o menos.
  Con 0,5 el norte de África pasa al 71 % para los Aliados.
- 0,5 y 0,6 dan exactamente el mismo resultado. En el Clásico cada ficha vale 1 y las ciudades tienen
  valores enteros, así que el valor de un ataque se mueve a saltos (por ejemplo, la mitad del valor de la
  ciudad en un uno contra uno al 50 %). Ningún ataque cae entre los dos umbrales, y cualquier margen
  intermedio decide lo mismo que uno de ellos.
- Con retirada no cambia nada: umbral de probabilidad y valor esperado de siempre.
- El mismo criterio decide en el movimiento si merece la pena acercar fichas a un objetivo o entrar en una
  zona de control enemiga. Los combates obligados no cambian.
- Los niveles no ganan ningún campo. Con eliminación se distinguen por `lossAversion` y `cityAttackBonus`,
  y `minAttackOdds` solo se usa con retirada.
- La medición de la campaña añade dos combinaciones informativas, una por coalición, con un bando que
  arriesga más (umbral del 45 % y bajas propias a 0,6). Salen en el informe pero no se les exigen los
  criterios.
- Los escenarios se miden con 300 semillas, como la campaña. Con 100, el error típico de casi 5 puntos no
  permite elegir un margen cuyo efecto está cerca del límite del 65 %.

## Alternativas consideradas

- **Un umbral de probabilidad propio para cada reglamento:** sería otro número fijo y seguiría sin
  distinguir una ficha contra dos de dos contra una.
- **Preguntar en la IA por el tipo de sistema de combate:** repartiría la regla entre la IA y el
  reglamento. La propiedad derivada la deja en un sitio y se prueba con el reglamento.
- **Un margen de intercambio propio de cada nivel:** sin necesidad demostrada por la medición. El margen
  es común a todos los niveles. Si hiciera falta, se añadiría al perfil.
- **El intercambio sin margen, o solo con una de las dos correcciones:** medido. Algún escenario corto del
  Clásico pasaba del 65 %.
- **Limitar lo que aporta la ciudad:** tomarla de verdad ya acota su peso, sin otra constante.
- **Valorar también el contraataque tras atacar:** más coste por fase y más presupuesto, para un efecto que
  la medición no pide.

## Consecuencias

- Con el perdedor eliminado, la IA ataca cuando le sale a cuenta y no solo cuando es probable ganar. El
  reparto deja de depender de que el rival sea igual de prudente; las cifras están en
  [Equilibrio de la campaña](../equilibrio-campana.md).
- Un reglamento nuevo con retirada o con eliminación no necesita tocar la IA.
- `minAttackOdds` deja de ser universal: su documentación y la de la IA lo dicen.
- Hay poco margen en tres casos del Clásico: francia-1940 al 65,0 % para los Aliados, norte-africa-1941 al
  63 % para el Eje y la campaña con los Aliados en Difícil, con el Eje al 21 % (mínimo 20 %). Cambiar las
  ciudades, la IA o los datos obliga a medirlos de nuevo.
- La medición completa tarda más, entre cuatro y seis minutos frente a unos tres, porque cada escenario
  juega el triple de partidas.
