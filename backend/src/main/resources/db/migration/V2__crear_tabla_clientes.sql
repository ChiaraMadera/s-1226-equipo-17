-- CU-02: clientes. Se crea junto con CU-03 porque las sedes cuelgan de un cliente.
CREATE TABLE clientes (
    id        UUID         PRIMARY KEY,
    nombre    VARCHAR(160) NOT NULL,
    email     VARCHAR(160),
    telefono  VARCHAR(40),
    activo    BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en TIMESTAMPTZ  NOT NULL DEFAULT now()
);
