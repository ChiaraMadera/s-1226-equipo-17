# FieldFlow · Frontend

App React (Vite + TypeScript) con dos áreas: panel del administrador (`/admin`) y PWA del técnico (`/tecnico`).

```bash
cp .env.example .env
npm install
npm run dev      # http://localhost:5173
npm test         # tests con Vitest
npm run build    # build de producción (incluye el service worker)
```

## Tests E2E (Playwright)

Los tests de `e2e/` recorren la app en Chromium contra el backend real y una base de prueba:
login del admin → crear cliente → detalle → crear, editar y dar de baja una sede → dar de baja el cliente;
categorías de equipo (CU-13): crear una con datos, editarla (reordenar, quitar y agregar datos) y darla de baja;
tipos de servicio (CU-14): crear uno con su checklist en una categoría nueva, editarlo, clonarlo y dar de baja los dos;
equipos (CU-04): con una categoría, un cliente y una sede nuevos, abrir el detalle de la sede, crear un equipo con los
datos de su categoría, editarlo y darlo de baja;
y login con credenciales malas. Cada corrida usa nombres (y códigos de equipo) con la hora, así que se pueden repetir contra la misma base.
En CI corren en el job `e2e` de `.github/workflows/ci.yml`.

```bash
# 1. Postgres de prueba (usar otro puerto si 55434 está ocupado)
docker run -d --rm --name ff-e2e -e POSTGRES_DB=fieldflow -e POSTGRES_USER=fieldflow \
  -e POSTGRES_PASSWORD=fieldflow -p 127.0.0.1:55434:5432 postgres:17

# 2. Backend (en otra terminal). Valores solo de prueba; el admin inicial se crea si la base no tiene usuarios.
cd backend
DB_URL=jdbc:postgresql://localhost:55434/fieldflow \
JWT_SECRETO=un-secreto-de-prueba-de-al-menos-32-bytes \
ADMIN_INICIAL_EMAIL=admin@fieldflow.local ADMIN_INICIAL_PASSWORD=admin12345 \
./mvnw spring-boot:run

# 3. Frontend (en otra terminal) apuntando al backend
cd frontend
VITE_API_URL=http://localhost:8080 npx vite --port 5173 --strictPort

# 4. Tests (la primera vez: npx playwright install chromium)
cd frontend
npm run test:e2e

# 5. Al terminar
docker stop ff-e2e
```

Variables opcionales de los tests: `E2E_BASE_URL` (por defecto `http://localhost:5173`),
`E2E_ADMIN_EMAIL` y `E2E_ADMIN_PASSWORD` (por defecto, los del admin inicial de arriba).
`npm test` (Vitest) no corre los tests de `e2e/`.

Estructura y reglas: ver `CLAUDE.md` en la raíz del repo.
