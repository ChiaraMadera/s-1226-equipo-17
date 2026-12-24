package com.fieldflow.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** CU-05. Un campo en blanco recibe solo el mensaje de obligatorio. */
public record CrearTecnicoRequest(
        @NotBlank(message = "El nombre es obligatorio.")
        @Size(max = 120, message = "El nombre no puede superar 120 caracteres.")
        String nombre,

        @NotBlank(message = "El email es obligatorio.")
        @EmailValido
        String email,

        @NotBlank(message = "La contraseña es obligatoria.")
        @PasswordValida
        String password) {
}
