import { ApiError } from '../../api/cliente'
import { mensajeDeError } from '../../api/errores'
import type { DatosSedeFormulario } from './esquemaSede'

type CampoSede = keyof DatosSedeFormulario

const CAMPOS: CampoSede[] = ['nombre', 'direccion', 'contactoNombre', 'contactoTelefono']

export interface ErroresSede {
  campos: [CampoSede, string][]
  general: string | null
}

// Un 400 con campos del formulario va a cada campo; cualquier otro error (404, 409 CLIENTE_INACTIVO, 401, 403,
// 500, red) es un error general con el mensaje del servidor o el genérico.
export function separarErroresSede(e: unknown): ErroresSede {
  if (e instanceof ApiError && e.status === 400) {
    const campos = Object.entries(e.error.campos ?? {}).filter((par): par is [CampoSede, string] =>
      CAMPOS.includes(par[0] as CampoSede),
    )
    return { campos, general: campos.length === 0 ? e.error.mensaje : null }
  }
  return { campos: [], general: mensajeDeError(e) }
}
