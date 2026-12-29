import { api } from '../../api/cliente'

/** Cuerpo de `POST /api/ordenes` (CU-06). Sin `tecnicoId`, la OT queda `PENDIENTE` ("Dejar sin asignar"). */
export interface CrearOrdenRequest {
  equipoId: string
  tipoServicioId: string
  fechaProgramada: string
  instrucciones: string | null
  tecnicoId?: string
}

/**
 * Lo que usa la pantalla de la OT creada (`201`, issue #6). La respuesta trae la OT completa; el resto de los campos
 * los usará el detalle (CU-08).
 */
export interface OrdenCreada {
  id: string
  numero: number
  estado: 'PENDIENTE' | 'ASIGNADA' | 'EN_EJECUCION' | 'FINALIZADA'
  version: number
}

export function crearOrden(datos: CrearOrdenRequest) {
  return api<OrdenCreada>('/api/ordenes', { method: 'POST', body: JSON.stringify(datos) })
}
