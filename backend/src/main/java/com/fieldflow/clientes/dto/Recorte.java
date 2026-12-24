package com.fieldflow.clientes.dto;

/**
 * Normalización de los textos de entrada antes de validar (CU-02/CU-03, S6 A): así lo que se valida es lo que se
 * guarda. La usan los constructores compactos de {@link ClienteRequest} y {@link SedeRequest}.
 */
final class Recorte {

    private Recorte() {
    }

    /** Obligatorio: se recorta; null sigue siendo null para que {@code @NotBlank} dé su mensaje. */
    static String obligatorio(String valor) {
        return valor == null ? null : valor.trim();
    }

    /** Opcional: se recorta y, si queda vacío, es ausente (null). */
    static String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
