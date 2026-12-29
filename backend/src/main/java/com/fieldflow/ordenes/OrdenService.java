package com.fieldflow.ordenes;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fieldflow.auth.TecnicoService;
import com.fieldflow.auth.Usuario;
import com.fieldflow.catalogo.TipoServicio;
import com.fieldflow.catalogo.TipoServicioService;
import com.fieldflow.clientes.Cliente;
import com.fieldflow.clientes.ClienteService;
import com.fieldflow.clientes.Sede;
import com.fieldflow.clientes.SedeService;
import com.fieldflow.clientes.dto.ClienteResponse;
import com.fieldflow.comun.error.NegocioException;
import com.fieldflow.equipos.Equipo;
import com.fieldflow.equipos.EquipoService;
import com.fieldflow.equipos.dto.EquipoResponse;
import com.fieldflow.ordenes.dto.CrearOrdenRequest;
import com.fieldflow.ordenes.dto.OrdenResponse;
import com.fieldflow.ordenes.dto.ReferenciaResponse;

import jakarta.persistence.EntityManager;

/** CU-06: crear una OT. */
@Service
public class OrdenService {

    private final OrdenTrabajoRepository ordenes;
    private final EquipoService equipos;
    private final SedeService sedes;
    private final ClienteService clientes;
    private final TipoServicioService tipos;
    private final TecnicoService tecnicos;
    private final EntityManager entityManager;

    public OrdenService(OrdenTrabajoRepository ordenes, EquipoService equipos, SedeService sedes,
            ClienteService clientes, TipoServicioService tipos, TecnicoService tecnicos, EntityManager entityManager) {
        this.ordenes = ordenes;
        this.equipos = equipos;
        this.sedes = sedes;
        this.clientes = clientes;
        this.tipos = tipos;
        this.tecnicos = tecnicos;
        this.entityManager = entityManager;
    }

    /**
     * Crea la OT (issue #6). Los 400 ya los dio la validación del pedido. Después, en este orden: los 404 (equipo, tipo
     * de servicio, técnico) y los 409 de la tabla de errores (EQUIPO_INACTIVO si el equipo, su sede o su cliente están
     * de baja; TIPO_SERVICIO_INACTIVO; TIPO_SERVICIO_NO_APLICA si el tipo no es de la categoría del equipo;
     * TIPO_SERVICIO_SIN_CHECKLIST, S2; TECNICO_INACTIVO). Un pedido rechazado no crea nada. Un usuario que no es técnico
     * en {@code tecnicoId} es TECNICO_NO_ENCONTRADO, como en CU-05. El número sale de la secuencia de la base (S3).
     * <p>
     * S7 (R4-001): las cinco filas que la OT referencia se cargan con bloqueo compartido (SELECT ... FOR SHARE, espera
     * máxima 5 s) hasta el fin de la transacción, siempre en este orden: equipo → su sede → su cliente → tipo de
     * servicio → técnico. Cada baja toma FOR UPDATE sobre su propia fila antes de mirar las OT, así que una baja sin
     * confirmar hace esperar a la creación (que después ve {@code activo} confirmado: 409 EQUIPO_INACTIVO,
     * TIPO_SERVICIO_INACTIVO o TECNICO_INACTIVO) y una creación sin confirmar hace esperar a la baja (que después cuenta
     * la OT: 409 ..._CON_OT_ABIERTAS). Dos creaciones no se esperan. Si vence la espera del tipo de servicio, 409
     * TIPO_SERVICIO_OCUPADO; la de las otras filas, 409 EQUIPO_OCUPADO, SEDE_OCUPADA, CLIENTE_OCUPADO o TECNICO_OCUPADO
     * (decisión L9; los mapea el {@code buscarParaUsar} de cada service).
     * Ver docs/arquitectura.md y el ADR 0010.
     */
    @Transactional
    public OrdenResponse crear(CrearOrdenRequest pedido, UUID usuarioId) {
        Equipo equipoBloqueado = equipos.buscarParaUsar(pedido.equipoId());
        Sede sede = sedes.buscarParaUsar(equipoBloqueado.getSedeId());
        Cliente cliente = clientes.buscarParaUsar(sede.getClienteId());
        TipoServicio tipo = tipos.buscarParaUsar(pedido.tipoServicioId());
        Usuario tecnico = pedido.tecnico() == null ? null : tecnicos.buscarParaUsar(pedido.tecnico());
        EquipoResponse equipo = equipos.consultar(equipoBloqueado.getId());

        if (!equipo.activo() || !sede.isActivo() || !cliente.isActivo()) {
            throw conflicto("EQUIPO_INACTIVO",
                    "El equipo no está disponible: él, su sede o su cliente están dados de baja.");
        }
        if (!tipo.isActivo()) {
            throw conflicto("TIPO_SERVICIO_INACTIVO", "El tipo de servicio no está disponible.");
        }
        if (!tipo.getCategoria().getId().equals(equipo.categoria().id())) {
            throw conflicto("TIPO_SERVICIO_NO_APLICA", "El tipo de servicio no corresponde a la categoría del equipo.");
        }
        if (tipo.getItems().isEmpty()) {
            throw conflicto("TIPO_SERVICIO_SIN_CHECKLIST", "El tipo de servicio no tiene checklist.");
        }
        if (tecnico != null && !tecnico.isActivo()) {
            throw conflicto("TECNICO_INACTIVO", "El técnico no está disponible.");
        }

        Usuario creador = entityManager.find(Usuario.class, usuarioId);
        if (creador == null) {
            throw new IllegalStateException("No existe el usuario del token: " + usuarioId);
        }
        OrdenTrabajo orden = new OrdenTrabajo(ordenes.siguienteNumero(), equipoBloqueado, tipo, tecnico,
                pedido.fecha(), pedido.instrucciones(), creador, Instant.now().truncatedTo(ChronoUnit.MICROS));
        return respuesta(ordenes.saveAndFlush(orden), equipo, sede, ClienteResponse.de(cliente));
    }

