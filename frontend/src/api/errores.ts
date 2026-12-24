import { ApiError } from './cliente'

// Mensaje común para un 500 o un error sin respuesta de la API (CLAUDE.md, "Errores comunes").
export const MENSAJE_INESPERADO = 'Ocurrió un error inesperado. Intenta nuevamente.'

// Un ApiError que no es 500 muestra el mensaje del servidor; cualquier otro error, el genérico.
export function mensajeDeError(e: unknown): string {
  return e instanceof ApiError && e.status !== 500 ? e.error.mensaje : MENSAJE_INESPERADO
}
