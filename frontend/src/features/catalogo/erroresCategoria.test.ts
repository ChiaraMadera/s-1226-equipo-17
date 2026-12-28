import { describe, expect, it } from 'vitest'
import { ApiError } from '../../api/cliente'
import { MENSAJE_INESPERADO } from '../../api/errores'
import { separarErroresCategoria } from './erroresCategoria'

const error400 = (campos: Record<string, string>) =>
  new ApiError(400, { codigo: 'VALIDACION', mensaje: Object.values(campos)[0] ?? 'Hay datos inválidos.', campos })

describe('separarErroresCategoria (CU-13)', () => {
  it('un 400 lleva cada campo a su lugar del formulario, también atributos[n].campo', () => {
    expect(
      separarErroresCategoria(
        error400({
          nombre: 'El nombre es obligatorio.',
          atributos: 'Una categoría admite hasta 15 datos.',
          'atributos[0].nombre': 'Hay dos datos con el mismo nombre.',
          'atributos[1].tipoDato': 'El tipo de dato no es válido.',
          'atributos[2].opciones': 'Solo las listas llevan opciones.',
          'atributos[3].unidad': 'La unidad solo aplica a datos numéricos.',
          'atributos[4].obligatorio': 'Indica si el dato es obligatorio.',
          'atributos[10].id': 'Hay dos datos con el mismo id.',
        }),
      ),
    ).toEqual({
      campos: [
        ['nombre', 'El nombre es obligatorio.'],
        ['atributos.root', 'Una categoría admite hasta 15 datos.'],
        ['atributos.0.nombre', 'Hay dos datos con el mismo nombre.'],
        ['atributos.1.tipoDato', 'El tipo de dato no es válido.'],
        ['atributos.2.opciones', 'Solo las listas llevan opciones.'],
        ['atributos.3.unidad', 'La unidad solo aplica a datos numéricos.'],
        ['atributos.4.obligatorio', 'Indica si el dato es obligatorio.'],
        ['atributos.10.atributoId', 'Hay dos datos con el mismo id.'],
      ],
      general: null,
    })
  })

  it('un 400 con un campo que no está en el formulario muestra el mensaje arriba', () => {
    expect(separarErroresCategoria(error400({ 'atributos[0]': 'El dato no puede estar vacío.' }))).toEqual({
      campos: [],
      general: 'El dato no puede estar vacío.',
    })
  })

  it('404 y 409 van arriba con el mensaje del servidor; un 500 con el genérico', () => {
    const conflicto = new ApiError(409, {
      codigo: 'ATRIBUTO_TIPO_NO_EDITABLE',
      mensaje: 'No se puede cambiar el tipo de un dato ya creado.',
    })
    expect(separarErroresCategoria(conflicto)).toEqual({
      campos: [],
      general: 'No se puede cambiar el tipo de un dato ya creado.',
    })
    const ajeno = new ApiError(404, { codigo: 'ATRIBUTO_NO_ENCONTRADO', mensaje: 'El dato x no pertenece a esta categoría.' })
    expect(separarErroresCategoria(ajeno).general).toBe('El dato x no pertenece a esta categoría.')
    expect(separarErroresCategoria(new ApiError(500, { codigo: 'ERROR_INTERNO', mensaje: 'x' })).general).toBe(MENSAJE_INESPERADO)
  })
})
