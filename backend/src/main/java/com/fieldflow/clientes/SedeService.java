package com.fieldflow.clientes;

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

import com.fieldflow.clientes.dto.SedeRequest;
import com.fieldflow.clientes.dto.SedeResponse;
import com.fieldflow.comun.error.NegocioException;
import com.fieldflow.comun.paginacion.PaginaRequest;
import com.fieldflow.comun.paginacion.PaginaResponse;
import com.fieldflow.ordenes.OrdenesAbiertas;

/** CU-03: alta, edición, consulta, listado por cliente y baja lógica de sedes. */
@Service
public class SedeService {

    private static final Logger log = LoggerFactory.getLogger(SedeService.class);

    private static final Sort POR_NOMBRE = Sort.by(Sort.Order.asc("nombre").ignoreCase(), Sort.Order.asc("id"));

    private final SedeRepository sedes;
    private final ClienteRepository clientes;
    private final OrdenesAbiertas ordenesAbiertas;

    public SedeService(SedeRepository sedes, ClienteRepository clientes, OrdenesAbiertas ordenesAbiertas) {
        this.sedes = sedes;
        this.clientes = clientes;
        this.ordenesAbiertas = ordenesAbiertas;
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
     * Baja lógica; si ya estaba de baja no cambia nada (204). Con OT sin finalizar en sus equipos, 409
     * SEDE_CON_OT_ABIERTAS (issue #3, propuesta; CU-06 S7) y la sede sigue activa. La sede se carga bloqueada (FOR
     * UPDATE) antes de contar, como en {@link ClienteService#darDeBaja} (R4-001). Los equipos de la sede no la impiden:
     * el issue #4 solo pide la sede activa al crear un equipo (409 SEDE_INACTIVA).
     */
    @Transactional
    public void darDeBaja(UUID id) {
        Sede sede = bloqueado(() -> sedes.buscarParaModificar(id), id);
        if (!sede.isActivo()) {
            return;
        }
        if (ordenesAbiertas.hayDeLaSede(id)) {
            throw new NegocioException(HttpStatus.CONFLICT, "SEDE_CON_OT_ABIERTAS",
                    "No se puede dar de baja: la sede tiene OT sin finalizar.");
        }
        sede.darDeBaja();
    }

    /**
     * La sede con bloqueo compartido (FOR SHARE) hasta el fin de la transacción, o 404 SEDE_NO_ENCONTRADA. Para CU-06
     * S7, como {@link ClienteService#buscarParaUsar}. Tiene que llamarse dentro de una transacción.
     */
    public Sede buscarParaUsar(UUID id) {
        return bloqueado(() -> sedes.buscarParaUsar(id), id);
    }

    /**
     * Carga la fila con la consulta de bloqueo ({@code buscarParaModificar} o {@code buscarParaUsar}), o 404. Si otra
     * transacción retiene un bloqueo incompatible más de 5 s, Postgres cancela la consulta ("lock timeout") y Spring
     * lanza {@link CannotAcquireLockException}: se responde 409 SEDE_OCUPADA en lugar de 500, con un WARN en el log
     * (CU-06 S7, decisión L9; el texto copia el de CATEGORIA_OCUPADA y TIPO_SERVICIO_OCUPADO, no está en el issue).
     */
    private Sede bloqueado(Supplier<Optional<Sede>> consulta, UUID id) {
        try {
            return consulta.get().orElseThrow(SedeService::sedeNoEncontrada);
        } catch (CannotAcquireLockException ex) {
            log.warn("Venció la espera del bloqueo de la sede {}", id, ex);
            throw new NegocioException(HttpStatus.CONFLICT, "SEDE_OCUPADA",
                    "La sede está siendo modificada por otra persona. Intenta nuevamente.");
        }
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
        return sedes.findById(id).orElseThrow(SedeService::sedeNoEncontrada);
    }

    private static NegocioException sedeNoEncontrada() {
        return new NegocioException(HttpStatus.NOT_FOUND, "SEDE_NO_ENCONTRADA", "La sede no existe.");
    }
}
