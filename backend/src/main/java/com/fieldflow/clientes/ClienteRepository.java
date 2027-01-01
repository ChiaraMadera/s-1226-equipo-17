package com.fieldflow.clientes;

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

public interface ClienteRepository extends JpaRepository<Cliente, UUID> {

    /** {@code patron} ya viene en minúsculas, con % y _ escapados con '\' y envuelto en %. */
    @Query("""
            select c from Cliente c
            where c.activo = :activo and lower(c.nombre) like :patron escape '\\'
            """)
    Page<Cliente> buscar(@Param("activo") boolean activo, @Param("patron") String patron, Pageable pagina);

    /**
     * El cliente para darlo de baja (CU-06 S7), con bloqueo de escritura (SELECT ... FOR UPDATE) hasta el fin de la
     * transacción y una espera máxima de 5 segundos, como {@code CategoriaRepository#buscarParaModificar}: una OT que
     * se está creando para él (que lo tiene con FOR SHARE, {@link #buscarParaUsar}) termina antes de contar sus OT.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("select c from Cliente c where c.id = :id")
    Optional<Cliente> buscarParaModificar(@Param("id") UUID id);

    /**
     * El cliente para crear una OT en uno de sus equipos (CU-06 S7, R4-001), con bloqueo compartido (SELECT ... FOR
     * SHARE) hasta el fin de la transacción y una espera máxima de 5 segundos: espera a una baja sin confirmar y lee su
     * {@code activo} confirmado; una baja que llega después espera a la OT. Dos creaciones no se esperan entre sí.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("select c from Cliente c where c.id = :id")
    Optional<Cliente> buscarParaUsar(@Param("id") UUID id);
}
