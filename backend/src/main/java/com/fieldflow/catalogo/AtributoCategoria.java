package com.fieldflow.catalogo;

import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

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
 * Un dato de equipo que define una {@link Categoria} (CU-13). Lo maneja siempre la categoría. Quitarlo de la lista
 * lo da de baja: deja de pedirse y de mostrarse, pero sigue guardado para conservar los valores de los equipos.
 */
@Entity
@Table(name = "atributos_categoria")
public class AtributoCategoria {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categoria_id", nullable = false, updatable = false)
    private Categoria categoria;

    @Column(nullable = false, length = 80)
    private String nombre;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_dato", nullable = false, length = 10, updatable = false)
    private TipoDato tipoDato;

    @Column(length = 20)
    private String unidad;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<String> opciones;

    @Column(nullable = false)
    private boolean obligatorio;

    @Column(nullable = false)
    private int posicion;

    @Column(nullable = false)
    private boolean activo = true;

    protected AtributoCategoria() {
    }

    AtributoCategoria(Categoria categoria, DefinicionAtributo definicion, int posicion) {
        this.id = UUID.randomUUID();
        this.categoria = categoria;
        this.tipoDato = definicion.tipo();
        actualizar(definicion, posicion);
    }

    /** Todo menos el tipo, que no se cambia. Si estaba dado de baja, vuelve a estar activo. */
    void actualizar(DefinicionAtributo definicion, int posicion) {
        this.nombre = definicion.nombre();
        this.unidad = definicion.unidad();
        this.opciones = definicion.opciones() == null ? null : List.copyOf(definicion.opciones());
        this.obligatorio = definicion.obligatorio();
        this.posicion = posicion;
        this.activo = true;
    }

    void darDeBaja() {
        this.activo = false;
    }

    public UUID getId() {
        return id;
    }

    public String getNombre() {
        return nombre;
    }

    public TipoDato getTipoDato() {
        return tipoDato;
    }

    public String getUnidad() {
        return unidad;
    }

    public List<String> getOpciones() {
        return opciones;
    }

    public boolean isObligatorio() {
        return obligatorio;
    }

    public int getPosicion() {
        return posicion;
    }

    public boolean isActivo() {
        return activo;
    }
}
