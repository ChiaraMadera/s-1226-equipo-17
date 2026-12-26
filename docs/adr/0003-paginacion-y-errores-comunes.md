---
title: 0003 — Paginación y formato de errores comunes a toda la API
owner: TBD
sources:
  - backend/src/main/java/com/fieldflow/comun/error/ErrorApi.java
  - backend/src/main/java/com/fieldflow/comun/error/NegocioException.java
  - backend/src/main/java/com/fieldflow/comun/error/ManejadorErrores.java
  - backend/src/main/java/com/fieldflow/comun/seguridad/RespuestaError.java
  - backend/src/main/java/com/fieldflow/comun/paginacion/PaginaRequest.java
  - backend/src/main/java/com/fieldflow/comun/paginacion/PaginaEnRango.java
  - backend/src/main/java/com/fieldflow/comun/paginacion/PaginaResponse.java
  - frontend/src/api/cliente.ts
  - frontend/src/api/errores.ts
  - frontend/src/api/paginacion.ts
  - frontend/src/api/reintentos.ts
  - frontend/src/shared/paginacion/paginaEnRango.ts
  - CLAUDE.md
status: current
---

# 0003. Paginación y formato de errores comunes a toda la API

- **Status:** accepted
- **Deciders:** Equipo 17 (scaffolding, PR #16; paginación común en PR #23, [CU-05](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/5))
- **Affects:** backend, frontend

## Context

Cada issue define sus errores con un código HTTP, un código de error y un mensaje exacto en español, y sus listados con `?pagina=0&tamano=20`. `CLAUDE.md` ("Convenciones de la API") fija la forma común: errores `{ "codigo", "mensaje", "campos" }` y listas `{ contenido, pagina, tamano, totalElementos, totalPaginas }` con `tamano` entre 1 y 100.

El frontend muestra esos mensajes tal cual, bajo cada campo o sobre el formulario. Si cada controller armara sus errores o sus páginas a mano, la forma variaría entre módulos y el frontend tendría que tratar cada caso.

Lo que los issues no cuentan: qué responde la API ante errores que no son de ningún CU (una ruta que no existe, un UUID mal escrito en la ruta, un JSON roto, una página fuera de rango) y dónde se arma cada respuesta.

## Decision

**Errores** (`backend/src/main/java/com/fieldflow/comun/error/`)

- `ErrorApi` es el único formato de error: `record ErrorApi(String codigo, String mensaje, Map<String, String> campos)`. Sin `campos`, se envía `{}`.
- Una regla de negocio lanza `NegocioException(status, codigo, mensaje)` con el código y el mensaje del issue. Ejemplo: `new NegocioException(HttpStatus.CONFLICT, "CATEGORIA_DUPLICADA", "Ya existe una categoría con ese nombre.")` en `CategoriaService`.
- `ManejadorErrores` (`@RestControllerAdvice`) traduce todo a `ErrorApi`. Los controllers no arman errores:

  | Excepción | Respuesta |
  |---|---|
  | `NegocioException` | Su status, código y mensaje |
  | `MethodArgumentNotValidException` (`@Valid`) | `400 VALIDACION`; `campos` con el primer mensaje de cada campo y `mensaje` = el primero de todos |
  | `MethodArgumentTypeMismatchException` (por ejemplo `/api/sedes/abc`) | `400 VALIDACION`, "El valor no es válido.", en el campo del parámetro |
  | `HttpMessageNotReadableException` (cuerpo ilegible) | `400 VALIDACION`, "El cuerpo del pedido no es válido." |
  | `ObjectOptimisticLockingFailureException` (`@Version`) | `409 CONFLICTO_VERSION` |
  | `AccessDeniedException` | `403 SIN_PERMISO` |
  | `NoResourceFoundException` | `404 RUTA_NO_ENCONTRADA`, "La ruta no existe." |
  | `HttpRequestMethodNotSupportedException` | `405 METODO_NO_PERMITIDO` |
  | Cualquier otra | `500 ERROR_INTERNO`, "Ocurrió un error inesperado. Intenta nuevamente.", y se registra en el log |

- El `401 NO_AUTENTICADO` y el `403 SIN_PERMISO` de los filtros de seguridad salen con la misma forma, escritos por `comun/seguridad/RespuestaError.java` (ADR 0002).

**Paginación** (`backend/src/main/java/com/fieldflow/comun/paginacion/`)

- Todo listado recibe `@Valid @ModelAttribute PaginaRequest pagina`: `pagina` por defecto 0 y no negativa; `tamano` por defecto 20, entre 1 y 100. Fuera de rango responde `400 VALIDACION` con `campos.pagina` o `campos.tamano`.
- `@PaginaEnRango` rechaza también una `pagina * tamano` que no entra en un `int`; sin esa regla la consulta fallaría con un `500`.
- La respuesta es `PaginaResponse<T>`, que se arma desde un `Page` de Spring Data con `PaginaResponse.de(page, convertir)`. Así ninguna entidad JPA sale por la API.
- `texto` (busca sin distinguir mayúsculas) y `activo` (por defecto `true`) se reciben en cada controller. Hoy los usan `ClienteController`, `TecnicoController` y `CategoriaController`.

**Frontend** (`frontend/src/api/`)

- `cliente.ts` convierte toda respuesta no exitosa en `ApiError(status, ErrorApi)`. Si el cuerpo no se puede leer, usa `ERROR_INTERNO` con el mensaje común.
- `errores.ts` (`mensajeDeError`) muestra el mensaje del servidor salvo en un `500`, que muestra el genérico.
- `reintentos.ts`: las consultas reintentan hasta 3 veces solo ante un 5xx o un error de red. Un error con status menor a 500 se muestra enseguida.
- `paginacion.ts` tipa la lista paginada y `shared/paginacion/paginaEnRango.ts` vuelve a la última página válida si la actual quedó vacía (por ejemplo, después de una baja).

## Alternatives considered

| Opción | Por qué no |
|---|---|
| `ProblemDetail` de Spring (RFC 9457: `type`, `title`, `status`, `detail`) | No es la forma que piden los issues ni `CLAUDE.md`. Habría que mapear `codigo`, `mensaje` y `campos` a otros nombres en cada pantalla. |
| Serializar el `Page` de Spring Data tal cual | Expone nombres en inglés y detalles internos (`content`, `pageable`, `sort`…) en lugar de `{ contenido, pagina, tamano, totalElementos, totalPaginas }`. |
| Armar los errores en cada controller con `ResponseEntity` | Repite código y la forma termina variando. Con `NegocioException` cada regla queda en el service o la entidad y el manejador la traduce. |

## Consequences

- **Good:** cualquier pantalla muestra cualquier error con `mensajeDeError()` y marca el campo con `campos`, sin conocer el endpoint.
- **Good:** un parámetro mal escrito o una página absurda no llegan a la base ni terminan en `500`. Lo cubre `PaginaRequestValidacionTest`.
- **Good:** un módulo nuevo obtiene listados y errores con el formato correcto solo con usar `PaginaRequest`, `PaginaResponse` y `NegocioException`.
- **Bad:** algunos mensajes no están en ningún issue: los de `PaginaRequest` y `PaginaEnRango`, "El valor no es válido.", "El cuerpo del pedido no es válido.", `RUTA_NO_ENCONTRADA` y `METODO_NO_PERMITIDO`. Los comentarios del código piden señalarlo en el PR; si un issue los define después, manda el issue.
- **Bad:** el `500` no dice qué pasó: el detalle queda solo en el log del backend.
- **Follow-ups:** `CONFLICTO_VERSION` ya está mapeado, pero todavía no hay ninguna entidad de OT con `@Version` expuesta como `version` (CU-06 en adelante). `409 EVIDENCIA_INCOMPLETA` con su lista `faltantes` ([CU-12](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/12)) va a necesitar un campo extra que `ErrorApi` hoy no tiene: está pendiente.
