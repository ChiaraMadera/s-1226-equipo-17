-- CU-13: categorías de ejemplo con las que arranca el sistema. Se editan y se dan de baja como cualquier otra.
-- Ids fijos para poder referenciarlas.
INSERT INTO categorias (id, nombre) VALUES
    ('0c13a000-0000-4000-8000-000000000001', 'Maquinaria pesada'),
    ('0c13a000-0000-4000-8000-000000000002', 'Climatización');

INSERT INTO atributos_categoria (id, categoria_id, nombre, tipo_dato, unidad, opciones, obligatorio, posicion) VALUES
    ('0c13b000-0000-4000-8000-000000000101', '0c13a000-0000-4000-8000-000000000001',
        'Horómetro', 'NUMERO', 'h', NULL, TRUE, 1),
    ('0c13b000-0000-4000-8000-000000000102', '0c13a000-0000-4000-8000-000000000001',
        'Combustible', 'LISTA', NULL, '["Diésel", "Nafta", "Eléctrico"]', FALSE, 2),
    ('0c13b000-0000-4000-8000-000000000103', '0c13a000-0000-4000-8000-000000000001',
        'Fecha de fabricación', 'FECHA', NULL, NULL, FALSE, 3),
    ('0c13b000-0000-4000-8000-000000000201', '0c13a000-0000-4000-8000-000000000002',
        'Frigorías', 'NUMERO', 'frig/h', NULL, TRUE, 1),
    ('0c13b000-0000-4000-8000-000000000202', '0c13a000-0000-4000-8000-000000000002',
        'Refrigerante', 'LISTA', NULL, '["R-410A", "R-32", "R-22"]', FALSE, 2),
    ('0c13b000-0000-4000-8000-000000000203', '0c13a000-0000-4000-8000-000000000002',
        'Ubicación', 'TEXTO', NULL, NULL, FALSE, 3);
