import { describe, expect, it } from 'vitest'
import { ApiError } from '../../api/cliente'
import { MENSAJE_INESPERADO } from '../../api/errores'
import { separarErroresClonacion, separarErroresTipoServicio } from './erroresTipoServicio'

const error400 = (campos: Record<string, string>) =>
  new ApiError(400, { codigo: 'VALIDACION', mensaje: Object.values(campos)[0] ?? 'Hay datos inválidos.', campos })

describe('separarErroresTipoServicio (CU-14)', () => {
  it('un 400 lleva cada campo a su lugar del formulario, también items[n].campo', () => {
    expect(
      separarErroresTipoServicio(
        error400({
          categoriaId: 'La categoría no se puede cambiar.',
          nombre: 'El nombre es obligatorio.',
          fotosAntesMinimas: 'Las fotos mínimas de antes deben estar entre 1 y 5.',
          fotosDespuesMinimas: 'Las fotos mínimas de después deben estar entre 1 y 5.',
          items: 'El checklist necesita entre 1 y 50 ítems.',
          'items[0].texto': 'El texto del ítem es obligatorio.',
          'items[1].tipoRespuesta': 'El tipo de respuesta no es válido.',
          'items[2].opciones': 'Solo los ítems de opciones llevan opciones.',
          'items[3].unidad': 'La unidad solo aplica a ítems numéricos.',
          'items[12].obligatorio': 'Indica si el ítem es obligatorio.',
        }),
      ),
    ).toEqual({
      campos: [
        ['categoriaId', 'La categoría no se puede cambiar.'],
        ['nombre', 'El nombre es obligatorio.'],
        ['fotosAntesMinimas', 'Las fotos mínimas de antes deben estar entre 1 y 5.'],
        ['fotosDespuesMinimas', 'Las fotos mínimas de después deben estar entre 1 y 5.'],
        ['items.root', 'El checklist necesita entre 1 y 50 ítems.'],
        ['items.0.texto', 'El texto del ítem es obligatorio.'],
        ['items.1.tipoRespuesta', 'El tipo de respuesta no es válido.'],
        ['items.2.opciones', 'Solo los ítems de opciones llevan opciones.'],
        ['items.3.unidad', 'La unidad solo aplica a ítems numéricos.'],
        ['items.12.obligatorio', 'Indica si el ítem es obligatorio.'],
      ],
      general: null,
    })
  })

  it('un campo sin lugar en el formulario va arriba; 404 y 409 con el mensaje del servidor; 500 con el genérico', () => {
    expect(separarErroresTipoServicio(error400({ 'items[0]': 'El ítem no puede estar vacío.' }))).toEqual({
      campos: [],
      general: 'El ítem no puede estar vacío.',
    })
    const inactiva = new ApiError(409, { codigo: 'CATEGORIA_INACTIVA', mensaje: 'La categoría está dada de baja.' })
    expect(separarErroresTipoServicio(inactiva)).toEqual({ campos: [], general: 'La categoría está dada de baja.' })
    expect(separarErroresTipoServicio(new ApiError(500, { codigo: 'ERROR_INTERNO', mensaje: 'x' })).general).toBe(MENSAJE_INESPERADO)
  })
})

describe('separarErroresClonacion (CU-14)', () => {
  it('el 400 del nombre va al campo; el 409 duplicado va arriba', () => {
    expect(separarErroresClonacion(error400({ nombre: 'El nombre es obligatorio.' }))).toEqual({
      campos: [['nombre', 'El nombre es obligatorio.']],
      general: null,
    })
    const mensaje = 'Ya existe un tipo de servicio con ese nombre en la categoría.'
    expect(separarErroresClonacion(new ApiError(409, { codigo: 'TIPO_SERVICIO_DUPLICADO', mensaje }))).toEqual({
      campos: [],
      general: mensaje,
    })
  })
})
