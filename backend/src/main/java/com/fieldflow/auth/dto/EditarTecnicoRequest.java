package com.fieldflow.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** CU-05. Si {@code password} es null o vacía se conserva la actual. */
public record EditarTecnicoRequest(
        @NotBlank(message = "El nombre es obligatorio.")
        @Size(max = 120, message = "El nombre no puede superar 120 caracteres.")
        String nombre,

        @NotBlank(message = "El email es obligatorio.")
        @EmailValido
        String email,

        @PasswordValida(blancoEsValido = false)
        String password) {

    public boolean cambiaPassword() {
        return password != null && !password.isEmpty();
    }
}