    private static OrdenResponse respuesta(OrdenTrabajo o, EquipoResponse equipo, Sede sede,
            ClienteResponse cliente) {
        return new OrdenResponse(o.getId(), o.getNumero(), o.getEstado(), o.getFechaProgramada(),
                o.getInstrucciones(), o.getCreadaEn(), o.getIniciadaEn(), o.getFinalizadaEn(),
                o.getFotosAntesMinimas(), o.getFotosDespuesMinimas(), o.getVersion(),
                new ReferenciaResponse(cliente.id(), cliente.nombre()),
                new OrdenResponse.SedeOrden(sede.getId(), sede.getNombre(), sede.getDireccion(),
                        sede.getContactoNombre(), sede.getContactoTelefono()),
                OrdenResponse.EquipoOrden.de(equipo),
                new ReferenciaResponse(o.getTipoServicio().getId(), o.getTipoServicio().getNombre()),
                referencia(o.getTecnico()), referencia(o.getCreadaPor()),
                o.getChecklist().stream().map(i -> new OrdenResponse.ItemOrdenResponse(i.getId(), i.getPosicion(),
                        i.getTexto(), i.getTipoRespuesta(), i.getOpciones(), i.getUnidad(), i.isObligatorio(),
                        i.getValorSiNo(), i.getValorOpcion(), i.getValorNumero(), i.getValorTexto(),
                        i.getRespondidoEn())).toList(),
                List.of(), List.of(), null, null,
                o.getEventos().stream().map(e -> new OrdenResponse.EventoResponse(e.getEstadoAnterior(),
                        e.getEstadoNuevo(), referencia(e.getUsuario()), e.getOcurridoEn())).toList(),
                List.of());
    }

    private static ReferenciaResponse referencia(Usuario u) {
        return u == null ? null : new ReferenciaResponse(u.getId(), u.getNombre());
    }

    private static NegocioException conflicto(String codigo, String mensaje) {
        return new NegocioException(HttpStatus.CONFLICT, codigo, mensaje);
    }
}
