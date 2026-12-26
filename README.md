# FieldFlow

Sistema de gestión de servicios técnicos en campo. Simulación laboral de No Country (equipo 17, 5 semanas).

**Problema:** la empresa no puede reconstruir qué pasó con cada trabajo, porque la información queda repartida y la evidencia se pierde o se asocia mal.

**Objetivo:** que en el detalle de una orden de trabajo (OT) se vea, en una sola pantalla, el cliente, la sede, el equipo, el técnico, el estado, el checklist, las fotos, las observaciones, la conformidad, la línea de estados y el historial del equipo ([CU-08](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/8)).

Qué está hecho y qué falta: [docs/alcance.md](docs/alcance.md). Índice de toda la documentación: [docs/README.md](docs/README.md).

## Actores

- **Administrador (`ADMIN`):** usa la web de escritorio. Configura categorías y tipos de servicio, carga clientes, sedes, equipos y técnicos, crea y asigna OT y las consulta.
- **Técnico (`TECNICO`):** usa la PWA en el celular. Descarga sus OT, las ejecuta sin conexión y sincroniza.
- **El cliente no es usuario del sistema.** Su conformidad se registra en el celular del técnico.

Hay un solo login: según el rol, la app lleva a `/admin` o a `/tecnico`.

## Stack

| Parte | Tecnología |
| --- | --- |
| Backend | Java 21, Spring Boot 4 (Maven): Web, Data JPA, Validation, Security con JWT (resource server), Actuator, Flyway, springdoc-openapi |
| Base de datos | PostgreSQL 17 (datos variables en columnas `JSONB`) |
| Frontend | React 19, Vite, TypeScript, PWA con `vite-plugin-pwa`, React Router, TanStack Query, react-hook-form + zod, Dexie (IndexedDB) |
| Tests | Backend: JUnit 5, Spring Boot Test y Testcontainers. Frontend: Vitest, Testing Library y Playwright (E2E) |
| Lint | oxlint (frontend) |
| CI | GitHub Actions ([.github/workflows/ci.yml](.github/workflows/ci.yml)): jobs `backend`, `frontend` y `e2e` |

Despliegue previsto: backend en Railway, base en Neon, frontend en Cloudflare Pages y fotos en Cloudflare R2 (ver [CLAUDE.md](CLAUDE.md)).

## Estructura del repo

```
backend/              API en Spring Boot (monolito modular por dominio)
frontend/             app React: panel del admin y PWA del técnico
docs/                 documentación, ADR y wireframes
docker-compose.yml    Postgres para desarrollo local
.github/workflows/    CI
CLAUDE.md             guía de trabajo y convenciones del proyecto
```

## Levantarlo en local

Requisitos: Java 21, Node 22 (la versión del CI) y Docker.

### 1. Base de datos

```bash
docker compose up -d
```

Levanta Postgres 17 en el puerto `5432` con base, usuario y contraseña `fieldflow` (los valores por defecto del backend, solo para desarrollo).

### 2. Backend

El backend lee su configuración de variables de entorno (`backend/src/main/resources/application.yml`). Para desarrollo local alcanza con definir las obligatorias; el resto tiene valores por defecto que apuntan al Postgres de Docker.

| Variable | Para qué | Local |
| --- | --- | --- |
| `JWT_SECRETO` | Firma de los tokens. Al menos 32 bytes | **Obligatoria**: sin ella la app no arranca |
| `ADMIN_INICIAL_EMAIL`, `ADMIN_INICIAL_PASSWORD` | Crean el primer `ADMIN` si la tabla de usuarios está vacía | Necesarias para poder entrar la primera vez |
| `ADMIN_INICIAL_NOMBRE` | Nombre de ese administrador | Opcional (por defecto `Administrador`) |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | Conexión a Postgres | Opcionales (por defecto, el Postgres de `docker compose`) |
| `DB_POOL_SIZE` | Tamaño del pool de Hikari | Opcional (por defecto 5) |
| `JWT_DURACION` | Duración del token | Opcional (por defecto `12h`, propuesta de CU-01) |
| `CORS_ORIGENES` | Dominios del frontend permitidos | Opcional (por defecto `http://localhost:5173`) |
| `CLOUDFLARE_SECRETO` | Encabezado secreto que agrega Cloudflare | Vacía en local: el filtro no se aplica |
| `SWAGGER_HABILITADO` | Publica la especificación OpenAPI | Opcional (por defecto `true`) |
| `PORT` | Puerto HTTP | Opcional (por defecto `8080`) |

Nunca subir valores reales al repo. Con las variables definidas en la terminal:

```bash
cd backend
./mvnw spring-boot:run      # http://localhost:8080
```

- Health check: `GET http://localhost:8080/actuator/health`
- Swagger: `http://localhost:8080/swagger-ui.html`
- Las migraciones de Flyway (`backend/src/main/resources/db/migration`) se aplican solas al arrancar.

### 3. Frontend

El frontend llama a la API en la URL de `VITE_API_URL` (sin barra final). Para el backend local:

```bash
cd frontend
npm install
VITE_API_URL=http://localhost:8080 npm run dev     # http://localhost:5173
```

También se puede copiar `frontend/.env.example` a `frontend/.env` y poner ahí `VITE_API_URL` (ver [frontend/README.md](frontend/README.md)).

## Comandos

| Qué | Comando |
| --- | --- |
| Levantar Postgres local | `docker compose up -d` |
| Backend | `cd backend && ./mvnw spring-boot:run` |
| Tests del backend (los de integración usan Docker) | `cd backend && ./mvnw test` |
| Build y tests del backend, como en el CI | `cd backend && ./mvnw -B verify` |
| Frontend | `cd frontend && npm run dev` |
| Tests del frontend (Vitest) | `cd frontend && npm test` |
| Tests del frontend en modo watch | `cd frontend && npm run test:watch` |
| Tests E2E (Playwright; necesitan backend, frontend y Postgres levantados) | `cd frontend && npm run test:e2e` |
| Lint del frontend | `cd frontend && npm run lint` |
| Build del frontend (incluye el service worker) | `cd frontend && npm run build` |

Cómo preparar los E2E paso a paso: [frontend/README.md](frontend/README.md#tests-e2e-playwright). Estrategia de pruebas: [docs/plan-de-pruebas.md](docs/plan-de-pruebas.md).

## Cómo se trabaja

- **Fuente de verdad:** los issues [CU-01 a CU-14](https://github.com/No-Country-simulation/s-1226-equipo-17/issues) definen cada caso de uso. Si un archivo del repo y un issue no coinciden, manda el issue.
- **Ramas:** una por issue, `tipo/cu-XX-descripcion-corta`, desde `main` y de vuelta por PR (con al menos una aprobación, *Squash and merge*).
- **Commits:** Conventional Commits en español, con el issue al final: `feat: agregar asistente de creación de OT (#6)`.
- **Documentación como código:** la documentación se actualiza en el mismo PR que cambia el comportamiento (ver [docs/README.md](docs/README.md)).

Convenciones completas de código, API y arquitectura: [CLAUDE.md](CLAUDE.md).
