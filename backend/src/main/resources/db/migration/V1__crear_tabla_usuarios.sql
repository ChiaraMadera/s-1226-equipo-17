-- CU-01: usuarios del sistema (ADMIN y TECNICO).
CREATE TABLE usuarios (
    id            UUID         PRIMARY KEY,
    nombre        VARCHAR(120) NOT NULL,
    email         VARCHAR(160) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    rol           VARCHAR(20)  NOT NULL CHECK (rol IN ('ADMIN', 'TECNICO')),
    activo        BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- El login es por email sin distinguir mayúsculas.
CREATE UNIQUE INDEX usuarios_email_unico ON usuarios (lower(email));
