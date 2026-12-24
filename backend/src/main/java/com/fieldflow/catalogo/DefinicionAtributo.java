package com.fieldflow.catalogo;

import java.util.List;
import java.util.UUID;

/**
 * Un dato tal como lo pide el administrador al crear o editar una categoría (CU-13), ya validado. {@code id} null
 * crea un dato nuevo; con valor modifica ese dato de la categoría.
 */
public record DefinicionAtributo(UUID id, String nombre, TipoDato tipo, String unidad, List<String> opciones,
        boolean obligatorio) {
}
