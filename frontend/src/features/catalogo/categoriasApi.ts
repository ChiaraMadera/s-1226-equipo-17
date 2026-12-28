import { api } from '../../api/cliente'
import type { PaginaResponse } from '../../api/paginacion'

// Formas de la API de categorías (CU-13).
export const TIPOS_DATO = ['TEXTO', 'NUMERO', 'FECHA', 'LISTA'] as const
export type TipoDato = (typeof TIPOS_DATO)[number]

/** Un dato activo de la categoría, tal como lo devuelve la API. */
export interface Atributo {
  id: string
  nombre: string
  tipoDato: TipoDato
  unidad: string | null
  opciones: string[] | null
  obligatorio: boolean
  posicion: number
}

/** `atributos` trae solo los datos activos, en su orden. */
export interface Categoria {
  id: string
  nombre: string
  activo: boolean
  atributos: Atributo[]
}

/** Elemento de la lista: `cantidadEquipos` cuenta los equipos activos. */
export interface CategoriaResumen {
  id: string
  nombre: string
  activo: boolean
  cantidadEquipos: number
}

/** `id` null crea un dato nuevo; con valor modifica ese dato de la categoría. */
export interface AtributoRequest {
  id: string | null
  nombre: string
  tipoDato: TipoDato
  unidad: string | null
  opciones: string[] | null
  obligatorio: boolean
}

export interface CategoriaRequest {
  nombre: string
  atributos: AtributoRequest[]
}

export interface FiltroCategorias {
  texto?: string
  activo?: boolean
  pagina?: number
  tamano?: number
}

const RUTA = '/api/categorias'
const rutaCategoria = (id: string) => `${RUTA}/${encodeURIComponent(id)}`

export function listarCategorias({ texto = '', activo = true, pagina = 0, tamano = 20 }: FiltroCategorias = {}) {
  const parametros = new URLSearchParams({ texto, activo: String(activo), pagina: String(pagina), tamano: String(tamano) })
  return api<PaginaResponse<CategoriaResumen>>(`${RUTA}?${parametros}`)
}

export function obtenerCategoria(id: string) {
  return api<Categoria>(rutaCategoria(id))
}

export function crearCategoria(datos: CategoriaRequest) {
  return api<Categoria>(RUTA, { method: 'POST', body: JSON.stringify(datos) })
}

export function editarCategoria(id: string, datos: CategoriaRequest) {
  return api<Categoria>(rutaCategoria(id), { method: 'PUT', body: JSON.stringify(datos) })
}

export function darDeBajaCategoria(id: string) {
  return api<void>(rutaCategoria(id), { method: 'DELETE' })
}
