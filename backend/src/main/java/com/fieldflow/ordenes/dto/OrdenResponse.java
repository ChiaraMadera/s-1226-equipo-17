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
 * La OT completa (CU-06, respuesta de POST /api/ordenes). {@code fotos}, {@code notasVoz} e {@code historialEquipo}
 * van vacíos y {@code observaciones} y {@code conformidad} null: son de CU-12, CU-11 y CU-09 (S4). La arma
 * {@code OrdenService}.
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
        List<Object> historialEquipo) {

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
