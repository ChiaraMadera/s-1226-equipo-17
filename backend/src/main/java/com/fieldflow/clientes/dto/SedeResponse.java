package com.fieldflow.clientes.dto;

import java.util.UUID;

import com.fieldflow.clientes.Sede;

/** Forma de la sede en la API (CU-03). */
public record SedeResponse(
        UUID id,
        UUID clienteId,
        String nombre,
        String direccion,
        String contactoNombre,
        String contactoTelefono,
        boolean activo) {

    public static SedeResponse de(Sede s) {
        return new SedeResponse(s.getId(), s.getClienteId(), s.getNombre(), s.getDireccion(), s.getContactoNombre(),
                s.getContactoTelefono(), s.isActivo());
    }
}
