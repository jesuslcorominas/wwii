# 0045. Identidad del juego y criterio de propiedad intelectual

- **Estado:** Aceptada
- **Fecha:** 2026-12-22

## Contexto

Para publicar en tiendas hacen falta un nombre definitivo y la seguridad de que todo lo que se
distribuye es propio o tiene licencia. El repositorio ya declara todos los derechos reservados
([0008](0008-repo-publico-todos-los-derechos-reservados.md)) y el mapa se genera desde geografía de
dominio público ([0012](0012-mapa-generado-desde-geografia-publica.md)). Faltaban tres cosas: el
nombre, un criterio general de qué material es propio y cómo se lleva el inventario de licencias.

`wwii` es un nombre de trabajo: genérico, imposible de registrar y atado a una sola guerra, cuando el
motor no lo está y puede servir para otros conflictos.

## Decisión

### Nombre y marca

- El juego se llama **«Mesa de Mando: WWII»**.
- **«Mesa de Mando»** es la marca paraguas: es la parte distintiva y no nombra ninguna guerra.
  **«WWII»** es un subtítulo descriptivo que identifica el conflicto. Otros juegos con el mismo motor
  serían «Mesa de Mando: <conflicto>».
- Si se registra marca, se registra «MESA DE MANDO» (clases 9, 28 y 41), que cubre todos los
  subtítulos. La marca no se acorta a «Mando»: existen marcas registradas con esa palabra.
- El título cabe en el límite de 30 caracteres de Google Play y App Store.

### Una app por conflicto e identificadores

Cada conflicto es una app propia, con su ficha en las tiendas. Los identificadores siguen el patrón
`mesademando.<conflicto>`:

| Plataforma | Identificador |
|---|---|
| Android (`applicationId`) | `com.jesuslcorominas.mesademando.wwii` |
| Escritorio (`packageName` del instalador) | `MesaDeMando-WWII` |
| iOS (bundle id) | `com.jesuslcorominas.mesademando.wwii` |

El renombrado del repositorio, del proyecto Gradle, de los paquetes de Kotlin, de los identificadores
y de los textos visibles (`app_name`, título de la ventana y de la página web) va en una PR propia,
cuando no haya otras PRs abiertas que choquen con él.

### Comprobación del nombre

Hecha el 2026-12-22 con fuentes públicas, sin valor de dictamen jurídico:

- Tiendas y buscador: ningún juego ni app con ese nombre, ni con el subtítulo ni sin él.
- Dominios: `mesademando.com`, `.net` y `.game` libres, y también las variantes con `wwii`. Los `.app`,
  sin resolución DNS (probablemente libres).
- Marca de la UE (EUIPO eSearch): sin coincidencias para «mesa de mando», «mesademando» ni «mesa de
  mando wwii».

### Criterio de material propio

- Las mecánicas de juego son ideas y se pueden usar. La expresión de otros no: textos, gráficos,
  tableros, fichas, tablas o selecciones de juegos publicados.
- El material propio se diseña desde la historia y las mecánicas, no desde el material de referencia
  consultado, que no se versiona, no se cita en el repositorio y no se transcribe.
- Toda selección o tabla de datos (ciudades, cifras, calendario) lleva su criterio documentado.
- La geografía sale solo de fuentes de dominio público o con licencia compatible con la distribución.
- La clasificación bloque a bloque está en la
  [auditoría de propiedad intelectual](../auditoria-propiedad-intelectual.md).

### Inventario de licencias

- [Créditos y licencias de terceros](../creditos-y-licencias.md) lista lo que se distribuye, su
  licencia y lo que exige. Se actualiza en la misma PR que añade o sube una dependencia de runtime.
- Una dependencia copyleft o sin licencia no entra sin un ADR que lo decida.
- La app muestra los créditos que exigen las licencias en Ajustes › Créditos y licencias.

### Pendientes antes de publicar

1. Repetir a mano la búsqueda de marcas del nombre en TMview, con las oficinas nacionales (OEPM
   incluida), y en la USPTO. Esas dos bases no se pudieron consultar de forma fiable en la comprobación
   inicial.
2. Fijar el `applicationId` antes de la primera subida a Google Play: después no se puede cambiar.

### Opción abierta

El rótulo del lanzador se corta hacia los 12 caracteres y «Mesa de Mando» tiene 13. En la PR de
renombrado se decide entre probar «Mesa de Mando» en dispositivos reales o usar un rótulo corto propio.

## Alternativas consideradas

- **Mantener `wwii`:** genérico, no registrable y atado a una guerra.
- **Otros candidatos** («Hexfront», «Altomando», «Hexmarch», «Iron Meridian»): todos sin marcas en la
  UE, pero con el `.com` ocupado, y «Hexfront» es temáticamente cercano a un wargame publicado.
- **«Mesa de Mando» sin subtítulo:** deja sin nombre propio cada conflicto cuando haya más de uno.
- **Una sola app con el contenido de cada conflicto dentro** (`com.jesuslcorominas.mesademando`):
  una sola ficha en las tiendas, pero mezcla públicos, tamaños de descarga y calendarios de
  publicación distintos.

## Consecuencias

- El producto tiene nombre y el motor sigue sin atarse a un conflicto.
- La PR de renombrado tiene fijados los identificadores y no tiene que decidir nada más que el rótulo
  del lanzador.
- Cada dependencia nueva de runtime obliga a revisar su licencia y a actualizar el inventario.
- Hasta que la app muestre las licencias de las bibliotecas
  ([#133](https://github.com/jesuslcorominas/wwii/issues/133)) y la selección de ciudades objetivo
  tenga su criterio ([#132](https://github.com/jesuslcorominas/wwii/issues/132)), no se publica en
  tiendas.
