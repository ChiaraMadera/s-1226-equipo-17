---
title: 0009 — Valores de los datos de cada equipo en un objeto JSONB y bloqueo de la categoría al crear un equipo
owner: TBD
sources:
  - backend/src/main/resources/db/migration/V8__crear_tabla_equipos.sql
  - backend/src/main/java/com/fieldflow/equipos/Equipo.java
  - backend/src/main/java/com/fieldflow/equipos/DatosDeEquipo.java
  - backend/src/main/java/com/fieldflow/equipos/EquipoService.java
  - backend/src/main/java/com/fieldflow/equipos/dto/EquipoRequest.java
  - backend/src/main/java/com/fieldflow/equipos/dto/ValorExacto.java
  - backend/src/main/java/com/fieldflow/catalogo/CategoriaService.java
  - backend/src/main/java/com/fieldflow/catalogo/CategoriaRepository.java
  - backend/src/test/java/com/fieldflow/equipos/EquipoIntegrationTest.java
  - backend/src/test/java/com/fieldflow/equipos/EquipoCategoriaBloqueoIntegrationTest.java
  - CLAUDE.md
status: current
---

# 0009. Valores de los datos de cada equipo en un objeto JSONB y bloqueo de la categoría al crear un equipo

- **Status:** accepted
- **Deciders:** Equipo 17 ([CU-04](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/4))
- **Affects:** backend, base de datos

## Context

[CU-04](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/4) registra los equipos de cada sede con los datos que define su categoría ([CU-13](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/13), ADR 0004). En la API, `atributos` es un objeto cuya clave es el `id` del dato; los errores van en `atributos.{id}`. Solo se aceptan los datos **activos** de la categoría, y CU-13 promete que un dato quitado conserva los valores ya cargados. CU-13 además no deja dar de baja una categoría con equipos activos (`409 CATEGORIA_CON_EQUIPOS`).

Lo que los issues no cuentan:

- cómo se guardan los valores;
- qué pasa con el valor de un dato quitado cuando se edita el equipo (el `PUT` reemplaza todos los campos, pero ese dato ya no se puede enviar);
- qué pasa si se crea un equipo mientras otra persona da de baja su categoría, o edita sus datos;
- qué tipo JSON se acepta en cada tipo de dato (por ejemplo, `"12"` en un dato `NUMERO`).

## Decision

**Modelo** (`V8__crear_tabla_equipos.sql`)

- Los valores van en `equipos.atributos JSONB NOT NULL` como un objeto `{ "<id del dato>": valor }` (`CHECK (jsonb_typeof(atributos) = 'object')`), mapeado como `Map<String, Object>` con `@JdbcTypeCode(SqlTypes.JSON)`. Es lo que ya anticipaban `CLAUDE.md` y el ADR 0004. Un dato sin valor no tiene clave.
- `NUMERO` se guarda como número JSON (sin ceros de más); `TEXTO`, `FECHA` (`AAAA-MM-DD`) y `LISTA` como texto, recortado.
- **Los valores de un dato quitado se conservan siempre**, también al editar el equipo: la edición reemplaza los valores de los datos activos y deja como estaban los de los datos inactivos. Si la categoría reactiva el dato con su `id`, el valor vuelve a verse.
- Todas las reglas de los valores están en un solo lugar, `DatosDeEquipo.validar()`: datos activos en su orden, `null`/vacío/en blanco = sin dato, obligatorio, tipo, y claves ajenas al final. Devuelve un error por campo; el `mensaje` general es el del primero.
- **Tipos JSON estrictos** (como `dto/Estricto` en CU-14): `NUMERO` solo acepta un número JSON (`"12"` o `true` responden "debe ser un número válido."), y `TEXTO`, `FECHA` y `LISTA` solo un texto JSON. Para `TEXTO` con un valor que no es texto el issue no tiene mensaje: se usa "El dato '{nombre}' debe ser un texto." (hay que confirmarlo). Los decimales se leen exactos (`ValorExacto`, solo en ese campo) para que "hasta 3 decimales" se valide sobre lo enviado y no sobre un `double`.
- El código se guarda en mayúsculas y es único **en todo el sistema**, también contra los equipos dados de baja (índice único `equipos_codigo_unico`). Si dos altas simultáneas pasan la verificación previa, el índice decide y se responde el mismo `409 CODIGO_DUPLICADO`.

**Concurrencia**

