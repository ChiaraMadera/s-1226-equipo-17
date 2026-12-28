import { ApiError } from '../../api/cliente'
import { mensajeDeError } from '../../api/errores'

export interface ErroresFormulario {
  /** [ruta de react-hook-form, mensaje]. */
  campos: [string, string][]
  general: string | null
}

/**
 * Reparte un error de la API entre los campos de un formulario. Un 400 va a cada campo según `rutaFormulario`; si trae
 * un campo que no tiene lugar en el formulario, su mensaje va arriba. Cualquier otro error (404, 409, 401, 403) va
 * arriba con el mensaje del servidor; un 500 o la red, con el genérico.
 */
export function separarErroresApi(e: unknown, rutaFormulario: (campo: string) => string | null): ErroresFormulario {
  if (!(e instanceof ApiError && e.status === 400)) return { campos: [], general: mensajeDeError(e) }
  const campos: [string, string][] = []
  let general: string | null = null
  for (const [campo, mensaje] of Object.entries(e.error.campos ?? {})) {
    const ruta = rutaFormulario(campo)
    if (ruta) campos.push([ruta, mensaje])
    else general ??= mensaje
  }
  if (campos.length === 0) general ??= e.error.mensaje
  return { campos, general }
}

/**
 * Ruta de un campo de una lista (`atributos[n].campo`, `items[n].campo`) en el formulario: `lista.n.campo`. La lista
 * entera (`atributos`, `items`) va a `lista.root`. `renombrar` traduce los nombres de la API a los del formulario;
 * un campo que no está ahí no tiene lugar.
 */
export function rutaEnLista(campo: string, lista: string, renombrar: Record<string, string>): string | null {
  if (campo === lista) return `${lista}.root`
  const elemento = new RegExp(`^${lista}\\[(\\d+)\\]\\.(\\w+)$`).exec(campo)
  const destino = elemento && renombrar[elemento[2]]
  return destino ? `${lista}.${elemento[1]}.${destino}` : null
}
