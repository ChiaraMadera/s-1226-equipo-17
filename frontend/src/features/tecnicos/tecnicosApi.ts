import { api } from '../../api/cliente'
import type { PaginaResponse } from '../../api/paginacion'

// Forma del técnico en la API (CU-05). Nunca trae la contraseña.
export interface Tecnico {
  id: string
  nombre: string
  email: string
  activo: boolean
}

export interface FiltroTecnicos {
  texto?: string
  activo?: boolean
  pagina?: number
  tamano?: number
}

export interface CrearTecnicoRequest {
  nombre: string
  email: string
  password: string
}

export interface EditarTecnicoRequest {
  nombre: string
  email: string
  password?: string
}

const RUTA = '/api/tecnicos'
const rutaTecnico = (id: string) => `${RUTA}/${encodeURIComponent(id)}`

export function listarTecnicos({ texto = '', activo = true, pagina = 0, tamano = 20 }: FiltroTecnicos = {}) {
  const parametros = new URLSearchParams({ texto, activo: String(activo), pagina: String(pagina), tamano: String(tamano) })
  return api<PaginaResponse<Tecnico>>(`${RUTA}?${parametros}`)
}

export function obtenerTecnico(id: string) {
  return api<Tecnico>(rutaTecnico(id))
}

export function crearTecnico(datos: CrearTecnicoRequest) {
  return api<Tecnico>(RUTA, { method: 'POST', body: JSON.stringify(datos) })
}

// Si la contraseña viene vacía no se envía: el servidor conserva la actual.
export function cuerpoEdicion({ nombre, email, password }: EditarTecnicoRequest): EditarTecnicoRequest {
  return password ? { nombre, email, password } : { nombre, email }
}

export function editarTecnico(id: string, datos: EditarTecnicoRequest) {
  return api<Tecnico>(rutaTecnico(id), { method: 'PUT', body: JSON.stringify(cuerpoEdicion(datos)) })
}

export function darDeBajaTecnico(id: string) {
  return api<void>(rutaTecnico(id), { method: 'DELETE' })
}
