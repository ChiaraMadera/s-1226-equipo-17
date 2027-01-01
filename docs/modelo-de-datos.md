# Modelo de datos de FieldFlow

Este documento describe las tablas que existen **hoy** en PostgreSQL, tal como las crean las migraciones de Flyway de `backend/src/main/resources/db/migration/` (V1 a V9). Lo que todavía no tiene migración está en [Pendiente](#pendiente). La arquitectura general está en [arquitectura.md](arquitectura.md).

## Reglas generales

- **El esquema cambia solo con Flyway.** Hibernate corre con `ddl-auto: validate`: verifica que las entidades coincidan con las tablas, pero no las crea ni las modifica. Una migración ya mergeada no se edita: se agrega una nueva (`V10__...`). Flyway registra lo aplicado en su propia tabla, `flyway_schema_history`.
- **Identificadores:** todas las tablas usan `id UUID` como clave primaria. Los genera la aplicación (`UUID.randomUUID()`), no la base.
- **Bajas lógicas:** las tablas de datos maestros tienen `activo BOOLEAN NOT NULL DEFAULT TRUE`. Dar de baja pone `activo = false`; nunca se borra una fila. Las OT y sus ítems y eventos (V9) no se dan de baja, así que no tienen `activo`.
- **Fechas:** `creado_en TIMESTAMPTZ NOT NULL DEFAULT now()` en las tablas de datos maestros (las OT usan `creada_en`, que también devuelve la API), y la conexión JDBC trabaja en UTC.
- **Nombres:** tablas en plural y columnas en singular, en snake_case.

## Diagrama entidad-relación

```mermaid
erDiagram
    usuarios {
        uuid id PK
        varchar nombre "120, NOT NULL"
        varchar email UK "160, NOT NULL, único por lower(email)"
        varchar password_hash "100, NOT NULL, BCrypt"
        varchar rol "20, ADMIN o TECNICO"
        boolean activo "baja lógica"
        timestamptz creado_en
    }

    clientes {
        uuid id PK
        varchar nombre "160, NOT NULL"
        varchar email "160, opcional"
        varchar telefono "40, opcional"
        boolean activo "baja lógica"
        timestamptz creado_en
    }

    sedes {
        uuid id PK
        uuid cliente_id FK "NOT NULL, no cambia"
        varchar nombre "120, NOT NULL"
        varchar direccion "240, NOT NULL"
        varchar contacto_nombre "120, opcional"
        varchar contacto_telefono "40, opcional"
        boolean activo "baja lógica"
        timestamptz creado_en
    }

    categorias {
        uuid id PK
        varchar nombre UK "80, único por lower(nombre) entre activas"
        boolean activo "baja lógica"
        bigint version "bloqueo optimista"
        timestamptz creado_en
    }

    atributos_categoria {
        uuid id PK
        uuid categoria_id FK "NOT NULL"
        varchar nombre "80, NOT NULL"
        varchar tipo_dato "TEXTO, NUMERO, FECHA o LISTA"
        varchar unidad "20, opcional"
        jsonb opciones "solo en LISTA"
        boolean obligatorio
        integer posicion "orden, desde 1"
        boolean activo "baja lógica"
        timestamptz creado_en
    }

    tipos_servicio {
        uuid id PK
        uuid categoria_id FK "NOT NULL, no cambia"
        varchar nombre "80, único por categoría y lower(nombre) entre activos"
        integer fotos_antes_minimas "1 a 5"
        integer fotos_despues_minimas "1 a 5"
        jsonb items "lista ordenada de ítems del checklist"
        boolean activo "baja lógica"
        bigint version "bloqueo optimista"
        timestamptz creado_en
    }

    equipos {
        uuid id PK
        uuid sede_id FK "NOT NULL, no cambia"
        uuid categoria_id FK "NOT NULL, no cambia"
        varchar codigo UK "40, en mayúsculas, único entre todos"
        varchar nombre "120, NOT NULL"
        varchar marca "80, opcional"
        varchar modelo "80, opcional"
        varchar numero_serie "80, opcional"
        jsonb atributos "valores: clave = id del dato"
        boolean activo "baja lógica"
        timestamptz creado_en
    }

    ordenes_trabajo {
        uuid id PK
        bigint numero UK "correlativo, secuencia ordenes_trabajo_numero_seq"
        uuid equipo_id FK "NOT NULL"
        uuid tipo_servicio_id FK "NOT NULL"
        uuid tecnico_id FK "opcional, usuario TECNICO"
        varchar estado "PENDIENTE, ASIGNADA, EN_EJECUCION o FINALIZADA"
        date fecha_programada
        varchar instrucciones "2000, opcional"
        integer fotos_antes_minimas "copia del tipo de servicio"
        integer fotos_despues_minimas "copia del tipo de servicio"
        uuid creada_por FK "NOT NULL, usuario"
        timestamptz creada_en
        timestamptz iniciada_en "opcional"
        timestamptz finalizada_en "opcional"
        bigint version "bloqueo optimista"
    }

    items_orden {
        uuid id PK
        uuid orden_id FK "NOT NULL"
        integer posicion "desde 1, única por OT"
        varchar texto "200"
        varchar tipo_respuesta "SI_NO, OPCION, NUMERO o TEXTO"
        jsonb opciones "solo en OPCION"
        varchar unidad "20, solo en NUMERO"
        boolean obligatorio
        boolean valor_si_no "respuesta"
        varchar valor_opcion "60, respuesta"
        numeric valor_numero "respuesta"
        varchar valor_texto "200, respuesta"
        timestamptz respondido_en "hora del celular"
    }

    eventos_orden {
        uuid id PK
        uuid orden_id FK "NOT NULL"
        varchar estado_anterior "NULL en el primero"
        varchar estado_nuevo "NOT NULL"
        uuid usuario_id FK "NOT NULL"
        timestamptz ocurrido_en
    }

    clientes ||--o{ sedes : "tiene"
    sedes ||--o{ equipos : "tiene"
    categorias ||--o{ equipos : "clasifica"
    categorias ||--o{ atributos_categoria : "define"
    categorias ||--o{ tipos_servicio : "ofrece"
    equipos ||--o{ ordenes_trabajo : "recibe"
    tipos_servicio ||--o{ ordenes_trabajo : "plantilla de"
    usuarios |o--o{ ordenes_trabajo : "técnico asignado"
    usuarios ||--o{ ordenes_trabajo : "creada por"
    ordenes_trabajo ||--|{ items_orden : "checklist"
    ordenes_trabajo ||--|{ eventos_orden : "línea de estados"
    usuarios ||--o{ eventos_orden : "registra"
```

`usuarios` se relaciona con las OT como técnico asignado (`tecnico_id`), como quien la creó (`creada_por`) y como autor de cada evento de estado (`usuario_id`).

## Tablas

### `usuarios` (V1, CU-01 y CU-05)

Administradores y técnicos. Entidad `com.fieldflow.auth.Usuario`.

- `rol` tiene un `CHECK (rol IN ('ADMIN', 'TECNICO'))`.
- **Índice único `usuarios_email_unico` sobre `lower(email)`:** el email no distingue mayúsculas y no se repite, ni siquiera entre usuarios dados de baja. La aplicación además guarda el email normalizado (sin espacios y en minúsculas) y responde `409 EMAIL_DUPLICADO` antes de llegar al índice.
- `password_hash` guarda solo el hash BCrypt; la contraseña nunca se devuelve.
- Un usuario inactivo no puede iniciar sesión. El primer `ADMIN` lo crea `AdminInicial` al arrancar si la tabla está vacía.
- No se da de baja un técnico con OT sin finalizar asignadas (`409 TECNICO_CON_OT_ABIERTAS`, CU-06 S7). La baja bloquea la fila (`SELECT ... FOR UPDATE`) antes de contar las OT; crear una OT con ese técnico la bloquea con `FOR SHARE` ([ADR 0010](adr/0010-bajas-con-ot-abiertas-y-bloqueos-al-crear-una-ot.md)).

Issues: [CU-01 #1](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/1), [CU-05 #5](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/5).

### `clientes` (V2, CU-02)

Entidad `com.fieldflow.clientes.Cliente`. Solo `nombre` es obligatorio; no hay índices únicos (dos clientes pueden llamarse igual).

Issue: [CU-02 #2](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/2).

### `sedes` (V3, CU-03)

Entidad `com.fieldflow.clientes.Sede`.

- `cliente_id` es clave foránea a `clientes (id)`. Una sede no cambia nunca de cliente: la columna está mapeada con `updatable = false`.
- **Índice `sedes_cliente_id`** (no único), porque las sedes se listan siempre por cliente.
- No se puede crear una sede en un cliente dado de baja (`409 CLIENTE_INACTIVO`).
- No se da de baja una sede con OT sin finalizar en sus equipos (`409 SEDE_CON_OT_ABIERTAS`), ni un cliente con OT sin finalizar en los equipos de cualquiera de sus sedes (`409 CLIENTE_CON_OT_ABIERTAS`) (CU-06 S7). Las dos bajas bloquean su fila (`SELECT ... FOR UPDATE`) antes de contar las OT; crear una OT bloquea la sede y el cliente de su equipo con `FOR SHARE` ([ADR 0010](adr/0010-bajas-con-ot-abiertas-y-bloqueos-al-crear-una-ot.md)).

Issue: [CU-03 #3](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/3).

### `categorias` (V4, CU-13)

Categorías de equipo. Entidad `com.fieldflow.catalogo.Categoria`.

- **Índice único parcial `categorias_nombre_activo_unico` sobre `lower(nombre)` `WHERE activo`:** el nombre no se repite entre las categorías activas, sin distinguir mayúsculas. Una categoría dada de baja libera su nombre.
- `version` es la columna de `@Version` (bloqueo optimista). La protección principal al editar o dar de baja es un bloqueo de escritura sobre la fila (`SELECT ... FOR UPDATE`, ver [arquitectura.md](arquitectura.md#backend-monolito-modular)); `version` queda como respaldo. Ver el [ADR 0004: categorías con datos dinámicos](adr/0004-categorias-con-datos-dinamicos.md).

### `atributos_categoria` (V4, CU-13)

Los "datos del equipo" que define cada categoría. Entidad `com.fieldflow.catalogo.AtributoCategoria`.

- `categoria_id` es clave foránea a `categorias (id)`, con el **índice `atributos_categoria_categoria_id`** (no único).
- `tipo_dato` tiene un `CHECK` con `TEXTO`, `NUMERO`, `FECHA` y `LISTA`.
- `opciones` es `JSONB` (una lista de textos) y solo se usa en los datos `LISTA`.
- `posicion` es el orden en que se piden los datos activos, desde 1.
- Un dato que se quita de la categoría no se borra: queda con `activo = false`, para conservar los valores que ya tengan los equipos. Que no haya dos datos con el mismo nombre en una categoría lo valida la API (`AtributosSinRepetir`); no hay índice único para eso.

Issue: [CU-13 #13](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/13).

### `tipos_servicio` (V6, CU-14)

Tipos de servicio de cada categoría, con la plantilla del checklist y las fotos mínimas. Entidad `com.fieldflow.catalogo.TipoServicio`.

- `categoria_id` es clave foránea a `categorias (id)`, con el **índice `tipos_servicio_categoria_id`** (no único). Un tipo no cambia nunca de categoría (`updatable = false`; la API responde `400` "La categoría no se puede cambiar."). No se crea (ni se clona) un tipo en una categoría dada de baja (`409 CATEGORIA_INACTIVA`).
- **Índice único parcial `tipos_servicio_nombre_activo_unico` sobre `(categoria_id, lower(nombre))` `WHERE activo`:** el nombre no se repite entre los tipos activos de la misma categoría, sin distinguir mayúsculas. En otra categoría sí se puede repetir, y un tipo dado de baja libera su nombre.
- `fotos_antes_minimas` y `fotos_despues_minimas` tienen un `CHECK` de 1 a 5.
- `items` es `JSONB` con la lista completa del checklist en su orden: `[{ "texto", "tipoRespuesta", "opciones", "unidad", "obligatorio" }]`. `tipoRespuesta` es `SI_NO`, `OPCION`, `NUMERO` o `TEXTO`; `opciones` solo en `OPCION` y `unidad` solo en `NUMERO` (si no, `null`). La posición (desde 1) es el lugar en la lista. Editar reemplaza la lista entera. Las reglas de cada ítem las valida la API; la base solo exige que sea una lista (`CHECK (jsonb_typeof(items) = 'array')`). Ver el [ADR 0008](adr/0008-checklist-de-tipos-de-servicio-en-jsonb.md).
- `version` es la columna de `@Version`. Editar y dar de baja cargan la fila con bloqueo de escritura (`SELECT ... FOR UPDATE`, espera máxima 5 s), como en categorías.
- Las OT copian `items` (a `items_orden`) y las fotos mínimas al crearse (CU-06), así que cambiar o dar de baja un tipo no afecta a las OT ya creadas.

Issue: [CU-14 #14](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/14).

### `equipos` (V8, CU-04)

Equipos de cada sede, con los valores de los datos de su categoría. Entidad `com.fieldflow.equipos.Equipo`.

- `sede_id` es clave foránea a `sedes (id)` y `categoria_id` a `categorias (id)`, con los **índices `equipos_sede_id` y `equipos_categoria_id`** (no únicos): los equipos se listan por sede y la categoría cuenta sus equipos activos. Un equipo no cambia nunca de sede ni de categoría (`updatable = false`; la API responde `400` "La categoría no se puede cambiar."). No se crea un equipo en una sede o una categoría dadas de baja (`409 SEDE_INACTIVA`, `409 CATEGORIA_INACTIVA`).
- **Índice único `equipos_codigo_unico` sobre `codigo`:** el código se guarda en mayúsculas y no se repite en todo el sistema, **tampoco entre los equipos dados de baja** (el issue #4 dice "único en todo el sistema" sin limitarlo a los activos). La API responde `409 CODIGO_DUPLICADO` antes de llegar al índice; si dos altas simultáneas pasan esa verificación, el índice rechaza la segunda y se responde el mismo `409`.
- `atributos` es `JSONB` con un objeto `{ "<id del dato>": valor }` (`CHECK (jsonb_typeof(atributos) = 'object')`): un número en los datos `NUMERO` y un texto en `TEXTO`, `FECHA` (`AAAA-MM-DD`) y `LISTA` (una de sus opciones). Un dato sin valor no tiene clave. Las reglas de cada valor las valida la API contra los datos activos de la categoría (`DatosDeEquipo`). Los valores de un dato que la categoría quitó se conservan, también al editar el equipo, y vuelven a verse si el dato se reactiva con su `id` (ADR 0004). Ver el [ADR 0009](adr/0009-valores-de-equipos-en-jsonb-y-bloqueo-de-la-categoria.md).
- Crear un equipo bloquea su categoría (`SELECT ... FOR UPDATE`, espera máxima 5 s), como la baja de la categoría: así nunca queda un equipo activo en una categoría dada de baja (`409 CATEGORIA_CON_EQUIPOS`, CU-13). No tiene `version`: el issue no la pide y la API no la expone.
- No se da de baja un equipo con OT sin finalizar (`409 EQUIPO_CON_OT_ABIERTAS`, CU-06 S7). La baja bloquea la fila (`SELECT ... FOR UPDATE`) antes de contar las OT; crear una OT la bloquea con `FOR SHARE` ([ADR 0010](adr/0010-bajas-con-ot-abiertas-y-bloqueos-al-crear-una-ot.md)).

Issue: [CU-04 #4](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/4).

### `ordenes_trabajo` (V9, CU-06)

Órdenes de trabajo (OT). Entidad `com.fieldflow.ordenes.OrdenTrabajo`. Se crean con `POST /api/ordenes` (solo `ADMIN`); no se dan de baja.

- **`numero`:** correlativo, sale de la secuencia `ordenes_trabajo_numero_seq` (`OrdenTrabajoRepository.siguienteNumero`, `nextval`), nunca de `max()+1`: dos creaciones simultáneas reciben números distintos. El **índice único `ordenes_trabajo_numero_unico`** lo respalda. Si una creación falla después de pedir el número, ese número queda sin usar (puede haber saltos).
- `equipo_id` → `equipos (id)`, `tipo_servicio_id` → `tipos_servicio (id)`, `tecnico_id` → `usuarios (id)` (opcional) y `creada_por` → `usuarios (id)`. **Índices** `ordenes_trabajo_equipo_id`, `ordenes_trabajo_tecnico_id` y `ordenes_trabajo_estado` (no únicos), para el historial del equipo (CU-09), Mis OT (CU-10) y el listado (CU-08).
- `estado` tiene un `CHECK` con `PENDIENTE`, `ASIGNADA`, `EN_EJECUCION` y `FINALIZADA`. Al crearla queda `ASIGNADA` si trae técnico o `PENDIENTE` si no.
- `fotos_antes_minimas` y `fotos_despues_minimas` son **copia** de las del tipo de servicio al crear la OT: si el tipo cambia después, la OT no.
- `creada_en` y `creada_por` registran quién la creó y cuándo; `iniciada_en` y `finalizada_en` quedan vacías hasta CU-11/CU-12.
- `version` es la columna de `@Version`, expuesta como `version` en la API (`0` al crearla).
- Al crear se verifica: equipo, tipo de servicio y técnico existentes (`404 EQUIPO_NO_ENCONTRADO`, `TIPO_SERVICIO_NO_ENCONTRADO`, `TECNICO_NO_ENCONTRADO`), el equipo con su sede y su cliente activos (`409 EQUIPO_INACTIVO`), el tipo activo (`409 TIPO_SERVICIO_INACTIVO`), de la categoría del equipo (`409 TIPO_SERVICIO_NO_APLICA`) y con ítems (`409 TIPO_SERVICIO_SIN_CHECKLIST`), y el técnico activo (`409 TECNICO_INACTIVO`). La fecha programada no puede ser anterior a hoy; "hoy" se calcula con el reloj de la aplicación (`RelojConfig`), en la zona `America/Argentina/Buenos_Aires`: el issue no la define y el equipo decidió esa.
- Crear una OT carga el equipo, su sede, su cliente, el tipo de servicio y el técnico con `SELECT ... FOR SHARE` (espera máxima 5 s), en ese orden, y verifica `activo` con los bloqueos tomados: una baja simultánea de cualquiera de ellos y la creación se esperan, y nunca queda una OT nueva apuntando a algo dado de baja (CU-06 S7, [ADR 0010](adr/0010-bajas-con-ot-abiertas-y-bloqueos-al-crear-una-ot.md)).
- Una OT con estado distinto de `FINALIZADA` impide dar de baja su equipo, su sede, su cliente y su técnico (`409 ..._CON_OT_ABIERTAS`). La consulta es una sola, `OrdenesAbiertas`.

### `items_orden` (V9, CU-06)

El checklist de cada OT. Entidad `com.fieldflow.ordenes.ItemOrden`.

- Al crear la OT se copia cada ítem de `tipos_servicio.items` (texto, tipo de respuesta, opciones, unidad, obligatorio) con su `posicion` desde 1, **sin respuestas**. Restricción única `items_orden_posicion_unica` sobre `(orden_id, posicion)`.
- La respuesta va en la columna de su tipo: `valor_si_no` (`SI_NO`), `valor_opcion` (`OPCION`), `valor_numero` (`NUMERO`) o `valor_texto` (`TEXTO`, hasta 200 caracteres), con `respondido_en` (hora del celular). Las escriben CU-11 y CU-12.

### `eventos_orden` (V9, CU-06)

La línea de estados de cada OT. Entidad `com.fieldflow.ordenes.EventoOrden`. Al crear la OT se registra el primer evento con `estado_anterior` vacío (`NULL`), `estado_nuevo` igual al estado inicial, el usuario que la creó y `ocurrido_en` igual a `creada_en`. **Índice `eventos_orden_orden_id`** (no único).

Issue: [CU-06 #6](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/6).

### Datos iniciales (V5 y V7)

`V5__categorias_de_ejemplo.sql` carga dos categorías de ejemplo con ids fijos, que se editan y se dan de baja como cualquier otra:

| Categoría | Datos (`posicion`: nombre, tipo) |
| --- | --- |
| Maquinaria pesada | 1: Horómetro, `NUMERO` en h, obligatorio · 2: Combustible, `LISTA` · 3: Fecha de fabricación, `FECHA` |
| Climatización | 1: Frigorías, `NUMERO` en frig/h, obligatorio · 2: Refrigerante, `LISTA` · 3: Ubicación, `TEXTO` |

`V7__tipos_servicio_de_ejemplo.sql` carga tres tipos de servicio de ejemplo en esas categorías, con ids fijos (`0c14a000-…`), que se editan y se dan de baja como cualquier otro. Solo los inserta en las categorías de ejemplo que estén activas cuando corre la migración (`INSERT ... SELECT` desde `categorias` con `WHERE activo`): si una ya estaba dada de baja, sus tipos de ejemplo no se crean.

| Tipo de servicio | Categoría | Fotos mínimas (antes / después) | Ítems (en orden) |
| --- | --- | --- | --- |
| Mantenimiento preventivo 250 h | Maquinaria pesada | 1 / 1 | ¿El filtro de aire está limpio? (`SI_NO`) · Presión de aceite (`NUMERO`, psi) · Estado de las correas (`OPCION`: Bueno, Regular, Malo) · Número de serie del filtro instalado (`TEXTO`, opcional) |
| Reparación correctiva | Maquinaria pesada | 2 / 2 | Falla encontrada (`TEXTO`) · ¿Se reemplazaron repuestos? (`SI_NO`) · Horas de trabajo (`NUMERO`, h) · ¿El equipo quedó operativo? (`SI_NO`) |
| Mantenimiento preventivo | Climatización | 1 / 1 | ¿El filtro está limpio? (`SI_NO`) · Presión del refrigerante (`NUMERO`, psi) · Estado del serpentín (`OPCION`: Limpio, Sucio, Dañado) · Temperatura de salida (`NUMERO`, °C, opcional) |

Las migraciones no cargan usuarios: el administrador inicial sale de variables de entorno (`AdminInicial`).

## Datos en el celular (IndexedDB)

Aunque no son tablas de PostgreSQL, el frontend ya define su base local en `frontend/src/db/db.ts` (Dexie, base `fieldflow`, versión 1):

| Tabla | Clave | Índices | Para qué |
| --- | --- | --- | --- |
| `ordenes` | `id` (UUID de la OT) | `numero`, `estadoLocal` | OT descargadas por el técnico y su estado local |
| `cola` | `id` (UUID generado en el celular) | `otId`, `creadaEn` | acciones hechas sin conexión, pendientes de enviar |

Todavía no se usan desde ninguna pantalla: se completan con CU-10 a CU-12 (ver [arquitectura.md](arquitectura.md#flujo-sin-conexión-pendiente-cu-10-a-cu-12) y el [ADR 0005: trabajo sin conexión con IndexedDB](adr/0005-trabajo-sin-conexion-con-indexeddb.md)).

## Pendiente

Estas partes del modelo no tienen migración todavía. Se describen según CLAUDE.md; los campos y reglas exactos los define cada issue, y los nombres de tablas y columnas se fijan al escribir su migración.

| Qué | CU e issue | Qué se sabe hoy |
| --- | --- | --- |
| Historial del equipo | CU-09 [#9](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/9) | Se arma a partir de las OT del equipo. Un equipo dado de baja se sigue consultando (`GET /api/equipos/{id}`), así que su historial seguirá disponible. |
| Asignar y consultar OT | CU-07 [#7](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/7), CU-08 [#8](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/8) | Las tablas ya existen (V9). CU-08 las consulta (`GET /api/ordenes` y `GET /api/ordenes/{ordenId}`); falta la asignación (CU-07). |
| Contenido de la OT | CU-11 [#11](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/11), CU-12 [#12](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/12) | Las respuestas del checklist ya tienen columnas en `items_orden` y los eventos de estado su tabla; faltan observaciones, conformidad (`nombre` o `motivoAusencia`, nunca los dos) y notas de voz. |
| Fotos | CU-12 [#12](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/12), CU-08 [#8](https://github.com/No-Country-simulation/s-1226-equipo-17/issues/8) | El archivo nunca va a la base: la tabla guardará la OT, el momento (`ANTES` o `DESPUES`), la clave del archivo en el almacenamiento y la fecha. El id lo genera el celular. Ver el [ADR 0007](adr/0007-fotos-subidas-al-backend.md). |
