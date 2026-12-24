package com.fieldflow.clientes.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Datos de crear y editar una sede (CU-03). El cliente no viaja en el cuerpo: viene de la ruta.
 * Un nombre o una dirección en blanco reciben solo el mensaje de obligatorio ({@link MaximoCaracteres}
 * los deja pasar). Los campos de contacto son opcionales: null, vacío o en blanco cuentan como ausentes (null).
 * Los textos se recortan antes de validar (constructor compacto), así se valida lo mismo que se guarda.
 */
public record SedeRequest(
        @NotBlank(message = "El nombre es obligatorio.")
        @MaximoCaracteres(value = 120, message = "El nombre no puede superar 120 caracteres.")
        String nombre,

        @NotBlank(message = "La dirección es obligatoria.")
        @MaximoCaracteres(value = 240, message = "La dirección no puede superar 240 caracteres.")
        String direccion,

        @Size(max = 120, message = "El nombre de contacto no puede superar 120 caracteres.")
        String contactoNombre,

        /** Vacío, o entre 6 y 40 caracteres entre dígitos, espacios, {@code + - ( )}. */
        @Pattern(regexp = "|[0-9 +()\\-]{6,40}", message = "El teléfono de contacto no es válido.")
        String contactoTelefono) {

    public SedeRequest {
        nombre = Recorte.obligatorio(nombre);
        direccion = Recorte.obligatorio(direccion);
        contactoNombre = Recorte.opcional(contactoNombre);
        contactoTelefono = Recorte.opcional(contactoTelefono);
    }
}
