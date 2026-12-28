import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  clonarTipoServicio,
  crearTipoServicio,
  darDeBajaTipoServicio,
  editarTipoServicio,
  listarTiposServicio,
  obtenerTipoServicio,
  type FiltroTiposServicio,
  type TipoServicioRequest,
} from './tiposServicioApi'

const CLAVE = 'tipos-servicio'
const claveDetalle = (id: string) => [CLAVE, 'detalle', id]

export function useTiposServicio(filtro: FiltroTiposServicio) {
  return useQuery({
    queryKey: [CLAVE, 'lista', filtro],
    queryFn: () => listarTiposServicio(filtro),
    placeholderData: keepPreviousData,
  })
}

export function useTipoServicio(id: string) {
  return useQuery({ queryKey: claveDetalle(id), queryFn: () => obtenerTipoServicio(id) })
}

// Crea si no hay id; si hay id, edita. Al terminar se vuelven a pedir la lista y el detalle.
export function useGuardarTipoServicio() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, datos }: { id?: string; datos: TipoServicioRequest }) =>
      id ? editarTipoServicio(id, datos) : crearTipoServicio(datos),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: [CLAVE] }),
  })
}

export function useDarDeBajaTipoServicio() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: string) => darDeBajaTipoServicio(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: [CLAVE] }),
  })
}

// El clon ya llega completo: se guarda como su detalle para abrirlo enseguida, y se vuelve a pedir la lista.
export function useClonarTipoServicio() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, nombre }: { id: string; nombre: string }) => clonarTipoServicio(id, nombre),
    onSuccess: (clon) => {
      queryClient.setQueryData(claveDetalle(clon.id), clon)
      return queryClient.invalidateQueries({ queryKey: [CLAVE, 'lista'] })
    },
  })
}
