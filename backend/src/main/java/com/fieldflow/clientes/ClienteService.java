package com.fieldflow.clientes;

import java.util.Locale;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fieldflow.clientes.dto.ClienteRequest;
import com.fieldflow.clientes.dto.ClienteResponse;
import com.fieldflow.comun.error.NegocioException;
import com.fieldflow.comun.paginacion.PaginaRequest;
import com.fieldflow.comun.paginacion.PaginaResponse;

/** CU-02: alta, edición, consulta, listado y baja lógica de clientes. */
@Service
public class ClienteService {

    private static final Sort POR_NOMBRE = Sort.by(Sort.Order.asc("nombre").ignoreCase(), Sort.Order.asc("id"));

    private final ClienteRepository clientes;

    public ClienteService(ClienteRepository clientes) {
        this.clientes = clientes;
    }

    /** {@code texto} busca dentro del nombre sin distinguir mayúsculas; vacío lista todos. */
    @Transactional(readOnly = true)
    public PaginaResponse<ClienteResponse> listar(String texto, boolean activo, PaginaRequest pagina) {
        return PaginaResponse.de(clientes.buscar(activo, patron(texto), pagina.aPageRequest(POR_NOMBRE)),
                ClienteResponse::de);
    }

    @Transactional(readOnly = true)
    public ClienteResponse consultar(UUID id) {
        return ClienteResponse.de(buscarCliente(id));
    }

    @Transactional
    public ClienteResponse crear(ClienteRequest pedido) {
        Cliente cliente = new Cliente(pedido.nombre(), pedido.email(), pedido.telefono());
        return ClienteResponse.de(clientes.saveAndFlush(cliente));
    }

    /**
     * PUT reemplaza todos los campos: los opcionales omitidos quedan en null. El estado no se toca. Los textos ya
     * llegan recortados y los opcionales en blanco como null ({@link ClienteRequest}).
     */
    @Transactional
    public ClienteResponse editar(UUID id, ClienteRequest pedido) {
        Cliente cliente = buscarCliente(id);
        cliente.actualizarDatos(pedido.nombre(), pedido.email(), pedido.telefono());
        return ClienteResponse.de(clientes.saveAndFlush(cliente));
    }

    /**
     * Baja lógica; si ya estaba de baja no cambia nada. Falta 409 CLIENTE_CON_OT_ABIERTAS (propuesta), que espera
     * a que existan las OT (CU-06).
     */
    @Transactional
    public void darDeBaja(UUID id) {
        buscarCliente(id).darDeBaja();
    }

    private Cliente buscarCliente(UUID id) {
        return clientes.findById(id).orElseThrow(
                () -> new NegocioException(HttpStatus.NOT_FOUND, "CLIENTE_NO_ENCONTRADO", "El cliente no existe."));
    }

    /** Texto en minúsculas con % y _ escapados, para buscar "contiene" sin distinguir mayúsculas. */
    private static String patron(String texto) {
        if (texto == null || texto.isBlank()) {
            return "%";
        }
        String escapado = texto.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escapado + "%";
    }
}
