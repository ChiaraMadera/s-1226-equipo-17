import { describe, expect, it } from 'vitest'
import type { Atributo } from '../catalogo/categoriasApi'
import type { Equipo } from './equiposApi'
import { aEquipoRequest, esquemaEquipo, formularioDesde, type DatosEquipoFormulario } from './esquemaEquipo'

const dato = (id: string, nombre: string, cambios: Partial<Atributo> = {}): Atributo => ({
  id,
  nombre,
  tipoDato: 'TEXTO',
  unidad: null,
  opciones: null,
  obligatorio: false,
  posicion: 1,
  ...cambios,
})

const HOROMETRO = dato('aa01', 'Horómetro', { tipoDato: 'NUMERO', unidad: 'h', obligatorio: true })
const COMBUSTIBLE = dato('aa02', 'Combustible', { tipoDato: 'LISTA', opciones: ['Diésel', 'Nafta'] })
const INSTALACION = dato('aa03', 'Fecha de instalación', { tipoDato: 'FECHA' })
const UBICACION = dato('aa04', 'Ubicación')
const DATOS = [HOROMETRO, COMBUSTIBLE, INSTALACION, UBICACION]

const valido = (cambios: Partial<DatosEquipoFormulario> = {}): DatosEquipoFormulario => ({
  codigo: 'comp-014',
  nombre: 'Compresor de tornillo',
  categoriaId: 'c-1',
  marca: '',
  modelo: '',
  numeroSerie: '',
  atributos: { aa01: '4520.5' },
  ...cambios,
})

/** Mensajes por campo, como los recibe el formulario (`atributos.{id}` para los datos). */
function errores(valores: DatosEquipoFormulario, editando = false, datos = DATOS) {
  const resultado = esquemaEquipo(datos, editando).safeParse(valores)
  if (resultado.success) return {}
  return Object.fromEntries(resultado.error.issues.map((i) => [i.path.join('.'), i.message]))
}

describe('esquemaEquipo (CU-04): mismas reglas y mensajes que el backend', () => {
  it('acepta un equipo válido', () => {
    expect(errores(valido())).toEqual({})
  })

  it('código: obligatorio, hasta 40 caracteres y sin espacios (un solo mensaje, en ese orden)', () => {
    expect(errores(valido({ codigo: '   ' }))).toEqual({ codigo: 'El código es obligatorio.' })
    expect(errores(valido({ codigo: 'A'.repeat(41) }))).toEqual({ codigo: 'El código no puede superar 40 caracteres.' })
    expect(errores(valido({ codigo: 'A'.repeat(40) }))).toEqual({})
    expect(errores(valido({ codigo: 'COMP 014' }))).toEqual({ codigo: 'El código no puede tener espacios.' })
    expect(errores(valido({ codigo: 'COMP\u00A0014' }))).toEqual({ codigo: 'El código no puede tener espacios.' })
    expect(errores(valido({ codigo: 'COMP\u200B014' }))).toEqual({ codigo: 'El código no puede tener espacios.' })
    expect(errores(valido({ codigo: '  comp-014  ' }))).toEqual({})
  })

  it('nombre: obligatorio y hasta 120 caracteres', () => {
    expect(errores(valido({ nombre: ' ' }))).toEqual({ nombre: 'El nombre es obligatorio.' })
    expect(errores(valido({ nombre: 'N'.repeat(121) }))).toEqual({ nombre: 'El nombre no puede superar 120 caracteres.' })
  })

  it('categoría: obligatoria al crear; al editar no se valida (no se envía)', () => {
    expect(errores(valido({ categoriaId: '' }))).toEqual({ categoriaId: 'La categoría es obligatoria.' })
    expect(errores(valido({ categoriaId: '' }), true)).toEqual({})
  })

  it('marca, modelo y número de serie: hasta 80 caracteres', () => {
    expect(errores(valido({ marca: 'M'.repeat(81), modelo: 'M'.repeat(81), numeroSerie: 'S'.repeat(81) }))).toEqual({
      marca: 'La marca no puede superar 80 caracteres.',
      modelo: 'El modelo no puede superar 80 caracteres.',
      numeroSerie: 'El número de serie no puede superar 80 caracteres.',
    })
  })

  it('dato obligatorio sin valor: "El dato \'Horómetro\' es obligatorio." en atributos.{id}', () => {
    expect(errores(valido({ atributos: {} }))).toEqual({ 'atributos.aa01': "El dato 'Horómetro' es obligatorio." })
    expect(errores(valido({ atributos: { aa01: '  ' } }))).toEqual({ 'atributos.aa01': "El dato 'Horómetro' es obligatorio." })
  })

  it('NUMERO: hasta 3 decimales y 9 dígitos enteros (los ceros de más no cuentan); acepta coma decimal', () => {
    const numero = (valor: string) => errores(valido({ atributos: { aa01: valor } }))
    const invalido = { 'atributos.aa01': "El dato 'Horómetro' debe ser un número válido." }
    expect(numero('abc')).toEqual(invalido)
    expect(numero('1.2345')).toEqual(invalido)
    expect(numero('1234567890')).toEqual(invalido)
    expect(numero('1e3')).toEqual(invalido)
    expect(numero('123456789.123')).toEqual({})
    expect(numero('1.2340')).toEqual({})
    expect(numero('000000000012')).toEqual({})
    expect(numero('-4520,5')).toEqual({})
  })

  it('FECHA: AAAA-MM-DD y una fecha que existe', () => {
    const fecha = (valor: string) => errores(valido({ atributos: { aa01: '1', aa03: valor } }))
    expect(fecha('2019-02-30')).toEqual({ 'atributos.aa03': "El dato 'Fecha de instalación' debe ser una fecha válida." })
    expect(fecha('20/05/2019')).toEqual({ 'atributos.aa03': "El dato 'Fecha de instalación' debe ser una fecha válida." })
    expect(fecha('2019-05-20')).toEqual({})
  })

  it('LISTA: una de las opciones del dato, exacta', () => {
    const lista = (valor: string) => errores(valido({ atributos: { aa01: '1', aa02: valor } }))
    expect(lista('Gasoil')).toEqual({ 'atributos.aa02': "El dato 'Combustible' tiene una opción no válida." })
    expect(lista('diésel')).toEqual({ 'atributos.aa02': "El dato 'Combustible' tiene una opción no válida." })
    expect(lista('Diésel')).toEqual({})
  })

  it('TEXTO: hasta 200 caracteres después de recortar', () => {
    const texto = (valor: string) => errores(valido({ atributos: { aa01: '1', aa04: valor } }))
    expect(texto('x'.repeat(201))).toEqual({ 'atributos.aa04': "El dato 'Ubicación' no puede superar 200 caracteres." })
    expect(texto(` ${'x'.repeat(200)} `)).toEqual({})
  })

  it('solo valida los datos de la categoría elegida', () => {
    expect(errores(valido({ atributos: { otro: 'abc' } }), false, [UBICACION])).toEqual({})
  })
})

