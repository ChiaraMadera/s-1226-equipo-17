import { api } from '../../api/cliente'
import type { PaginaResponse } from '../../api/paginacion'

// Forma del cliente en la API (CU-02). Los opcionales ausentes llegan como null.
export interface Cliente {
  id: string
  nombre: string
  email: string | null
  telefono: string | null
  activo: boolean
}

// Datos de crear y editar (CU-02). Compatible con DatosCliente del formulario.
export interface ClienteRequest {
  nombre: string
  email?: string | null
  telefono?: string | null
}

export interface FiltroClientes {
  texto?: string
  activo?: boolean
  pagina?: number
  tamano?: number
}

const RUTA = '/api/clientes'
const rutaCliente = (id: string) => `${RUTA}/${encodeURIComponent(id)}`

// Crear y editar reemplazan todos los campos: un opcional vacío u omitido viaja como null.
function cuerpoCliente({ nombre, email, telefono }: ClienteRequest) {
  return JSON.stringify({ nombre, email: email ?? null, telefono: telefono ?? null })
}

export function listarClientes({ texto = '', activo = true, pagina = 0, tamano = 20 }: FiltroClientes = {}) {
  const parametros = new URLSearchParams({ texto, activo: String(activo), pagina: String(pagina), tamano: String(tamano) })
  return api<PaginaResponse<Cliente>>(`${RUTA}?${parametros}`)
}

export function obtenerCliente(id: string) {
  return api<Cliente>(rutaCliente(id))
}

export function crearCliente(datos: ClienteRequest) {
  return api<Cliente>(RUTA, { method: 'POST', body: cuerpoCliente(datos) })
}

export function editarCliente(id: string, datos: ClienteRequest) {
  return api<Cliente>(rutaCliente(id), { method: 'PUT', body: cuerpoCliente(datos) })
}

export function darDeBajaCliente(id: string) {
  return api<void>(rutaCliente(id), { method: 'DELETE' })
}
