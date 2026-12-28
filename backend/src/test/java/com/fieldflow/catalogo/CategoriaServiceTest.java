package com.fieldflow.catalogo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;

import com.fieldflow.catalogo.dto.CategoriaRequest;
import com.fieldflow.catalogo.dto.CategoriaResumenResponse;
import com.fieldflow.comun.paginacion.PaginaRequest;
import com.fieldflow.comun.paginacion.PaginaResponse;
import com.fieldflow.comun.error.NegocioException;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxy;
import ch.qos.logback.core.read.ListAppender;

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

    /** S4: el vencimiento del bloqueo sigue respondiendo 409 CATEGORIA_OCUPADA y además deja un WARN en el log. */
    @Test
    void vencerElBloqueoRegistraUnWarnConElIdYLaExcepcionOriginal() {
        UUID id = UUID.randomUUID();
        CannotAcquireLockException timeout = new CannotAcquireLockException("lock timeout");
        when(categorias.buscarParaModificar(id)).thenThrow(timeout);
        Logger logger = (Logger) LoggerFactory.getLogger(CategoriaService.class);
        ListAppender<ILoggingEvent> eventos = new ListAppender<>();
        eventos.start();
        logger.addAppender(eventos);
        Throwable ex;
        try {
            ex = catchThrowable(() -> servicio.darDeBaja(id));
        } finally {
            logger.detachAppender(eventos);
        }

        assertThat(ex).isInstanceOf(NegocioException.class);
        NegocioException negocio = (NegocioException) ex;
        assertThat(negocio.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(negocio.getCodigo()).isEqualTo("CATEGORIA_OCUPADA");
        assertThat(negocio.getMessage())
                .isEqualTo("La categoría está siendo modificada por otra persona. Intenta nuevamente.");
        assertThat(eventos.list).hasSize(1);
        ILoggingEvent warn = eventos.list.get(0);
        assertThat(warn.getLevel()).isEqualTo(Level.WARN);
        assertThat(warn.getFormattedMessage()).contains(id.toString());
        assertThat(((ThrowableProxy) warn.getThrowableProxy()).getThrowable()).isSameAs(timeout);
    }

    /**
     * R4-001 (CU-04): la cantidad de equipos de una página del listado sale de una sola consulta agrupada con los ids de
     * la página, no de un COUNT por categoría. Una categoría que la consulta no devuelve tiene 0.
     */
    @Test
    void listarCuentaLosEquiposDeLaPaginaConUnaSolaConsulta() {
        Categoria bombas = new Categoria("Bombas", List.of());
        Categoria motores = new Categoria("Motores", List.of());
        Categoria valvulas = new Categoria("Válvulas", List.of());
        when(categorias.buscar(anyBoolean(), anyString(), any())).thenReturn(
                new PageImpl<>(List.of(bombas, motores, valvulas), PageRequest.of(0, 20), 3));
        when(categorias.contarEquiposActivosPorCategoria(any())).thenReturn(List.<Object[]>of(
                new Object[] { bombas.getId(), 3L }, new Object[] { valvulas.getId(), 1L }));

        PaginaResponse<CategoriaResumenResponse> pagina = servicio.listar(null, true, new PaginaRequest(0, 20));

        assertThat(pagina.contenido()).extracting(CategoriaResumenResponse::cantidadEquipos).containsExactly(3L, 0L, 1L);
        verify(categorias, times(1)).contarEquiposActivosPorCategoria(
                List.of(bombas.getId(), motores.getId(), valvulas.getId()));
        verify(categorias, never()).contarEquiposActivos(any());
    }

    /** R4-001: una página vacía no consulta equipos (la consulta no admite una lista de ids vacía). */
    @Test
    void listarUnaPaginaVaciaNoCuentaEquipos() {
        when(categorias.buscar(anyBoolean(), anyString(), any())).thenReturn(
                new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        assertThat(servicio.listar(null, true, new PaginaRequest(0, 20)).contenido()).isEmpty();
        verify(categorias, never()).contarEquiposActivosPorCategoria(any());
        verify(categorias, never()).contarEquiposActivos(any());
    }
}
