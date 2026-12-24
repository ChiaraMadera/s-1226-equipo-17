import { describe, expect, it } from 'vitest'
import { esquemaLogin } from './esquemaLogin'

const conPassword = (password: string) => esquemaLogin.safeParse({ email: 'ana@empresa.com', password })

describe('esquemaLogin (CU-01)', () => {
  it('acepta una contraseña de 72 bytes UTF-8 (36 ñ)', () => {
    expect(new TextEncoder().encode('ñ'.repeat(36)).length).toBe(72)
    expect(conPassword('ñ'.repeat(36)).success).toBe(true)
  })

  it('rechaza una contraseña de más de 72 bytes UTF-8 (37 ñ = 74 bytes) con el mensaje del backend', () => {
    const resultado = conPassword('ñ'.repeat(37))

    expect(resultado.success).toBe(false)
    expect(resultado.error?.issues.map((i) => [i.path.join('.'), i.message])).toEqual([
      ['password', 'La contraseña es obligatoria.'],
    ])
  })

  it('rechaza una contraseña vacía con el mismo mensaje', () => {
    const resultado = conPassword('')

    expect(resultado.success).toBe(false)
    expect(resultado.error?.issues[0]?.message).toBe('La contraseña es obligatoria.')
  })
})
