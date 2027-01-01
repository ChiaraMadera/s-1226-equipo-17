package com.fieldflow.clientes;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fieldflow.clientes.dto.ClienteRequest;
import com.fieldflow.clientes.dto.ClienteResponse;
import com.fieldflow.comun.error.NegocioException;
import com.fieldflow.comun.paginacion.PaginaRequest;
import com.fieldflow.comun.paginacion.PaginaResponse;
import com.fieldflow.ordenes.OrdenesAbiertas;

/** CU-02: alta, edición, consulta, listado y baja lógica de clientes. */
@Service
public class ClienteService {

    private static final Logger log = LoggerFactory.getLogger(ClienteService.class);

    private static final Sort POR_NOMBRE = Sort.by(Sort.Order.asc("nombre").ignoreCase(), Sort.Order.asc("id"));

    private final ClienteRepository clientes;
    private final OrdenesAbiertas ordenesAbiertas;

    public ClienteService(ClienteRepository clientes, OrdenesAbiertas ordenesAbiertas) {
        this.clientes = clientes;
        this.ordenesAbiertas = ordenesAbiertas;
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
     * Baja lógica; si ya estaba de baja no cambia nada (204). Con OT sin finalizar en los equipos de cualquiera de sus
     * sedes, 409 CLIENTE_CON_OT_ABIERTAS (issue #2, propuesta; CU-06 S7) y el cliente sigue activo. El cliente se carga
     * bloqueado (FOR UPDATE) antes de contar: una OT que se está creando para él lo tiene con FOR SHARE
     * ({@link #buscarParaUsar}), así que la baja la espera y la cuenta (R4-001).
     */
    @Transactional
    public void darDeBaja(UUID id) {
        Cliente cliente = bloqueado(() -> clientes.buscarParaModificar(id), id);
        if (!cliente.isActivo()) {
            return;
        }
        if (ordenesAbiertas.hayDelCliente(id)) {
            throw new NegocioException(HttpStatus.CONFLICT, "CLIENTE_CON_OT_ABIERTAS",
                    "No se puede dar de baja: el cliente tiene OT sin finalizar.");
        }
        cliente.darDeBaja();
    }

    /**
     * El cliente con bloqueo compartido (FOR SHARE) hasta el fin de la transacción, o 404 CLIENTE_NO_ENCONTRADO. Para
     * CU-06 S7: {@code OrdenService.crear} lo usa para que una baja simultánea y la OT nueva se esperen. Tiene que
     * llamarse dentro de una transacción.
     */
    public Cliente buscarParaUsar(UUID id) {
        return bloqueado(() -> clientes.buscarParaUsar(id), id);
    }

    /**
     * Carga la fila con la consulta de bloqueo ({@code buscarParaModificar} o {@code buscarParaUsar}), o 404. Si otra
     * transacción retiene un bloqueo incompatible más de 5 s, Postgres cancela la consulta ("lock timeout") y Spring
     * lanza {@link CannotAcquireLockException}: se responde 409 CLIENTE_OCUPADO en lugar de 500, con un WARN en el log
     * (CU-06 S7, decisión L9; el texto copia el de CATEGORIA_OCUPADA y TIPO_SERVICIO_OCUPADO, no está en el issue).
     */
    private Cliente bloqueado(Supplier<Optional<Cliente>> consulta, UUID id) {
        try {
            return consulta.get().orElseThrow(ClienteService::clienteNoEncontrado);
        } catch (CannotAcquireLockException ex) {
            log.warn("Venció la espera del bloqueo del cliente {}", id, ex);
            throw new NegocioException(HttpStatus.CONFLICT, "CLIENTE_OCUPADO",
                    "El cliente está siendo modificado por otra persona. Intenta nuevamente.");
        }
    }

    private Cliente buscarCliente(UUID id) {
        return clientes.findById(id).orElseThrow(ClienteService::clienteNoEncontrado);
    }

    private static NegocioException clienteNoEncontrado() {
        return new NegocioException(HttpStatus.NOT_FOUND, "CLIENTE_NO_ENCONTRADO", "El cliente no existe.");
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
