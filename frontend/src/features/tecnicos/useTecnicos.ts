import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { DatosTecnico } from './esquemaTecnico'
import {
  crearTecnico,
  darDeBajaTecnico,
  editarTecnico,
  listarTecnicos,
  type FiltroTecnicos,
} from './tecnicosApi'

const CLAVE = 'tecnicos'

export function useTecnicos(filtro: FiltroTecnicos) {
  return useQuery({
    queryKey: [CLAVE, filtro],
    queryFn: () => listarTecnicos(filtro),
    placeholderData: keepPreviousData,
  })
}

// Crea si no hay id; si hay id, edita. Al terminar se vuelve a pedir la lista.
export function useGuardarTecnico() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, datos }: { id?: string; datos: DatosTecnico }) =>
      id ? editarTecnico(id, datos) : crearTecnico(datos),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: [CLAVE] }),
  })
}

export function useDarDeBajaTecnico() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: string) => darDeBajaTecnico(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: [CLAVE] }),
  })
}
