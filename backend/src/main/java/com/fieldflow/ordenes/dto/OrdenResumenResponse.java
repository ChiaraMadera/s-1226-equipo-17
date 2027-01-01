package com.fieldflow.ordenes.dto;

import java.time.LocalDate;
import java.util.UUID;

import com.fieldflow.ordenes.EstadoOrden;

/**
 * Una fila del listado de OT (CU-08, GET /api/ordenes): { id, numero, estado, fechaProgramada, cliente, sede, equipo,
 * tipoServicio, tecnico }. {@code tecnico} es null si la OT no está asignada.
 */
public record OrdenResumenResponse(
        UUID id,
        long numero,
        EstadoOrden estado,
        LocalDate fechaProgramada,
        ReferenciaResponse cliente,
        ReferenciaResponse sede,
        EquipoResumen equipo,
        ReferenciaResponse tipoServicio,
        ReferenciaResponse tecnico) {

    /**
     * La fila a partir de columnas sueltas: lo usa la consulta JPQL de {@code OrdenTrabajoRepository#buscar}, que trae
     * todo en una sola consulta con joins (sin N+1).
     */
    public OrdenResumenResponse(UUID id, long numero, EstadoOrden estado, LocalDate fechaProgramada, UUID clienteId,
            String clienteNombre, UUID sedeId, String sedeNombre, UUID equipoId, String equipoCodigo,
            String equipoNombre, UUID tipoServicioId, String tipoServicioNombre, UUID tecnicoId,
            String tecnicoNombre) {
        this(id, numero, estado, fechaProgramada, new ReferenciaResponse(clienteId, clienteNombre),
                new ReferenciaResponse(sedeId, sedeNombre), new EquipoResumen(equipoId, equipoCodigo, equipoNombre),
                new ReferenciaResponse(tipoServicioId, tipoServicioNombre),
                tecnicoId == null ? null : new ReferenciaResponse(tecnicoId, tecnicoNombre));
    }

    /** El equipo en la fila: { id, codigo, nombre }. */
    public record EquipoResumen(UUID id, String codigo, String nombre) {
    }
}
