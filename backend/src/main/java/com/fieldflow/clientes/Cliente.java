package com.fieldflow.clientes;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Cliente (CU-02). Por ahora solo lo usan las sedes (CU-03); el CRUD llega con CU-02. */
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
        this.nombre = nombre;
        this.email = email;
        this.telefono = telefono;
    }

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
