package com.fieldflow.ordenes.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Una OT finalizada del mismo equipo en el detalle de una OT (CU-08, {@code historialEquipo}): { id, numero,
 * tipoServicio, finalizadaEn, observaciones }, con {@code tipoServicio} como nombre y las observaciones recortadas a
 * {@value #MAXIMO_OBSERVACIONES} caracteres (el historial completo está en la pantalla del equipo, CU-09).
 */
public record HistorialEquipoResponse(UUID id, long numero, String tipoServicio, Instant finalizadaEn,
        String observaciones) {

    public static final int MAXIMO_OBSERVACIONES = 200;

    public HistorialEquipoResponse {
        observaciones = recortar(observaciones);
    }

    /**
     * Sin observaciones: la OT todavía no las guarda (llegan con CU-11 y CU-12, S2 de CU-08), así que van null. Lo usa
     * la consulta JPQL de {@code OrdenTrabajoRepository#historialDelEquipo}.
     */
    public HistorialEquipoResponse(UUID id, long numero, String tipoServicio, Instant finalizadaEn) {
        this(id, numero, tipoServicio, finalizadaEn, null);
    }

    /** Los primeros 200 caracteres (puntos de código, sin cortar un emoji a la mitad), o el texto tal cual. */
    static String recortar(String texto) {
        if (texto == null || texto.codePointCount(0, texto.length()) <= MAXIMO_OBSERVACIONES) {
            return texto;
        }
        return texto.substring(0, texto.offsetByCodePoints(0, MAXIMO_OBSERVACIONES));
    }
}
