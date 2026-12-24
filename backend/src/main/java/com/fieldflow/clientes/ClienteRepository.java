package com.fieldflow.clientes;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClienteRepository extends JpaRepository<Cliente, UUID> {

    /** {@code patron} ya viene en minúsculas, con % y _ escapados con '\' y envuelto en %. */
    @Query("""
            select c from Cliente c
            where c.activo = :activo and lower(c.nombre) like :patron escape '\\'
            """)
    Page<Cliente> buscar(@Param("activo") boolean activo, @Param("patron") String patron, Pageable pagina);
}
