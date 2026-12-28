import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { DatosSede } from './esquemaSede'
import { crearSede, darDeBajaSede, editarSede, listarSedes, obtenerSede, type FiltroSedes } from './sedesApi'

const CLAVE = 'sedes'

export const claveSedes = (clienteId: string, filtro?: FiltroSedes) =>
  filtro ? [CLAVE, clienteId, filtro] : [CLAVE, clienteId]

export function useSedes(clienteId: string, filtro: FiltroSedes) {
  return useQuery({
    queryKey: claveSedes(clienteId, filtro),
    queryFn: () => listarSedes(clienteId, filtro),
    placeholderData: keepPreviousData,
  })
}

// Una sede (CU-03), para su detalle con los equipos (CU-04). Se guarda bajo su propia clave.
export function useSede(id: string) {
  return useQuery({ queryKey: [CLAVE, 'detalle', id], queryFn: () => obtenerSede(id) })
}

// Crea si no hay id; si hay id, edita. Al terminar se vuelven a pedir las sedes del cliente.
export function useGuardarSede(clienteId: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, datos }: { id?: string; datos: DatosSede }) =>
      id ? editarSede(id, datos) : crearSede(clienteId, datos),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: claveSedes(clienteId) }),
  })
}

export function useDarDeBajaSede(clienteId: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: string) => darDeBajaSede(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: claveSedes(clienteId) }),
  })
}
