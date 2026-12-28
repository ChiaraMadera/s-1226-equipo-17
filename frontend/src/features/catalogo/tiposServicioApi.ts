import { api } from '../../api/cliente'
import type { PaginaResponse } from '../../api/paginacion'

// Formas de la API de tipos de servicio (CU-14).
export const TIPOS_RESPUESTA = ['SI_NO', 'OPCION', 'NUMERO', 'TEXTO'] as const
export type TipoRespuesta = (typeof TIPOS_RESPUESTA)[number]

export interface CategoriaReferencia {
  id: string
  nombre: string
}

/** Un ítem del checklist, con su posición desde 1. */
export interface ItemChecklist {
  posicion: number
  texto: string
  tipoRespuesta: TipoRespuesta
  opciones: string[] | null
  unidad: string | null
  obligatorio: boolean
}

export interface TipoServicio {
  id: string
  nombre: string
  categoria: CategoriaReferencia
  fotosAntesMinimas: number
  fotosDespuesMinimas: number
  activo: boolean
  items: ItemChecklist[]
}

export interface TipoServicioResumen {
  id: string
  nombre: string
  categoria: CategoriaReferencia
  fotosAntesMinimas: number
  fotosDespuesMinimas: number
  cantidadItems: number
  activo: boolean
}

export type ItemChecklistRequest = Omit<ItemChecklist, 'posicion'>

/** `categoriaId` se envía solo al crear. Las fotos mínimas van como enteros: el backend no convierte textos. */
export interface TipoServicioRequest {
  categoriaId?: string
  nombre: string
  fotosAntesMinimas: number
  fotosDespuesMinimas: number
  items: ItemChecklistRequest[]
}

export interface FiltroTiposServicio {
  /** Vacío: todas las categorías. */
  categoriaId?: string
  texto?: string
  activo?: boolean
  pagina?: number
  tamano?: number
}

const RUTA = '/api/tipos-servicio'
const rutaTipo = (id: string) => `${RUTA}/${encodeURIComponent(id)}`

export function listarTiposServicio({ categoriaId = '', texto = '', activo = true, pagina = 0, tamano = 20 }: FiltroTiposServicio = {}) {
  const parametros = new URLSearchParams({
    categoriaId,
    texto,
    activo: String(activo),
    pagina: String(pagina),
    tamano: String(tamano),
  })
  return api<PaginaResponse<TipoServicioResumen>>(`${RUTA}?${parametros}`)
}

export function obtenerTipoServicio(id: string) {
  return api<TipoServicio>(rutaTipo(id))
}

export function crearTipoServicio(datos: TipoServicioRequest) {
  return api<TipoServicio>(RUTA, { method: 'POST', body: JSON.stringify(datos) })
}

export function editarTipoServicio(id: string, datos: TipoServicioRequest) {
  return api<TipoServicio>(rutaTipo(id), { method: 'PUT', body: JSON.stringify(datos) })
}

export function darDeBajaTipoServicio(id: string) {
  return api<void>(rutaTipo(id), { method: 'DELETE' })
}

/** Crea otro tipo de servicio activo en la misma categoría, con las mismas fotos mínimas y los mismos ítems. */
export function clonarTipoServicio(id: string, nombre: string) {
  return api<TipoServicio>(`${rutaTipo(id)}/clonaciones`, { method: 'POST', body: JSON.stringify({ nombre }) })
}