describe('aEquipoRequest (CU-04)', () => {
  it('al crear envía la categoría y solo los datos de esa categoría: números como número, vacíos como null', () => {
    const valores = valido({
      codigo: ' comp-014 ',
      nombre: ' Compresor de tornillo ',
      marca: ' Atlas ',
      modelo: '   ',
      atributos: { aa01: '4520,5', aa02: 'Diésel', aa03: '', aa04: ' Sala 2 ', ajeno: 'x' },
    })
    expect(aEquipoRequest(valores, DATOS, false)).toEqual({
      codigo: 'comp-014',
      nombre: 'Compresor de tornillo',
      categoriaId: 'c-1',
      marca: 'Atlas',
      modelo: null,
      numeroSerie: null,
      atributos: { aa01: 4520.5, aa02: 'Diésel', aa03: null, aa04: 'Sala 2' },
    })
  })

  it('al editar no envía la categoría', () => {
    expect(aEquipoRequest(valido(), [HOROMETRO], true)).not.toHaveProperty('categoriaId')
  })
})

describe('formularioDesde (CU-04)', () => {
  it('vacío al crear; al editar, los valores del equipo como texto', () => {
    expect(formularioDesde()).toEqual({ codigo: '', nombre: '', categoriaId: '', marca: '', modelo: '', numeroSerie: '', atributos: {} })
    const equipo: Equipo = {
      id: 'e-1',
      sedeId: 's-1',
      codigo: 'COMP-014',
      nombre: 'Compresor',
      marca: 'Atlas',
      modelo: null,
      numeroSerie: null,
      categoria: { id: 'c-1', nombre: 'Maquinaria pesada' },
      atributos: [
        { atributoId: 'aa01', nombre: 'Horómetro', tipoDato: 'NUMERO', unidad: 'h', valor: 4520.5 },
        { atributoId: 'aa02', nombre: 'Combustible', tipoDato: 'LISTA', unidad: null, valor: null },
      ],
      activo: true,
    }
    expect(formularioDesde(equipo)).toEqual({
      codigo: 'COMP-014',
      nombre: 'Compresor',
      categoriaId: 'c-1',
      marca: 'Atlas',
      modelo: '',
      numeroSerie: '',
      atributos: { aa01: '4520.5', aa02: '' },
    })
  })
})
