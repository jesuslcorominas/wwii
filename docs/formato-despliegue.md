# Despliegue y refuerzos: modelo y formato JSON

Qué fichas pone cada nación al empezar la partida y en qué territorios, qué fichas recibe en cada
turno y qué refuerzos especiales ofrecen las reglas opcionales. El código está en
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
| `Reinforcement(turn, nation, counts)` | Fichas que recibe una nación al principio de un turno (1 a `turns`) |
| `SpecialReinforcement(id, name, effect)` | Regla opcional con un `SpecialId` estable |
| `CampaignCalendar(start, monthsPerTurn)` | Fechas de la campaña: el turno 1 empieza en el mes `start` (`YearMonth`) y cada turno dura `monthsPerTurn` meses. Opcional |
| `GameSetup` | Todo lo anterior para un catálogo y un número de turnos. Solo existe validado |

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
refuerzos base) y `special(id)`.

`calendar.periodOf(turno)` da los meses que cubre un turno de campaña (`TurnPeriod`, primer y último
mes, los dos incluidos). El turno 0, el despliegue, no tiene periodo. Europa 1939 empieza en septiembre
de 1939 con turnos de cuatro meses: el turno 1 va de septiembre a diciembre de 1939 y el 18, de mayo a
agosto de 1945.

## Formato JSON

```json
{
  "formatVersion": 1,
  "id": "europe-1939",
  "name": "Campaña de Europa 1939-1945",
  "catalog": "europe-1939",
  "turns": 18,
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

- `formatVersion`: hoy solo existe la 1. Cualquier otra se rechaza.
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
| `UnsupportedFormatVersion`, `MalformedDocument` | Versión no soportada, JSON mal formado, clave o tipo desconocido, id de nación, territorio, especial o ciudad en blanco |
| `CatalogMismatch` | `catalog` no es el id del catálogo recibido |
| `NonPositiveTurns`, `TurnOutOfRange` | Campaña sin turnos, o turno fuera de `1..turns` |
| `UnknownNation` | Nación que no está en el catálogo |
| `InvalidCounts` | Cantidad negativa o entrada vacía |
| `DuplicateDeployment`, `DuplicateReinforcement`, `DuplicateSpecial` | Misma nación y territorio, mismo turno y nación, o mismo id dos veces |
| `NotDeployable` | Despliegue de una nación de entrada tardía o fuera del mapa |
| `NeutralReinforcement` | Refuerzo base para una nación neutral |
| `ExceedsCatalog` | Despliegue + refuerzos + todas las bonificaciones superan las fichas del catálogo de un tipo |
| `EmptySpecial` | Aplazamiento sin naciones o bonificación sin ciudades |
| `DeferredWithoutDeployment` | Se aplaza una nación que no despliega nada |
| `DuplicateDeferral` | Una nación se aplaza más de una vez, en un mismo especial o en varios |
| `WithheldExceedsDeployment` | Todos los voluntarios de una nación juntos retiran más fichas de las que despliega (la suma no se desborda con cantidades enormes) |
| `InvalidSide` | Voluntarios o cambio de bando hacia `neutral` o hacia el bando que ya tiene la nación; cambio de bando con una condición de otro bando; bonificación para una nación neutral o que no es del bando de la condición |

## Validación contra el mapa

`SetupMapValidator.validate(setup, catálogo, mapa)` devuelve una lista de `SetupMapIssue`:

| Problema | Cuándo |
|---|---|
| `UnknownTerritory` | El territorio del despliegue no está en el mapa |
| `TerritoryOfAnotherSide` | El territorio es de una nación de otro bando inicial, o de otro neutral |
| `NoCoast` | Hay fichas navales y el territorio no tiene costa |
| `NoAirport` | Hay fichas aéreas y el territorio no tiene aeropuerto ni ciudad |
| `UnknownCity` | Un refuerzo especial cita un id de ciudad que el mapa no tiene |

Desplegar en territorio de un aliado del mismo bando es válido (por ejemplo, tropas británicas en
Francia en 1939).

Las ciudades de los especiales se buscan por su `City.id` en el mapa (`HexMap.cityHex`).
