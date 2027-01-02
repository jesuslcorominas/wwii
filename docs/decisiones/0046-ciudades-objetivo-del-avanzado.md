# 0046. Ciudades objetivo del Avanzado con criterio propio documentado

- **Estado:** Aceptada
- **Fecha:** 2026-12-25

## Contexto

En el Avanzado, dos listas de ciudades deciden la victoria: las clave, que la dan de inmediato, y las
objetivo, que cuentan al acabar la campaña. Hacía falta un criterio escrito que explique cada ciudad y permita
cambiarlas. Las metas dependen de la lista, así que se fijan juntas.

## Decisión

- Las ciudades se eligen con el criterio de
  [Diseño de las ciudades objetivo](../diseno-ciudades-objetivo.md): solo naciones en guerra, dos pesos como
  mínimo, reparto por frentes, una por nación menor y ninguna vecina de otra.
- Son 33 ciudades objetivo y 8 clave, cuatro de cada coalición.
- Al acabar, el Eje gana con 12 y los Occidentales con la URSS, con 23: una más de las que cada coalición tiene
  al empezar.
- Estas cifras sustituyen a las del Avanzado en la
  [ADR 0043](0043-victoria-por-coalicion-y-medicion-con-matriz-de-ia.md) (metas de 20 y 11 sobre 36). El resto
  de esa decisión sigue vigente: metas por coalición, victoria del Clásico y medición con la matriz de IA.

## Alternativas consideradas

- **Incluir ciudades de neutrales:** premia invadir a quien está fuera de la guerra.
- **Elegir solo capitales:** deja fuera el petróleo, el acero y los puertos, y repite el criterio del Clásico.
- **Una meta igual para las dos coaliciones:** empiezan con 11 y 22 ciudades; no sería la misma exigencia.

## Consecuencias

- Las dos coaliciones no pueden cumplir su meta a la vez: suman 35 y hay 33 ciudades.
- Repetir el reparto inicial da tablas.
- Cambiar una ciudad obliga a volver a medir la campaña.
- El motor, la IA y el formato no cambian. Las partidas guardadas conservan las listas con las que empezaron.
