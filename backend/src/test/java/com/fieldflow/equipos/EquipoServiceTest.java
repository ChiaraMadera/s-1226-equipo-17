package com.fieldflow.equipos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import com.fieldflow.catalogo.Categoria;
import com.fieldflow.catalogo.CategoriaService;
import com.fieldflow.clientes.Sede;
import com.fieldflow.clientes.SedeService;
import com.fieldflow.comun.error.NegocioException;
import com.fieldflow.equipos.dto.EquipoRequest;
import com.fieldflow.ordenes.OrdenesAbiertas;

import jakarta.persistence.EntityManager;

/**
 * R3-002 (CU-04): dos pedidos simultáneos con el mismo código pasan la verificación previa
 * ({@code existsByCodigoAndIdNot} da false) y la base rechaza el segundo por el índice único equipos_codigo_unico (V8).
 * Ese camino ({@code EquipoService.guardar}) también responde 409 CODIGO_DUPLICADO, no 500. Otra violación de
 * integridad no se traduce. Con dobles, el camino del índice se ejerce siempre, sin depender de tiempos.
 */
class EquipoServiceTest {

    private static final String INDICE = "duplicate key value violates unique constraint \"equipos_codigo_unico\"";

    private final EquipoRepository equipos = mock(EquipoRepository.class);
    private final SedeService sedes = mock(SedeService.class);
    private final CategoriaService categorias = mock(CategoriaService.class);
    private final EquipoService servicio = new EquipoService(equipos, sedes, categorias, mock(EntityManager.class),
            mock(OrdenesAbiertas.class));

    private final Categoria bombas = new Categoria("Bombas", List.of());
    private final Sede planta = new Sede(UUID.randomUUID(), "Planta", "Calle 1", null, null);

    private static DataIntegrityViolationException violacion(String detalle) {
        return new DataIntegrityViolationException("could not execute statement", new SQLException(detalle));
    }

    private static EquipoRequest pedido(UUID categoriaId) {
        return new EquipoRequest("B-1", "Bomba", categoriaId, null, null, null, Map.of());
    }

    private static void esDuplicado(Throwable ex) {
        assertThat(ex).isInstanceOf(NegocioException.class);
        NegocioException negocio = (NegocioException) ex;
        assertThat(negocio.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(negocio.getCodigo()).isEqualTo("CODIGO_DUPLICADO");
        assertThat(negocio.getMessage()).isEqualTo("Ya existe un equipo con ese código.");
        assertThat(negocio.getCampos()).isEmpty();
    }

    @Test
    void crearTraduceElIndiceUnicoDeCodigoA409CodigoDuplicado() {
        when(sedes.buscarSede(planta.getId())).thenReturn(planta);
        when(categorias.buscarParaModificar(bombas.getId())).thenReturn(bombas);
        when(equipos.existsByCodigoAndIdNot(any(), any())).thenReturn(false);
        when(equipos.saveAndFlush(any())).thenThrow(violacion(INDICE));

        esDuplicado(catchThrowable(() -> servicio.crear(planta.getId(), pedido(bombas.getId()))));
    }

    @Test
    void editarTraduceElIndiceUnicoDeCodigoA409CodigoDuplicado() {
        Equipo existente = new Equipo(planta.getId(), bombas, "B-0", "Bomba", null, null, null, Map.of());
        when(equipos.findById(existente.getId())).thenReturn(Optional.of(existente));
        when(equipos.existsByCodigoAndIdNot(any(), any())).thenReturn(false);
        when(equipos.saveAndFlush(any())).thenThrow(violacion(INDICE));

        esDuplicado(catchThrowable(() -> servicio.editar(existente.getId(), pedido(null))));
    }

    @Test
    void otraViolacionDeIntegridadNoSeTraduce() {
        DataIntegrityViolationException otra = violacion("violates foreign key constraint \"equipos_sede_id_fkey\"");
        when(sedes.buscarSede(planta.getId())).thenReturn(planta);
        when(categorias.buscarParaModificar(bombas.getId())).thenReturn(bombas);
        when(equipos.saveAndFlush(any())).thenThrow(otra);

        assertThat(catchThrowable(() -> servicio.crear(planta.getId(), pedido(bombas.getId())))).isSameAs(otra);
    }
}
