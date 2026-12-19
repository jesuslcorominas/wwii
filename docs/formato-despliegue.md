# Despliegue, refuerzos y escenarios: modelo y formato JSON

Qué fichas pone cada nación al empezar la partida y en qué territorios, qué fichas recibe en cada
turno y qué refuerzos especiales ofrecen las reglas opcionales. El mismo documento describe el
escenario: qué turnos se juegan, en qué parte del mapa, con qué naciones, cómo están al empezar y qué
ciudades deciden la victoria. La campaña completa es un escenario sin ninguna de esas restricciones. El código está en
`core/src/commonMain/kotlin/com/jesuslcorominas/wwii/core/setup/` y los datos de la campaña de Europa
en [`data/setup/europe-1939.json`](../data/setup/europe-1939.json). El porqué de cada cifra está en
[Diseño de la tabla de refuerzos y del despliegue inicial](diseno-refuerzos.md), y las decisiones de
fondo en [0013. Despliegue y refuerzos como dato](decisiones/0013-despliegue-y-refuerzos-como-dato.md).

## Qué hace `core` y qué no

| `core/.../setup` | Fuera de este paquete |
|---|---|
| Modelo, validación contra el catálogo y `SetupJson.decode(texto, catálogo)` / `SetupJson.encode(setup)` | Leer el fichero (`ui`, tests JVM) |
| Validación cruzada con un mapa (`SetupMapValidator`) | Colocar el despliegue y los refuerzos en la partida y perder los que no caben (`core/.../reinforcement`, ver [Reglamento configurable](reglamento.md#despliegue-y-refuerzos-15)) |
| Especiales como datos con id estable | Qué especiales activa cada reglamento (`RulesConfig.specials`), evaluar sus condiciones y cambiar de bando (`core/.../reinforcement`) |

## Modelo

| Tipo | Qué es |
|---|---|
| `CounterCounts(land, naval, air)` | Cantidad de fichas de cada tipo |
| `Deployment(nation, territory, counts)` | Fichas de una nación en un territorio al empezar |
| `Reinforcement(turn, nation, counts)` | Fichas que recibe una nación al principio de un turno (`firstTurn` a `lastTurn`) |
| `SpecialReinforcement(id, name, effect)` | Regla opcional con un `SpecialId` estable |
| `CampaignCalendar(start, monthsPerTurn)` | Fechas de la campaña: el turno 1 empieza en el mes `start` (`YearMonth`) y cada turno dura `monthsPerTurn` meses. Opcional |
| `StartingStatus(side, atWar)` | Bando y estado de guerra con que empieza una nación cuando no es el de su catálogo |
| `GameSetup` | Todo lo anterior para un catálogo, con los turnos y los campos de escenario. Solo existe validado |

Efectos de los especiales (`SpecialEffect`):

| Efecto | Significado | ¿Añade fichas? |
|---|---|---|
| `DeferredEntry(nations)` | Cada nación de la lista no despliega: su despliegue entero llega como refuerzo en el turno indicado | No |
| `Volunteers(nation, side, turn, counts)` | `counts` se retiran del despliegue de la nación y llegan en `turn` luchando por `side`; la nación conserva su bando. Si la nación también se aplaza, el aplazamiento mueve lo que queda tras retirar los voluntarios | No |
| `KeyCityBonus(bonuses)` | Cada `CityBonus(condition, nation, counts)` da `counts` una sola vez, la primera vez que se cumple la condición | Sí |
| `JoinSide(nation, side, condition)` | La nación pasa a `side`, con lo que tenga, cuando se cumple la condición | No |

La única condición por ahora es `ControlsCity(side, cityId)`: el bando controla la ciudad con ese id
estable (un slug como `suez` o `gibraltar`, el id de la ciudad en el mapa).

Consultas de `GameSetup`: `deploymentOf(nación)`, `reinforcementsAt(turno)`,
`reinforcementsOf(nación)`, `deployedCountOf`, `reinforcementCountOf`, `baseTotalOf` (despliegue más
refuerzos base), `special(id)`, `turnCount` (turnos que se juegan, de `firstTurn` a `lastTurn`),
`isActive(nación)`, `inRegion(territorio)` y `startingSideOf(nación, catálogo)` (el bando de
`initialStatus` o, si no lo hay, el inicial del catálogo).

## Escenario

Campos de `GameSetup` que acotan la partida. Sin ellos (`null` o vacíos), el setup es la campaña
completa.

| Campo | Qué es | Sin él |
|---|---|---|
| `firstTurn`, `lastTurn` | Primer y último turno que se juegan tras el despliegue (turno 0). Se conserva la numeración de la campaña: un escenario del turno 7 al 10 usa el orden de turno, las entradas en guerra y el calendario de esos turnos | `firstTurn` = 1 |
| `region` | Territorios que forman la zona jugable: la tierra de esos territorios más los hexes de mar y de lago vecinos | El mapa entero |
| `activeNations` | Naciones que toman parte | Todas las del catálogo |
| `initialCityOwners` | Dueño de las ciudades que al empezar no son de la nación de su territorio | Cada ciudad es de la nación de su territorio |
| `initialStatus` | Bando y estado de guerra de las naciones que no empiezan como dice su catálogo | Bando inicial del catálogo |
| `victory` | Condiciones de ciudades del escenario (`HoldAll`, `HoldAtLeastAtEnd`). **Sustituyen** a las de ciudades del reglamento; la rendición, la aniquilación y la superioridad siguen igual | Las del reglamento |

El motor todavía no lee estos campos: el formato y la validación existen, y jugarlos es el paso
siguiente.

`calendar.periodOf(turno)` da los meses que cubre un turno de campaña (`TurnPeriod`, primer y último
mes, los dos incluidos). El turno 0, el despliegue, no tiene periodo. Europa 1939 empieza en septiembre
de 1939 con turnos de cuatro meses: el turno 1 va de septiembre a diciembre de 1939 y el 18, de mayo a
agosto de 1945.

## Formato JSON

```json
{
  "formatVersion": 2,
  "id": "europe-1939",
  "name": "Campaña de Europa 1939-1945",
  "catalog": "europe-1939",
  "lastTurn": 18,
  "calendar": { "startYear": 1939, "startMonth": 9, "monthsPerTurn": 4 },
  "deployment": [
    { "nation": "DEU", "territory": "DEU", "land": 12, "naval": 2, "air": 3 }
  ],
  "reinforcements": [
    { "turn": 2, "nation": "DEU", "land": 2 }
  ],
  "specials": [
    { "type": "deferred_entry", "id": "axis-minors-late-entry", "name": "…",
      "nations": [ { "nation": "BGR", "turn": 5 }, { "nation": "ROU", "turn": 6 } ] },
    { "type": "volunteers", "id": "spanish-volunteers", "name": "…",
      "nation": "ESP", "side": "axis", "turn": 7, "land": 1 },
    { "type": "key_city_bonus", "id": "key-cities", "name": "…",
      "bonuses": [ { "cityId": "suez", "side": "axis", "nation": "DEU", "land": 1 } ] },
    { "type": "join_side", "id": "spain-joins-axis", "name": "…",
      "nation": "ESP", "side": "axis",
      "condition": { "type": "controls_city", "side": "axis", "cityId": "gibraltar" } }
  ]
}
```

Un escenario añade sus campos, todos opcionales:

```json
{
  "formatVersion": 2,
  "firstTurn": 7, "lastTurn": 10,
  "region": ["DEU", "POL"],
  "nations": ["DEU", "POL", "SUN"],
  "cityOwners": { "<cityId>": "DEU" },
  "nationStatus": [ { "nation": "SUN", "side": "ussr", "atWar": true } ],
  "victory": [
    { "type": "hold_all", "cities": ["<cityId>"] },
    { "type": "hold_at_least_at_end", "cities": ["<cityId>", "<cityId>"], "minimum": 1 }
  ]
}
```

- `formatVersion`: la actual es la 2, y `encode` siempre la escribe. La 1 se sigue leyendo: es la
  misma campaña con `turns` en lugar de `lastTurn` y sin campos de escenario (con alguno se rechaza
  como mal formada). Cualquier otra versión se rechaza.
- `firstTurn` vale 1 si se omite, y `encode` no lo escribe en ese caso; tampoco escribe los campos
  de escenario vacíos.
- `victory` usa la misma forma que las condiciones de ciudades del reglamento.
- `catalog`: id del catálogo para el que están escritos los datos. Tiene que coincidir con el que se
  pasa a `decode`.
- `calendar` es opcional; sin él, los turnos no tienen fecha. `startMonth` va de 1 a 12 y
  `monthsPerTurn` es al menos 1; si no, el documento se rechaza como mal formado.
- `land`, `naval` y `air` valen 0 si se omiten, y `encode` no escribe los ceros.
- Los especiales y las condiciones llevan su tipo en la clave `type`.
- Bandos en minúsculas: `axis`, `western_allies`, `ussr`, `neutral`.
- Las claves desconocidas se rechazan.

## Validación contra el catálogo

`GameSetup.build` y `SetupJson.decode` devuelven todos los problemas a la vez en
`InvalidSetupException.issues` (`SetupIssue`):

| Problema | Cuándo |
|---|---|
| `UnsupportedFormatVersion`, `MalformedDocument` | Versión no soportada, JSON mal formado, clave o tipo desconocido (también una clave de escenario en la versión 1), id de nación, territorio, especial o ciudad en blanco, condición de victoria sin ciudades, con ciudades repetidas o con un mínimo fuera de rango |
| `CatalogMismatch` | `catalog` no es el id del catálogo recibido |
| `InvalidTurnRange`, `TurnOutOfRange` | `firstTurn` menor que 1 o `lastTurn` antes que `firstTurn`, o turno de un refuerzo o especial fuera de `firstTurn..lastTurn` |
| `UnknownNation` | Nación que no está en el catálogo (también en `nations`, `nationStatus` y como dueña en `cityOwners`) |
| `EmptyActiveNations`, `DuplicateActiveNation` | `nations` vacía o con una nación repetida |
| `InactiveNation` | Con `nations`, un despliegue, refuerzo, especial, `nationStatus` o dueño de `cityOwners` de una nación que no está en la lista |
| `DuplicateNationStatus` | `nationStatus` da dos veces el estado de una nación |
| `NeutralAtWar` | Una nación empieza neutral y en guerra |
| `InvalidCounts` | Cantidad negativa o entrada vacía |
| `DuplicateDeployment`, `DuplicateReinforcement`, `DuplicateSpecial` | Misma nación y territorio, mismo turno y nación, o mismo id dos veces |
| `NotDeployable` | Despliegue de una nación de entrada tardía o fuera del mapa |
| `NeutralReinforcement` | Refuerzo base para una nación neutral |
| `ExceedsCatalog` | Despliegue + refuerzos + todas las bonificaciones superan las fichas del catálogo de un tipo |
| `EmptySpecial` | Aplazamiento sin naciones o bonificación sin ciudades |
| `DeferredWithoutDeployment` | Se aplaza una nación que no despliega nada |
| `DuplicateDeferral` | Una nación se aplaza más de una vez, en un mismo especial o en varios |
| `WithheldExceedsDeployment` | Todos los voluntarios de una nación juntos retiran más fichas de las que despliega (la suma no se desborda con cantidades enormes) |
| `InvalidSide` | Voluntarios o cambio de bando hacia `neutral` o hacia el bando con que empieza la nación; cambio de bando con una condición de otro bando; bonificación para una nación neutral o que no es del bando de la condición. El bando es el inicial del escenario (`nationStatus`) o, si no lo da, el del catálogo |

## Validación contra el mapa

`SetupMapValidator.validate(setup, catálogo, mapa)` devuelve una lista de `SetupMapIssue`:

| Problema | Cuándo |
|---|---|
| `UnknownTerritory` | El territorio del despliegue no está en el mapa |
| `TerritoryOfAnotherSide` | El territorio es de una nación de otro bando inicial, o de otro neutral, salvo que `cityOwners` dé todas sus ciudades a naciones del bando de quien despliega. Los bandos son los iniciales del escenario |
| `NoCoast` | Hay fichas navales y el territorio no tiene costa |
| `NoAirport` | Hay fichas aéreas y el territorio no tiene aeropuerto ni ciudad |
| `UnknownCity` | Un especial, `cityOwners` o `victory` cita un id de ciudad que el mapa no tiene; el problema dice cuál de ellos |
| `UnknownRegionTerritory`, `DuplicateRegionTerritory` | Un territorio de `region` no está en el mapa o se repite |
| `DeploymentOutsideRegion` | Con `region`, un despliegue en un territorio que no está en ella |
| `CityOutsideRegion` | Con `region`, una ciudad de un especial, de `cityOwners` o de `victory` que queda fuera |

Desplegar en territorio de un aliado del mismo bando es válido (por ejemplo, tropas británicas en
Francia en 1939).

Las ciudades de los especiales, de `cityOwners` y de `victory` se buscan por su `City.id` en el mapa
(`HexMap.cityHex`).
