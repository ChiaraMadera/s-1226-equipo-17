package com.fieldflow.comun.paginacion;

import java.util.List;
import java.util.function.Function;

import org.springframework.data.domain.Page;

/** Lista paginada común: { contenido, pagina, tamano, totalElementos, totalPaginas }. */
public record PaginaResponse<T>(List<T> contenido, int pagina, int tamano, long totalElementos, int totalPaginas) {

    public static <E, T> PaginaResponse<T> de(Page<E> pagina, Function<E, T> convertir) {
        return new PaginaResponse<>(pagina.getContent().stream().map(convertir).toList(), pagina.getNumber(),
                pagina.getSize(), pagina.getTotalElements(), pagina.getTotalPages());
    }
}
