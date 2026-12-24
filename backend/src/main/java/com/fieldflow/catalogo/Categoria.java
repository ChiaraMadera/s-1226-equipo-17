package com.fieldflow.catalogo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;

import com.fieldflow.comun.error.NegocioException;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

/**
 * Categoría de equipo (CU-13) con los datos que se guardan de cada equipo. Las reglas de cómo se aplica la lista
 * de datos al crear y editar están en {@link #definirAtributos(List)}.
 */
@Entity
@Table(name = "categorias")
public class Categoria {

    @Id
    private UUID id;

    @Column(nullable = false, length = 80)
    private String nombre;

    @Column(nullable = false)
    private boolean activo = true;

    /** Todos los datos, también los dados de baja. */
    @OneToMany(mappedBy = "categoria", cascade = CascadeType.ALL)
    private List<AtributoCategoria> atributos = new ArrayList<>();

    protected Categoria() {
    }

    public Categoria(String nombre, List<DefinicionAtributo> datos) {
        this.id = UUID.randomUUID();
        actualizar(nombre, datos);
    }

    /** PUT reemplaza el nombre y la lista de datos; el estado no se toca. */
    public void actualizar(String nombre, List<DefinicionAtributo> datos) {
        definirAtributos(datos);
        this.nombre = nombre;
    }

    /**
     * Aplica la lista de datos pedida (CU-13): un elemento con {@code id} modifica ese dato y uno sin {@code id} crea
     * uno nuevo; el que no aparece se da de baja (sus valores en los equipos se conservan); el orden de la lista es
     * el orden de los datos. Se valida todo antes de cambiar nada: un {@code id} que no es de esta categoría da 404
     * ATRIBUTO_NO_ENCONTRADO y cambiar el tipo de un dato ya creado da 409 ATRIBUTO_TIPO_NO_EDITABLE. El {@code id}
     * de un dato de esta categoría que estaba dado de baja lo vuelve a activar.
     */
    private void definirAtributos(List<DefinicionAtributo> datos) {
        Map<UUID, AtributoCategoria> propios = new HashMap<>();
        atributos.forEach(a -> propios.put(a.getId(), a));
        for (DefinicionAtributo dato : datos) {
            if (dato.id() == null) {
                continue;
            }
            AtributoCategoria existente = propios.get(dato.id());
            if (existente == null) {
                throw new NegocioException(HttpStatus.NOT_FOUND, "ATRIBUTO_NO_ENCONTRADO",
                        "El dato " + dato.id() + " no pertenece a esta categoría.");
            }
            if (existente.getTipoDato() != dato.tipo()) {
                throw new NegocioException(HttpStatus.CONFLICT, "ATRIBUTO_TIPO_NO_EDITABLE",
                        "No se puede cambiar el tipo de un dato ya creado.");
            }
        }

        Set<UUID> pedidos = new HashSet<>();
        datos.forEach(d -> pedidos.add(d.id()));
        atributos.stream().filter(a -> !pedidos.contains(a.getId())).forEach(AtributoCategoria::darDeBaja);
        int posicion = 1;
        for (DefinicionAtributo dato : datos) {
            if (dato.id() == null) {
                atributos.add(new AtributoCategoria(this, dato, posicion));
            } else {
                propios.get(dato.id()).actualizar(dato, posicion);
            }
            posicion++;
        }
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

    public boolean isActivo() {
        return activo;
    }

    /** Solo los datos activos, en su orden. */
    public List<AtributoCategoria> getAtributosActivos() {
        return atributos.stream().filter(AtributoCategoria::isActivo)
                .sorted(Comparator.comparingInt(AtributoCategoria::getPosicion)).toList();
    }
}
