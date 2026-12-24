-- CU-13: categorías de equipo y los datos (atributos) que define cada una. Baja lógica en las dos tablas.
-- version: control optimista de JPA (@Version), como red de seguridad del bloqueo al editar y dar de baja.
CREATE TABLE categorias (
    id        UUID        PRIMARY KEY,
    nombre    VARCHAR(80) NOT NULL,
    activo    BOOLEAN     NOT NULL DEFAULT TRUE,
    version   BIGINT      NOT NULL DEFAULT 0,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- El nombre es único entre las categorías activas, sin distinguir mayúsculas.
CREATE UNIQUE INDEX categorias_nombre_activo_unico ON categorias (lower(nombre)) WHERE activo;

-- Un dato que se quita de la categoría queda inactivo: los valores ya guardados en los equipos se conservan.
-- posicion es el orden en que se piden los datos activos (desde 1). opciones solo en los datos LISTA.
CREATE TABLE atributos_categoria (
    id           UUID        PRIMARY KEY,
    categoria_id UUID        NOT NULL REFERENCES categorias (id),
    nombre       VARCHAR(80) NOT NULL,
    tipo_dato    VARCHAR(10) NOT NULL CHECK (tipo_dato IN ('TEXTO', 'NUMERO', 'FECHA', 'LISTA')),
    unidad       VARCHAR(20),
    opciones     JSONB,
    obligatorio  BOOLEAN     NOT NULL,
    posicion     INTEGER     NOT NULL,
    activo       BOOLEAN     NOT NULL DEFAULT TRUE,
    creado_en    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX atributos_categoria_categoria_id ON atributos_categoria (categoria_id);
