import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { crearEquipo, darDeBajaEquipo, editarEquipo, listarEquipos, type EquipoRequest, type FiltroEquipos } from './equiposApi'

const CLAVE = 'equipos'

export function useEquipos(sedeId: string, filtro: FiltroEquipos) {
  return useQuery({
    queryKey: [CLAVE, sedeId, 'lista', filtro],
    queryFn: () => listarEquipos(sedeId, filtro),
    placeholderData: keepPreviousData,
  })
}

// Un alta o una baja cambia cuántos equipos activos tiene la categoría (CU-13): también se vuelven a pedir las categorías.
function useRefrescar() {
  const queryClient = useQueryClient()
  return () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: [CLAVE] }),
      queryClient.invalidateQueries({ queryKey: ['categorias', 'lista'] }),
    ])
}

// Crea en la sede si no hay id; si hay id, edita.
export function useGuardarEquipo(sedeId: string) {
  const refrescar = useRefrescar()
  return useMutation({
    mutationFn: ({ id, datos }: { id?: string; datos: EquipoRequest }) => (id ? editarEquipo(id, datos) : crearEquipo(sedeId, datos)),
    onSuccess: refrescar,
  })
}

export function useDarDeBajaEquipo() {
  const refrescar = useRefrescar()
  return useMutation({ mutationFn: (id: string) => darDeBajaEquipo(id), onSuccess: refrescar })
}
