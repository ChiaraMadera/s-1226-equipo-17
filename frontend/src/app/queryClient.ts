import { QueryClient } from '@tanstack/react-query'
import { reintentarConsulta } from '../api/reintentos'

// QueryClient de la app. Se crea con una función para que los tests usen la misma política de reintentos.
export function crearQueryClient(): QueryClient {
  return new QueryClient({ defaultOptions: { queries: { retry: reintentarConsulta } } })
}
