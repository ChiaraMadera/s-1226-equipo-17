package com.fieldflow.ordenes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.fieldflow.auth.Usuario;
import com.fieldflow.catalogo.ItemChecklist;
import com.fieldflow.catalogo.TipoServicio;
import com.fieldflow.equipos.Equipo;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Orden de trabajo (CU-06). Al crearla (pasos 1 a 5 del issue #6): recibe su número correlativo (de la secuencia
 * {@code ordenes_trabajo_numero_seq}), queda ASIGNADA si tiene técnico o PENDIENTE si no, copia los ítems de la
 * plantilla del tipo de servicio sin respuestas y sus fotos mínimas (si la plantilla cambia después, esta OT no),
 * guarda quién la creó y cuándo, y registra el primer evento de estado con estado anterior vacío. {@code version} es
 * la columna de {@code @Version}, expuesta como {@code version}; es null mientras no se guardó, así Spring Data la
 * inserta sin buscarla antes.
 */
@Entity
@Table(name = "ordenes_trabajo")
public class OrdenTrabajo {

    @Id
    private UUID id;

    @Column(nullable = false, updatable = false)
    private long numero;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "equipo_id", nullable = false, updatable = false)
    private Equipo equipo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tipo_servicio_id", nullable = false, updatable = false)
    private TipoServicio tipoServicio;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tecnico_id")
    private Usuario tecnico;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoOrden estado;

    @Column(name = "fecha_programada", nullable = false)
    private LocalDate fechaProgramada;

    @Column(length = 2000)
    private String instrucciones;

    @Column(name = "fotos_antes_minimas", nullable = false, updatable = false)
    private int fotosAntesMinimas;

    @Column(name = "fotos_despues_minimas", nullable = false, updatable = false)
    private int fotosDespuesMinimas;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "creada_por", nullable = false, updatable = false)
    private Usuario creadaPor;

    @Column(name = "creada_en", nullable = false, updatable = false)
    private Instant creadaEn;

    @Column(name = "iniciada_en")
    private Instant iniciadaEn;

    @Column(name = "finalizada_en")
    private Instant finalizadaEn;

    @Version
    private Long version;

    @OneToMany(mappedBy = "orden", cascade = CascadeType.ALL)
    @OrderBy("posicion")
    private List<ItemOrden> checklist = new ArrayList<>();

    @OneToMany(mappedBy = "orden", cascade = CascadeType.ALL)
    @OrderBy("ocurridoEn")
    private List<EventoOrden> eventos = new ArrayList<>();

    protected OrdenTrabajo() {
    }

    /**
     * Crea la OT con todo lo del issue. Las reglas de entrada (equipo, tipo y técnico activos, tipo de la categoría del
     * equipo y con checklist) las verifica {@link OrdenService#crear} antes, porque dependen de otros módulos.
     */
    public OrdenTrabajo(long numero, Equipo equipo, TipoServicio tipoServicio, Usuario tecnico,
            LocalDate fechaProgramada, String instrucciones, Usuario creadaPor, Instant creadaEn) {
        this.id = UUID.randomUUID();
        this.numero = numero;
        this.equipo = equipo;
        this.tipoServicio = tipoServicio;
        this.tecnico = tecnico;
        this.estado = tecnico == null ? EstadoOrden.PENDIENTE : EstadoOrden.ASIGNADA;
        this.fechaProgramada = fechaProgramada;
        this.instrucciones = instrucciones;
        this.fotosAntesMinimas = tipoServicio.getFotosAntesMinimas();
        this.fotosDespuesMinimas = tipoServicio.getFotosDespuesMinimas();
        this.creadaPor = creadaPor;
        this.creadaEn = creadaEn;
        List<ItemChecklist> plantilla = tipoServicio.getItems();
        for (int i = 0; i < plantilla.size(); i++) {
            checklist.add(new ItemOrden(this, plantilla.get(i), i + 1));
        }
        eventos.add(new EventoOrden(this, null, estado, creadaPor, creadaEn));
    }

    public UUID getId() {
        return id;
    }

    public long getNumero() {
        return numero;
    }

    public Equipo getEquipo() {
        return equipo;
    }

    public TipoServicio getTipoServicio() {
        return tipoServicio;
    }

    public Usuario getTecnico() {
        return tecnico;
    }

    public EstadoOrden getEstado() {
        return estado;
    }

    public LocalDate getFechaProgramada() {
        return fechaProgramada;
    }

    public String getInstrucciones() {
        return instrucciones;
    }

    public int getFotosAntesMinimas() {
        return fotosAntesMinimas;
    }

    public int getFotosDespuesMinimas() {
        return fotosDespuesMinimas;
    }

    public Usuario getCreadaPor() {
        return creadaPor;
    }

    public Instant getCreadaEn() {
        return creadaEn;
    }

    public Instant getIniciadaEn() {
        return iniciadaEn;
    }

    public Instant getFinalizadaEn() {
        return finalizadaEn;
    }

    public Long getVersion() {
        return version;
    }

    /** Los ítems en el orden del checklist. */
    public List<ItemOrden> getChecklist() {
        return List.copyOf(checklist);
    }

    /** Los eventos de estado, del más antiguo al más reciente. */
    public List<EventoOrden> getEventos() {
        return List.copyOf(eventos);
    }
}
