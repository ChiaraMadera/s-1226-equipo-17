package com.fieldflow.equipos;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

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

    /**
     * El equipo para darlo de baja (CU-06 S7), con bloqueo de escritura (SELECT ... FOR UPDATE, espera máxima 5 s),
     * como {@code ClienteRepository#buscarParaModificar}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("select e from Equipo e where e.id = :id")
    Optional<Equipo> buscarParaModificar(@Param("id") UUID id);

    /**
     * El equipo para crear una OT (CU-06 S7), con bloqueo compartido (SELECT ... FOR SHARE, espera máxima 5 s), como
     * {@code ClienteRepository#buscarParaUsar}.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("select e from Equipo e where e.id = :id")
    Optional<Equipo> buscarParaUsar(@Param("id") UUID id);
}
