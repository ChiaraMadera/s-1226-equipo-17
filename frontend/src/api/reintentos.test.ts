import { describe, expect, it } from 'vitest'
import { ApiError } from './cliente'
import { MAXIMO_REINTENTOS, reintentarConsulta } from './reintentos'

const errorApi = (status: number) => new ApiError(status, { codigo: 'X', mensaje: 'x' })

describe('reintentarConsulta (CU-02 S6 D)', () => {
  it('no reintenta errores de la API con status < 500 (400, 401, 403, 404, 409)', () => {
    for (const status of [400, 401, 403, 404, 409]) {
      expect(reintentarConsulta(0, errorApi(status))).toBe(false)
    }
  })

  it('reintenta un 500 mientras falle menos de 3 veces', () => {
    expect(reintentarConsulta(0, errorApi(500))).toBe(true)
    expect(reintentarConsulta(2, errorApi(503))).toBe(true)
    expect(reintentarConsulta(3, errorApi(500))).toBe(false)
  })

  it('reintenta un error de red mientras falle menos de 3 veces', () => {
    const red = new TypeError('Failed to fetch')
    expect(reintentarConsulta(0, red)).toBe(true)
    expect(reintentarConsulta(2, red)).toBe(true)
    expect(reintentarConsulta(3, red)).toBe(false)
  })

  it('el máximo es 3, como el valor por defecto de TanStack Query', () => {
    expect(MAXIMO_REINTENTOS).toBe(3)
  })
})
