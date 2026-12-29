package com.fieldflow.ordenes.dto;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de POST /api/ordenes (CU-06). Los textos se recortan antes de validar (constructor compacto), así se valida
 * lo mismo que se guarda; instrucciones y técnico en blanco cuentan como ausentes. {@code fechaProgramada} llega como
 * texto ({@link FechaProgramadaValida}) y {@code tecnicoId} también, para responder "El técnico no es válido." en su
 * campo si no es un UUID. Un {@code equipoId} o {@code tipoServicioId} que no es un UUID da 400 "El cuerpo del pedido
 * no es válido.", como los demás ids del cuerpo en la API.
 */
public record CrearOrdenRequest(
        @NotNull(message = "El equipo es obligatorio.")
        UUID equipoId,

        @NotNull(message = "El tipo de servicio es obligatorio.")
        UUID tipoServicioId,

        @FechaProgramadaValida
        String fechaProgramada,

        @Size(max = 2000, message = "Las instrucciones no pueden superar 2000 caracteres.")
        String instrucciones,

        @Pattern(regexp = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}",
                message = "El técnico no es válido.")
        String tecnicoId) {

    public CrearOrdenRequest {
        fechaProgramada = fechaProgramada == null ? null : fechaProgramada.trim();
        instrucciones = opcional(instrucciones);
        tecnicoId = opcional(tecnicoId);
    }

    /** La fecha ya validada. */
    public LocalDate fecha() {
        return FechaProgramadaValida.Validador.leer(fechaProgramada);
    }

    /** El técnico elegido, o null para dejar la OT sin asignar. */
    public UUID tecnico() {
        return tecnicoId == null ? null : UUID.fromString(tecnicoId);
    }

    private static String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
