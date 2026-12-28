package com.fieldflow.catalogo;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

public interface CategoriaRepository extends JpaRepository<Categoria, UUID> {

    /** {@code patron} ya viene en minúsculas, con % y _ escapados con '\' y envuelto en %. */
    @Query("""
            select c from Categoria c
            where c.activo = :activo and lower(c.nombre) like :patron escape '\\'
            """)
    Page<Categoria> buscar(@Param("activo") boolean activo, @Param("patron") String patron, Pageable pagina);

    /**
     * La categoría para editarla o darla de baja, con bloqueo de escritura (SELECT ... FOR UPDATE) hasta el fin de la
     * transacción: otra edición o baja de la misma categoría espera y después trabaja sobre lo que se guardó. La espera
     * tiene un tope de 5 segundos para no retener el hilo ni la conexión si quien tiene el bloqueo se traba.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("select c from Categoria c where c.id = :id")
    Optional<Categoria> buscarParaModificar(@Param("id") UUID id);

    /**
     * Si otra categoría activa (distinta de {@code id}) ya usa el nombre, sin distinguir mayúsculas. Usa lower()
     * como el índice único categorias_nombre_activo_unico (V4).
     */
    @Query("""
            select count(c) > 0 from Categoria c
            where c.activo = true and lower(c.nombre) = lower(:nombre) and c.id <> :id
            """)
    boolean existeOtraActivaConNombre(@Param("nombre") String nombre, @Param("id") UUID id);

    /** Equipos activos de la categoría (CU-04, tabla equipos de V8). */
    @Query("select count(e) from Equipo e where e.categoria.id = :categoriaId and e.activo = true")
    long contarEquiposActivos(@Param("categoriaId") UUID categoriaId);

    /**
     * R4-001: los equipos activos de varias categorías en una sola consulta (una página del listado). Cada fila es
     * {@code [categoriaId (UUID), cantidad (Long)]}; una categoría sin equipos activos no aparece. {@code ids} no puede
     * estar vacío.
     */
    @Query("""
            select e.categoria.id, count(e) from Equipo e
            where e.activo = true and e.categoria.id in :ids
            group by e.categoria.id
            """)
    List<Object[]> contarEquiposActivosPorCategoria(@Param("ids") Collection<UUID> ids);
}
