import { ApiError } from '../../api/cliente'
import { separarErroresApi, type ErroresFormulario } from '../catalogo/erroresApi'

// Campos comunes del formulario con el mismo nombre que en la API.
const CAMPOS = ['codigo', 'nombre', 'categoriaId', 'marca', 'modelo', 'numeroSerie']

/**
 * Reparte un error de la API entre los campos del formulario de equipo (CU-04). Un 400 va a cada campo; el de un dato
 * (`atributos.{id}`) va bajo ese dato si se muestra, y si no (una clave ajena a la categoría), arriba. 409
 * CODIGO_DUPLICADO va bajo "Código", como pide el issue. El resto (404, otros 409, 401, 403, 500, red) va arriba.
 */
export function separarErroresEquipo(e: unknown, idsDatos: string[]): ErroresFormulario {
  if (e instanceof ApiError && e.status === 409 && e.error.codigo === 'CODIGO_DUPLICADO') {
    return { campos: [['codigo', e.error.mensaje]], general: null }
  }
  return separarErroresApi(e, (campo) => {
    if (CAMPOS.includes(campo)) return campo
    const dato = /^atributos\.(.+)$/.exec(campo)
    return dato && idsDatos.includes(dato[1]) ? campo : null
  })
}
