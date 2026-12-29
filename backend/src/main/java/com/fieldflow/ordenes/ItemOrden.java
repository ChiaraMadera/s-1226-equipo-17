package com.fieldflow.ordenes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.fieldflow.catalogo.ItemChecklist;
import com.fieldflow.catalogo.TipoRespuesta;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Un ítem del checklist de una OT (CU-06): copia de un ítem de la plantilla del tipo de servicio al crear la OT, sin
 * respuesta. La respuesta (CU-11, CU-12) va en la columna de su tipo ({@code valorSiNo}, {@code valorOpcion},
 * {@code valorNumero} o {@code valorTexto}) con {@code respondidoEn}.
 */
@Entity
@Table(name = "items_orden")
public class ItemOrden {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "orden_id", nullable = false, updatable = false)
    private OrdenTrabajo orden;

    @Column(nullable = false, updatable = false)
    private int posicion;

    @Column(nullable = false, updatable = false, length = 200)
    private String texto;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_respuesta", nullable = false, updatable = false, length = 10)
    private TipoRespuesta tipoRespuesta;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", updatable = false)
    private List<String> opciones;

    @Column(length = 20, updatable = false)
    private String unidad;

    @Column(nullable = false, updatable = false)
    private boolean obligatorio;

    @Column(name = "valor_si_no")
    private Boolean valorSiNo;

    @Column(name = "valor_opcion", length = 60)
    private String valorOpcion;

    @Column(name = "valor_numero")
    private BigDecimal valorNumero;

    @Column(name = "valor_texto", length = 200)
    private String valorTexto;

    @Column(name = "respondido_en")
    private Instant respondidoEn;

    protected ItemOrden() {
    }

    ItemOrden(OrdenTrabajo orden, ItemChecklist plantilla, int posicion) {
        this.id = UUID.randomUUID();
        this.orden = orden;
        this.posicion = posicion;
        this.texto = plantilla.texto();
        this.tipoRespuesta = plantilla.tipoRespuesta();
        this.opciones = plantilla.opciones() == null ? null : List.copyOf(plantilla.opciones());
        this.unidad = plantilla.unidad();
        this.obligatorio = plantilla.obligatorio();
    }

    public UUID getId() {
        return id;
    }

    public int getPosicion() {
        return posicion;
    }

    public String getTexto() {
        return texto;
    }

    public TipoRespuesta getTipoRespuesta() {
        return tipoRespuesta;
    }

    public List<String> getOpciones() {
        return opciones == null ? null : List.copyOf(opciones);
    }

    public String getUnidad() {
        return unidad;
    }

    public boolean isObligatorio() {
        return obligatorio;
    }

    public Boolean getValorSiNo() {
        return valorSiNo;
    }

    public String getValorOpcion() {
        return valorOpcion;
    }

    public BigDecimal getValorNumero() {
        return valorNumero;
    }

    public String getValorTexto() {
        return valorTexto;
    }

    public Instant getRespondidoEn() {
        return respondidoEn;
    }
}
