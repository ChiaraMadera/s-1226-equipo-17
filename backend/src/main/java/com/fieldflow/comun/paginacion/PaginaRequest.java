package com.fieldflow.comun.paginacion;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Parámetros {@code ?pagina=0&tamano=20} de cualquier lista paginada. Se recibe con
 * {@code @Valid @ModelAttribute}: fuera de rango responde 400 VALIDACION con {@code campos.pagina} o
 * {@code campos.tamano}, también si {@code pagina * tamano} no cabe en un int ({@link PaginaEnRango}).
 * Los mensajes no están en ningún issue (señalarlo en el PR).
 */
@PaginaEnRango
public record PaginaRequest(
        @Min(value = 0, message = "La página no puede ser negativa.")
        Integer pagina,

        @Min(value = PaginaRequest.TAMANO_MINIMO, message = PaginaRequest.MENSAJE_TAMANO)
        @Max(value = PaginaRequest.TAMANO_MAXIMO, message = PaginaRequest.MENSAJE_TAMANO)
        Integer tamano) {

    public static final int PAGINA_POR_DEFECTO = 0;
    public static final int TAMANO_POR_DEFECTO = 20;
    public static final int TAMANO_MINIMO = 1;
    public static final int TAMANO_MAXIMO = 100;
    static final String MENSAJE_TAMANO =
            "El tamaño de página debe estar entre " + TAMANO_MINIMO + " y " + TAMANO_MAXIMO + ".";

    public PaginaRequest {
        pagina = pagina == null ? PAGINA_POR_DEFECTO : pagina;
        tamano = tamano == null ? TAMANO_POR_DEFECTO : tamano;
    }

    public PageRequest aPageRequest(Sort orden) {
        return PageRequest.of(pagina, tamano, orden);
    }
}
