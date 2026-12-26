---
title: 0006 — Tests de pantalla con Testing Library y E2E con Playwright
owner: TBD
sources:
  - frontend/package.json
  - frontend/vite.config.ts
  - frontend/src/test/setupDom.ts
  - frontend/src/**/*.interaccion.test.tsx
  - frontend/src/test/apiFalsa.ts
  - frontend/playwright.config.ts
  - frontend/e2e/
  - frontend/README.md
  - .github/workflows/ci.yml (job e2e)
  - CLAUDE.md
status: current
---

# 0006. Tests de pantalla con Testing Library y E2E con Playwright

- **Status:** accepted
- **Deciders:** Equipo 17 (tarea `odd/tasks/tests-pantalla-e2e.md`)
- **Affects:** frontend, CI

## Context

`CLAUDE.md` dice que en CRUD e interfaz "no se exige TDD. Las pantallas se prueban a mano". Hasta ahora los tests del frontend corren en Node, sin DOM: prueban esquemas, módulos de API, la cola de IndexedDB (con `fake-indexeddb`) y el HTML inicial de algunas pantallas con `renderToString`.

`renderToString` solo muestra el primer render. No puede hacer clic, escribir, esperar una respuesta de la API ni seguir una navegación. Por eso las revisiones de los PR de CU-01, CU-02, CU-03 y CU-05 dejaron anotada como deuda una serie de comportamientos visibles que nadie probaba automáticamente: errores bajo cada campo, el 401 sobre el formulario del login, el botón "Ingresar" deshabilitado mientras espera, la advertencia al cerrar sesión con datos sin subir, los avisos "Cliente guardado.", "Sede guardada." y "Técnico guardado.", las confirmaciones de baja, la vuelta a una página válida tras una baja y el reinicio de las sedes al pasar de un cliente a otro.

Tampoco hay ninguna prueba que recorra el flujo completo contra el backend real.

## Decision

Vamos a usar dos niveles de prueba nuevos en el frontend:

1. **Tests de pantalla con Testing Library + jsdom**, en Vitest. Usamos `@testing-library/react`, `@testing-library/user-event`, `@testing-library/jest-dom` y `jsdom` como dependencias de desarrollo.
   - Vitest sigue usando `node` como entorno por defecto. Cada test de interacción elige jsdom con el comentario `// @vitest-environment jsdom` en su primera línea. Así los tests actuales (IndexedDB con `fake-indexeddb`, `renderToString`) corren igual que antes.
   - `src/test/setupDom.ts` registra los matchers de jest-dom y, solo cuando hay DOM, desmonta lo renderizado después de cada test.
   - Los archivos se llaman `*.interaccion.test.tsx`. Prueban lo que ve y hace el usuario: buscan por rol, etiqueta y texto, y comparan contra los textos exactos de los issues.
   - La API se simula reemplazando `fetch` (`src/test/apiFalsa.ts`). Nunca se levanta el backend.
   - Las pantallas se montan con el mismo `QueryClient` que la app (`crearQueryClient()` en `src/app/queryClient.ts`), así que los tests también cubren la política de reintentos.
2. **E2E con Playwright** (`@playwright/test`), contra el backend real y una base de prueba:
   - La configuración está en `frontend/playwright.config.ts` y los tests en `frontend/e2e/`. Se corren con `npm run test:e2e`. Vitest excluye `e2e/**`.
   - Hay dos recorridos: el admin inicia sesión, crea un cliente, abre su detalle, crea una sede, la edita, la da de baja y da de baja al cliente (CU-01, CU-02 y CU-03); y un login con credenciales malas muestra "Email o contraseña incorrectos.".
   - No se usa `webServer` de Playwright: Postgres, el backend y el frontend se levantan aparte y Playwright solo corre los tests. `frontend/README.md` explica cómo hacerlo en local (Postgres en Docker, variables del backend y `VITE_API_URL`).
   - En CI corre el job `e2e` de `.github/workflows/ci.yml`: levanta Postgres como servicio, arranca el backend y el frontend, espera a `/actuator/health`, instala solo Chromium y ejecuta `npm run test:e2e`. Si falla, sube el reporte de Playwright y muestra los logs. Los demás jobs no cambian.

Lo que no está en un test de pantalla se sigue probando a mano, como dice `CLAUDE.md`. No es obligatorio hacer TDD en las pantallas: este ADR solo agrega la herramienta para cubrir los comportamientos que los issues piden de forma explícita.

## Alternatives considered

| Opción | Por qué no |
|---|---|
| Cypress (componentes y E2E) | Corre en su propio runner, separado de Vitest, y es más pesado en CI. Playwright alcanza para el E2E y los tests de componentes quedan en Vitest junto al resto. |
| Enzyme | No tiene soporte oficial para React 18 ni para React 19. Además prueba detalles de implementación (estado, instancias) en lugar de lo que ve el usuario. |
| Solo `renderToString` | Ya se usa, pero no permite interactuar, esperar respuestas de la API ni seguir navegaciones. Justo esos son los comportamientos que quedaron como deuda. |

## Consequences

- **Good:** los criterios de aceptación visibles de CU-01, CU-02, CU-03 y CU-05 quedan cubiertos por tests automáticos con los textos exactos de los issues.
- **Good:** los tests existentes no cambian de entorno ni de forma de correr.
- **Good:** sacar el `QueryClient` a `crearQueryClient()` permite que los tests usen la misma configuración que `main.tsx`, sin cambiar el comportamiento.
- **Good:** el flujo principal del admin queda probado de punta a punta contra el backend real en cada PR.
- **Bad:** cada archivo jsdom tarda más en arrancar que uno en node, y suma cuatro dependencias de desarrollo.
- **Bad:** el job `e2e` es el más lento del CI (compila el backend, descarga Chromium y espera a que arranquen los servicios), y Playwright suma otra dependencia de desarrollo.
- **Bad:** hay que acordarse de poner `// @vitest-environment jsdom` en cada test de interacción. Sin el comentario, el test falla porque no hay `document`.
- **Follow-ups:** agregar tests de pantalla para cada pantalla nueva que tenga criterios de aceptación visibles, y sumar recorridos E2E cuando existan los flujos de OT y de la PWA del técnico.
