package com.fieldflow.clientes;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Sede de un cliente (CU-03). El cliente se fija al crearla y no cambia nunca. */
@Entity
@Table(name = "sedes")
public class Sede {

    @Id
    private UUID id;

    @Column(name = "cliente_id", nullable = false, updatable = false)
    private UUID clienteId;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(nullable = false, length = 240)
    private String direccion;

    @Column(name = "contacto_nombre", length = 120)
    private String contactoNombre;

    @Column(name = "contacto_telefono", length = 40)
    private String contactoTelefono;

    @Column(nullable = false)
    private boolean activo = true;

    protected Sede() {
    }

    public Sede(UUID clienteId, String nombre, String direccion, String contactoNombre, String contactoTelefono) {
        this.id = UUID.randomUUID();
        this.clienteId = clienteId;
        actualizarDatos(nombre, direccion, contactoNombre, contactoTelefono);
    }

    /** PUT reemplaza todos los datos; el cliente y el estado no se tocan. */
    public void actualizarDatos(String nombre, String direccion, String contactoNombre, String contactoTelefono) {
        this.nombre = nombre;
        this.direccion = direccion;
        this.contactoNombre = contactoNombre;
        this.contactoTelefono = contactoTelefono;
    }

    /** Baja lógica; si ya estaba de baja no cambia nada. */
    public void darDeBaja() {
        this.activo = false;
    }

    public UUID getId() {
        return id;
    }

    public UUID getClienteId() {
        return clienteId;
    }

    public String getNombre() {
        return nombre;
    }

    public String getDireccion() {
        return direccion;
    }

    public String getContactoNombre() {
        return contactoNombre;
    }

    public String getContactoTelefono() {
        return contactoTelefono;
    }

    public boolean isActivo() {
        return activo;
    }
}
