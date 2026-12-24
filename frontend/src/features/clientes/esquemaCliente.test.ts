import { describe, expect, it } from 'vitest'
import { esquemaCliente } from './esquemaCliente'

const valido = { nombre: 'Frigorífico Sur', email: 'compras@frigosur.com', telefono: '+54 11 5555-0000' }

const validar = (cambios: Record<string, unknown>) => esquemaCliente.safeParse({ ...valido, ...cambios })
const errores = (cambios: Record<string, unknown>) =>
  validar(cambios).error?.issues.map((i) => [i.path.join('.'), i.message]) ?? []

describe('esquemaCliente (CU-02)', () => {
  it('acepta un cliente completo válido y conserva los valores', () => {
    expect(validar({}).data).toEqual(valido)
  })

  it('email y teléfono vacíos, en blanco o ausentes quedan en null (el PUT los reemplaza)', () => {
    expect(validar({ email: '', telefono: '' }).data).toEqual({ nombre: 'Frigorífico Sur', email: null, telefono: null })
    expect(validar({ email: '   ', telefono: '  ' }).data).toEqual({ nombre: 'Frigorífico Sur', email: null, telefono: null })
    expect(esquemaCliente.safeParse({ nombre: 'Frigorífico Sur' }).data).toEqual({
      nombre: 'Frigorífico Sur',
      email: null,
      telefono: null,
    })
  })

  it('el nombre puede repetirse: no hay regla de unicidad en el formulario', () => {
    expect(validar({ nombre: 'Frigorífico Sur' }).success).toBe(true)
  })

  describe('nombre', () => {
    const obligatorio = [['nombre', 'El nombre es obligatorio.']]

    it('vacío, en blanco o ausente → solo "El nombre es obligatorio."', () => {
      expect(errores({ nombre: '' })).toEqual(obligatorio)
      expect(errores({ nombre: '   ' })).toEqual(obligatorio)
      expect(errores({ nombre: undefined })).toEqual(obligatorio)
    })

    it('en blanco de más de 160 caracteres → solo el mensaje de obligatorio', () => {
      expect(errores({ nombre: ' '.repeat(161) })).toEqual(obligatorio)
    })

    it('acepta 160 caracteres y rechaza 161', () => {
      expect(validar({ nombre: 'a'.repeat(160) }).success).toBe(true)
      expect(errores({ nombre: 'a'.repeat(161) })).toEqual([['nombre', 'El nombre no puede superar 160 caracteres.']])
    })
  })

  describe('email', () => {
    const invalido = [['email', 'El email no es válido.']]

    it('sin @ → "El email no es válido."', () => {
      expect(errores({ email: 'compras.frigosur.com' })).toEqual(invalido)
    })

    it('acepta 160 caracteres y rechaza 161 con el mismo mensaje', () => {
      const dominio = '@frigosur.com' // 13 caracteres
      expect(validar({ email: `${'a'.repeat(147)}${dominio}` }).success).toBe(true)
      expect(errores({ email: `${'a'.repeat(148)}${dominio}` })).toEqual(invalido)
    })
  })

  describe('telefono', () => {
    const invalido = [['telefono', 'El teléfono no es válido.']]

    it('rechaza 5 caracteres y acepta 6', () => {
      expect(errores({ telefono: '12345' })).toEqual(invalido)
      expect(validar({ telefono: '123456' }).success).toBe(true)
    })

    it('acepta 40 caracteres y rechaza 41', () => {
      expect(validar({ telefono: '1'.repeat(40) }).success).toBe(true)
      expect(errores({ telefono: '1'.repeat(41) })).toEqual(invalido)
    })

    it('acepta dígitos, espacios, +, -, ( y ); rechaza letras y otros símbolos con un único mensaje', () => {
      expect(validar({ telefono: '+54 (11) 5555-0000' }).success).toBe(true)
      expect(errores({ telefono: '11 5555 abcd' })).toEqual(invalido)
      expect(errores({ telefono: '11.5555.0000' })).toEqual(invalido)
      expect(errores({ telefono: 'a'.repeat(41) })).toEqual(invalido)
    })
  })

  // S6 A: se recorta antes de validar, como el backend.
  describe('recorte antes de validar', () => {
    it('"12345 " como teléfono → "El teléfono no es válido."', () => {
      expect(errores({ telefono: '12345 ' })).toEqual([['telefono', 'El teléfono no es válido.']])
    })

    it('nombre solo con espacios → solo "El nombre es obligatorio."', () => {
      expect(errores({ nombre: '  ' })).toEqual([['nombre', 'El nombre es obligatorio.']])
    })

    it('textos con espacios alrededor son válidos y se envían recortados', () => {
      expect(validar({ nombre: ' Frigorífico Sur ', email: ' compras@frigosur.com ', telefono: ' 123456 ' }).data).toEqual({
        nombre: 'Frigorífico Sur',
        email: 'compras@frigosur.com',
        telefono: '123456',
      })
    })

    it('160 caracteres con espacios alrededor son válidos', () => {
      expect(validar({ nombre: ` ${'a'.repeat(160)} ` }).success).toBe(true)
    })
  })
})
