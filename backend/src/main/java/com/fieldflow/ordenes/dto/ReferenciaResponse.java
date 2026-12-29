package com.fieldflow.ordenes.dto;

import java.util.UUID;

/** Referencia breve dentro de una OT: { id, nombre } (cliente, tipo de servicio, técnico, usuarios). */
public record ReferenciaResponse(UUID id, String nombre) {
}
