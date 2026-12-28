package com.fieldflow.clientes;

import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fieldflow.clientes.dto.SedeRequest;
import com.fieldflow.clientes.dto.SedeResponse;
import com.fieldflow.comun.error.NegocioException;
import com.fieldflow.comun.paginacion.PaginaRequest;
import com.fieldflow.comun.paginacion.PaginaResponse;

/** CU-03: alta, edición, consulta, listado por cliente y baja lógica de sedes. */
@Service
public class SedeService {

    private static final Sort POR_NOMBRE = Sort.by(Sort.Order.asc("nombre").ignoreCase(), Sort.Order.asc("id"));

    private final SedeRepository sedes;
    private final ClienteRepository clientes;

    public SedeService(SedeRepository sedes, ClienteRepository clientes) {
        this.sedes = sedes;
        this.clientes = clientes;
    }

    /** Lista las sedes de un cliente, aunque el cliente esté de baja. */
    @Transactional(readOnly = true)
    public PaginaResponse<SedeResponse> listar(UUID clienteId, boolean activo, PaginaRequest pagina) {
        buscarCliente(clienteId);
        return PaginaResponse.de(
                sedes.findByClienteIdAndActivo(clienteId, activo, pagina.aPageRequest(POR_NOMBRE)), SedeResponse::de);
    }

    @Transactional(readOnly = true)
    public SedeResponse consultar(UUID id) {
        return SedeResponse.de(buscarSede(id));
    }

    @Transactional
    public SedeResponse crear(UUID clienteId, SedeRequest pedido) {
        Cliente cliente = buscarCliente(clienteId);
        if (!cliente.isActivo()) {
            throw new NegocioException(HttpStatus.CONFLICT, "CLIENTE_INACTIVO", "El cliente está dado de baja.");
        }
        Sede sede = new Sede(cliente.getId(), pedido.nombre(), pedido.direccion(), pedido.contactoNombre(),
                pedido.contactoTelefono());
        return SedeResponse.de(sedes.saveAndFlush(sede));
    }

    /**
     * PUT reemplaza todos los campos. El cliente no se cambia: no viaja en el cuerpo. Los textos ya llegan
     * recortados y el contacto en blanco como null ({@link SedeRequest}).
     */
    @Transactional
    public SedeResponse editar(UUID id, SedeRequest pedido) {
        Sede sede = buscarSede(id);
        sede.actualizarDatos(pedido.nombre(), pedido.direccion(), pedido.contactoNombre(), pedido.contactoTelefono());
        return SedeResponse.de(sedes.saveAndFlush(sede));
    }

    /**
     * Baja lógica; si ya estaba de baja no cambia nada. Falta 409 SEDE_CON_OT_ABIERTAS (propuesta), que espera a
     * que existan las OT (CU-06). Los equipos de la sede no la impiden: el issue #4 solo pide la sede activa al crear
     * un equipo (409 SEDE_INACTIVA).
     */
    @Transactional
    public void darDeBaja(UUID id) {
        buscarSede(id).darDeBaja();
    }

    private Cliente buscarCliente(UUID id) {
        return clientes.findById(id).orElseThrow(
                () -> new NegocioException(HttpStatus.NOT_FOUND, "CLIENTE_NO_ENCONTRADO", "El cliente no existe."));
    }

    /**
     * La sede, o 404 SEDE_NO_ENCONTRADA. Pública para CU-04: {@code EquipoService} la usa al listar y crear los equipos
     * de una sede.
     */
    public Sede buscarSede(UUID id) {
        return sedes.findById(id).orElseThrow(
                () -> new NegocioException(HttpStatus.NOT_FOUND, "SEDE_NO_ENCONTRADA", "La sede no existe."));
    }
}
