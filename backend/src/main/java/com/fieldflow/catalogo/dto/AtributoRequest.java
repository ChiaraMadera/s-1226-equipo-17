package com.fieldflow.catalogo.dto;

import java.util.List;
import java.util.UUID;

import com.fieldflow.catalogo.TipoDato;
import com.fieldflow.clientes.dto.MaximoCaracteres;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Un dato de equipo dentro de {@link CategoriaRequest} (CU-13). {@code id} null crea un dato nuevo; con valor
 * modifica ese dato de la categoría. {@code tipoDato} llega como texto para poder responder "El tipo de dato no es
 * válido." en {@code atributos[n].tipoDato} en vez de un cuerpo ilegible. Las reglas que dependen del tipo (opciones y
 * unidad) las valida {@link AtributoValido}. Unidad en blanco y lista de opciones vacía cuentan como ausentes.
 */
@AtributoValido
public record AtributoRequest(
        UUID id,

        @NotBlank(message = "El nombre del dato es obligatorio.")
        @MaximoCaracteres(value = 80, message = "El nombre del dato no puede superar 80 caracteres.")
        String nombre,

        String tipoDato,

        String unidad,

        List<String> opciones,

        @NotNull(message = "Indica si el dato es obligatorio.")
        Boolean obligatorio) {

    public AtributoRequest {
        nombre = Recorte.obligatorio(nombre);
        tipoDato = Recorte.obligatorio(tipoDato);
        unidad = Recorte.opcional(unidad);
        opciones = Recorte.opciones(opciones);
    }

    /** El tipo pedido, o null si no es válido. */
    public TipoDato tipo() {
        return TipoDato.desde(tipoDato);
    }
}
