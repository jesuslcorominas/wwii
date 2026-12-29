# Formato de los nombres por idioma

Los datos del juego llevan sus nombres en español. Cada fichero de `data/names/` los da en otro idioma y se llama
como su código (`data/names/en.json`). Lo lee `ui` (`DataNames`); el motor no lo conoce, y no forma parte del
formato de los mapas, catálogos, setups ni reglamentos, ni del de las partidas guardadas, que solo llevan ids. El
porqué está en la [ADR 0050](decisiones/0050-nombres-de-los-datos-por-idioma.md).

```json
{
  "formatVersion": 1,
  "catalogs": {
    "europe-1939": { "name": "Europe and North Africa, 1939", "nations": { "DEU": "Germany" } }
  },
  "maps": {
    "europe-1939": {
      "name": "Europe and North Africa, 1939",
      "territories": { "FRA-MAR": "French Morocco" },
      "cities": { "warsaw": "Warsaw" }
    }
  },
  "setups": {
    "francia-1940": { "name": "France 1940", "description": "May 1940. After months of calm…" }
  },
  "rulesets": { "europe-1939-classic": "Classic" }
}
```

| Clave | Qué es |
|---|---|
| `formatVersion` | 1 |
| `catalogs.<id>` | Un catálogo: `name` y `nations`, por id de nación |
| `maps.<id>` | Un mapa: `name`, `territories` y `cities`, por id de territorio y de ciudad |
| `setups.<id>` | Una campaña o un escenario: `name`, `description` y `specials`, por id de refuerzo especial |
| `rulesets.<id>` | Nombre de un reglamento |

Todo es opcional menos `formatVersion`: lo que falta usa el nombre de los datos, y un idioma sin fichero los usa
todos. Una clave desconocida, otra versión o un nombre en blanco hacen que el fichero no valga: el error se
registra y ese idioma se queda con los nombres de los datos.

## Al escribir uno

- El nombre habitual de la época en ese idioma (`Leningrad`, `Danzig`, `Salonika`). Si no tiene uno propio, el
  local, con sus signos (`Łódź`, `Tromsø`).
- Una nación y su territorio, si se llaman igual en los datos, se llaman igual en cada idioma.
- Las ciudades se llaman como en las noticias de [`data/endings/`](formato-finales.md).
- Las descripciones dicen lo mismo que las de los datos, sin añadir hechos.
- Van todos los ids, también los de nombres que no cambian: así se sabe que están revisados.

Un nombre nuevo en los datos necesita el suyo en cada fichero: `DataNamesTest` falla si falta un id, si sobra o si
está repetido. `EnglishNamesScenesTest` comprueba en las pantallas que no queda ningún nombre en español y que
ningún texto se corta ni se parte.

Un idioma nuevo es otro fichero, sin tocar el código que carga los nombres. Para que la app lo ofrezca hacen falta
además sus textos y su opción en Ajustes.
