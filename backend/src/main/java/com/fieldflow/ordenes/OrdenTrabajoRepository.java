package com.fieldflow.ordenes;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.fieldflow.ordenes.dto.HistorialEquipoResponse;
import com.fieldflow.ordenes.dto.OrdenResumenResponse;

public interface OrdenTrabajoRepository extends JpaRepository<OrdenTrabajo, UUID> {

    /**
     * El listado de OT (CU-08): cada filtro null no filtra y los demás se combinan con "y"; {@code desde} y
     * {@code hasta} incluyen el día. Ordena por fecha programada y, si coincide, por número, los dos descendentes. Trae
     * cada fila armada en una sola consulta con joins (equipo → sede → cliente, tipo de servicio y técnico opcional),
     * sin consultas por fila. El conteo no necesita los joins: toda OT tiene equipo, sede, cliente y tipo (claves
     * foráneas de V9).
     */
    @Query(value = """
            select new com.fieldflow.ordenes.dto.OrdenResumenResponse(o.id, o.numero, o.estado, o.fechaProgramada,
                c.id, c.nombre, s.id, s.nombre, e.id, e.codigo, e.nombre, ts.id, ts.nombre, t.id, t.nombre)
            from OrdenTrabajo o
              join o.equipo e
              join Sede s on s.id = e.sedeId
              join Cliente c on c.id = s.clienteId
              join o.tipoServicio ts
              left join o.tecnico t
            where (:estado is null or o.estado = :estado)
              and (:tecnicoId is null or t.id = :tecnicoId)
              and (:equipoId is null or e.id = :equipoId)
              and (cast(:desde as LocalDate) is null or o.fechaProgramada >= :desde)
              and (cast(:hasta as LocalDate) is null or o.fechaProgramada <= :hasta)
            order by o.fechaProgramada desc, o.numero desc
            """, countQuery = """
            select count(o) from OrdenTrabajo o
            where (:estado is null or o.estado = :estado)
              and (:tecnicoId is null or o.tecnico.id = :tecnicoId)
              and (:equipoId is null or o.equipo.id = :equipoId)
              and (cast(:desde as LocalDate) is null or o.fechaProgramada >= :desde)
              and (cast(:hasta as LocalDate) is null or o.fechaProgramada <= :hasta)
            """)
    Page<OrdenResumenResponse> buscar(@Param("estado") EstadoOrden estado, @Param("tecnicoId") UUID tecnicoId,
            @Param("equipoId") UUID equipoId, @Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
            Pageable pagina);

    /**
     * La OT para el detalle (CU-08), con su tipo de servicio, su técnico y quién la creó en la misma consulta. El
     * checklist y los eventos se cargan después (dos listas no se pueden traer juntas en un mismo join).
     */
    @EntityGraph(attributePaths = { "tipoServicio", "tecnico", "creadaPor" })
    @Query("select o from OrdenTrabajo o where o.id = :id")
    Optional<OrdenTrabajo> buscarDetalle(@Param("id") UUID id);

    /**
     * CU-08 S3: las últimas OT FINALIZADA del equipo, sin {@code ordenId}, de la que terminó más recientemente a la más
     * antigua (a igual hora, por número descendente). {@code limite} es 5 en el detalle.
     */
    @Query("""
            select new com.fieldflow.ordenes.dto.HistorialEquipoResponse(o.id, o.numero, ts.nombre, o.finalizadaEn)
            from OrdenTrabajo o join o.tipoServicio ts
            where o.equipo.id = :equipoId and o.id <> :ordenId
              and o.estado = com.fieldflow.ordenes.EstadoOrden.FINALIZADA
            order by o.finalizadaEn desc nulls last, o.numero desc
            """)
    List<HistorialEquipoResponse> historialDelEquipo(@Param("equipoId") UUID equipoId,
            @Param("ordenId") UUID ordenId, Limit limite);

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
