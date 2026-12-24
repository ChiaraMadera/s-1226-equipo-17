package com.fieldflow.auth.dto;

import java.util.UUID;

import com.fieldflow.auth.Usuario;

/** Forma del técnico en la API. Nunca lleva la contraseña ni su hash. */
public record TecnicoResponse(UUID id, String nombre, String email, boolean activo) {

    public static TecnicoResponse de(Usuario u) {
        return new TecnicoResponse(u.getId(), u.getNombre(), u.getEmail(), u.isActivo());
    }
}
