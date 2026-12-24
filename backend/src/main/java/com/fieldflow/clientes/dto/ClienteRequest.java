package com.fieldflow.clientes.dto;

import com.fieldflow.auth.dto.EmailValido;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Datos de crear y editar un cliente (CU-02). Un nombre en blanco recibe solo el mensaje de obligatorio
 * ({@link MaximoCaracteres} lo deja pasar). Email y teléfono son opcionales: null, vacío o en blanco cuentan como
 * ausentes (null). Los textos se recortan antes de validar (constructor compacto), así se valida lo mismo que se
 * guarda. El nombre puede repetirse entre clientes.
 */
public record ClienteRequest(
        @NotBlank(message = "El nombre es obligatorio.")
        @MaximoCaracteres(value = 160, message = "El nombre no puede superar 160 caracteres.")
        String nombre,

        /** Formato de email y como máximo 160 caracteres; en blanco es válido. */
        @EmailValido(message = "El email no es válido.")
        String email,

        /** Vacío, o entre 6 y 40 caracteres entre dígitos, espacios, {@code + - ( )}. */
        @Pattern(regexp = "|[0-9 +()\\-]{6,40}", message = "El teléfono no es válido.")
        String telefono) {

    public ClienteRequest {
        nombre = Recorte.obligatorio(nombre);
        email = Recorte.opcional(email);
        telefono = Recorte.opcional(telefono);
    }
}
