package com.fieldflow.clientes;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Cliente (CU-02). Las sedes (CU-03) cuelgan de él. */
@Entity
@Table(name = "clientes")
public class Cliente {

    @Id
    private UUID id;

    @Column(nullable = false, length = 160)
    private String nombre;

    @Column(length = 160)
    private String email;

    @Column(length = 40)
    private String telefono;

    @Column(nullable = false)
    private boolean activo = true;

    protected Cliente() {
    }

    public Cliente(String nombre, String email, String telefono) {
        this.id = UUID.randomUUID();
        actualizarDatos(nombre, email, telefono);
    }

    /** PUT reemplaza todos los datos; el estado no se toca. */
    public void actualizarDatos(String nombre, String email, String telefono) {
        this.nombre = nombre;
        this.email = email;
        this.telefono = telefono;
    }

    /** Baja lógica; si ya estaba de baja no cambia nada. */
    public void darDeBaja() {
        this.activo = false;
    }

    public UUID getId() {
        return id;
    }

    public String getNombre() {
        return nombre;
    }

    public String getEmail() {
        return email;
    }

    public String getTelefono() {
        return telefono;
    }

    public boolean isActivo() {
        return activo;
    }
}
