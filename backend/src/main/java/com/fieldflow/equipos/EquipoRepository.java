package com.fieldflow.equipos;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EquipoRepository extends JpaRepository<Equipo, UUID> {

    /**
     * Los equipos de una sede (CU-04). {@code categoriaId} null no filtra por categoría. {@code patron} ya viene en
     * minúsculas, con % y _ escapados con '\' y envuelto en %; busca en código y nombre.
     */
    @Query("""
            select e from Equipo e
            where e.sedeId = :sedeId and e.activo = :activo
              and (:categoriaId is null or e.categoria.id = :categoriaId)
              and (lower(e.codigo) like :patron escape '\\' or lower(e.nombre) like :patron escape '\\')
            """)
    Page<Equipo> buscar(@Param("sedeId") UUID sedeId, @Param("categoriaId") UUID categoriaId,
            @Param("activo") boolean activo, @Param("patron") String patron, Pageable pagina);

    /**
     * Si otro equipo (distinto de {@code id}, activo o no) ya usa el código. El código se guarda en mayúsculas, así que
     * se compara tal cual, como el índice único equipos_codigo_unico (V8).
     */
    boolean existsByCodigoAndIdNot(String codigo, UUID id);
}
