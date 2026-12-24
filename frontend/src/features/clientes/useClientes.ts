import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  crearCliente,
  darDeBajaCliente,
  editarCliente,
  listarClientes,
  obtenerCliente,
  type ClienteRequest,
  type FiltroClientes,
} from './clientesApi'

const CLAVE = 'clientes'

export const claveClientes = (filtro: FiltroClientes) => [CLAVE, 'lista', filtro]
export const claveCliente = (id: string) => [CLAVE, 'detalle', id]

export function useClientes(filtro: FiltroClientes) {
  return useQuery({
    queryKey: claveClientes(filtro),
    queryFn: () => listarClientes(filtro),
    placeholderData: keepPreviousData,
  })
}

export function useCliente(id: string) {
  return useQuery({ queryKey: claveCliente(id), queryFn: () => obtenerCliente(id) })
}

// Crea si no hay id; si hay id, edita. Al terminar se vuelven a pedir la lista y el detalle.
export function useGuardarCliente() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, datos }: { id?: string; datos: ClienteRequest }) =>
      id ? editarCliente(id, datos) : crearCliente(datos),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: [CLAVE] }),
  })
}

export function useDarDeBajaCliente() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: string) => darDeBajaCliente(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: [CLAVE] }),
  })
}
