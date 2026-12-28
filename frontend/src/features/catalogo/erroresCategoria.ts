import { ApiError } from '../../api/cliente'
import { mensajeDeError } from '../../api/errores'

// Campos de un dato que tienen lugar en el formulario; `id` se muestra en el dato como `atributoId`.
const CAMPOS_DATO: Record<string, string> = {
  nombre: 'nombre',
  tipoDato: 'tipoDato',
  unidad: 'unidad',
  opciones: 'opciones',
  obligatorio: 'obligatorio',
  id: 'atributoId',
}

/** Ruta de react-hook-form para un campo de error de la API (`nombre`, `atributos`, `atributos[n].campo`), o null. */
function rutaFormulario(campo: string): string | null {
  if (campo === 'nombre') return 'nombre'
  if (campo === 'atributos') return 'atributos.root'
  const dato = /^atributos\[(\d+)\]\.(\w+)$/.exec(campo)
  const destino = dato && CAMPOS_DATO[dato[2]]
  return destino ? `atributos.${dato[1]}.${destino}` : null
}

export interface ErroresCategoria {
  /** [ruta del formulario, mensaje]. */
  campos: [string, string][]
  general: string | null
}

// Un 400 va a cada campo del formulario; si trae un campo que no tiene lugar, su mensaje va arriba.
// Cualquier otro error (404 CATEGORIA_NO_ENCONTRADA o ATRIBUTO_NO_ENCONTRADO, 409 CATEGORIA_DUPLICADA o
// ATRIBUTO_TIPO_NO_EDITABLE, 401, 403) va arriba con el mensaje del servidor; un 500 o la red, con el genérico.
export function separarErroresCategoria(e: unknown): ErroresCategoria {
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
