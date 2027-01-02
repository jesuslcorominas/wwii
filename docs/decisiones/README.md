# Registro de decisiones

Cada decisión de arquitectura o de producto que condiciona el proyecto se recoge en un ADR
(*Architecture Decision Record*): una nota corta con el contexto, la decisión, las alternativas que
se descartaron y sus consecuencias.

## Decisiones

| N.º | Decisión | Estado |
|---|---|---|
| [0001](0001-kotlin-multiplatform-y-compose.md) | Kotlin Multiplatform y Compose Multiplatform para las cuatro plataformas | Aceptada |
| [0002](0002-motor-puro-y-determinista.md) | Motor del juego en Kotlin puro y determinista | Aceptada |
| [0003](0003-reglamento-configurable.md) | Reglamento configurable: Clásico y Avanzado | Aceptada |
| [0004](0004-sin-backend-propio.md) | Sin backend propio: Firebase en plan gratuito detrás de interfaces | Aceptada |
| [0005](0005-online-asincrono-con-plazo.md) | Online asíncrono con plazo por turno | Aceptada |
| [0006](0006-escenarios-como-modo-rapido.md) | Escenarios cortos como modo rápido | Aceptada |
| [0007](0007-layout-por-tamano-de-ventana.md) | Layout por tamaño de ventana | Aceptada |
| [0008](0008-repo-publico-todos-los-derechos-reservados.md) | Repositorio público con todos los derechos reservados | Aceptada |
| [0009](0009-modelo-del-mapa-hexagonal.md) | Modelo del mapa hexagonal: coordenadas axiales, estrechos como hex de mar y bando fuera del mapa | Aceptada |
| [0010](0010-borradores-de-mapa-para-el-editor.md) | Borradores de mapa sin validar para el editor, y calibración fuera del mapa | Sustituida en parte por [0012](0012-mapa-generado-desde-geografia-publica.md) |
| [0011](0011-catalogo-de-naciones-como-dato.md) | Catálogo de naciones como dato y carpeta `data/` para los datos del juego | Aceptada |
| [0012](0012-mapa-generado-desde-geografia-publica.md) | Mapa generado desde geografía de dominio público, con ids de ciudad estables | Aceptada |
| [0013](0013-despliegue-y-refuerzos-como-dato.md) | Despliegue inicial, tabla de refuerzos y refuerzos especiales como dato | Aceptada |
| [0014](0014-estado-de-partida-y-reglamento-enchufable.md) | Estado de partida inmutable, acciones con resultado tipado, reglamento enchufable y RNG propio | Aceptada |
| [0015](0015-reglamento-como-configuracion-guardada.md) | Reglamento como configuración de datos guardada con la partida, presets y opciones por bloques | Aceptada |
| [0016](0016-entrada-de-neutrales-y-agresion.md) | Tabla de entrada de neutrales en el catálogo y agresión como operación del motor | Aceptada |
| [0017](0017-orden-de-turno-en-el-estado.md) | Orden de turno en el estado, iniciativa tirada al empezar el turno y posición validada | Aceptada |
| [0018](0018-alcance-de-movimiento-con-grafo-precalculado.md) | Alcance de movimiento con un grafo precalculado y una sola regla de paso | Aceptada |
| [0019](0019-sistema-de-combate-como-estrategia.md) | Sistema de combate como estrategia y probabilidades exactas | Aceptada |
| [0020](0020-transporte-con-las-reglas-de-paso-del-movimiento.md) | Transporte con las reglas de paso del movimiento | Aceptada |
| [0021](0021-conquista-derivada-de-las-ciudades.md) | Conquista derivada del dueño de las ciudades, al cerrar el turno de cada bando | Aceptada |
| [0022](0022-retirada-por-distancia-euclidea-y-avance-como-accion.md) | Retirada por distancia euclídea con desempate fijo y avance como acción aparte | Aceptada |
| [0023](0023-refuerzos-con-calendario-derivado.md) | Despliegue y refuerzos con un calendario derivado del setup | Aceptada |
| [0024](0024-victoria-al-final-de-cada-turno.md) | Victoria al final de cada turno y resultado guardado en el estado | Aceptada |
| [0025](0025-relieve-en-baldosas-generadas.md) | Relieve del tablero en baldosas generadas desde Natural Earth | Aceptada |
| 0026 | Número sin usar | — |
| [0027](0027-topes-y-copias-en-los-datos.md) | Topes numéricos en los datos y copias propias de lo validado | Aceptada |
| [0028](0028-render-del-tablero.md) | Render del tablero: un lienzo con cámara propia, geometría precalculada y estilo como dato | Aceptada |
| [0029](0029-navegacion-propia-y-ajustes-persistentes.md) | Navegación propia y ajustes persistentes por plataforma | Aceptada |
| [0030](0030-jugador-ia-como-interfaz.md) | Jugador IA como interfaz que juega fases sobre el motor | Aceptada |
| [0031](0031-interaccion-de-movimiento.md) | Interacción de movimiento: opciones del motor, vista previa en seco y deshacer por replay | Aceptada |
| [0033](0033-hud-de-partida.md) | HUD de partida: fases del reglamento, registro derivado del replay y panel por estados | Aceptada |
| [0034](0034-formato-de-partida-guardada.md) | Formato de partida guardada, versionado y almacén por plataforma | Aceptada |
| [0035](0035-colocacion-de-fichas-en-la-interfaz.md) | Colocación de fichas en la interfaz: consulta del reglamento y retirada por replay | Aceptada |
| [0036](0036-turno-de-la-ia-en-la-interfaz.md) | Turno de la IA en la interfaz: cálculo por fase fuera del hilo y reproducción al ritmo de las animaciones | Aceptada |
| [0037](0037-reglamento-y-ayuda-desde-las-reglas.md) | Reglamento de la app escrito desde la configuración y ayuda con los motivos del motor | Aceptada |
| [0038](0038-hotseat-jugadores-numerados.md) | Hotseat: bandos asignados a jugadores numerados y pantalla de pasa el dispositivo | Aceptada |
| [0039](0039-escenarios-en-el-motor.md) | Escenarios en el motor: zona jugable recortada en el contexto, secuencia por escenario y condiciones de ciudades que sustituyen | Aceptada |
| [0040](0040-edicion-de-ruta-por-etapas.md) | Edición de la ruta por etapas: alcance con prefijo en el motor | Aceptada |
| [0041](0041-retoques-del-mapa-exportados-desde-el-editor.md) | Retoques del mapa exportados desde el editor como parche de datos del generador | Aceptada |
| [0042](0042-tutorial-guiado-desde-los-datos.md) | Tutorial guiado: la partida en los datos (`data/tutorial/tutorial.json`) y los pasos en la app | Aceptada |
| [0043](0043-victoria-por-coalicion-y-medicion-con-matriz-de-ia.md) | Metas de victoria por coalición (`sides` opcional en la mayoría de ciudades) y medición del equilibrio con una matriz de IA | Sustituida en parte por [0046](0046-ciudades-objetivo-del-avanzado.md) |
| [0044](0044-la-ia-decide-el-ataque-segun-el-sistema-de-combate.md) | La IA decide el ataque según el sistema de combate (intercambio esperado cuando el perdedor queda eliminado) | Aceptada |
| [0045](0045-identidad-y-propiedad-intelectual.md) | Identidad del juego («Mesa de Mando: WWII», una app por conflicto) y criterio de propiedad intelectual | Aceptada |
| [0046](0046-ciudades-objetivo-del-avanzado.md) | Ciudades objetivo del Avanzado con criterio propio documentado, y sus metas | Aceptada |
| [0047](0047-servicios-externos-en-el-modulo-services.md) | Servicios externos detrás de interfaces en el módulo `services`, con implementación local | Aceptada |
| [0048](0048-como-se-gana-desde-las-condiciones.md) | Cómo se gana y por qué se ha ganado, desde las condiciones de victoria | Aceptada |
| [0050](0050-nombres-de-los-datos-por-idioma.md) | Nombres de los datos por idioma: un fichero en `data/names/`, aplicado al cargar la biblioteca | Aceptada |
| [0051](0051-modelo-de-partida-online.md) | Modelo de partida online: envíos numerados que solo se añaden, replay como juez y turno perdido con colocación automática | Aceptada |
| [0052](0052-dados-online-de-la-semilla.md) | Dados de la primera versión online: de la semilla de los dos (`seed`) | Aceptada |

## Cómo añadir un ADR

1. Copia la plantilla de abajo en `NNNN-titulo-corto.md`, con el siguiente número libre.
2. Rellénala y añádela a la tabla de arriba en la misma PR que aplica la decisión.
3. Un ADR aceptado no se reescribe. Si la decisión cambia, se crea uno nuevo que la sustituye y el
   antiguo pasa a estado "Sustituida por NNNN", con un enlace al nuevo.

Estados posibles: Propuesta, Aceptada, Sustituida, Descartada.

```markdown
# NNNN. Título

- **Estado:** Propuesta
- **Fecha:** AAAA-MM-DD

## Contexto

Qué problema o fuerza obliga a decidir.

## Decisión

Qué se decide, en presente.

## Alternativas consideradas

- Opción: por qué no.

## Consecuencias

Qué se gana, qué se pierde y qué obliga a hacer a partir de ahora.
```
