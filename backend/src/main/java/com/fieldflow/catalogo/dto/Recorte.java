package com.fieldflow.catalogo.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Normalización de los textos de entrada antes de validar (CU-13 S5): lo que se valida es lo que se guarda. Mismo
 * criterio que {@code com.fieldflow.clientes.dto.Recorte}, que es privado de su paquete.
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

    /** Opciones de una lista: cada una se recorta; una lista vacía es ausente (null). Los null quedan para validar. */
    static List<String> opciones(List<String> valores) {
        if (valores == null || valores.isEmpty()) {
            return null;
        }
        List<String> recortadas = new ArrayList<>(valores.size());
        valores.forEach(v -> recortadas.add(obligatorio(v)));
        return Collections.unmodifiableList(recortadas);
    }

    /** Lista de datos: null es una lista vacía (el campo es opcional). Los elementos null quedan para validar. */
    static <T> List<T> lista(List<T> valores) {
        return valores == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(valores));
    }
}
