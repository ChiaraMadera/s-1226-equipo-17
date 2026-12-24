package com.fieldflow.clientes.dto;

import java.util.UUID;

import com.fieldflow.clientes.Cliente;

/** Forma del cliente en la API (CU-02): { id, nombre, email, telefono, activo }. */
public record ClienteResponse(UUID id, String nombre, String email, String telefono, boolean activo) {

    public static ClienteResponse de(Cliente c) {
        return new ClienteResponse(c.getId(), c.getNombre(), c.getEmail(), c.getTelefono(), c.isActivo());
    }
}
