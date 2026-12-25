# Diseño de las ciudades objetivo del Avanzado

Este documento explica qué ciudades deciden la victoria en el reglamento Avanzado de Europa 1939, por qué
cada una y de dónde salen las metas, para poder cambiarlas sin perder el criterio. Es una selección propia,
pensada desde la historia y ajustada con partidas de prueba. Los datos están en `cityVictory`, en
[`data/rulesets/europe-1939-advanced.json`](../data/rulesets/europe-1939-advanced.json); la regla, en el
[Reglamento](reglamento.md); las cifras de equilibrio, en
[Equilibrio de la campaña](equilibrio-campana.md).

Hay dos listas sobre las mismas ciudades:

- **Ciudades objetivo (33):** al acabar la campaña, cada coalición gana si controla las de su meta.
- **Ciudades clave (8):** la coalición que las controla todas al final de cualquier turno gana de inmediato.

## Criterio

1. **Solo ciudades de naciones en guerra o de sus posesiones.** Ganar no debe exigir invadir a un neutral.
2. **Al menos dos de cuatro pesos:**
   - **Político (P):** capital o centro de gobierno de un país o de una colonia.
   - **Industrial (I):** armamento, acero, carbón, petróleo o mineral.
   - **Logístico (L):** gran puerto, nudo ferroviario o paso obligado.
   - **Simbólico o estratégico (S):** su pérdida cambia un frente o la moral de un bando.

   Es una condición necesaria, no suficiente: hay más ciudades que la cumplen que plazas.
3. **Reparto por frentes.** Todos los frentes cuentan y ninguno basta para ganar: Oeste 5, Norte 3,
   Mediterráneo y África 6, Reich e Italia 6, Danubio y Balcanes 4, Este 9. El Este pesa más porque es donde
   combaten más fichas.
4. **Una ciudad como mucho por nación menor.** Un país pequeño no vale más que un frente.
5. **Ninguna vecina de otra.** Entre dos objetivos hay al menos un hex: una misma operación no da dos.
6. **Desempate.** Si un frente tiene más candidatas que plazas, entra la que aporta una zona o una función
   que aún no está.

El test `Europe1939RulesetsTest` comprueba las reglas que se pueden leer de los datos: la 1, la 4, la 5 y las
metas.

## Ciudades objetivo

«Empieza» es la coalición que la tiene al comenzar la campaña: 22 los Aliados (los Occidentales con la URSS) y
11 el Eje.

| Frente | Ciudad | Id | Empieza | Pesos | Por qué |
|---|---|---|---|---|---|
| Oeste | Londres | `london` | Aliados | P I L S | Capital y centro del esfuerzo de guerra británico |
| Oeste | Liverpool | `liverpool` | Aliados | I L | Puerto de llegada de los convoyes del Atlántico |
| Oeste | París | `paris` | Aliados | P I L S | Capital y nudo ferroviario de Francia |
| Oeste | Marsella | `marseille` | Aliados | I L | El gran puerto francés del Mediterráneo |
| Oeste | Amberes | `antwerp` | Aliados | I L | Puerto que abastece cualquier ejército en el noroeste |
| Norte | Narvik | `narvik` | Aliados | I L | Salida al mar del mineral de hierro sueco |
| Norte | Murmansk | `murmansk` | Aliados | L S | Puerto ártico sin hielo, final de la ruta de los convoyes |
| Norte | Helsinki | `helsinki` | Eje | P L | Capital finlandesa y puerto del golfo de Finlandia |
| Mediterráneo y África | Gibraltar | `gibraltar` | Aliados | L S | Llave occidental del Mediterráneo |
| Mediterráneo y África | La Valeta | `valletta` | Aliados | L S | Base entre Italia y Libia |
| Mediterráneo y África | Suez | `suez` | Aliados | L S | El canal y la ruta a Oriente |
| Mediterráneo y África | Argel | `algiers` | Aliados | P L | Centro político y puerto del África francesa |
| Mediterráneo y África | Tobruk | `tobruk` | Eje | L S | Puerto avanzado de Cirenaica |
| Mediterráneo y África | Trípoli | `tripoli` | Eje | P L | Capital y puerto principal de Libia |
| Reich e Italia | Berlín | `berlin` | Eje | P I L S | Capital del Reich y centro de su red ferroviaria |
| Reich e Italia | Hamburgo | `hamburg` | Eje | I L | Astilleros y mayor puerto alemán |
| Reich e Italia | Essen | `essen` | Eje | I S | Acero y carbón del Ruhr |
| Reich e Italia | Viena | `vienna` | Eje | I L | Industria de guerra austriaca y puerta del Danubio |
| Reich e Italia | Milán | `milan` | Eje | I L | Industria y ferrocarriles del norte de Italia |
| Reich e Italia | Roma | `rome` | Eje | P S | Capital italiana |
| Danubio y Balcanes | Ploiești | `ploiesti` | Eje | I S | El petróleo del Eje |
| Danubio y Balcanes | Budapest | `budapest` | Eje | P I | Capital e industria de Hungría |
| Danubio y Balcanes | Belgrado | `belgrade` | Aliados | P L | Capital y nudo de comunicaciones de los Balcanes |
| Danubio y Balcanes | Atenas | `athens` | Aliados | P L | Capital griega y puerto del Egeo |
| Este | Varsovia | `warsaw` | Aliados | P L | Capital polaca y nudo del camino al este |
| Este | Leningrado | `leningrad` | Aliados | I S | Industria de guerra y salida al Báltico |
| Este | Moscú | `moscow` | Aliados | P I L S | Capital y centro de los ferrocarriles soviéticos |
| Este | Kiev | `kiev` | Aliados | P I | Capital de Ucrania |
| Este | Smolensk | `smolensk` | Aliados | L S | La puerta de Moscú |
| Este | Stalino | `stalino` | Aliados | I L | Carbón y acero del Donbás |
| Este | Stalingrado | `stalingrad` | Aliados | I L | Industria pesada y tráfico del Volga |
| Este | Sebastopol | `sevastopol` | Aliados | L S | Base del mar Negro |
| Este | Grozni | `grozny` | Aliados | I S | El petróleo del Cáucaso |