- **Crear un equipo bloquea su categoría** con `CategoriaService.buscarParaModificar()` (el mismo `SELECT ... FOR UPDATE` con espera máxima de 5 s de CU-13 y CU-14) y verifica `activo` con el bloqueo tomado. La baja de la categoría cuenta los equipos activos (`CategoriaService.equiposActivos`, ahora la consulta real) también con el bloqueo tomado. Resultado: si la baja va primero, el alta responde `409 CATEGORIA_INACTIVA`; si el alta va primero, la baja espera, cuenta el equipo y responde `409 CATEGORIA_CON_EQUIPOS`. Si la espera vence, `409 CATEGORIA_OCUPADA`. Sin el bloqueo, las dos transacciones veían el estado anterior de la otra y quedaba un equipo activo en una categoría dada de baja (comprobado al escribir `EquipoCategoriaBloqueoIntegrationTest`: el alta respondía `201`).
- **Editar un equipo no bloquea la categoría.** Editar no cambia el estado del equipo ni su categoría, así que no puede romper la regla de `CATEGORIA_CON_EQUIPOS`. Y una edición de los datos de la categoría que corre a la vez (quitar un dato, agregar uno obligatorio, cambiar las opciones de una lista) deja el mismo resultado que si una hubiera terminado antes que la otra: quitar un dato conserva los valores, y agregar uno obligatorio o cambiar opciones no invalida los equipos ya guardados (se exige al editarlos, propuesta del issue #4). Bloquear también al editar haría que las ediciones de equipos de una misma categoría se esperen entre sí y con la categoría, y podrían responder `409 CATEGORIA_OCUPADA`, un error que el issue no menciona para editar.
- **Editar nunca escribe `activo`** (T1b, bloqueante del verificador, L5). La primera versión cargaba el equipo sin bloqueo y `saveAndFlush` reescribía todas las columnas, también el `activo` leído al cargar: un `PUT` que corría a la vez que la baja del equipo (y de su categoría) lo reactivaba, dejando un equipo activo en una categoría dada de baja, o se perdía el `204` de su `DELETE`. Ahora `Equipo` lleva `@DynamicUpdate`: el UPDATE escribe solo las columnas que cambiaron, y editar nunca cambia `activo`. Si la baja tomó primero la fila, el UPDATE de la edición espera, se aplica sobre la fila ya dada de baja y no toca `activo`; después `EquipoService.editar` relee la fila (`EntityManager.refresh`) y responde `200` con `activo: false`. La baja, a su vez, escribe solo `activo` y no pisa una edición. No hace falta un código de error nuevo. Lo prueban `editarDuranteLaBajaDelEquipoYDeSuCategoriaNoLoReactiva` y `editarDuranteLaBajaDelEquipoNoLaDeshace` (`EquipoCategoriaBloqueoIntegrationTest`).
- **El código no admite espacios invisibles** (A1): además de los espacios en blanco, se rechazan los espacios Unicode (también los no separables, U+00A0, U+2007, U+202F) y los caracteres de ancho cero (U+200B a U+200D, U+2060, U+FEFF), con el mismo mensaje "El código no puede tener espacios.".
- **`cantidadEquipos` del listado con una sola consulta** (R4-001): `CategoriaService.listar` cuenta los equipos activos de todas las categorías de la página con una consulta agrupada (`CategoriaRepository.contarEquiposActivosPorCategoria`), en lugar de un COUNT por categoría (hasta 100 por pedido). La baja de una categoría sigue contando solo la suya (`contarEquiposActivos`).

## Alternatives considered

| Opción | Por qué no |
|---|---|
| Una tabla `valores_equipo` (una fila por equipo y dato) | Más consultas y escrituras para algo que siempre se lee y se escribe entero con el equipo. `CLAUDE.md` pide `JSONB` para los datos variables. |
| Borrar los valores de los datos inactivos al editar el equipo | Rompe la promesa de CU-13 (ADR 0004): el valor se perdería si el dato vuelve. |
| Convertir los tipos (`"12"` → 12, `12` → `"12"`) | La API ya es estricta en CU-14; convertir esconde errores del cliente y hace que el valor guardado no sea el enviado. |
| Código único solo entre equipos activos | El issue dice "único en todo el sistema". El código identifica físicamente al equipo (etiqueta QR, propuesta CU-17) y el equipo dado de baja se sigue consultando con su historial (CU-09). |
| Bloquear la categoría también al editar | Ver arriba: no protege ninguna regla y suma esperas y un `409` no definido. |
| Bloquear la fila del equipo (`SELECT ... FOR UPDATE`) al editar y al dar de baja (L5) | También evita la reactivación, pero el patrón del proyecto lleva una espera máxima de 5 s, que necesitaría un código y un mensaje nuevos (por ejemplo `EQUIPO_OCUPADO`) que el issue no define. `@DynamicUpdate` resuelve el caso sin errores nuevos. |

## Consequences

- **Good:** nunca queda un equipo activo en una categoría dada de baja, también con pedidos simultáneos (probado contra Postgres en `EquipoCategoriaBloqueoIntegrationTest`).
- **Good:** `cantidadEquipos` y `409 CATEGORIA_CON_EQUIPOS` de CU-13 usan los equipos reales, con un solo cálculo.
- **Good:** el valor de un dato quitado sobrevive a la edición del equipo y vuelve si el dato se reactiva.
- **Bad:** las altas de equipos de una misma categoría se esperan entre sí y con las ediciones de la categoría (bloqueos cortos). Si alguien retiene el bloqueo más de 5 s, el alta responde `409 CATEGORIA_OCUPADA` (código y mensaje de CU-13, no están en el issue #4).
- **Bad:** con `@DynamicUpdate`, dos ediciones simultáneas del mismo equipo ya no se pisan enteras ("gana la última"): cada una escribe solo las columnas que cambió respecto de lo que leyó, así que si cambian columnas distintas el resultado combina las dos. Los equipos no tienen `version` en la API (el issue no la pide), igual que clientes y sedes.
- **Bad:** el módulo `catalogo` cuenta equipos con consultas JPQL sobre la entidad `Equipo` (`CategoriaRepository.contarEquiposActivos` y `contarEquiposActivosPorCategoria`): es una dependencia hacia `equipos` que no pasa por su service (ADR 0001: los límites son de paquete).
- **Bad:** la validación es en dos pasos: primero Bean Validation (código, nombre, marca…); si eso pasa, el service valida los datos de la categoría. Un pedido con errores en los dos grupos informa primero solo los del primero.
- **Follow-ups:** `409 EQUIPO_CON_OT_ABIERTAS` (propuesta) espera a CU-06; el historial del equipo, a CU-09. Confirmar el mensaje "El dato '{nombre}' debe ser un texto.".
