import { beforeEach, describe, expect, it } from 'vitest'
import { guardarSesion, leerSesion, sesionVencida, type Sesion } from './sesion'

const AHORA = new Date('2026-12-20T12:00:00Z')

const sesionQueExpiraEn = (expiraEn: string): Sesion => ({
  token: 'token',
  expiraEn,
  usuario: { id: 'u-1', nombre: 'Ana', email: 'ana@empresa.com', rol: 'TECNICO' },
})

describe('sesión vencida (CU-01, S9 R4)', () => {
  beforeEach(() => localStorage.clear())

  it('con expiraEn en el pasado la sesión está vencida', () => {
    expect(sesionVencida(sesionQueExpiraEn('2026-12-20T11:59:59Z'), AHORA)).toBe(true)
  })

  it('con expiraEn igual a ahora la sesión está vencida', () => {
    expect(sesionVencida(sesionQueExpiraEn('2026-12-20T12:00:00Z'), AHORA)).toBe(true)
  })

  it('con expiraEn en el futuro la sesión sigue vigente', () => {
    expect(sesionVencida(sesionQueExpiraEn('2026-12-20T12:00:01Z'), AHORA)).toBe(false)
  })

  it('con expiraEn ilegible la sesión se considera vencida', () => {
    expect(sesionVencida(sesionQueExpiraEn('no-es-fecha'), AHORA)).toBe(true)
  })

  it('una sesión vencida no se borra: se sigue leyendo para trabajar sin conexión', () => {
    const vencida = sesionQueExpiraEn('2020-01-01T00:00:00Z')
    guardarSesion(vencida)
    expect(sesionVencida(vencida)).toBe(true)
    expect(leerSesion()).toEqual(vencida)
    expect(localStorage.getItem('fieldflow.sesion')).not.toBeNull()
  })
})
