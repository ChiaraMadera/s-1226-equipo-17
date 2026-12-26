package com.fieldflow.catalogo.dto;

import java.util.UUID;

import com.fieldflow.catalogo.TipoServicio;

/**
 * Elemento de la lista de tipos de servicio (CU-14): { id, nombre, categoria: { id, nombre }, fotosAntesMinimas,
 * fotosDespuesMinimas, cantidadItems, activo }.
 */
public record TipoServicioResumenResponse(UUID id, String nombre, CategoriaReferenciaResponse categoria,
        int fotosAntesMinimas, int fotosDespuesMinimas, int cantidadItems, boolean activo) {

    public static TipoServicioResumenResponse de(TipoServicio t) {
        return new TipoServicioResumenResponse(t.getId(), t.getNombre(),
                CategoriaReferenciaResponse.de(t.getCategoria()), t.getFotosAntesMinimas(),
                t.getFotosDespuesMinimas(), t.getItems().size(), t.isActivo());
    }
}
