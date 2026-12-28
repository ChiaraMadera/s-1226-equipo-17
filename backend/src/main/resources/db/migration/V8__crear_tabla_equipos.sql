-- CU-04: equipos de cada sede. Un equipo no cambia nunca de sede ni de categoría. Baja lógica.
-- codigo: se guarda en mayúsculas y es único en todo el sistema (también entre los equipos dados de baja).
-- atributos: valores de los datos de la categoría (JSONB), con clave = id del dato (atributos_categoria.id) y valor
-- un número (NUMERO) o un texto (TEXTO, FECHA AAAA-MM-DD, LISTA). Un dato sin valor no tiene clave. Los valores de
-- un dato que se quita de la categoría se conservan (ADR 0004). Las reglas de cada valor las valida la API.
CREATE TABLE equipos (
    id           UUID         PRIMARY KEY,
    sede_id      UUID         NOT NULL REFERENCES sedes (id),
    categoria_id UUID         NOT NULL REFERENCES categorias (id),
    codigo       VARCHAR(40)  NOT NULL,
    nombre       VARCHAR(120) NOT NULL,
    marca        VARCHAR(80),
    modelo       VARCHAR(80),
    numero_serie VARCHAR(80),
    atributos    JSONB        NOT NULL DEFAULT '{}' CHECK (jsonb_typeof(atributos) = 'object'),
    activo       BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX equipos_codigo_unico ON equipos (codigo);

-- Los equipos se listan siempre por sede; la categoría cuenta sus equipos activos (CU-13).
CREATE INDEX equipos_sede_id ON equipos (sede_id);
CREATE INDEX equipos_categoria_id ON equipos (categoria_id);
