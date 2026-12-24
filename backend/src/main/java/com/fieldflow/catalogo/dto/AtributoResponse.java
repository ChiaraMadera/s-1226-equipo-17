package com.fieldflow.catalogo.dto;

import java.util.List;
import java.util.UUID;

import com.fieldflow.catalogo.AtributoCategoria;
import com.fieldflow.catalogo.TipoDato;

/** Un dato activo de la categoría (CU-13): { id, nombre, tipoDato, unidad, opciones, obligatorio, posicion }. */
public record AtributoResponse(UUID id, String nombre, TipoDato tipoDato, String unidad, List<String> opciones,
        boolean obligatorio, int posicion) {

    public static AtributoResponse de(AtributoCategoria a) {
        return new AtributoResponse(a.getId(), a.getNombre(), a.getTipoDato(), a.getUnidad(), a.getOpciones(),
                a.isObligatorio(), a.getPosicion());
    }
}