## Ciudades clave

Cuatro de cada coalición: dos centros políticos y dos arterias sin las que no puede sostener la guerra. Quien
las tiene todas ha roto al rival.

| Coalición que empieza con ellas | Centros políticos | Arterias |
|---|---|---|
| Eje | Berlín y Roma | Essen (acero) y Ploiești (petróleo) |
| Aliados | Londres y Moscú | Suez (ruta a Oriente) y Grozni (petróleo) |

París no es clave: su caída en 1940 no acabó la guerra. Cuenta como objetivo.

## Candidatas que quedan fuera

Todas tienen dos pesos o más; lo que las deja fuera es otra regla.

| Ciudad | Por qué no entra |
|---|---|
| Bucarest | Rumanía ya aporta Ploiești, que además es su vecina (reglas 4 y 5) |
| Róterdam | Vecina de Amberes y de Essen (regla 5) |
| Birmingham | Vecina de Londres y de Liverpool (regla 5) |
| Estambul | Es de una nación neutral (regla 1) |
| Járkov y Rostov | El Este tiene sus plazas ocupadas y Stalino ya representa la industria del sur (reglas 3 y 6) |
| Minsk | El Este tiene sus plazas ocupadas y Smolensk ya representa el camino de Moscú (reglas 3 y 6) |
| Odesa | El Este tiene sus plazas ocupadas y Sebastopol ya representa el mar Negro (reglas 3 y 6) |
| Oslo | Noruega ya aporta Narvik, que añade el mineral de hierro (reglas 4 y 6) |
| Copenhague | El Norte tiene sus plazas ocupadas por el hierro, los convoyes y el golfo de Finlandia (reglas 3 y 6) |
| Sofía | Danubio y Balcanes tiene sus plazas ocupadas y Belgrado ya representa el centro de los Balcanes (reglas 3 y 6) |
| Nápoles, Praga, El Cairo y Alejandría | Sus frentes tienen las plazas ocupadas y Roma, Viena y Suez ya cubren su zona (reglas 3 y 6) |

## Metas al acabar la campaña

| Coalición | Empieza con | Meta |
|---|---|---|
| Eje | 11 | 12 |
| Occidentales con la URSS | 22 | 23 |

- **Una más que al empezar.** Para ganar hay que avanzar. Si al final cada coalición tiene tantas como al
  principio, la campaña acaba en tablas.
- **No pueden cumplirse a la vez.** Las dos metas suman 35 y solo hay 33 ciudades.
- **Medidas.** Con 300 semillas y tres combinaciones de niveles de IA, cumplen todos los
  [criterios de equilibrio](equilibrio-campana.md). Con esta lista solo los cumple otra pareja, 11 y 22, que
  da el mismo reparto. Se eligen 12 y 23 porque con 11 y 22 las dos coaliciones empiezan con su meta
  cumplida y el reparto inicial sería una victoria simultánea, que acaba en empate. Cambiar una ciudad obliga
  a volver a medir.
