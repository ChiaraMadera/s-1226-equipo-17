package com.fieldflow.catalogo.dto;

import java.util.List;

import com.fieldflow.clientes.dto.MaximoCaracteres;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Datos de crear y editar una categoría (CU-13). {@code atributos} es la lista completa de datos activos en el orden
 * en que se piden; omitirla equivale a una lista vacía. Un nombre en blanco recibe solo el mensaje de obligatorio.
 * Los nombres de datos repetidos (sin distinguir mayúsculas) y los ids repetidos los informa
 * {@link AtributosSinRepetir} en {@code atributos[n].nombre} y {@code atributos[n].id}. El nombre único entre las
 * categorías activas lo verifica el servicio (409 CATEGORIA_DUPLICADA).
 */
@AtributosSinRepetir
public record CategoriaRequest(
        @NotBlank(message = "El nombre es obligatorio.")
        @MaximoCaracteres(value = 80, message = "El nombre no puede superar 80 caracteres.")
        String nombre,

        @Size(max = CategoriaRequest.MAXIMO_DATOS, message = "Una categoría admite hasta 15 datos.")
        List<@Valid AtributoRequest> atributos) {

    public static final int MAXIMO_DATOS = 15;

    public CategoriaRequest {
        nombre = Recorte.obligatorio(nombre);
        atributos = Recorte.lista(atributos);
    }
}
