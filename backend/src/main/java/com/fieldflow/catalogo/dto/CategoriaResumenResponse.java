package com.fieldflow.catalogo.dto;

import java.util.UUID;

import com.fieldflow.catalogo.Categoria;

/** Elemento de la lista de categorías (CU-13): { id, nombre, activo, cantidadEquipos }. */
public record CategoriaResumenResponse(UUID id, String nombre, boolean activo, long cantidadEquipos) {

    public static CategoriaResumenResponse de(Categoria c, long cantidadEquipos) {
        return new CategoriaResumenResponse(c.getId(), c.getNombre(), c.isActivo(), cantidadEquipos);
    }
}
