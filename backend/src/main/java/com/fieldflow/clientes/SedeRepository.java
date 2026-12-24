package com.fieldflow.clientes;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SedeRepository extends JpaRepository<Sede, UUID> {

    Page<Sede> findByClienteIdAndActivo(UUID clienteId, boolean activo, Pageable pagina);
}
