---
title: 0002 — JWT con el resource server de Spring Security y administrador inicial por variables
owner: TBD
sources:
  - backend/src/main/java/com/fieldflow/comun/seguridad/SeguridadConfig.java
  - backend/src/main/java/com/fieldflow/comun/seguridad/OrigenSecretoFilter.java
  - backend/src/main/java/com/fieldflow/comun/config/FieldflowProperties.java
  - backend/src/main/java/com/fieldflow/auth/TokenService.java
  - backend/src/main/java/com/fieldflow/auth/AuthService.java
  - backend/src/main/java/com/fieldflow/auth/AdminInicial.java
  - backend/src/main/resources/application.yml
  - backend/src/main/resources/db/migration/V1__crear_tabla_usuarios.sql
  - frontend/src/features/auth/sesion.ts
  - CLAUDE.md
status: current
---

# 0002. JWT con el resource server de Spring Security y administrador inicial por variables

- **Status:** accepted
- **Deciders:** Equipo 17 (PR #21, [CU-01](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/1))
- **Affects:** backend, frontend, despliegue

## Context

[CU-01](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/1) define el login (`POST /api/auth/login`), la respuesta con `token`, `expiraEn` y `usuario`, el `401 NO_AUTENTICADO` para un token ausente o vencido y el `403 SIN_PERMISO` entre roles. También dice que cerrar sesión **no tiene endpoint**: la app descarta el token. Y que, si la sesión vence sin conexión, el técnico sigue trabajando y recién al sincronizar recibe `401`, sin borrar nada.

Lo que el issue no cuenta:

- cómo se firma y se valida el token;
- cómo se crea el primer administrador: nadie puede crear usuarios sin estar logueado como `ADMIN`, y ningún CU define un registro público.

## Decision

**Token**

- La API no guarda estado: sin sesiones ni CSRF (`SessionCreationPolicy.STATELESS` en `SeguridadConfig`).
- El token es un **JWT firmado con HS256**. Lo emite `auth/TokenService.java` con `sub` = id del usuario, `iat`, `exp` y un claim `rol` (`ADMIN` o `TECNICO`).
- La validación la hace el **resource server de Spring Security** (`spring-boot-starter-oauth2-resource-server` en `backend/pom.xml`), con `NimbusJwtEncoder`/`NimbusJwtDecoder` y una clave simétrica. El decoder exige el claim `exp`: un token sin vencimiento no vale.
- El claim `rol` se convierte en la autoridad `ROLE_ADMIN` o `ROLE_TECNICO` (`convertidorDeRol()`).
- Reglas de acceso, en `SeguridadConfig.filterChain()`:
  - públicos: `/api/auth/**`, `/actuator/health/**` y Swagger (`/v3/api-docs/**`, `/swagger-ui/**`);
  - `/api/mis-ordenes` y `/api/mis-ordenes/**`: solo `TECNICO`;
  - el resto de `/api/**`: solo `ADMIN`.
- En `/api/auth/**` no se lee el encabezado `Authorization` (`resolverSinLogin()`): un token viejo que el navegador todavía manda no convierte el login en un `401 NO_AUTENTICADO`.
- El `401` y el `403` salen con el formato común `{ codigo, mensaje, campos }` (ADR 0003), escritos por `RespuestaError` porque los filtros corren antes que los controllers.
- Configuración (`fieldflow.jwt` en `application.yml`): `JWT_SECRETO` es obligatorio y debe tener al menos 32 bytes; `JWT_DURACION` vale `12h` por defecto (una jornada, "propuesta" en CU-01). Si falta el secreto o la duración no es positiva, **la app no arranca** (`SeguridadConfig.claveJwt()`).
- Las contraseñas se guardan con BCrypt (`passwordEncoder()`). El login responde el mismo `401 CREDENCIALES_INVALIDAS` para email inexistente, contraseña mala o usuario inactivo, y siempre hace una comparación BCrypt (contra `HASH_FICTICIO` si no hay usuario) para que los tres casos tarden lo mismo (`AuthService.login()`).
- En el frontend, `features/auth/sesion.ts` guarda la respuesta del login en `localStorage`. Un token vencido **no se borra**: solo hace que `/login` muestre el formulario, y el técnico sigue trabajando sin conexión (ADR 0005).

**Administrador inicial**

- `auth/AdminInicial.java` corre al arrancar. Si están definidas `ADMIN_INICIAL_EMAIL` y `ADMIN_INICIAL_PASSWORD` (y opcionalmente `ADMIN_INICIAL_NOMBRE`, por defecto "Administrador") **y la tabla `usuarios` está vacía**, crea un `ADMIN` con la contraseña hasheada. Si ya hay usuarios, no hace nada.
- Si las variables están definidas pero el login las rechazaría (email inválido o de más de 160 caracteres, contraseña de más de 72 bytes UTF-8), la app no arranca, haya o no usuarios.

**Capa extra delante de la API** (`comun/seguridad/OrigenSecretoFilter.java`): si `CLOUDFLARE_SECRETO` tiene valor, se rechaza con `403 SIN_PERMISO` todo pedido sin el encabezado `X-Origen-Cloudflare` correcto, salvo el health check. En local queda vacío y el filtro no se aplica. Usarlo en producción depende del dominio propio con proxy de Cloudflare, que es una decisión pendiente del equipo (`CLAUDE.md`).

## Alternatives considered

| Opción | Por qué no |
|---|---|
| Sesión en el servidor (cookie de sesión) | CU-01 pide que cerrar sesión no llame a la API y que el técnico siga trabajando con la sesión vencida sin conexión. Un token autocontenido con `expiraEn` encaja con eso y con una API sin estado detrás de Railway. |
| Filtro JWT escrito a mano con una librería aparte | El resource server de Spring Security ya valida firma, vencimiento y algoritmo, y convierte claims en autoridades. Escribirlo a mano es más código de seguridad propio que revisar. |
| Crear el primer administrador en una migración de Flyway | La contraseña (o su hash) quedaría en el repositorio y sería la misma en todos los entornos. `CLAUDE.md` dice que los secretos nunca van en el repo. Las categorías de ejemplo sí van en una migración (`V5__categorias_de_ejemplo.sql`) porque no son secretas. |
| Endpoint público de registro | Ningún CU lo pide: los técnicos los crea el administrador (CU-05). |

## Consequences

- **Good:** los permisos por rol están en un solo lugar (`SeguridadConfig`) y los controllers no los repiten. Los tests `AuthIntegrationTest` y `SeguridadConfigTest` cubren el `401`, el `403` entre roles y el arranque sin secreto o con duración inválida.
- **Good:** un error de configuración (secreto corto, admin inicial inválido) se detecta al arrancar y no en el primer login (`AdminInicialTest`).
- **Good:** el primer despliegue queda usable sin tocar la base a mano.
- **Bad:** un token emitido no se puede revocar antes de que venza. Dar de baja a un usuario no corta su token actual: el token sigue valiendo hasta su `exp` (12 horas por defecto).
- **Bad:** cambiar `JWT_SECRETO` invalida todos los tokens emitidos.
- **Bad:** las variables `ADMIN_INICIAL_*` quedan definidas en el entorno después del primer arranque. No crean otro admin, pero conviene quitarlas una vez creado.
- **Follow-ups:** los endpoints de `/api/mis-ordenes/**` todavía no existen (CU-10 a CU-12); la regla de acceso ya está puesta.
