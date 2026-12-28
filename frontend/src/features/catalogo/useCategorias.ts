import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  crearCategoria,
  darDeBajaCategoria,
  editarCategoria,
  listarCategorias,
  obtenerCategoria,
  type CategoriaRequest,
  type FiltroCategorias,
} from './categoriasApi'

const CLAVE = 'categorias'

export function useCategorias(filtro: FiltroCategorias) {
  return useQuery({
    queryKey: [CLAVE, 'lista', filtro],
    queryFn: () => listarCategorias(filtro),
    placeholderData: keepPreviousData,
  })
}

// Las categorías que se ofrecen para elegir (filtro y alta de tipos de servicio, CU-14): solo las activas, hasta 100
// (el máximo de `tamano`), ordenadas por nombre.
const FILTRO_ACTIVAS: FiltroCategorias = { texto: '', activo: true, pagina: 0, tamano: 100 }

export function useCategoriasActivas() {
  return useCategorias(FILTRO_ACTIVAS)
}

export function useCategoria(id: string) {
  return useQuery({ queryKey: [CLAVE, 'detalle', id], queryFn: () => obtenerCategoria(id) })
}

// Crea si no hay id; si hay id, edita. Al terminar se vuelven a pedir la lista y el detalle.
export function useGuardarCategoria() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, datos }: { id?: string; datos: CategoriaRequest }) =>
      id ? editarCategoria(id, datos) : crearCategoria(datos),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: [CLAVE] }),
  })
}

export function useDarDeBajaCategoria() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: string) => darDeBajaCategoria(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: [CLAVE] }),
  })
}
