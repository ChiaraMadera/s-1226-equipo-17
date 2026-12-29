package com.fieldflow.ordenes;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OrdenTrabajoRepository extends JpaRepository<OrdenTrabajo, UUID> {

    /**
     * El próximo número de OT (CU-06 S3), de la secuencia de V9: nunca se repite, tampoco con creaciones simultáneas.
     * Si una creación falla después de pedirlo, ese número queda sin usar (puede haber saltos).
     */
    @Query(value = "select nextval('ordenes_trabajo_numero_seq')", nativeQuery = true)
    long siguienteNumero();
}
