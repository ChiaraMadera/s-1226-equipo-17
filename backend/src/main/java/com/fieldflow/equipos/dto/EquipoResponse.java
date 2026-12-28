package com.fieldflow.equipos.dto;

import java.util.List;
import java.util.UUID;

import com.fieldflow.catalogo.TipoDato;
import com.fieldflow.catalogo.dto.CategoriaReferenciaResponse;

/**
 * Forma del equipo en la API (CU-04). {@code atributos} trae todos los datos activos de la categoría, en su orden, con
 * {@code valor} null si no tienen valor. La arma {@code EquipoService}, que conoce los valores guardados.
 */
public record EquipoResponse(
        UUID id,
        UUID sedeId,
        String codigo,
        String nombre,
        String marca,
        String modelo,
        String numeroSerie,
        CategoriaReferenciaResponse categoria,
        List<ValorAtributo> atributos,
        boolean activo) {

    /** Un dato de la categoría con el valor del equipo: { atributoId, nombre, tipoDato, unidad, valor }. */
    public record ValorAtributo(UUID atributoId, String nombre, TipoDato tipoDato, String unidad, Object valor) {
    }
}
