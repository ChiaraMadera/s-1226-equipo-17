---
title: 0010 — Bajas con OT abiertas y bloqueos compartidos al crear una OT
owner: TBD
sources:
  - backend/src/main/java/com/fieldflow/ordenes/OrdenService.java
  - backend/src/main/java/com/fieldflow/ordenes/OrdenesAbiertas.java
  - backend/src/main/java/com/fieldflow/ordenes/OrdenTrabajoRepository.java
  - backend/src/main/java/com/fieldflow/clientes/ClienteService.java
  - backend/src/main/java/com/fieldflow/clientes/ClienteRepository.java
  - backend/src/main/java/com/fieldflow/clientes/SedeService.java
  - backend/src/main/java/com/fieldflow/clientes/SedeRepository.java
  - backend/src/main/java/com/fieldflow/equipos/EquipoService.java
  - backend/src/main/java/com/fieldflow/equipos/EquipoRepository.java
  - backend/src/main/java/com/fieldflow/auth/TecnicoService.java
  - backend/src/main/java/com/fieldflow/auth/UsuarioRepository.java
  - backend/src/main/java/com/fieldflow/catalogo/TipoServicioService.java
  - backend/src/main/java/com/fieldflow/catalogo/TipoServicioRepository.java
  - backend/src/test/java/com/fieldflow/ordenes/BajaConOtAbiertasIntegrationTest.java
  - backend/src/test/java/com/fieldflow/ordenes/OrdenBajaBloqueoIntegrationTest.java
status: current
---

# 0010. Bajas con OT abiertas y bloqueos compartidos al crear una OT

