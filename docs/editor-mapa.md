# Editor del mapa

Herramienta interna de escritorio para crear y editar el mapa sin escribir JSON a mano. Superpone la
rejilla hexagonal sobre una imagen de referencia y permite pintar el modelo de
[Mapa: modelo y formato JSON](formato-mapa.md). No se distribuye: vive en el módulo `mapeditor` y solo
depende de `core`.

```bash
./gradlew :mapeditor:run
./gradlew :mapeditor:run --args="<ruta al mapa>.json"
```

La ruta puede ser relativa a la raíz del repo, por ejemplo `data/maps/europe-1939.json`.

> **El generador es la fuente del mapa.** `data/maps/europe-1939.json` lo escribe `tools/mapgen`
> ([0012](decisiones/0012-mapa-generado-desde-geografia-publica.md), que sustituye en parte a
> [0010](decisiones/0010-borradores-de-mapa-para-el-editor.md)). El editor sirve para revisar el
> mapa, ver los problemas del validador y probar cambios. Un retoque dura si se exporta al fichero de
> retoques del generador (ver [Exportar retoques](#exportar-retoques)).

## Imagen de referencia

**Archivo › Cargar imagen de referencia** abre una imagen PNG o JPG desde cualquier ruta local. La
imagen no se copia ni se versiona: el editor solo guarda su ruta en el fichero de calibración. No
metas en el repo imágenes ni material de terceros.

## Calibrar la rejilla

La rejilla es pointy-top, igual que la del generador, y se mide en píxeles de la imagen:

| Campo | Qué es |
|---|---|
| Origen X, Y | Centro del hex `(0, 0)` |
| Ancho | Distancia entre los centros de dos hexes vecinos de la misma fila (de lado plano a lado plano) |
| Alto | De punta a punta del hex |

Los campos se aplican al pulsar Enter o al salir de ellos, y el tamaño mínimo es de 4 píxeles. Un hex
regular tiene `alto = ancho × 2 / √3`. Ancho y alto van por separado porque un escaneo puede
estar algo estirado; con **Mantener proporción** cambian juntos. La herramienta **Mover rejilla**
arrastra el origen sobre la imagen. El punto dorado marca el centro del hex `(0, 0)`.

Para calibrar, haz coincidir primero un hex de una esquina, ajusta el ancho hasta que la fila encaje
a lo largo de toda la imagen, y luego el alto con las filas.

Las opacidades de la imagen y de los datos ayudan a ver el original debajo de lo pintado.

La calibración se guarda junto al mapa en `<mapa>.editor.json` (por ejemplo, `europa.json` →
`europa.editor.json`). Contiene rutas locales, así que git la ignora. Ver
[0010](decisiones/0010-borradores-de-mapa-para-el-editor.md).

## Navegar

- Rueda del ratón: zoom sobre el cursor.
- Botón derecho o central y arrastrar: desplazar.
- **Vista › Encajar**: la imagen entera en la ventana.

La rejilla solo se dibuja en la parte visible y cuando los hexes miden al menos 8 píxeles en pantalla;
con menos zoom solo se ven los hexes pintados.

Al alejarse, el mapa se simplifica según lo que mide un hex en pantalla (en dp, así que se ve igual
en cualquier densidad de pantalla):

| Hex en pantalla | Nombres | Símbolos |
|---|---|---|
| 60 dp o más | Todas las ciudades | Todos |
| 30-60 dp | Capitales de nación y de territorio | Todos |
| 15-30 dp | Capitales de nación | Todos |
| 7-15 dp | Ninguno | Todos |
| Menos de 7 dp | Ninguno | Solo capitales, ríos y estrechos |

Un nombre que taparía a otro más importante no se dibuja: primero las capitales de nación, luego las
de territorio y luego el resto. Los nombres crecen con el zoom (el 40 % del ancho del hex en dp),
entre 13 y 30 sp; los de las capitales van en negrita y todos llevan un halo claro para leerse sobre
ríos, fronteras y colores. La rejilla se atenúa al alejarse (se ve entera con hexes de 30 dp o más)
para no tapar el resto.

El panel lateral ocupa todo el alto de la ventana; la línea de estado va solo bajo el mapa.

## Pintar

Elige una herramienta en el panel lateral y haz clic o arrastra sobre los hexes (un arrastre rápido
pinta también los hexes intermedios). Cada trazo, cada estrecho, cada ciudad y cada cambio de id o
nombre se deshace de una vez (**Edición › Deshacer** y **Rehacer**).

| Herramienta | Efecto |
|---|---|
| Tierra, Mar, Lago | Pone el hex en el tablero con ese terreno. Al pasar a mar o lago pierde territorio, ciudad, montaña, aeropuerto y los ríos de sus lados |
| Quitar hex | Lo saca del tablero (con sus ríos) |
| Territorio | El hex pasa a ser tierra del territorio elegido en el panel |
| Montaña, Aeropuerto | Pone o quita el rasgo en hexes de tierra |
| Ciudad | Abre un diálogo para el nombre, el id y el tipo (ciudad, capital de territorio o de nación), o para quitarla. El id se propone a partir del nombre (`Brest-Litovsk` → `brest-litovsk`) hasta que se edita a mano, y no puede repetirse |
| Río | Pone o quita el río en el lado más cercano al cursor |
| Estrecho | Clic en un hex de mar y después en sus dos orillas. Clic en un estrecho existente lo quita |
| Mover rejilla | Arrastra el origen de la rejilla |
| Inspeccionar | No cambia nada; el panel muestra el hex bajo el cursor |

Los **territorios** se crean, editan y borran en su panel: id, nación (por ejemplo `FR`), nombre,
tipo (país, colonia o posesión) y si es discontiguo. El color de cada territorio sale de su nación
(las colonias y posesiones, más pálidas). Es solo una ayuda para editar: el juego colorea por bando.
Cambiar el id de un territorio mueve sus hexes; borrarlo los deja como tierra sin territorio.

Las operaciones solo arreglan lo que les toca. Si algo deja de cuadrar (un estrecho cuya orilla pasa
a ser mar, por ejemplo), lo señala el validador.

## Problemas del validador

El panel **Problemas del validador** lista todos los `MapIssue` del mapa y se recalcula con cada
cambio. Los hexes afectados se marcan en rojo; al hacer clic en un problema, la vista se centra en sus
hexes y los resalta.

## Abrir y guardar

- **Abrir** lee el JSON del formato del mapa. Un mapa que rompe las reglas se abre y muestra sus
  problemas; un fichero que no es un mapa (JSON roto, `formatVersion` desconocida, claves mal
  escritas) se rechaza con el motivo en la barra de estado.
- **Guardar** escribe el JSON con `MapJson` (con sangría y con su `formatVersion`) y el fichero de
  calibración. Un mapa con problemas también se guarda, con un aviso: la digitalización se hace en
  varias sesiones.
- Abrir y guardar sin tocar nada deja el fichero igual si ya estaba escrito por el editor (con
  sangría y sin valores por defecto explícitos). Un JSON escrito a mano o compacto se reescribe con ese
  formato, con los mismos datos. El editor conserva el orden de hexes, territorios y ríos, y añade al
  final lo nuevo, así que los diffs solo muestran lo que se ha cambiado.
- Cada fichero se escribe primero en un temporal del mismo directorio, que luego sustituye al
  original con un movimiento atómico. Si el guardado falla a medias (sin permisos, disco lleno), el
  fichero que había sigue intacto. Si el sistema de ficheros no admite el movimiento atómico, el
  editor hace un movimiento normal: el original tampoco se trunca antes de tener el nuevo completo,
  pero sin la garantía de que nadie lea un estado intermedio.
- Si el mapa no se puede leer o guardar, el motivo sale en la barra de estado y los cambios siguen en
  el editor. Si se guarda el mapa pero no la calibración, el aviso lo dice y el mapa sigue con cambios
  sin guardar: guardar otra vez reintenta los dos.
- La calibración tiene que estar en un rango razonable de píxeles de la imagen: el ancho y el alto del
  hex, entre 4 y 10 000 (el fichero de calibración admite desde 1), y el origen, entre −1 000 000 y
  1 000 000. Un valor fuera de rango (`Infinity`, `1e306` o un ancho que con «Mantener proporción»
  saca el alto del rango) se ignora y el campo vuelve al valor que tenía. Un fichero de calibración
  con valores fuera de rango se ignora al abrir, con un aviso, y el mapa se abre con la calibración
  por defecto.
- Si hay cambios sin guardar, el editor pregunta antes de cerrar, abrir otro mapa o empezar uno nuevo,
  también a mitad de un trazo.

## Exportar retoques

**Archivo › Exportar retoques…** escribe las diferencias entre el mapa tal como se abrió y el borrador
en un fichero de retoques, que `tools/mapgen` aplica al final de la generación (formato en el
[README de mapgen](../tools/mapgen/README.md#retoques), flujo en
[mapa-europa-1939.md](mapa-europa-1939.md#retoques)). El nombre propuesto es `<id del mapa>.retouches.json`.

- Si el fichero ya existe, sus retoques se componen con los nuevos: el resultado lleva del mapa sin
  retocar al borrador. Tras exportar, la base pasa a ser el borrador exportado, así que exportar dos
  veces seguidas deja el fichero igual. En una sesión se exporta a un solo fichero.
- No exporta nada, y dice por qué, si cambian la lista de territorios, el id o el nombre del mapa, si
  queda tierra sin territorio, o si el fichero elegido no se puede leer o es de otro mapa. La marca
  `discontiguous` no cuenta: la calcula el generador.
- Un mapa nuevo no tiene base y no exporta.
- Guardar no cambia la base. Si al guardar hay cambios sin exportar, la barra de estado lo avisa: en otra
  sesión esos cambios ya formarían parte de la base y no saldrían en el fichero.

## Código

- `model/`: lógica pura y testeada. `HexLayout` (hex ↔ píxel), operaciones de edición sobre `MapDraft`
  (`MapEdits.kt`), `History`, `Calibration`, `MapFiles`, `NationColors` e `IssueLocator`.
- `ui/`: Compose Desktop. `EditorState`, `MapCanvas`, `SidePanel` y los diálogos.
- Tests: `./gradlew :mapeditor:test`.
