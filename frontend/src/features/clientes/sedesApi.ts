import { api } from '../../api/cliente'
import type { PaginaResponse } from '../../api/paginacion'

// Forma de la sede en la API (CU-03). Los contactos ausentes llegan como null.
export interface Sede {
  id: string
  clienteId: string
  nombre: string
  direccion: string
  contactoNombre: string | null
  contactoTelefono: string | null
  activo: boolean
}

// Datos de crear y editar (CU-03); los contactos son opcionales. Compatible con DatosSede del formulario.
export interface SedeRequest {
  nombre: string
  direccion: string
  contactoNombre?: string
  contactoTelefono?: string
}

export interface FiltroSedes {
  activo?: boolean
  pagina?: number
  tamano?: number
}

const rutaSedesCliente = (clienteId: string) => `/api/clientes/${encodeURIComponent(clienteId)}/sedes`
const rutaSede = (id: string) => `/api/sedes/${encodeURIComponent(id)}`

// Crear y editar reemplazan todos los campos: un contacto vacío viaja como null. El cliente va en la ruta.
function cuerpoSede({ nombre, direccion, contactoNombre, contactoTelefono }: SedeRequest) {
  return JSON.stringify({
    nombre,
    direccion,
    contactoNombre: contactoNombre ?? null,
    contactoTelefono: contactoTelefono ?? null,
  })
}

export function listarSedes(clienteId: string, { activo = true, pagina = 0, tamano = 20 }: FiltroSedes = {}) {
  const parametros = new URLSearchParams({ activo: String(activo), pagina: String(pagina), tamano: String(tamano) })
  return api<PaginaResponse<Sede>>(`${rutaSedesCliente(clienteId)}?${parametros}`)
}

export function obtenerSede(id: string) {
  return api<Sede>(rutaSede(id))
}

export function crearSede(clienteId: string, datos: SedeRequest) {
  return api<Sede>(rutaSedesCliente(clienteId), { method: 'POST', body: cuerpoSede(datos) })
}

export function editarSede(id: string, datos: SedeRequest) {
  return api<Sede>(rutaSede(id), { method: 'PUT', body: cuerpoSede(datos) })
}

export function darDeBajaSede(id: string) {
  return api<void>(rutaSede(id), { method: 'DELETE' })
}
