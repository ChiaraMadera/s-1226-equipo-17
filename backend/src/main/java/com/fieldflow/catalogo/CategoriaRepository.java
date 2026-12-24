package com.fieldflow.catalogo;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CategoriaRepository extends JpaRepository<Categoria, UUID> {

    /** {@code patron} ya viene en minúsculas, con % y _ escapados con '\' y envuelto en %. */
    @Query("""
            select c from Categoria c
            where c.activo = :activo and lower(c.nombre) like :patron escape '\\'
            """)
    Page<Categoria> buscar(@Param("activo") boolean activo, @Param("patron") String patron, Pageable pagina);

    /**
     * Si otra categoría activa (distinta de {@code id}) ya usa el nombre, sin distinguir mayúsculas. Usa lower()
     * como el índice único categorias_nombre_activo_unico (V4).
     */
    @Query("""
            select count(c) > 0 from Categoria c
            where c.activo = true and lower(c.nombre) = lower(:nombre) and c.id <> :id
            """)
    boolean existeOtraActivaConNombre(@Param("nombre") String nombre, @Param("id") UUID id);
}
