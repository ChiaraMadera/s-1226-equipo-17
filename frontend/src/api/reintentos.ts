import { ApiError } from './cliente'

/** Mismo tope que el valor por defecto de TanStack Query. */
export const MAXIMO_REINTENTOS = 3

/**
 * Política de reintentos de las consultas (CU-02 S6 D). Un error de la API con status < 500 (400, 401, 403,
 * 404, 409…) no cambia por reintentar: se muestra enseguida. Un 5xx o un error de red se reintenta hasta 3 veces.
 */
export function reintentarConsulta(fallos: number, error: unknown): boolean {
  if (error instanceof ApiError && error.status < 500) return false
  return fallos < MAXIMO_REINTENTOS
}
