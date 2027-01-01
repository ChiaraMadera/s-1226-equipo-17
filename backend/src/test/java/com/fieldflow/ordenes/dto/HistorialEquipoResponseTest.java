package com.fieldflow.ordenes.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/**
 * CU-08 S3: las observaciones del historial del equipo se recortan a 200 caracteres. Se prueba sobre el DTO porque la
 * OT todavía no guarda observaciones (llegan con CU-11 y CU-12), así que por la API hoy siempre van null.
 */
class HistorialEquipoResponseTest {

    private static HistorialEquipoResponse conObservaciones(String observaciones) {
        return new HistorialEquipoResponse(UUID.randomUUID(), 998, "Mantenimiento de compresor",
                Instant.parse("2025-12-10T16:00:00Z"), observaciones);
    }

    @Test
    void observacionesDeMasDe200CaracteresSeRecortanA200() {
        String largas = "a".repeat(150) + "b".repeat(100);
        assertThat(conObservaciones(largas).observaciones()).isEqualTo("a".repeat(150) + "b".repeat(50));
    }

    @Test
    void observacionesDe200CaracteresOMenosQuedanIguales() {
        assertThat(conObservaciones("x".repeat(200)).observaciones()).isEqualTo("x".repeat(200));
        assertThat(conObservaciones("Cambio de filtro de aceite.").observaciones())
                .isEqualTo("Cambio de filtro de aceite.");
    }

    @Test
    void elRecorteNoPartePuntosDeCodigo() {
        String conEmoji = "😀".repeat(201);
        assertThat(conObservaciones(conEmoji).observaciones()).isEqualTo("😀".repeat(200));
    }

    @Test
    void sinObservacionesVanNull() {
        assertThat(conObservaciones(null).observaciones()).isNull();
        assertThat(new HistorialEquipoResponse(UUID.randomUUID(), 1, "Tipo", Instant.EPOCH).observaciones()).isNull();
    }
}
