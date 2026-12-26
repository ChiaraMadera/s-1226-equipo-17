-- CU-14: tipos de servicio de ejemplo con los que arranca el sistema, en las categorías de ejemplo de V5. Se editan
-- y se dan de baja como cualquier otro. Ids fijos para poder referenciarlos.
INSERT INTO tipos_servicio (id, categoria_id, nombre, fotos_antes_minimas, fotos_despues_minimas, items) VALUES
    ('0c14a000-0000-4000-8000-000000000001', '0c13a000-0000-4000-8000-000000000001',
        'Mantenimiento preventivo 250 h', 1, 1, '[
            {"texto": "¿El filtro de aire está limpio?", "tipoRespuesta": "SI_NO", "opciones": null, "unidad": null, "obligatorio": true},
            {"texto": "Presión de aceite", "tipoRespuesta": "NUMERO", "opciones": null, "unidad": "psi", "obligatorio": true},
            {"texto": "Estado de las correas", "tipoRespuesta": "OPCION", "opciones": ["Bueno", "Regular", "Malo"], "unidad": null, "obligatorio": true},
            {"texto": "Número de serie del filtro instalado", "tipoRespuesta": "TEXTO", "opciones": null, "unidad": null, "obligatorio": false}
        ]'),
    ('0c14a000-0000-4000-8000-000000000002', '0c13a000-0000-4000-8000-000000000001',
        'Reparación correctiva', 2, 2, '[
            {"texto": "Falla encontrada", "tipoRespuesta": "TEXTO", "opciones": null, "unidad": null, "obligatorio": true},
            {"texto": "¿Se reemplazaron repuestos?", "tipoRespuesta": "SI_NO", "opciones": null, "unidad": null, "obligatorio": true},
            {"texto": "Horas de trabajo", "tipoRespuesta": "NUMERO", "opciones": null, "unidad": "h", "obligatorio": true},
            {"texto": "¿El equipo quedó operativo?", "tipoRespuesta": "SI_NO", "opciones": null, "unidad": null, "obligatorio": true}
        ]'),
    ('0c14a000-0000-4000-8000-000000000003', '0c13a000-0000-4000-8000-000000000002',
        'Mantenimiento preventivo', 1, 1, '[
            {"texto": "¿El filtro está limpio?", "tipoRespuesta": "SI_NO", "opciones": null, "unidad": null, "obligatorio": true},
            {"texto": "Presión del refrigerante", "tipoRespuesta": "NUMERO", "opciones": null, "unidad": "psi", "obligatorio": true},
            {"texto": "Estado del serpentín", "tipoRespuesta": "OPCION", "opciones": ["Limpio", "Sucio", "Dañado"], "unidad": null, "obligatorio": true},
            {"texto": "Temperatura de salida", "tipoRespuesta": "NUMERO", "opciones": null, "unidad": "°C", "obligatorio": false}
        ]');
