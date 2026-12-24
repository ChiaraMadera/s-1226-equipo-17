import { describe, expect, it } from 'vitest'
import { esquemaSede } from './esquemaSede'

const valida = {
  nombre: 'Planta Quilmes',
  direccion: 'Av. Calchaquí 1200, Quilmes',
  contactoNombre: 'Marcos Díaz',
  contactoTelefono: '+54 11 4444-1111',
}

const validar = (cambios: Record<string, unknown>) => esquemaSede.safeParse({ ...valida, ...cambios })
const errores = (cambios: Record<string, unknown>) =>
  validar(cambios).error?.issues.map((i) => [i.path.join('.'), i.message]) ?? []

describe('esquemaSede (CU-03)', () => {
  it('acepta una sede completa válida', () => {
    expect(validar({}).success).toBe(true)
  })

  it('acepta una sede con solo nombre y dirección (contacto vacío = ausente)', () => {
    const resultado = validar({ contactoNombre: '', contactoTelefono: '' })

    expect(resultado.success).toBe(true)
    expect(resultado.data?.contactoNombre).toBeUndefined()
    expect(resultado.data?.contactoTelefono).toBeUndefined()
  })

  it('acepta una sede sin campos de contacto', () => {
    expect(esquemaSede.safeParse({ nombre: 'Planta', direccion: 'Calle 1' }).success).toBe(true)
  })

  describe('nombre', () => {
    it('vacío → solo "El nombre es obligatorio."', () => {
      expect(errores({ nombre: '' })).toEqual([['nombre', 'El nombre es obligatorio.']])
    })

    it('en blanco → solo "El nombre es obligatorio."', () => {
      expect(errores({ nombre: '   ' })).toEqual([['nombre', 'El nombre es obligatorio.']])
    })

    it('en blanco de más de 120 caracteres → solo el mensaje de obligatorio', () => {
      expect(errores({ nombre: ' '.repeat(121) })).toEqual([['nombre', 'El nombre es obligatorio.']])
    })

    it('ausente → "El nombre es obligatorio."', () => {
      expect(errores({ nombre: undefined })).toEqual([['nombre', 'El nombre es obligatorio.']])
    })

    it('acepta 120 caracteres', () => {
      expect(validar({ nombre: 'a'.repeat(120) }).success).toBe(true)
    })

    it('rechaza 121 caracteres', () => {
      expect(errores({ nombre: 'a'.repeat(121) })).toEqual([
        ['nombre', 'El nombre no puede superar 120 caracteres.'],
      ])
    })
  })

  describe('direccion', () => {
    it('vacía → solo "La dirección es obligatoria."', () => {
      expect(errores({ direccion: '' })).toEqual([['direccion', 'La dirección es obligatoria.']])
    })

    it('en blanco → solo "La dirección es obligatoria."', () => {
      expect(errores({ direccion: '\t  ' })).toEqual([['direccion', 'La dirección es obligatoria.']])
    })

    it('en blanco de más de 240 caracteres → solo el mensaje de obligatorio', () => {
      expect(errores({ direccion: ' '.repeat(241) })).toEqual([['direccion', 'La dirección es obligatoria.']])
    })

    it('ausente → "La dirección es obligatoria."', () => {
      expect(errores({ direccion: undefined })).toEqual([['direccion', 'La dirección es obligatoria.']])
    })

    it('acepta 240 caracteres', () => {
      expect(validar({ direccion: 'a'.repeat(240) }).success).toBe(true)
    })

    it('rechaza 241 caracteres', () => {
      expect(errores({ direccion: 'a'.repeat(241) })).toEqual([
        ['direccion', 'La dirección no puede superar 240 caracteres.'],
      ])
    })
  })

  describe('contactoNombre', () => {
    it('acepta 120 caracteres', () => {
      expect(validar({ contactoNombre: 'a'.repeat(120) }).success).toBe(true)
    })

    it('rechaza 121 caracteres', () => {
      expect(errores({ contactoNombre: 'a'.repeat(121) })).toEqual([
        ['contactoNombre', 'El nombre de contacto no puede superar 120 caracteres.'],
      ])
    })
  })

  describe('contactoTelefono', () => {
    const invalido = [['contactoTelefono', 'El teléfono de contacto no es válido.']]

    it('rechaza 5 caracteres', () => {
      expect(errores({ contactoTelefono: '12345' })).toEqual(invalido)
    })

    it('acepta 6 caracteres', () => {
      expect(validar({ contactoTelefono: '123456' }).success).toBe(true)
    })

    it('acepta 40 caracteres', () => {
      expect(validar({ contactoTelefono: '1'.repeat(40) }).success).toBe(true)
    })

    it('rechaza 41 caracteres', () => {
      expect(errores({ contactoTelefono: '1'.repeat(41) })).toEqual(invalido)
    })

    it('acepta dígitos, espacios, +, -, ( y )', () => {
      expect(validar({ contactoTelefono: '+54 (11) 4444-1111' }).success).toBe(true)
    })

    it('rechaza un teléfono con letras', () => {
      expect(errores({ contactoTelefono: '11 4444 abcd' })).toEqual(invalido)
    })

    it('rechaza otros símbolos', () => {
      expect(errores({ contactoTelefono: '11.4444.1111' })).toEqual(invalido)
    })

    it('rechaza 41 caracteres con letras con un único mensaje', () => {
      expect(errores({ contactoTelefono: 'a'.repeat(41) })).toEqual(invalido)
    })
  })

  // S6 A: se recorta antes de validar, como el backend.
  describe('recorte antes de validar', () => {
    it('"12345 " como teléfono → "El teléfono de contacto no es válido."', () => {
      expect(errores({ contactoTelefono: '12345 ' })).toEqual([
        ['contactoTelefono', 'El teléfono de contacto no es válido.'],
      ])
    })

    it('obligatorios solo con espacios → solo el mensaje de obligatorio', () => {
      expect(errores({ nombre: '  ', direccion: '  ' })).toEqual([
        ['nombre', 'El nombre es obligatorio.'],
        ['direccion', 'La dirección es obligatoria.'],
      ])
    })

    it('" Planta " es válido y se envía recortado; el contacto en blanco queda ausente', () => {
      const resultado = validar({ nombre: ' Planta ', direccion: ' Calle 1 ', contactoNombre: '   ', contactoTelefono: ' 123456 ' })

      expect(resultado.data).toEqual({ nombre: 'Planta', direccion: 'Calle 1', contactoNombre: undefined, contactoTelefono: '123456' })
    })

    it('120 caracteres con espacios alrededor son válidos', () => {
      expect(validar({ nombre: ` ${'a'.repeat(120)} `, contactoNombre: ` ${'c'.repeat(120)} ` }).success).toBe(true)
    })
  })
})
