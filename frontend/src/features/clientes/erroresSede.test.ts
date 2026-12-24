import { describe, expect, it } from 'vitest'
import { ApiError } from '../../api/cliente'
import { MENSAJE_INESPERADO } from '../../api/errores'
import { separarErroresSede } from './erroresSede'

describe('separarErroresSede (CU-03)', () => {
  it('un 400 con campos del formulario los devuelve por campo, sin error general', () => {
    const e = new ApiError(400, {
      codigo: 'VALIDACION',
      mensaje: 'La dirección es obligatoria.',
      campos: { direccion: 'La dirección es obligatoria.', contactoTelefono: 'El teléfono de contacto no es válido.' },
    })

    expect(separarErroresSede(e)).toEqual({
      campos: [
        ['direccion', 'La dirección es obligatoria.'],
        ['contactoTelefono', 'El teléfono de contacto no es válido.'],
      ],
      general: null,
    })
  })

  it('un 400 sin campos conocidos muestra el mensaje como error general', () => {
    const e = new ApiError(400, { codigo: 'VALIDACION', mensaje: 'El cuerpo del pedido no es válido.' })

    expect(separarErroresSede(e)).toEqual({ campos: [], general: 'El cuerpo del pedido no es válido.' })
  })

  it('un 409 o 404 muestra el mensaje del servidor; un 500 o un error de red, el genérico', () => {
    const inactivo = new ApiError(409, { codigo: 'CLIENTE_INACTIVO', mensaje: 'El cliente está dado de baja.' })
    const noExiste = new ApiError(404, { codigo: 'SEDE_NO_ENCONTRADA', mensaje: 'La sede no existe.' })
    const interno = new ApiError(500, { codigo: 'ERROR_INTERNO', mensaje: 'x' })

    expect(separarErroresSede(inactivo)).toEqual({ campos: [], general: 'El cliente está dado de baja.' })
    expect(separarErroresSede(noExiste)).toEqual({ campos: [], general: 'La sede no existe.' })
    expect(separarErroresSede(interno)).toEqual({ campos: [], general: MENSAJE_INESPERADO })
    expect(separarErroresSede(new TypeError('Failed to fetch'))).toEqual({ campos: [], general: MENSAJE_INESPERADO })
  })
})
