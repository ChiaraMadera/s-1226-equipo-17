import { describe, expect, it } from 'vitest'
import { esquemaCrearTecnico, esquemaEditarTecnico } from './esquemaTecnico'

const VALIDO = { nombre: 'Ana Pérez', email: 'ana@empresa.com', password: 'clave1234' }
const REGLA_PASSWORD = 'La contraseña debe tener entre 8 y 72 caracteres, con letras y números.'

type Esquema = typeof esquemaCrearTecnico | typeof esquemaEditarTecnico

// Devuelve [campo, mensaje] de cada error, o [] si es válido.
const errores = (esquema: Esquema, datos: Partial<typeof VALIDO>) => {
  const resultado = esquema.safeParse({ ...VALIDO, ...datos })
  return resultado.success ? [] : resultado.error.issues.map((i) => [i.path.join('.'), i.message])
}

describe('esquemaCrearTecnico (CU-05)', () => {
  it('acepta nombre, email y contraseña válidos', () => {
    expect(errores(esquemaCrearTecnico, {})).toEqual([])
  })

  it('nombre vacío o en blanco: solo "El nombre es obligatorio."', () => {
    expect(errores(esquemaCrearTecnico, { nombre: '' })).toEqual([['nombre', 'El nombre es obligatorio.']])
    expect(errores(esquemaCrearTecnico, { nombre: '   ' })).toEqual([['nombre', 'El nombre es obligatorio.']])
  })

  it('nombre de 120 caracteres es válido y de 121 se rechaza', () => {
    expect(errores(esquemaCrearTecnico, { nombre: 'a'.repeat(120) })).toEqual([])
    expect(errores(esquemaCrearTecnico, { nombre: 'a'.repeat(121) })).toEqual([
      ['nombre', 'El nombre no puede superar 120 caracteres.'],
    ])
  })

  it('email vacío o en blanco: solo "El email es obligatorio."', () => {
    expect(errores(esquemaCrearTecnico, { email: '' })).toEqual([['email', 'El email es obligatorio.']])
    expect(errores(esquemaCrearTecnico, { email: '  ' })).toEqual([['email', 'El email es obligatorio.']])
  })

  it('email con formato inválido o de más de 160 caracteres: "El email no es válido."', () => {
    expect(errores(esquemaCrearTecnico, { email: 'ana' })).toEqual([['email', 'El email no es válido.']])
    const largo = `${'a'.repeat(150)}@empresa.com` // 162 caracteres
    expect(errores(esquemaCrearTecnico, { email: largo })).toEqual([['email', 'El email no es válido.']])
  })

  it('contraseña vacía o en blanco al crear: solo "La contraseña es obligatoria."', () => {
    expect(errores(esquemaCrearTecnico, { password: '' })).toEqual([['password', 'La contraseña es obligatoria.']])
    expect(errores(esquemaCrearTecnico, { password: '   ' })).toEqual([['password', 'La contraseña es obligatoria.']])
  })

  it('contraseña de 7 caracteres se rechaza con el mensaje de la regla', () => {
    expect(errores(esquemaCrearTecnico, { password: 'abc1234' })).toEqual([['password', REGLA_PASSWORD]])
  })

  it('contraseña de 8 y de 72 caracteres es válida; de 73 se rechaza', () => {
    expect(errores(esquemaCrearTecnico, { password: 'abcd1234' })).toEqual([])
    expect(errores(esquemaCrearTecnico, { password: `a1${'b'.repeat(70)}` })).toEqual([])
    expect(errores(esquemaCrearTecnico, { password: `a1${'b'.repeat(71)}` })).toEqual([['password', REGLA_PASSWORD]])
  })

  it('contraseña sin números o sin letras se rechaza', () => {
    expect(errores(esquemaCrearTecnico, { password: 'abcdefgh' })).toEqual([['password', REGLA_PASSWORD]])
    expect(errores(esquemaCrearTecnico, { password: '12345678' })).toEqual([['password', REGLA_PASSWORD]])
  })

  it('igual que el backend: "²" no cuenta como número y un emoji cuenta como un carácter', () => {
    expect(errores(esquemaCrearTecnico, { password: 'abcdefg²' })).toEqual([['password', REGLA_PASSWORD]])
    // 7 caracteres reales (8 unidades UTF-16): es corta aunque .length diga 8
    expect(errores(esquemaCrearTecnico, { password: 'abcd1😀e' })).toEqual([['password', REGLA_PASSWORD]])
  })

  it('contraseña de más de 72 bytes UTF-8 se rechaza aunque tenga 72 caracteres o menos', () => {
    const conEnies = `1${'ñ'.repeat(36)}` // 37 caracteres, 73 bytes
    expect(new TextEncoder().encode(conEnies).length).toBe(73)
    expect(errores(esquemaCrearTecnico, { password: conEnies })).toEqual([['password', REGLA_PASSWORD]])
    const justo = `1${'ñ'.repeat(35)}a` // 72 bytes
    expect(errores(esquemaCrearTecnico, { password: justo })).toEqual([])
  })
})

describe('esquemaEditarTecnico (CU-05)', () => {
  it('acepta la contraseña vacía (se conserva la actual)', () => {
    expect(errores(esquemaEditarTecnico, { password: '' })).toEqual([])
  })

  it('si se escribe una contraseña, aplica la misma regla', () => {
    expect(errores(esquemaEditarTecnico, { password: 'abc1234' })).toEqual([['password', REGLA_PASSWORD]])
    expect(errores(esquemaEditarTecnico, { password: 'nueva1234' })).toEqual([])
  })

  it('nombre y email siguen siendo obligatorios', () => {
    expect(errores(esquemaEditarTecnico, { nombre: '', email: '' })).toEqual([
      ['nombre', 'El nombre es obligatorio.'],
      ['email', 'El email es obligatorio.'],
    ])
  })
})
