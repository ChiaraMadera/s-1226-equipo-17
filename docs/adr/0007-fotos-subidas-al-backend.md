---
title: 0007 — Fotos subidas al backend, con el almacenamiento detrás de una interfaz (disco local y después R2)
owner: TBD
sources:
  - CLAUDE.md
  - backend/src/main/java/com/fieldflow/evidencia/package-info.java
  - backend/src/main/java/com/fieldflow/comun/seguridad/SeguridadConfig.java
  - backend/src/main/java/com/fieldflow/comun/error/ManejadorErrores.java
  - backend/src/main/resources/application.yml
  - frontend/src/db/db.ts
status: current
---

# 0007. Fotos subidas al backend, con el almacenamiento detrás de una interfaz (disco local y después R2)

- **Status:** accepted — **Aceptada, pendiente de implementar.** No hay código todavía: el paquete `com.fieldflow.evidencia` solo tiene su `package-info.java`. Se implementa con [CU-12](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/12) (subida) y [CU-08](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/8) (consulta).
- **Deciders:** Equipo 17 (cambio de `CLAUDE.md` en el PR #30 y contrato de los issues CU-08 y CU-12)
- **Affects:** backend, frontend (sincronización), despliegue

## Context

La evidencia fotográfica es el centro del problema de FieldFlow: hoy la evidencia "se pierde o se asocia mal" (`CLAUDE.md`). Las fotos se toman sin conexión ([CU-11](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/11)), cada una con un UUID generado en el celular, y se suben al sincronizar.

Los issues ya fijan el contrato:

- [CU-12](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/12): `PUT /api/mis-ordenes/{ordenId}/fotos/{fotoId}` en `multipart/form-data` (partes `datos` y `archivo`), `201` si es nueva y `200` si ya estaba (sin guardar otra copia), `400` si no es JPEG o pasa de 10 por momento, `413 FOTO_DEMASIADO_GRANDE` si supera 1 MB, y `DELETE` para una foto eliminada en el celular.
- [CU-08](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/8): el administrador ve cada foto en `GET /api/fotos/{fotoId}/archivo` (`image/jpeg`), o recibe `404 FOTO_NO_ENCONTRADA`.

Lo que los issues no cuentan: dónde se guarda el archivo, y cómo se prueba y se desarrolla en local sin una cuenta de Cloudflare R2.

## Decision

- **Las fotos nunca van en la base.** La base guarda solo sus datos: OT, momento `ANTES` o `DESPUES`, clave del archivo y fechas (`capturadaEn` del celular y `subidaEn` del servidor).
- **El celular sube cada foto al backend**, con el endpoint de CU-12, y **el administrador las ve a través del backend**, con el de CU-08. El navegador nunca habla con el almacenamiento.
- **El almacenamiento queda detrás de una interfaz** del módulo `evidencia`, con dos implementaciones:
  1. **disco local** primero (desarrollo, tests y la primera versión);
  2. **Cloudflare R2** después (producción).

  El resto del backend solo conoce la interfaz y la clave del archivo.
- Las credenciales de R2 viven solo en el backend, como variables de entorno (`CLAUDE.md`, "Despliegue y seguridad").
- En el celular, la foto se comprime antes de guardarse (máximo 1 MB y 1600 px, propuesta de CU-11) y se sube después de los datos de la OT, en el orden de CU-12 (ADR 0005). En la cola local es una acción de tipo `FOTO` (`frontend/src/db/db.ts`).

## Alternatives considered

| Opción | Por qué no |
|---|---|
| URL firmada de corta duración y subida directa del celular a R2 | Era la decisión anterior de `CLAUDE.md` y se reemplazó en el PR #30. El contrato de CU-12 pide que el servidor responda por cada foto (`201`/`200` según si ya estaba, `400` si no es JPEG o pasa de 10, `413` si pesa más de 1 MB). Con subida directa, el backend no ve el archivo, y esas validaciones y la idempotencia por `fotoId` pasan a depender de un segundo paso de confirmación. |
| Guardar las fotos en PostgreSQL (`bytea`) | `CLAUDE.md`: "nunca en la base". Agranda la base (Neon gratuito) y cada consulta de la OT arrastraría binarios. |
| Escribir directo contra R2, sin interfaz | Obliga a tener R2 configurado para desarrollar y para correr los tests. Con la interfaz, los tests y el entorno local usan disco y R2 se suma sin tocar el resto del código. |

## Consequences

- **Good:** el backend valida tipo, tamaño, cantidad e idempotencia en el mismo pedido y responde con el formato común (ADR 0003). La app sabe el resultado de cada foto.
- **Good:** el bucket de R2 no necesita CORS ni URLs públicas. Las fotos solo se ven con un token de administrador, porque `GET /api/fotos/**` cae en la regla `/api/**` → `ADMIN` de `SeguridadConfig` (ADR 0002).
- **Good:** se puede desarrollar y probar todo sin una cuenta de Cloudflare.
- **Bad:** cada foto pasa dos veces por el backend (al subirla y al verla). Suma tráfico y memoria en el plan gratuito de Railway; el tope de 1 MB por foto de CU-12 lo acota.
- **Bad:** en Railway, sin un volumen configurado, los archivos escritos en el contenedor no sobreviven a un nuevo despliegue. La implementación en disco sirve para local y tests; producción necesita R2 (o un volumen, que habría que decidir).
- **Follow-ups (pendientes, CU-12 y CU-08):**
  - crear la interfaz y sus implementaciones en `com.fieldflow.evidencia`, la tabla de fotos con una migración nueva y los endpoints;
  - configurar el límite de subida (`application.yml` todavía no tiene `spring.servlet.multipart`) y traducir el exceso a `413 FOTO_DEMASIADO_GRANDE`: hoy `ManejadorErrores` no lo maneja y terminaría en `500 ERROR_INTERNO`;
  - corregir el `package-info.java` de `evidencia`, que todavía dice "URLs firmadas de R2 y metadatos (CU-11)";
  - las notas de voz y la firma de CU-12 son propuesta. El issue dice que se guardan en R2 "igual que las fotos"; si se aprueban, usan la misma interfaz.
