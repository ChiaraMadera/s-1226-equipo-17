-- CU-03: sedes de un cliente. Una sede no se mueve nunca a otro cliente.
CREATE TABLE sedes (
    id                UUID         PRIMARY KEY,
    cliente_id        UUID         NOT NULL REFERENCES clientes (id),
    nombre            VARCHAR(120) NOT NULL,
    direccion         VARCHAR(240) NOT NULL,
    contacto_nombre   VARCHAR(120),
    contacto_telefono VARCHAR(40),
    activo            BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en         TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Las sedes se listan siempre por cliente.
CREATE INDEX sedes_cliente_id ON sedes (cliente_id);
