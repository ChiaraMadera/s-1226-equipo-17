package com.fieldflow.catalogo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import com.fieldflow.catalogo.dto.CategoriaRequest;
import com.fieldflow.comun.error.NegocioException;

/** Dos pedidos simultáneos con el mismo nombre: el índice único de la base también responde 409, no 500. */
class CategoriaServiceTest {

    private final CategoriaRepository categorias = mock(CategoriaRepository.class);
    private final CategoriaService servicio = new CategoriaService(categorias);

    private static DataIntegrityViolationException violacion(String detalle) {
        return new DataIntegrityViolationException("could not execute statement", new SQLException(detalle));
    }

    @Test
    void crearTraduceElIndiceUnicoDeNombreA409CategoriaDuplicada() {
        when(categorias.saveAndFlush(any())).thenThrow(
                violacion("duplicate key value violates unique constraint \"categorias_nombre_activo_unico\""));

        Throwable ex = catchThrowable(() -> servicio.crear(new CategoriaRequest("Maquinaria", List.of())));

        assertThat(ex).isInstanceOf(NegocioException.class);
        NegocioException negocio = (NegocioException) ex;
        assertThat(negocio.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(negocio.getCodigo()).isEqualTo("CATEGORIA_DUPLICADA");
        assertThat(negocio.getMessage()).isEqualTo("Ya existe una categoría con ese nombre.");
    }

    @Test
    void editarTraduceElIndiceUnicoDeNombreA409CategoriaDuplicada() {
        Categoria existente = new Categoria("Vieja", List.of());
        when(categorias.buscarParaModificar(any())).thenReturn(Optional.of(existente));
        when(categorias.saveAndFlush(any())).thenThrow(
                violacion("duplicate key value violates unique constraint \"categorias_nombre_activo_unico\""));

        Throwable ex = catchThrowable(() -> servicio.editar(UUID.randomUUID(), new CategoriaRequest("Nueva", List.of())));

        assertThat(ex).isInstanceOf(NegocioException.class);
        assertThat(((NegocioException) ex).getCodigo()).isEqualTo("CATEGORIA_DUPLICADA");
    }

    @Test
    void otraViolacionDeIntegridadNoSeTraduce() {
        DataIntegrityViolationException otra = violacion("violates foreign key constraint \"otra\"");
        when(categorias.saveAndFlush(any())).thenThrow(otra);

        Throwable ex = catchThrowable(() -> servicio.crear(new CategoriaRequest("Maquinaria", List.of())));

        assertThat(ex).isSameAs(otra);
    }
}
