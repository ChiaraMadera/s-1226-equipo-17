---
title: 0005 — Trabajo sin conexión con IndexedDB (Dexie) y una cola de acciones
owner: TBD
sources:
  - frontend/src/db/db.ts
  - frontend/src/sync/cola.ts
  - frontend/src/sync/cola.test.ts
  - frontend/src/features/auth/cierreSesion.ts
  - frontend/src/features/auth/sesion.ts
  - frontend/vite.config.ts
  - frontend/src/test/setup.ts
  - backend/src/main/java/com/fieldflow/sync/package-info.java
  - CLAUDE.md
status: current
---

# 0005. Trabajo sin conexión con IndexedDB (Dexie) y una cola de acciones

- **Status:** accepted — **Aceptada, pendiente de implementar.** Existe solo el esqueleto (base local, cola y service worker). La descarga, la ejecución y el envío llegan con [CU-10](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/10), [CU-11](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/11) y [CU-12](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/12).
- **Deciders:** Equipo 17 (scaffolding, PR #16; reglas en `CLAUDE.md`, "Trabajo sin conexión")
- **Affects:** frontend (PWA del técnico), backend (`sync/`, pendiente)

## Context

El técnico trabaja donde muchas veces no hay señal. Los issues lo piden así:

- [CU-10](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/10): para descargar las OT hace falta conexión, pero lo ya descargado se ve sin ella.
- [CU-11](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/11): toda la ejecución funciona sin conexión, se guarda en el celular en el momento y no llama a la API.
- [CU-12](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/12): al volver la señal, la app envía cada OT en un orden fijo (inicio, respuestas, observaciones, fotos, finalización), con envíos idempotentes y un resultado por acción.
- [CU-01](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/1): cerrar sesión con datos sin subir no los borra, y una sesión vencida sin conexión deja seguir trabajando.

Lo que los issues no cuentan: dónde se guardan los datos en el navegador, quién habla con la API y cómo se ordena lo pendiente.

## Decision

- **Los datos del técnico van en IndexedDB, a través de [Dexie](https://dexie.org/).** `frontend/src/db/db.ts` define la base `fieldflow` (versión 1) con dos tablas:
  - `ordenes` (`OtLocal`): la OT descargada, con `estadoLocal` = `PENDIENTE_DE_SUBIR`, `SINCRONIZADA`, `CON_CONFLICTO` o `CON_ERROR` (los estados locales de `CLAUDE.md`). El campo `datos` todavía es `unknown`: se tipa en CU-10.
  - `cola` (`AccionPendiente`): cada acción hecha sin conexión, con un `id` UUID generado en el celular (la clave de idempotencia), la OT, el `tipo` (`INICIO`, `RESPUESTAS`, `OBSERVACIONES`, `FOTO`, `FINALIZACION`), el `payload` y `creadaEn` con la hora del celular.
- **Las pantallas del técnico leen y escriben solo en IndexedDB.** El módulo `frontend/src/sync/` es el único que habla con el servidor. Hoy `sync/cola.ts` tiene `encolar()`, `pendientesDe(otId)` (en el orden en que se hicieron) y `cantidadPendientes()`. El envío al servidor **no existe todavía** (CU-12).
- **El service worker guarda solo la app** (HTML, JS, CSS, íconos), con `vite-plugin-pwa` en `frontend/vite.config.ts`. No guarda respuestas de la API: `navigateFallbackDenylist: [/^\/api\//]`.
- **La sesión no es parte de la base local:** va en `localStorage` (`features/auth/sesion.ts`, ADR 0002). Un token vencido no se borra; al sincronizar la API va a responder `401` y la app tiene que pedir iniciar sesión sin borrar nada.
- **Cerrar sesión respeta lo pendiente** (`features/auth/cierreSesion.ts`): con acciones en la cola, solo descarta el token y los datos quedan en el celular; sin acciones, borra las OT locales dentro de una transacción que vuelve a contar la cola, para no borrar algo encolado a último momento.
- En el backend, el paquete `com.fieldflow.sync` existe solo con su `package-info.java`: la recepción de las acciones es **pendiente** (CU-10, CU-12).

## Alternatives considered

| Opción | Por qué no |
|---|---|
| Guardar las respuestas de la API en la caché del service worker | `CLAUDE.md` lo descarta: "Los datos no los guarda el service worker, sino IndexedDB". La caché sirve para leer, no para registrar lo que el técnico hace sin conexión, y no permite consultar la cola por OT. |
| `localStorage` para las OT y la cola | Solo guarda texto, es síncrono, tiene poco espacio y no tiene índices ni transacciones. Las fotos y la cola por OT no entran bien. Se usa solo para la sesión. |
| IndexedDB sin librería | La API nativa usa eventos y callbacks. Dexie ofrece tablas tipadas (`EntityTable`), índices, consultas (`where('otId').equals(...).sortBy('creadaEn')`), transacciones y versiones de esquema con menos código. Está en el stack de `CLAUDE.md`. |
| Que las pantallas llamen a la API cuando hay señal y usen la base local solo sin ella | Dos caminos para cada acción, y el orden de envío y la idempotencia que pide CU-12 se repartirían entre pantallas. Con un solo camino (pantalla → IndexedDB → `sync/` → API) el comportamiento es igual con y sin señal. |

## Consequences

- **Good:** el esquema local, la cola y el cierre de sesión seguro ya existen y están probados en Node con `fake-indexeddb` (`frontend/src/test/setup.ts`): `sync/cola.test.ts` y `features/auth/cierreSesion.test.ts`.
- **Good:** como cada acción tiene un UUID del celular, reenviar es seguro si el backend aplica la idempotencia que pide CU-12.
- **Good:** la app abre sin señal y lo descargado se puede usar sin depender de la red.
- **Bad:** hay dos lugares de almacenamiento en el navegador (IndexedDB para los datos, `localStorage` para la sesión) y la app tiene que mantenerlos coherentes.
- **Bad:** cada cambio del esquema local necesita una nueva `this.version(n)` en `db.ts` que migre los datos de los celulares que ya tienen la versión anterior.
- **Bad:** el navegador puede borrar IndexedDB si falta espacio. CU-11 define el aviso "No se pudo guardar. Libera espacio e intenta de nuevo." para cuando falla el guardado; no hay más protección que esa.
- **Follow-ups (pendientes):**
  - CU-10: descarga de "Mis OT" y tipado de `OtLocal.datos`.
  - CU-11: asistente de 7 pasos que escribe en IndexedDB y retoma en el mismo paso.
  - CU-12: envío por OT en el orden fijo, detención ante el primer fallo de esa OT, manejo del `401` y del `403 ORDEN_NO_ASIGNADA`, y los endpoints de `/api/mis-ordenes/**` en `com.fieldflow.sync` y `com.fieldflow.ordenes`. Las fotos siguen el ADR 0007.
  - Las notas de voz y la firma que menciona CU-12 son propuesta; `TipoAccion` no las incluye.
