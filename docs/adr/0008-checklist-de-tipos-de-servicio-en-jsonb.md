---
title: 0008 — Plantilla de checklist de los tipos de servicio en una lista JSONB
owner: TBD
sources:
  - backend/src/main/resources/db/migration/V6__crear_tabla_tipos_servicio.sql
  - backend/src/main/resources/db/migration/V7__tipos_servicio_de_ejemplo.sql
  - backend/src/main/java/com/fieldflow/catalogo/TipoServicio.java
  - backend/src/main/java/com/fieldflow/catalogo/ItemChecklist.java
  - backend/src/main/java/com/fieldflow/catalogo/TipoServicioRepository.java
  - backend/src/main/java/com/fieldflow/catalogo/TipoServicioService.java
  - backend/src/test/java/com/fieldflow/catalogo/TipoServicioIntegrationTest.java
  - backend/src/test/java/com/fieldflow/catalogo/TipoServicioBloqueoIntegrationTest.java
  - backend/src/test/java/com/fieldflow/catalogo/TipoServicioCategoriaBloqueoIntegrationTest.java
  - CLAUDE.md
status: current
---

# 0008. Plantilla de checklist de los tipos de servicio en una lista JSONB

- **Status:** accepted
- **Deciders:** Equipo 17 ([CU-14](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/14))
- **Affects:** backend, base de datos

## Context

[CU-14](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/14) define, por tipo de servicio, una plantilla de checklist de 1 a 50 ítems (`SI_NO`, `OPCION`, `NUMERO` o `TEXTO`) y las fotos mínimas de antes y de después. A diferencia de los datos de una categoría (ADR 0004), los ítems **no tienen `id`** en la API: se identifican solo por su `posicion`. Al editar se envía la lista completa y reemplaza a la anterior, y clonar copia la lista tal cual.

[CU-06](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/6) (pendiente) hace que cada OT **copie** los ítems y las fotos mínimas al crearse, así que un cambio en la plantilla solo alcanza a las OT nuevas. Ninguna tabla necesita referenciar un ítem de la plantilla.

## Decision

- Los ítems se guardan en la columna `tipos_servicio.items JSONB NOT NULL` como una lista ordenada de `{ texto, tipoRespuesta, opciones, unidad, obligatorio }`. La posición es el lugar en la lista (desde 1) y se calcula al responder. En Java es `List<ItemChecklist>` con `@JdbcTypeCode(SqlTypes.JSON)`, igual que `opciones` en `AtributoCategoria`.
- Editar reemplaza la lista entera en la misma fila; clonar crea otra fila con la misma lista. No hay bajas de ítems ni ids que conservar.
- El nombre es único entre los tipos de servicio activos de la misma categoría, sin distinguir mayúsculas: índice único parcial `tipos_servicio_nombre_activo_unico ON tipos_servicio (categoria_id, lower(nombre)) WHERE activo`. Una carrera entre dos altas se traduce al mismo `409 TIPO_SERVICIO_DUPLICADO` (`TipoServicioService.guardar()`).
- Concurrencia igual que en categorías (ADR 0004): `editar` y `darDeBaja` cargan el tipo con `SELECT ... FOR UPDATE` y espera máxima de 5 s (`TipoServicioRepository.buscarParaModificar()`); si vence, `409 TIPO_SERVICIO_OCUPADO` con "El tipo de servicio está siendo modificado por otra persona. Intenta nuevamente." (no está en el issue #14). `@Version` queda como respaldo; como los ítems están en la misma fila, cualquier edición incrementa `version`.
- **Crear y clonar bloquean la categoría destino** (CU-14 S3, decidido por la usuaria): `TipoServicioService.crear` y `clonar` cargan la categoría con `CategoriaService.buscarParaModificar()`, el mismo `SELECT ... FOR UPDATE` con espera máxima de 5 s que usan editar y dar de baja la categoría, y verifican `activo` con el bloqueo tomado. Así una baja simultánea de la categoría y un alta (o clonación) se esperan una a otra: si la baja confirma primero, el alta responde `409 CATEGORIA_INACTIVA`; si el alta va primero, la baja espera a que termine. Sin el bloqueo, el alta leía la categoría todavía activa y dejaba un tipo activo en una categoría dada de baja. Si la espera vence, se responde el mismo `409 CATEGORIA_OCUPADA` de CU-13 (no hay un código nuevo). Como consecuencia, las altas de tipos en una misma categoría también se ordenan entre sí y con las ediciones de esa categoría.
- La regla "la categoría no se puede cambiar" necesita el tipo guardado, así que la valida el service y la informa como `400 VALIDACION` con `campos.categoriaId`. Para eso `NegocioException` acepta `campos`, y `ManejadorErrores` los devuelve.

## Alternatives considered

- **Una tabla `items_tipo_servicio` con una fila por ítem**, como `atributos_categoria`. Se descartó: los ítems no tienen identidad propia en la API, la edición reemplaza la lista completa y ninguna otra tabla los referencia. Una tabla obligaría a borrar e insertar filas en cada edición (o a darlas de baja) sin ganar nada.

## Consequences

- Leer un tipo de servicio es una sola fila; la lista muestra `cantidadItems` sin otra consulta.
- No se puede consultar por SQL "qué tipos de servicio tienen tal ítem" sin operadores JSONB. Ningún issue lo pide.
- Las validaciones de cada ítem viven solo en la API (`ItemChecklistValido`); la base solo exige que `items` sea una lista y que las fotos mínimas estén entre 1 y 5.
