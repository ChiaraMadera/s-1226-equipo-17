package com.fieldflow.ordenes;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-06 S7: si hay OT sin finalizar (PENDIENTE, ASIGNADA o EN_EJECUCION) que impidan dar de baja un cliente (OT de los
 * equipos de cualquiera de sus sedes), una sede (OT de sus equipos), un equipo o un técnico (OT asignadas a él). Las
 * OT FINALIZADA no cuentan. Es la única consulta de "OT abiertas"; la regla de cada baja (409 ..._CON_OT_ABIERTAS) vive
 * en el {@code darDeBaja} del servicio de cada módulo, que la llama con su fila ya bloqueada (SELECT ... FOR UPDATE).
 * Así, una OT que se está creando para esa entidad (que la bloquea con FOR SHARE, ver {@link OrdenService#crear}) ya
 * está confirmada cuando se cuenta.
 */
@Service
public class OrdenesAbiertas {

    private final OrdenTrabajoRepository ordenes;

    public OrdenesAbiertas(OrdenTrabajoRepository ordenes) {
        this.ordenes = ordenes;
    }

    @Transactional(readOnly = true)
    public boolean hayDelCliente(UUID clienteId) {
        return ordenes.existenAbiertasDelCliente(clienteId);
    }

    @Transactional(readOnly = true)
    public boolean hayDeLaSede(UUID sedeId) {
        return ordenes.existenAbiertasDeLaSede(sedeId);
    }

    @Transactional(readOnly = true)
    public boolean hayDelEquipo(UUID equipoId) {
        return ordenes.existenAbiertasDelEquipo(equipoId);
    }

    @Transactional(readOnly = true)
    public boolean hayDelTecnico(UUID tecnicoId) {
        return ordenes.existenAbiertasDelTecnico(tecnicoId);
    }
}
