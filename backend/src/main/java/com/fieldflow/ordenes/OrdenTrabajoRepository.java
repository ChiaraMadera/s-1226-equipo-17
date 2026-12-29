package com.fieldflow.ordenes;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrdenTrabajoRepository extends JpaRepository<OrdenTrabajo, UUID> {

    /**
     * El próximo número de OT (CU-06 S3), de la secuencia de V9: nunca se repite, tampoco con creaciones simultáneas.
     * Si una creación falla después de pedirlo, ese número queda sin usar (puede haber saltos).
     */
    @Query(value = "select nextval('ordenes_trabajo_numero_seq')", nativeQuery = true)
    long siguienteNumero();

    // CU-06 S7: OT sin finalizar (estado distinto de FINALIZADA) que impiden una baja. Ver OrdenesAbiertas.

    @Query("""
            select count(o) > 0 from OrdenTrabajo o
            where o.equipo.id = :equipoId and o.estado <> com.fieldflow.ordenes.EstadoOrden.FINALIZADA
            """)
    boolean existenAbiertasDelEquipo(@Param("equipoId") UUID equipoId);

    @Query("""
            select count(o) > 0 from OrdenTrabajo o
            where o.equipo.sedeId = :sedeId and o.estado <> com.fieldflow.ordenes.EstadoOrden.FINALIZADA
            """)
    boolean existenAbiertasDeLaSede(@Param("sedeId") UUID sedeId);

    @Query("""
            select count(o) > 0 from OrdenTrabajo o
            where o.equipo.sedeId in (select s.id from Sede s where s.clienteId = :clienteId)
              and o.estado <> com.fieldflow.ordenes.EstadoOrden.FINALIZADA
            """)
    boolean existenAbiertasDelCliente(@Param("clienteId") UUID clienteId);

    @Query("""
            select count(o) > 0 from OrdenTrabajo o
            where o.tecnico.id = :tecnicoId and o.estado <> com.fieldflow.ordenes.EstadoOrden.FINALIZADA
            """)
    boolean existenAbiertasDelTecnico(@Param("tecnicoId") UUID tecnicoId);
}
