-- CU-06: órdenes de trabajo (OT), con los ítems del checklist copiados del tipo de servicio y los eventos de estado.
-- Una OT no se da de baja: no lleva activo. creada_en y creada_por registran quién la creó y cuándo.

-- numero: correlativo, lo da esta secuencia (nunca max()+1), así dos creaciones simultáneas no lo repiten.
CREATE SEQUENCE ordenes_trabajo_numero_seq START WITH 1 INCREMENT BY 1;

-- fotos_*_minimas: copia de las del tipo de servicio al crear la OT; si la plantilla cambia después, la OT no.
-- version: control optimista de JPA (@Version), expuesto como "version" en la API.
CREATE TABLE ordenes_trabajo (
    id                    UUID          PRIMARY KEY,
    numero                BIGINT        NOT NULL,
    equipo_id             UUID          NOT NULL REFERENCES equipos (id),
    tipo_servicio_id      UUID          NOT NULL REFERENCES tipos_servicio (id),
    tecnico_id            UUID          REFERENCES usuarios (id),
    estado                VARCHAR(20)   NOT NULL
        CHECK (estado IN ('PENDIENTE', 'ASIGNADA', 'EN_EJECUCION', 'FINALIZADA')),
    fecha_programada      DATE          NOT NULL,
    instrucciones         VARCHAR(2000),
    fotos_antes_minimas   INTEGER       NOT NULL CHECK (fotos_antes_minimas >= 0),
    fotos_despues_minimas INTEGER       NOT NULL CHECK (fotos_despues_minimas >= 0),
    creada_por            UUID          NOT NULL REFERENCES usuarios (id),
    creada_en             TIMESTAMPTZ   NOT NULL DEFAULT now(),
    iniciada_en           TIMESTAMPTZ,
    finalizada_en         TIMESTAMPTZ,
    version               BIGINT        NOT NULL DEFAULT 0
);

ALTER SEQUENCE ordenes_trabajo_numero_seq OWNED BY ordenes_trabajo.numero;

CREATE UNIQUE INDEX ordenes_trabajo_numero_unico ON ordenes_trabajo (numero);
-- Las OT se buscarán por equipo (historial, CU-09), por técnico (Mis OT, CU-10) y por estado (listado, CU-08).
CREATE INDEX ordenes_trabajo_equipo_id ON ordenes_trabajo (equipo_id);
CREATE INDEX ordenes_trabajo_tecnico_id ON ordenes_trabajo (tecnico_id);
CREATE INDEX ordenes_trabajo_estado ON ordenes_trabajo (estado);

-- Ítems del checklist de cada OT: copia de tipos_servicio.items al crearla, sin respuestas. Las respuestas (CU-11, CU-12)
-- van en la columna de su tipo: valor_si_no (SI_NO), valor_opcion (OPCION), valor_numero (NUMERO) o valor_texto (TEXTO,
-- hasta 200 caracteres); respondido_en es la hora del celular.
CREATE TABLE items_orden (
    id             UUID         PRIMARY KEY,
    orden_id       UUID         NOT NULL REFERENCES ordenes_trabajo (id),
    posicion       INTEGER      NOT NULL CHECK (posicion >= 1),
    texto          VARCHAR(200) NOT NULL,
    tipo_respuesta VARCHAR(10)  NOT NULL CHECK (tipo_respuesta IN ('SI_NO', 'OPCION', 'NUMERO', 'TEXTO')),
    opciones       JSONB        CHECK (opciones IS NULL OR jsonb_typeof(opciones) = 'array'),
    unidad         VARCHAR(20),
    obligatorio    BOOLEAN      NOT NULL,
    valor_si_no    BOOLEAN,
    valor_opcion   VARCHAR(60),
    valor_numero   NUMERIC,
    valor_texto    VARCHAR(200),
    respondido_en  TIMESTAMPTZ,
    CONSTRAINT items_orden_posicion_unica UNIQUE (orden_id, posicion)
);

-- Línea de estados de cada OT. El primer evento tiene estado_anterior vacío (NULL).
CREATE TABLE eventos_orden (
    id              UUID        PRIMARY KEY,
    orden_id        UUID        NOT NULL REFERENCES ordenes_trabajo (id),
    estado_anterior VARCHAR(20) CHECK (estado_anterior IN ('PENDIENTE', 'ASIGNADA', 'EN_EJECUCION', 'FINALIZADA')),
    estado_nuevo    VARCHAR(20) NOT NULL
        CHECK (estado_nuevo IN ('PENDIENTE', 'ASIGNADA', 'EN_EJECUCION', 'FINALIZADA')),
    usuario_id      UUID        NOT NULL REFERENCES usuarios (id),
    ocurrido_en     TIMESTAMPTZ NOT NULL
);

CREATE INDEX eventos_orden_orden_id ON eventos_orden (orden_id);
