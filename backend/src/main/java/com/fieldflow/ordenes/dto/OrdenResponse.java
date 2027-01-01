package com.fieldflow.ordenes.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.fieldflow.catalogo.TipoRespuesta;
import com.fieldflow.catalogo.dto.CategoriaReferenciaResponse;
import com.fieldflow.equipos.dto.EquipoResponse;
import com.fieldflow.ordenes.EstadoOrden;

/**
 * La OT completa: respuesta 201 de POST /api/ordenes (CU-06) y de GET /api/ordenes/{ordenId} (CU-08 S4, la misma
 * forma). {@code fotos} y {@code notasVoz} van vacíos y {@code observaciones}, {@code conformidad} y
 * {@code confirmacionEquipo} null: son de CU-12, CU-11 y CU-18 (propuesta) y todavía no se guardan (CU-06 S4, CU-08 S2).
 * {@code historialEquipo} (CU-08 S3) va vacío al crear y lleno en el detalle. La arma {@code OrdenService}.
 */
public record OrdenResponse(
        UUID id,
        long numero,
        EstadoOrden estado,
        LocalDate fechaProgramada,
        String instrucciones,
        Instant creadaEn,
        Instant iniciadaEn,
        Instant finalizadaEn,
        int fotosAntesMinimas,
        int fotosDespuesMinimas,
        long version,
        String confirmacionEquipo,
        ReferenciaResponse cliente,
        SedeOrden sede,
        EquipoOrden equipo,
        ReferenciaResponse tipoServicio,
        ReferenciaResponse tecnico,
        ReferenciaResponse creadaPor,
        List<ItemOrdenResponse> checklist,
        List<Object> fotos,
        List<Object> notasVoz,
        Object observaciones,
        Object conformidad,
        List<EventoResponse> eventos,
        List<HistorialEquipoResponse> historialEquipo) {

    /** La sede: { id, nombre, direccion, contactoNombre, contactoTelefono }. */
    public record SedeOrden(UUID id, String nombre, String direccion, String contactoNombre,
            String contactoTelefono) {
    }

    /** El equipo con los datos de su categoría: { id, codigo, nombre, marca, modelo, numeroSerie, categoria, atributos }. */
    public record EquipoOrden(UUID id, String codigo, String nombre, String marca, String modelo, String numeroSerie,
            CategoriaReferenciaResponse categoria, List<EquipoResponse.ValorAtributo> atributos) {

        public static EquipoOrden de(EquipoResponse e) {
            return new EquipoOrden(e.id(), e.codigo(), e.nombre(), e.marca(), e.modelo(), e.numeroSerie(),
                    e.categoria(), e.atributos());
        }
    }

    /** Un ítem del checklist con su respuesta (null mientras no se respondió). */
    public record ItemOrdenResponse(UUID id, int posicion, String texto, TipoRespuesta tipoRespuesta,
            List<String> opciones, String unidad, boolean obligatorio, Boolean valorSiNo, String valorOpcion,
            BigDecimal valorNumero, String valorTexto, Instant respondidoEn) {
    }

    /** Un cambio de estado: { estadoAnterior, estadoNuevo, usuario: { id, nombre }, ocurridoEn }. */
    public record EventoResponse(EstadoOrden estadoAnterior, EstadoOrden estadoNuevo, ReferenciaResponse usuario,
            Instant ocurridoEn) {
    }
}
