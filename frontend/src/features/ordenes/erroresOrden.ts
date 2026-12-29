import { ApiError } from '../../api/cliente'
import { mensajeDeError } from '../../api/errores'
import { separarErroresApi } from '../catalogo/erroresApi'
import type { DatosOrdenFormulario } from './esquemaOrden'

/** Las tres secciones del formulario de CU-06: 1. Dónde, 2. Qué hay que hacer, 3. Quién va. */
export type Seccion = 1 | 2 | 3

type CampoOrden = keyof DatosOrdenFormulario

/** Sección de cada campo del formulario que puede venir con error del servidor (`campos` de un 400). */
export const SECCION_DE_CAMPO: Partial<Record<CampoOrden, Seccion>> = {
  equipoId: 1,
  tipoServicioId: 2,
  fechaProgramada: 2,
  instrucciones: 2,
}

export interface ErroresOrden {
  /** [campo, mensaje] para marcar bajo cada campo. */
  campos: [CampoOrden, string][]
  /** Mensaje sobre una sección (404, 409, o el técnico, que no es un campo del formulario). */
  avisos: Partial<Record<Seccion, string>>
  /** La primera sección afectada: el formulario la abre. */
  seccion: Seccion | null
  /** Lo que no es de ninguna sección (401, 403, 500, red, 400 sin campo conocido): arriba del formulario. */
  general: string | null
}

// Los 404 y 409 de la tabla de errores del issue #6, por la sección que los causa.
const PREFIJOS: [string, Seccion][] = [
  ['EQUIPO_', 1],
  ['TIPO_SERVICIO_', 2],
  ['TECNICO_', 3],
]

/**
 * Reparte un error de `POST /api/ordenes` entre las secciones del formulario: un error de campo va a ese campo (y su
 * sección se abre); un 404 o 409 va sobre la sección afectada; el resto, arriba del formulario.
 */
export function separarErroresOrden(e: unknown): ErroresOrden {
  const errores: ErroresOrden = { campos: [], avisos: {}, seccion: null, general: null }
  const marcar = (seccion: Seccion) => {
    errores.seccion = errores.seccion === null ? seccion : (Math.min(errores.seccion, seccion) as Seccion)
  }

  if (e instanceof ApiError && (e.status === 404 || e.status === 409)) {
    const seccion = PREFIJOS.find(([prefijo]) => e.error.codigo.startsWith(prefijo))?.[1]
    if (seccion) {
      errores.avisos[seccion] = e.error.mensaje
      marcar(seccion)
    } else errores.general = e.error.mensaje
    return errores
  }

  if (e instanceof ApiError && e.status === 400) {
    const tecnico = e.error.campos?.tecnicoId
    if (tecnico) {
      errores.avisos[3] = tecnico
      marcar(3)
    }
    const { campos, general } = separarErroresApi(e, (campo) => (campo in SECCION_DE_CAMPO ? campo : null))
    for (const [campo, mensaje] of campos) {
      errores.campos.push([campo as CampoOrden, mensaje])
      marcar(SECCION_DE_CAMPO[campo as CampoOrden]!)
    }
    // separarErroresApi deja arriba el mensaje del técnico (no es un campo del formulario): ya va en la sección 3.
    errores.general = tecnico && general === tecnico ? null : general
    return errores
  }

  errores.general = mensajeDeError(e)
  return errores
}
