package com.fieldflow.ordenes;

import java.time.Instant;
import java.util.UUID;

import com.fieldflow.auth.Usuario;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Un cambio de estado de una OT (línea de estados). El primero tiene {@code estadoAnterior} null. No se modifica. */
@Entity
@Table(name = "eventos_orden")
public class EventoOrden {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "orden_id", nullable = false, updatable = false)
    private OrdenTrabajo orden;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_anterior", updatable = false, length = 20)
    private EstadoOrden estadoAnterior;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_nuevo", nullable = false, updatable = false, length = 20)
    private EstadoOrden estadoNuevo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false, updatable = false)
    private Usuario usuario;

    @Column(name = "ocurrido_en", nullable = false, updatable = false)
    private Instant ocurridoEn;

    protected EventoOrden() {
    }

    EventoOrden(OrdenTrabajo orden, EstadoOrden estadoAnterior, EstadoOrden estadoNuevo, Usuario usuario,
            Instant ocurridoEn) {
        this.id = UUID.randomUUID();
        this.orden = orden;
        this.estadoAnterior = estadoAnterior;
        this.estadoNuevo = estadoNuevo;
        this.usuario = usuario;
        this.ocurridoEn = ocurridoEn;
    }

    public EstadoOrden getEstadoAnterior() {
        return estadoAnterior;
    }

    public EstadoOrden getEstadoNuevo() {
        return estadoNuevo;
    }

    public Usuario getUsuario() {
        return usuario;
    }

    public Instant getOcurridoEn() {
        return ocurridoEn;
    }
}
