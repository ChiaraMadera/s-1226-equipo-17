---
title: 0004 — Categorías con datos de equipo dinámicos (JSONB, bloqueo pesimista y reutilización en reintentos)
owner: TBD
sources:
  - backend/src/main/resources/db/migration/V4__crear_tablas_categorias.sql
  - backend/src/main/resources/db/migration/V5__categorias_de_ejemplo.sql
  - backend/src/main/java/com/fieldflow/catalogo/Categoria.java
  - backend/src/main/java/com/fieldflow/catalogo/AtributoCategoria.java
  - backend/src/main/java/com/fieldflow/catalogo/CategoriaRepository.java
  - backend/src/main/java/com/fieldflow/catalogo/CategoriaService.java
  - backend/src/test/java/com/fieldflow/catalogo/CategoriaConcurrenciaIntegrationTest.java
  - backend/src/test/java/com/fieldflow/catalogo/CategoriaBloqueoIntegrationTest.java
  - CLAUDE.md
status: current
---

# 0004. Categorías con datos de equipo dinámicos (JSONB, bloqueo pesimista y reutilización en reintentos)

- **Status:** accepted
- **Deciders:** Equipo 17 (PR #29, [CU-13](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/13))
- **Affects:** backend, base de datos

## Context

[CU-13](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/13) deja que el administrador defina, por categoría, qué datos se guardan de cada equipo (hasta 15, de tipo `TEXTO`, `NUMERO`, `FECHA` o `LISTA`). El `PUT` reemplaza la lista completa: un dato con `id` se modifica, uno sin `id` se crea y uno que no aparece se da de baja. El tipo de un dato ya creado no se puede cambiar. El sistema trae categorías de ejemplo.

[CU-04](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/4) (pendiente) guarda los valores de cada equipo en un objeto `atributos` cuya clave es el `id` del dato, y marca los errores en `atributos.{id}`.

Lo que los issues no cuentan:

- cómo se guardan los datos dinámicos sin una columna por dato;
- qué pasa si dos administradores editan (o uno edita y otro da de baja) la misma categoría a la vez. Las categorías no tienen `version` en la API, así que no aplica `409 CONFLICTO_VERSION`;
- qué pasa si el navegador repite el mismo `PUT` (por ejemplo, tras un corte): con datos sin `id`, un reintento ingenuo crearía datos duplicados.

## Decision

**Modelo** (`V4__crear_tablas_categorias.sql`)

- La **definición** de cada dato es una fila de `atributos_categoria` (`id`, `categoria_id`, `nombre`, `tipo_dato`, `unidad`, `opciones`, `obligatorio`, `posicion`, `activo`), mapeada por `AtributoCategoria`. Así cada dato tiene un `id` estable que CU-04 usa como clave de los valores.
- Solo `opciones` (las opciones de un dato `LISTA`) es una columna `JSONB`, mapeada como `List<String>` con `@JdbcTypeCode(SqlTypes.JSON)`.
- Los **valores** de cada equipo van en `JSONB` con clave = `id` del dato (`CLAUDE.md`, "Stack" y CU-04). La tabla `equipos` la crea V8 (CU-04, ver el [ADR 0009](0009-valores-de-equipos-en-jsonb-y-bloqueo-de-la-categoria.md)).
- Baja lógica en las dos tablas. Un dato que se quita queda `activo = false` y no se borra, para conservar los valores ya cargados en los equipos. Si después vuelve con su `id`, se reactiva.
- El nombre de una categoría es único entre las activas sin distinguir mayúsculas, con un índice único parcial: `categorias_nombre_activo_unico ON categorias (lower(nombre)) WHERE activo`. Si dos altas simultáneas pasan la verificación previa, la base rechaza la segunda y `CategoriaService.guardar()` la traduce al mismo `409 CATEGORIA_DUPLICADA`.
- Todas las reglas de la lista de datos están en un solo método, `Categoria.definirAtributos()`. Valida todo antes de cambiar algo (`404 ATRIBUTO_NO_ENCONTRADO`, `409 ATRIBUTO_TIPO_NO_EDITABLE`).

**Concurrencia: bloqueo pesimista**

- `editar` y `darDeBaja` cargan la categoría con `CategoriaRepository.buscarParaModificar()`: `@Lock(PESSIMISTIC_WRITE)` (`SELECT ... FOR UPDATE`) con una espera máxima de 5 segundos (`jakarta.persistence.lock.timeout = 5000`). Una segunda edición o baja de la misma categoría espera y trabaja sobre lo que guardó la primera.
- Si la espera vence, Postgres cancela la consulta (`lock timeout`) y Spring lanza `CannotAcquireLockException`. `CategoriaService.buscarParaModificar()` la traduce a `409 CATEGORIA_OCUPADA` con el mensaje "La categoría está siendo modificada por otra persona. Intenta nuevamente." (no está en el issue #13). La traducción vive en el service, no en `ManejadorErrores`, que es compartido.
- `@Version` en `Categoria` (columna `version` en V4) queda solo como respaldo: detecta una copia vieja cuando cambió la fila de la categoría (nombre o estado), no cuando solo cambiaron sus datos.

**Reintentos: reutilización por nombre y tipo**

- En el `PUT`, un dato **sin `id`** que tiene el mismo nombre (recortado, sin distinguir mayúsculas) y el mismo tipo que un dato de la categoría que el pedido no referencia por `id` **reutiliza ese dato**: conserva su `id`, se reactiva y toma posición, unidad, opciones y obligatorio del pedido. Prefiere uno activo antes que uno dado de baja (`Categoria.elegirExistentes()`).
- Así, repetir el mismo `PUT` deja la categoría igual. Con otro tipo se crea un dato nuevo.

**Datos de ejemplo:** `V5__categorias_de_ejemplo.sql` inserta "Maquinaria pesada" y "Climatización" con tres datos cada una e ids fijos (`0c13a000-…`, `0c13b000-…`). Se editan y se dan de baja como cualquier otra.

## Alternatives considered

| Opción | Por qué no |
|---|---|
| Todas las definiciones de datos en una sola columna `JSONB` de `categorias` | Los datos necesitan `id` propio (clave de los valores en CU-04), baja lógica individual y un tipo que no cambia. En filas, eso se valida y se consulta directo. |
| Una columna por dato en la tabla de equipos (o una tabla por categoría) | Cada cambio de categoría sería una migración. Los datos los define el administrador en tiempo de uso. |
| Solo control optimista con `@Version` | Fue la primera versión del PR #29 y se corrigió en el mismo PR (commit "proteger la edición concurrente de categorías"). `@Version` está en la fila de `categorias` y no detecta una edición que solo cambia datos, así que no alcanza para que dos ediciones simultáneas no dejen posiciones o nombres repetidos ni más de 15 datos. Se pasó al bloqueo y `@Version` quedó de respaldo. |
| Crear siempre un dato nuevo para cada elemento sin `id` | También se corrigió en el PR #29: con esa regla, repetir un `PUT` creaba datos nuevos. |

## Consequences

- **Good:** las ediciones y bajas simultáneas de una categoría se ordenan solas, sin pedirle `version` al frontend. Lo prueba `CategoriaConcurrenciaIntegrationTest` con dos transacciones reales (una baja durante una edición, dos ediciones que agregan datos distintos).
- **Good:** repetir un `PUT` no duplica datos, y los valores de los equipos sobreviven a que un dato se quite y se vuelva a agregar.
- **Good:** la unicidad del nombre la garantiza la base, también con pedidos simultáneos.
- **Bad:** un dato sin `id` con el mismo nombre y tipo que uno dado de baja lo reactiva, en lugar de crear uno nuevo. Es intencional, pero puede sorprender.
- **Bad:** si alguien retiene el bloqueo más de 5 segundos, la otra edición o baja falla en lugar de esperar. Responde `409 CATEGORIA_OCUPADA` (antes caía en el manejador genérico, `500 ERROR_INTERNO`, ADR 0003; corregido en fix/cu-13-timeout-bloqueo y probado en `CategoriaBloqueoIntegrationTest` contra Postgres). El código y el mensaje no están en el issue #13: hay que confirmarlos.
- **Resuelto en CU-04:** `CategoriaService.equiposActivos()` devolvía siempre 0, así que `cantidadEquipos` era 0 y `409 CATEGORIA_CON_EQUIPOS` no podía ocurrir. Desde CU-04 cuenta los equipos activos reales (`CategoriaRepository.contarEquiposActivos`), crear un equipo bloquea la categoría como su baja, y los valores se validan contra los datos activos de la categoría (ADR 0009).
- **Follow-ups:** los tipos de servicio ([CU-14](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/14)) y su checklist también están pendientes.
