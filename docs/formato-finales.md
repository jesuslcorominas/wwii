# Formato de los finales de partida

Cada fichero de `data/endings/` tiene las noticias con que acaban las partidas de una campaña o un escenario:
un titular y una frase para quien gana y otros para quien pierde. Se llama como su setup
(`data/endings/francia-1940.json`). Lo lee `ui` (`EndingsDefinition`); el motor no lo conoce, y no forma parte
del formato de los escenarios ni del de las partidas guardadas. El porqué está en la
[ADR 0048](decisiones/0048-como-se-gana-desde-las-condiciones.md).

```json
{
  "formatVersion": 1,
  "setup": "francia-1940",
  "endings": [
    {
      "winner": "axis",
      "holds": ["paris"],
      "picture": "advance",
      "won": {
        "es": { "headline": "París ha caído", "body": "Las columnas blindadas desfilan por la capital…" },
        "en": { "headline": "Paris has fallen", "body": "Armoured columns parade through the capital…" }
      },
      "lost": { "es": { "…": "…" }, "en": { "…": "…" } }
    }
  ],
  "draw": { "es": { "…": "…" }, "en": { "…": "…" } }
}
```

| Clave | Qué es |
|---|---|
| `formatVersion` | 1 |
| `setup` | Id de un setup de `data/setup/` |
| `endings[]` | Finales con ganador, en el orden en que se prueban |
| `endings[].winner` | Un bando de la coalición que gana: `axis`, `western_allies` o `ussr`. Tiene que jugar en el setup |
| `endings[].holds` | Opcional. Ciudades que la coalición ganadora controla al acabar. Tienen que estar en el mapa del setup |
| `endings[].lacks` | Opcional. Ciudades que no controla |
| `endings[].won` | Texto para quien gana, en `es` y `en`. En tercera persona: con varias personas en el mismo dispositivo lo leen todas |
| `endings[].lost` | Texto para quien pierde |
| `endings[].picture` | Opcional. Dibujo de la portada: `advance` (el frente se rompe), `defence` (resiste) o `armistice`. Sin él, `armistice` |
| `draw` | Opcional. Texto de las tablas |

## Cómo se elige

Se usa el primer final cuyo `winner` está en la coalición ganadora y cuyos `holds` y `lacks` se cumplen en el
estado final. Si no hay fichero, si ninguno se cumple o si el fichero tiene un error, salen los textos
generales de la app, que dependen de la regla que dio la victoria, con el dibujo del armisticio. Las tablas
llevan siempre ese dibujo.

## Al escribir uno

- Todo lo que el texto afirme de una ciudad tiene que estar en `holds` o en `lacks`. «París sigue en pie» en una
  victoria del Eje necesita `"lacks": ["paris"]`. El resto (campanas, columnas, barcos) es ambiente.
- Los breves de la portada no nombran las ciudades de `holds` ni de `lacks`: de ellas ya habla el texto.
- El orden importa: lo más concreto, primero.
- El titular es una frase corta sin punto final; el cuerpo es una sola frase y no repite la idea del titular.
- Sin turnos, fichas, metas ni cifras: eso está en «Más información».
- Sobrio: sin celebrar a ningún régimen, sin lemas ni símbolos.

`EndingsTest` comprueba los ficheros reales: que casan con los datos, que están en los dos idiomas, que no
llevan palabras técnicas, que cada ciudad que nombra un texto está en los `holds` o `lacks` de su final y que, con
cualquier reparto de esas ciudades, sale el final que les corresponde. Que la frase diga lo correcto de cada
ciudad hay que leerlo.
