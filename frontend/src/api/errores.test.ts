import { describe, expect, it } from 'vitest'
import { ApiError } from './cliente'
import { MENSAJE_INESPERADO, mensajeDeError } from './errores'

describe('mensajeDeError', () => {
  it('el mensaje inesperado es el común de la API', () => {
    expect(MENSAJE_INESPERADO).toBe('Ocurrió un error inesperado. Intenta nuevamente.')
  })

  it('un ApiError que no es 500 muestra el mensaje del servidor', () => {
    expect(mensajeDeError(new ApiError(409, { codigo: 'EMAIL_DUPLICADO', mensaje: 'Ya existe un usuario con ese email.' }))).toBe(
      'Ya existe un usuario con ese email.',
    )
    expect(mensajeDeError(new ApiError(404, { codigo: 'TECNICO_NO_ENCONTRADO', mensaje: 'El técnico no existe.' }))).toBe(
      'El técnico no existe.',
    )
    expect(mensajeDeError(new ApiError(401, { codigo: 'NO_AUTENTICADO', mensaje: 'Tu sesión no es válida o venció.' }))).toBe(
      'Tu sesión no es válida o venció.',
    )
  })

  it('un 500 muestra el mensaje genérico aunque el servidor mande otro', () => {
    expect(mensajeDeError(new ApiError(500, { codigo: 'ERROR_INTERNO', mensaje: 'detalle interno' }))).toBe(MENSAJE_INESPERADO)
  })

  it('cualquier otro error (red, desconocido) muestra el mensaje genérico', () => {
    expect(mensajeDeError(new TypeError('Failed to fetch'))).toBe(MENSAJE_INESPERADO)
    expect(mensajeDeError(undefined)).toBe(MENSAJE_INESPERADO)
  })
})
