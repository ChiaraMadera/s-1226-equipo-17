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

public interface SedeRepository extends JpaRepository<Sede, UUID> {

    Page<Sede> findByClienteIdAndActivo(UUID clienteId, boolean activo, Pageable pagina);

    /**
     * La sede para darla de baja (CU-06 S7), con bloqueo de escritura (SELECT ... FOR UPDATE, espera máxima 5 s), como
     * {@link ClienteRepository#buscarParaModificar}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("select s from Sede s where s.id = :id")
    Optional<Sede> buscarParaModificar(@Param("id") UUID id);

    /**
     * La sede para crear una OT en uno de sus equipos (CU-06 S7), con bloqueo compartido (SELECT ... FOR SHARE, espera
     * máxima 5 s), como {@link ClienteRepository#buscarParaUsar}.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("select s from Sede s where s.id = :id")
    Optional<Sede> buscarParaUsar(@Param("id") UUID id);
}
