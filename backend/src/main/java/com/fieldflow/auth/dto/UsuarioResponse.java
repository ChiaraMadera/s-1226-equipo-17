package com.fieldflow.auth.dto;

import java.util.UUID;

import com.fieldflow.auth.Rol;
import com.fieldflow.auth.Usuario;

public record UsuarioResponse(UUID id, String nombre, String email, Rol rol) {

    public static UsuarioResponse de(Usuario u) {
        return new UsuarioResponse(u.getId(), u.getNombre(), u.getEmail(), u.getRol());
    }
}
