package com.fieldflow.ordenes.dto;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;

import com.fieldflow.comun.paginacion.PaginaRequest;
import com.fieldflow.ordenes.EstadoOrden;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

/**
 * Parámetros de GET /api/ordenes (CU-08): {@code ?estado=&tecnicoId=&equipoId=&desde=&hasta=&pagina=&tamano=}. Se
 * reciben como texto para responder el mensaje de cada parámetro del issue #8 en su campo (un UUID o una fecha mal
 * escritos no dan el "El valor no es válido." genérico). Un parámetro en blanco cuenta como ausente (no filtra).
 * <p>
 * {@code pagina} y {@code tamano} siguen las convenciones de {@link PaginaRequest} (valores por defecto, rango y
 * "La página no puede ser negativa."), pero el mensaje de {@code tamano} es el del issue #8: "El tamaño debe estar
 * entre 1 y 100." (el resto de las listas usa "El tamaño de página debe estar entre 1 y 100.").
 * {@link RangoFiltroValido} agrega "hasta" no anterior a "desde" y la página fuera de rango.
 */
@RangoFiltroValido
public record FiltroOrdenesRequest(
        @Pattern(regexp = "PENDIENTE|ASIGNADA|EN_EJECUCION|FINALIZADA", message = "El estado no es válido.")
        String estado,

        @Pattern(regexp = UUID_TEXTO, message = "El técnico no es válido.")
        String tecnicoId,

        @Pattern(regexp = UUID_TEXTO, message = "El equipo no es válido.")
        String equipoId,

        @FechaFiltroValida(message = "La fecha 'desde' no es válida.")
        String desde,

        @FechaFiltroValida(message = "La fecha 'hasta' no es válida.")
        String hasta,

        @Min(value = 0, message = "La página no puede ser negativa.")
        Integer pagina,

        @Min(value = PaginaRequest.TAMANO_MINIMO, message = FiltroOrdenesRequest.MENSAJE_TAMANO)
        @Max(value = PaginaRequest.TAMANO_MAXIMO, message = FiltroOrdenesRequest.MENSAJE_TAMANO)
        Integer tamano) {

    static final String UUID_TEXTO =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";
    static final String MENSAJE_TAMANO = "El tamaño debe estar entre " + PaginaRequest.TAMANO_MINIMO + " y "
            + PaginaRequest.TAMANO_MAXIMO + ".";

    public FiltroOrdenesRequest {
        estado = opcional(estado);
        tecnicoId = opcional(tecnicoId);
        equipoId = opcional(equipoId);
        desde = opcional(desde);
        hasta = opcional(hasta);
        pagina = pagina == null ? PaginaRequest.PAGINA_POR_DEFECTO : pagina;
        tamano = tamano == null ? PaginaRequest.TAMANO_POR_DEFECTO : tamano;
    }

    /** El estado ya validado, o null para no filtrar. */
    public EstadoOrden estadoFiltro() {
        return estado == null ? null : EstadoOrden.valueOf(estado);
    }

    public UUID tecnicoFiltro() {
        return tecnicoId == null ? null : UUID.fromString(tecnicoId);
    }

    public UUID equipoFiltro() {
        return equipoId == null ? null : UUID.fromString(equipoId);
    }

    public LocalDate desdeFiltro() {
        return FechaFiltroValida.Validador.leer(desde);
    }

    public LocalDate hastaFiltro() {
        return FechaFiltroValida.Validador.leer(hasta);
    }

    /** La página sin orden: el orden (fechaProgramada y numero descendentes) lo fija la consulta. */
    public PageRequest paginacion() {
        return PageRequest.of(pagina, tamano);
    }

    private static String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
