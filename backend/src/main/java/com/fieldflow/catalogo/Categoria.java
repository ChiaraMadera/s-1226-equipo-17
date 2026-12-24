package com.fieldflow.catalogo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;

import com.fieldflow.comun.error.NegocioException;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Categoría de equipo (CU-13) con los datos que se guardan de cada equipo. Las reglas de cómo se aplica la lista
 * de datos al crear y editar están en {@link #definirAtributos(List)}. {@code version} es null mientras no se
 * guardó: así Spring Data la inserta sin buscarla antes. Las ediciones y bajas concurrentes las ordena el bloqueo de
 * {@link CategoriaRepository#buscarParaModificar}; {@code @Version} es solo un respaldo y detecta una copia vieja
 * cuando cambió la fila de la categoría (nombre o estado), no cuando solo cambiaron sus datos.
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

    @Version
    private Long version;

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
     * <p>
     * Reintento (S7 C): un elemento sin {@code id} con el mismo nombre (recortado, sin distinguir mayúsculas) y el
     * mismo tipo que un dato de esta categoría que el pedido no referencia por {@code id} reutiliza ese dato (prefiere
     * uno activo): conserva su id, se reactiva y toma posición, unidad, opciones y obligatorio del pedido. Así repetir
     * el mismo PUT deja la categoría igual. Con otro tipo se crea uno nuevo.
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

        List<AtributoCategoria> elegidos = elegirExistentes(datos, propios);
        atributos.stream().filter(a -> !elegidos.contains(a)).forEach(AtributoCategoria::darDeBaja);
        for (int i = 0; i < datos.size(); i++) {
            DefinicionAtributo dato = datos.get(i);
            AtributoCategoria existente = elegidos.get(i);
            int posicion = i + 1;
            if (existente == null) {
                atributos.add(new AtributoCategoria(this, dato, posicion));
            } else {
                existente.actualizar(dato, posicion);
            }
        }
    }

    /**
     * Para cada elemento pedido, el dato existente que le corresponde, o null si hay que crear uno: por {@code id}, o
     * sin {@code id} por nombre y tipo entre los que el pedido no referencia por {@code id} (cada uno una sola vez).
     */
    private List<AtributoCategoria> elegirExistentes(List<DefinicionAtributo> datos,
            Map<UUID, AtributoCategoria> propios) {
        Set<UUID> referenciados = datos.stream().map(DefinicionAtributo::id).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        List<AtributoCategoria> libres = new ArrayList<>(atributos.stream()
                .filter(a -> !referenciados.contains(a.getId()))
                .sorted(Comparator.comparing((AtributoCategoria a) -> !a.isActivo())).toList());
        List<AtributoCategoria> elegidos = new ArrayList<>();
        for (DefinicionAtributo dato : datos) {
            if (dato.id() != null) {
                elegidos.add(propios.get(dato.id()));
                continue;
            }
            AtributoCategoria mismo = libres.stream()
                    .filter(a -> a.getTipoDato() == dato.tipo() && clave(a.getNombre()).equals(clave(dato.nombre())))
                    .findFirst().orElse(null);
            libres.remove(mismo);
            elegidos.add(mismo);
        }
        return elegidos;
    }

    private static String clave(String nombre) {
        return nombre.strip().toLowerCase(Locale.ROOT);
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
