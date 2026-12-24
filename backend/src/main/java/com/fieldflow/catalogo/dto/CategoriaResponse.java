package com.fieldflow.catalogo.dto;

import java.util.List;
import java.util.UUID;

import com.fieldflow.catalogo.Categoria;

/** Forma de la categoría en la API (CU-13): { id, nombre, activo, atributos } con solo los datos activos, en orden. */
public record CategoriaResponse(UUID id, String nombre, boolean activo, List<AtributoResponse> atributos) {

    public static CategoriaResponse de(Categoria c) {
        return new CategoriaResponse(c.getId(), c.getNombre(), c.isActivo(),
                c.getAtributosActivos().stream().map(AtributoResponse::de).toList());
    }
}
