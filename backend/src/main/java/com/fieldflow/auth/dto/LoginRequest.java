package com.fieldflow.auth.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Un email en blanco recibe solo "El email es obligatorio." ({@link EmailValido} lo deja pasar); un email
 * mal formado o de más de 160 caracteres recibe "El email no es válido." aunque la contraseña también falle.
 */
public record LoginRequest(
        @NotBlank(message = "El email es obligatorio.")
        @EmailValido
        String email,

        @NotBlank(message = "La contraseña es obligatoria.")
        @MaximoBytesUtf8(value = LoginRequest.MAXIMO_BYTES_PASSWORD, message = "La contraseña es obligatoria.")
        String password) {

    /** BCrypt solo usa los primeros 72 bytes de la contraseña. */
    public static final int MAXIMO_BYTES_PASSWORD = 72;
}
