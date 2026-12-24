package com.fieldflow.auth;

import java.util.Locale;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Usuario del sistema. La contraseña se guarda solo como hash y nunca sale por la API. */
@Entity
@Table(name = "usuarios")
public class Usuario {

    @Id
    private UUID id;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(nullable = false, length = 160)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Rol rol;

    @Column(nullable = false)
    private boolean activo = true;

    protected Usuario() {
    }

    public Usuario(String nombre, String email, String passwordHash, Rol rol) {
        this.id = UUID.randomUUID();
        this.nombre = nombre;
        this.email = normalizarEmail(email);
        this.passwordHash = passwordHash;
        this.rol = rol;
    }

    public static String normalizarEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    public void darDeBaja() {
        this.activo = false;
    }

    /** CU-05: reemplaza nombre y email (el email se guarda normalizado, igual que al crear). */
    void actualizarDatos(String nombre, String email) {
        this.nombre = nombre;
        this.email = normalizarEmail(email);
    }

    /** CU-05: recibe el hash ya calculado; la contraseña en texto plano nunca llega a la entidad. */
    void cambiarPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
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

    public String getPasswordHash() {
        return passwordHash;
    }

    public Rol getRol() {
        return rol;
    }

    public boolean isActivo() {
        return activo;
    }
}
