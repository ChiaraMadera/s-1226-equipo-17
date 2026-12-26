---
title: 0001 — Backend como monolito modular, paquetes por dominio
owner: TBD
sources:
  - CLAUDE.md
  - backend/src/main/java/com/fieldflow/*/package-info.java
  - backend/src/main/java/com/fieldflow/comun/**
  - backend/src/main/java/com/fieldflow/catalogo/Categoria.java
  - backend/src/main/resources/application.yml
status: current
---

# 0001. Backend como monolito modular, paquetes por dominio

- **Status:** accepted
- **Deciders:** Equipo 17 (scaffolding, PR #16; regla escrita en `CLAUDE.md`)
- **Affects:** backend

## Context

FieldFlow es una simulación laboral de 5 semanas con un equipo chico. El backend tiene que cubrir los casos de uso CU-01 a CU-14 ([issues](https://github.com/No-Country-simulation/s-1226-equipo-17/issues)) y se despliega en el plan gratuito de Railway, con poca RAM, contra una base Neon que se suspende sola (ver `CLAUDE.md`, "Despliegue y seguridad").

Las reglas importantes cruzan varios dominios: crear una OT (CU-06) lee el equipo, la sede, el cliente y el tipo de servicio; finalizarla (CU-12) valida fotos, checklist y conformidad. Hace falta que esas reglas vivan en un solo lugar y que cada persona del equipo encuentre rápido dónde tocar.

## Decision

El backend es **un solo servicio Spring Boot** (un `jar`, una base PostgreSQL), organizado **por dominio y no por capa técnica**:

```
com.fieldflow
├── auth/        login, JWT y usuarios (CU-01, CU-05)
├── clientes/    clientes y sedes (CU-02, CU-03)
├── equipos/     pendiente (CU-04, CU-09)
├── catalogo/    categorías (CU-13) y, pendiente, tipos de servicio (CU-14)
├── ordenes/     pendiente (CU-06, CU-07, CU-08, CU-11)
├── evidencia/   pendiente (fotos, ver ADR 0007)
├── sync/        pendiente (CU-10, CU-12)
└── comun/       errores, paginación, seguridad y configuración
```

Cada paquete tiene su `package-info.java` con los CU que cubre. Hoy tienen código `auth`, `clientes`, `catalogo` y `comun`; `equipos`, `ordenes`, `evidencia` y `sync` solo tienen el `package-info.java`.

Dentro de cada módulo:

- `XxxController` → `XxxService` → `XxxRepository`, con DTOs en `dto/` (`CategoriaRequest`, `CategoriaResponse`). Las entidades JPA nunca salen por la API.
- Los controllers son finos: reciben, validan con `@Valid` y delegan. Ejemplo: `catalogo/CategoriaController.java`.
- Las reglas de negocio van en el service o en la entidad, en un solo lugar. Ejemplo: `Categoria.definirAtributos()` aplica todas las reglas de la lista de datos de CU-13.
- Lo que comparten todos los módulos va en `comun/`: `NegocioException` y `ManejadorErrores` (ADR 0003), `PaginaRequest`/`PaginaResponse` (ADR 0003), `SeguridadConfig` (ADR 0002) y `FieldflowProperties`.
- El esquema lo maneja Flyway (`backend/src/main/resources/db/migration/V1__...` a `V5__...`); Hibernate solo valida (`ddl-auto: validate` en `application.yml`). Una migración ya mergeada no se edita: se agrega una nueva.

## Alternatives considered

| Opción | Por qué no |
|---|---|
| Paquetes por capa técnica (`controllers/`, `services/`, `repositories/`) | Una funcionalidad queda repartida en varias carpetas y es más difícil ver qué toca cada CU. `CLAUDE.md` pide paquetes por dominio. |
| Puertos y adaptadores (hexagonal), con el modelo de dominio separado de las entidades JPA | `CLAUDE.md` lo descarta de forma explícita: "Para este alcance suma código sin aportar". Duplicaría cada entidad y su mapeo sin una segunda tecnología de persistencia a la vista. |
| Varios servicios (por ejemplo, uno para la sincronización del celular) | Más despliegues, más memoria y transacciones distribuidas entre la OT y su evidencia, en un plan gratuito con poca RAM y un equipo chico. |

## Consequences

- **Good:** un solo despliegue y una sola base; las reglas que cruzan dominios (crear y finalizar una OT) pueden ir en una transacción.
- **Good:** cada CU se ubica por su paquete y su `package-info.java`.
- **Good:** el formato de errores, la paginación y la seguridad se escriben una vez en `comun/` y todos los módulos los reutilizan.
- **Bad:** los límites entre módulos son solo de paquete; nada impide que un módulo use el repositorio de otro. Se cuida en la revisión de los PR.
- **Bad:** hay piezas chicas repetidas mientras las usa un solo módulo, por ejemplo `clientes/dto/Recorte.java` y `catalogo/dto/Recorte.java`. Pasan a `comun/` cuando hace falta compartirlas.
- **Follow-ups:** `CategoriaService.equiposActivos()` devuelve siempre 0 hasta que exista `equipos/` (CU-04); es el único lugar a reemplazar. El `package-info.java` de `evidencia/` todavía habla de "URLs firmadas de R2", que ya no es la decisión (ver ADR 0007).
