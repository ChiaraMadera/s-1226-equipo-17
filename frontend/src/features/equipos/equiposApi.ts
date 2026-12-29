import { api } from '../../api/cliente'
import type { PaginaResponse } from '../../api/paginacion'
import type { TipoDato } from '../catalogo/categoriasApi'

/** Valor de un dato de la categoría: número en NUMERO, texto en el resto, null si no tiene. */
export type ValorDato = string | number | null

/** Un dato activo de la categoría con el valor del equipo, en el orden de la categoría (CU-04). */
export interface ValorAtributo {
  atributoId: string
  nombre: string
  tipoDato: TipoDato
  unidad: string | null
  valor: ValorDato
}

// Forma del equipo en la API (CU-04). Los opcionales ausentes llegan como null.
export interface Equipo {
  id: string
  sedeId: string
  codigo: string
  nombre: string
  marca: string | null
  modelo: string | null
  numeroSerie: string | null
  categoria: { id: string; nombre: string }
  atributos: ValorAtributo[]
  activo: boolean
}

/**
 * Datos de crear y editar (CU-04). La sede va en la ruta. `categoriaId` solo se envía al crear: al editar no se puede
 * cambiar. `atributos`: clave = id del dato de la categoría; null = sin dato.
 */
export interface EquipoRequest {
  codigo: string
  nombre: string
  categoriaId?: string
  marca: string | null
  modelo: string | null
  numeroSerie: string | null
  atributos: Record<string, ValorDato>
}

export interface FiltroEquipos {
  categoriaId?: string
  texto?: string
  activo?: boolean
  pagina?: number
  tamano?: number
}

const rutaEquiposSede = (sedeId: string) => `/api/sedes/${encodeURIComponent(sedeId)}/equipos`
const rutaEquipo = (id: string) => `/api/equipos/${encodeURIComponent(id)}`

export function listarEquipos(
  sedeId: string,
  { categoriaId = '', texto = '', activo = true, pagina = 0, tamano = 20 }: FiltroEquipos = {},
) {
  const parametros = new URLSearchParams({
    categoriaId,
    texto,
    activo: String(activo),
    pagina: String(pagina),
    tamano: String(tamano),
  })
  return api<PaginaResponse<Equipo>>(`${rutaEquiposSede(sedeId)}?${parametros}`)
}

export function obtenerEquipo(id: string) {
  return api<Equipo>(rutaEquipo(id))
}

export function crearEquipo(sedeId: string, datos: EquipoRequest) {
  return api<Equipo>(rutaEquiposSede(sedeId), { method: 'POST', body: JSON.stringify(datos) })
}

export function editarEquipo(id: string, datos: EquipoRequest) {
  return api<Equipo>(rutaEquipo(id), { method: 'PUT', body: JSON.stringify(datos) })
}

export function darDeBajaEquipo(id: string) {
  return api<void>(rutaEquipo(id), { method: 'DELETE' })
}
