package com.fieldflow.equipos;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.fieldflow.catalogo.Categoria;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Equipo de una sede (CU-04). La sede y la categoría se fijan al crearlo y no cambian nunca. {@code atributos} guarda
 * los valores de los datos de la categoría (clave = id del dato), ya validados por {@link DatosDeEquipo}; incluye los
 * de datos que la categoría quitó, que se conservan (ADR 0004).
 * <p>
 * {@code @DynamicUpdate} (L5): el UPDATE escribe solo las columnas que cambiaron. Editar nunca cambia {@code activo},
 * así que nunca lo escribe: una edición que leyó el equipo activo antes de que otra transacción lo diera de baja no
 * lo reactiva (el UPDATE espera el bloqueo de la fila y después solo toca sus columnas). Igual, la baja escribe solo
 * {@code activo} y no pisa una edición simultánea.
 */
@Entity
@DynamicUpdate
@Table(name = "equipos")
public class Equipo {

    @Id
    private UUID id;

    @Column(name = "sede_id", nullable = false, updatable = false)
    private UUID sedeId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categoria_id", nullable = false, updatable = false)
    private Categoria categoria;

    @Column(nullable = false, length = 40)
    private String codigo;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(length = 80)
    private String marca;

    @Column(length = 80)
    private String modelo;

    @Column(name = "numero_serie", length = 80)
    private String numeroSerie;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private Map<String, Object> atributos = new LinkedHashMap<>();

    @Column(nullable = false)
    private boolean activo = true;

    protected Equipo() {
    }

    public Equipo(UUID sedeId, Categoria categoria, String codigo, String nombre, String marca, String modelo,
            String numeroSerie, Map<String, Object> atributos) {
        this.id = UUID.randomUUID();
        this.sedeId = sedeId;
        this.categoria = categoria;
        actualizar(codigo, nombre, marca, modelo, numeroSerie, atributos);
    }

    /** PUT reemplaza todos los datos; sede, categoría y estado no se tocan. */
    public void actualizar(String codigo, String nombre, String marca, String modelo, String numeroSerie,
            Map<String, Object> atributos) {
        this.codigo = codigo;
        this.nombre = nombre;
        this.marca = marca;
        this.modelo = modelo;
        this.numeroSerie = numeroSerie;
        this.atributos = new LinkedHashMap<>(atributos);
    }

    /**
     * Baja lógica; si ya estaba de baja no cambia nada. La regla 409 EQUIPO_CON_OT_ABIERTAS (CU-06 S7) la verifica
     * {@link EquipoService#darDeBaja} antes, porque depende de las OT.
     */
    public void darDeBaja() {
        this.activo = false;
    }

    public UUID getId() {
        return id;
    }

    public UUID getSedeId() {
        return sedeId;
    }

    public Categoria getCategoria() {
        return categoria;
    }

    public String getCodigo() {
        return codigo;
    }

    public String getNombre() {
        return nombre;
    }

    public String getMarca() {
        return marca;
    }

    public String getModelo() {
        return modelo;
    }

    public String getNumeroSerie() {
        return numeroSerie;
    }

    /** Los valores guardados, sin modificar. */
    public Map<String, Object> getAtributos() {
        return Collections.unmodifiableMap(atributos);
    }

    public boolean isActivo() {
        return activo;
    }
}