- **Status:** accepted
- **Deciders:** Equipo 17 ([CU-06](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/6), con las reglas de [#2](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/2), [#3](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/3), [#4](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/4), [#5](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/5) y [#14](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/14))
- **Affects:** backend

## Context

Los issues de clientes, sedes, equipos y técnicos piden (como propuesta) que la baja responda `409 ..._CON_OT_ABIERTAS` si hay OT sin finalizar:

| Baja | Código | Mensaje | Qué OT cuentan |
|---|---|---|---|
| `DELETE /api/clientes/{id}` | `CLIENTE_CON_OT_ABIERTAS` | "No se puede dar de baja: el cliente tiene OT sin finalizar." | Las de los equipos de cualquiera de sus sedes |
| `DELETE /api/sedes/{id}` | `SEDE_CON_OT_ABIERTAS` | "No se puede dar de baja: la sede tiene OT sin finalizar." | Las de sus equipos |
| `DELETE /api/equipos/{id}` | `EQUIPO_CON_OT_ABIERTAS` | "No se puede dar de baja: el equipo tiene OT sin finalizar." | Las del equipo |
| `DELETE /api/tecnicos/{id}` | `TECNICO_CON_OT_ABIERTAS` | "No se puede dar de baja: el técnico tiene OT sin finalizar. Reasígnalas primero." | Las asignadas a él |

"Sin finalizar" es estado distinto de `FINALIZADA` (`CLAUDE.md`). El tipo de servicio no tiene esa regla: #14 dice que su baja no afecta a las OT existentes.

Además, la revisión de CU-06 (R4-001) encontró una carrera: `OrdenService.crear` verificaba que el equipo, su sede, su cliente, el tipo de servicio y el técnico estuvieran activos sin bloquear nada. Una baja que confirmaba entre esa verificación y el INSERT dejaba una OT nueva apuntando a algo dado de baja, y una baja que contaba las OT antes de que la OT nueva confirmara no la veía. La clave foránea no lo evita: el INSERT toma `FOR KEY SHARE` sobre la fila referenciada, que no choca con el `UPDATE ... SET activo = false` de la baja (que no cambia la clave).

## Decision

- **Una sola consulta de "OT abiertas"**, en el módulo `ordenes`: `OrdenesAbiertas` (`hayDelCliente`, `hayDeLaSede`, `hayDelEquipo`, `hayDelTecnico`), sobre consultas de `OrdenTrabajoRepository` con `estado <> FINALIZADA`. La regla de cada baja (código y mensaje del issue) vive en el `darDeBaja` del service de cada módulo, en un solo lugar.
- **La baja bloquea su propia fila** (`buscarParaModificar`, `SELECT ... FOR UPDATE`, espera máxima 5 s, como CU-04 y CU-13) y recién después cuenta las OT. Si ya estaba de baja responde `204` sin mirar las OT (los issues piden `204` en una baja repetida).
- **Crear una OT bloquea, compartido, las cinco filas que referencia** (`buscarParaUsar`, `SELECT ... FOR SHARE`, espera máxima 5 s), siempre en el mismo orden: **equipo → su sede → su cliente → tipo de servicio → técnico**, y verifica `activo` con los bloqueos tomados. Ese orden conserva el de los `404` del issue #6 (equipo, tipo, técnico): la sede y el cliente siempre existen por las claves foráneas.
- Resultado de las carreras:
  - si la baja toma primero su fila, la creación espera y lee `activo` confirmado: `409 EQUIPO_INACTIVO` (equipo, sede o cliente), `TIPO_SERVICIO_INACTIVO` o `TECNICO_INACTIVO`, sin crear nada;
  - si la creación va primero, la baja espera, cuenta la OT nueva y responde `409 ..._CON_OT_ABIERTAS`; la entidad sigue activa;
  - la baja del tipo de servicio espera a la creación y responde `204` (#14): la OT queda creada antes de la baja, con su checklist copiado. El bloqueo también ordena la creación con una edición simultánea del tipo: la OT copia la plantilla confirmada.
- **Sin bloqueos mutuos:** las bajas toman una sola fila; la creación solo toma bloqueos compartidos, que no chocan entre sí, en un orden fijo. Dos creaciones sobre el mismo equipo, tipo o técnico no se esperan. Cualquier camino nuevo que bloquee varias de estas filas tiene que seguir el mismo orden.
- **Espera vencida:** al crear, si el tipo de servicio sigue bloqueado más de 5 s, `409 TIPO_SERVICIO_OCUPADO` (el código que ya usa CU-14). Para el equipo, la sede, el cliente y el técnico, al crear y al dar de baja, `409 EQUIPO_OCUPADO` ("El equipo está siendo modificado por otra persona. Intenta nuevamente."), `SEDE_OCUPADA` ("La sede está siendo modificada por otra persona. Intenta nuevamente."), `CLIENTE_OCUPADO` ("El cliente está siendo modificado por otra persona. Intenta nuevamente.") o `TECNICO_OCUPADO` ("El técnico está siendo modificado por otra persona. Intenta nuevamente."). Ningún issue los define: los decidió el equipo (L9 de CU-06) copiando la redacción de `CATEGORIA_OCUPADA` y `TIPO_SERVICIO_OCUPADO`. Cada service traduce la `CannotAcquireLockException` en un solo lugar (su método privado `bloqueado`, usado por `buscarParaModificar` y `buscarParaUsar`) y deja un WARN en el log.

## Alternatives considered

| Opción | Por qué no |
|---|---|
| `FOR UPDATE` también al crear la OT | Funciona, pero hace que todas las OT de un mismo tipo de servicio o técnico se creen de a una. `FOR SHARE` alcanza: choca con la baja y no con otra creación. |
| Bloquear solo en la baja (`FOR UPDATE`) | Por la clave foránea, la baja del equipo, del tipo y del técnico ya esperaría al INSERT, pero la de la sede y la del cliente no (las OT no tienen clave hacia ellas), y la creación igual podría leer `activo` viejo. |
| Nivel de aislamiento `SERIALIZABLE` en las dos operaciones | Exige reintentar ante fallas de serialización y no da los `409` del issue. |
| Restricción o trigger en la base | La regla depende del estado de las OT y de la jerarquía cliente → sede → equipo; un trigger duplica la regla fuera del service y no da el mensaje del issue. |
| Dejar que la espera vencida responda `500 ERROR_INTERNO` | Es un error esperable (otra persona está usando la fila), no una falla: se trata como `CATEGORIA_OCUPADA` y `TIPO_SERVICIO_OCUPADO`, con un `409` y un mensaje que invita a reintentar. |

## Consequences

- **Good:** nunca queda una OT sin finalizar apuntando a un equipo, una sede, un cliente o un técnico dado de baja, ni una OT creada después de la baja de su tipo de servicio, también con pedidos simultáneos (probado contra Postgres en `OrdenBajaBloqueoIntegrationTest`).
- **Good:** la regla de cada baja está en un solo lugar y la consulta de OT abiertas en otro.
- **Bad:** los módulos `clientes`, `equipos` y `auth` dependen de `ordenes` (`OrdenesAbiertas`), y `ordenes` de ellos. No hay ciclo de beans (`OrdenesAbiertas` solo usa su repositorio); los límites son de paquete (ADR 0001).
- **Bad:** una baja y una creación sobre la misma fila se esperan (bloqueos cortos). Una edición del equipo, la sede, el cliente, el técnico o el tipo espera a una creación de OT en curso que lo referencia.
- **Bad:** `EQUIPO_OCUPADO`, `SEDE_OCUPADA`, `CLIENTE_OCUPADO` y `TECNICO_OCUPADO` son códigos y mensajes que no están en los issues (decisión L9); el frontend los muestra como cualquier `409`.
- **Follow-ups:** CU-07 (reasignar) y los cambios de estado de CU-10 a CU-12 tienen que tomar los mismos bloqueos (técnico nuevo con `FOR SHARE`) para no reabrir la carrera.
